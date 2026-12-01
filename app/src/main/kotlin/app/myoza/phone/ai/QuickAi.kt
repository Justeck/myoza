package app.myoza.phone.ai

import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.AppContainer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.Locale

/**
 * Small, frequent AI touches that always run on the cheapest current model (one short call each,
 * cached so nothing is generated twice). Everything here is optional: without a key the UI hides it.
 */
object QuickAi {
    private val briefLock = Mutex()

    @Serializable
    data class Brief(val date: String, val text: String, val focus: List<String> = emptyList(), val workoutId: String = "")

    private suspend fun lang(c: AppContainer): String {
        val s = c.settings.current()
        return ExerciseTexts.normalize(if (s.uiLanguage == "system") Locale.getDefault().toLanguageTag() else s.uiLanguage)
    }

    suspend fun cachedBrief(c: AppContainer, date: LocalDate = LocalDate.now()): Brief? =
        c.kv.get("ai.brief.$date", Brief.serializer())?.takeIf { it.date == date.toString() }

    /**
     * Morning brief for a training day: what to focus on today, grounded in the last sessions,
     * recovery data (only with consent) and weight trend. Generated at most once per day.
     */
    suspend fun ensureBrief(c: AppContainer, date: LocalDate = LocalDate.now()): Brief? = briefLock.withLock {
        val info = c.today.info(date)
        val workout = info.workout ?: return@withLock null
        cachedBrief(c, date)?.takeIf { it.workoutId == workout.id }?.let { return@withLock it }
        val s = c.settings.current()
        if (info.doneToday || !s.aiReports || !c.ai.available()) return@withLock null
        val language = lang(c)
        val last = workout.exercises.mapNotNull { e ->
            c.sessions.previous(e.exerciseId)?.let { p ->
                "${e.exerciseId} (${e.sets}x${e.repMin}-${e.repMax}): last ${p.date} " + p.sets.joinToString(",") { "${it.weightKg?.let(CoachContext::fmt) ?: "bw"}x${it.reps}${it.difficulty?.let { d -> "@$d" } ?: ""}" }
            } ?: "${e.exerciseId} (${e.sets}x${e.repMin}-${e.repMax}): no history yet"
        }
        val user = buildString {
            appendLine("TODAY ${date.dayOfWeek} — workout ${workout.name}" + (if (info.inAdaptation) " (adaptation session ${info.completedSessions + 1} of ${info.adaptationTotal})" else ""))
            workout.cardio?.let { appendLine("Cardio after lifting: " + it.segments.joinToString(" + ") { seg -> "${seg.minutes} min ${seg.intensity}" }) }
            appendLine("EXERCISES with last performance (weight x reps @difficulty 1-5):")
            last.forEach { appendLine("- $it") }
            if (s.reportsConsentHealthData) append(CoachContext.health(c, 3))
            appendLine()
            appendLine("Write the athlete's morning brief: 'brief' = at most 2 short sentences (max 40 words) on how to approach today, using recovery data if present. " +
                "'focus' = up to 3 bullets (max 12 words each) naming specific exercises with a concrete target taken ONLY from the numbers above (e.g. beat 11 reps at the same weight). " +
                "Never invent weights; for exercises without history say to find a weight with ~2 reps in reserve.")
        }
        val schema = S.obj("brief" to S.str(), "focus" to S.arr(S.str()))
        when (val out = c.ai.run(AiTask.DAILY_BRIEF, CoachContext.system(c, "You write a very short pre-workout brief.", language), listOf(AiMessage("user", CoachContext.athlete(c) + "\n" + user)), schema, BriefOut.serializer(), "daily_brief")) {
            is AiOutcome.Ok -> Brief(date.toString(), out.value.brief.trim(), out.value.focus.take(3).map { it.trim() }.filter { it.isNotEmpty() }, workout.id)
                .also { c.kv.put("ai.brief.$date", Brief.serializer(), it) }
            is AiOutcome.Unavailable -> null
        }
    }

    @Serializable private data class Answer(val answer: String)
    @Serializable private data class BriefOut(val brief: String, val focus: List<String> = emptyList())

    /** Personal setup advice for one exercise (machine + the athlete's body). Cached per exercise and language. */
    suspend fun exerciseSetup(c: AppContainer, exerciseId: String): AiOutcome<String> {
        val language = lang(c)
        val cacheKey = "ai.setup.$exerciseId.$language"
        c.kv.get(cacheKey, Answer.serializer())?.let { return AiOutcome.Ok(it.answer, "cache", 0.0) }
        val q = "Give my personal setup for this exercise on the machine: seat/pad/handle positions relative to my body, range of motion, and what I should feel. Max 90 words, short lines."
        val r = exerciseQuestion(c, exerciseId, q)
        if (r is AiOutcome.Ok) c.kv.put(cacheKey, Answer.serializer(), Answer(r.value))
        return r
    }

    /** Free question about one exercise, answered with the athlete's own history in context. */
    suspend fun exerciseQuestion(c: AppContainer, exerciseId: String, question: String): AiOutcome<String> {
        val language = lang(c)
        val s = c.settings.current()
        val name = c.texts.name(exerciseId, "en")
        val machine = c.texts.machineName(exerciseId, "en", s.machineLanguage)
        val history = c.sessions.exposures(exerciseId, limit = 3).joinToString("\n") { e ->
            "- ${LocalDate.ofEpochDay(e.dateEpochDay)}: " + e.sets.joinToString(",") { "${it.weightKg?.let(CoachContext::fmt) ?: "bw"}x${it.reps}${it.difficulty?.let { d -> "@$d" } ?: ""}${if (it.discomfort) " (discomfort)" else ""}" }
        }.ifBlank { "- no sets logged yet" }
        val user = "EXERCISE $exerciseId — $name${machine?.let { " (gym label: $it)" } ?: ""}\nMY RECENT SETS:\n$history\n\nQUESTION: ${question.take(500)}\n\n" +
            "Answer in at most 120 words, practical and specific to this machine and my body. If it sounds like pain or injury, say to stop and get it checked rather than diagnosing."
        return when (val out = c.ai.run(AiTask.COACH_CHAT, CoachContext.system(c, "You answer quick questions about one exercise.", language), listOf(AiMessage("user", CoachContext.athlete(c) + "\n" + user)), S.obj("answer" to S.str()), Answer.serializer(), "answer")) {
            is AiOutcome.Ok -> AiOutcome.Ok(out.value.answer.trim(), out.model, out.costUsd)
            is AiOutcome.Unavailable -> out
        }
    }
}
