package app.myoza.phone.ai

import app.myoza.domain.MyozaJson
import app.myoza.domain.model.*
import app.myoza.domain.programme.ProgrammeGenerator
import app.myoza.domain.programme.ProgrammeValidator
import app.myoza.phone.AppContainer
import app.myoza.phone.ai.ProgrammeAi.toDefinition
import app.myoza.phone.i18n.ExerciseTexts
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * "Scheda" import: a plan written by someone at the gym (photo, PDF, file or pasted text) is transcribed
 * into Myoza format, critiqued against everything the athlete told us, and — almost always — improved.
 * The athlete chooses the original or the suggested version and can discuss/adjust either with the coach.
 */
object PlanReview {

    @Serializable data class PlanChange(val what: String, val why: String)

    @Serializable
    data class Result(
        val original: WireProgramme,
        val unmatched: List<String> = emptyList(),
        val verdict: String, // OPTIMAL | IMPROVE
        val headline: String,
        val assessment: String,
        val strengths: List<String> = emptyList(),
        val issues: List<String> = emptyList(),
        val suggested: WireProgramme? = null,
        val changes: List<PlanChange> = emptyList(),
    )

    @Serializable
    data class Import(
        val id: String,
        val createdAt: Long = System.currentTimeMillis(),
        val text: String = "",
        val images: List<String> = emptyList(), // relative to filesDir
        val status: String = "NEW", // NEW, QUEUED, WORKING, READY, FAILED, APPLIED
        val error: String? = null,
        val result: Result? = null,
        val appliedVersion: String? = null, // ORIGINAL | SUGGESTED
    ) { val thread get() = "plan-$id" }

    private const val LATEST = "plan.import.latest"
    private fun key(id: String) = "plan.import.$id"

    suspend fun latest(c: AppContainer): Import? = c.kv.getString(LATEST)?.let { get(c, it) }
    suspend fun get(c: AppContainer, id: String): Import? = c.kv.get(key(id), Import.serializer())
    suspend fun save(c: AppContainer, i: Import) { c.kv.put(key(i.id), Import.serializer(), i); c.kv.putString(LATEST, i.id) }
    suspend fun clearLatest(c: AppContainer) = c.kv.putString(LATEST, "")

    fun newImport() = Import(UUID.randomUUID().toString())

