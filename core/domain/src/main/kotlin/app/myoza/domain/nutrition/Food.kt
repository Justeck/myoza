package app.myoza.domain.nutrition

import kotlinx.serialization.Serializable

@Serializable
enum class FoodSource { USDA, CIQUAL, COFID, OFF, USDA_BRANDED, LABEL_OCR, USER, MYOZA }

/** How much to trust the numbers: lab-analysed tables > manufacturer labels > crowd data > user/AI estimates. */
@Serializable
enum class DataQuality { ANALYSED, LABEL, COMMUNITY, USER, ESTIMATE }

@Serializable
data class Serving(val label: String, val grams: Double, val default: Boolean = false)

/**
 * A food or product. Nutrients are per 100 g (per 100 ml for drinks when [perMl] is true, converted with
 * [densityGPerMl]). Allergen data is only trusted when [allergensKnown] is true — missing data never means safe.
 */
@Serializable
data class Food(
    val id: String,
    val name: String,
    val names: Map<String, String> = emptyMap(),
    val brand: String? = null,
    val barcode: String? = null,
    /** Coarse group for search/recommendations: grain, meat, fish, dairy, egg, legume, vegetable, fruit, nut, oil, sweet, drink, supplement, dish… */
    val group: String? = null,
    val per100: Nutrients,
    val perMl: Boolean = false,
    val servings: List<Serving> = emptyList(),
    val densityGPerMl: Double? = null,
    /** Fraction that is eaten (bananas without peel ≈ 0.64) when weights refer to the whole item. */
    val edibleFraction: Double = 1.0,
    /** RAW, COOKED, AS_SOLD */
    val state: String = "AS_SOLD",
    /** For cooked foods: id of the raw equivalent and cooked/raw weight ratio (pasta ≈ 2.25). */
    val rawId: String? = null,
    val cookedYield: Double? = null,
    val allergens: Set<String> = emptySet(),
    val traces: Set<String> = emptySet(),
    val allergensKnown: Boolean = false,
    /** vegan, vegetarian, gluten_free, lactose_free, halal… only when stated by the source. */
    val diets: Set<String> = emptySet(),
    val source: FoodSource = FoodSource.USER,
    val sourceRef: String? = null,
    val quality: DataQuality = DataQuality.USER,
    /** 1 cheap · 2 mid · 3 premium (rough, for budget-aware suggestions). */
    val costTier: Int? = null,
) {
    fun displayName(lang: String) = names[lang] ?: name
    val defaultServing get() = servings.firstOrNull { it.default } ?: servings.firstOrNull()
}

/** EU-14 allergen vocabulary used across foods, recipes and the user's exclusions. */
object Allergens {
    val ALL = listOf("gluten", "crustaceans", "eggs", "fish", "peanuts", "soy", "milk", "nuts", "celery", "mustard", "sesame", "sulphites", "lupin", "molluscs")
}
