package app.myoza.domain.session

import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.LoadType
import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.progression.Exposure
import app.myoza.domain.progression.ProgressionEngine
import app.myoza.domain.progression.ProgressionInput
import kotlin.math.roundToInt

/** Per-user machine knowledge relevant for planning. */
data class MachineInfo(val id: String, val incrementKg: Double?, val weightStepKg: Double?, val minWeightKg: Double = 0.0)

data class PlannerContext(
    val programme: ProgrammeDefinition,
    val workoutId: String,
    val date: String,
    /** Number of completed (non-discarded) sessions in this programme lineage — drives adaptation. */
    val completedSessions: Int,
    val history: (exerciseId: String) -> List<Exposure>,
    val previous: (exerciseId: String) -> PreviousPerformance?,
    val machine: (exerciseId: String) -> MachineInfo?,
    val readiness: Int? = null,
    /** Pre-workout edits by the user, keyed by programme exercise key. */
    val weightOverrides: Map<String, Double?> = emptyMap(),
)

object SessionPlanner {

    fun adaptationTargetRir(programme: ProgrammeDefinition, completedSessions: Int, baseRir: Int): Int {
        val a = programme.adaptation ?: return baseRir
        if (completedSessions >= a.sessions) return baseRir
        val t = completedSessions.toDouble() / a.sessions.coerceAtLeast(1)
        return (a.startRir + (a.endRir - a.startRir) * t).roundToInt().coerceAtLeast(baseRir)
    }

    fun inAdaptation(programme: ProgrammeDefinition, completedSessions: Int): Boolean =
        programme.adaptation?.let { completedSessions < it.sessions } ?: false

    fun plan(ctx: PlannerContext, sessionId: String): SessionPlan {
        val workout = ctx.programme.workout(ctx.workoutId) ?: error("Unknown workout ${ctx.workoutId}")
        val adapting = inAdaptation(ctx.programme, ctx.completedSessions)
        val adaptation = ctx.programme.adaptation
        val exercises = workout.exercises.map { pe ->
            val def = ExerciseCatalog[pe.exerciseId]
            val machine = ctx.machine(pe.exerciseId)
            val increment = machine?.incrementKg ?: def?.defaultIncrementKg ?: 2.5
            val rir = adaptationTargetRir(ctx.programme, ctx.completedSessions, pe.targetRir)
            val rec = ProgressionEngine.recommend(
                ProgressionInput(
                    repMin = pe.repMin, repMax = pe.repMax, targetRir = rir, incrementKg = increment,
                    history = ctx.history(pe.exerciseId), machineId = machine?.id, inAdaptation = adapting,
                    readiness = ctx.readiness, minWeightKg = machine?.minWeightKg ?: 0.0, weightStepKg = machine?.weightStepKg,
                    bodyweight = def?.loadType == LoadType.BODYWEIGHT,
                ),
            )
            val sets = if (adapting && adaptation != null) minOf(pe.sets, adaptation.maxSetsPerExercise) else pe.sets
            val weight = if (ctx.weightOverrides.containsKey(pe.key)) ctx.weightOverrides[pe.key]
            else if (def?.loadType == LoadType.BODYWEIGHT) null else rec.weightKg
            PlannedExercise(
                key = pe.key, exerciseId = pe.exerciseId,
                sets = List(sets) { SetTarget(weight, pe.repMin, pe.repMax) },
                restSec = pe.restSec, targetRir = rir, incrementKg = increment, machineId = machine?.id,
                recommendation = rec, previous = ctx.previous(pe.exerciseId),
                secondsPerRep = def?.secondsPerRep ?: 3.5,
                warmupSuggested = false,
            )
        }.let { list ->
            // Suggest a warm-up set for the first exercise of each primary region.
            val seen = mutableSetOf<String>()
            list.map { pe ->
                val region = ExerciseCatalog[pe.exerciseId]?.primary?.firstOrNull()?.name ?: pe.exerciseId
                if (seen.add(region) && ExerciseCatalog[pe.exerciseId]?.loadType == LoadType.EXTERNAL_WEIGHT) pe.copy(warmupSuggested = true) else pe
            }
        }
        return SessionPlan(
            sessionId = sessionId, workoutId = workout.id, workoutName = workout.name,
            programmeId = ctx.programme.id, programmeVersion = ctx.programme.version, date = ctx.date,
            exercises = exercises, cardio = workout.cardio, cooldownMinutes = workout.cooldownMinutes, wellness = workout.wellness,
            adaptationSession = if (adapting) ctx.completedSessions + 1 else null,
            adaptationTotal = if (adapting) adaptation?.sessions else null,
        )
    }
}
