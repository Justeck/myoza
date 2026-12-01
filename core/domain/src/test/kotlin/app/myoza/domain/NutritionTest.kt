package app.myoza.domain

import app.myoza.domain.content.Forks
import app.myoza.domain.nutrition.*
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NutritionTest {

    private val pasta = Food("usda:pasta-dry", "Pasta, dry", group = "grain", per100 = Nutrients.of(N.KCAL to 371.0, N.PROTEIN to 13.0, N.CARBS to 75.0, N.FAT to 1.5),
        servings = listOf(Serving("serving", 80.0, default = true)))
    private val chicken = Food("usda:chicken", "Chicken breast, raw", group = "meat", per100 = Nutrients.of(N.KCAL to 120.0, N.PROTEIN to 22.5, N.CARBS to 0.0, N.FAT to 2.6))
    private val oil = Food("usda:olive-oil", "Olive oil", group = "oil", per100 = Nutrients.of(N.KCAL to 884.0, N.PROTEIN to 0.0, N.CARBS to 0.0, N.FAT to 100.0), densityGPerMl = 0.91)
    private val pesto = Food("off:pesto", "Pesto", group = "sauce", per100 = Nutrients.of(N.KCAL to 450.0, N.FAT to 45.0))   // label without protein/carbs
    private val foods = listOf(pasta, chicken, oil, pesto).associateBy { it.id }

    private fun recipe(pastaG: Double) = Recipe("r1", "Chicken pesto pasta", servings = 2.0, ingredients = listOf(
        Ingredient("usda:pasta-dry", "pasta", pastaG, "g"), Ingredient("usda:chicken", "chicken", 250.0, "g"),
        Ingredient("usda:olive-oil", "olive oil", 1.0, "tbsp"),
    ))

    @Test fun recipeScalesDeterministically() {
        val a = NutritionEngine.recipe(recipe(100.0), foods::get)
        val b = NutritionEngine.recipe(recipe(150.0), foods::get)
        // +50 g dry pasta = +185.5 kcal in total, +92.75 per serving; no AI involved.
        assertThat(b.total.kcal!! - a.total.kcal!!).isWithin(0.01).of(185.5)
        assertThat(b.perServing.kcal!! - a.perServing.kcal!!).isWithin(0.01).of(92.75)
        assertThat(a.unresolved).isEmpty()
        // tbsp of oil uses the oil's own density: 14.79 ml × 0.91 g/ml
        assertThat(a.totalGrams).isWithin(0.01).of(100 + 250 + 14.79 * 0.91)
    }

    @Test fun missingNutrientIsNotZero() {
        val sum = NutritionEngine.forGrams(chicken, 100.0) + NutritionEngine.forGrams(pesto, 20.0)
        assertThat(sum.protein).isWithin(0.001).of(22.5)          // pesto protein unknown…
        assertThat(sum.incomplete).contains(N.PROTEIN)             // …so the total is flagged as a lower bound
        assertThat(sum.incomplete).doesNotContain(N.FAT)
    }

    @Test fun unmatchedIngredientMarksRecipeIncomplete() {
        val r = recipe(100.0).copy(ingredients = recipe(100.0).ingredients + Ingredient(null, "a pinch of mystery spice"))
        val n = NutritionEngine.recipe(r, foods::get)
        assertThat(n.unresolved.map { it.text }).containsExactly("a pinch of mystery spice")
        assertThat(n.total.incomplete).contains(N.KCAL)
    }

    @Test fun unitsAndServings() {
        assertThat(NutritionEngine.grams(pasta, 2.0, "serving")!!.grams).isEqualTo(160.0)
        assertThat(NutritionEngine.grams(pasta, 1.0, "cucchiaio")!!.estimated).isTrue()   // no density for pasta → estimate
        assertThat(NutritionEngine.grams(chicken, 0.5, "kg")!!.grams).isEqualTo(500.0)
    }

    @Test fun forkCopiesTemplateOnly() {
        val original = recipe(100.0).copy(pack = "it", perServing = Nutrients.of(N.KCAL to 500.0))
        val mine = Forks.recipe(original, "recipe-me", " (mine)")
        assertThat(mine.id).isEqualTo("recipe-me")
        assertThat(mine.pack).isNull()
        assertThat(mine.perServing).isNull()          // recalculated from the user's edits
        assertThat(original.title).isEqualTo("Chicken pesto pasta")   // original untouched
    }

    @Test fun targetsRespectFloorAndProtein() {
        val p = NutritionProfile(male = true, age = 22, heightCm = 183.0, activityFactor = 1.55, goal = NutritionGoal.LOSE, rateKgPerWeek = -0.5)
        val t = Targets.build(p, 84.0, Targets.formulaExpenditure(p, 84.0), "FORMULA", 0)
        assertThat(t.protein).isAtLeast(168.0)                // ≥ 2 g/kg in a deficit
        assertThat(t.kcal).isLessThan(t.expenditure)
        val tiny = Targets.build(p.copy(rateKgPerWeek = -3.0), 84.0, 1800.0, "FORMULA", 0)
        assertThat(tiny.kcal).isAtLeast(1500.0)               // floor
        val train = Targets.forDay(t, p, 4, true); val rest = Targets.forDay(t, p, 4, false)
        assertThat(train.kcal * 4 + rest.kcal * 3).isWithin(40.0).of(t.kcal * 7)   // weekly total preserved
    }

    @Test fun adaptiveExpenditureUsesTrendNotNoise() {
        // 28 days eating 2500 kcal while the trend loses ~0.25 kg/week → expenditure ≈ 2500 + 275 = 2775
        val days = (0L until 28L).map { d ->
            val noise = if (d % 2 == 0L) 0.6 else -0.6
            DayData(d, 84.0 - d * 0.25 / 7 + noise, 2500.0, true)
        }
        val e = AdaptiveExpenditure.estimate(days, prior = 2600.0)
        assertThat(e.confidence).isGreaterThan(0.9)
        assertThat(e.expenditure).isWithin(120.0).of(2775.0)
        // A single heavy weigh-in does not move targets by more than the weekly step.
        val cur = Targets.build(NutritionProfile(), 84.0, 2600.0, "FORMULA", 0)
        val upd = AdaptiveExpenditure.weeklyUpdate(cur, NutritionProfile(), 84.0, days, 1)
        if (upd != null) assertThat(kotlin.math.abs(upd.kcal - cur.kcal)).isAtMost(160.0)
    }

    @Test fun recommenderHonoursAllergiesAndScalesPortions() {
        val safe = Recipe("a", "Tuna rice bowl", ingredients = listOf(Ingredient(null, "tuna"), Ingredient(null, "rice")), allergens = setOf("fish"), allergensKnown = true, mealTypes = setOf("DINNER"))
        val nuts = Recipe("b", "Pesto pasta", ingredients = listOf(Ingredient(null, "pesto")), allergens = setOf("nuts", "milk", "gluten"), allergensKnown = true, mealTypes = setOf("DINNER"))
        val unknown = Recipe("c", "Mystery stew", ingredients = listOf(Ingredient(null, "stew")), allergensKnown = false, mealTypes = setOf("DINNER"))
        val cands = listOf(
            Candidate(safe, Nutrients.of(N.KCAL to 420.0, N.PROTEIN to 32.0, N.CARBS to 50.0, N.FAT to 9.0)),
            Candidate(nuts, Nutrients.of(N.KCAL to 600.0, N.PROTEIN to 18.0, N.CARBS to 70.0, N.FAT to 28.0)),
            Candidate(unknown, Nutrients.of(N.KCAL to 500.0, N.PROTEIN to 30.0)),
        )
        val out = MealRecommender.suggest(cands, Nutrients.of(N.KCAL to 650.0, N.PROTEIN to 35.0), FoodPreferences(allergies = setOf("nuts")), "DINNER")
        assertThat(out.map { it.recipe.id }).containsExactly("a")          // nut recipe and unverified recipe excluded
        assertThat(out[0].servings).isEqualTo(1.5)                          // 420 → 630 kcal fits the 650 left
        // Without allergies all three are candidates and the protein-rich one ranks first.
        assertThat(MealRecommender.suggest(cands, Nutrients.of(N.KCAL to 650.0, N.PROTEIN to 35.0), FoodPreferences(), "DINNER").first().recipe.id).isEqualTo("a")
    }
}
