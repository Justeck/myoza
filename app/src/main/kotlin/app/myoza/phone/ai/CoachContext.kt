package app.myoza.phone.ai

import app.myoza.data.repo.HealthRepository
import app.myoza.domain.model.ConstraintKind
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.MetricKind
import app.myoza.phone.AppContainer
import java.time.LocalDate
import java.util.Locale

/**
 * Builds compact, token-efficient context for the coach. Long-term history is summarised into a
 * few lines per session plus durable "coach memory" facts instead of sending raw logs.
 */
object CoachContext {

    fun languageName(tag: String): String = Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { "English" }

    suspend fun system(c: AppContainer, role: String, language: String): String {
        val p = c.profiles.current()
        val strict = p.constraints.filter { it.strict }
        val flexible = p.constraints.filter { !it.strict }
        return buildString {
            appendLine("You are Myoza Coach, an evidence-based strength and physique coach inside the Myoza app. $role")
            appendLine("Write in ${languageName(language)}. Be direct, specific and encouraging; no fluff, no emojis, no medical diagnoses.")
            appendLine("Principles: double progression, effort measured by reps in reserve (RIR), progressive overload, adequate recovery, sustainable habits. Never encourage dehydration, crash dieting or weight cutting. Sauna is relaxation, not fat loss.")
            appendLine("Distinguish measured facts from estimates. Machine weight increases are not direct proof of muscle growth. Heart rate alone does not measure muscular effort; the user's difficulty ratings are authoritative.")
            appendLine("Difficulty scale: 1 Very easy (5+ RIR), 2 Easy (3-4), 3 Ideal (2), 4 Hard (1), 5 Max (0).")
            if (strict.isNotEmpty()) appendLine("STRICT constraints (never violate): " + strict.joinToString("; ") { it.description.ifBlank { "${it.kind} ${it.value}" } })
            if (flexible.isNotEmpty()) appendLine("Flexible preferences: " + flexible.joinToString("; ") { it.description.ifBlank { "${it.kind} ${it.value}" } })
            appendLine("Coaching autonomy: ${p.coachAutonomy}.")
            appendLine("Nutrition: you are also the athlete's nutrition coach. Calorie and macro numbers come from the app's deterministic engine; never invent them. Food allergies and required diets are strict.")
            appendLine("Supplements: lead with well-established evidence; you may mention promising low-risk options, clearly labelled as not fully established.")
            appendLine("Medications the athlete logs (including performance-enhancing drugs) are their own decision: factor them into recovery, progress and nutrition expectations matter-of-factly. Do not moralise or repeatedly suggest doctors or bloodwork; never suggest doses, cycles or sources.")
        }
    }

