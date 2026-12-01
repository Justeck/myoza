package app.myoza.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class MuscleGroup {
    CHEST, UPPER_CHEST, LATS, UPPER_BACK, LOWER_BACK, FRONT_DELTS, SIDE_DELTS, REAR_DELTS,
    BICEPS, TRICEPS, FOREARMS, ABS, OBLIQUES, QUADS, HAMSTRINGS, GLUTES, CALVES, ADDUCTORS, CARDIO
}

/** Coarse body region used for analytics and the "aesthetic priority" weighting. */
@Serializable
enum class BodyRegion { CHEST, BACK, SHOULDERS, ARMS, CORE, LEGS, CARDIO }

fun MuscleGroup.region(): BodyRegion = when (this) {
    MuscleGroup.CHEST, MuscleGroup.UPPER_CHEST -> BodyRegion.CHEST
    MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.LOWER_BACK -> BodyRegion.BACK
    MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS, MuscleGroup.REAR_DELTS -> BodyRegion.SHOULDERS
    MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.FOREARMS -> BodyRegion.ARMS
    MuscleGroup.ABS, MuscleGroup.OBLIQUES -> BodyRegion.CORE
    MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ADDUCTORS -> BodyRegion.LEGS
    MuscleGroup.CARDIO -> BodyRegion.CARDIO
}

@Serializable
enum class EquipmentType { SELECTORIZED_MACHINE, PLATE_LOADED_MACHINE, CABLE, DUMBBELL, BARBELL, BODYWEIGHT, BENCH, BIKE, SAUNA, KETTLEBELL, BAND, CARDIO_MACHINE, OTHER }

@Serializable
enum class MovementPattern { HORIZONTAL_PUSH, INCLINE_PUSH, VERTICAL_PUSH, VERTICAL_PULL, HORIZONTAL_PULL, SHOULDER_ABDUCTION, REAR_DELT_FLY, CHEST_FLY, ELBOW_FLEXION, ELBOW_EXTENSION, SQUAT, HIP_HINGE, HIP_EXTENSION, KNEE_FLEXION, KNEE_EXTENSION, PLANTAR_FLEXION, SPINAL_FLEXION, HIP_FLEXION, CYCLING, WELLNESS, CARRY, MOBILITY, CONDITIONING, POWER, ISOMETRIC, OTHER }

/**
 * How reliably a wrist-worn IMU can count repetitions for this movement.
 * HIGH: the watch hand moves through the full range (presses, pulldowns, curls).
 * LOW: hands are mostly static (leg press, leg curl, calf raise) — the watch still tries but defaults to manual.
 */
@Serializable
enum class RepDetectability { HIGH, MEDIUM, LOW, NONE }

@Serializable
enum class LoadType { EXTERNAL_WEIGHT, BODYWEIGHT, ASSISTED, DURATION }

/**
 * Structural, language-independent exercise definition.
 * Localised text (names, setup, cues, mistakes, tutorials) is supplied by an [ExerciseTextProvider].
 */
@Serializable
data class ExerciseDefinition(
    val id: String,
    val equipment: EquipmentType,
    val pattern: MovementPattern,
    val primary: List<MuscleGroup>,
    val secondary: List<MuscleGroup> = emptyList(),
    val loadType: LoadType = LoadType.EXTERNAL_WEIGHT,
    val repDetectability: RepDetectability = RepDetectability.MEDIUM,
    /** Default resistance step in kg when the user has not catalogued the machine yet. */
    val defaultIncrementKg: Double = 2.5,
    /** Typical concentric+eccentric seconds per rep, used for duration estimates. */
    val secondsPerRep: Double = 3.5,
    val alternatives: List<String> = emptyList(),
    /** Key of the built-in demonstration animation; usually equal to [id]. */
    val animationKey: String = id,
    val unilateral: Boolean = false,
    val custom: Boolean = false,
    /** Licensed illustration set (RepDB id) shown instead of the procedural demo; null = procedural demo or none. */
    val mediaId: String? = null,
    /** 2 = start/peak pair (crossfade), 1 = single main pose. */
    val mediaFrames: Int = 0,
    val source: ExerciseSource = ExerciseSource.CURATED,
    /** strength · stretching · cardio · olympic · plyometrics */
    val category: String? = null,
    /** beginner · intermediate · advanced */
    val difficulty: String? = null,
    val variationGroup: String? = null,
    /** Fine-grained equipment key (e.g. "ez_bar", "smith_machine") used by filters. */
    val equipmentKey: String? = null,
    val bodyPart: String? = null,
    /** Fine-grained anatomical muscles (e.g. "latissimus_dorsi"). */
    val muscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    /** Metabolic equivalent of task, for calorie *estimates* (kcal = MET × kg × hours). */
    val met: Double? = null,
    val requires: List<String> = emptyList(),
)

@Serializable
enum class ExerciseSource { CURATED, REPDB, CUSTOM }

/** Localised, human-facing exercise content. */
@Serializable
data class ExerciseText(
    val name: String,
    val shortName: String = name,
    val machineName: String = name,
    val setup: List<String> = emptyList(),
    val execution: List<String> = emptyList(),
    val commonMistake: String = "",
    val cues: List<String> = emptyList(),
    val tutorial: String = "",
    /** Other names people use (search only). */
    val aliases: List<String> = emptyList(),
)

interface ExerciseTextProvider {
    fun text(exerciseId: String, language: String): ExerciseText?
}
