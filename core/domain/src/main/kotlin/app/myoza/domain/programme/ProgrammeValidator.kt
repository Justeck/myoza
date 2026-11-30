package app.myoza.domain.programme

import app.myoza.domain.model.*
import kotlinx.serialization.Serializable

@Serializable
data class ValidationIssue(val severity: Severity, val path: String, val code: String, val message: String) {
    @Serializable
    enum class Severity { ERROR, WARNING }
}

@Serializable
data class ValidationResult(val issues: List<ValidationIssue>) {
    val ok: Boolean get() = issues.none { it.severity == ValidationIssue.Severity.ERROR }
    val errors get() = issues.filter { it.severity == ValidationIssue.Severity.ERROR }
    val warnings get() = issues.filter { it.severity == ValidationIssue.Severity.WARNING }
}

/**
 * Validates programmes coming from the user, the AI coach or external assistants (Myoza Connect).
 * The same rules run before every programme change is applied, so strict constraints can never be
 * violated regardless of where a programme came from.
 */
object ProgrammeValidator {

    fun validate(p: ProgrammeDefinition, strictConstraints: List<Constraint> = emptyList(), equipment: List<EquipmentType>? = null): ValidationResult {
        val issues = mutableListOf<ValidationIssue>()
        fun err(path: String, code: String, msg: String) { issues += ValidationIssue(ValidationIssue.Severity.ERROR, path, code, msg) }
        fun warn(path: String, code: String, msg: String) { issues += ValidationIssue(ValidationIssue.Severity.WARNING, path, code, msg) }

        if (p.id.isBlank()) err("id", "required", "Programme id is required")
        if (p.name.isBlank()) err("name", "required", "Programme name is required")
        if (p.workouts.isEmpty()) err("workouts", "empty", "At least one workout is required")
        if (p.workouts.map { it.id }.toSet().size != p.workouts.size) err("workouts", "duplicate_id", "Workout ids must be unique")

        p.schedule.forEach { (day, wid) ->
            if (day !in 1..7) err("schedule.$day", "bad_day", "Day must be 1 (Monday) … 7 (Sunday)")
            if (p.workout(wid) == null) err("schedule.$day", "unknown_workout", "Schedule references unknown workout '$wid'")
        }
        if (p.schedule.isEmpty()) err("schedule", "empty", "Schedule has no training days")

        val allConstraints = (p.constraints + strictConstraints).distinct()
        p.workouts.forEachIndexed { wi, w ->
            val base = "workouts[$wi]"
            if (w.exercises.isEmpty()) err("$base.exercises", "empty", "Workout '${w.name}' has no exercises")
            if (w.exercises.map { it.key }.toSet().size != w.exercises.size) err("$base.exercises", "duplicate_key", "Exercise keys must be unique within a workout")
            w.exercises.forEachIndexed { ei, e ->
                val path = "$base.exercises[$ei]"
                val def = ExerciseCatalog[e.exerciseId]
                if (def == null) err("$path.exerciseId", "unknown_exercise", "Unknown exercise id '${e.exerciseId}'. Use list_exercises to find valid ids.")
                if (e.sets !in 1..10) err("$path.sets", "range", "Sets must be 1–10")
                if (e.repMin !in 1..100 || e.repMax !in 1..100) err("$path.reps", "range", "Reps must be 1–100")
                if (e.repMin > e.repMax) err("$path.reps", "order", "repMin must be ≤ repMax")
                if (e.restSec !in 15..600) err("$path.restSec", "range", "Rest must be 15–600 seconds")
                if (e.targetRir !in 0..5) err("$path.targetRir", "range", "Target RIR must be 0–5")
                if (e.repMax > 30) warn("$path.reps", "high_reps", "Very high rep targets")
                if (def != null && equipment != null && def.equipment !in equipment && def.equipment != EquipmentType.BODYWEIGHT)
                    warn("$path.exerciseId", "equipment", "Requires ${def.equipment}, which may be unavailable")
                allConstraints.filter { it.kind == ConstraintKind.EXCLUDE_EXERCISE && it.value == e.exerciseId }.forEach {
                    if (it.strict) err(path, "constraint_excluded", "Exercise '${e.exerciseId}' is excluded by a strict constraint") else warn(path, "pref_excluded", "Exercise is disliked")
                }
                allConstraints.filter { it.kind == ConstraintKind.EXCLUDE_EQUIPMENT && def?.equipment?.name == it.value }.forEach {
                    if (it.strict) err(path, "constraint_equipment", "Equipment ${it.value} is excluded by a strict constraint")
                }
            }
            val sets = w.workingSets
            if (sets > 30) warn("$base", "volume", "More than 30 working sets in one session")
            val liftMinutes = SessionEstimator.liftingMinutes(w)
            allConstraints.filter { it.kind == ConstraintKind.MAX_LIFTING_MINUTES }.forEach { c ->
                val max = c.value.toIntOrNull() ?: return@forEach
                if (liftMinutes > max * 1.15) {
                    if (c.strict) err(base, "constraint_time", "Estimated ${liftMinutes} min of weights exceeds the $max min limit")
                    else warn(base, "time", "Estimated ${liftMinutes} min of weights (target $max)")
                }
            }
            allConstraints.filter { it.kind == ConstraintKind.MAX_SESSION_MINUTES }.forEach { c ->
                val max = c.value.toIntOrNull() ?: return@forEach
                val total = liftMinutes + (w.cardio?.totalMinutes ?: 0) + w.cooldownMinutes
                if (total > max * 1.1) {
                    if (c.strict) err(base, "constraint_session_time", "Session estimate $total min exceeds $max min") else warn(base, "session_time", "Session estimate $total min (target $max)")
                }
            }
            if (allConstraints.any { it.kind == ConstraintKind.KEEP_CARDIO && it.strict } && w.cardio == null)
                err(base, "constraint_cardio", "Cardio must be kept in every session")
        }

        allConstraints.filter { it.kind == ConstraintKind.REST_DAY }.forEach { c ->
            val day = c.value.toIntOrNull() ?: return@forEach
            if (p.schedule.containsKey(day)) {
                if (c.strict) err("schedule.$day", "constraint_rest_day", "Day $day must remain a rest day") else warn("schedule.$day", "rest_day", "Day $day is preferred as rest")
            }
        }
        allConstraints.filter { it.kind == ConstraintKind.MAX_TRAINING_DAYS }.forEach { c ->
            val max = c.value.toIntOrNull() ?: return@forEach
            if (p.schedule.size > max) {
                if (c.strict) err("schedule", "constraint_days", "More than $max training days") else warn("schedule", "days", "More than $max training days")
            }
        }

        // Muscle balance hints
        val weekly = weeklySetsByRegion(p)
        if ((weekly[BodyRegion.BACK] ?: 0) * 1.0 < (weekly[BodyRegion.CHEST] ?: 0) * 0.6)
            warn("balance", "push_pull", "Pulling volume is low relative to pushing")
        return ValidationResult(issues)
    }

