package app.myoza.domain.nutrition

import kotlinx.serialization.Serializable

@Serializable
data class Ingredient(
    /** Food id (bundled database, cache or personal food); null = unmatched free text. */
    val foodId: String? = null,
    val text: String,
    val amount: Double? = null,
    val unit: String? = null,
    /** Resolved grams (filled by the engine/editor so later calculations are stable). */
    val grams: Double? = null,
    val optional: Boolean = false,
    val note: String = "",
)

@Serializable
data class Recipe(
    val id: String,
    val title: String,
    val titles: Map<String, String> = emptyMap(),
    val description: String = "",
    val servings: Double = 1.0,
    val ingredients: List<Ingredient>,
    val steps: List<String> = emptyList(),
    val stepsByLang: Map<String, List<String>> = emptyMap(),
    val prepMin: Int? = null,
    val cookMin: Int? = null,
    /** Cooked total weight when known (lets users log "250 g of this"). */
    val cookedGrams: Double? = null,
    val cuisine: String? = null,
    /** BREAKFAST, LUNCH, DINNER, SNACK, DESSERT, DRINK */
    val mealTypes: Set<String> = emptySet(),
    /** Stated diets the recipe satisfies (vegan, vegetarian, pescatarian, gluten_free…). */
    val diets: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    /** oven, stove, microwave, blender, air_fryer, none */
    val equipment: Set<String> = emptySet(),
    val costTier: Int? = null,
    val difficulty: Int? = null,
    val imageRef: String? = null,
    /** Region pack this recipe belongs to (e.g. "it", "mediterranean", "world"). */
    val pack: String? = null,
    /** Precomputed per-serving nutrients (packs ship them; personal recipes are recomputed by the engine). */
    val perServing: Nutrients? = null,
    val allergens: Set<String> = emptySet(),
    val allergensKnown: Boolean = false,
)

/** A saved combination ("my usual breakfast"): logged in one tap, each item stays editable. */
@Serializable
data class MealItem(
    /** FOOD or RECIPE */
    val kind: String,
    val refId: String?,
    val name: String,
    val amount: Double,
    val unit: String,
    val grams: Double? = null,
    val nutrients: Nutrients? = null,
)

@Serializable
data class SavedMeal(val id: String, val title: String, val items: List<MealItem>, val mealType: String? = null)

@Serializable
data class PlannedMeal(val day: Int, val mealType: String, val recipeId: String?, val title: String, val servings: Double = 1.0, val nutrients: Nutrients? = null)

@Serializable
data class MealPlan(val id: String, val title: String, val days: Int = 7, val meals: List<PlannedMeal>, val targetKcal: Double? = null)

/** A supplement or custom medication with a schedule the user controls (reminders are opt-in, user-set). */
@Serializable
data class Supplement(
    val id: String,
    val name: String,
    /** SUPPLEMENT or MEDICATION */
    val kind: String = "SUPPLEMENT",
    val dose: Double,
    val doseUnit: String,
    /** Nutrients per dose (protein powder, creatine, caffeine…) so logging counts towards targets. */
    val perDose: Nutrients? = null,
    /** DAILY, TRAINING_DAYS, REST_DAYS, WEEKDAYS(…), AS_NEEDED */
    val schedule: String = "DAILY",
    val weekdays: Set<Int> = emptySet(),
    /** Local times "HH:mm" or workout-relative "PRE:30" / "POST:0". */
    val times: List<String> = emptyList(),
    val reminders: Boolean = false,
    val note: String = "",
    /** Catalogue id when chosen from the supplement database. */
    val catalogueId: String? = null,
)
