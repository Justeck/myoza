package app.myoza.phone.ai

import app.myoza.data.settings.AiProvider
import app.myoza.domain.MyozaJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AiMessage(val role: String, val text: String)

data class AiRequest(
    val system: String,
    val messages: List<AiMessage>,
    /** JSON schema the answer must follow (strict structured output); null = free text. */
    val schema: JsonObject? = null,
    val schemaName: String = "result",
    val maxOutputTokens: Int = 2000,
    val effort: String = "low",
)

data class AiResponse(val text: String, val model: String, val inputTokens: Int, val outputTokens: Int, val cachedTokens: Int)

class AiHttpException(val code: Int, message: String) : IOException("HTTP $code: $message") {
    val retryable get() = code == 408 || code == 409 || code == 429 || code >= 500
}

class AiRefusalException(message: String) : IOException(message)

/**
 * Minimal provider clients over the official REST APIs (OkHttp only, to keep one dependency
 * surface for three providers on Android). Keys are never logged.
 */
interface AiClient {
    suspend fun complete(apiKey: String, model: String, req: AiRequest): AiResponse
    suspend fun listModels(apiKey: String): List<String>
}

internal val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(180, TimeUnit.SECONDS)
    .callTimeout(240, TimeUnit.SECONDS)
    .build()

private val JSON_MT = "application/json".toMediaType()

private suspend fun send(request: Request): JsonObject = withContext(Dispatchers.IO) {
    http.newCall(request).execute().use { resp ->
        val body = resp.body.string()
        if (!resp.isSuccessful) {
            val msg = runCatching { MyozaJson.parseToJsonElement(body).jsonObject["error"]?.let { e -> (e as? JsonObject)?.get("message")?.jsonPrimitive?.content ?: e.toString() } }.getOrNull()
            throw AiHttpException(resp.code, (msg ?: body).take(300))
        }
        MyozaJson.parseToJsonElement(body).jsonObject
    }
}

private fun JsonObject.int(vararg path: String): Int {
    var e: JsonElement? = this
    for (p in path) e = (e as? JsonObject)?.get(p)
    return (e as? JsonPrimitive)?.intOrNull ?: 0
}

/** OpenAI Responses API with strict JSON-schema output. */
class OpenAiClient : AiClient {
    override suspend fun complete(apiKey: String, model: String, req: AiRequest): AiResponse {
        val body = buildJsonObject {
            put("model", model)
            put("instructions", req.system)
            putJsonArray("input") {
                req.messages.forEach { m -> addJsonObject { put("role", m.role); put("content", m.text) } }
            }
            put("max_output_tokens", req.maxOutputTokens)
            put("store", false)
            if (model.startsWith("gpt-5") || model.startsWith("gpt-6") || model.startsWith("o")) putJsonObject("reasoning") { put("effort", req.effort) }
            req.schema?.let { s ->
                putJsonObject("text") { putJsonObject("format") { put("type", "json_schema"); put("name", req.schemaName); put("strict", true); put("schema", s) } }
            }
        }
        val res = send(
            Request.Builder().url("https://api.openai.com/v1/responses")
                .header("Authorization", "Bearer $apiKey")
                .post(body.toString().toRequestBody(JSON_MT)).build(),
        )
        val text = res["output"]?.jsonArray.orEmpty()
            .filter { it.jsonObject["type"]?.jsonPrimitive?.content == "message" }
            .flatMap { it.jsonObject["content"]?.jsonArray.orEmpty() }
            .mapNotNull { c ->
                val o = c.jsonObject
                when (o["type"]?.jsonPrimitive?.content) {
                    "output_text" -> o["text"]?.jsonPrimitive?.content
                    "refusal" -> throw AiRefusalException(o["refusal"]?.jsonPrimitive?.content ?: "refused")
                    else -> null
                }
            }.joinToString("")
        return AiResponse(text, res["model"]?.jsonPrimitive?.content ?: model, res.int("usage", "input_tokens"), res.int("usage", "output_tokens"), res.int("usage", "input_tokens_details", "cached_tokens"))
    }

