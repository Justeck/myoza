package app.myoza.phone.feedback

import android.os.Build
import app.myoza.phone.AppContainer
import app.myoza.phone.BuildConfig
import app.myoza.phone.account.Cloud
import app.myoza.phone.ai.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.util.Locale
import java.util.UUID

/**
 * User suggestions → the developer. Each item is stored on the phone, then delivered (when online) to the
 * Firestore `feedback` collection with two versions: the user's own words and an AI rewrite as a
 * self-contained, implementation-ready prompt (cheapest model, user's own key). If the user has no AI,
 * the developer's digest script writes that prompt instead (scripts/feedback_digest.py).
 */
object FeedbackService {
    @Serializable
    data class Item(
        val id: String, val text: String, val category: String, val createdAt: Long,
        val status: String = "PENDING", // PENDING, SENT, LOCAL_ONLY
        val prompt: String? = null,
    )

    private const val KEY = "feedback.items"
    private val ser = ListSerializer(Item.serializer())

    suspend fun items(c: AppContainer): List<Item> = c.kv.get(KEY, ser) ?: emptyList()
    private suspend fun put(c: AppContainer, i: Item) = c.kv.put(KEY, ser, (items(c).filterNot { it.id == i.id } + i).sortedByDescending { it.createdAt })

    suspend fun submit(c: AppContainer, text: String, category: String): Item {
        val item = Item(UUID.randomUUID().toString(), text.trim().take(4000), category, System.currentTimeMillis())
        put(c, item)
        AiQueue.enqueue(c, AiQueue.FEEDBACK, item.id)
        return item
    }

    @Serializable private data class Synth(val title: String, val prompt: String)

    private val schema = S.obj(
        "title" to S.str("Short title, max 8 words"),
        "prompt" to S.str("A self-contained instruction for an AI coding agent working on the Myoza codebase"),
    )

    /** Queue handler. true = done (sent, or no cloud to send to), false = retry later. */
    suspend fun deliver(c: AppContainer, id: String): Boolean {
        val item = items(c).firstOrNull { it.id == id } ?: return true
        if (item.status == "SENT") return true
        var prompt = item.prompt
        if (prompt == null && c.ai.available()) {
            val sys = "You turn app users' feedback into precise, implementation-ready prompts for an AI coding agent. Write in English regardless of the input language."
            val user = "App: Myoza — Android phone app (Kotlin, Jetpack Compose) + Wear OS watch app; local-first AI fitness coach with guided workouts, progression, reports and plan import.\n" +
                "Category: ${item.category}\nUser feedback (verbatim, may be in any language):\n\"\"\"${item.text}\"\"\"\n\n" +
                "Write 'prompt' as: Goal (one sentence) · Context/what the user experiences · Required behaviour (bullets) · Acceptance criteria (bullets) · Notes/open questions. " +
                "Keep the user's intent; do not invent requirements they didn't ask for; flag ambiguities as open questions."
            when (val out = c.ai.run(AiTask.FEEDBACK_SYNTH, sys, listOf(AiMessage("user", user)), schema, Synth.serializer(), "feedback")) {
                is AiOutcome.Ok -> { prompt = "# ${out.value.title}\n\n${out.value.prompt}"; put(c, item.copy(prompt = prompt)) }
                is AiOutcome.Unavailable -> if (out.reason == AiOutcome.Reason.OFFLINE) return false
            }
        }
        if (!Cloud.configured || c.accounts.active?.cloud != true) { put(c, item.copy(status = "LOCAL_ONLY", prompt = prompt)); return true }
        if (!Net.online(c.appContext)) return false
        Cloud.sendFeedback(c, mapOf(
            "id" to item.id, "original" to item.text, "category" to item.category, "prompt" to prompt,
            "createdAt" to item.createdAt, "appVersion" to BuildConfig.VERSION_NAME, "locale" to Locale.getDefault().toLanguageTag(),
            "device" to "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}",
        ))
        put(c, item.copy(status = "SENT", prompt = prompt))
        return true
    }
}
