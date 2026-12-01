package app.myoza.domain.session

import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Factory for [SessionEvent]s on one device. Keeps a Lamport clock that must be bumped with every
 * event observed from the other device ([observe]).
 */
class SessionCommands(
    private val origin: Origin,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val lamport = AtomicLong(0)

    fun observe(seen: Long) { lamport.updateAndGet { maxOf(it, seen) } }
    private fun tick(): Long = lamport.incrementAndGet()

    private inline fun <T> ev(build: (id: String, at: Long, l: Long) -> T): T = build(newId(), clock(), tick())

    fun start(plan: SessionPlan) = ev { id, at, l -> SessionEvent.Started(id, plan.sessionId, at, l, origin, plan) }
    fun stage(sid: String, stage: Stage) = ev { id, at, l -> SessionEvent.StageChanged(id, sid, at, l, origin, stage) }
    fun select(sid: String, key: String) = ev { id, at, l -> SessionEvent.ExerciseSelected(id, sid, at, l, origin, key) }
    fun postpone(sid: String, key: String, reason: String? = null) = ev { id, at, l -> SessionEvent.ExercisePostponed(id, sid, at, l, origin, key, reason) }
    fun skip(sid: String, key: String) = ev { id, at, l -> SessionEvent.ExerciseSkipped(id, sid, at, l, origin, key) }
    fun restore(sid: String, key: String) = ev { id, at, l -> SessionEvent.ExerciseRestored(id, sid, at, l, origin, key) }
    fun substitute(sid: String, key: String, exerciseId: String, weightKg: Double?, incrementKg: Double?) =
        ev { id, at, l -> SessionEvent.ExerciseSubstituted(id, sid, at, l, origin, key, exerciseId, weightKg, incrementKg) }
    fun machine(sid: String, key: String, machineId: String?, incrementKg: Double?) = ev { id, at, l -> SessionEvent.MachineChanged(id, sid, at, l, origin, key, machineId, incrementKg) }
    fun weight(sid: String, key: String, kg: Double?, fromSet: Int = 0) = ev { id, at, l -> SessionEvent.WeightChanged(id, sid, at, l, origin, key, kg, fromSet) }
    fun reps(sid: String, key: String, min: Int, max: Int) = ev { id, at, l -> SessionEvent.RepsChanged(id, sid, at, l, origin, key, min, max) }
    fun restConfig(sid: String, key: String, sec: Int) = ev { id, at, l -> SessionEvent.RestConfigChanged(id, sid, at, l, origin, key, sec) }
    fun addSet(sid: String, key: String) = ev { id, at, l -> SessionEvent.SetAdded(id, sid, at, l, origin, key) }
    fun removeSet(sid: String, key: String) = ev { id, at, l -> SessionEvent.SetRemoved(id, sid, at, l, origin, key) }
    fun startSet(sid: String, key: String, kind: SetKind = SetKind.WORKING, weightKg: Double? = null, setId: String = newId()) =
        ev { id, at, l -> SessionEvent.SetStarted(id, sid, at, l, origin, key, setId, kind, weightKg) }
    fun endSet(sid: String, setId: String, sensorReps: Int? = null, confidence: Double? = null, avgHr: Int? = null, maxHr: Int? = null) =
        ev { id, at, l -> SessionEvent.SetEnded(id, sid, at, l, origin, setId, sensorReps, confidence, avgHr, maxHr) }
    fun observe(sid: String, setId: String, sensorReps: Int?, confidence: Double?, avgHr: Int?, maxHr: Int?) =
        ev { id, at, l -> SessionEvent.SetObserved(id, sid, at, l, origin, setId, sensorReps, confidence, avgHr, maxHr) }
    fun confirm(sid: String, setId: String, reps: Int, weightKg: Double?, difficulty: Int?, discomfort: Discomfort = Discomfort.NONE, notes: String? = null) =
        ev { id, at, l -> SessionEvent.SetConfirmed(id, sid, at, l, origin, setId, reps, weightKg, difficulty, discomfort, notes) }
    fun logSet(sid: String, key: String, kind: SetKind, reps: Int, weightKg: Double?, difficulty: Int?, notes: String? = null) =
        ev { id, at, l -> SessionEvent.SetLogged(id, sid, at, l, origin, key, newId(), kind, reps, weightKg, difficulty, Discomfort.NONE, notes) }
    fun deleteSet(sid: String, setId: String) = ev { id, at, l -> SessionEvent.SetDeleted(id, sid, at, l, origin, setId) }
    fun adjustRest(sid: String, deltaSec: Int) = ev { id, at, l -> SessionEvent.RestAdjusted(id, sid, at, l, origin, deltaSec) }
    fun skipRest(sid: String) = ev { id, at, l -> SessionEvent.RestSkipped(id, sid, at, l, origin) }
    fun pause(sid: String) = ev { id, at, l -> SessionEvent.Paused(id, sid, at, l, origin) }
    fun resume(sid: String) = ev { id, at, l -> SessionEvent.Resumed(id, sid, at, l, origin) }
    fun cardioStart(sid: String) = ev { id, at, l -> SessionEvent.CardioStarted(id, sid, at, l, origin) }
    fun cardioEnd(sid: String, minutes: Double? = null, avgRpm: Int? = null, avgHr: Int? = null, maxHr: Int? = null, distanceKm: Double? = null, kcal: Int? = null, difficulty: Int? = null) =
        ev { id, at, l -> SessionEvent.CardioEnded(id, sid, at, l, origin, minutes, avgRpm, avgHr, maxHr, distanceKm, kcal, difficulty) }
    fun wellnessStart(sid: String) = ev { id, at, l -> SessionEvent.WellnessStarted(id, sid, at, l, origin) }
    fun wellnessEnd(sid: String, minutes: Double? = null) = ev { id, at, l -> SessionEvent.WellnessEnded(id, sid, at, l, origin, minutes) }
    fun note(sid: String, text: String) = ev { id, at, l -> SessionEvent.NoteAdded(id, sid, at, l, origin, text) }
    fun weighIn(sid: String, kg: Double, measurementId: String?) = ev { id, at, l -> SessionEvent.WeighInRecorded(id, sid, at, l, origin, kg, measurementId) }
    fun end(sid: String, early: Boolean) = ev { id, at, l -> SessionEvent.Ended(id, sid, at, l, origin, early) }
    fun discard(sid: String) = ev { id, at, l -> SessionEvent.Discarded(id, sid, at, l, origin) }
}
