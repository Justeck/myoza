package app.myoza.phone.nutrition

import app.myoza.data.db.FoodLogEntity
import app.myoza.domain.cycle.CycleData
import app.myoza.domain.cycle.CycleStatus
import app.myoza.domain.cycle.CycleTracker
import app.myoza.domain.nutrition.N
import app.myoza.domain.nutrition.Nutrients
import app.myoza.phone.AppContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Optional food modules (all off by default, switched on in Goals & targets). Each one adds a single card to the Food
 * tab and, where useful, one line to the coach's context — nothing else changes, so the app stays uncluttered.
 */
class FoodModules(private val c: AppContainer) {
    companion object {
        const val DRINKS = "DRINKS"
        const val FASTING = "FASTING"
        const val EATING_OUT = "EATING_OUT"
        const val CYCLE = "CYCLE"
        val ALL = listOf(DRINKS, FASTING, EATING_OUT, CYCLE)

        private const val K_FAST_START = "fast.start"
        private const val K_FAST_HOURS = "fast.hours"
        private const val K_CYCLE_STARTS = "cycle.starts"
        private const val K_CYCLE = "cycle.data"

        /** Caffeine after this hour is flagged as possibly affecting sleep (common guidance: ~8 h before bed). */
        const val CAFFEINE_CUTOFF_HOUR = 14
        /** Generally cited upper reference for healthy adults. */
        const val CAFFEINE_REFERENCE_MG = 400.0
        const val STANDARD_DRINK_G = 10.0
    }

    suspend fun enabled(): Set<String> = c.settings.current().foodModules

    // ------------------------------------------------------------------ alcohol & caffeine

    /** Typical servings (generic averages; users can still log exact products by barcode). */
    @Serializable data class Drink(val id: String, val ml: Double, val kcal: Double, val alcoholG: Double = 0.0, val caffeineMg: Double = 0.0, val carbs: Double = 0.0)

    val drinks = listOf(
        Drink("espresso", 30.0, 1.0, caffeineMg = 63.0),
        Drink("coffee", 240.0, 2.0, caffeineMg = 95.0),
        Drink("tea", 240.0, 2.0, caffeineMg = 47.0),
        Drink("energy", 250.0, 113.0, caffeineMg = 80.0, carbs = 27.0),
        Drink("cola", 330.0, 139.0, caffeineMg = 34.0, carbs = 35.0),
        Drink("beer", 330.0, 142.0, alcoholG = 13.0, carbs = 11.0),
        Drink("wine", 150.0, 125.0, alcoholG = 14.0, carbs = 4.0),
        Drink("spirit", 40.0, 97.0, alcoholG = 14.0),
    )

    suspend fun logDrink(d: Drink, name: String, day: String = LocalDate.now().toString()) =
        c.food.log(day, c.nutrition.mealForNow().name, "FOOD", name, 1.0, "serving", d.ml,
            Nutrients.of(N.KCAL to d.kcal, N.ALCOHOL to d.alcoholG.takeIf { it > 0 }, N.CAFFEINE to d.caffeineMg.takeIf { it > 0 }, N.CARBS to d.carbs, N.PROTEIN to 0.0, N.FAT to 0.0),
            refId = "drink:${d.id}", confidence = "ESTIMATE")

