package app.myoza.phone.workout

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.myoza.domain.session.SessionState
import app.myoza.phone.MainActivity
import app.myoza.phone.R
import app.myoza.phone.MyozaApp
import app.myoza.phone.Notifications
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps an active workout alive while the phone is in the pocket: ongoing notification with the
 * current exercise or rest countdown, and a haptic pulse when rest ends. No sounds, no voice.
 */
class WorkoutService : LifecycleService() {
    private var restJob: Job? = null
    private var lastRestEnd: Long? = null
    private var finishedHandled = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        val c = (application as MyozaApp).container
        ServiceCompat.startForeground(this, Notifications.WORKOUT_ID, build(null), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        lifecycleScope.launch {
            c.workout.active.collectLatest { s ->
                if (s == null) {
                    stopSelf(); return@collectLatest
                }
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(Notifications.WORKOUT_ID, build(s))
                scheduleRestHaptic(s)
            }
        }
        // Safety net: retry any events that could not be handed to the Data Layer.
        lifecycleScope.launch { while (true) { delay(30_000); runCatching { c.workout.publishPending() } } }
        // Completed sessions: kick off reports once.
        lifecycleScope.launch {
            c.sessions.completedSessions.collectLatest { list ->
                list.take(3).forEach { e ->
                    if (e.sessionId !in finishedHandled && e.summaryJson == null) {
                        finishedHandled += e.sessionId
                        c.reportService.onSessionCompleted(e.sessionId)
                        c.today.publishToday()
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    private fun scheduleRestHaptic(s: SessionState) {
        val end = s.restEndsAt
        if (end == lastRestEnd) return
        lastRestEnd = end
        restJob?.cancel()
        if (end == null || s.isPaused) return
        restJob = lifecycleScope.launch {
            val wait = end - System.currentTimeMillis()
            if (wait > 10_000) { delay(wait - 10_000); vibrate(longArrayOf(0, 40)) }
            delay((end - System.currentTimeMillis()).coerceAtLeast(0))
            vibrate(longArrayOf(0, 120, 90, 120, 90, 220))
        }
    }

    private fun vibrate(pattern: LongArray) {
        val c = (application as MyozaApp).container
        lifecycleScope.launch {
            if (!c.settings.current().haptics) return@launch
            val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator else @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }

    private fun build(s: SessionState?): Notification {
        val c = (application as MyozaApp).container
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, Notifications.CHANNEL_WORKOUT)
            .setSmallIcon(R.drawable.ic_stat_myoza)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (s == null) return b.setContentTitle(getString(R.string.app_name)).setContentText(getString(R.string.notif_workout_running)).build()
        val ex = s.activeExercise
        val lang = java.util.Locale.getDefault().language
        val exName = ex?.let { c.texts.text(it.exerciseId, lang)?.shortName } ?: getString(R.string.workout_title)
        val now = System.currentTimeMillis()
        val rest = s.restEndsAt
        return when {
            s.activeSetId != null -> b.setContentTitle(exName).setContentText(getString(R.string.notif_in_set))
                .setUsesChronometer(true).setWhen(s.activeSet?.startedAt ?: now).build()
            rest != null && rest > now && !s.isPaused -> b.setContentTitle(getString(R.string.notif_resting))
                .setContentText(getString(R.string.notif_next, exName))
                .setUsesChronometer(true).setChronometerCountDown(true).setWhen(rest).build()
            s.isPaused -> b.setContentTitle(getString(R.string.workout_paused)).setContentText(exName).build()
            else -> b.setContentTitle(exName).setContentText(getString(R.string.notif_ready, s.completedWorkingSets(ex?.key ?: "").size + 1, ex?.targets?.size ?: 0)).build()
        }
    }
}
