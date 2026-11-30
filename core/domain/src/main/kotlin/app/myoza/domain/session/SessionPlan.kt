package app.myoza.domain.session

import app.myoza.domain.model.CardioPlan
import app.myoza.domain.model.WellnessPlan
import app.myoza.domain.progression.Recommendation
import kotlinx.serialization.Serializable

/** What the athlete did last time for an exercise; shown next to every set. */
@Serializable
data class PreviousPerformance(
    val date: String,
    val sets: List<PreviousSet>,
)

@Serializable
data class PreviousSet(val weightKg: Double?, val reps: Int, val difficulty: Int?)

@Serializable
data class SetTarget(val weightKg: Double?, val repMin: Int, val repMax: Int)

/**
 * A planned exercise frozen into a session at start time. Everything the watch needs to run the
 * session offline is in here (no catalog lookups for numbers).
 */
@Serializable
data class PlannedExercise(
    val key: String,
    val exerciseId: String,
    val sets: List<SetTarget>,
    val restSec: Int,
    val targetRir: Int,
    val incrementKg: Double,
    val machineId: String? = null,
    val recommendation: Recommendation? = null,
    val previous: PreviousPerformance? = null,
    val secondsPerRep: Double = 3.5,
    val warmupSuggested: Boolean = false,
)

@Serializable
data class SessionPlan(
    val sessionId: String,
    val workoutId: String,
    val workoutName: String,
    val programmeId: String,
    val programmeVersion: Int,
    /** ISO local date the session belongs to. */
    val date: String,
    val exercises: List<PlannedExercise>,
    val cardio: CardioPlan? = null,
    val cooldownMinutes: Int = 10,
    val wellness: WellnessPlan? = null,
    val adaptationSession: Int? = null,
    val adaptationTotal: Int? = null,
    val weighInSuggested: Boolean = true,
)
