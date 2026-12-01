package app.myoza.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class Sex { MALE, FEMALE, OTHER, UNSPECIFIED }

@Serializable
enum class ExperienceLevel { NEW, RETURNING, INTERMEDIATE, ADVANCED }

@Serializable
enum class PrimaryGoal { AESTHETICS, STRENGTH, GENERAL_FITNESS, FAT_LOSS, ENDURANCE }

@Serializable
enum class CoachAutonomy {
    /** Coach only suggests; user approves every change. */
    ADVISOR,
    /** Coach adjusts loads/reps automatically; structural changes need approval. */
    BALANCED,
    /** Coach may redesign the programme within strict constraints; changes are announced and reversible. */
    AUTONOMOUS,
}

@Serializable
data class RoutineStep(val start: String, val end: String, val label: String, val kind: RoutineKind = RoutineKind.OTHER)

@Serializable
enum class RoutineKind { WAKE, PREPARE, BREAKFAST, TRAVEL, LOCKER, WEIGHTS, CARDIO, COOLDOWN, SAUNA, SHOWER, OTHER }

@Serializable
data class UserProfile(
    val displayName: String = "",
    val sex: Sex = Sex.UNSPECIFIED,
    val birthYear: Int? = null,
    val heightCm: Double? = null,
    val targetWeightMinKg: Double? = null,
    val targetWeightMaxKg: Double? = null,
    val experience: ExperienceLevel = ExperienceLevel.NEW,
    val goal: PrimaryGoal = PrimaryGoal.AESTHETICS,
    val secondaryGoal: PrimaryGoal? = null,
    val priorityRegions: List<BodyRegion> = emptyList(),
    val deprioritisedRegions: List<BodyRegion> = emptyList(),
    val physiqueReference: String = "",
    val goalNotes: String = "",
    val historyNotes: String = "",
    val likes: List<String> = emptyList(),
    val dislikes: List<String> = emptyList(),
    val limitations: List<String> = emptyList(),
    val lifestyleNotes: String = "",
    val dietNotes: String = "",
    val gymName: String = "",
    val availableEquipment: List<EquipmentType> = EquipmentType.entries,
    val sleepTargetHours: Double? = null,
    val coachAutonomy: CoachAutonomy = CoachAutonomy.BALANCED,
    val morningRoutine: List<RoutineStep> = emptyList(),
    val karting: KartingConfig? = null,
    /** User-level constraints. Strict ones bind the AI coach; flexible ones are preferences. */
    val constraints: List<Constraint> = emptyList(),
)

/** What a weight limit is for — drives the icon and wording, so the card matches each person's goal. */
@Serializable
enum class WeightGoalKind { KARTING, MOTORSPORT, COMBAT, ROWING, CYCLING, RUNNING, CLIMBING, JOCKEY, BODYBUILDING, HEALTH, CUSTOM }

/**
 * A personal weight limit: body weight + gear must stay under a target (karting class, fight weigh-in,
 * lightweight rowing, a competition class…). Historically karting-only, hence the name.
 */
@Serializable
data class KartingConfig(
    val enabled: Boolean = true,
    val targetTotalKg: Double = 85.0,
    val equipmentKg: Double = 3.5,
    val equipmentNotes: String = "Helmet, suit, gloves, boots, rib protector",
    val kind: WeightGoalKind = WeightGoalKind.KARTING,
    /** Name shown for CUSTOM goals (e.g. "Lightweight class"). */
    val label: String = "",
)

/** Result of the karting weight calculator. Positive margin = under the target. */
data class KartingResult(val totalKg: Double, val marginKg: Double, val withinTarget: Boolean)

fun KartingConfig.evaluate(bodyWeightKg: Double): KartingResult {
    val total = bodyWeightKg + equipmentKg
    return KartingResult(total, targetTotalKg - total, total <= targetTotalKg)
}

// ------------------------------------------------------------------ body measurements

@Serializable
enum class MetricKind(val unit: String, val isComposition: Boolean = true) {
    WEIGHT("kg", false),
    BODY_FAT_PERCENT("%"),
    FAT_MASS("kg"),
    MUSCLE_MASS("kg"),
    SKELETAL_MUSCLE_MASS("kg"),
    BONE_MASS("kg"),
    BODY_WATER_PERCENT("%"),
    VISCERAL_FAT("lvl"),
    BMI("", false),
    BMR("kcal"),
    METABOLIC_AGE("yr"),
    PROTEIN_PERCENT("%"),
    CUSTOM(""),
    // circumferences
    WAIST_CM("cm", false), CHEST_CM("cm", false), SHOULDERS_CM("cm", false), ARM_CM("cm", false),
    THIGH_CM("cm", false), NECK_CM("cm", false), HIPS_CM("cm", false), CALF_CM("cm", false),
}

@Serializable
data class ScaleProfile(
    val id: String,
    val name: String,
    val metrics: List<MetricKind>,
    val customLabels: List<String> = emptyList(),
    val notes: String = "",
    val archived: Boolean = false,
)
