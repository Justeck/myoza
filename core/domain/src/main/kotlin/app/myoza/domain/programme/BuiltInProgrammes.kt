package app.myoza.domain.programme

import app.myoza.domain.model.*

/** Public, non-personal programme templates shipped with the app. */
object BuiltInProgrammes {

    private val standardCardio = CardioPlan(
        segments = listOf(
            CardioSegment("warmup", 5, CardioIntensity.EASY, 75, 90),
            CardioSegment("steady", 20, CardioIntensity.MODERATE, 75, 90),
            CardioSegment("cooldown", 5, CardioIntensity.EASY, 70, 85),
        ),
    )

    /** Upper/Lower machine-based aesthetics split (4 days). */
    val upperLowerAesthetic = ProgrammeDefinition(
        id = "upper_lower_aesthetic",
        name = "Upper / Lower Aesthetic",
        description = "Four machine-based sessions a week prioritising chest, back, shoulders and arms, with legs maintained, steady cycling and an optional sauna.",
        workouts = listOf(
            WorkoutTemplate(
                id = "A", name = "Upper", focus = "Chest · Back · Shoulders · Arms",
                exercises = listOf(
                    ProgrammeExercise("a1", "incline_chest_press_machine", 3, 8, 12, 120),
                    ProgrammeExercise("a2", "lat_pulldown", 3, 8, 12, 120),
                    ProgrammeExercise("a3", "seated_cable_row", 3, 8, 12, 120),
                    ProgrammeExercise("a4", "chest_press_machine", 3, 8, 12, 120),
                    ProgrammeExercise("a5", "lateral_raise_machine", 3, 12, 15, 90),
                    ProgrammeExercise("a6", "preacher_curl_machine", 2, 10, 15, 90),
                    ProgrammeExercise("a7", "cable_triceps_pushdown", 2, 10, 15, 90),
                ),
                cardio = standardCardio, cooldownMinutes = 10, wellness = WellnessPlan(WellnessKind.SAUNA, 15, optional = true),
            ),
            WorkoutTemplate(
                id = "B", name = "Lower + Core + Shoulders", focus = "Legs · Abs · Delts",
                exercises = listOf(
                    ProgrammeExercise("b1", "leg_press", 2, 10, 12, 120),
                    ProgrammeExercise("b2", "seated_leg_curl", 3, 10, 15, 120),
                    ProgrammeExercise("b3", "hip_thrust_machine", 2, 10, 12, 120),
                    ProgrammeExercise("b4", "calf_raise_machine", 2, 12, 15, 90),
                    ProgrammeExercise("b5", "ab_crunch_machine", 3, 10, 15, 90),
                    ProgrammeExercise("b6", "reverse_crunch", 2, 12, 15, 60),
                    ProgrammeExercise("b7", "reverse_pec_deck", 2, 12, 15, 90),
                    ProgrammeExercise("b8", "lateral_raise_machine", 2, 12, 15, 90),
                ),
                cardio = standardCardio, cooldownMinutes = 10, wellness = WellnessPlan(WellnessKind.SAUNA, 15, optional = true),
            ),
        ),
        schedule = mapOf(1 to "A", 2 to "B", 4 to "A", 5 to "B"),
        adaptation = AdaptationPhase(sessions = 8, maxSetsPerExercise = 2, startRir = 3, endRir = 2),
        constraints = listOf(
            Constraint(ConstraintKind.MAX_LIFTING_MINUTES, "60", "About 60 minutes of weights"),
            Constraint(ConstraintKind.KEEP_CARDIO, "", "Cycling after every gym session"),
        ),
    )

    /** Three full-body sessions a week for beginners with machines. */
    val fullBodyBeginner = ProgrammeDefinition(
        id = "full_body_3",
        name = "Full Body Foundations",
        description = "Three full-body machine sessions a week. Ideal for beginners and busy weeks.",
        workouts = listOf(
            WorkoutTemplate(
                id = "F1", name = "Full Body A", focus = "Push · Pull · Legs",
                exercises = listOf(
                    ProgrammeExercise("f1", "leg_press", 3, 10, 12, 120),
                    ProgrammeExercise("f2", "chest_press_machine", 3, 8, 12, 120),
                    ProgrammeExercise("f3", "lat_pulldown", 3, 8, 12, 120),
                    ProgrammeExercise("f4", "seated_leg_curl", 2, 10, 15, 90),
                    ProgrammeExercise("f5", "lateral_raise_machine", 2, 12, 15, 90),
                    ProgrammeExercise("f6", "ab_crunch_machine", 2, 10, 15, 60),
                ),
                cardio = CardioPlan(segments = listOf(CardioSegment("steady", 15, CardioIntensity.MODERATE, 75, 90))),
            ),
            WorkoutTemplate(
                id = "F2", name = "Full Body B", focus = "Pull · Push · Hinge",
                exercises = listOf(
                    ProgrammeExercise("g1", "hip_thrust_machine", 3, 10, 12, 120),
                    ProgrammeExercise("g2", "seated_row_machine", 3, 8, 12, 120),
                    ProgrammeExercise("g3", "incline_chest_press_machine", 3, 8, 12, 120),
                    ProgrammeExercise("g4", "leg_extension", 2, 12, 15, 90),
                    ProgrammeExercise("g5", "preacher_curl_machine", 2, 10, 15, 60),
                    ProgrammeExercise("g6", "cable_triceps_pushdown", 2, 10, 15, 60),
                ),
                cardio = CardioPlan(segments = listOf(CardioSegment("steady", 15, CardioIntensity.MODERATE, 75, 90))),
            ),
        ),
        schedule = mapOf(1 to "F1", 3 to "F2", 5 to "F1"),
        adaptation = AdaptationPhase(sessions = 6),
    )

    val all = listOf(upperLowerAesthetic, fullBodyBeginner)
}
