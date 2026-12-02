package app.myoza.phone

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.myoza.domain.session.SessionEvent
import app.myoza.phone.reminders.ReminderScheduler
import kotlinx.coroutines.launch

class MyozaApp : Application() {
    private var publishJob: kotlinx.coroutines.Job? = null
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Licensed exercise catalogue (RepDB) — absent in builds without the dataset, then only curated exercises exist.
        // Parsed off the main thread (a few hundred ms on slow devices); screens observe ExerciseCatalog.revision.
        Thread { val t0 = System.nanoTime(); runCatching { assets.open("repdb/catalog.json").bufferedReader().use { app.myoza.domain.model.CatalogLoader.install(it.readText()) } }.onSuccess { android.util.Log.i("MyozaCatalog", "installed $it exercises in ${(System.nanoTime() - t0) / 1_000_000} ms") } }.apply { name = "catalog"; start() }
        container = AppContainer(this)
        container.food.onChange = { e ->
            runCatching { container.healthManager.writeFood(e) }
            // Keep the watch's food page current (debounced: several lines are often logged at once).
            publishJob?.cancel(); publishJob = container.scope.launch { kotlinx.coroutines.delay(1500); container.today.publishToday() }
        }
        app.myoza.phone.account.Cloud.init(this)
        Notifications.createChannels(this)
        if (container.accounts.active?.cloud == true) app.myoza.phone.account.CloudSyncWorker.request(this, delaySec = 5)
        container.scope.launch {
            // A local account was just moved to a cloud account: bring its data into the new account's database.
            val pending = java.io.File(filesDir, app.myoza.phone.account.Accounts.PENDING_IMPORT)
            if (pending.exists()) runCatching {
                val (_, sessions) = container.backup.import(pending.readText())
                sessions.forEach { container.sessions.refresh(it) }
                pending.delete()
                app.myoza.phone.account.CloudSyncWorker.request(this@MyozaApp, 0)
            }
            // API keys are device-bound and never in backups: carry them over from the local account that was moved
            // (also recovers keys for accounts moved before this existed: any local account on this phone).
            runCatching {
                val acct = container.accounts.active
                if (acct?.cloud == true && container.kv.getString("secret.OPENAI").isNullOrEmpty() && container.kv.getString("secret.ANTHROPIC").isNullOrEmpty() && container.kv.getString("secret.GEMINI").isNullOrEmpty()) {
                    val marker = java.io.File(filesDir, app.myoza.phone.account.Accounts.PENDING_KEYS_FROM)
                    val sources = listOfNotNull(marker.takeIf { it.exists() }?.readText()?.trim()) + container.accounts.knownUids().filter { it.startsWith("local-") }
                    sources.distinct().firstNotNullOfOrNull { uid -> container.accounts.secretsOf(uid).takeIf { it.isNotEmpty() } }
                        ?.forEach { (k, v, _) -> container.kv.putString(k, v) }
                    marker.delete()
                }
            }
            // Official releases already on the phone load first (offline-safe), then a background check for new ones.
            runCatching { container.official.load() }
            app.myoza.phone.content.ContributionWorker.schedule(this@MyozaApp)
            app.myoza.phone.content.OfficialContent.schedule(this@MyozaApp)
            launch { runCatching { container.official.sync() } }
            // Recover anything the watch recorded while we were not running, then refresh the watch.
            runCatching { container.workout.reconcile() }
            container.today.publishToday()
            ReminderScheduler.scheduleAll(this@MyozaApp)
            container.models.refreshIfStale()
            container.reportService.retryPending()
        }
        // Keep the watch's "today" card current when a session starts or ends on either device.
        container.scope.launch {
            container.sessions.newEvents.collect { evs ->
                if (evs.any { it is SessionEvent.Ended || it is SessionEvent.Started || it is SessionEvent.Discarded }) runCatching { container.today.publishToday() }
                if (evs.any { it is SessionEvent.Ended || it is SessionEvent.Discarded } && container.accounts.active?.cloud == true) app.myoza.phone.account.CloudSyncWorker.request(this@MyozaApp)
            }
        }
    }
}

object Notifications {
    const val CHANNEL_WORKOUT = "workout"
    const val CHANNEL_DAILY = "daily"
    const val CHANNEL_REPORTS = "reports"
    const val WORKOUT_ID = 1001
    const val DAILY_ID = 2001
    const val REPORT_ID = 3001
    const val TARGETS_ID = 4001
    const val CYCLE_ID = 5001

    fun createChannels(app: Application) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_WORKOUT, app.getString(R.string.channel_workout), NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false); setShowBadge(false) },
                NotificationChannel(CHANNEL_DAILY, app.getString(R.string.channel_daily), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) },
                NotificationChannel(CHANNEL_REPORTS, app.getString(R.string.channel_reports), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) },
            ),
        )
    }
}
