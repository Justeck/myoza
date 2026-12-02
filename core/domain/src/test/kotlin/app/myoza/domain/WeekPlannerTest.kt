package app.myoza.domain

import app.myoza.domain.nutrition.*
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WeekPlannerTest {
    private fun r(id: String, meal: String, kcal: Double, protein: Double, allergens: Set<String> = emptySet(), grams: Double = 100.0) =
        Recipe(id, id, servings = 1.0, ingredients = listOf(Ingredient("usda:$id-base", "$id base", grams = grams), Ingredient(null, "salt to taste", optional = true)),
            mealTypes = setOf(meal), allergens = allergens, allergensKnown = true, perServing = Nutrients.of(N.KCAL to kcal, N.PROTEIN to protein))

    private val recipes = listOf(
        r("oats", "BREAKFAST", 400.0, 20.0), r("eggs", "BREAKFAST", 350.0, 25.0, setOf("eggs")), r("yogurt", "BREAKFAST", 300.0, 25.0, setOf("milk")),
        r("bowl", "LUNCH", 600.0, 40.0), r("wrap", "LUNCH", 550.0, 35.0, setOf("gluten")), r("salad", "LUNCH", 450.0, 30.0), r("soup", "LUNCH", 400.0, 20.0),
        r("salmon", "DINNER", 650.0, 45.0, setOf("fish")), r("chili", "DINNER", 600.0, 40.0), r("curry", "DINNER", 620.0, 35.0), r("stirfry", "DINNER", 580.0, 38.0),
    )
    private val cands = recipes.map { Candidate(it, it.perServing!!) }
    private val week = List(7) { Nutrients.of(N.KCAL to 2200.0, N.PROTEIN to 150.0) }

    @Test fun fillsEveryMealWithoutRepeatsWithinThreeDays() {
        val p = WeekPlanner.plan("p", "Week", cands, week, FoodPreferences())
        assertThat(p.meals).hasSize(21)
        for (meal in listOf("BREAKFAST", "LUNCH", "DINNER")) {
            val seq = p.meals.filter { it.mealType == meal }.sortedBy { it.day }.map { it.recipeId }
            seq.forEachIndexed { i, id -> (1..2).forEach { d -> if (i - d >= 0) assertThat(seq[i - d]).isNotEqualTo(id) } }
        }
        // Portions scale towards each meal's share of the day.
        val dinners = p.meals.filter { it.mealType == "DINNER" }
        dinners.forEach { assertThat(it.nutrients!!.kcal!!).isWithin(250.0).of(2200 * 0.30) }
    }

    @Test fun strictAllergiesAreNeverPlanned() {
        val p = WeekPlanner.plan("p", "Week", cands, week, FoodPreferences(allergies = setOf("eggs", "fish")))
        assertThat(p.meals.map { it.recipeId }).containsNoneOf("eggs", "salmon")
    }

    @Test fun shoppingListSumsScaledGramsAndSkipsOptional() {
        val p = MealPlan("p", "Week", 2, listOf(PlannedMeal(0, "LUNCH", "bowl", "bowl", 2.0), PlannedMeal(1, "LUNCH", "bowl", "bowl", 1.0)))
        val list = WeekPlanner.shoppingList(p, { id -> recipes.firstOrNull { it.id == id } }, { null })
        assertThat(list).hasSize(1)
        assertThat(list[0].grams).isWithin(0.01).of(300.0)
    }
}
