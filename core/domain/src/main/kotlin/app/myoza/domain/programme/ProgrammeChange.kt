package app.myoza.domain.programme

import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.model.ProgrammeExercise
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Structured edits the AI coach (or an external assistant via Myoza Connect) may propose.
 * Proposals are validated and applied atomically, producing a new programme version; the previous
 * version is retained so every change is reversible. Historical workouts are never touched.
 */
@Serializable
sealed class ProgrammeOp {
    @Serializable @SerialName("set_prescription")
    data class SetPrescription(val workoutId: String, val key: String, val sets: Int? = null, val repMin: Int? = null, val repMax: Int? = null, val restSec: Int? = null, val targetRir: Int? = null) : ProgrammeOp()

    @Serializable @SerialName("replace_exercise")
    data class ReplaceExercise(val workoutId: String, val key: String, val exerciseId: String) : ProgrammeOp()

    @Serializable @SerialName("add_exercise")
    data class AddExercise(val workoutId: String, val exercise: ProgrammeExercise, val position: Int? = null) : ProgrammeOp()

    @Serializable @SerialName("remove_exercise")
    data class RemoveExercise(val workoutId: String, val key: String) : ProgrammeOp()

    @Serializable @SerialName("reorder")
    data class Reorder(val workoutId: String, val keys: List<String>) : ProgrammeOp()

    @Serializable @SerialName("set_cardio_minutes")
    data class SetCardioMinutes(val workoutId: String, val segmentIndex: Int, val minutes: Int) : ProgrammeOp()

    @Serializable @SerialName("reschedule")
    data class Reschedule(val schedule: Map<Int, String>) : ProgrammeOp()

    @Serializable @SerialName("replace_programme")
    data class ReplaceProgramme(val programme: ProgrammeDefinition) : ProgrammeOp()
}

@Serializable
data class ProgrammeChangeProposal(
    val summary: String,
    val rationale: String,
    val ops: List<ProgrammeOp>,
    /** "minor" changes may auto-apply under BALANCED autonomy; "major" need AUTONOMOUS or approval. */
    val magnitude: Magnitude = Magnitude.MINOR,
    val source: String = "coach",
) {
    @Serializable
    enum class Magnitude { MINOR, MAJOR }
}

object ProgrammeChanges {
    class ApplyException(msg: String) : Exception(msg)

    fun apply(base: ProgrammeDefinition, proposal: ProgrammeChangeProposal, now: Long): ProgrammeDefinition {
        var p = base
        for (op in proposal.ops) p = applyOp(p, op)
        return p.copy(version = base.version + 1, createdAt = now, id = base.id)
    }

    private fun applyOp(p: ProgrammeDefinition, op: ProgrammeOp): ProgrammeDefinition = when (op) {
        is ProgrammeOp.SetPrescription -> p.mapWorkout(op.workoutId) { w ->
            w.copy(exercises = w.exercises.map { e ->
                if (e.key != op.key) e else e.copy(
                    sets = op.sets ?: e.sets, repMin = op.repMin ?: e.repMin, repMax = op.repMax ?: e.repMax,
                    restSec = op.restSec ?: e.restSec, targetRir = op.targetRir ?: e.targetRir,
                )
            }).also { require(w.exercises.any { it.key == op.key }) { "Unknown exercise key ${op.key}" } }
        }
        is ProgrammeOp.ReplaceExercise -> p.mapWorkout(op.workoutId) { w ->
            require(w.exercises.any { it.key == op.key }) { "Unknown exercise key ${op.key}" }
            w.copy(exercises = w.exercises.map { if (it.key == op.key) it.copy(exerciseId = op.exerciseId) else it })
        }
        is ProgrammeOp.AddExercise -> p.mapWorkout(op.workoutId) { w ->
            val key = if (w.exercises.any { it.key == op.exercise.key }) op.exercise.key + "_" + (w.exercises.size + 1) else op.exercise.key
            val ex = op.exercise.copy(key = key)
            val list = w.exercises.toMutableList()
            val pos = op.position?.coerceIn(0, list.size) ?: list.size
            list.add(pos, ex)
            w.copy(exercises = list)
        }
        is ProgrammeOp.RemoveExercise -> p.mapWorkout(op.workoutId) { w -> w.copy(exercises = w.exercises.filterNot { it.key == op.key }) }
        is ProgrammeOp.Reorder -> p.mapWorkout(op.workoutId) { w ->
            val byKey = w.exercises.associateBy { it.key }
            val ordered = op.keys.mapNotNull { byKey[it] }
            w.copy(exercises = ordered + w.exercises.filter { it.key !in op.keys })
        }
        is ProgrammeOp.SetCardioMinutes -> p.mapWorkout(op.workoutId) { w ->
            val c = w.cardio ?: return@mapWorkout w
            w.copy(cardio = c.copy(segments = c.segments.mapIndexed { i, s -> if (i == op.segmentIndex) s.copy(minutes = op.minutes.coerceIn(0, 120)) else s }))
        }
        is ProgrammeOp.Reschedule -> p.copy(schedule = op.schedule)
        is ProgrammeOp.ReplaceProgramme -> op.programme.copy(id = p.id, adaptation = op.programme.adaptation)
    }

    private fun ProgrammeDefinition.mapWorkout(id: String, f: (app.myoza.domain.model.WorkoutTemplate) -> app.myoza.domain.model.WorkoutTemplate): ProgrammeDefinition {
        if (workouts.none { it.id == id }) throw ApplyException("Unknown workout '$id'")
        return try {
            copy(workouts = workouts.map { if (it.id == id) f(it) else it })
        } catch (e: IllegalArgumentException) {
            throw ApplyException(e.message ?: "Invalid operation")
        }
    }
}
