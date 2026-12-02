package app.myoza.phone.nutrition

import app.myoza.data.db.FoodLogEntity
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.model.MetricKind
import app.myoza.domain.model.Sex
import app.myoza.domain.nutrition.*
import app.myoza.phone.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Everything nutrition the UI needs; arithmetic is deterministic (domain), AI is never used here. */
class NutritionService(private val c: AppContainer) {
    val db = FoodDatabase(c.appContext)

    enum class Meal { BREAKFAST, LUNCH, DINNER, SNACK }

    fun today(): String = LocalDate.now().toString()

    /** Meal that most likely fits "now" (used to preselect the meal when logging). */
    fun mealForNow(t: LocalTime = LocalTime.now()): Meal = when {
        t.hour < 10 || (t.hour == 10 && t.minute < 30) -> Meal.BREAKFAST
        t.hour < 15 -> Meal.LUNCH
        t.hour in 17..22 -> Meal.DINNER
        else -> Meal.SNACK
    }

    // ---------------------------------------------------------------- profile & targets

    suspend fun nutritionProfile(): NutritionProfile {
        c.kv.get(K_PROFILE, NutritionProfile.serializer())?.let { return it }
        val p = c.profiles.current()
        val age = p.birthYear?.let { LocalDate.now().year - it } ?: 30
        val goal = when (p.goal.name) { "FAT_LOSS" -> NutritionGoal.LOSE; "STRENGTH" -> NutritionGoal.MAINTAIN; "AESTHETICS" -> NutritionGoal.RECOMP; else -> NutritionGoal.MAINTAIN }
        return NutritionProfile(male = p.sex != Sex.FEMALE, age = age, heightCm = p.heightCm ?: 175.0, goal = goal,
            rateKgPerWeek = if (goal == NutritionGoal.LOSE) -0.4 else 0.0)
    }

    suspend fun saveProfile(p: NutritionProfile) { c.kv.put(K_PROFILE, NutritionProfile.serializer(), p); recomputeFromFormula() }

    suspend fun weightKg(): Double = c.body.latest(MetricKind.WEIGHT.name)?.value ?: 75.0

    suspend fun targets(): NutritionTargets = c.kv.get(K_TARGETS, NutritionTargets.serializer()) ?: recomputeFromFormula()

    suspend fun recomputeFromFormula(): NutritionTargets {
        val p = nutritionProfile(); val w = weightKg()
        val t = Targets.build(p, w, Targets.formulaExpenditure(p, w), "FORMULA", System.currentTimeMillis())
        c.kv.put(K_TARGETS, NutritionTargets.serializer(), t)
        return t
    }

    /** Targets for a specific day (training-day cycling keeps the weekly total identical). */
    suspend fun targetsFor(day: String): NutritionTargets {
        val t = targets(); val p = nutritionProfile()
        val plan = runCatching { c.programmes.current() }.getOrNull()
        val trainingDays = plan?.schedule?.size ?: 0
        val dow = LocalDate.parse(day).dayOfWeek.value
        val isTraining = plan?.schedule?.containsKey(dow) == true
        return Targets.forDay(t, p, trainingDays, isTraining)
    }

