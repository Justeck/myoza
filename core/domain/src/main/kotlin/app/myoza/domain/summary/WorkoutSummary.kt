package app.myoza.domain.summary

import app.myoza.domain.progression.Exposure
import app.myoza.domain.progression.ExposureSet
import app.myoza.domain.progression.ProgressionEngine
import app.myoza.domain.progression.ProgressionInput
import app.myoza.domain.progression.Recommendation
import app.myoza.domain.session.Discomfort
import app.myoza.domain.session.ExerciseStatus
import app.myoza.domain.session.SessionState
import app.myoza.domain.session.SetKind
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class SetFact(val weightKg: Double?, val reps: Int, val difficulty: Int?, val kind: SetKind, val durationSec: Int?, val sensorReps: Int? = null, val avgHr: Int? = null)

@Serializable
data class ExerciseFact(
    val key: String,
    val exerciseId: String,
    val status: ExerciseStatus,
    val plannedSets: Int,
    val sets: List<SetFact>,
    val volumeKg: Double,
    val bestE1rm: Double?,
    val previousBestE1rm: Double?,
    val previousVolumeKg: Double?,
    val isPersonalRecord: Boolean,
    val avgDifficulty: Double?,
    val discomfort: Boolean,
    val next: Recommendation?,
    val substitutedFrom: String? = null,
) {
    val trend: Trend get() = when {
        previousBestE1rm == null || bestE1rm == null -> Trend.NEW
        bestE1rm > previousBestE1rm * 1.01 -> Trend.UP
        bestE1rm < previousBestE1rm * 0.97 -> Trend.DOWN
        else -> Trend.SAME
    }
}

@Serializable
enum class Trend { UP, SAME, DOWN, NEW }

@Serializable
data class WorkoutSummary(
    val sessionId: String,
    val date: String,
    val workoutName: String,
    val durationMin: Int,
    val liftingMin: Int?,
    val completedSets: Int,
    val plannedSets: Int,
    val completionPct: Int,
    val totalVolumeKg: Double,
    val avgDifficulty: Double?,
    val exercises: List<ExerciseFact>,
    val personalRecords: List<String>,
    val improved: List<String>,
    val declined: List<String>,
    val skipped: List<String>,
    val cardioMinutes: Double?,
    val cardioAvgRpm: Int?,
    val cardioAvgHr: Int?,
    val saunaMinutes: Double?,
    val weighInKg: Double?,
    val endedEarly: Boolean,
    val adaptationSession: Int?,
    val notes: List<String>,
    val takeaway: Takeaway,
)

@Serializable
enum class Takeaway { FIRST_SESSION, NEW_RECORDS, SOLID_PROGRESS, CONSISTENCY, EARLY_FINISH, HIGH_EFFORT, DISCOMFORT, CALIBRATION }

object WorkoutSummarizer {