    fun weeklySetsByRegion(p: ProgrammeDefinition): Map<BodyRegion, Int> {
        val out = mutableMapOf<BodyRegion, Int>()
        p.schedule.values.forEach { wid ->
            p.workout(wid)?.exercises?.forEach { e ->
                val def = ExerciseCatalog[e.exerciseId] ?: return@forEach
                val region = def.primary.first().region()
                out[region] = (out[region] ?: 0) + e.sets
            }
        }
        return out
    }
}

object SessionEstimator {
    /** Estimated minutes of weight training including rests and transitions. */
    fun liftingMinutes(w: WorkoutTemplate, maxSets: Int? = null): Int {
        var sec = 0.0
        w.exercises.forEach { e ->
            val def = ExerciseCatalog[e.exerciseId]
            val sets = maxSets?.let { minOf(it, e.sets) } ?: e.sets
            val reps = (e.repMin + e.repMax) / 2.0
            val setSec = reps * (def?.secondsPerRep ?: 3.5) + 10
            sec += sets * setSec + (sets - 1).coerceAtLeast(0) * e.restSec + 75 // transition/setup
        }
        return (sec / 60.0).toInt() + 1
    }

    fun totalMinutes(w: WorkoutTemplate, includeWellness: Boolean, maxSets: Int? = null): Int =
        liftingMinutes(w, maxSets) + (w.cardio?.totalMinutes ?: 0) + w.cooldownMinutes + if (includeWellness) (w.wellness?.minutes ?: 0) else 0
}
