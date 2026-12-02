package app.myoza.phone.content

import app.myoza.domain.compat.decodeLenient
import android.content.Context
import android.content.Intent
import app.myoza.domain.MyozaJson
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.phone.AppContainer
import app.myoza.phone.R
import app.myoza.phone.account.MyozaApi
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Private share links. Only the template is sent (the same sanitised payload as a contribution: no history, diary,
 * body data, reminders or notes); medications can never be shared. Links open only in Myoza for signed-in users,
 * expire after 90 days and can be revoked.
 */
object Sharing {
    data class Shared(val kind: ContentKind, val title: String, val payload: String, val mine: Boolean)

    val TOKEN = Regex("[A-Za-z0-9_-]{22}")

    fun canShare(kind: ContentKind) = kind != ContentKind.MEDICATION && kind != ContentKind.FOOD

    /** Creates the link; returns its URL. */
    suspend fun create(kind: ContentKind, title: String, payloadJson: String): String {
        require(canShare(kind)) { "not shareable" }
        val payload = ContributionWorker.sanitize(kind, payloadJson)
        val res = MyozaApi.call("POST", "/v1/shares", MyozaJson.encodeToString(JsonObject.serializer(), JsonObject(mapOf(
            "kind" to JsonPrimitive(kind.name), "title" to JsonPrimitive(title.take(120)), "payload" to payload))))
        return res["url"]!!.jsonPrimitive.content
    }

    fun sendIntent(ctx: Context, title: String, url: String): Intent =
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, ctx.getString(R.string.share_text, title, url)), ctx.getString(R.string.share))

    suspend fun open(token: String): Shared {
        val r = MyozaApi.call("GET", "/v1/shares/$token")
        val kind = ContentKind.valueOf(r["kind"]!!.jsonPrimitive.content)
        require(canShare(kind))
        val payload = r["payload"]!!
        // Validate by decoding with the typed codec before anything is shown or stored.
        val json = MyozaJson.encodeToString(JsonElement.serializer(), payload)
        decodeCheck(kind, json)
        return Shared(kind, r["title"]!!.jsonPrimitive.content, json, r["mine"]?.jsonPrimitive?.content == "true")
    }

    /** Saves a copy into the user's library under a fresh id (imports are never re-contributed). Returns the library id. */
    suspend fun save(c: AppContainer, s: Shared): String {
        val newId = Forks.newId(s.kind)
        val payload = reId(s.kind, s.payload, newId)
        c.library.save(newId, s.kind, s.title, payload, originKind = OriginKind.IMPORT)
        if (s.kind == ContentKind.EXERCISE) PersonalContent.reloadExercises(c)
        return newId
    }

    private fun reId(kind: ContentKind, json: String, newId: String): String = when (kind) {
        ContentKind.EXERCISE -> Payloads.exercise(json).let { Payloads.encode(it.copy(def = it.def.copy(id = newId))) }
        ContentKind.WORKOUT -> Payloads.encode(Payloads.workout(json).copy(id = newId))
        ContentKind.PROGRAMME -> Payloads.encode(Payloads.programme(json).copy(id = newId))
        ContentKind.RECIPE -> Payloads.encode(Payloads.recipe(json).copy(id = newId, pack = null))
        ContentKind.MEAL -> Payloads.encode(Payloads.meal(json).copy(id = newId))
        ContentKind.MEAL_PLAN -> Payloads.encode(Payloads.mealPlan(json).copy(id = newId))
        ContentKind.SUPPLEMENT -> Payloads.encode(Payloads.supplement(json).copy(id = newId, reminders = false))
        else -> error("not shareable")
    }

    private fun decodeCheck(kind: ContentKind, json: String) {
        MyozaJson.decodeLenient(Payloads.serializer(kind), json)
        require(json.length < 60_000)
        MyozaJson.parseToJsonElement(json).jsonObject  // must be an object
    }
}
