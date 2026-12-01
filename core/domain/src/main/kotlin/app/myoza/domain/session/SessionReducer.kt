package app.myoza.domain.session

import app.myoza.domain.session.SessionEvent.*

/**
 * Pure, deterministic fold of [SessionEvent]s into a [SessionState].
 *
 * Guarantees relied upon by sync:
 *  - Idempotent: an event id is applied at most once.
 *  - Order-independent delivery: [replay] sorts by [sessionEventOrder] so every device converges.
 *  - Never drops performed work: ending a session or starting another set never deletes sets.
 */
object SessionReducer {

    fun replay(events: Collection<SessionEvent>): SessionState? {
        val sorted = events.distinctBy { it.id }.sortedWith(sessionEventOrder)
        var state: SessionState? = null
        for (e in sorted) state = apply(state, e)
        return state
    }

    fun apply(state: SessionState?, e: SessionEvent): SessionState? {
        if (state == null) return if (e is Started) initial(e) else null
        if (e.id in state.appliedEventIds || e.sessionId != state.sessionId) return state
        val next = if (state.isEnded) applyAfterEnd(state, e) else applyLive(state, e)
        return next.copy(
            lastLamport = maxOf(next.lastLamport, e.lamport),
            appliedEventIds = next.appliedEventIds + e.id,
        )
    }

    private fun initial(e: Started): SessionState {
        val exercises = e.plan.exercises.mapIndexed { i, p ->
            ExerciseState(
                key = p.key, exerciseId = p.exerciseId, originalExerciseId = p.exerciseId,
                targets = p.sets, restSec = p.restSec, targetRir = p.targetRir, incrementKg = p.incrementKg,
                status = if (i == 0) ExerciseStatus.ACTIVE else ExerciseStatus.PENDING,
                order = i, secondsPerRep = p.secondsPerRep, machineId = p.machineId,
            )
        }
        return SessionState(
            sessionId = e.sessionId, plan = e.plan, startedAt = e.at,
            exercises = exercises, activeKey = exercises.firstOrNull()?.key,
            lastLamport = e.lamport, appliedEventIds = setOf(e.id),
        )
    }

    /** After the session ends only corrections are accepted, so history stays editable. */
    private fun applyAfterEnd(s: SessionState, e: SessionEvent): SessionState = when (e) {
        is SetConfirmed -> confirm(s, e)
        is SetObserved -> observe(s, e)
        is SetLogged -> logSet(s, e, startRest = false)
        is SetDeleted -> deleteSet(s, e.setId)
        is NoteAdded -> s.copy(notes = s.notes + e.text)
        is CardioEnded -> s.copy(cardio = cardioEnd(s, e))
        is WellnessEnded -> s.copy(wellness = s.wellness.copy(endedAt = s.wellness.endedAt ?: e.at, minutes = e.minutes ?: s.wellness.minutes))
        is WeighInRecorded -> s.copy(weighInKg = e.weightKg)
        is Discarded -> s.copy(discarded = true)
        else -> s
    }

