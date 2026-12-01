package app.myoza.domain.nutrition

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Strict requirements (never violated) and soft preferences (steer ranking). */
@Serializable
data class FoodPreferences(
    /** Allergens to avoid strictly (EU-14 keys). Recipes without verified allergen data are excluded when non-empty. */
    val allergies: Set<String> = emptySet(),
    /** Required diets (vegan, vegetarian, pescatarian, gluten_free, lactose_free, halal, kosher…). */
    val diets: Set<String> = emptySet(),
    /** Ingredients/words never wanted (strict). */
    val excludeWords: Set<String> = emptySet(),
    val dislikes: Set<String> = emptySet(),
    val likes: Set<String> = emptySet(),
    val cuisines: Set<String> = emptySet(),
    val maxMinutes: Int? = null,
    /** Kitchen equipment the user has; empty = assume a normal kitchen. */
    val equipment: Set<String> = emptySet(),
    /** 1 cheap … 3 premium; null = no budget preference. */
    val maxCostTier: Int? = null,
    val cookingSkill: Int = 2,
)

data class Candidate(val recipe: Recipe, val perServing: Nutrients)

data class Suggestion(val recipe: Recipe, val servings: Double, val nutrients: Nutrients, val score: Double, val reasons: List<String>)

/**
 * Local meal recommender: no AI, runs on-device. Hard filters first (allergies, diets, exclusions), then each recipe is
 * portion-scaled to the remaining energy and scored on fit, protein, preferences, variety, time and cost.
 */
object MealRecommender {

    fun passesStrict(r: Recipe, p: FoodPreferences): Boolean {
        if (p.allergies.isNotEmpty()) {
            if (!r.allergensKnown) return false              // unknown is not safe
            if (r.allergens.any { it in p.allergies }) return false
        }
        if (p.diets.isNotEmpty() && !r.diets.containsAll(p.diets)) return false
        if (p.excludeWords.isNotEmpty()) {
            val text = (r.title + " " + r.ingredients.joinToString(" ") { it.text }).lowercase()
            if (p.excludeWords.any { it.isNotBlank() && it.lowercase() in text }) return false
        }
        return true
    }

    fun suggest(
        candidates: List<Candidate>,
        remaining: Nutrients,
        prefs: FoodPreferences,
        mealType: String?,
        recentlyEaten: Map<String, Int> = emptyMap(),   // recipeId -> days ago
        favourites: Set<String> = emptySet(),
        trainingSoon: Boolean = false,
        limit: Int = 8,
    ): List<Suggestion> {
        val kcalLeft = (remaining.kcal ?: 600.0).coerceAtLeast(150.0)
        val proteinLeft = (remaining.protein ?: 0.0).coerceAtLeast(0.0)
        return candidates.asSequence()
            .filter { passesStrict(it.recipe, prefs) }
            .filter { mealType == null || it.recipe.mealTypes.isEmpty() || mealType in it.recipe.mealTypes }
            .mapNotNull { c -> score(c, kcalLeft, proteinLeft, prefs, recentlyEaten, favourites, trainingSoon) }
            .sortedByDescending { it.score }
            .distinctBy { it.recipe.title.lowercase() }
            .take(limit)
            .toList()
    }

    private fun score(c: Candidate, kcalLeft: Double, proteinLeft: Double, p: FoodPreferences, recent: Map<String, Int>, fav: Set<String>, training: Boolean): Suggestion? {
        val k = c.perServing.kcal ?: return null
        if (k <= 0) return null
        // Portion: aim to cover most of what is left with sensible quarter-serving steps.
        val servings = (((kcalLeft * 0.95) / k) * 4).roundToInt().coerceIn(2, 8) / 4.0
        val n = c.perServing * servings
        val kcal = n.kcal ?: return null
        val reasons = mutableListOf<String>()
        var s = 0.0
        val fit = 1 - min(1.0, abs(kcal - kcalLeft) / kcalLeft)
        s += 3.0 * fit
        if (proteinLeft > 5) {
            val pf = min(1.0, (n.protein ?: 0.0) / proteinLeft)
            s += 2.5 * pf
            if (pf > 0.8) reasons += "protein"
        }
        if (fit > 0.85) reasons += "fits"
        val title = c.recipe.title.lowercase()
        val text = title + " " + c.recipe.ingredients.joinToString(" ") { it.text.lowercase() }
        if (p.likes.any { it.lowercase() in text }) { s += 0.8; reasons += "likes" }
        if (p.dislikes.any { it.lowercase() in text }) s -= 1.5
        if (p.cuisines.isNotEmpty() && c.recipe.cuisine in p.cuisines) s += 0.5
        if (c.recipe.id in fav) { s += 0.6; reasons += "favourite" }
        recent[c.recipe.id]?.let { d -> s -= when { d <= 1 -> 2.0; d <= 3 -> 1.0; d <= 7 -> 0.4; else -> 0.0 } }
        val minutes = (c.recipe.prepMin ?: 0) + (c.recipe.cookMin ?: 0)
        p.maxMinutes?.let { if (minutes > it) s -= 1.2 + (minutes - it) / 30.0 else if (minutes > 0) reasons += "quick" }
        p.maxCostTier?.let { mx -> c.recipe.costTier?.let { if (it > mx) s -= 0.8 * (it - mx) } }
        if (p.equipment.isNotEmpty() && c.recipe.equipment.isNotEmpty() && !p.equipment.containsAll(c.recipe.equipment - "none")) s -= 1.5
        if (training) {
            val carbShare = ((n.carbs ?: 0.0) * 4) / max(1.0, kcal)
            if (carbShare > 0.45) { s += 0.4; reasons += "training" }
        }
        return Suggestion(c.recipe, servings, n.rounded(), s, reasons)
    }
}
