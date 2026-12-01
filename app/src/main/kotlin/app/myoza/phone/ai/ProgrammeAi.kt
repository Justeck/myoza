package app.myoza.phone.ai

import app.myoza.domain.MyozaJson
import app.myoza.domain.model.*
import app.myoza.domain.programme.ProgrammeValidator
import app.myoza.phone.AppContainer
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.onboarding.OnboardingDraft
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable data class WireExercise(val key: String, val exerciseId: String, val sets: Int, val repMin: Int, val repMax: Int, val restSec: Int, val targetRir: Int)
@Serializable data class WireWorkout(val id: String, val name: String, val focus: String, val exercises: List<WireExercise>, val cardioMinutes: Int? = null)
@Serializable data class WireDay(val day: Int, val workoutId: String)
@Serializable data class WireProgramme(val name: String, val description: String, val workouts: List<WireWorkout>, val schedule: List<WireDay>, val rationale: String)

/** AI programme design with schema-constrained output, local validation and one self-correction round. */
object ProgrammeAi {
    private val schema = S.obj(
        "name" to S.str(), "description" to S.str(),
        "workouts" to S.arr(S.obj(
            "id" to S.str("Short id like A, B, C"), "name" to S.str(), "focus" to S.str(),
            "exercises" to S.arr(S.obj("key" to S.str(), "exerciseId" to S.str("Must be a valid Myoza exercise id"), "sets" to S.int(), "repMin" to S.int(), "repMax" to S.int(), "restSec" to S.int(), "targetRir" to S.int())),
            "cardioMinutes" to S.int("Moderate cycling minutes after weights, or null", nullable = true),
        )),
        "schedule" to S.arr(S.obj("day" to S.int("ISO weekday 1=Mon..7=Sun"), "workoutId" to S.str())),
        "rationale" to S.str("2-4 sentences explaining the design"),
    )

    private fun WireProgramme.toDefinition(base: ProgrammeDefinition): ProgrammeDefinition = base.copy(
        name = name, description = description,
        workouts = workouts.map { w ->
            WorkoutTemplate(w.id, w.name, w.focus, w.exercises.mapIndexed { i, e -> ProgrammeExercise(e.key.ifBlank { "${w.id.lowercase()}${i + 1}" }, e.exerciseId, e.sets, e.repMin, e.repMax, e.restSec, e.targetRir) },
                cardio = w.cardioMinutes?.takeIf { it > 0 }?.let { CardioPlan(segments = listOf(CardioSegment("warmup", 5, CardioIntensity.EASY, 75, 90), CardioSegment("steady", it, CardioIntensity.MODERATE, 75, 90), CardioSegment("cooldown", 5, CardioIntensity.EASY, 70, 85))) },
                wellness = base.workouts.firstOrNull()?.wellness)
        },
        schedule = schedule.associate { it.day to it.workoutId }, author = "Myoza Coach",
    )

    suspend fun design(c: AppContainer, profile: UserProfile, d: OnboardingDraft, draft: ProgrammeDefinition): Result<ProgrammeDefinition> {
        val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
        val strict = profile.constraints.filter { it.strict }
        val sys = CoachContext.system(c, "You design complete, evidence-based training programmes.", lang)
        val base = buildString {
            appendLine("Design the athlete's programme. Training days: ${d.days.joinToString { CoachContext.dayName(it) }} (others are rest). About ${d.liftingMinutes} minutes of weights per session.")
            appendLine("Athlete: " + MyozaJson.encodeToString(UserProfile.serializer(), profile))
            appendLine("Starting draft from the deterministic generator (improve it, keep what is good): " + MyozaJson.encodeToString(ProgrammeDefinition.serializer(), draft.copy(constraints = emptyList())))
            appendLine("Valid exercise ids: ${CoachContext.exerciseIds()}")
            appendLine("Use machines and cables where possible. Do not include weights. Prioritise the athlete's priority regions.")
        }
        val messages = mutableListOf(AiMessage("user", base))
        repeat(2) { attempt ->
            when (val out = c.ai.run(AiTask.PROGRAMME_GENERATION, sys, messages, schema, WireProgramme.serializer(), "programme")) {
                is AiOutcome.Ok -> {
                    val def = out.value.toDefinition(draft)
                    val v = ProgrammeValidator.validate(def, strict, profile.availableEquipment)
                    if (v.ok) return Result.success(def.copy(description = out.value.rationale))
                    if (attempt == 0) {
                        messages += AiMessage("assistant", MyozaJson.encodeToString(WireProgramme.serializer(), out.value))
                        messages += AiMessage("user", "The programme failed validation: " + v.errors.joinToString("; ") { "${it.path}: ${it.message}" } + ". Fix these and return the corrected programme.")
                    } else return Result.failure(IllegalStateException(v.errors.joinToString("; ") { it.message }))
                }
                is AiOutcome.Unavailable -> return Result.failure(IllegalStateException("AI unavailable: ${out.reason}"))
            }
        }
        return Result.failure(IllegalStateException("Could not design a valid programme"))
    }
}
