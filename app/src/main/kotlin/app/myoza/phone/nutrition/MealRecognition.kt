package app.myoza.phone.nutrition

import app.myoza.domain.MyozaJson
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.NutritionEngine
import app.myoza.phone.AppContainer
import app.myoza.phone.ai.AiMessage
import app.myoza.phone.ai.AiOutcome
import app.myoza.phone.ai.AiTask
import app.myoza.phone.ai.S
import kotlinx.serialization.Serializable

/**
 * Meal recognition from a photo or a sentence. AI (when available) only *names* the foods and estimates amounts;
 * every item is then matched to the food database and nutrition is calculated by the engine. Plain sentences are
 * first parsed on the device — the AI is used only when the local parser is unsure.
 */
class MealRecognition(private val c: AppContainer) {

    @Serializable
    data class AiItem(val name: String, val grams: Double, val confidence: Double = 0.5, val note: String = "")
    @Serializable
    data class AiMeal(val items: List<AiItem>, val hiddenFatsLikely: Boolean = false, val comment: String = "")

    /** One recognised line, matched (or not) to a food, editable before logging. */
    data class Line(val label: String, val grams: Double, val food: Food?, val candidates: List<Food>, val confidence: Double, val note: String = "")

    sealed interface Result {
        data class Ok(val lines: List<Line>, val hiddenFatsLikely: Boolean, val usedAi: Boolean, val comment: String = "") : Result
        data class NeedsAi(val reason: AiOutcome.Reason?) : Result
    }

    private val schema = S.obj(
        "items" to S.arr(S.obj("name" to S.str("Generic food name in English as found in a nutrition database, e.g. 'Pasta, cooked', 'Chicken breast, grilled'"),
            "grams" to S.num("Estimated edible weight in grams"), "confidence" to S.num("0-1"), "note" to S.str("Short note, e.g. 'sauce amount uncertain'"))),
        "hiddenFatsLikely" to S.bool("True if oil/butter/dressing is probably present but not visible"),
        "comment" to S.str("One short sentence for the user, in their language"),
    )

    // ------------------------------------------------------------------ text

    private val numberWords = mapOf("a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "half" to 0.5,
        "un" to 1.0, "uno" to 1.0, "una" to 1.0, "due" to 2.0, "tre" to 3.0, "mezzo" to 0.5, "mezza" to 0.5)
    private val unitWords = setOf("g", "gr", "grams", "grammi", "kg", "ml", "l", "cup", "cups", "tbsp", "tsp", "slice", "slices", "fetta", "fette",
        "piece", "pieces", "pezzo", "pezzi", "can", "glass", "bicchiere", "tazza", "cucchiaio", "cucchiaino", "scoop", "serving", "porzione", "of", "di")

    /** Local parse of "2 eggs, 1 slice of toast and 10 g butter". Returns null when unsure. */
    suspend fun parseLocally(text: String): Result.Ok? {
        val chunks = text.lowercase().split(Regex(",|\\+| and | with | e | con |;|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        if (chunks.isEmpty() || chunks.size > 8) return null
        val lines = mutableListOf<Line>()
        for (chunk in chunks) {
            val tokens = chunk.split(Regex("\\s+")).toMutableList()
            var amount: Double? = null
            var unit: String? = null
            tokens.firstOrNull()?.let { t -> (t.replace(',', '.').toDoubleOrNull() ?: numberWords[t])?.let { amount = it; tokens.removeAt(0) } }
            tokens.firstOrNull()?.takeIf { it in unitWords && it != "of" && it != "di" }?.let { unit = it; tokens.removeAt(0) }
            Regex("^(\\d+)(g|ml)$").find(tokens.firstOrNull() ?: "")?.let { m -> amount = m.groupValues[1].toDouble(); unit = m.groupValues[2]; tokens.removeAt(0) }
            while (tokens.firstOrNull() in setOf("of", "di", "de")) tokens.removeAt(0)
            val name = tokens.joinToString(" ")
            if (name.length < 2) return null
            val hits = c.nutrition.search(name).map { it.food }.take(5)
            val food = hits.firstOrNull() ?: return null
            // Relevance check: the first word of the query must appear in the matched name.
            val first = name.split(" ").first()
            if (!FoodDatabase.fold(food.displayName(c.nutrition.lang()) + " " + food.name).contains(FoodDatabase.fold(first).trimEnd('s'))) return null
            val grams = when {
                unit != null -> NutritionEngine.grams(food, amount ?: 1.0, unit)?.grams
                amount != null -> NutritionEngine.grams(food, amount!!, "piece")?.grams
                else -> food.defaultServing?.grams ?: 100.0
            } ?: return null
            lines += Line(chunk, grams, food, hits, confidence = 0.8)
        }
        return Result.Ok(lines, hiddenFatsLikely = false, usedAi = false)
    }

    suspend fun fromText(text: String): Result {
        parseLocally(text)?.let { return it }
        if (!c.ai.available()) return Result.NeedsAi(null)
        val out = c.ai.run(AiTask.MEAL_TEXT, SYSTEM_TEXT + langNote(), listOf(AiMessage("user", text)), schema, AiMeal.serializer(), "meal_text")
        return toResult(out)
    }

    suspend fun fromPhoto(jpeg: ByteArray, hint: String = ""): Result {
        if (!c.ai.available()) return Result.NeedsAi(null)
        val out = c.ai.run(AiTask.MEAL_PHOTO, SYSTEM_PHOTO + langNote(), listOf(AiMessage("user", "Identify the foods in this meal photo." + if (hint.isNotBlank()) " User note: $hint" else "")),
            schema, AiMeal.serializer(), "meal_photo", images = listOf(jpeg))
        return toResult(out)
    }

    private fun langNote(): String {
        val tag = c.nutrition.lang()
        val name = java.util.Locale.forLanguageTag(tag).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { "English" }
        return " Write 'comment' and 'note' in $name. Keep 'name' in English (database search)."
    }

    private suspend fun toResult(out: AiOutcome<AiMeal>): Result = when (out) {
        is AiOutcome.Ok -> Result.Ok(out.value.items.filter { it.grams > 0 }.take(12).map { item ->
            val hits = c.nutrition.search(item.name).map { it.food }.take(6)
            Line(item.name, item.grams, hits.firstOrNull(), hits, item.confidence, item.note)
        }, out.value.hiddenFatsLikely, usedAi = true, comment = out.value.comment)
        is AiOutcome.Unavailable -> Result.NeedsAi(out.reason)
    }

    companion object {
        private const val SYSTEM_TEXT = "Split the user's description of what they ate into separate foods with realistic gram estimates (edible weight, as eaten). " +
            "Use generic database-style English names (e.g. 'Bread, whole wheat', 'Butter', 'Egg, fried'). Do not compute nutrition."
        private const val SYSTEM_PHOTO = "You estimate meals from photos for a food diary. List each visible food with a generic database-style English name " +
            "(cooked state included, e.g. 'Pasta, cooked', 'Pesto sauce', 'Chicken breast, grilled') and the estimated edible grams on the plate, using plate " +
            "and cutlery size as scale. Be honest about uncertainty (confidence 0-1). Flag hiddenFatsLikely when oil, butter or dressing is probably used. " +
            "Never invent nutrition values; the app calculates them. Photos cannot reveal exact amounts."
    }
}
