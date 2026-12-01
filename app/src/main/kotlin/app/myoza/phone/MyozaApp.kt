package app.myoza.phone

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.myoza.domain.session.SessionEvent
import app.myoza.phone.reminders.ReminderScheduler
import kotlinx.coroutines.launch

class MyozaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        container.scope.launch {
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
                if (evs.any { it is SessionEvent.Ended || it is SessionEvent.Started }) runCatching { container.today.publishToday() }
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
