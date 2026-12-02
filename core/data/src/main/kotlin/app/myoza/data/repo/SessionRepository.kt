package app.myoza.data.repo

import app.myoza.domain.compat.decodeLenient
import app.myoza.data.db.SessionDao
import app.myoza.data.db.SessionEntity
import app.myoza.data.db.SessionEventEntity
import app.myoza.data.db.SetRecordEntity
import app.myoza.domain.MyozaJson
import app.myoza.domain.progression.Exposure
import app.myoza.domain.progression.ExposureSet
import app.myoza.domain.session.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Persists the append-only workout event log and maintains derived projections
 * (session rows and per-set records). All writes go through [append].
 */
class SessionRepository(private val dao: SessionDao) {
    private val mutex = Mutex()

    /** Emits the events that were newly stored (deduplicated), for sync fan-out. */
    private val _newEvents = MutableSharedFlow<List<SessionEvent>>(extraBufferCapacity = 64)
    val newEvents: SharedFlow<List<SessionEvent>> = _newEvents

    fun encode(e: SessionEvent): String = MyozaJson.encodeToString(SessionEvent.serializer(), e)
    fun decode(json: String): SessionEvent = MyozaJson.decodeLenient(SessionEvent.serializer(), json)
    /** Events of a type this build does not know (written by a newer version) are skipped, never fatal; the raw row is kept. */
    fun decodeOrNull(json: String): SessionEvent? = runCatching { decode(json) }.getOrNull()

    suspend fun append(vararg events: SessionEvent): List<SessionEvent> = append(events.toList())

    /**
     * Stores events (ignoring duplicates) and refreshes projections for affected sessions.
     * @param fromRemote true when events arrived from the paired device (already synced there).
     */
    suspend fun append(events: List<SessionEvent>, fromRemote: Boolean = false): List<SessionEvent> = mutex.withLock {
        if (events.isEmpty()) return emptyList()
        val rows = events.map { SessionEventEntity(it.id, it.sessionId, it.lamport, it.origin.name, it.at, encode(it), synced = fromRemote) }
        val results = dao.insertEvents(rows)
        val inserted = events.filterIndexed { i, _ -> results[i] != -1L }
        inserted.map { it.sessionId }.distinct().forEach { refresh(it) }
        if (inserted.isNotEmpty()) _newEvents.tryEmit(inserted)
        inserted
    }