    /**
     * Weekly check-in (called by the maintenance worker). Uses the smoothed weight trend and complete diary days;
     * returns the new targets when they changed (the UI explains why and offers undo).
     */
    suspend fun weeklyCheckIn(): NutritionTargets? = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val last = c.kv.getString(K_LAST_CHECKIN)?.let { LocalDate.parse(it) }
        if (last != null && last.plusDays(6).isAfter(today)) return@withContext null
        val from = today.minusDays(28)
        val weights = c.body.allMeasurements().filter { it.kind == MetricKind.WEIGHT.name && it.takenAt >= from.atStartOfDay(ZoneId.systemDefault()).toEpochSecond() * 1000 }
            .groupBy { java.time.Instant.ofEpochMilli(it.takenAt).atZone(ZoneId.systemDefault()).toLocalDate() }.mapValues { e -> e.value.map { it.value }.average() }
        val log = c.food.range(from.toString(), today.minusDays(1).toString()).groupBy { it.day }
        val cur = targets()
        val days = (0L until 28L).map { i ->
            val d = from.plusDays(i)
            val entries = log[d.toString()].orEmpty()
            val kcal = entries.sumOf { c.food.nutrientsOf(it).kcal ?: 0.0 }
            DayData(d.toEpochDay(), weights[d], kcal.takeIf { entries.isNotEmpty() }, isComplete(d.toString(), entries, kcal, cur.kcal))
        }
        c.kv.putString(K_LAST_CHECKIN, today.toString())
        val upd = AdaptiveExpenditure.weeklyUpdate(cur, nutritionProfile(), weightKg(), days, System.currentTimeMillis()) ?: return@withContext null
        c.kv.put(K_PREVIOUS_TARGETS, NutritionTargets.serializer(), cur)
        c.kv.put(K_TARGETS, NutritionTargets.serializer(), upd)
        upd
    }

    suspend fun undoLastTargetChange() {
        c.kv.get(K_PREVIOUS_TARGETS, NutritionTargets.serializer())?.let { c.kv.put(K_TARGETS, NutritionTargets.serializer(), it) }
    }

    /** A day counts towards the expenditure estimate if the user marked it complete, or it plausibly is (≥2 meals, ≥55% of target). */
    private suspend fun isComplete(day: String, entries: List<FoodLogEntity>, kcal: Double, target: Double): Boolean {
        c.kv.getString("$K_COMPLETE$day")?.let { return it == "1" }
        val meals = entries.filter { it.kind != "WATER" }.map { it.meal }.toSet().size
        return meals >= 2 && kcal >= target * 0.55
    }

    suspend fun setDayComplete(day: String, complete: Boolean) = c.kv.putString("$K_COMPLETE$day", if (complete) "1" else "0")

    // ---------------------------------------------------------------- diary

    data class DayTotals(val nutrients: Nutrients, val waterMl: Double, val byMeal: Map<String, Nutrients>)

    fun totals(entries: List<FoodLogEntity>): DayTotals {
        val food = entries.filter { it.kind != "WATER" && it.kind != "MEDICATION" }
        val water = entries.filter { it.kind == "WATER" || it.kind == "DRINK" }.sumOf { it.grams ?: it.amount }
        return DayTotals(Nutrients.sum(food.map { c.food.nutrientsOf(it) }), water,
            food.groupBy { it.meal }.mapValues { (_, l) -> Nutrients.sum(l.map { c.food.nutrientsOf(it) }) })
    }

    suspend fun logFood(food: Food, amount: Double, unit: String, meal: Meal, day: String = today(), confidence: String = "EXACT"): FoodLogEntity? {
        val (n, g) = NutritionEngine.forAmount(food, amount, unit) ?: return null
        if (food.source == FoodSource.OFF || food.source == FoodSource.USER || food.source == FoodSource.LABEL_OCR) c.food.cache(food, food.source.name)
        return c.food.log(day, meal.name, "FOOD", food.displayName(lang()), amount, NutritionEngine.normUnit(unit), g.grams, n.rounded(), refId = food.id,
            confidence = if (g.estimated && confidence == "EXACT") "ESTIMATE" else confidence)
    }

    suspend fun logQuick(name: String, kcal: Double, protein: Double?, carbs: Double?, fat: Double?, meal: Meal, day: String = today()) =
        c.food.log(day, meal.name, "QUICK", name, 1.0, "serving", null, Nutrients.of(N.KCAL to kcal, N.PROTEIN to protein, N.CARBS to carbs, N.FAT to fat), confidence = "ESTIMATE")

    suspend fun logWater(ml: Double, day: String = today()) =
        c.food.log(day, mealForNow().name, "WATER", "Water", ml, "ml", ml, Nutrients.of(N.WATER to ml))

    /** Repeats an earlier diary line (same food, same amount) — the core of fast logging. */
    suspend fun repeat(e: FoodLogEntity, meal: Meal = Meal.valueOf(e.meal), day: String = today()) =
        c.food.log(day, meal.name, e.kind, e.name, e.amount, e.unit, e.grams, c.food.nutrientsOf(e), refId = e.refId, confidence = e.confidence, note = e.note)

    /** Copies a whole meal from another day ("same breakfast as yesterday"). */
    suspend fun copyMeal(fromDay: String, meal: Meal, toDay: String = today()): Int {
        val src = c.food.day(fromDay).filter { it.meal == meal.name && it.kind != "WATER" }
        src.forEach { repeat(it, meal, toDay) }
        return src.size
    }

    /** Habit predictions: what the user usually eats at this meal (by frequency, then recency), with their usual amount. */
    suspend fun usual(meal: Meal, limit: Int = 6): List<FoodLogEntity> = withContext(Dispatchers.IO) {
        val recent = c.food.recent(45).filter { it.meal == meal.name && it.kind != "WATER" && it.kind != "QUICK" }
        recent.groupBy { (it.refId ?: it.name) + "|" + it.amount + it.unit }
            .entries.sortedWith(compareByDescending<Map.Entry<String, List<FoodLogEntity>>> { it.value.size }.thenByDescending { it.value.maxOf { e -> e.loggedAt } })
            .map { it.value.maxBy { e -> e.loggedAt } }.distinctBy { it.refId ?: it.name }.take(limit)
    }

    // ---------------------------------------------------------------- recipes & suggestions

    suspend fun prefs(): FoodPreferences = c.kv.get(K_PREFS, FoodPreferences.serializer()) ?: FoodPreferences()

    /** Personal recipes (forks and originals) with per-serving nutrition recomputed by the engine. */
    suspend fun myRecipes(): List<Recipe> = withContext(Dispatchers.IO) {
        c.library.byKind(ContentKind.RECIPE).mapNotNull { runCatching { Payloads.recipe(it.payload) }.getOrNull() }.map { r ->
            if (r.perServing != null) r else r.copy(perServing = recipeNutrition(r).perServing)
        }
    }

    // ---------------------------------------------------------------- saved meals ("my usual breakfast")

    /** Saves a logged meal as a reusable combination; every item stays editable when logged again. */
    suspend fun saveMeal(title: String, meal: Meal, entries: List<FoodLogEntity>): SavedMeal? {
        val items = entries.filter { it.kind != "WATER" && it.kind != "SUPPLEMENT" && it.kind != "MEDICATION" }
            .map { MealItem(it.kind, it.refId, it.name, it.amount, it.unit, it.grams, c.food.nutrientsOf(it)) }
        if (items.isEmpty()) return null
        val sm = SavedMeal(app.myoza.domain.content.Forks.newId(ContentKind.MEAL), title.trim().take(60), items, meal.name)
        c.library.save(sm.id, ContentKind.MEAL, sm.title, Payloads.encode(sm), originKind = app.myoza.domain.content.OriginKind.SCRATCH)
        return sm
    }

    suspend fun savedMeals(): List<SavedMeal> =
        c.library.byKind(ContentKind.MEAL).filter { it.deletedAt == null }.mapNotNull { runCatching { Payloads.meal(it.payload) }.getOrNull() }

    /** Logs every item of a saved meal in one tap. */
    suspend fun logSavedMeal(sm: SavedMeal, meal: Meal, day: String = today()): Int {
        sm.items.forEach { i -> c.food.log(day, meal.name, i.kind, i.name, i.amount, i.unit, i.grams, i.nutrients ?: Nutrients.EMPTY, refId = i.refId, confidence = "EXACT") }
        c.library.markUsed(sm.id)
        return sm.items.size
    }

    // ---------------------------------------------------------------- optional week plan + shopping list

    /** Builds (and saves) a 7-day plan from downloaded/personal recipes, starting today. Null when no recipes are available. */
    suspend fun createWeekPlan(packRecipes: List<Recipe>, meals: List<String>): MealPlan? = withContext(Dispatchers.IO) {
        val all = (myRecipes() + packRecipes).filter { it.perServing?.kcal != null }.distinctBy { it.id }
        if (all.isEmpty()) return@withContext null
        val start = LocalDate.now()
        val days = (0L until 7L).map { start.plusDays(it) }
        val targets = days.map { d -> targetsFor(d.toString()).let { t -> Nutrients.of(N.KCAL to t.kcal, N.PROTEIN to t.protein) } }
        val schedule = runCatching { c.programmes.current()?.schedule?.keys }.getOrNull().orEmpty()
        val training = days.indices.filter { days[it].dayOfWeek.value in schedule }.toSet()
        val favs = c.library.byKind(ContentKind.RECIPE).filter { it.favorite }.map { it.id }.toSet()
        val plan = WeekPlanner.plan("mealplan-current", "Week of $start", all.map { Candidate(it, it.perServing!!) }, targets, prefs(), meals, favs, training)
        c.library.save(plan.id, ContentKind.MEAL_PLAN, plan.title, Payloads.encode(plan), originKind = app.myoza.domain.content.OriginKind.SCRATCH)
        c.library.setPrivate(plan.id, true)   // a personal plan, not a template for the review queue
        c.kv.putString(K_PLAN_START, start.toString())
        c.kv.putString(K_PLAN_CHECKED, "")
        plan
    }

    suspend fun currentPlan(): Pair<MealPlan, LocalDate>? {
        val e = c.library.get("mealplan-current")?.takeIf { it.deletedAt == null } ?: return null
        val plan = runCatching { Payloads.mealPlan(e.payload) }.getOrNull() ?: return null
        val start = c.kv.getString(K_PLAN_START)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return plan to start
    }

    suspend fun shoppingList(plan: MealPlan, packRecipes: List<Recipe>): List<WeekPlanner.ShoppingItem> {
        val byId = (myRecipes() + packRecipes).associateBy { it.id }
        val ids = plan.meals.mapNotNull { it.recipeId }.flatMap { id -> byId[id]?.ingredients?.mapNotNull { it.foodId } ?: emptyList() }.distinct()
        val names = ids.associateWith { id -> food(id)?.displayName(lang()) }
        return WeekPlanner.shoppingList(plan, { byId[it] }, { names[it] })
    }

    suspend fun checkedItems(): Set<String> = c.kv.getString(K_PLAN_CHECKED)?.split('\n')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
    suspend fun setChecked(key: String, on: Boolean) {
        val s = checkedItems().let { if (on) it + key else it - key }
        c.kv.putString(K_PLAN_CHECKED, s.joinToString("\n"))
    }

    suspend fun recipeNutrition(r: Recipe): NutritionEngine.RecipeNutrition {
        val foods = r.ingredients.mapNotNull { it.foodId }.distinct().associateWith { food(it) }
        return NutritionEngine.recipe(r, { foods[it] })
    }

    /** Local, deterministic suggestions for what is left today (no AI). */
    suspend fun suggest(packRecipes: List<Recipe>, remaining: Nutrients, meal: Meal, day: String = today()): List<Suggestion> {
        val all = (myRecipes() + packRecipes).filter { it.perServing?.kcal != null }
        val recent = c.food.recent(10).filter { it.kind == "RECIPE" && it.refId != null }
            .associate { it.refId!! to ((System.currentTimeMillis() - it.loggedAt) / 86_400_000L).toInt() }
        val favs = c.library.byKind(ContentKind.RECIPE).filter { it.favorite }.map { it.id }.toSet()
        val plan = runCatching { c.programmes.current() }.getOrNull()
        val trainingToday = plan?.schedule?.containsKey(LocalDate.parse(day).dayOfWeek.value) == true
        val mealType = when (meal) { Meal.BREAKFAST -> "BREAKFAST"; Meal.LUNCH -> "LUNCH"; Meal.DINNER -> "DINNER"; Meal.SNACK -> "SNACK" }
        // What is left, shared fairly over the meals still to come today.
        val mealsLeft = when (meal) { Meal.BREAKFAST -> 3.2; Meal.LUNCH -> 2.2; Meal.DINNER -> 1.2; Meal.SNACK -> 4.0 }
        val share = Nutrients(remaining.values.mapValues { (k, v) -> if (k == N.KCAL || k == N.PROTEIN) v / mealsLeft * if (meal == Meal.SNACK) 1.0 else 1.0 else v })
        return MealRecommender.suggest(all.map { Candidate(it, it.perServing!!) }, share, prefs(), mealType, recent, favs, trainingToday, limit = 8)
    }

    suspend fun logRecipe(r: Recipe, servings: Double, meal: Meal, day: String = today()) {
        val n = (r.perServing ?: recipeNutrition(r).perServing) * servings
        c.food.log(day, meal.name, "RECIPE", r.titles[lang()] ?: r.title, servings, "serving", r.cookedGrams?.let { it / r.servings * servings }, n.rounded(), refId = r.id)
        c.library.get(r.id)?.let { c.library.markUsed(it.id) }
    }

    // ---------------------------------------------------------------- search

    data class Hit(val food: Food, val origin: String)

    suspend fun search(q: String): List<Hit> = withContext(Dispatchers.IO) {
        val lang = lang()
        val query = q.trim()
        if (query.length < 2) return@withContext emptyList()
        val mine = c.library.byKind(ContentKind.FOOD).mapNotNull { runCatching { Payloads.food(it.payload) }.getOrNull() }
            .filter { FoodDatabase.fold(it.displayName(lang) + " " + (it.brand ?: "")).contains(FoodDatabase.fold(query)) }
            .map { Hit(it, "MINE") }
        val cached = c.food.searchCache(query, 20).map { Hit(it, "CACHE") }
        val official = c.official.foods.filter { FoodDatabase.fold(it.displayName(lang) + " " + (it.brand ?: "")).contains(FoodDatabase.fold(query)) }.map { Hit(it, "OFFICIAL") }
        val generic = db.search(query, lang).map { Hit(it, "GENERIC") }
        (mine + official + cached + generic).distinctBy { it.food.id }
    }

    suspend fun food(id: String): Food? = withContext(Dispatchers.IO) {
        when {
            id.startsWith("usda:") || id.startsWith("cofid:") || id.startsWith("ciqual:") -> db.get(id, lang())
            id.startsWith("official:") -> c.official.foods.firstOrNull { it.id == id }
            else -> c.food.cached(id) ?: c.library.get(id)?.let { runCatching { Payloads.food(it.payload) }.getOrNull() }
        }
    }

    suspend fun barcode(code: String): OpenFoodFacts.Lookup {
        c.food.byBarcode(code)?.let { return OpenFoodFacts.Lookup.Found(it) }
        val r = OpenFoodFacts.byBarcode(code, lang())
        if (r is OpenFoodFacts.Lookup.Found) c.food.cache(r.food, "OFF")
        return r
    }

    fun lang() = app.myoza.phone.i18n.ExerciseTexts.normalize(java.util.Locale.getDefault().toLanguageTag())

    companion object {
        const val K_PROFILE = "nutrition.profile"
        const val K_TARGETS = "nutrition.targets"
        const val K_PREVIOUS_TARGETS = "nutrition.targets.previous"
        const val K_LAST_CHECKIN = "nutrition.checkin"
        const val K_COMPLETE = "nutrition.complete."
        const val K_PREFS = "nutrition.prefs"
        const val K_PLAN_START = "nutrition.plan.start"
        const val K_PLAN_CHECKED = "nutrition.plan.checked"
    }
}