    /**
     * Nutrition summary: targets, the last [days] days of intake (complete days only for averages), strict food rules and
     * the athlete's supplements/medications. Compact by design.
     */
    suspend fun nutrition(c: AppContainer, days: Int = 7, includeMedications: Boolean = true): String {
        val n = c.nutrition
        val t = runCatching { n.targets() }.getOrNull() ?: return "NUTRITION: not set up"
        val prefs = n.prefs()
        val today = LocalDate.now()
        val entries = c.food.range(today.minusDays(days.toLong()).toString(), today.toString()).filter { it.deletedAt == null }
        val byDay = entries.groupBy { it.day }
        return buildString {
            appendLine("NUTRITION (targets from the app; ${t.basis.lowercase()} estimate, expenditure ~${t.expenditure.toInt()} kcal)")
            appendLine("- Daily targets: ${t.kcal.toInt()} kcal, protein ${t.protein.toInt()} g, carbs ${t.carbs.toInt()} g, fat ${t.fat.toInt()} g, water ${(t.waterMl / 1000).let(::fmt)} L" +
                (t.reason.takeIf { it.isNotBlank() }?.let { "; last change: $it" } ?: ""))
            if (prefs.allergies.isNotEmpty()) appendLine("- STRICT allergies: ${prefs.allergies.joinToString()}")
            if (prefs.diets.isNotEmpty()) appendLine("- STRICT diet: ${prefs.diets.joinToString()}")
            if (prefs.excludeWords.isNotEmpty()) appendLine("- Never: ${prefs.excludeWords.joinToString()}")
            if (prefs.dislikes.isNotEmpty()) appendLine("- Dislikes: ${prefs.dislikes.joinToString()}")
            if (byDay.isEmpty()) appendLine("- No food logged in the last $days days")
            else byDay.entries.sortedByDescending { it.key }.forEach { (d, l) ->
                val tot = n.totals(l)
                val caffeine = l.sumOf { c.food.nutrientsOf(it)[app.myoza.domain.nutrition.N.CAFFEINE] ?: 0.0 }
                val alcohol = l.sumOf { c.food.nutrientsOf(it)[app.myoza.domain.nutrition.N.ALCOHOL] ?: 0.0 }
                appendLine("- $d: ${tot.nutrients.kcal?.toInt() ?: 0} kcal, P ${tot.nutrients.protein?.toInt() ?: 0} g, water ${fmt(tot.waterMl / 1000)} L" +
                    (if (caffeine > 0) ", caffeine ${caffeine.toInt()} mg" else "") + (if (alcohol > 0) ", alcohol ${alcohol.toInt()} g" else "") +
                    " (${l.count { it.kind != "WATER" }} items)")
            }
            runCatching { c.foodModules.coachLines() }.getOrDefault(emptyList()).forEach { appendLine("- $it") }
            val mine = runCatching { c.supplements.mine() }.getOrDefault(emptyList()).map { it.second }
                .filter { includeMedications || it.kind != "MEDICATION" }
            if (mine.isNotEmpty()) appendLine("- Takes: " + mine.joinToString("; ") {
                "${if (it.kind == "MEDICATION") "medication " else ""}${it.name} ${fmt(it.dose)} ${it.doseUnit} ${it.schedule.lowercase().replace('_', ' ')}${it.note.takeIf { n -> n.isNotBlank() }?.let { n -> " ($n)" } ?: ""}"
            })
        }
    }

    suspend fun athlete(c: AppContainer): String {
        val p = c.profiles.current()
        val weight = c.body.latest(MetricKind.WEIGHT.name)
        val age = p.birthYear?.let { LocalDate.now().year - it }
        return buildString {
            appendLine("ATHLETE")
            appendLine("- ${listOfNotNull(p.sex.name.lowercase().takeIf { it != "unspecified" }, age?.let { "$it y" }, p.heightCm?.let { "${it.toInt()} cm" }, weight?.let { "latest weight ${it.value} kg" }).joinToString(", ")}")
            if (p.targetWeightMinKg != null) appendLine("- Target weight ${p.targetWeightMinKg}-${p.targetWeightMaxKg} kg")
            appendLine("- Goal ${p.goal}${p.secondaryGoal?.let { " then $it" } ?: ""}; priorities ${p.priorityRegions.joinToString()}; lower priority ${p.deprioritisedRegions.joinToString()}")
            if (p.physiqueReference.isNotBlank()) appendLine("- Physique reference: ${p.physiqueReference}")
            if (p.goalNotes.isNotBlank()) appendLine("- ${p.goalNotes}")
            if (p.historyNotes.isNotBlank()) appendLine("- History: ${p.historyNotes}")
            if (p.likes.isNotEmpty()) appendLine("- Likes: ${p.likes.joinToString()}; dislikes: ${p.dislikes.joinToString()}")
            if (p.limitations.isNotEmpty()) appendLine("- Limitations: ${p.limitations.joinToString()}")
            if (p.lifestyleNotes.isNotBlank()) appendLine("- Lifestyle: ${p.lifestyleNotes}")
            p.karting?.takeIf { it.enabled }?.let { appendLine("- Weight limit (${it.kind.name.lowercase()}${it.label.takeIf { l -> l.isNotBlank() }?.let { l -> " - $l" } ?: ""}): keep body${if (it.equipmentKg > 0) " + gear (${it.equipmentKg} kg)" else ""} under ${it.targetTotalKg} kg") }
            val mem = c.reports.memoryEntries()
            if (mem.isNotEmpty()) { appendLine("COACH MEMORY"); mem.takeLast(25).forEach { appendLine("- ${it.key}: ${it.value}") } }
        }
    }

