package app.myoza.phone.nutrition

import app.myoza.domain.MyozaJson
import app.myoza.domain.nutrition.DataQuality
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.FoodSource
import app.myoza.domain.nutrition.N
import app.myoza.domain.nutrition.Nutrients
import app.myoza.domain.nutrition.Serving
import app.myoza.phone.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Barcode lookups against Open Food Facts (ODbL data; images CC BY-SA). Requests go straight from the device, so
 * the public per-user rate limits apply naturally; every hit is cached locally for offline use. OFF data is kept
 * in its own cache table (never merged into Myoza's own databases) to respect the share-alike terms.
 */
object OpenFoodFacts {
    private val http = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    private const val FIELDS = "code,product_name,product_name_en,product_name_it,product_name_fr,product_name_de,product_name_es,brands,quantity," +
        "serving_size,serving_quantity,nutriments,nutrition_data_per,allergens_tags,traces_tags,categories_tags,ingredients_analysis_tags"

    sealed interface Lookup {
        data class Found(val food: Food) : Lookup
        data object NotFound : Lookup
        data class Failed(val reason: String) : Lookup
    }

    suspend fun byBarcode(code: String, lang: String): Lookup = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$FIELDS")
            .header("User-Agent", "Myoza/${BuildConfig.VERSION_NAME} (Android; contact via myoza.app)").build()
        runCatching {
            http.newCall(req).execute().use { r ->
                if (r.code == 404) return@withContext Lookup.NotFound
                if (!r.isSuccessful) return@withContext Lookup.Failed("HTTP ${r.code}")
                val o = MyozaJson.parseToJsonElement(r.body.string()).jsonObject
                if (o["status"]?.jsonPrimitive?.contentOrNull == "0") return@withContext Lookup.NotFound
                val p = o["product"]?.jsonObject ?: return@withContext Lookup.NotFound
                toFood(code, p, lang)?.let { Lookup.Found(it) } ?: Lookup.NotFound
            }
        }.getOrElse { Lookup.Failed(it.message ?: "network") }
    }

    fun toFood(code: String, p: JsonObject, lang: String): Food? {
        val nm = p["nutriments"]?.jsonObject ?: return null
        fun v(k: String) = nm["${k}_100g"]?.jsonPrimitive?.doubleOrNull
        val sodiumG = v("sodium")
        val per100 = Nutrients.of(
            N.KCAL to (v("energy-kcal") ?: v("energy")?.let { it / 4.184 }), N.PROTEIN to v("proteins"), N.CARBS to v("carbohydrates"),
            N.FAT to v("fat"), N.SAT_FAT to v("saturated-fat"), N.SUGAR to v("sugars"), N.FIBER to v("fiber"), N.SALT to v("salt"),
            N.SODIUM to sodiumG?.times(1000), N.ALCOHOL to v("alcohol"), N.CAFFEINE to v("caffeine")?.times(1000),
        ).completed()
        if (per100.kcal == null) return null
        fun s(k: String) = p[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val name = s("product_name_$lang") ?: s("product_name") ?: s("product_name_en") ?: return null
        val servingG = p["serving_quantity"]?.jsonPrimitive?.doubleOrNull
        val tags = { k: String -> p[k]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.substringAfter(':') }?.toSet() ?: emptySet() }
        val allergens = tags("allergens_tags").map { OFF_ALLERGEN[it] ?: it }.toSet()
        val analysis = tags("ingredients_analysis_tags")
        return Food(
            id = "off:$code", name = name, brand = s("brands")?.substringBefore(','), barcode = code, group = null,
            per100 = per100, perMl = s("nutrition_data_per") == "100ml",
            servings = servingG?.let { listOf(Serving(s("serving_size") ?: "${it.toInt()} g", it, default = true)) } ?: emptyList(),
            allergens = allergens, traces = tags("traces_tags").map { OFF_ALLERGEN[it] ?: it }.toSet(),
            // OFF lists allergens only when contributors filled them in: an empty list is "unknown", not "none".
            allergensKnown = p["allergens_tags"] != null && (allergens.isNotEmpty() || analysis.isNotEmpty()),
            diets = buildSet { if ("vegan" in analysis) add("vegan"); if ("vegetarian" in analysis || "vegan" in analysis) add("vegetarian") },
            source = FoodSource.OFF, sourceRef = code, quality = DataQuality.COMMUNITY,
        )
    }

    private val OFF_ALLERGEN = mapOf("milk" to "milk", "gluten" to "gluten", "eggs" to "eggs", "nuts" to "nuts", "peanuts" to "peanuts",
        "soybeans" to "soy", "fish" to "fish", "crustaceans" to "crustaceans", "molluscs" to "molluscs", "celery" to "celery",
        "mustard" to "mustard", "sesame-seeds" to "sesame", "sulphur-dioxide-and-sulphites" to "sulphites", "lupin" to "lupin")
}
