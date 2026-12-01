package app.myoza.domain.model

import app.myoza.domain.model.EquipmentType.*
import app.myoza.domain.model.MovementPattern.*
import app.myoza.domain.model.MuscleGroup.*
import app.myoza.domain.model.RepDetectability.*

/**
 * Built-in exercise library. Identifiers are stable and form part of the public
 * Myoza Connect schema — never rename an id, only add new ones.
 */
object ExerciseCatalog {

    /** Hand-tuned exercises: used by the programme generator, validator and coach (stable, predictable). */
    val curated: List<ExerciseDefinition> = listOf(
        // ---- Chest
        ExerciseDefinition("incline_chest_press_machine", SELECTORIZED_MACHINE, INCLINE_PUSH, listOf(UPPER_CHEST, CHEST), listOf(FRONT_DELTS, TRICEPS), repDetectability = HIGH, alternatives = listOf("incline_dumbbell_press", "chest_press_machine", "smith_incline_press")),
        ExerciseDefinition("chest_press_machine", SELECTORIZED_MACHINE, HORIZONTAL_PUSH, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), repDetectability = HIGH, alternatives = listOf("dumbbell_bench_press", "incline_chest_press_machine", "pec_deck")),
        ExerciseDefinition("pec_deck", SELECTORIZED_MACHINE, CHEST_FLY, listOf(CHEST), listOf(FRONT_DELTS), repDetectability = HIGH, alternatives = listOf("cable_fly", "chest_press_machine")),
        ExerciseDefinition("cable_fly", CABLE, CHEST_FLY, listOf(CHEST), listOf(FRONT_DELTS), repDetectability = HIGH, defaultIncrementKg = 2.5, alternatives = listOf("pec_deck")),
        ExerciseDefinition("incline_dumbbell_press", DUMBBELL, INCLINE_PUSH, listOf(UPPER_CHEST, CHEST), listOf(FRONT_DELTS, TRICEPS), repDetectability = HIGH, defaultIncrementKg = 2.0, alternatives = listOf("incline_chest_press_machine", "smith_incline_press")),
        ExerciseDefinition("dumbbell_bench_press", DUMBBELL, HORIZONTAL_PUSH, listOf(CHEST), listOf(FRONT_DELTS, TRICEPS), repDetectability = HIGH, defaultIncrementKg = 2.0, alternatives = listOf("chest_press_machine")),
        ExerciseDefinition("smith_incline_press", PLATE_LOADED_MACHINE, INCLINE_PUSH, listOf(UPPER_CHEST, CHEST), listOf(FRONT_DELTS, TRICEPS), repDetectability = HIGH, defaultIncrementKg = 5.0, alternatives = listOf("incline_chest_press_machine", "incline_dumbbell_press")),

        // ---- Back
        ExerciseDefinition("lat_pulldown", CABLE, VERTICAL_PULL, listOf(LATS), listOf(UPPER_BACK, BICEPS, REAR_DELTS), repDetectability = HIGH, alternatives = listOf("assisted_pull_up", "machine_pulldown", "single_arm_cable_pulldown")),
        ExerciseDefinition("machine_pulldown", SELECTORIZED_MACHINE, VERTICAL_PULL, listOf(LATS), listOf(UPPER_BACK, BICEPS), repDetectability = HIGH, alternatives = listOf("lat_pulldown", "assisted_pull_up")),
        ExerciseDefinition("assisted_pull_up", SELECTORIZED_MACHINE, VERTICAL_PULL, listOf(LATS), listOf(UPPER_BACK, BICEPS), loadType = LoadType.ASSISTED, repDetectability = HIGH, alternatives = listOf("lat_pulldown")),
        ExerciseDefinition("single_arm_cable_pulldown", CABLE, VERTICAL_PULL, listOf(LATS), listOf(BICEPS), repDetectability = MEDIUM, unilateral = true, alternatives = listOf("lat_pulldown")),
        ExerciseDefinition("seated_cable_row", CABLE, HORIZONTAL_PULL, listOf(UPPER_BACK, LATS), listOf(REAR_DELTS, BICEPS), repDetectability = HIGH, alternatives = listOf("seated_row_machine", "chest_supported_row_machine")),
        ExerciseDefinition("seated_row_machine", SELECTORIZED_MACHINE, HORIZONTAL_PULL, listOf(UPPER_BACK, LATS), listOf(REAR_DELTS, BICEPS), repDetectability = HIGH, alternatives = listOf("seated_cable_row", "chest_supported_row_machine")),
        ExerciseDefinition("chest_supported_row_machine", PLATE_LOADED_MACHINE, HORIZONTAL_PULL, listOf(UPPER_BACK, LATS), listOf(REAR_DELTS, BICEPS), repDetectability = HIGH, defaultIncrementKg = 5.0, alternatives = listOf("seated_row_machine", "seated_cable_row")),

