package app.myoza.domain

import kotlinx.serialization.json.Json

/** Single JSON configuration used for storage, sync, AI structured output and Myoza Connect. */
val MyozaJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    classDiscriminator = "type"
    isLenient = true
    coerceInputValues = true
}

/** Compact variant for the Wearable Data Layer (payload size matters). */
val MyozaWireJson: Json = Json(MyozaJson) { encodeDefaults = false; prettyPrint = false }

val MyozaPrettyJson: Json = Json(MyozaJson) { prettyPrint = true }
