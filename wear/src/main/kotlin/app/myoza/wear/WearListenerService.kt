package app.myoza.wear

import android.content.Intent
import androidx.core.content.ContextCompat
import app.myoza.domain.session.SessionEvent
import app.myoza.sync.WearPaths
import app.myoza.sync.WearSync
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking

/** Receives plan updates and workout events from the phone (also when the app is closed). */
class WearListenerService : WearableListenerService() {
    override fun onDataChanged(buffer: DataEventBuffer) {
        val (events, today) = WearSync.parse(buffer)
        val c = (application as WearApp).container
        runBlocking {
            today?.let { c.saveToday(it) }
            if (events.isNotEmpty()) c.workout.onRemote(events)
        }
        if (events.any { it is SessionEvent.Started }) {
            runCatching { ContextCompat.startForegroundService(this, Intent(this, WatchWorkoutService::class.java)) }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == WearPaths.EVENT_FAST) WearSync.decodeEvent(String(event.data))?.let { e ->
            runBlocking { (application as WearApp).container.workout.onRemote(listOf(e)) }
            if (e is SessionEvent.Started) runCatching { ContextCompat.startForegroundService(this, Intent(this, WatchWorkoutService::class.java)) }
        }
    }
}
