package app.myoza.domain.session

import kotlinx.serialization.Serializable

@Serializable
enum class ExerciseStatus { PENDING, ACTIVE, POSTPONED, SKIPPED, DONE }

@Serializable
data class ExerciseState(
    val key: String,
    val exerciseId: String,
    /** Original exercise id if substituted. */
    val originalExerciseId: String,
    val targets: List<SetTarget>,
    val restSec: Int,
    val targetRir: Int,
    val incrementKg: Double,
    val status: ExerciseStatus,
    /** Order used to pick the next exercise; postponing moves it to the end. */
    val order: Int,
    val secondsPerRep: Double,
    val machineId: String? = null,
)

@Serializable
data class LoggedSet(
    val setId: String,
    val key: String,
    val exerciseId: String,
    val kind: SetKind,
    val startedAt: Long?,
    val endedAt: Long?,
    val plannedWeightKg: Double?,
    val reps: Int? = null,
    val weightKg: Double? = null,
    val difficulty: Int? = null,
    val discomfort: Discomfort = Discomfort.NONE,
    val notes: String? = null,
    val sensorReps: Int? = null,
    val sensorConfidence: Double? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    val confirmed: Boolean = false,
    val origin: Origin = Origin.PHONE,
    val machineId: String? = null,
) {
    val durationMs: Long? get() = if (startedAt != null && endedAt != null) endedAt - startedAt else null
}

@Serializable
data class CardioState(
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val minutes: Double? = null,
    val avgRpm: Int? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    val distanceKm: Double? = null,
    val kcal: Int? = null,
    val difficulty: Int? = null,
)

@Serializable
data class WellnessState(val startedAt: Long? = null, val endedAt: Long? = null, val minutes: Double? = null)

@Serializable
data class SessionState(
    val sessionId: String,
    val plan: SessionPlan,
    val startedAt: Long,
    val stage: Stage = Stage.PREPARE,
    val exercises: List<ExerciseState>,
    val sets: List<LoggedSet> = emptyList(),
    val activeKey: String? = null,
    /** Set currently being performed. */
    val activeSetId: String? = null,
    val restStartedAt: Long? = null,
    val restEndsAt: Long? = null,
    /** Key whose rest is running (the exercise of the last ended set). */
    val restKey: String? = null,
    val pausedAt: Long? = null,
    val pausedTotalMs: Long = 0,
    val cardio: CardioState = CardioState(),
    val wellness: WellnessState = WellnessState(),
    val weighInKg: Double? = null,
    val notes: List<String> = emptyList(),
    val endedAt: Long? = null,
    val endedEarly: Boolean = false,
    val discarded: Boolean = false,
    val lastLamport: Long = 0,
    val appliedEventIds: Set<String> = emptySet(),
) {
    val isEnded get() = endedAt != null || discarded
    val isPaused get() = pausedAt != null
    val activeSet: LoggedSet? get() = activeSetId?.let { id -> sets.firstOrNull { it.setId == id } }
    val activeExercise: ExerciseState? get() = activeKey?.let { k -> exercises.firstOrNull { it.key == k } }

    fun exercise(key: String) = exercises.firstOrNull { it.key == key }

    /** Sets that ended but still need reps/difficulty confirmation. */
    val awaitingConfirmation: List<LoggedSet> get() = sets.filter { it.endedAt != null && !it.confirmed }

    fun completedWorkingSets(key: String): List<LoggedSet> =
        sets.filter { it.key == key && it.kind != SetKind.WARMUP && it.endedAt != null }

    fun remainingSets(key: String): Int {
        val ex = exercise(key) ?: return 0
        return (ex.targets.size - completedWorkingSets(key).size).coerceAtLeast(0)
    }

    /** Index (0-based) of the next working set for [key]. */
    fun nextSetIndex(key: String): Int = completedWorkingSets(key).size

    fun nextTarget(key: String): SetTarget? {
        val ex = exercise(key) ?: return null
        val idx = nextSetIndex(key)
        return ex.targets.getOrNull(idx) ?: ex.targets.lastOrNull()
    }

    /**
     * Weight to pre-fill for the next set: explicit plan for that set, otherwise carry forward the
     * weight actually used in the previous set of this exercise.
     */
    fun nextWeight(key: String): Double? {
        val ex = exercise(key) ?: return null
        val idx = nextSetIndex(key)
        val planned = ex.targets.getOrNull(idx)?.weightKg
        val lastUsed = completedWorkingSets(key).lastOrNull()?.let { it.weightKg ?: it.plannedWeightKg }
        return planned ?: lastUsed ?: ex.targets.firstOrNull()?.weightKg
    }

    fun restRemainingMs(now: Long): Long? {
        val end = restEndsAt ?: return null
        val effectiveNow = pausedAt ?: now
        return (end - effectiveNow).coerceAtLeast(0)
    }

    val upNext: List<ExerciseState>
        get() = exercises.filter { it.status == ExerciseStatus.PENDING || it.status == ExerciseStatus.POSTPONED || it.status == ExerciseStatus.ACTIVE }
            .sortedBy { it.order }

    val totalPlannedWorkingSets: Int get() = exercises.filter { it.status != ExerciseStatus.SKIPPED }.sumOf { it.targets.size }
    val totalCompletedWorkingSets: Int get() = sets.count { it.kind != SetKind.WARMUP && it.endedAt != null }
    val liftingComplete: Boolean get() = exercises.all { it.status == ExerciseStatus.DONE || it.status == ExerciseStatus.SKIPPED }

    fun elapsedMs(now: Long): Long {
        val end = endedAt ?: pausedAt ?: now
        return (end - startedAt - pausedTotalMs).coerceAtLeast(0)
    }

    /** Rough estimate of the remaining minutes (lifting + cardio + cooldown, optional wellness excluded). */
    fun estimatedRemainingMs(now: Long): Long {
        if (isEnded) return 0
        var ms = 0L
        val transitionMs = 60_000L
        for (ex in exercises) {
            if (ex.status == ExerciseStatus.DONE || ex.status == ExerciseStatus.SKIPPED) continue
            val remaining = remainingSets(ex.key)
            if (remaining == 0) continue
            val reps = ex.targets.firstOrNull()?.let { (it.repMin + it.repMax) / 2.0 } ?: 10.0
            val setMs = (reps * ex.secondsPerRep * 1000).toLong() + 10_000L
            ms += remaining * setMs + (remaining - 1).coerceAtLeast(0) * ex.restSec * 1000L + transitionMs
        }
        restRemainingMs(now)?.let { ms += it }
        if (cardio.endedAt == null) {
            val cardioMin = plan.cardio?.totalMinutes ?: 0
            val done = cardio.startedAt?.let { ((pausedAt ?: now) - it) / 60_000.0 } ?: 0.0
            ms += ((cardioMin - done).coerceAtLeast(0.0) * 60_000).toLong()
        }
        if (stage.ordinal < Stage.WELLNESS.ordinal) ms += plan.cooldownMinutes * 60_000L
        return ms
    }
}
