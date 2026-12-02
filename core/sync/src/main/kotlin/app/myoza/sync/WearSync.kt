package app.myoza.sync

import app.myoza.domain.compat.decodeLenient
import android.content.Context
import android.net.Uri
import android.util.Log
import app.myoza.domain.MyozaWireJson
import app.myoza.domain.session.SessionEvent
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

/**
 * Thin, testable wrapper over the Wearable Data Layer used by both apps.
 * All calls are best-effort: failures are logged and retried later by [reconcile]/[publishPending].
 */
class WearSync(context: Context) {
    private val app = context.applicationContext
    private val data by lazy { Wearable.getDataClient(app) }
    private val messages by lazy { Wearable.getMessageClient(app) }
    private val capabilities by lazy { Wearable.getCapabilityClient(app) }
    private val nodes by lazy { Wearable.getNodeClient(app) }

    /** Publishes events as urgent DataItems. Returns ids that were accepted by the local Data Layer. */
    suspend fun publishEvents(events: List<SessionEvent>): List<String> {
        val ok = mutableListOf<String>()
        for (e in events) {
            try {
                val req = PutDataMapRequest.create(WearPaths.eventPath(e.sessionId, e.id)).apply {
                    dataMap.putString(KEY_JSON, MyozaWireJson.encodeToString(SessionEvent.serializer(), e))
                    dataMap.putLong(KEY_LAMPORT, e.lamport)
                }.asPutDataRequest().setUrgent()
                kotlinx.coroutines.withTimeout(10_000) { data.putDataItem(req).await() }
                ok += e.id
            } catch (t: Throwable) {
                Log.w(TAG, "publish failed for ${e.id}: ${t.javaClass.simpleName} ${t.message}")
            }
        }
        return ok
    }

    /** Low-latency copy of an event via MessageClient (best effort; DataItems remain authoritative). */
    suspend fun sendEventFast(e: SessionEvent, capability: String): Int {
        val bytes = MyozaWireJson.encodeToString(SessionEvent.serializer(), e).toByteArray()
        if (bytes.size > 90_000) return 0
        return sendMessage(WearPaths.EVENT_FAST, bytes, capability)
    }

    suspend fun publishToday(payload: TodayPayload): Boolean = try {
        val req = PutDataMapRequest.create(WearPaths.TODAY).apply {
            dataMap.putString(KEY_JSON, MyozaWireJson.encodeToString(TodayPayload.serializer(), payload))
            dataMap.putLong("t", payload.generatedAt)
        }.asPutDataRequest().setUrgent()
        data.putDataItem(req).await(); true
    } catch (t: Throwable) {
        Log.w(TAG, "publishToday failed: ${t.message}"); false
    }

    suspend fun readToday(): TodayPayload? = try {
        val items = data.getDataItems(Uri.parse("wear://*${WearPaths.TODAY}")).await()
        try {
            items.mapNotNull { item -> DataMapItem.fromDataItem(item).dataMap.getString(KEY_JSON) }
                .mapNotNull { runCatching { MyozaWireJson.decodeLenient(TodayPayload.serializer(), it) }.getOrNull() }
                .maxByOrNull { it.generatedAt }
        } finally { items.release() }
    } catch (t: Throwable) { Log.w(TAG, "readToday failed: ${t.message}"); null }

    /** Reads every replicated event (from all nodes) — used to recover anything missed while killed. */
    suspend fun readAllEvents(): List<SessionEvent> = try {
        val items = data.getDataItems(Uri.parse("wear://*${WearPaths.EVENT_PREFIX}"), com.google.android.gms.wearable.DataClient.FILTER_PREFIX).await()
        try {
            items.mapNotNull { item -> DataMapItem.fromDataItem(item).dataMap.getString(KEY_JSON) }
                .mapNotNull { decodeEvent(it) }
        } finally { items.release() }
    } catch (t: Throwable) { Log.w(TAG, "readAllEvents failed: ${t.message}"); emptyList() }

    /** Deletes this node's event items for finished sessions (keeps the Data Layer small). */
    suspend fun deleteSession(sessionId: String) {
        try { data.deleteDataItems(Uri.parse("wear://*${WearPaths.EVENT_PREFIX}$sessionId/"), com.google.android.gms.wearable.DataClient.FILTER_PREFIX).await() }
        catch (t: Throwable) { Log.w(TAG, "delete failed: ${t.message}") }
    }

    suspend fun sendMessage(path: String, payload: ByteArray, capability: String): Int {
        return try {
            val targets = capabilities.getCapability(capability, com.google.android.gms.wearable.CapabilityClient.FILTER_REACHABLE).await().nodes
            targets.forEach { messages.sendMessage(it.id, path, payload).await() }
            targets.size
        } catch (t: Throwable) { Log.w(TAG, "message $path failed: ${t.message}"); 0 }
    }

    suspend fun connectedNodes(): List<String> = try { nodes.connectedNodes.await().map { it.displayName } } catch (_: Throwable) { emptyList() }

    suspend fun peerHasApp(capability: String): Boolean = try {
        capabilities.getCapability(capability, com.google.android.gms.wearable.CapabilityClient.FILTER_REACHABLE).await().nodes.isNotEmpty()
    } catch (_: Throwable) { false }

    companion object {
        const val TAG = "MyozaSync"
        const val KEY_JSON = "json"
        const val KEY_LAMPORT = "l"

        fun decodeEvent(json: String): SessionEvent? = runCatching { MyozaWireJson.decodeLenient(SessionEvent.serializer(), json) }.getOrNull()

        /** Extracts events and today payloads from a DataEventBuffer (listener callbacks). */
        fun parse(buffer: DataEventBuffer): Pair<List<SessionEvent>, TodayPayload?> {
            val events = mutableListOf<SessionEvent>()
            var today: TodayPayload? = null
            buffer.forEach { ev ->
                if (ev.type != DataEvent.TYPE_CHANGED) return@forEach
                val path = ev.dataItem.uri.path ?: return@forEach
                val json = DataMapItem.fromDataItem(ev.dataItem).dataMap.getString(KEY_JSON) ?: return@forEach
                when {
                    path.startsWith(WearPaths.EVENT_PREFIX) -> decodeEvent(json)?.let(events::add)
                    path == WearPaths.TODAY -> today = runCatching { MyozaWireJson.decodeLenient(TodayPayload.serializer(), json) }.getOrNull()
                }
            }
            return events to today
        }
    }
}
