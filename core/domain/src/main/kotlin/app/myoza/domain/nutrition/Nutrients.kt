package app.myoza.domain.nutrition

import kotlinx.serialization.Serializable
import kotlin.math.round

/** Nutrient keys (per amount; energy in kcal, macros in g, minerals/vitamins in their usual units). */
object N {
    const val KCAL = "kcal"
    const val PROTEIN = "protein"
    const val CARBS = "carbs"
    const val FAT = "fat"
    const val FIBER = "fiber"
    const val SUGAR = "sugar"
    const val SAT_FAT = "satFat"
    const val SALT = "salt"          // g (EU labels); sodium is derived when only one is known
    const val SODIUM = "sodium"      // mg
    const val ALCOHOL = "alcohol"    // g
    const val CAFFEINE = "caffeine"  // mg
    const val WATER = "water"        // g / ml
    const val CALCIUM = "calcium"    // mg
    const val IRON = "iron"          // mg
    const val POTASSIUM = "potassium" // mg
    const val MAGNESIUM = "magnesium" // mg
    const val ZINC = "zinc"          // mg
    const val VIT_C = "vitC"         // mg
    const val VIT_D = "vitD"         // µg
    const val VIT_B12 = "vitB12"     // µg
    const val VIT_A = "vitA"         // µg RAE
    const val FOLATE = "folate"      // µg
    const val OMEGA3 = "omega3"      // g
    const val CREATINE = "creatine"  // g (supplements)

    val MACROS = listOf(KCAL, PROTEIN, CARBS, FAT)
    val DETAIL = listOf(FIBER, SUGAR, SAT_FAT, SALT, ALCOHOL, CAFFEINE)
    val MICROS = listOf(SODIUM, POTASSIUM, CALCIUM, IRON, MAGNESIUM, ZINC, VIT_C, VIT_D, VIT_B12, VIT_A, FOLATE, OMEGA3)
    val UNITS = mapOf(
        KCAL to "kcal", SODIUM to "mg", CAFFEINE to "mg", CALCIUM to "mg", IRON to "mg", POTASSIUM to "mg", MAGNESIUM to "mg",
        ZINC to "mg", VIT_C to "mg", VIT_D to "µg", VIT_B12 to "µg", VIT_A to "µg", FOLATE to "µg",
    )
    fun unit(key: String) = UNITS[key] ?: "g"
}

/**
 * A set of nutrient amounts. A key that is absent means "unknown", never zero. When amounts are added and one
 * side lacks a key that the other has, the key is marked [incomplete] (the total is a lower bound).
 */
@Serializable
data class Nutrients(
    val values: Map<String, Double> = emptyMap(),
    val incomplete: Set<String> = emptySet(),
) {
    operator fun get(key: String): Double? = values[key]
    fun known(key: String) = key in values
    val kcal get() = values[N.KCAL]
    val protein get() = values[N.PROTEIN]
    val carbs get() = values[N.CARBS]
    val fat get() = values[N.FAT]

    operator fun times(f: Double) = Nutrients(values.mapValues { it.value * f }, incomplete)

    operator fun plus(o: Nutrients): Nutrients {
        if (values.isEmpty() && incomplete.isEmpty()) return o
        if (o.values.isEmpty() && o.incomplete.isEmpty()) return this
        val keys = values.keys + o.keys()
        val out = HashMap<String, Double>()
        val inc = HashSet<String>(incomplete + o.incomplete)
        for (k in keys) {
            val a = values[k]; val b = o.values[k]
            out[k] = (a ?: 0.0) + (b ?: 0.0)
            if (a == null || b == null) inc += k
        }
        return Nutrients(out, inc)
    }

    private fun keys() = values.keys

    /** Fills energy from macros (4/4/9/7) when a source lists macros but no energy, and derives salt⇄sodium. */
    fun completed(): Nutrients {
        val v = values.toMutableMap()
        if (N.KCAL !in v && listOf(N.PROTEIN, N.CARBS, N.FAT).all { it in v })
            v[N.KCAL] = 4 * v[N.PROTEIN]!! + 4 * v[N.CARBS]!! + 9 * v[N.FAT]!! + 7 * (v[N.ALCOHOL] ?: 0.0)
        if (N.SALT !in v && N.SODIUM in v) v[N.SALT] = v[N.SODIUM]!! * 2.5 / 1000.0
        if (N.SODIUM !in v && N.SALT in v) v[N.SODIUM] = v[N.SALT]!! / 2.5 * 1000.0
        return copy(values = v)
    }

    fun rounded(): Nutrients = copy(values = values.mapValues { (k, x) -> if (k == N.KCAL || N.unit(k) == "mg" || N.unit(k) == "µg") round(x) else round(x * 10) / 10 })

    companion object {
        val EMPTY = Nutrients()
        fun of(vararg pairs: Pair<String, Double?>) = Nutrients(pairs.filter { it.second != null }.associate { it.first to it.second!! })
        fun sum(list: Iterable<Nutrients>) = list.fold(EMPTY) { a, b -> a + b }
    }
}