    fun summarize(
        s: SessionState,
        /** Previous exposures (most recent first), NOT including this session. */
        history: (exerciseId: String) -> List<Exposure>,
        increment: (key: String) -> Double,
        repRange: (key: String) -> Pair<Int, Int>,
        isFirstSession: Boolean,
    ): WorkoutSummary {
        val facts = s.exercises.map { ex ->
            val sets = s.sets.filter { it.key == ex.key && it.endedAt != null }
            val working = sets.filter { it.kind != SetKind.WARMUP }
            val setFacts = sets.map {
                SetFact(it.weightKg ?: it.plannedWeightKg, it.reps ?: 0, it.difficulty, it.kind, it.durationMs?.let { d -> (d / 1000).toInt() }, it.sensorReps, it.avgHr)
            }
            val workingFacts = setFacts.filter { it.kind != SetKind.WARMUP }
            val volume = workingFacts.sumOf { (it.weightKg ?: 0.0) * it.reps }
            val best = workingFacts.filter { it.weightKg != null && it.reps > 0 }.maxOfOrNull { ProgressionEngine.estimatedOneRepMax(it.weightKg!!, it.reps) }
            val prev = history(ex.exerciseId)
            val prevBest = prev.flatMap { it.sets }.filter { it.weightKg != null && it.reps > 0 }.maxOfOrNull { ProgressionEngine.estimatedOneRepMax(it.weightKg!!, it.reps) }
            val prevVol = prev.firstOrNull()?.sets?.sumOf { (it.weightKg ?: 0.0) * it.reps }
            val thisExposure = Exposure(0, null, working.map { ExposureSet(it.weightKg ?: it.plannedWeightKg, it.reps ?: 0, it.difficulty, it.discomfort != Discomfort.NONE) })
            val (rmin, rmax) = repRange(ex.key)
            val next = if (working.isEmpty()) null else ProgressionEngine.recommend(
                ProgressionInput(rmin, rmax, ex.targetRir, increment(ex.key), listOf(thisExposure) + prev,
                    bodyweight = app.myoza.domain.model.ExerciseCatalog[ex.exerciseId]?.loadType == app.myoza.domain.model.LoadType.BODYWEIGHT),
            )
            ExerciseFact(
                key = ex.key, exerciseId = ex.exerciseId, status = ex.status, plannedSets = ex.targets.size, sets = setFacts,
                volumeKg = round1(volume), bestE1rm = best?.let(::round1), previousBestE1rm = prevBest?.let(::round1), previousVolumeKg = prevVol?.let(::round1),
                isPersonalRecord = best != null && prevBest != null && best > prevBest * 1.005,
                avgDifficulty = working.mapNotNull { it.difficulty }.takeIf { it.isNotEmpty() }?.average()?.let(::round1),
                discomfort = working.any { it.discomfort != Discomfort.NONE },
                next = next,
                substitutedFrom = ex.originalExerciseId.takeIf { it != ex.exerciseId },
            )
        }
        val completed = s.totalCompletedWorkingSets
        val planned = s.exercises.sumOf { it.targets.size }
        val allDifficulties = s.sets.filter { it.kind != SetKind.WARMUP }.mapNotNull { it.difficulty }
        val liftingSets = s.sets.filter { it.startedAt != null }
        val liftingMin = if (liftingSets.isEmpty()) null else (((liftingSets.maxOf { it.endedAt ?: it.startedAt!! }) - liftingSets.minOf { it.startedAt!! }) / 60_000.0).roundToInt()
        val prs = facts.filter { it.isPersonalRecord }.map { it.exerciseId }
        val takeaway = when {
            isFirstSession -> Takeaway.FIRST_SESSION
            facts.any { it.discomfort } -> Takeaway.DISCOMFORT
            prs.isNotEmpty() -> Takeaway.NEW_RECORDS
            facts.any { it.next?.reason == app.myoza.domain.progression.ReasonCode.NO_HISTORY } -> Takeaway.CALIBRATION
            s.endedEarly -> Takeaway.EARLY_FINISH
            (allDifficulties.takeIf { it.isNotEmpty() }?.average() ?: 0.0) >= 4.2 -> Takeaway.HIGH_EFFORT
            facts.count { it.trend == Trend.UP } >= facts.size / 3 -> Takeaway.SOLID_PROGRESS
            else -> Takeaway.CONSISTENCY
        }
        return WorkoutSummary(
            sessionId = s.sessionId, date = s.plan.date, workoutName = s.plan.workoutName,
            durationMin = (s.elapsedMs(s.endedAt ?: s.startedAt) / 60_000.0).roundToInt(),
            liftingMin = liftingMin,
            completedSets = completed, plannedSets = planned,
            completionPct = if (planned == 0) 100 else (completed * 100 / planned).coerceAtMost(100),
            totalVolumeKg = round1(facts.sumOf { it.volumeKg }),
            avgDifficulty = allDifficulties.takeIf { it.isNotEmpty() }?.average()?.let(::round1),
            exercises = facts,
            personalRecords = prs,
            improved = facts.filter { it.trend == Trend.UP }.map { it.exerciseId },
            declined = facts.filter { it.trend == Trend.DOWN }.map { it.exerciseId },
            skipped = facts.filter { it.status == ExerciseStatus.SKIPPED || (it.sets.isEmpty() && it.status != ExerciseStatus.DONE) }.map { it.exerciseId },
            cardioMinutes = s.cardio.minutes?.let(::round1), cardioAvgRpm = s.cardio.avgRpm, cardioAvgHr = s.cardio.avgHr,
            saunaMinutes = s.wellness.minutes?.let(::round1),
            weighInKg = s.weighInKg, endedEarly = s.endedEarly, adaptationSession = s.plan.adaptationSession,
            notes = s.notes, takeaway = takeaway,
        )
    }

    private fun round1(v: Double) = (v * 10).roundToInt() / 10.0
}