    private fun applyLive(s: SessionState, e: SessionEvent): SessionState = when (e) {
        is Started -> s
        is StageChanged -> {
            val st = s.copy(stage = e.stage)
            if (e.stage == Stage.LIFTING && st.activeKey == null) advance(st, null) else st
        }
        is ExerciseSelected -> select(s, e.key)
        is ExercisePostponed -> {
            val maxOrder = s.exercises.maxOf { it.order }
            if (s.activeSetId != null && s.activeSet?.key == e.key) s else {
                val st = s.mapExercise(e.key) { it.copy(status = ExerciseStatus.POSTPONED, order = maxOrder + 1) }
                if (s.activeKey == e.key) advance(st.copy(activeKey = null), e.key) else st
            }
        }
        is ExerciseSkipped -> {
            if (s.activeSetId != null && s.activeSet?.key == e.key) s else {
                val st = s.mapExercise(e.key) { it.copy(status = ExerciseStatus.SKIPPED) }
                if (s.activeKey == e.key) advance(st.copy(activeKey = null), e.key) else st
            }
        }
        is ExerciseRestored -> s.mapExercise(e.key) {
            if (it.status == ExerciseStatus.SKIPPED || it.status == ExerciseStatus.DONE) it.copy(status = ExerciseStatus.PENDING) else it
        }.let { if (it.activeKey == null) advance(it, null) else it }
        is ExerciseSubstituted -> {
            val done = s.completedWorkingSets(e.key).size
            s.mapExercise(e.key) { ex ->
                ex.copy(
                    exerciseId = e.exerciseId,
                    machineId = null,
                    incrementKg = e.incrementKg ?: ex.incrementKg,
                    targets = ex.targets.mapIndexed { i, t -> if (i >= done) t.copy(weightKg = e.weightKg) else t },
                )
            }
        }
        is MachineChanged -> s.mapExercise(e.key) { it.copy(machineId = e.machineId, incrementKg = e.incrementKg ?: it.incrementKg) }
        is WeightChanged -> {
            val from = maxOf(e.fromSetIndex, s.nextSetIndex(e.key))
            s.mapExercise(e.key) { ex -> ex.copy(targets = ex.targets.mapIndexed { i, t -> if (i >= from) t.copy(weightKg = e.weightKg) else t }) }
                .let { st ->
                    // Keep the weight of a set that is currently being performed in sync too.
                    val active = st.activeSet
                    if (active != null && active.key == e.key && !active.confirmed) st.mapSet(active.setId) { it.copy(plannedWeightKg = e.weightKg) } else st
                }
        }
        is RepsChanged -> {
            val from = s.nextSetIndex(e.key)
            s.mapExercise(e.key) { ex -> ex.copy(targets = ex.targets.mapIndexed { i, t -> if (i >= from) t.copy(repMin = e.repMin, repMax = e.repMax) else t }) }
        }
        is RestConfigChanged -> s.mapExercise(e.key) { it.copy(restSec = e.restSec.coerceIn(0, 1800)) }
        is SetAdded -> {
            val ex = s.exercise(e.key)
            if (ex == null) s else {
                val template = ex.targets.lastOrNull() ?: SetTarget(null, 8, 12)
                val st = s.mapExercise(e.key) {
                    it.copy(
                        targets = it.targets + template.copy(weightKg = s.nextWeight(e.key) ?: template.weightKg),
                        status = if (it.status == ExerciseStatus.DONE || it.status == ExerciseStatus.SKIPPED) ExerciseStatus.PENDING else it.status,
                    )
                }
                if (st.activeKey == null || st.activeKey == e.key) select(st, e.key) else st
            }
        }
        is SetRemoved -> {
            val ex = s.exercise(e.key)
            val done = s.completedWorkingSets(e.key).size
            if (ex == null || ex.targets.size <= done || ex.targets.size <= 1 && done == 0) s else {
                val st = s.mapExercise(e.key) { it.copy(targets = it.targets.dropLast(1)) }
                if (st.remainingSets(e.key) == 0) completeExercise(st, e.key) else st
            }
        }
        is SetStarted -> startSet(s, e)
        is SetEnded -> endSet(s, e.setId, e.at, e)
        is SetConfirmed -> confirm(s, e)
        is SetObserved -> observe(s, e)
        is SetLogged -> logSet(s, e, startRest = true)
        is SetDeleted -> deleteSet(s, e.setId)
        is RestAdjusted -> {
            val end = s.restEndsAt
            if (end == null) {
                if (e.deltaSec > 0) s.copy(restStartedAt = e.at, restEndsAt = e.at + e.deltaSec * 1000L) else s
            } else {
                val newEnd = end + e.deltaSec * 1000L
                if (newEnd <= e.at) s.copy(restEndsAt = null, restStartedAt = null) else s.copy(restEndsAt = newEnd)
            }
        }
        is RestSkipped -> s.copy(restEndsAt = null, restStartedAt = null)
        is Paused -> if (s.pausedAt != null) s else s.copy(pausedAt = e.at)
        is Resumed -> resume(s, e.at)
        is CardioStarted -> {
            val ended = s.activeSetId?.let { endSet(s, it, e.at, null) } ?: s
            ended.copy(stage = Stage.CARDIO, cardio = ended.cardio.copy(startedAt = ended.cardio.startedAt ?: e.at), restEndsAt = null, restStartedAt = null)
        }
        is CardioEnded -> s.copy(cardio = cardioEnd(s, e), stage = if (s.stage == Stage.CARDIO) Stage.COOLDOWN else s.stage)
        is WellnessStarted -> s.copy(stage = Stage.WELLNESS, wellness = s.wellness.copy(startedAt = s.wellness.startedAt ?: e.at))
        is WellnessEnded -> {
            val start = s.wellness.startedAt
            val minutes = e.minutes ?: start?.let { (e.at - it) / 60_000.0 }
            s.copy(wellness = s.wellness.copy(endedAt = e.at, minutes = minutes))
        }
        is NoteAdded -> s.copy(notes = s.notes + e.text)
        is WeighInRecorded -> s.copy(weighInKg = e.weightKg)
        is Ended -> {
            val resumed = if (s.pausedAt != null) resume(s, e.at) else s
            val closed = resumed.activeSetId?.let { endSet(resumed, it, e.at, null) } ?: resumed
            val cardio = if (closed.cardio.startedAt != null && closed.cardio.endedAt == null)
                closed.cardio.copy(endedAt = e.at, minutes = (e.at - closed.cardio.startedAt) / 60_000.0) else closed.cardio
            val wellness = if (closed.wellness.startedAt != null && closed.wellness.endedAt == null)
                closed.wellness.copy(endedAt = e.at, minutes = (e.at - closed.wellness.startedAt) / 60_000.0) else closed.wellness
            closed.copy(
                endedAt = e.at, endedEarly = e.early, stage = Stage.SUMMARY,
                restEndsAt = null, restStartedAt = null, cardio = cardio, wellness = wellness,
            )
        }
        is Discarded -> s.copy(discarded = true)
    }

