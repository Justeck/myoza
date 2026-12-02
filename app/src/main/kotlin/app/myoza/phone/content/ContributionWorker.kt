package app.myoza.phone.content

import android.content.Context
import androidx.work.*
import app.myoza.domain.MyozaJson
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Payloads
import app.myoza.phone.MyozaApp
import app.myoza.phone.account.MyozaApi
import kotlinx.serialization.json.JsonElement
import java.util.concurrent.TimeUnit

/**
 * Sends the user's original creations (templates only) to the Myoza review queue, as disclosed at sign-up.
 * Never sent: workout history, food diary, body data, goals, photos, notes about the user. Items marked
 * "keep private", imported third-party recipes and anything when the global switch is off are skipped.
 * Unchanged items are never re-sent (payload hash).
 */
class ContributionWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MyozaApp).container
        if (!c.settings.current().shareCreations || c.accounts.active?.cloud != true) return Result.success()
        val lang = app.myoza.phone.i18n.ExerciseTexts.normalize(java.util.Locale.getDefault().toLanguageTag())
        var failures = 0
        for (item in c.library.pendingContributions().take(25)) {
            val kind = runCatching { ContentKind.valueOf(item.kind) }.getOrNull() ?: continue
            if (kind == ContentKind.MEDICATION) { c.library.markContributed(item.id, Payloads.hash(item.payload)); continue }  // never shared
            val payload: JsonElement = runCatching { sanitize(kind, item.payload) }.getOrNull() ?: continue
            val barcode = if (kind == ContentKind.FOOD) runCatching { Payloads.food(item.payload).barcode }.getOrNull() else null
            try {
                MyozaApi.contribute(kind.name, item.title, payload, item.originId, barcode, lang)
                c.library.markContributed(item.id, Payloads.hash(item.payload))
            } catch (e: MyozaApi.ApiException) {
                if (e.code in 400..499 && e.code != 429) c.library.markContributed(item.id, Payloads.hash(item.payload)) else failures++
            } catch (_: java.io.IOException) { failures++ }
        }
        return if (failures > 0) Result.retry() else Result.success()
    }

    /** sanitize(): re-serialises only the template fields of each type (drops anything personal that might have crept in). */
    companion object {
        /** Template-only payload (shared by contributions and share links). */
        fun sanitize(kind: ContentKind, json: String): JsonElement = when (kind) {
            ContentKind.EXERCISE -> MyozaJson.encodeToJsonElement(app.myoza.domain.content.CustomExercise.serializer(), Payloads.exercise(json))
            ContentKind.WORKOUT -> MyozaJson.encodeToJsonElement(app.myoza.domain.model.WorkoutTemplate.serializer(), Payloads.workout(json))
            ContentKind.PROGRAMME -> MyozaJson.encodeToJsonElement(app.myoza.domain.model.ProgrammeDefinition.serializer(), Payloads.programme(json).copy(constraints = emptyList()))
            ContentKind.FOOD -> MyozaJson.encodeToJsonElement(app.myoza.domain.nutrition.Food.serializer(), Payloads.food(json))
            ContentKind.RECIPE -> MyozaJson.encodeToJsonElement(app.myoza.domain.nutrition.Recipe.serializer(), Payloads.recipe(json))
            ContentKind.MEAL -> MyozaJson.encodeToJsonElement(app.myoza.domain.nutrition.SavedMeal.serializer(), Payloads.meal(json))
            ContentKind.MEAL_PLAN -> MyozaJson.encodeToJsonElement(app.myoza.domain.nutrition.MealPlan.serializer(), Payloads.mealPlan(json))
            ContentKind.SUPPLEMENT -> MyozaJson.encodeToJsonElement(app.myoza.domain.nutrition.Supplement.serializer(), Payloads.supplement(json).copy(reminders = false, times = emptyList(), note = ""))
            ContentKind.MEDICATION -> error("never shared")
        }

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<ContributionWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("contributions", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniqueWork("contributions-now", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ContributionWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
}
