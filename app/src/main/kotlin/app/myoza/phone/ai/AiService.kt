package app.myoza.phone.ai

import app.myoza.domain.compat.decodeLenient
import android.util.Log
import app.myoza.data.db.AiUsageEntity
import app.myoza.data.settings.AiProvider
import app.myoza.domain.MyozaJson
import app.myoza.phone.AppContainer
import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.ZoneId

sealed class AiOutcome<out T> {
    data class Ok<T>(val value: T, val model: String, val costUsd: Double) : AiOutcome<T>()
    data class Unavailable(val reason: Reason, val detail: String = "") : AiOutcome<Nothing>()
    enum class Reason { NO_PROVIDER, NO_KEY, OFFLINE, RATE_LIMITED_LOCALLY, BUDGET, PROVIDER_ERROR, INVALID_OUTPUT, REFUSED }
}

/**
 * Single gateway for all AI calls: provider/model routing, retries with backoff, local rate
 * guards against loops, spending tracking, and schema-validated decoding. The app keeps working
 * without it (every caller has a local fallback).
 */
class AiService(private val c: AppContainer) {

    suspend fun available(): Boolean {
        val s = c.settings.current()
        if (s.aiProvider == AiProvider.MYOZA) return c.accounts.active?.cloud == true
        return s.aiProvider != AiProvider.NONE && c.keyStore.has(s.aiProvider)
    }

    /** Managed AI: the slot the gateway should use for this task (the server maps slots to models). */
    private fun slotFor(tier: app.myoza.data.settings.AiTier, task: AiTask): String = when (AiModels.slotFor(tier, task.complexity)) {
        app.myoza.domain.ai.ModelSlot.CHEAP -> "cheap"; app.myoza.domain.ai.ModelSlot.MID -> "mid"; app.myoza.domain.ai.ModelSlot.TOP -> "top"
    }

    suspend fun monthSpendUsd(): Double {
        val start = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return c.reports.allUsage().filter { it.at >= start }.sumOf { it.costUsd }
    }

    private suspend fun overrides(): Map<String, String> = c.kv.get("ai.model_overrides", MapSerializer(String.serializer(), String.serializer())) ?: emptyMap()

    suspend fun modelFor(task: AiTask): String? {
        val s = c.settings.current()
        return AiModels.modelFor(s.aiProvider, s.aiTier, task, c.models.lineup(s.aiProvider), overrides())
    }

