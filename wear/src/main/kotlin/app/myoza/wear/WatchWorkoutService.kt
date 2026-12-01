package app.myoza.wear

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.RepDetectability
import app.myoza.domain.session.SessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Runs while a workout is active on the watch: keeps an Ongoing Activity on the watch face,
 * owns sensors, attaches sensor observations to sets ended on either device, and pulses the
 * wrist when rest is over. Respects normal screen timeout / ambient behaviour (no wake locks).
 */
class WatchWorkoutService : LifecycleService() {
    private var lastActiveSet: String? = null
    private var restJob: Job? = null
    private var lastRestEnd: Long? = null

    override fun onCreate() {
        super.onCreate()
        val c = (application as WearApp).container
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, WearApp.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_myoza).setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.workout_active)).setOngoing(true).setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(open).setSilent(true)
        OngoingActivity.Builder(this, NOTIF_ID, builder)
            .setStaticIcon(R.drawable.ic_stat_myoza).setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate(getString(R.string.workout_active)).build())
            .build().apply(this)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        runCatching { ServiceCompat.startForeground(this, NOTIF_ID, builder.build(), type) }
            .onFailure { ServiceCompat.startForeground(this, NOTIF_ID, builder.build(), 0) }

        c.sensors.startHeartRate()
        lifecycleScope.launch { while (true) { delay(30_000); runCatching { c.workout.publishPending() } } }
        lifecycleScope.launch {
            c.workout.active.collectLatest { s ->
                if (s == null) {
                    c.sensors.stopHeartRate()
                    stopSelf(); return@collectLatest
                }
                onState(c, s)
            }
        }
    }

    private suspend fun onState(c: WearContainer, s: SessionState) {
        val current = s.activeSetId
        if (current != lastActiveSet) {
            val previous = lastActiveSet
            lastActiveSet = current
            if (current != null) {
                val settings = c.todayNow()?.settings
                val exId = s.activeSet?.exerciseId
                val detect = exId?.let { ExerciseCatalog[it]?.repDetectability } ?: RepDetectability.MEDIUM
                c.sensors.beginSet(countReps = settings?.repDetection != false && detect != RepDetectability.NONE)
            } else if (previous != null) {
                // Set ended (on this watch or on the phone): attach whatever the sensors observed.
                val data = c.sensors.endSet()
                val set = s.sets.firstOrNull { it.setId == previous }
                if (set != null && (data.reps != null || data.avgHr != null) && set.sensorReps == null && set.avgHr == null) {
                    c.workout.dispatch { it.observe(s.sessionId, previous, data.reps, data.confidence, data.avgHr, data.maxHr) }
                }
            }
        }
        scheduleRestPulse(s)
    }

    private fun scheduleRestPulse(s: SessionState) {
        val end = s.restEndsAt
        if (end == lastRestEnd) return
        lastRestEnd = end
        restJob?.cancel()
        if (end == null || s.isPaused) return
        restJob = lifecycleScope.launch {
            delay((end - System.currentTimeMillis()).coerceAtLeast(0))
            vibrate()
        }
    }

    private fun vibrate() {
        val v = getSystemService(Vibrator::class.java) ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 140, 100, 140, 100, 260), -1))
    }

    companion object { const val NOTIF_ID = 42 }
}
