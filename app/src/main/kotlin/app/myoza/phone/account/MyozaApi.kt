package app.myoza.phone.account

import app.myoza.domain.compat.decodeLenient
import app.myoza.domain.MyozaJson
import app.myoza.phone.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Client for the Myoza backend (api.myoza.app). Authenticated with the signed-in user's Firebase ID token, so the
 * server never sees passwords; no diary, health data or keys are ever sent here — only AI prompts the user asked
 * for, contribution templates and purchase tokens.
 */
object MyozaApi {
    const val BASE = "https://api.myoza.app"
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).callTimeout(240, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()

    class ApiException(val code: Int, val error: String) : java.io.IOException("HTTP $code $error")

    suspend fun token(forceRefresh: Boolean = false): String? = runCatching {
        if (BuildConfig.FIREBASE_PROJECT_ID.isBlank()) return null
        FirebaseAuth.getInstance().currentUser?.getIdToken(forceRefresh)?.await()?.token
    }.getOrNull()

    suspend fun call(method: String, path: String, body: String? = null, auth: Boolean = true): JsonObject = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(BASE + path).header("User-Agent", "Myoza/${BuildConfig.VERSION_NAME} Android")
            // Version handshake (docs/COMPATIBILITY.md): the server answers 426 when this build is no longer supported.
            .header("X-Myoza-Build", BuildConfig.VERSION_CODE.toString()).header("X-Myoza-Data", app.myoza.domain.compat.Compat.DATA_VERSION.toString())
        if (auth) b.header("Authorization", "Bearer " + (token() ?: throw ApiException(401, "not_signed_in")))
        b.method(method, body?.toRequestBody(JSON))
        http.newCall(b.build()).execute().use { r ->
            val text = r.body.string()
            val json = runCatching { MyozaJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
            if (r.code == 426) app.myoza.phone.compat.AppUpdate.required.value = true
            if (!r.isSuccessful) throw ApiException(r.code, json["error"]?.jsonPrimitive?.content ?: "http_${r.code}")
            json
        }
    }

    @Serializable data class Bucket(val kind: String, val totalEur: Double, val usedEur: Double, val remainingEur: Double, val periodEnd: Long? = null)
    @Serializable data class Offer(val subscriptionPriceEur: Double, val monthlyAllowanceEur: Double, val creditPacks: Map<String, Double> = emptyMap())
    @Serializable data class Me(val plan: String = "FREE", val remainingEur: Double = 0.0, val buckets: List<Bucket> = emptyList(), val offer: Offer? = null)

    suspend fun me(): Me = MyozaJson.decodeLenient(Me.serializer(), call("GET", "/v1/me").toString())

    suspend fun verifyPurchase(platform: String, productId: String, token: String, country: String?): Me =
        MyozaJson.decodeLenient(Me.serializer(), call("POST", "/v1/billing/verify", MyozaJson.encodeToString(JsonObject.serializer(),
            JsonObject(mapOf("platform" to j(platform), "productId" to j(productId), "purchaseToken" to j(token), "country" to j(country ?: ""))))).toString())

    suspend fun contribute(kind: String, title: String, payload: JsonElement, originId: String?, barcode: String?, locale: String) =
        call("POST", "/v1/contributions", MyozaJson.encodeToString(JsonObject.serializer(), JsonObject(mapOf(
            "kind" to j(kind), "title" to j(title), "payload" to payload, "originId" to j(originId ?: ""), "barcode" to j(barcode ?: ""),
            "locale" to j(locale), "appVersion" to j(BuildConfig.VERSION_NAME)))))

    private fun j(s: String) = kotlinx.serialization.json.JsonPrimitive(s)
}
