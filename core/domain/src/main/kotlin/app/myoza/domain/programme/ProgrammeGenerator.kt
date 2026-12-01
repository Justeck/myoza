package app.myoza.domain.programme

import app.myoza.domain.model.*

/**
 * Deterministic, offline programme generator used by onboarding (the AI can refine it later).
 * Picks machine-friendly exercises by movement pattern, respects available equipment and
 * exclusions, adds volume for priority regions and trims to the time budget.
 */
object ProgrammeGenerator {

    data class Input(
        val trainingDays: List<IsoDay>,
        val liftingMinutes: Int = 60,
        val profile: UserProfile = UserProfile(),
        val includeCardio: Boolean = true,
        val cardioMinutes: Int = 20,
    )

    private data class Slot(val patterns: List<MovementPattern>, val region: BodyRegion, val sets: Int, val repMin: Int, val repMax: Int, val rest: Int)

    private val upper = listOf(
        Slot(listOf(MovementPattern.INCLINE_PUSH, MovementPattern.HORIZONTAL_PUSH), BodyRegion.CHEST, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.VERTICAL_PULL), BodyRegion.BACK, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.HORIZONTAL_PULL), BodyRegion.BACK, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.HORIZONTAL_PUSH, MovementPattern.CHEST_FLY), BodyRegion.CHEST, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.SHOULDER_ABDUCTION), BodyRegion.SHOULDERS, 3, 12, 15, 90),
        Slot(listOf(MovementPattern.ELBOW_FLEXION), BodyRegion.ARMS, 2, 10, 15, 90),
        Slot(listOf(MovementPattern.ELBOW_EXTENSION), BodyRegion.ARMS, 2, 10, 15, 90),
    )
    private val lower = listOf(
        Slot(listOf(MovementPattern.SQUAT), BodyRegion.LEGS, 3, 10, 12, 120),
        Slot(listOf(MovementPattern.KNEE_FLEXION), BodyRegion.LEGS, 3, 10, 15, 120),
        Slot(listOf(MovementPattern.HIP_EXTENSION), BodyRegion.LEGS, 2, 10, 12, 120),
        Slot(listOf(MovementPattern.PLANTAR_FLEXION), BodyRegion.LEGS, 2, 12, 15, 90),
        Slot(listOf(MovementPattern.SPINAL_FLEXION), BodyRegion.CORE, 3, 10, 15, 90),
        Slot(listOf(MovementPattern.HIP_FLEXION), BodyRegion.CORE, 2, 12, 15, 60),
        Slot(listOf(MovementPattern.REAR_DELT_FLY), BodyRegion.SHOULDERS, 2, 12, 15, 90),
        Slot(listOf(MovementPattern.SHOULDER_ABDUCTION), BodyRegion.SHOULDERS, 2, 12, 15, 90),
    )
    private val fullA = listOf(
        Slot(listOf(MovementPattern.SQUAT), BodyRegion.LEGS, 3, 10, 12, 120),
        Slot(listOf(MovementPattern.HORIZONTAL_PUSH), BodyRegion.CHEST, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.VERTICAL_PULL), BodyRegion.BACK, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.KNEE_FLEXION), BodyRegion.LEGS, 2, 10, 15, 90),
        Slot(listOf(MovementPattern.SHOULDER_ABDUCTION), BodyRegion.SHOULDERS, 2, 12, 15, 90),
        Slot(listOf(MovementPattern.SPINAL_FLEXION), BodyRegion.CORE, 2, 10, 15, 60),
    )
    private val fullB = listOf(
        Slot(listOf(MovementPattern.HIP_EXTENSION), BodyRegion.LEGS, 3, 10, 12, 120),
        Slot(listOf(MovementPattern.INCLINE_PUSH), BodyRegion.CHEST, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.HORIZONTAL_PULL), BodyRegion.BACK, 3, 8, 12, 120),
        Slot(listOf(MovementPattern.KNEE_EXTENSION), BodyRegion.LEGS, 2, 12, 15, 90),
        Slot(listOf(MovementPattern.ELBOW_FLEXION), BodyRegion.ARMS, 2, 10, 15, 60),
        Slot(listOf(MovementPattern.ELBOW_EXTENSION), BodyRegion.ARMS, 2, 10, 15, 60),
    )

    fun generate(input: Input): ProgrammeDefinition {
        val days = input.trainingDays.distinct().sorted().ifEmpty { listOf(1, 3, 5) }
        val p = input.profile
        val excluded = p.constraints.filter { it.kind == ConstraintKind.EXCLUDE_EXERCISE }.map { it.value }.toSet()
        val equipment = p.availableEquipment.toSet() + EquipmentType.BODYWEIGHT
        val priority = p.priorityRegions.toSet()
        val lowPriority = p.deprioritisedRegions.toSet()

        fun pick(slot: Slot, used: MutableSet<String>): ProgrammeExercise? {
            val candidates = slot.patterns.flatMap { pat -> ExerciseCatalog.liftingExercises.filter { it.pattern == pat } }
                .filter { it.id !in excluded && it.equipment in equipment && it.id !in used }
                .sortedBy { if (it.equipment == EquipmentType.SELECTORIZED_MACHINE || it.equipment == EquipmentType.CABLE) 0 else 1 }
            val ex = candidates.firstOrNull() ?: return null
            used += ex.id
            val sets = when (slot.region) { in priority -> slot.sets + if (slot.sets < 3) 1 else 0; in lowPriority -> (slot.sets - 1).coerceAtLeast(2); else -> slot.sets }
            return ProgrammeExercise(key = "", exerciseId = ex.id, sets = sets, repMin = slot.repMin, repMax = slot.repMax, restSec = slot.rest)
        }

        fun build(id: String, name: String, focus: String, slots: List<Slot>): WorkoutTemplate {
            val used = mutableSetOf<String>()
            var exercises = slots.mapNotNull { pick(it, used) }.mapIndexed { i, e -> e.copy(key = "${id.lowercase()}${i + 1}") }
            var w = WorkoutTemplate(id, name, focus, exercises,
                cardio = if (input.includeCardio) CardioPlan(segments = listOf(
                    CardioSegment("warmup", 5, CardioIntensity.EASY, 75, 90),
                    CardioSegment("steady", input.cardioMinutes, CardioIntensity.MODERATE, 75, 90),
                    CardioSegment("cooldown", 5, CardioIntensity.EASY, 70, 85))) else null,
                wellness = if (p.likes.any { it.contains("sauna", true) }) WellnessPlan(WellnessKind.SAUNA, 15, true) else null)
            // Trim to the time budget: drop a set from the largest low-priority items, then the last exercise.
            var guard = 0
            while (SessionEstimator.liftingMinutes(w) > input.liftingMinutes && guard++ < 30) {
                val idx = exercises.indices.filter { exercises[it].sets > 2 }.maxByOrNull { i -> (if (ExerciseCatalog[exercises[i].exerciseId]?.primary?.first()?.region() in priority) 0 else 10) + exercises[i].sets }
                exercises = if (idx != null) exercises.mapIndexed { i, e -> if (i == idx) e.copy(sets = e.sets - 1) else e } else exercises.dropLast(1)
                w = w.copy(exercises = exercises)
            }
            return w
        }

        val (workouts, schedule) = when {
            days.size <= 3 -> {
                val a = build("A", "Full Body A", "Legs · Push · Pull", fullA)
                val b = build("B", "Full Body B", "Hinge · Push · Pull · Arms", fullB)
                listOf(a, b) to days.mapIndexed { i, d -> d to if (i % 2 == 0) "A" else "B" }.toMap()
            }
            else -> {
                val a = build("A", "Upper", "Chest · Back · Shoulders · Arms", upper)
                val b = build("B", "Lower", "Legs · Core · Delts", lower)
                listOf(a, b) to days.take(6).mapIndexed { i, d -> d to if (i % 2 == 0) "A" else "B" }.toMap()
            }
        }
        val adaptation = when (p.experience) {
            ExperienceLevel.NEW, ExperienceLevel.RETURNING -> AdaptationPhase(8, 2, 3, 2)
            ExperienceLevel.INTERMEDIATE -> AdaptationPhase(3, 2, 3, 2)
            ExperienceLevel.ADVANCED -> null
        }
        return ProgrammeDefinition(
            id = "generated_" + days.joinToString(""), name = if (days.size <= 3) "Full Body Foundations" else "Upper / Lower",
            description = "Generated by Myoza from your consultation.", workouts = workouts, schedule = schedule,
            adaptation = adaptation, constraints = p.constraints.filter { it.strict }, author = "Myoza generator",
        )
    }
}