    data class DrinkSummary(val caffeineMg: Double, val lastCaffeineAt: Long?, val alcoholG: Double) {
        val standardDrinks get() = alcoholG / STANDARD_DRINK_G
        val lateCaffeine get() = lastCaffeineAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).hour >= CAFFEINE_CUTOFF_HOUR } == true
    }

    fun drinkSummary(entries: List<FoodLogEntity>): DrinkSummary {
        val withCaffeine = entries.filter { (c.food.nutrientsOf(it)[N.CAFFEINE] ?: 0.0) > 0 }
        return DrinkSummary(
            caffeineMg = withCaffeine.sumOf { c.food.nutrientsOf(it)[N.CAFFEINE] ?: 0.0 },
            lastCaffeineAt = withCaffeine.maxOfOrNull { it.loggedAt },
            alcoholG = entries.sumOf { c.food.nutrientsOf(it)[N.ALCOHOL] ?: 0.0 },
        )
    }

    // ------------------------------------------------------------------ fasting window

    data class Fast(val startedAt: Long?, val targetHours: Int, val lastMealAt: Long?)

    suspend fun fast(): Fast = Fast(
        startedAt = c.kv.getString(K_FAST_START)?.toLongOrNull(),
        targetHours = c.kv.getString(K_FAST_HOURS)?.toIntOrNull() ?: 16,
        // Black coffee, tea or water don't end a fast: only entries with real energy count as a meal.
        lastMealAt = c.food.recent(2).filter { it.kind != "WATER" && it.kind != "SUPPLEMENT" && it.kind != "MEDICATION" && (c.food.nutrientsOf(it).kcal ?: 0.0) >= 15 }.maxOfOrNull { it.loggedAt },
    )

    suspend fun startFast(at: Long = System.currentTimeMillis()) = c.kv.putString(K_FAST_START, at.toString())
    suspend fun endFast() = c.kv.putString(K_FAST_START, "")
    suspend fun setFastHours(h: Int) = c.kv.putString(K_FAST_HOURS, h.coerceIn(12, 24).toString())

    // ------------------------------------------------------------------ cycle tracking

    /** All cycle data (periods, day logs, settings). Migrates the earlier start-date list on first read. */
    suspend fun cycleData(): CycleData {
        c.kv.get(K_CYCLE, CycleData.serializer())?.let { return it }
        val legacy = c.kv.get(K_CYCLE_STARTS, ListSerializer(String.serializer()))?.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.orEmpty()
        val data = if (legacy.isEmpty()) CycleData() else CycleTracker.fromStarts(legacy)
        if (legacy.isNotEmpty()) saveCycle(data)
        return data
    }

    fun observeCycle(): Flow<CycleData?> = c.kv.observe(K_CYCLE, CycleData.serializer())

    suspend fun saveCycle(data: CycleData) {
        c.kv.put(K_CYCLE, CycleData.serializer(), data)
        c.kv.put(K_CYCLE_STARTS, ListSerializer(String.serializer()), emptyList())
    }

    suspend fun cycle(today: LocalDate = LocalDate.now()): CycleStatus? = CycleTracker.status(cycleData(), today)

    /** Imports periods and flow from Health Connect (read only). Null when unavailable or not permitted. */
    suspend fun importCycleFromHealth(): CycleTracker.ImportResult? {
        val imp = c.healthManager.readCycle() ?: return null
        val r = CycleTracker.mergeImport(cycleData(), imp.periods, imp.flowDays, LocalDate.now())
        saveCycle(r.data.copy(lastImportAt = System.currentTimeMillis()))
        return r
    }

    /** Removes every cycle entry and resets cycle settings (the module switch is left as it is). */
    suspend fun deleteCycleData() = saveCycle(CycleData())

    /** One line for the coach (only when the module is on). */
    suspend fun coachLines(): List<String> {
        val on = enabled()
        val out = mutableListOf<String>()
        if (CYCLE in on) {
            val data = cycleData()
            if (data.settings.coachSees) CycleTracker.status(data, LocalDate.now())?.let {
                val today = CycleTracker.day(data, LocalDate.now())
                out += "Menstrual cycle: day ${it.day} of ~${it.avgCycle}, ${it.phase.name.lowercase()} phase" +
                    (if (it.inPeriod) ", on their period" else if (it.daysUntilNext < 0) ", period ${-it.daysUntilNext} days later than their average" else ", next period expected in ~${it.daysUntilNext} days") +
                    (if (today.symptoms.isNotEmpty()) "; logged today: " + today.symptoms.joinToString { s -> s.name.lowercase().replace('_', ' ') } else "") +
                    (today.energy?.let { e -> "; energy $e/5" } ?: "") +
                    " (weight and appetite fluctuations are expected; do not overreact to short-term scale changes; never comment on fertility or contraception)."
            }
        }
        if (FASTING in on) fast().let { f -> out += "Uses a fasting window of ${f.targetHours} h" + (f.startedAt?.let { s -> ", currently fasting for ${(System.currentTimeMillis() - s) / 3_600_000} h" } ?: "") + "." }
        return out
    }
}