    suspend fun programme(c: AppContainer): String {
        val p = c.programmes.current() ?: return "PROGRAMME: none"
        return buildString {
            appendLine("PROGRAMME ${p.id} v${p.version} \"${p.name}\" schedule ${p.schedule.entries.sortedBy { it.key }.joinToString { "${dayName(it.key)}=${it.value}" }}")
            p.workouts.forEach { w ->
                appendLine("Workout ${w.id} ${w.name}: " + w.exercises.joinToString("; ") { "${it.key} ${it.exerciseId} ${it.sets}x${it.repMin}-${it.repMax} rest ${it.restSec}s" } +
                    (w.cardio?.let { " | cardio " + it.segments.joinToString("+") { s -> "${s.minutes}min ${s.intensity}" } } ?: ""))
            }
            p.adaptation?.let { appendLine("Adaptation: first ${it.sessions} sessions max ${it.maxSetsPerExercise} sets, RIR ${it.startRir}->${it.endRir}") }
        }
    }

    suspend fun recentSessions(c: AppContainer, limit: Int = 8): String {
        val sessions = c.sessions.completed().take(limit)
        if (sessions.isEmpty()) return "RECENT SESSIONS: none yet"
        return buildString {
            appendLine("RECENT SESSIONS (newest first)")
            sessions.forEach { s ->
                val sets = c.sessions.setsForSession(s.sessionId).filter { it.kind != "WARMUP" }
                val byEx = sets.groupBy { it.exerciseId }.entries.joinToString("; ") { (id, l) ->
                    "$id " + l.joinToString(",") { "${it.weightKg?.let(::fmt) ?: "bw"}x${it.reps}${it.difficulty?.let { d -> "@$d" } ?: ""}" }
                }
                appendLine("- ${s.date} ${s.workoutName}: ${s.completedSets}/${s.plannedSets} sets, ${s.durationMin} min${s.cardioMin?.let { ", cardio ${fmt(it)} min" } ?: ""}. $byEx")
            }
        }
    }

    suspend fun health(c: AppContainer, days: Int = 7): String {
        val today = LocalDate.now().toEpochDay()
        val types = listOf(HealthRepository.SLEEP_HOURS, HealthRepository.HRV_MS, HealthRepository.RESTING_HR, HealthRepository.STEPS)
        val lines = types.mapNotNull { t ->
            val v = c.health.range(t, today - days, today)
            if (v.isEmpty()) null else "$t: " + v.joinToString { "${LocalDate.ofEpochDay(it.epochDay).dayOfWeek.name.take(3)} ${fmt(it.value)}" }
        }
        val weights = c.body.allMeasurements().filter { it.kind == MetricKind.WEIGHT.name }.take(10)
        return buildString {
            appendLine("HEALTH (last $days days; device estimates)")
            if (lines.isEmpty()) appendLine("- no health data available") else lines.forEach { appendLine("- $it") }
            if (weights.isNotEmpty()) appendLine("- weigh-ins: " + weights.joinToString { "${java.time.Instant.ofEpochMilli(it.takenAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()} ${it.value}kg" })
        }
    }

    fun exerciseIds(): String = ExerciseCatalog.liftingExercises.joinToString(", ") { it.id }

    fun dayName(d: Int) = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[(d - 1).coerceIn(0, 6)]
    fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(Locale.US, v)

    @Suppress("unused") private val kinds = ConstraintKind.entries
}
