package app.myoza.sync

import android.util.Log
import app.myoza.data.repo.SessionRepository
import app.myoza.domain.session.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The single entry point for changing a live workout on a device (phone or watch).
 * Every action becomes a [SessionEvent], is persisted locally first (so nothing is lost if the
 * other device is unreachable), then published to the paired device.
 */
class WorkoutController(
    private val repo: SessionRepository,
    private val sync: WearSync,
    val origin: Origin,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val commands = SessionCommands(origin, clock)
    private val peerCapability = if (origin == Origin.WATCH) WearPaths.CAP_PHONE else WearPaths.CAP_WATCH
    private val publishLock = Mutex()
    private var lamportLoaded = false

    val active: Flow<SessionState?> = repo.activeState

    private suspend fun ensureLamport() {
        if (!lamportLoaded) { commands.observe(repo.maxLamport()); lamportLoaded = true }
    }

    suspend fun state(): SessionState? = repo.activeSession()?.let { repo.state(it.sessionId) }

    /** Persist locally, then publish. Returns the resulting state. */
    suspend fun dispatch(build: (SessionCommands) -> SessionEvent): SessionState? {
        ensureLamport()
        val e = build(commands)
        // Callers are often UI coroutines that get cancelled as soon as the new state recomposes the
        // screen; persisting + scheduling the publish must survive that, or the peer only hears about
        // the event from the periodic retry (seen as ~25 s confirm latency on the watch).
        withContext(NonCancellable) {
            repo.append(listOf(e))
            scope.launch { sync.sendEventFast(e, peerCapability) }
            scope.launch { publishPending() }
        }
        return repo.state(e.sessionId)
    }

    /** Events received from the paired device. */
    suspend fun onRemote(events: List<SessionEvent>) {
        if (events.isEmpty()) return
        ensureLamport()
        commands.observe(events.maxOf { it.lamport })
        repo.append(events, fromRemote = true)
    }

    /** Pushes any locally stored events that were not yet handed to the Data Layer. */
    suspend fun publishPending() = publishLock.withLock {
        val pending = repo.unsynced()
        if (pending.isEmpty()) return@withLock
        val ok = sync.publishEvents(pending)
        repo.markSynced(ok)
        Log.i(WearSync.TAG, "published ${ok.size}/${pending.size} events")
        if (ok.size < pending.size) Log.w(WearSync.TAG, "${pending.size - ok.size} events pending publish")
    }

    /** Pulls every replicated event (recovers from missed listener callbacks). */
    suspend fun reconcile() {
        onRemote(sync.readAllEvents())
        publishPending()
    }

    // ---------------------------------------------------------------- convenience actions

    suspend fun start(plan: SessionPlan) = dispatch { it.start(plan) }

    suspend fun startSet(kind: SetKind = SetKind.WORKING): SessionState? {
        val s = state() ?: return null
        if (s.activeSetId != null) return s
        val key = s.activeKey ?: return s
        val weight = if (kind == SetKind.WARMUP) null else s.nextWeight(key)
        return dispatch { it.startSet(s.sessionId, key, kind, weight) }
    }

    suspend fun endSet(sensorReps: Int? = null, confidence: Double? = null, avgHr: Int? = null, maxHr: Int? = null): SessionState? {
        val s = state() ?: return null
        val setId = s.activeSetId ?: return s
        return dispatch { it.endSet(s.sessionId, setId, sensorReps, confidence, avgHr, maxHr) }
    }

    suspend fun confirm(setId: String, reps: Int, weightKg: Double?, difficulty: Int?, discomfort: Discomfort = Discomfort.NONE, notes: String? = null): SessionState? {
        val s = state() ?: repo.state(findSession(setId) ?: return null) ?: return null
        return dispatch { it.confirm(s.sessionId, setId, reps, weightKg, difficulty, discomfort, notes) }
    }

    private suspend fun findSession(@Suppress("UNUSED_PARAMETER") setId: String): String? = repo.activeSession()?.sessionId

    suspend fun act(f: (SessionCommands, String) -> SessionEvent): SessionState? {
        val s = state() ?: return null
        return dispatch { f(it, s.sessionId) }
    }
}
