package app.myoza.domain.nutrition

/**
 * Deterministic nutrition arithmetic shared by manual logging, recipes, imports, photo recognition and
 * recommendations. AI never produces numbers here: it only names foods and amounts, the engine does the maths.
 */
object NutritionEngine {

    /** Result of turning "2 tbsp" of a food into grams; [estimated] when a generic conversion was needed. */
    data class Grams(val grams: Double, val estimated: Boolean)

    private val MASS = mapOf("g" to 1.0, "gram" to 1.0, "grams" to 1.0, "kg" to 1000.0, "mg" to 0.001, "oz" to 28.3495, "lb" to 453.592)
    private val VOLUME_ML = mapOf(
        "ml" to 1.0, "l" to 1000.0, "cl" to 10.0, "dl" to 100.0, "tsp" to 4.93, "tbsp" to 14.79, "cup" to 240.0,
        "fl_oz" to 29.57, "glass" to 200.0, "shot" to 30.0,
    )
    /** Generic densities (g/ml) used only when a food has none — marked as estimates. */
    private val GROUP_DENSITY = mapOf("oil" to 0.92, "drink" to 1.0, "dairy" to 1.03, "grain" to 0.75, "sweet" to 0.85, "sauce" to 1.05)

    fun normUnit(u: String?): String = when (val x = (u ?: "g").trim().lowercase().removeSuffix(".")) {
        "gr", "grammi", "gramm", "gramos", "grammes" -> "g"
        "tablespoon", "tablespoons", "cucchiaio", "cucchiai", "el" -> "tbsp"
        "teaspoon", "teaspoons", "cucchiaino", "cucchiaini", "tl" -> "tsp"
        "cups", "tazza", "tazze" -> "cup"
        "litre", "liter", "litri", "liters" -> "l"
        "millilitre", "milliliter" -> "ml"
        "pcs", "pc", "pezzo", "pezzi", "pieces", "unit", "units", "x" -> "piece"
        "servings", "porzione", "porzioni", "portion", "portions" -> "serving"
        "slices", "fetta", "fette" -> "slice"
        else -> x
    }

    fun grams(food: Food, amount: Double, unit: String?): Grams? {
        val u = normUnit(unit)
        MASS[u]?.let { return Grams(amount * it, false) }
        VOLUME_ML[u]?.let { ml ->
            val d = food.densityGPerMl
            return if (d != null) Grams(amount * ml * d, false) else Grams(amount * ml * (GROUP_DENSITY[food.group] ?: 1.0), true)
        }
        // Named servings: exact label first ("slice", "medium egg"), then the default serving for "serving/piece".
        food.servings.firstOrNull { normUnit(it.label) == u || it.label.equals(unit, true) }?.let { return Grams(amount * it.grams, false) }
        if (u == "serving" || u == "piece" || u == "slice") food.defaultServing?.let { return Grams(amount * it.grams, false) }
        return null
    }

    /** Nutrients for [grams] of [food] (as eaten). */
    fun forGrams(food: Food, grams: Double): Nutrients {
        val base = if (food.perMl) food.per100 * ((1.0 / (food.densityGPerMl ?: 1.0))) else food.per100
        return base.completed() * (grams / 100.0)
    }

    fun forAmount(food: Food, amount: Double, unit: String?): Pair<Nutrients, Grams>? =
        grams(food, amount, unit)?.let { g -> forGrams(food, g.grams) to g }

    /** Recipe totals and per-serving values; unresolved ingredients mark the result incomplete rather than zero. */
    data class RecipeNutrition(val total: Nutrients, val perServing: Nutrients, val unresolved: List<Ingredient>, val estimatedUnits: Boolean, val totalGrams: Double)

    fun recipe(recipe: Recipe, resolve: (String) -> Food?): RecipeNutrition {
        var total = Nutrients.EMPTY
        val unresolved = mutableListOf<Ingredient>()
        var estimated = false
        var grams = 0.0
        for (ing in recipe.ingredients) {
            if (ing.optional) continue
            val food = ing.foodId?.let(resolve)
            val g = ing.grams?.let { Grams(it, false) } ?: food?.let { f -> ing.amount?.let { grams(f, it, ing.unit) } }
            if (food == null || g == null) { unresolved += ing; continue }
            estimated = estimated || g.estimated
            grams += g.grams
            total += forGrams(food, g.grams)
        }
        if (unresolved.isNotEmpty()) total = total.copy(incomplete = total.incomplete + N.MACROS)
        val s = recipe.servings.coerceAtLeast(0.1)
        return RecipeNutrition(total, total * (1.0 / s), unresolved, estimated, grams)
    }

    /** Re-scales a recipe to a new number of servings (ingredient amounts and grams scale linearly). */
    fun scale(recipe: Recipe, servings: Double): Recipe {
        val f = servings / recipe.servings.coerceAtLeast(0.1)
        return recipe.copy(
            servings = servings, cookedGrams = recipe.cookedGrams?.times(f),
            ingredients = recipe.ingredients.map { it.copy(amount = it.amount?.times(f), grams = it.grams?.times(f)) },
            perServing = null,
        )
    }

    /** Grams of cooked food → nutrients using the raw equivalent and yield when the database only has raw values. */
    fun cookedToRaw(cookedGrams: Double, cookedYield: Double) = cookedGrams / cookedYield
}