    suspend fun events(sessionId: String): List<SessionEvent> = dao.events(sessionId).mapNotNull { decodeOrNull(it.json) }
    suspend fun state(sessionId: String): SessionState? = SessionReducer.replay(events(sessionId))
    suspend fun maxLamport(): Long = dao.maxLamport() ?: 0L
    suspend fun unsynced(): List<SessionEvent> = dao.unsynced().mapNotNull { decodeOrNull(it.json) }
    suspend fun markSynced(ids: List<String>) { if (ids.isNotEmpty()) dao.markSynced(ids) }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeState: Flow<SessionState?> = dao.observeActive().map { it?.sessionId }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null) flowOf(null) else dao.observeEvents(id).map { rows -> SessionReducer.replay(rows.mapNotNull { decodeOrNull(it.json) }) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeState(sessionId: String): Flow<SessionState?> = dao.observeEvents(sessionId).map { rows -> SessionReducer.replay(rows.mapNotNull { decodeOrNull(it.json) }) }

    suspend fun activeSession(): SessionEntity? = dao.active()
    val completedSessions: Flow<List<SessionEntity>> = dao.observeCompleted()
    suspend fun completed(): List<SessionEntity> = dao.completed()
    suspend fun session(id: String) = dao.session(id)
    fun observeSession(id: String) = dao.observeSession(id)
    suspend fun completedCount(programmeId: String) = dao.completedCount(programmeId)
    suspend fun completedBetween(from: LocalDate, to: LocalDate) = dao.completedBetween(from.toString(), to.toString())
    val allSets: Flow<List<SetRecordEntity>> = dao.observeAllSets()
    suspend fun setsForSession(id: String) = dao.setsForSession(id)
    suspend fun allSets() = dao.allSets()

    suspend fun saveSummary(sessionId: String, json: String) {
        dao.session(sessionId)?.let { dao.upsertSession(it.copy(summaryJson = json)) }
    }

    /** Rebuilds session row + set projection from the event log. */
    suspend fun refresh(sessionId: String) {
        val state = state(sessionId) ?: return
        val status = when {
            state.discarded -> "DISCARDED"
            state.endedAt != null -> "COMPLETED"
            else -> "ACTIVE"
        }
        val existing = dao.session(sessionId)
        val epochDay = LocalDate.parse(state.plan.date).toEpochDay()
        val records = state.sets.filter { it.endedAt != null }.mapIndexed { i, s ->
            SetRecordEntity(
                setId = s.setId, sessionId = sessionId, epochDay = epochDay, exerciseKey = s.key, exerciseId = s.exerciseId,
                machineId = s.machineId, kind = s.kind.name, ordinal = i, weightKg = s.weightKg ?: s.plannedWeightKg,
                reps = s.reps ?: s.sensorReps ?: 0, difficulty = s.difficulty, discomfort = s.discomfort.name,
                startedAt = s.startedAt, endedAt = s.endedAt, sensorReps = s.sensorReps, avgHr = s.avgHr, maxHr = s.maxHr, notes = s.notes,
            )
        }
        dao.replaceSets(sessionId, records)
        val working = records.filter { it.kind != SetKind.WARMUP.name }
        dao.upsertSession(
            SessionEntity(
                sessionId = sessionId, date = state.plan.date, workoutId = state.plan.workoutId, workoutName = state.plan.workoutName,
                programmeId = state.plan.programmeId, programmeVersion = state.plan.programmeVersion, status = status,
                startedAt = state.startedAt, endedAt = state.endedAt,
                completedSets = working.size, plannedSets = state.exercises.sumOf { it.targets.size },
                volumeKg = working.sumOf { (it.weightKg ?: 0.0) * it.reps },
                durationMin = (state.elapsedMs(state.endedAt ?: System.currentTimeMillis()) / 60_000).toInt(),
                cardioMin = state.cardio.minutes,
                summaryJson = existing?.summaryJson,
            ),
        )
    }

    /** Past exposures of an exercise (most recent first), optionally excluding a session. */
    suspend fun exposures(exerciseId: String, excludeSessionId: String? = null, limit: Int = 8): List<Exposure> =
        dao.setsForExercise(exerciseId)
            .filter { it.sessionId != excludeSessionId && it.kind != SetKind.WARMUP.name }
            .groupBy { it.sessionId }
            .values
            .sortedByDescending { it.first().epochDay * 10_000_000_000L + (it.first().startedAt ?: it.first().endedAt ?: 0L) / 1000 }
            .take(limit)
            .map { sets ->
                Exposure(sets.first().epochDay, sets.first().machineId, sets.sortedBy { it.ordinal }.map { ExposureSet(it.weightKg, it.reps, it.difficulty, it.discomfort != Discomfort.NONE.name, (it.endedAt ?: 0) - (it.startedAt ?: it.endedAt ?: 0)) })
            }

    suspend fun previous(exerciseId: String, excludeSessionId: String? = null): PreviousPerformance? {
        val sets = dao.setsForExercise(exerciseId).filter { it.sessionId != excludeSessionId && it.kind != SetKind.WARMUP.name }
        val lastSession = sets.maxByOrNull { it.epochDay * 10_000_000_000L + (it.endedAt ?: 0L) / 1000 }?.sessionId ?: return null
        val chosen = sets.filter { it.sessionId == lastSession }.sortedBy { it.ordinal }
        return PreviousPerformance(LocalDate.ofEpochDay(chosen.first().epochDay).toString(), chosen.map { PreviousSet(it.weightKg, it.reps, it.difficulty) })
    }

    suspend fun allEvents(): List<SessionEventEntity> = dao.allEvents()
    suspend fun allSessions(): List<SessionEntity> = dao.allSessions()
}
