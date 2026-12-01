package app.myoza.phone.i18n

import android.content.Context
import app.myoza.domain.MyozaJson
import app.myoza.domain.model.ExerciseText
import app.myoza.domain.model.ExerciseTextProvider
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads localised exercise content from assets/exercises/{lang}.json, falling back to English.
 * Language tags: en, it, fr, es, de, pt, ru, zh, ar.
 */
class ExerciseTexts(private val context: Context) : ExerciseTextProvider {
    private val cache = ConcurrentHashMap<String, Map<String, ExerciseText>>()

    private fun load(lang: String): Map<String, ExerciseText> = cache.getOrPut(lang) {
        runCatching {
            context.assets.open("exercises/$lang.json").bufferedReader().use { r ->
                MyozaJson.decodeFromString(MapSerializer(String.serializer(), ExerciseText.serializer()), r.readText())
            }
        }.getOrDefault(emptyMap())
    }

    override fun text(exerciseId: String, language: String): ExerciseText? =
        load(normalize(language))[exerciseId] ?: load("en")[exerciseId]

    fun name(exerciseId: String, language: String): String = text(exerciseId, language)?.name ?: exerciseId.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /** Secondary (machine) terminology in the user's chosen gym language, or null when disabled/identical. */
    fun machineName(exerciseId: String, uiLanguage: String, machineLanguage: String): String? {
        if (machineLanguage == "off" || normalize(machineLanguage) == normalize(uiLanguage)) return null
        return text(exerciseId, machineLanguage)?.machineName
    }

    companion object {
        val SUPPORTED = listOf("en", "it", "fr", "es", "de", "pt", "ru", "zh", "ar")
        fun normalize(tag: String): String {
            val base = tag.lowercase().substringBefore('-').substringBefore('_')
            return if (base in SUPPORTED) base else "en"
        }
    }
}