    override suspend fun listModels(apiKey: String): List<String> =
        send(Request.Builder().url("https://api.openai.com/v1/models").header("Authorization", "Bearer $apiKey").build())["data"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
}

/** Anthropic Messages API (anthropic-version 2026-10-21) with structured outputs via output_config.format. */
class AnthropicClient : AiClient {
    override suspend fun complete(apiKey: String, model: String, req: AiRequest): AiResponse {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", req.maxOutputTokens.coerceAtLeast(1024))
            put("system", req.system)
            putJsonArray("messages") {
                req.messages.forEach { m -> addJsonObject { put("role", if (m.role == "assistant") "assistant" else "user"); put("content", m.text) } }
            }
            putJsonObject("output_config") {
                put("effort", req.effort)
                req.schema?.let { s -> putJsonObject("format") { put("type", "json_schema"); put("schema", s) } }
            }
            if (model.startsWith("claude-opus-5-5") || model.startsWith("claude-sonnet-5-5")) put("fallbacks", "default")
        }
        val b = Request.Builder().url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2026-10-21")
        if (model.startsWith("claude-opus-5-5") || model.startsWith("claude-sonnet-5-5")) b.header("anthropic-beta", "server-side-fallback-2026-07-01")
        val res = send(b.post(body.toString().toRequestBody(JSON_MT)).build())
        if (res["stop_reason"]?.jsonPrimitive?.contentOrNull == "refusal") throw AiRefusalException("The model declined this request")
        val text = res["content"]?.jsonArray.orEmpty()
            .filter { it.jsonObject["type"]?.jsonPrimitive?.content == "text" }
            .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
        return AiResponse(text, res["model"]?.jsonPrimitive?.content ?: model, res.int("usage", "input_tokens") + res.int("usage", "cache_read_input_tokens"), res.int("usage", "output_tokens"), res.int("usage", "cache_read_input_tokens"))
    }

    override suspend fun listModels(apiKey: String): List<String> {
        val out = mutableListOf<String>()
        var after: String? = null
        repeat(10) {
            val url = "https://api.anthropic.com/v1/models?limit=1000" + (after?.let { "&after_id=$it" } ?: "")
            val res = send(Request.Builder().url(url).header("x-api-key", apiKey).header("anthropic-version", "2026-10-21").build())
            out += res["data"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
            if (res["has_more"]?.jsonPrimitive?.booleanOrNull != true) return out
            after = res["last_id"]?.jsonPrimitive?.contentOrNull ?: return out
        }
        return out
    }
}

/** Google Gemini generateContent with responseJsonSchema. */
class GeminiClient : AiClient {
    private fun thinks(model: String) = Regex("""^gemini-(\d+)""").find(model)?.groupValues?.get(1)?.toIntOrNull()?.let { it >= 3 } == true

    override suspend fun complete(apiKey: String, model: String, req: AiRequest): AiResponse = complete(apiKey, model, req, withThinking = true)

    private suspend fun complete(apiKey: String, model: String, req: AiRequest, withThinking: Boolean): AiResponse {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", req.system) } } }
            putJsonArray("contents") {
                req.messages.forEach { m -> addJsonObject { put("role", if (m.role == "assistant") "model" else "user"); putJsonArray("parts") { addJsonObject { put("text", m.text) } } } }
            }
            putJsonObject("generationConfig") {
                put("maxOutputTokens", req.maxOutputTokens)
                req.schema?.let { s -> put("responseMimeType", "application/json"); put("responseJsonSchema", s) }
                // Gemini 3+ think by default (Hydrogen/Neon default to "high"); cap it to what the task needs.
                if (withThinking && thinks(model)) putJsonObject("thinkingConfig") { put("thinkingLevel", req.effort) }
            }
        }
        val res = try { send(
            Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(body.toString().toRequestBody(JSON_MT)).build(),
        ) } catch (e: AiHttpException) {
            // Older/other models may reject the thinking level: retry once without it.
            if (e.code == 400 && withThinking && thinks(model)) return complete(apiKey, model, req, withThinking = false) else throw e
        }
        val cand = res["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
        if (cand?.get("finishReason")?.jsonPrimitive?.contentOrNull in setOf("SAFETY", "PROHIBITED_CONTENT")) throw AiRefusalException("Blocked by safety filters")
        val text = cand?.get("content")?.jsonObject?.get("parts")?.jsonArray.orEmpty().joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }
        return AiResponse(text, model, res.int("usageMetadata", "promptTokenCount"), res.int("usageMetadata", "candidatesTokenCount") + res.int("usageMetadata", "thoughtsTokenCount"), res.int("usageMetadata", "cachedContentTokenCount"))
    }

    /** Text models that support generateContent (all pages). */
    override suspend fun listModels(apiKey: String): List<String> {
        val out = mutableListOf<String>()
        var token: String? = null
        repeat(10) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000" + (token?.let { "&pageToken=$it" } ?: "")
            val res = send(Request.Builder().url(url).header("x-goog-api-key", apiKey).build())
            out += res["models"]?.jsonArray.orEmpty().map { it.jsonObject }
                .filter { m -> m["supportedGenerationMethods"]?.jsonArray?.any { it.jsonPrimitive.content == "generateContent" } ?: true }
                .mapNotNull { it["name"]?.jsonPrimitive?.content?.removePrefix("models/") }
            token = res["nextPageToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: return out
        }
        return out
    }
}

fun clientFor(p: AiProvider): AiClient? = when (p) {
    AiProvider.OPENAI -> OpenAiClient()
    AiProvider.ANTHROPIC -> AnthropicClient()
    AiProvider.GEMINI -> GeminiClient()
    AiProvider.NONE -> null
}
