package app.myoza.phone.ai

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
        return s.aiProvider != AiProvider.NONE && c.keyStore.has(s.aiProvider)
    }

    suspend fun monthSpendUsd(): Double {
        val start = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return c.reports.allUsage().filter { it.at >= start }.sumOf { it.costUsd }
    }

    private suspend fun overrides(): Map<String, String> = c.kv.get("ai.model_overrides", MapSerializer(String.serializer(), String.serializer())) ?: emptyMap()

    suspend fun modelFor(task: AiTask): String? {
        val s = c.settings.current()
        return AiModels.modelFor(s.aiProvider, s.aiTier, task, overrides())
    }

    suspend fun <T> run(task: AiTask, system: String, messages: List<AiMessage>, schema: JsonObject?, serializer: KSerializer<T>?, schemaName: String = "result"): AiOutcome<T> {
        val s = c.settings.current()
        val provider = s.aiProvider
        val client = clientFor(provider) ?: return AiOutcome.Unavailable(AiOutcome.Reason.NO_PROVIDER)
        val key = c.keyStore.get(provider) ?: return AiOutcome.Unavailable(AiOutcome.Reason.NO_KEY)
        val model = AiModels.modelFor(provider, s.aiTier, task, overrides()) ?: return AiOutcome.Unavailable(AiOutcome.Reason.NO_PROVIDER)
        val hourAgo = System.currentTimeMillis() - 3_600_000
        if (c.reports.callsSince(hourAgo, task.name) >= task.hourlyLimit) return AiOutcome.Unavailable(AiOutcome.Reason.RATE_LIMITED_LOCALLY)
        s.aiMonthlyLimitUsd?.let { limit -> if (monthSpendUsd() >= limit) return AiOutcome.Unavailable(AiOutcome.Reason.BUDGET) }

        val effort = when (task) { AiTask.PROGRAMME_GENERATION, AiTask.PROGRAMME_ADAPTATION -> "medium"; else -> "low" }
        val req = AiRequest(system, messages, schema, schemaName, task.maxOutputTokens, effort)
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < 3) {
            attempt++
            val t0 = System.currentTimeMillis()
            try {
                val r = client.complete(key, model, req)
                val cost = AiModels.cost(r.model, r.inputTokens, r.outputTokens, r.cachedTokens)
                c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = provider.name, model = r.model, purpose = task.name, inputTokens = r.inputTokens, outputTokens = r.outputTokens, cachedTokens = r.cachedTokens, costUsd = cost, success = true, latencyMs = System.currentTimeMillis() - t0))
                if (serializer == null) {
                    @Suppress("UNCHECKED_CAST")
                    return AiOutcome.Ok(r.text as T, r.model, cost)
                }
                val decoded = runCatching { MyozaJson.decodeFromString(serializer, app.myoza.domain.connect.MyozaConnect.extractJson(r.text) ?: r.text) }
                decoded.getOrNull()?.let { return AiOutcome.Ok(it, r.model, cost) }
                Log.w(TAG, "Invalid structured output from $model for $task: ${decoded.exceptionOrNull()?.message}")
                lastError = decoded.exceptionOrNull()
                if (attempt >= 2) return AiOutcome.Unavailable(AiOutcome.Reason.INVALID_OUTPUT, lastError?.message ?: "")
            } catch (e: AiRefusalException) {
                return AiOutcome.Unavailable(AiOutcome.Reason.REFUSED, e.message ?: "")
            } catch (e: AiHttpException) {
                lastError = e
                c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = provider.name, model = model, purpose = task.name, inputTokens = 0, outputTokens = 0, costUsd = 0.0, success = false))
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

    /** Verifies a key with the cheapest possible call. */
    suspend fun testConnection(provider: AiProvider, key: String): Result<String> = runCatching {
        val client = clientFor(provider) ?: error("No provider")
        val models = runCatching { client.listModels(key) }.getOrDefault(emptyList())
        val model = AiModels.modelFor(provider, app.myoza.data.settings.AiTier.ECONOMY, AiTask.CONNECTION_TEST) ?: error("No model")
        val chosen = if (models.isEmpty() || model in models) model else bestMatch(provider, models) ?: model
        val r = client.complete(key, chosen, AiRequest("Reply with OK.", listOf(AiMessage("user", "ping")), maxOutputTokens = 60))
        c.reports.recordUsage(AiUsageEntity(at = System.currentTimeMillis(), provider = provider.name, model = r.model, purpose = AiTask.CONNECTION_TEST.name, inputTokens = r.inputTokens, outputTokens = r.outputTokens, costUsd = AiModels.cost(r.model, r.inputTokens, r.outputTokens), success = true))
        r.model
    }

    /** When a default model id is not offered by the provider, pick the closest available one. */
    private fun bestMatch(provider: AiProvider, models: List<String>): String? = when (provider) {
        AiProvider.GEMINI -> models.filter { it.contains("flash") && !it.contains("image") && !it.contains("tts") }.maxOrNull()
        AiProvider.ANTHROPIC -> models.firstOrNull { it.contains("haiku") }
        AiProvider.OPENAI -> models.firstOrNull { it.contains("mini") || it.contains("luna") }
        AiProvider.NONE -> null
    }

    companion object { const val TAG = "MyozaAI" }
}
