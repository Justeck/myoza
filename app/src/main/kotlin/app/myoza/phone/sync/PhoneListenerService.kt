package app.myoza.phone.sync

import android.content.Intent
import androidx.core.content.ContextCompat
import app.myoza.domain.MyozaWireJson
import app.myoza.domain.session.SessionEvent
import app.myoza.phone.MyozaApp
import app.myoza.phone.workout.WorkoutService
import app.myoza.sync.HeartRateSample
import app.myoza.sync.WearPaths
import app.myoza.sync.WearSync
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking

/** Receives workout events and live heart rate from the watch, even when the app is not open. */
class PhoneListenerService : WearableListenerService() {

    override fun onDataChanged(buffer: DataEventBuffer) {
        val (events, _) = WearSync.parse(buffer)
        if (events.isEmpty()) return
        val c = (application as MyozaApp).container
        runBlocking { c.workout.onRemote(events) }
        if (events.any { it is SessionEvent.Started }) {
            runCatching { ContextCompat.startForegroundService(this, Intent(this, WorkoutService::class.java)) }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            WearPaths.EVENT_FAST -> WearSync.decodeEvent(String(event.data))?.let { e ->
                val c = (application as MyozaApp).container
                runBlocking { c.workout.onRemote(listOf(e)) }
                if (e is SessionEvent.Started) runCatching { ContextCompat.startForegroundService(this, Intent(this, WorkoutService::class.java)) }
            }
            WearPaths.HEART_RATE -> runCatching {
                LiveHeartRate.update(MyozaWireJson.decodeFromString(HeartRateSample.serializer(), String(event.data)))
            }
            WearPaths.PING -> {
                val c = (application as MyozaApp).container
                runBlocking { c.wearSync.sendMessage(WearPaths.PONG, ByteArray(0), WearPaths.CAP_WATCH); c.today.publishToday() }
            }
            WearPaths.OPEN_PHONE -> startActivity(Intent(this, app.myoza.phone.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

object LiveHeartRate {
    private val _sample = MutableStateFlow<HeartRateSample?>(null)
    val sample: StateFlow<HeartRateSample?> = _sample
    fun update(s: HeartRateSample) { _sample.value = s }
    fun fresh(now: Long = System.currentTimeMillis()): Int? = _sample.value?.takeIf { now - it.at < 15_000 }?.bpm
}
