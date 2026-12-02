package app.myoza.phone.nutrition

import app.myoza.domain.MyozaJson
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.nutrition.Ingredient
import app.myoza.domain.nutrition.NutritionEngine
import app.myoza.domain.nutrition.Recipe
import app.myoza.phone.AppContainer
import app.myoza.phone.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Personal recipe import from a web page the user chose (their own use, like saving a bookmark). Reads the page's
 * schema.org Recipe data (JSON-LD), matches ingredients to the local food database without AI, and saves an editable
 * copy to the user's library. The page's photos are not copied; the source URL is kept as a note. Imported recipes are
 * never sent to the contribution queue (OriginKind.IMPORT).
 */
class RecipeImport(private val c: AppContainer) {
    sealed interface Outcome {
        data class Saved(val id: String, val matched: Int, val total: Int) : Outcome
        data object NoRecipe : Outcome
        data object Failed : Outcome
    }

    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).followRedirects(true).build()

    suspend fun import(rawUrl: String): Outcome = withContext(Dispatchers.IO) {
        val url = rawUrl.trim().let { if (!it.startsWith("http://") && !it.startsWith("https://")) "https://$it" else it }
        val html = runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", "Myoza/${BuildConfig.VERSION_NAME} (recipe import)").header("Accept", "text/html").build()).execute().use { r ->
                if (!r.isSuccessful) { android.util.Log.w("RecipeImport", "HTTP ${r.code}"); return@withContext Outcome.Failed }
                // Pages can be large; the JSON-LD is almost always in the first 2 MB.
                r.body.source().let { src -> src.request(2_000_000); src.buffer.clone().readUtf8() }
            }
        }.getOrElse { e -> android.util.Log.w("RecipeImport", "fetch failed", e); return@withContext Outcome.Failed }
        val node = findRecipe(html) ?: return@withContext Outcome.NoRecipe
        val recipe = toRecipe(node, url) ?: return@withContext Outcome.NoRecipe
        val id = Forks.newId(ContentKind.RECIPE)
        val saved = recipe.copy(id = id)
        c.library.save(id, ContentKind.RECIPE, saved.title, Payloads.encode(saved), originId = url.take(300), originKind = OriginKind.IMPORT)
        Outcome.Saved(id, saved.ingredients.count { it.foodId != null }, saved.ingredients.size)
    }

    // ------------------------------------------------------------------ JSON-LD

    internal fun findRecipe(html: String): JsonObject? {
        val scripts = Regex("<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html).map { it.groupValues[1].trim() }
        for (s in scripts) {
            val el = runCatching { MyozaJson.parseToJsonElement(s) }.getOrNull() ?: continue
            search(el)?.let { return it }
        }
        return null
    }

    private fun search(el: JsonElement): JsonObject? = when (el) {
        is JsonArray -> el.firstNotNullOfOrNull { search(it) }
        is JsonObject -> when {
            isRecipe(el["@type"]) -> el
            else -> el["@graph"]?.let { search(it) } ?: el["mainEntity"]?.let { search(it) }
        }
        else -> null
    }

    private fun isRecipe(t: JsonElement?) = when (t) {
        is JsonPrimitive -> t.content.equals("Recipe", true)
        is JsonArray -> t.any { (it as? JsonPrimitive)?.content.equals("Recipe", true) }
        else -> false
    }

    private fun str(e: JsonElement?): String? = when (e) {
        is JsonPrimitive -> e.contentOrNull
        is JsonArray -> e.firstNotNullOfOrNull { str(it) }
        is JsonObject -> str(e["text"] ?: e["name"])
        else -> null
    }?.let { clean(it) }?.takeIf { it.isNotBlank() }

    private fun clean(s: String) = s.replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toInt().toChar().toString() }
        .replace(Regex("\\s+"), " ").trim()

    private fun steps(e: JsonElement?): List<String> = when (e) {
        null -> emptyList()
        is JsonPrimitive -> e.contentOrNull?.split(Regex("\\n+|(?<=\\.)\\s{2,}"))?.map { clean(it) }?.filter { it.isNotBlank() } ?: emptyList()
        is JsonArray -> e.flatMap { steps(it) }
        is JsonObject -> if (e["itemListElement"] != null) steps(e["itemListElement"]) else listOfNotNull(str(e["text"] ?: e["name"]))
    }

    /** ISO-8601 duration (PT1H20M) → minutes. */
    internal fun minutes(s: String?): Int? {
        val m = Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?").find(s ?: return null) ?: return null
        val total = (m.groupValues[1].toIntOrNull() ?: 0) * 1440 + (m.groupValues[2].toIntOrNull() ?: 0) * 60 + (m.groupValues[3].toIntOrNull() ?: 0)
        return total.takeIf { it > 0 }
    }

    private suspend fun toRecipe(o: JsonObject, url: String): Recipe? {
        val title = str(o["name"]) ?: return null
        val lines = (o["recipeIngredient"] ?: o["ingredients"])?.let { e -> if (e is JsonArray) e.mapNotNull { str(it) } else listOfNotNull(str(e)) } ?: emptyList()
        if (lines.isEmpty()) return null
        val servings = str(o["recipeYield"])?.let { Regex("(\\d+(?:[.,]\\d+)?)").find(it)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() }?.coerceIn(1.0, 50.0) ?: 1.0
        return Recipe(
            id = "", title = title.take(120), description = (str(o["description"]) ?: "").take(400),
            servings = servings, ingredients = lines.take(60).map { match(it) }, steps = steps(o["recipeInstructions"]).take(40),
            prepMin = minutes(str(o["prepTime"])), cookMin = minutes(str(o["cookTime"])) ?: minutes(str(o["totalTime"])),
        )
    }

    // ------------------------------------------------------------------ ingredient matching (local, deterministic)

    private val fractions = mapOf("½" to 0.5, "¼" to 0.25, "¾" to 0.75, "⅓" to 1.0 / 3, "⅔" to 2.0 / 3, "⅛" to 0.125)
    private val units = setOf("g", "gr", "gram", "grams", "kg", "ml", "l", "litre", "liter", "cup", "cups", "tbsp", "tablespoon", "tablespoons", "tsp", "teaspoon",
        "teaspoons", "oz", "ounce", "ounces", "lb", "lbs", "pound", "pounds", "slice", "slices", "clove", "cloves", "pinch", "can", "cans", "piece", "pieces", "egg", "eggs")

    internal suspend fun match(line: String): Ingredient {
        var s = line.lowercase().replace(Regex("\\([^)]*\\)"), " ").trim()
        fractions.forEach { (k, v) -> s = s.replace(k, " ${v} ") }
        val tokens = s.split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        var amount: Double? = null
        // "1 1/2", "1/2", "1.5", "200g"
        fun num(t: String): Double? = t.replace(',', '.').toDoubleOrNull() ?: Regex("^(\\d+)/(\\d+)$").find(t)?.let { it.groupValues[1].toDouble() / it.groupValues[2].toDouble() }
        while (tokens.isNotEmpty()) {
            val t = tokens.first()
            val glued = Regex("^(\\d+(?:[.,]\\d+)?)(g|kg|ml|l|oz|lb)$").find(t)
            if (glued != null) { amount = (amount ?: 0.0) + glued.groupValues[1].replace(',', '.').toDouble(); tokens[0] = glued.groupValues[2]; break }
            val n = num(t) ?: break
            amount = (amount ?: 0.0) + n; tokens.removeAt(0)
        }
        val unit = tokens.firstOrNull()?.trimEnd('.')?.takeIf { it in units }?.also { tokens.removeAt(0) }?.let { u ->
            when (u) { "oz", "ounce", "ounces" -> "oz"; "lb", "lbs", "pound", "pounds" -> "lb"; "egg", "eggs" -> "piece"; else -> u }
        }
        while (tokens.firstOrNull() in setOf("of", "fresh", "large", "small", "medium")) tokens.removeAt(0)
        val name = tokens.joinToString(" ").substringBefore(",").substringBefore(" or ").trim()
        if (name.length < 2) return Ingredient(text = line)
        val food = bestFood(name) ?: return Ingredient(text = line, amount = amount, unit = unit)
        val grams = when (unit) {
            "oz" -> (amount ?: 1.0) * 28.35
            "lb" -> (amount ?: 1.0) * 453.6
            null -> if (amount != null) NutritionEngine.grams(food, amount, "piece")?.grams ?: food.defaultServing?.grams?.times(amount) else null
            else -> NutritionEngine.grams(food, amount ?: 1.0, unit)?.grams
        }
        return Ingredient(foodId = food.id, text = line, amount = amount, unit = unit, grams = grams)
    }

    private val stop = setOf("and", "or", "to", "for", "the", "a", "of", "finely", "chopped", "sliced", "diced", "grated", "plus", "extra", "serve", "optional", "about")
    private val unusual = Regex("\\b(duck|goose|quail|turkey|emu|ostrich|dried|powder|dehydrated|canned|babyfood|baby food)\\b")
    private val plain = Regex("\\b(raw|whole)\\b")

    private fun singular(w: String) = when {
        w.endsWith("ies") && w.length > 4 -> w.dropLast(3) + "y"
        w.endsWith("oes") -> w.dropLast(2)
        w.endsWith("s") && !w.endsWith("ss") && w.length > 3 -> w.dropLast(1)
        else -> w
    }

    /** Every significant query word must appear in the food's name; then prefer plain, raw/whole, short names. */
    private suspend fun bestFood(name: String): app.myoza.domain.nutrition.Food? {
        val words = FoodDatabase.fold(name).split(" ").filter { it.length > 1 && it !in stop }.map(::singular)
        if (words.isEmpty()) return null
        val lang = c.nutrition.lang()
        val pool = (c.nutrition.search(name) + c.nutrition.search(words.joinToString(" ")) + c.nutrition.search(words.first()))
            .map { it.food }.distinctBy { it.id }.take(60)
        return pool.mapNotNull { f ->
            val hay = FoodDatabase.fold(f.displayName(lang) + " " + f.name)
            val hits = words.count { hay.contains(it) }
            if (hits < words.size) return@mapNotNull null
            var score = 0.0
            if (hay.startsWith(words.first())) score += 5
            if (plain.containsMatchIn(hay)) score += 2
            if (unusual.containsMatchIn(hay) && words.none { unusual.containsMatchIn(it) }) score -= 6
            score -= hay.length / 25.0
            f to score
        }.maxByOrNull { it.second }?.first
    }
}
