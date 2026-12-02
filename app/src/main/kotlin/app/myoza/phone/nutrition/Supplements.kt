package app.myoza.phone.nutrition

import app.myoza.domain.compat.decodeLenient
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.*
import app.myoza.domain.MyozaJson
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.nutrition.Nutrients
import app.myoza.domain.nutrition.Supplement
import app.myoza.phone.AppContainer
import app.myoza.phone.MainActivity
import app.myoza.phone.MyozaApp
import app.myoza.phone.R
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Supplements and custom medications. Catalogue entries carry an evidence grade (A–D) and typical ranges; the user
 * sets their own dose, schedule and (optional) reminders. Nothing here is automatic: reminders only fire at the
 * times the user chose. Logged doses count towards nutrients (protein powder, creatine, caffeine…).
 */
class Supplements(private val c: AppContainer) {

    @Serializable data class Item(
        val id: String, val name: String, val category: String, val evidence: String, val dose: Double, val unit: String, val range: String,
        val timing: String, val use: String, val caution: String = "", val perDose: Map<String, Double> = emptyMap(),
    )
    @Serializable data class Catalogue(val version: Int, val note: String = "", val items: List<Item>)

    val catalogue: Catalogue by lazy {
        runCatching { c.appContext.assets.open("supplements/catalogue.json").bufferedReader().use { MyozaJson.decodeLenient(Catalogue.serializer(), it.readText()) } }
            .getOrDefault(Catalogue(0, items = emptyList()))
    }

    suspend fun mine(): List<Pair<String, Supplement>> =
        (c.library.byKind(ContentKind.SUPPLEMENT) + c.library.byKind(ContentKind.MEDICATION))
            .mapNotNull { e -> runCatching { e.id to Payloads.supplement(e.payload) }.getOrNull() }

    suspend fun save(libraryId: String, s: Supplement) {
        c.library.save(libraryId, if (s.kind == "MEDICATION") ContentKind.MEDICATION else ContentKind.SUPPLEMENT, s.name, Payloads.encode(s))
        // Medications are personal by nature: never offered to the contribution queue.
        if (s.kind == "MEDICATION") c.library.setPrivate(libraryId, true)
        SupplementReminderWorker.reschedule(c.appContext)
    }

    suspend fun delete(libraryId: String) { c.library.delete(libraryId); SupplementReminderWorker.reschedule(c.appContext) }

    fun dueOn(s: Supplement, day: LocalDate, trainingDay: Boolean): Boolean = when (s.schedule) {
        "DAILY" -> true
        "TRAINING_DAYS" -> trainingDay
        "REST_DAYS" -> !trainingDay
        "WEEKDAYS" -> day.dayOfWeek.value in s.weekdays
        else -> false  // AS_NEEDED
    }

    /** Logs one dose (scaled nutrients) to the diary. */
    suspend fun take(libraryId: String, s: Supplement, day: String = LocalDate.now().toString()) {
        val per = s.perDose ?: catalogue.items.firstOrNull { it.id == s.catalogueId }?.let { item ->
            Nutrients(item.perDose.mapValues { it.value * (s.dose / item.dose) })
        } ?: Nutrients.EMPTY
        c.food.log(day, c.nutrition.mealForNow().name, s.kind, s.name, s.dose, s.doseUnit, null, per, refId = libraryId)
    }

    suspend fun takenToday(day: String = LocalDate.now().toString()): Set<String> =
        c.food.day(day).filter { it.kind == "SUPPLEMENT" || it.kind == "MEDICATION" }.mapNotNull { it.refId }.toSet()

    companion object {
        const val CHANNEL = "supplements"
        fun channel(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, ctx.getString(R.string.channel_supplements), NotificationManager.IMPORTANCE_DEFAULT))
    }
}

/** Fires the user's own reminder times (approximate, battery friendly) and schedules the next one. */
class SupplementReminderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MyozaApp).container
        val names = inputData.getStringArray("names")?.toList().orEmpty()
        if (names.isNotEmpty()) {
            Supplements.channel(applicationContext)
            val open = PendingIntent.getActivity(applicationContext, 7, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(applicationContext, Supplements.CHANNEL).setSmallIcon(R.drawable.ic_stat_myoza)
                .setContentTitle(applicationContext.getString(R.string.supplement_reminder_title))
                .setContentText(names.joinToString(", ")).setContentIntent(open).setAutoCancel(true).build()
            runCatching { applicationContext.getSystemService(NotificationManager::class.java).notify(4100 + (names.hashCode() and 0xff), n) }
        }
        reschedule(applicationContext, c)
        return Result.success()
    }

    companion object {
        private const val WORK = "supplement-reminders"

        fun reschedule(ctx: Context, container: AppContainer? = null) {
            val c = container ?: (ctx.applicationContext as MyozaApp).container
            c.scope.launch {
                val now = LocalDateTime.now()
                val plan = runCatching { c.programmes.current() }.getOrNull()
                // Next reminder time among all supplements with reminders on (up to 8 days ahead).
                val next = c.supplements.mine().filter { it.second.reminders }.flatMap { (_, s) ->
                    (0L..7L).flatMap { d ->
                        val day = now.toLocalDate().plusDays(d)
                        val training = plan?.schedule?.containsKey(day.dayOfWeek.value) == true
                        if (!c.supplements.dueOn(s, day, training)) emptyList()
                        else s.times.mapNotNull { t -> runCatching { LocalTime.parse(t) }.getOrNull()?.let { LocalDateTime.of(day, it) to s.name } }
                    }
                }.filter { it.first.isAfter(now) }.groupBy({ it.first }, { it.second }).minByOrNull { it.key }
                val wm = WorkManager.getInstance(ctx)
                if (next == null) { wm.cancelUniqueWork(WORK); return@launch }
                val req = OneTimeWorkRequestBuilder<SupplementReminderWorker>()
                    .setInitialDelay(Duration.between(now, next.key).toMillis().coerceAtLeast(1000), TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf("names" to next.value.distinct().toTypedArray())).build()
                wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, req)
            }
        }
    }
}

