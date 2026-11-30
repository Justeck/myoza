package app.myoza.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** ISO day numbers: 1 = Monday … 7 = Sunday (java.time.DayOfWeek.value). */
typealias IsoDay = Int

@Serializable
data class ProgrammeExercise(
    /** Stable key inside the workout (lets the same exercise appear twice). */
    val key: String,
    val exerciseId: String,
    val sets: Int,
    val repMin: Int,
    val repMax: Int,
    val restSec: Int,
    /** Target repetitions in reserve for working sets once adaptation is over. */
    val targetRir: Int = 2,
    val warmupSets: Int = 0,
    val notes: String? = null,
)

@Serializable
data class CardioSegment(
    val label: String,
    val minutes: Int,
    val intensity: CardioIntensity,
    val rpmMin: Int? = null,
    val rpmMax: Int? = null,
)

@Serializable
enum class CardioIntensity { EASY, MODERATE, HARD }

@Serializable
data class CardioPlan(
    val exerciseId: String = "upright_bike",
    val segments: List<CardioSegment>,
) {
    val totalMinutes: Int get() = segments.sumOf { it.minutes }
}

@Serializable
data class WellnessPlan(
    val kind: WellnessKind = WellnessKind.SAUNA,
    val minutes: Int = 15,
    val optional: Boolean = true,
)

@Serializable
enum class WellnessKind { SAUNA, STRETCHING, COOLDOWN_WALK }

@Serializable
data class WorkoutTemplate(
    val id: String,
    val name: String,
    val focus: String = "",
    val exercises: List<ProgrammeExercise>,
    val cardio: CardioPlan? = null,
    val cooldownMinutes: Int = 10,
    val wellness: WellnessPlan? = null,
) {
    val workingSets: Int get() = exercises.sumOf { it.sets }
}

/** Introductory phase: limited sets and higher reps-in-reserve while technique is learned. */
@Serializable
data class AdaptationPhase(
    val sessions: Int = 8,
    val maxSetsPerExercise: Int = 2,
    val startRir: Int = 3,
    val endRir: Int = 2,
)

@Serializable
enum class ConstraintKind {
    /** value = ISO day number that must stay a rest day. */
    REST_DAY,
    /** value = minutes; max weight-training minutes per session. */
    MAX_LIFTING_MINUTES,
    /** value = minutes; max total gym minutes including cardio/sauna. */
    MAX_SESSION_MINUTES,
    /** exerciseId must not be programmed. */
    EXCLUDE_EXERCISE,
    /** equipment type unavailable. */
    EXCLUDE_EQUIPMENT,
    /** value = number of training days per week (max). */
    MAX_TRAINING_DAYS,
    /** Cardio must stay in every gym day. */
    KEEP_CARDIO,
    /** Free text the AI must respect; not machine-checkable. */
    NOTE,
}

@Serializable
data class Constraint(
    val kind: ConstraintKind,
    val value: String = "",
    val description: String = "",
    /** Strict constraints cannot be overridden by the AI coach. */
    val strict: Boolean = true,
)

@Serializable
data class ProgrammeDefinition(
    @SerialName("\$schema") val schema: String = SCHEMA_ID,
    val id: String,
    val name: String,
    val description: String = "",
    val version: Int = 1,
    val workouts: List<WorkoutTemplate>,
    /** ISO day -> workout id. Missing days are rest days. */
    val schedule: Map<IsoDay, String>,
    val adaptation: AdaptationPhase? = AdaptationPhase(),
    val constraints: List<Constraint> = emptyList(),
    val author: String = "Myoza",
    val createdAt: Long = 0,
) {
    fun workout(id: String) = workouts.firstOrNull { it.id == id }
    fun workoutFor(isoDay: IsoDay): WorkoutTemplate? = schedule[isoDay]?.let(::workout)
    val trainingDays: List<IsoDay> get() = schedule.keys.sorted()

    companion object {
        const val SCHEMA_ID = "https://myoza.app/schema/programme.v1.json"
    }
}