    suspend fun <T> run(task: AiTask, system: String, messages: List<AiMessage>, schema: JsonObject?, serializer: KSerializer<T>?, schemaName: String = "result", images: List<ByteArray> = emptyList(), webSearch: Boolean = false): AiOutcome<T> {
        val s = c.settings.current()
        val provider = s.aiProvider
        val client = clientFor(provider) ?: return AiOutcome.Unavailable(AiOutcome.Reason.NO_PROVIDER)
        if (!Net.online(c.appContext)) return AiOutcome.Unavailable(AiOutcome.Reason.OFFLINE)
        val managed = provider == AiProvider.MYOZA
        val key = (if (managed) app.myoza.phone.account.MyozaApi.token() else c.keyStore.get(provider)) ?: return AiOutcome.Unavailable(AiOutcome.Reason.NO_KEY)
        var model = (if (managed) slotFor(s.aiTier, task) else AiModels.modelFor(provider, s.aiTier, task, c.models.lineup(provider), overrides())) ?: return AiOutcome.Unavailable(AiOutcome.Reason.NO_PROVIDER)
        val hourAgo = System.currentTimeMillis() - 3_600_000
        if (c.reports.callsSince(hourAgo, task.name) >= task.hourlyLimit) return AiOutcome.Unavailable(AiOutcome.Reason.RATE_LIMITED_LOCALLY)
        s.aiMonthlyLimitUsd?.let { limit -> if (monthSpendUsd() >= limit) return AiOutcome.Unavailable(AiOutcome.Reason.BUDGET) }

        var req = AiRequest(system, messages, schema, schemaName, task.maxOutputTokens, AiModels.effortFor(s.aiTier, task.complexity), images, webSearch)
        var refreshedLineup = false
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < 3) {
            attempt++
            val t0 = System.currentTimeMillis()
            try {
                val r = client.complete(key, model, req)
                // Web search is billed per search on top of tokens (~$0.01 each); count one per call as an estimate.
                val cost = AiModels.cost(r.model, r.inputTokens, r.outputTokens, r.cachedTokens) + if (req.webSearch) 0.01 else 0.0
                c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = provider.name, model = r.model, purpose = task.name, inputTokens = r.inputTokens, outputTokens = r.outputTokens, cachedTokens = r.cachedTokens, costUsd = cost, success = true, latencyMs = System.currentTimeMillis() - t0))
                if (serializer == null) {
                    @Suppress("UNCHECKED_CAST")
                    return AiOutcome.Ok(r.text as T, r.model, cost)
                }
                val decoded = runCatching { MyozaJson.decodeLenient(serializer, app.myoza.domain.connect.MyozaConnect.extractJson(r.text) ?: r.text) }
                decoded.getOrNull()?.let { return AiOutcome.Ok(it, r.model, cost) }
                Log.w(TAG, "Invalid structured output from $model for $task: ${decoded.exceptionOrNull()?.message}")
                lastError = decoded.exceptionOrNull()
                if (attempt >= 2) return AiOutcome.Unavailable(AiOutcome.Reason.INVALID_OUTPUT, lastError?.message ?: "")
            } catch (e: AiRefusalException) {
                return AiOutcome.Unavailable(AiOutcome.Reason.REFUSED, e.message ?: "")
            } catch (e: AiHttpException) {
                lastError = e
                c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = provider.name, model = model, purpose = task.name, inputTokens = 0, outputTokens = 0, costUsd = 0.0, success = false))
                // Managed AI: allowance used up / caps reached are answers, not errors to retry.
                if (managed && e.code == 402) return AiOutcome.Unavailable(AiOutcome.Reason.BUDGET, "no_allowance")
                if (managed && (e.code == 429 || e.code == 503)) return AiOutcome.Unavailable(AiOutcome.Reason.RATE_LIMITED_LOCALLY, e.message ?: "")
                // A retired/unknown model id: re-read the provider's model list once and retry with the new lineup.
                if (!managed && e.code == 404 && !refreshedLineup) {
                    refreshedLineup = true
                    c.models.refresh(provider, key)?.let { l -> AiModels.modelFor(provider, s.aiTier, task, l, overrides())?.let { m -> if (m != model) { model = m; attempt--; continue } } }
                }
                // A model/account without the search tool (or search + strict schema): answer from the photos alone.
                if (e.code == 400 && req.webSearch) { req = req.copy(webSearch = false); attempt--; continue }
                if (!e.retryable) return AiOutcome.Unavailable(AiOutcome.Reason.PROVIDER_ERROR, e.message ?: "")
                delay(1500L * attempt * attempt)
            } catch (e: java.io.IOException) {
                lastError = e
                if (attempt >= 2) return AiOutcome.Unavailable(AiOutcome.Reason.OFFLINE, e.message ?: "")
                delay(2000L * attempt)
            }
        }
        return AiOutcome.Unavailable(AiOutcome.Reason.PROVIDER_ERROR, lastError?.message ?: "")
    }

    /** Verifies a key with the cheapest possible call and refreshes the provider's model lineup from its live list. */
    suspend fun testConnection(provider: AiProvider, key: String): Result<String> = runCatching {
        val client = clientFor(provider) ?: error("No provider")
        val ids = runCatching { client.listModels(key) }.getOrDefault(emptyList())
        val lineup = (if (ids.isNotEmpty()) c.models.refresh(provider, key, ids) else null) ?: c.models.lineup(provider) ?: error("No model")
        val r = client.complete(key, lineup.cheap, AiRequest("Reply with OK.", listOf(AiMessage("user", "ping")), maxOutputTokens = 60))
        c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = provider.name, model = r.model, purpose = AiTask.CONNECTION_TEST.name, inputTokens = r.inputTokens, outputTokens = r.outputTokens, costUsd = AiModels.cost(r.model, r.inputTokens, r.outputTokens), success = true))
        r.model
    }

    companion object { const val TAG = "MyozaAI" }
}