    private val schema: JsonObject by lazy {
        S.obj(
            "original" to ProgrammeAi.schema,
            "unmatched" to S.arr(S.str(), "Exercise names from the sheet with no exact Myoza equivalent (mapped to the closest id)"),
            "verdict" to S.enum(listOf("OPTIMAL", "IMPROVE")),
            "headline" to S.str("One sentence verdict, plain language"),
            "assessment" to S.str("Markdown, 120-250 words: how well this plan fits THIS athlete's goals, level, schedule, equipment and limitations"),
            "strengths" to S.arr(S.str()), "issues" to S.arr(S.str()),
            "suggested" to ProgrammeAi.schema.let { s -> kotlinx.serialization.json.JsonObject(s + ("type" to kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("object"), kotlinx.serialization.json.JsonPrimitive("null"))))) },
            "changes" to S.arr(S.obj("what" to S.str("The change, concrete"), "why" to S.str("Why, for this athlete"))),
        )
    }

    /** Runs (or queues, when offline) the analysis. */
    suspend fun analyse(c: AppContainer, imp: Import): Import {
        if (!Net.online(c.appContext)) {
            val q = imp.copy(status = "QUEUED"); save(c, q)
            AiQueue.enqueue(c, AiQueue.PLAN_REVIEW, imp.id); return q
        }
        save(c, imp.copy(status = "WORKING"))
        val out = review(c, imp)
        val done = out.fold({ imp.copy(status = "READY", result = it, error = null) }, { e ->
            if (e is OfflineException) { AiQueue.enqueue(c, AiQueue.PLAN_REVIEW, imp.id); imp.copy(status = "QUEUED") } else imp.copy(status = "FAILED", error = e.message)
        })
        save(c, done)
        return done
    }

    suspend fun runQueued(c: AppContainer, id: String): Boolean {
        val imp = get(c, id) ?: return true
        if (imp.status !in setOf("QUEUED", "WORKING", "NEW")) return true
        val r = analyse(c, imp)
        return r.status != "QUEUED"
    }

    class OfflineException : Exception("offline")

    private suspend fun review(c: AppContainer, imp: Import): kotlin.Result<Result> {
        val lang = ExerciseTexts.normalize(c.settings.current().uiLanguage.takeIf { it != "system" } ?: Locale.getDefault().toLanguageTag())
        val profile = c.profiles.current()
        val strict = profile.constraints.filter { it.strict }
        val images = imp.images.mapNotNull { app.myoza.phone.photos.Images.loadFile(File(c.appContext.filesDir, it), 1800) }.map { app.myoza.phone.photos.Images.jpegForAi(it, 1600, 85) }
        val sys = CoachContext.system(c, "You review training plans written by gym staff (in Italy a 'scheda') and improve them for this specific athlete.", lang)
        val user = buildString {
            append(CoachContext.athlete(c)); appendLine()
            append(CoachContext.recentSessions(c, 4)); appendLine()
            if (strict.isNotEmpty()) appendLine("Strict constraints any plan must respect: " + strict.joinToString("; ") { it.description.ifBlank { "${it.kind} ${it.value}" } })
            appendLine("Available equipment: ${profile.availableEquipment.joinToString()}")
            appendLine("Valid exercise ids: ${CoachContext.exerciseIds()}")
            appendLine()
            appendLine("THE PLAN (" + (if (images.isNotEmpty()) "${images.size} photo/page(s) attached" else "text") + "):")
            if (imp.text.isNotBlank()) appendLine(imp.text.take(12_000))
            appendLine()
            appendLine("1) 'original': transcribe the plan faithfully. Map each exercise to the closest valid exercise id (list names without a true equivalent in 'unmatched'). " +
                "Keep sets, reps (a single number like 10 → repMin = repMax = 10) and rest as written; if rest is missing use 90 s; targetRir 2 unless stated. " +
                "If days are not given, schedule the workouts on the athlete's usual training days, never on strict rest days.")
            appendLine("2) Judge it honestly for THIS athlete (goals, priorities, level, time, equipment, limitations, recovery). verdict = OPTIMAL only if you would not change anything meaningful.")
            appendLine("3) If IMPROVE: 'suggested' = your improved plan — light or radical changes, whatever is genuinely best — and list every change in 'changes' with the reason. If OPTIMAL: suggested = null, changes = [].")
            appendLine("Write headline, assessment, strengths, issues and changes in ${CoachContext.languageName(lang)}. Plan and exercise names can stay as on the sheet.")
        }
        val msgs = mutableListOf(AiMessage("user", user))
        val base = c.programmes.current() ?: ProgrammeGenerator.generate(ProgrammeGenerator.Input(listOf(1, 3, 5), 60, profile, false))
        repeat(2) { attempt ->
            when (val out = c.ai.run(AiTask.PLAN_REVIEW, sys, msgs, schema, Result.serializer(), "plan_review", images)) {
                is AiOutcome.Ok -> {
                    val r = out.value
                    val sug = r.suggested?.let { it.toDefinition(base.copy(id = "gym-plan")) }
                    val v = sug?.let { ProgrammeValidator.validate(it, strict, profile.availableEquipment) }
                    if (v == null || v.ok) return kotlin.Result.success(r)
                    if (attempt == 0) {
                        msgs += AiMessage("assistant", MyozaJson.encodeToString(Result.serializer(), r))
                        msgs += AiMessage("user", "The suggested plan failed validation: " + v.errors.joinToString("; ") { "${it.path}: ${it.message}" } + ". Return the full answer again with these fixed.")
                    } else return kotlin.Result.success(r.copy(issues = r.issues + v.errors.map { it.message }))
                }
                is AiOutcome.Unavailable -> return kotlin.Result.failure(if (out.reason == AiOutcome.Reason.OFFLINE) OfflineException() else IllegalStateException(out.reason.name.lowercase().replace('_', ' ') + " " + out.detail))
            }
        }
        return kotlin.Result.failure(IllegalStateException("Could not review the plan"))
    }

    /** Activates the chosen version (validated against strict constraints first). */
    suspend fun apply(c: AppContainer, imp: Import, useSuggested: Boolean): kotlin.Result<ProgrammeDefinition> {
        val r = imp.result ?: return kotlin.Result.failure(IllegalStateException("No review"))
        val wire = if (useSuggested) r.suggested ?: r.original else r.original
        val profile = c.profiles.current()
        val base = c.programmes.current() ?: ProgrammeGenerator.generate(ProgrammeGenerator.Input(listOf(1, 3, 5), 60, profile, false))
        val def = wire.toDefinition(base.copy(id = "gym-plan-" + imp.id.take(6))).copy(description = if (useSuggested) r.headline else wire.description)
        val res = c.programmes.activate(def, if (useSuggested) "gym-plan-improved" else "gym-plan", def.name, if (useSuggested) r.changes.joinToString("\n") { "• ${it.what} — ${it.why}" } else "", profile.constraints.filter { it.strict })
        if (res.isSuccess) { save(c, imp.copy(status = "APPLIED", appliedVersion = if (useSuggested) "SUGGESTED" else "ORIGINAL")); c.today.publishToday() }
        return res
    }

    // ------------------------------------------------------------------------------------- chat

    @Serializable data class ChatOut(val reply: String, val updatedPlan: WireProgramme? = null, val target: String? = null, val changes: List<PlanChange> = emptyList())

    private val chatSchema: JsonObject by lazy {
        S.obj(
            "reply" to S.str("Clear answer to the athlete's question; explain the reasoning"),
            "updatedPlan" to ProgrammeAi.schema.let { s -> kotlinx.serialization.json.JsonObject(s + ("type" to kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("object"), kotlinx.serialization.json.JsonPrimitive("null"))))) },
            "target" to S.enum(listOf("ORIGINAL", "SUGGESTED"), nullable = true),
            "changes" to S.arr(S.obj("what" to S.str(), "why" to S.str()), "Changes made in updatedPlan (empty if none)"),
        )
    }

    /** Answers a question about the import; if the athlete asks for a change, returns the updated plan. Null = success. */
    suspend fun chat(c: AppContainer, id: String, question: String?): String? {
        val imp = get(c, id) ?: return "missing"
        val r = imp.result ?: return "missing"
        question?.let { c.reports.addMessage(imp.thread, "user", it) }
        if (!Net.online(c.appContext)) { AiQueue.enqueue(c, AiQueue.COACH_CHAT, imp.thread); return c.appContext.getString(app.myoza.phone.R.string.queued_offline) }
        val lang = ExerciseTexts.normalize(c.settings.current().uiLanguage.takeIf { it != "system" } ?: Locale.getDefault().toLanguageTag())
        val ctx = "CONTEXT (not from the user):\n" + CoachContext.athlete(c) + "\nGYM PLAN (original): " + MyozaJson.encodeToString(WireProgramme.serializer(), r.original) +
            "\nYOUR SUGGESTED PLAN: " + (r.suggested?.let { MyozaJson.encodeToString(WireProgramme.serializer(), it) } ?: "none (original judged optimal)") +
            "\nYour review: ${r.headline}\n${r.assessment}\nChanges you made: " + r.changes.joinToString("; ") { "${it.what} (${it.why})" } +
            "\nValid exercise ids: ${CoachContext.exerciseIds()}\nIf the athlete asks to change a plan, return the complete updated plan in updatedPlan and say which one (target). Otherwise updatedPlan = null."
        val history = c.reports.threadMessages(imp.thread).takeLast(12).map { AiMessage(it.role, it.content) }
        val sys = CoachContext.system(c, "You discuss and adjust a training plan with the athlete. Answer in ${CoachContext.languageName(lang)}.", lang)
        return when (val out = c.ai.run(AiTask.PLAN_CHAT, sys, listOf(AiMessage("user", ctx), AiMessage("assistant", "Understood.")) + history, chatSchema, ChatOut.serializer(), "plan_chat")) {
            is AiOutcome.Ok -> {
                val o = out.value
                c.reports.addMessage(imp.thread, "assistant", o.reply)
                o.updatedPlan?.let { up ->
                    val updated = if (o.target == "ORIGINAL") r.copy(original = up) else r.copy(suggested = up, changes = r.changes + o.changes, verdict = "IMPROVE")
                    save(c, imp.copy(result = updated, status = if (imp.status == "APPLIED") "READY" else imp.status))
                }
                null
            }
            is AiOutcome.Unavailable -> if (out.reason == AiOutcome.Reason.OFFLINE) { AiQueue.enqueue(c, AiQueue.COACH_CHAT, imp.thread); c.appContext.getString(app.myoza.phone.R.string.queued_offline) }
                else c.appContext.getString(app.myoza.phone.R.string.ai_unavailable_x, out.reason.name.lowercase().replace('_', ' '))
        }
    }
}
