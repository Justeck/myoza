package app.myoza.phone.ai

import app.myoza.domain.compat.decodeLenient
import android.util.Log
import app.myoza.data.db.AiUsageEntity
import app.myoza.data.settings.AiProvider
import app.myoza.domain.MyozaJson
import app.myoza.domain.ai.Lineup
import app.myoza.domain.ai.ModelRules
import app.myoza.domain.ai.ModelSlot
import app.myoza.phone.AppContainer
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * Keeps each provider's model lineup current by reading its live Models API:
 *  - when a key is saved/tested, on app start and from background maintenance if older than a day,
 *  - immediately when a call fails because a model was retired.
 * Unknown new model families are classified once by the cheapest model and remembered.
 */
class ModelCatalog(private val c: AppContainer) {
    private val mutex = Mutex()
    private val memory = mutableMapOf<AiProvider, Lineup>()

    private fun key(p: AiProvider) = "ai.lineup.${p.name}"
    private fun famKey(p: AiProvider) = "ai.families.${p.name}"

    suspend fun lineup(p: AiProvider): Lineup? {
        if (p == AiProvider.NONE) return null
        memory[p]?.let { return it }
        val stored = c.kv.get(key(p), Lineup.serializer())
        val l = stored ?: ModelRules.defaults[p.name] ?: return null
        memory[p] = l
        return l
    }

    fun isStale(l: Lineup?, now: Long = System.currentTimeMillis()) = l == null || l.source != "live" || now - l.checkedAt > MAX_AGE_MS

    /** Refreshes the current provider's lineup in the background if it is more than a day old. */
    fun refreshIfStale() {
        c.scope.launch {
            runCatching {
                val p = c.settings.current().aiProvider
                if (p != AiProvider.NONE && isStale(lineup(p))) refresh(p)
            }.onFailure { Log.w(AiService.TAG, "Model refresh skipped: ${it.message}") }
        }
    }

    /**
     * Reads the provider's model list and recomputes the lineup. [ids] can be passed when the list was
     * just fetched (e.g. during a key test). Returns the previous lineup if the list can't be read.
     */
    suspend fun refresh(p: AiProvider, apiKey: String? = null, ids: List<String>? = null): Lineup? = mutex.withLock {
        val client = clientFor(p) ?: return@withLock null
        val key = apiKey ?: c.keyStore.get(p) ?: return@withLock lineup(p)
        val list = ids ?: runCatching { client.listModels(key) }.getOrElse { Log.w(AiService.TAG, "listModels failed: ${it.message}"); return@withLock lineup(p) }
        if (list.isEmpty()) return@withLock lineup(p)

        val known = (c.kv.get(famKey(p), MapSerializer(String.serializer(), String.serializer())) ?: emptyMap()).toMutableMap()
        val today = java.time.LocalDate.now().toEpochDay()
        // A "skip" verdict is retried after two weeks (the cheap model may not have known a brand-new name yet).
        val settled = known.filterValues { v -> !v.startsWith("skip") || (v.substringAfter(':', "0").toLongOrNull() ?: 0) > today - 14 }.keys
        val unknown = ModelRules.unknownFamilies(p.name, list, settled)
        if (unknown.isNotEmpty()) {
            val verdicts = classify(p, key, client, unknown).orEmpty()
            // Remember unclassifiable families too, so we don't ask again every day.
            unknown.keys.forEach { f -> known[f] = verdicts[f]?.takeIf { it != "skip" } ?: "skip:$today" }
            c.kv.put(famKey(p), MapSerializer(String.serializer(), String.serializer()), known)
        }
        val extra = known.mapValues { (_, v) -> runCatching { ModelSlot.valueOf(v.uppercase()) }.getOrNull() }
        val l = ModelRules.resolve(p.name, list, extra, ModelRules.defaults[p.name], System.currentTimeMillis()) ?: return@withLock lineup(p)
        c.kv.put(key(p), Lineup.serializer(), l)
        memory[p] = l
        Log.i(AiService.TAG, "Lineup ${p.name}: ${l.cheap} / ${l.mid} / ${l.top}")
        l
    }

    @Serializable private data class FamilyVerdict(val family: String, val slot: String)
    @Serializable private data class Verdicts(val families: List<FamilyVerdict>)

    /** One cheap call: place never-seen model families into cheap/mid/top (or skip). */
    private suspend fun classify(p: AiProvider, apiKey: String, client: AiClient, unknown: Map<String, String>): Map<String, String>? {
        val cheap = lineup(p)?.cheap ?: return null
        val schema = S.obj("families" to S.arr(S.obj("family" to S.str(), "slot" to S.enum(listOf("cheap", "mid", "top", "skip")))))
        val known = when (p) {
            AiProvider.OPENAI -> "luna = cheap, sol = mid, astra = top, terra/mini = skip, nano = cheap"
            AiProvider.ANTHROPIC -> "haiku = cheap, sonnet = mid, fable = top, opus = skip"
            AiProvider.GEMINI -> "hydrogen/flash-lite = cheap, neon/flash = mid, carbon/pro = top, argon = skip"
            AiProvider.NONE, AiProvider.MYOZA -> return null
        }
        val prompt = "A model provider (${p.name}) lists these new general-purpose model families (family: example id):\n" +
            unknown.entries.joinToString("\n") { "${it.key}: ${it.value}" } +
            "\nExisting roles: $known.\nFor each new family choose: cheap (fast, low-cost line), mid (balanced everyday line), top (flagship, most capable), " +
            "or skip (specialised, preview, or you are not confident). Only use what you actually know about these names; when unsure answer skip."
        return runCatching {
            val r = client.complete(apiKey, cheap, AiRequest("You classify AI model families. Answer in JSON.", listOf(AiMessage("user", prompt)), schema, "families", AiTask.MODEL_CLASSIFY.maxOutputTokens, "low"))
            c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = p.name, model = r.model, purpose = AiTask.MODEL_CLASSIFY.name, inputTokens = r.inputTokens, outputTokens = r.outputTokens, cachedTokens = r.cachedTokens, costUsd = AiModels.cost(r.model, r.inputTokens, r.outputTokens, r.cachedTokens), success = true))
            val v = MyozaJson.decodeLenient(Verdicts.serializer(), app.myoza.domain.connect.MyozaConnect.extractJson(r.text) ?: r.text)
            v.families.filter { it.family in unknown.keys }.associate { it.family to it.slot.lowercase() }
        }.onFailure { Log.w(AiService.TAG, "Family classification failed: ${it.message}") }.getOrNull()
    }

    companion object { const val MAX_AGE_MS = 24L * 3_600_000 }
}
