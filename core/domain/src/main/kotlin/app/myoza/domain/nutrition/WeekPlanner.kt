package app.myoza.domain.nutrition

/**
 * Optional week plan, built locally without AI: each day's targets are split over the chosen meals, recipes are picked
 * with the same recommender as on-demand ideas (strict filters, portion scaling), and a recipe is not repeated within
 * [minGapDays]. The shopping list sums scaled ingredients across the plan.
 */
object WeekPlanner {
    val SPLIT = mapOf("BREAKFAST" to 0.25, "LUNCH" to 0.35, "DINNER" to 0.30, "SNACK" to 0.10)

    fun plan(
        id: String,
        title: String,
        candidates: List<Candidate>,
        dayTargets: List<Nutrients>,
        prefs: FoodPreferences,
        meals: List<String> = listOf("BREAKFAST", "LUNCH", "DINNER"),
        favourites: Set<String> = emptySet(),
        trainingDays: Set<Int> = emptySet(),
        minGapDays: Int = 3,
    ): MealPlan {
        val share = meals.associateWith { SPLIT[it] ?: 0.25 }.let { m -> val total = m.values.sum(); m.mapValues { it.value / total } }
        val lastUsed = mutableMapOf<String, Int>()
        val out = mutableListOf<PlannedMeal>()
        dayTargets.forEachIndexed { day, t ->
            val usedToday = mutableSetOf<String>()
            for (meal in meals) {
                val f = share.getValue(meal)
                val target = Nutrients.of(N.KCAL to t.kcal?.times(f), N.PROTEIN to t.protein?.times(f))
                val recent = lastUsed.mapValues { day - it.value }
                val options = MealRecommender.suggest(candidates, target, prefs, meal, recent, favourites, day in trainingDays, limit = 12)
                val pick = options.firstOrNull { it.recipe.id !in usedToday && (recent[it.recipe.id] ?: Int.MAX_VALUE) >= minGapDays }
                    ?: options.firstOrNull { it.recipe.id !in usedToday }
                    ?: continue
                usedToday += pick.recipe.id
                lastUsed[pick.recipe.id] = day
                out += PlannedMeal(day, meal, pick.recipe.id, pick.recipe.title, pick.servings, pick.nutrients)
            }
        }
        return MealPlan(id, title, dayTargets.size, out, dayTargets.firstOrNull()?.kcal)
    }

    data class ShoppingItem(val key: String, val foodId: String?, val name: String, val grams: Double?, val lines: List<String>)

    /** Ingredients across the plan, scaled to the planned servings; matched foods are summed by grams. */
    fun shoppingList(plan: MealPlan, recipe: (String) -> Recipe?, foodName: (String) -> String?): List<ShoppingItem> {
        data class Acc(var grams: Double = 0.0, var anyGrams: Boolean = false, val lines: MutableList<String> = mutableListOf(), var name: String = "")
        val acc = linkedMapOf<String, Acc>()
        for (m in plan.meals) {
            val r = m.recipeId?.let(recipe) ?: continue
            val factor = m.servings / r.servings.coerceAtLeast(0.1)
            for (i in r.ingredients) {
                if (i.optional) continue
                val key = i.foodId ?: ("text:" + i.text.lowercase().trim())
                val a = acc.getOrPut(key) { Acc(name = i.foodId?.let(foodName) ?: i.text) }
                i.grams?.let { a.grams += it * factor; a.anyGrams = true }
                if (a.lines.size < 3 && i.text !in a.lines) a.lines += i.text
            }
        }
        return acc.map { (k, a) -> ShoppingItem(k, k.takeIf { !it.startsWith("text:") }, a.name, if (a.anyGrams) a.grams else null, a.lines) }
            .sortedBy { it.name.lowercase() }
    }
}
