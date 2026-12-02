package app.myoza.phone.reminders

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.core.app.NotificationCompat
import androidx.work.*
import app.myoza.phone.MainActivity
import app.myoza.phone.Notifications
import app.myoza.phone.R
import app.myoza.phone.MyozaApp
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Low-noise daily automation using WorkManager (no exact-alarm permission, no location):
 *  - morning preparation card on training days (workout, bag checklist, weigh-in reminder)
 *  - departure nudge
 *  - background maintenance: Health Connect sync, Monday report, AI report retries (network)
 * Rest days produce no notifications, and missed workouts are never moved to rest days.
 */
object ReminderScheduler {
    private const val PREP = "myoza_prep"
    private const val DEPART = "myoza_depart"
    private const val MAINT = "myoza_maintenance"

    suspend fun scheduleAll(ctx: Context) {
        val c = (ctx.applicationContext as MyozaApp).container
        val r = c.settings.current().reminders
        val wm = WorkManager.getInstance(ctx)
        if (r.morningPrepEnabled) scheduleAt(wm, PREP, r.prepTime, Kind.PREP) else wm.cancelUniqueWork(PREP)
        if (r.departureEnabled) scheduleAt(wm, DEPART, r.departureTime, Kind.DEPART) else wm.cancelUniqueWork(DEPART)
        wm.enqueueUniquePeriodicWork(
            MAINT, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MaintenanceWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }

    private fun scheduleAt(wm: WorkManager, name: String, time: String, kind: Kind) {
        val t = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(6, 0))
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(t)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMillis()
        wm.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DailyWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("kind" to kind.name)).build())
    }

    enum class Kind { PREP, DEPART }

    /** Opens the system Clock app with a training-days alarm pre-filled (user confirms there). */
    fun alarmIntent(ctx: Context, time: String, isoDays: List<Int>): Intent {
        val t = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(5, 30))
        val days = ArrayList(isoDays.map { if (it == 7) Calendar.SUNDAY else it + 1 })
        return Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, t.hour).putExtra(AlarmClock.EXTRA_MINUTES, t.minute)
            .putExtra(AlarmClock.EXTRA_DAYS, days).putExtra(AlarmClock.EXTRA_MESSAGE, ctx.getString(R.string.alarm_label))
            .putExtra(AlarmClock.EXTRA_VIBRATE, true)
    }
}

object DailyReminders {
    /** Posts the morning/departure reminder if today is a training day (or [force] for testing). Returns true if posted. */
    suspend fun post(applicationContext: Context, kind: ReminderScheduler.Kind, force: Boolean = false): Boolean {
        val c = (applicationContext as MyozaApp).container
        val info = c.today.info(LocalDate.now())
        val active = c.sessions.activeSession()
        val workout = info.workout ?: info.nextWorkout.takeIf { force } ?: return false
        if (!force && (info.doneToday || active != null)) return false
        val s = c.settings.current()
        val (title, body) = when (kind) {
            ReminderScheduler.Kind.PREP -> applicationContext.getString(R.string.notif_prep_title, workout.name) to
                listOfNotNull(
                    app.myoza.phone.ai.QuickAi.cachedBrief(c)?.takeIf { it.workoutId == workout.id }?.text,
                    applicationContext.getString(R.string.notif_prep_body, s.reminders.bagChecklist.take(4).joinToString(" · ")),
                ).joinToString(" — ")
            ReminderScheduler.Kind.DEPART -> applicationContext.getString(R.string.notif_depart_title) to
                applicationContext.getString(if (s.weighInBeforeWorkout) R.string.notif_depart_body_weigh else R.string.notif_depart_body)
        }
        val pi = PendingIntent.getActivity(applicationContext, kind.ordinal, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(applicationContext, Notifications.CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_stat_myoza).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi).build()
        applicationContext.getSystemService(NotificationManager::class.java).notify(Notifications.DAILY_ID + kind.ordinal, n)
        return true
    }
}

class DailyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MyozaApp).container
        val kind = inputData.getString("kind")?.let { ReminderScheduler.Kind.valueOf(it) } ?: return Result.success()
        try {
            if (kind == ReminderScheduler.Kind.PREP) {
                // Fresh recovery data first, then the (cheap, once-a-day) AI brief so the notification can include it.
                runCatching { c.healthManager.sync(3) }
                runCatching { kotlinx.coroutines.withTimeoutOrNull(30_000) { app.myoza.phone.ai.QuickAi.ensureBrief(c) } }
            }
            DailyReminders.post(applicationContext, kind)
            if (kind == ReminderScheduler.Kind.PREP) {
                runCatching { c.reportService.ensureMondayReport() }
                c.today.publishToday()
            }
        } finally {
            ReminderScheduler.scheduleAll(applicationContext)
        }
        return Result.success()
    }
}

class MaintenanceWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MyozaApp).container
        runCatching { c.healthManager.sync(7) }
        runCatching { c.reportService.retryPending() }
        runCatching { c.workout.reconcile() }
        runCatching { c.models.refreshIfStale() }
        runCatching { NutritionCheckIn.run(applicationContext) }
        runCatching { if (app.myoza.phone.nutrition.FoodModules.CYCLE in c.settings.current().foodModules) c.foodModules.importCycleFromHealth() }
        runCatching { CycleReminder.run(applicationContext) }
        runCatching { app.myoza.phone.compat.AppUpdate.refresh(c) }
        runCatching { if (c.accounts.active?.cloud == true) app.myoza.phone.account.CloudSyncWorker.request(applicationContext, 0) }
        return Result.success()
    }
}

/**
 * Weekly nutrition check-in: adaptive targets move at most one guarded step a week. The user is told what changed and why,
 * with one tap to review or undo; nothing changes silently.
 */
object NutritionCheckIn {
    suspend fun run(ctx: Context): Boolean {
        val c = (ctx.applicationContext as MyozaApp).container
        val before = c.nutrition.targets()
        val after = c.nutrition.weeklyCheckIn() ?: return false
        val diff = (after.kcal - before.kcal).toInt()
        if (diff == 0) return false
        val showNumbers = c.settings.current().nutritionNumbers
        val title = ctx.getString(R.string.notif_targets_title)
        val body = if (showNumbers) ctx.getString(R.string.notif_targets_body, after.kcal.toInt(), (if (diff > 0) "+" else "") + diff)
            else ctx.getString(if (diff > 0) R.string.notif_targets_body_up else R.string.notif_targets_body_down)
        val pi = PendingIntent.getActivity(ctx, 41, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, app.myoza.phone.ui.Routes.NUTRITION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, Notifications.CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_stat_myoza).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(Notifications.TARGETS_ID, n) }
        return true
    }
}

/**
 * Optional heads-up a few days before the expected period (cycle tracking on, reminder set). Sent once per expected
 * start; the lock-screen version is generic so nothing personal shows on a locked phone.
 */
object CycleReminder {
    suspend fun run(ctx: Context, today: LocalDate = LocalDate.now()): Boolean {
        val c = (ctx.applicationContext as MyozaApp).container
        if (app.myoza.phone.nutrition.FoodModules.CYCLE !in c.settings.current().foodModules) return false
        val data = c.foodModules.cycleData()
        val days = data.settings.reminderDays
        if (days <= 0) return false
        val s = app.myoza.domain.cycle.CycleTracker.status(data, today) ?: return false
        if (s.inPeriod || s.daysUntilNext !in 0..days || data.remindedFor == s.nextStart.toString()) return false
        val body = if (s.daysUntilNext == 0) ctx.getString(R.string.notif_cycle_today)
            else ctx.resources.getQuantityString(R.plurals.notif_cycle_body, s.daysUntilNext, s.daysUntilNext)
        val pi = PendingIntent.getActivity(ctx, 51, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, app.myoza.phone.ui.Routes.CYCLE)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val public = NotificationCompat.Builder(ctx, Notifications.CHANNEL_DAILY).setSmallIcon(R.drawable.ic_stat_myoza)
            .setContentTitle(ctx.getString(R.string.notif_cycle_public)).build()
        val n = NotificationCompat.Builder(ctx, Notifications.CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_stat_myoza).setContentTitle(ctx.getString(R.string.notif_cycle_title)).setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setAutoCancel(true).setContentIntent(pi).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(Notifications.CYCLE_ID, n) }
        c.foodModules.saveCycle(data.copy(remindedFor = s.nextStart.toString()))
        return true
    }
}