    // ------------------------------------------------------------------ helpers

    private fun cardioEnd(s: SessionState, e: CardioEnded): CardioState {
        val start = s.cardio.startedAt
        val minutes = e.minutes ?: start?.let { (e.at - it) / 60_000.0 } ?: s.cardio.minutes
        return s.cardio.copy(
            endedAt = s.cardio.endedAt ?: e.at, minutes = minutes,
            avgRpm = e.avgRpm ?: s.cardio.avgRpm, avgHr = e.avgHr ?: s.cardio.avgHr, maxHr = e.maxHr ?: s.cardio.maxHr,
            distanceKm = e.distanceKm ?: s.cardio.distanceKm, kcal = e.kcal ?: s.cardio.kcal, difficulty = e.difficulty ?: s.cardio.difficulty,
        )
    }

    private fun resume(s: SessionState, at: Long): SessionState {
        val p = s.pausedAt ?: return s
        val delta = (at - p).coerceAtLeast(0)
        return s.copy(
            pausedAt = null, pausedTotalMs = s.pausedTotalMs + delta,
            restEndsAt = s.restEndsAt?.plus(delta),
        )
    }

    private fun select(s: SessionState, key: String): SessionState {
        if (s.activeSetId != null) return s
        val target = s.exercise(key) ?: return s
        val exercises = s.exercises.map {
            when {
                it.key == key -> it.copy(status = ExerciseStatus.ACTIVE)
                it.status == ExerciseStatus.ACTIVE -> it.copy(status = if (s.remainingSets(it.key) == 0 && s.completedWorkingSets(it.key).isNotEmpty()) ExerciseStatus.DONE else ExerciseStatus.PENDING)
                else -> it
            }
        }
        val stage = if (s.stage.ordinal < Stage.LIFTING.ordinal) Stage.LIFTING else s.stage
        return s.copy(exercises = exercises, activeKey = target.key, stage = stage)
    }

    /** Pick the next pending exercise (by order), skipping [exclude] unless it is the only one left. */
    private fun advance(s: SessionState, exclude: String?): SessionState {
        val candidates = s.exercises
            .filter { it.status == ExerciseStatus.PENDING || it.status == ExerciseStatus.POSTPONED }
            .sortedBy { it.order }
        val next = candidates.firstOrNull { it.key != exclude } ?: candidates.firstOrNull()
        return if (next == null) s.copy(activeKey = null)
        else s.copy(activeKey = next.key, exercises = s.exercises.map { if (it.key == next.key) it.copy(status = ExerciseStatus.ACTIVE) else it })
    }

    private fun completeExercise(s: SessionState, key: String): SessionState {
        val st = s.mapExercise(key) { it.copy(status = ExerciseStatus.DONE) }
        return if (st.activeKey == key) advance(st.copy(activeKey = null), key) else st
    }

    private fun startSet(s: SessionState, e: SetStarted): SessionState {
        if (s.activeSetId != null || s.sets.any { it.setId == e.setId }) return s
        if (s.exercise(e.key) == null) return s
        var st = if (s.pausedAt != null) resume(s, e.at) else s
        if (st.activeKey != e.key) st = select(st, e.key)
        val kind = if (e.kind == SetKind.WORKING && st.remainingSets(e.key) == 0) SetKind.EXTRA else e.kind
        val ex = st.exercise(e.key)!!
        val set = LoggedSet(
            setId = e.setId, key = e.key, exerciseId = ex.exerciseId, kind = kind,
            startedAt = e.at, endedAt = null, plannedWeightKg = e.weightKg ?: st.nextWeight(e.key),
            origin = e.origin, machineId = ex.machineId,
        )
        val stage = if (kind != SetKind.WARMUP && st.stage.ordinal < Stage.LIFTING.ordinal) Stage.LIFTING
        else if (kind == SetKind.WARMUP && st.stage.ordinal < Stage.WARMUP.ordinal) Stage.WARMUP else st.stage
        return st.copy(
            sets = st.sets + set, activeSetId = e.setId, restEndsAt = null, restStartedAt = null, restKey = null,
            stage = stage,
            exercises = st.exercises.map { if (it.key == e.key) it.copy(status = ExerciseStatus.ACTIVE) else it },
        )
    }