        // ---- Shoulders
        ExerciseDefinition("lateral_raise_machine", SELECTORIZED_MACHINE, SHOULDER_ABDUCTION, listOf(SIDE_DELTS), emptyList(), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("cable_lateral_raise", "dumbbell_lateral_raise")),
        ExerciseDefinition("cable_lateral_raise", CABLE, SHOULDER_ABDUCTION, listOf(SIDE_DELTS), emptyList(), repDetectability = HIGH, unilateral = true, defaultIncrementKg = 1.25, alternatives = listOf("lateral_raise_machine", "dumbbell_lateral_raise")),
        ExerciseDefinition("dumbbell_lateral_raise", DUMBBELL, SHOULDER_ABDUCTION, listOf(SIDE_DELTS), emptyList(), repDetectability = HIGH, defaultIncrementKg = 1.0, alternatives = listOf("lateral_raise_machine", "cable_lateral_raise")),
        ExerciseDefinition("shoulder_press_machine", SELECTORIZED_MACHINE, VERTICAL_PUSH, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS), repDetectability = HIGH, alternatives = listOf("dumbbell_shoulder_press")),
        ExerciseDefinition("dumbbell_shoulder_press", DUMBBELL, VERTICAL_PUSH, listOf(FRONT_DELTS), listOf(SIDE_DELTS, TRICEPS), repDetectability = HIGH, defaultIncrementKg = 2.0, alternatives = listOf("shoulder_press_machine")),
        ExerciseDefinition("reverse_pec_deck", SELECTORIZED_MACHINE, REAR_DELT_FLY, listOf(REAR_DELTS), listOf(UPPER_BACK), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("face_pull", "cable_rear_delt_fly")),
        ExerciseDefinition("face_pull", CABLE, REAR_DELT_FLY, listOf(REAR_DELTS), listOf(UPPER_BACK), repDetectability = HIGH, alternatives = listOf("reverse_pec_deck", "cable_rear_delt_fly")),
        ExerciseDefinition("cable_rear_delt_fly", CABLE, REAR_DELT_FLY, listOf(REAR_DELTS), listOf(UPPER_BACK), repDetectability = HIGH, defaultIncrementKg = 1.25, alternatives = listOf("reverse_pec_deck", "face_pull")),

        // ---- Arms
        ExerciseDefinition("preacher_curl_machine", SELECTORIZED_MACHINE, ELBOW_FLEXION, listOf(BICEPS), listOf(FOREARMS), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("cable_curl", "dumbbell_curl")),
        ExerciseDefinition("cable_curl", CABLE, ELBOW_FLEXION, listOf(BICEPS), listOf(FOREARMS), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("preacher_curl_machine", "dumbbell_curl")),
        ExerciseDefinition("dumbbell_curl", DUMBBELL, ELBOW_FLEXION, listOf(BICEPS), listOf(FOREARMS), repDetectability = HIGH, defaultIncrementKg = 1.0, secondsPerRep = 3.0, alternatives = listOf("preacher_curl_machine", "cable_curl")),
        ExerciseDefinition("cable_triceps_pushdown", CABLE, ELBOW_EXTENSION, listOf(TRICEPS), emptyList(), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("overhead_cable_triceps_extension", "triceps_extension_machine")),
        ExerciseDefinition("overhead_cable_triceps_extension", CABLE, ELBOW_EXTENSION, listOf(TRICEPS), emptyList(), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("cable_triceps_pushdown", "triceps_extension_machine")),
        ExerciseDefinition("triceps_extension_machine", SELECTORIZED_MACHINE, ELBOW_EXTENSION, listOf(TRICEPS), emptyList(), repDetectability = HIGH, secondsPerRep = 3.0, alternatives = listOf("cable_triceps_pushdown")),

        // ---- Legs
        ExerciseDefinition("leg_press", PLATE_LOADED_MACHINE, SQUAT, listOf(QUADS, GLUTES), listOf(HAMSTRINGS, ADDUCTORS), repDetectability = LOW, defaultIncrementKg = 5.0, secondsPerRep = 4.0, alternatives = listOf("hack_squat", "leg_press_selectorized", "leg_extension")),
        ExerciseDefinition("leg_press_selectorized", SELECTORIZED_MACHINE, SQUAT, listOf(QUADS, GLUTES), listOf(HAMSTRINGS), repDetectability = LOW, defaultIncrementKg = 5.0, secondsPerRep = 4.0, alternatives = listOf("leg_press", "hack_squat")),
        ExerciseDefinition("hack_squat", PLATE_LOADED_MACHINE, SQUAT, listOf(QUADS, GLUTES), listOf(ADDUCTORS), repDetectability = LOW, defaultIncrementKg = 5.0, secondsPerRep = 4.0, alternatives = listOf("leg_press")),
        ExerciseDefinition("leg_extension", SELECTORIZED_MACHINE, KNEE_EXTENSION, listOf(QUADS), emptyList(), repDetectability = LOW, alternatives = listOf("leg_press")),
        ExerciseDefinition("seated_leg_curl", SELECTORIZED_MACHINE, KNEE_FLEXION, listOf(HAMSTRINGS), listOf(CALVES), repDetectability = LOW, alternatives = listOf("lying_leg_curl")),
        ExerciseDefinition("lying_leg_curl", SELECTORIZED_MACHINE, KNEE_FLEXION, listOf(HAMSTRINGS), listOf(CALVES), repDetectability = LOW, alternatives = listOf("seated_leg_curl")),
        ExerciseDefinition("hip_thrust_machine", PLATE_LOADED_MACHINE, HIP_EXTENSION, listOf(GLUTES), listOf(HAMSTRINGS), repDetectability = LOW, defaultIncrementKg = 5.0, alternatives = listOf("glute_kickback_machine", "leg_press")),
        ExerciseDefinition("glute_kickback_machine", SELECTORIZED_MACHINE, HIP_EXTENSION, listOf(GLUTES), listOf(HAMSTRINGS), repDetectability = LOW, unilateral = true, alternatives = listOf("hip_thrust_machine")),
        ExerciseDefinition("calf_raise_machine", SELECTORIZED_MACHINE, PLANTAR_FLEXION, listOf(CALVES), emptyList(), repDetectability = LOW, secondsPerRep = 3.0, alternatives = listOf("leg_press_calf_raise", "seated_calf_raise")),
        ExerciseDefinition("seated_calf_raise", PLATE_LOADED_MACHINE, PLANTAR_FLEXION, listOf(CALVES), emptyList(), repDetectability = LOW, secondsPerRep = 3.0, alternatives = listOf("calf_raise_machine", "leg_press_calf_raise")),
        ExerciseDefinition("leg_press_calf_raise", PLATE_LOADED_MACHINE, PLANTAR_FLEXION, listOf(CALVES), emptyList(), repDetectability = LOW, defaultIncrementKg = 5.0, secondsPerRep = 3.0, alternatives = listOf("calf_raise_machine")),

        // ---- Core
        ExerciseDefinition("ab_crunch_machine", SELECTORIZED_MACHINE, SPINAL_FLEXION, listOf(ABS), listOf(OBLIQUES), repDetectability = MEDIUM, secondsPerRep = 3.0, alternatives = listOf("cable_crunch", "reverse_crunch")),
        ExerciseDefinition("cable_crunch", CABLE, SPINAL_FLEXION, listOf(ABS), listOf(OBLIQUES), repDetectability = MEDIUM, secondsPerRep = 3.0, alternatives = listOf("ab_crunch_machine")),
        ExerciseDefinition("reverse_crunch", BODYWEIGHT, HIP_FLEXION, listOf(ABS), listOf(OBLIQUES), loadType = LoadType.BODYWEIGHT, repDetectability = LOW, defaultIncrementKg = 0.0, secondsPerRep = 3.0, alternatives = listOf("hanging_knee_raise", "captains_chair_knee_raise")),
        ExerciseDefinition("hanging_knee_raise", BODYWEIGHT, HIP_FLEXION, listOf(ABS), listOf(OBLIQUES), loadType = LoadType.BODYWEIGHT, repDetectability = LOW, defaultIncrementKg = 0.0, secondsPerRep = 3.0, alternatives = listOf("captains_chair_knee_raise", "reverse_crunch")),
        ExerciseDefinition("captains_chair_knee_raise", BODYWEIGHT, HIP_FLEXION, listOf(ABS), listOf(OBLIQUES), loadType = LoadType.BODYWEIGHT, repDetectability = LOW, defaultIncrementKg = 0.0, secondsPerRep = 3.0, alternatives = listOf("reverse_crunch", "hanging_knee_raise")),

        // ---- Cardio / wellness (non-lifting stages use these ids)
        ExerciseDefinition("upright_bike", BIKE, CYCLING, listOf(CARDIO), listOf(QUADS), loadType = LoadType.DURATION, repDetectability = NONE, defaultIncrementKg = 0.0),
        ExerciseDefinition("sauna", SAUNA, WELLNESS, listOf(CARDIO), loadType = LoadType.DURATION, repDetectability = NONE, defaultIncrementKg = 0.0),
    )

    @Volatile private var extended: List<ExerciseDefinition> = emptyList()
    @Volatile private var custom: List<ExerciseDefinition> = emptyList()
    @Volatile private var enriched: List<ExerciseDefinition> = curated
    @Volatile private var byId: Map<String, ExerciseDefinition> = curated.associateBy { it.id }
    @Volatile private var aliases: Map<String, String> = emptyMap()

    /** Every known exercise: curated (enriched with licensed media) + licensed catalogue + the user's own. */
    val all: List<ExerciseDefinition> get() = enriched + extended + custom

    /**
     * Installs the licensed catalogue (RepDB) at runtime. [curatedMedia] enriches curated exercises with media/metadata;
     * [aliasIds] maps catalogue ids that duplicate a curated exercise to that curated id.
     */
    @Synchronized
    fun install(catalogue: List<ExerciseDefinition>, curatedMedia: Map<String, ExerciseDefinition.() -> ExerciseDefinition>, aliasIds: Map<String, String>) {
        enriched = curated.map { c -> curatedMedia[c.id]?.invoke(c) ?: c }
        extended = catalogue.filter { it.id !in curatedIds }
        aliases = aliasIds
        rebuild()
    }

    /** The user's own exercises (from the personal library). */
    @Synchronized
    fun installCustom(defs: List<ExerciseDefinition>) {
        custom = defs.filter { it.id !in curatedIds && extended.none { e -> e.id == it.id } }
        rebuild()
    }

    private fun rebuild() { byId = all.associateBy { it.id }; _revision.value = _revision.value + 1 }

    private val _revision = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Bumps whenever the catalogue changes (licensed catalogue loaded in the background, custom exercises edited). */
    val revision: kotlinx.coroutines.flow.StateFlow<Int> = _revision
    private val curatedIds = curated.map { it.id }.toSet()

    /** Resolves ids, including catalogue ids that are aliases of curated exercises. */
    operator fun get(id: String): ExerciseDefinition? = byId[id] ?: aliases[id]?.let { byId[it] }
    fun canonicalId(id: String): String = if (id in byId) id else aliases[id] ?: id
    fun require(id: String): ExerciseDefinition = get(id) ?: error("Unknown exercise id: $id")
    fun contains(id: String) = get(id) != null
    fun isCurated(id: String) = id in curatedIds
    /** Curated lifts only: the generator, validator and coach work from this predictable set. */
    val liftingExercises: List<ExerciseDefinition> get() = enriched.filter { it.pattern != CYCLING && it.pattern != WELLNESS }
    /** Everything browsable in the library (curated, licensed, custom), excluding non-exercise stages like the sauna. */
    val library: List<ExerciseDefinition> get() = all.filter { it.pattern != WELLNESS }
    fun variationsOf(id: String): List<ExerciseDefinition> {
        val g = get(id)?.variationGroup ?: return emptyList()
        return library.filter { it.variationGroup == g && it.id != canonicalId(id) }
    }

    /** Alternatives ranked by same pattern first, then shared primary muscles. */
    fun alternativesFor(id: String, exclude: Set<String> = emptySet()): List<ExerciseDefinition> {
        val ex = get(id) ?: return emptyList()
        val cid = ex.id
        val pool = if (ex.source == ExerciseSource.CURATED) liftingExercises else library.filter { it.pattern !in setOf(CYCLING, WELLNESS) }
        val declared = ex.alternatives.mapNotNull { get(it) }
        val samePattern = pool.filter { it.pattern == ex.pattern && it.id != cid }
        val sharedMuscle = pool.filter { c -> c.id != cid && c.primary.any { it in ex.primary } }
        return (declared + samePattern + sharedMuscle).distinctBy { it.id }.filter { it.id !in exclude && it.id != cid }
    }
}