    private fun endSet(s: SessionState, setId: String, at: Long, e: SetEnded?): SessionState {
        if (s.activeSetId != setId) return s
        val set = s.sets.first { it.setId == setId }
        val ended = s.mapSet(setId) {
            it.copy(
                endedAt = at, sensorReps = e?.sensorReps ?: it.sensorReps, sensorConfidence = e?.sensorConfidence ?: it.sensorConfidence,
                avgHr = e?.avgHr ?: it.avgHr, maxHr = e?.maxHr ?: it.maxHr,
            )
        }.copy(activeSetId = null)
        val ex = ended.exercise(set.key)!!
        val restSec = if (set.kind == SetKind.WARMUP) minOf(ex.restSec, 60) else ex.restSec
        val withRest = ended.copy(restStartedAt = at, restEndsAt = at + restSec * 1000L, restKey = set.key)
        return if (set.kind != SetKind.WARMUP && withRest.remainingSets(set.key) == 0) completeExercise(withRest, set.key) else withRest
    }

    private fun confirm(s: SessionState, e: SetConfirmed): SessionState {
        if (s.sets.none { it.setId == e.setId }) return s
        val st = if (s.activeSetId == e.setId) endSet(s, e.setId, e.at, null) else s
        return st.mapSet(e.setId) {
            it.copy(
                reps = e.reps.coerceIn(0, 500), weightKg = e.weightKg, difficulty = e.difficulty?.coerceIn(1, 5),
                discomfort = e.discomfort, notes = e.notes ?: it.notes, confirmed = true,
                endedAt = it.endedAt ?: e.at,
            )
        }
    }

    private fun observe(s: SessionState, e: SetObserved): SessionState = s.mapSet(e.setId) {
        it.copy(
            sensorReps = e.sensorReps ?: it.sensorReps, sensorConfidence = e.sensorConfidence ?: it.sensorConfidence,
            avgHr = e.avgHr ?: it.avgHr, maxHr = e.maxHr ?: it.maxHr,
        )
    }

    private fun logSet(s: SessionState, e: SetLogged, startRest: Boolean): SessionState {
        if (s.sets.any { it.setId == e.setId } || s.exercise(e.key) == null) return s
        val ex = s.exercise(e.key)!!
        val kind = if (e.kind == SetKind.WORKING && s.remainingSets(e.key) == 0) SetKind.EXTRA else e.kind
        val set = LoggedSet(
            setId = e.setId, key = e.key, exerciseId = ex.exerciseId, kind = kind, startedAt = null, endedAt = e.at,
            plannedWeightKg = e.weightKg, reps = e.reps, weightKg = e.weightKg, difficulty = e.difficulty,
            discomfort = e.discomfort, notes = e.notes, confirmed = true, origin = e.origin, machineId = ex.machineId,
        )
        var st = s.copy(sets = s.sets + set)
        if (startRest && s.activeSetId == null) st = st.copy(restStartedAt = e.at, restEndsAt = e.at + ex.restSec * 1000L, restKey = e.key)
        return if (!s.isEnded && kind != SetKind.WARMUP && st.remainingSets(e.key) == 0 && ex.status != ExerciseStatus.DONE) completeExercise(st, e.key) else st
    }

    private fun deleteSet(s: SessionState, setId: String): SessionState {
        val set = s.sets.firstOrNull { it.setId == setId } ?: return s
        val st = s.copy(sets = s.sets.filterNot { it.setId == setId }, activeSetId = if (s.activeSetId == setId) null else s.activeSetId)
        val ex = st.exercise(set.key) ?: return st
        return if (ex.status == ExerciseStatus.DONE && st.remainingSets(set.key) > 0) {
            st.mapExercise(set.key) { it.copy(status = if (st.activeKey == set.key) ExerciseStatus.ACTIVE else ExerciseStatus.PENDING) }
        } else st
    }

    private inline fun SessionState.mapExercise(key: String, f: (ExerciseState) -> ExerciseState) =
        copy(exercises = exercises.map { if (it.key == key) f(it) else it })

    private inline fun SessionState.mapSet(setId: String, f: (LoggedSet) -> LoggedSet) =
        copy(sets = sets.map { if (it.setId == setId) f(it) else it })
}
