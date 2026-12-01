package app.myoza.domain.nutrition

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Serializable
enum class NutritionGoal { LOSE, MAINTAIN, GAIN, RECOMP }

@Serializable
data class NutritionProfile(
    val male: Boolean = true,
    val age: Int = 30,
    val heightCm: Double = 175.0,
    /** 1.2 sedentary · 1.375 light · 1.55 moderate · 1.725 very active · 1.9 athlete (excluding logged workouts). */
    val activityFactor: Double = 1.45,
    val goal: NutritionGoal = NutritionGoal.MAINTAIN,
    /** Desired change per week (negative = loss). */
    val rateKgPerWeek: Double = 0.0,
    val proteinGPerKg: Double = 1.8,
    /** Shift a little energy (as carbs) from rest days to training days, keeping the weekly total constant. */
    val trainingDayCycling: Boolean = true,
    /** Absolute floor (minimal safety guardrail). */
    val minKcal: Double = if (male) 1500.0 else 1200.0,
)

@Serializable
data class NutritionTargets(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double,
    val waterMl: Double,
    val expenditure: Double,
    /** FORMULA (no data yet) or ADAPTIVE (from weight trend + logged intake). */
    val basis: String = "FORMULA",
    val updatedAt: Long = 0,
    val reason: String = "",
)

object Targets {
    const val KCAL_PER_KG = 7700.0

    fun bmr(p: NutritionProfile, weightKg: Double) = 10 * weightKg + 6.25 * p.heightCm - 5 * p.age + if (p.male) 5 else -161

    fun formulaExpenditure(p: NutritionProfile, weightKg: Double) = bmr(p, weightKg) * p.activityFactor

    /** Builds targets for a given daily energy expenditure. */
    fun build(p: NutritionProfile, weightKg: Double, expenditure: Double, basis: String, now: Long, reason: String = ""): NutritionTargets {
        val delta = when (p.goal) {
            NutritionGoal.MAINTAIN -> 0.0
            NutritionGoal.RECOMP -> -150.0
            else -> p.rateKgPerWeek * KCAL_PER_KG / 7.0
        }
        val kcal = max(p.minKcal, expenditure + delta)
        val proteinPerKg = if (p.goal == NutritionGoal.LOSE || p.goal == NutritionGoal.RECOMP) max(p.proteinGPerKg, 2.0) else p.proteinGPerKg
        val protein = proteinPerKg * weightKg
        val fat = max(0.6 * weightKg, kcal * 0.25 / 9)
        val carbs = max(0.0, (kcal - protein * 4 - fat * 9) / 4)
        return NutritionTargets(
            kcal = round10(kcal), protein = protein.roundToInt().toDouble(), carbs = carbs.roundToInt().toDouble(), fat = fat.roundToInt().toDouble(),
            fiber = (kcal / 1000 * 14).roundToInt().toDouble(), waterMl = round10(weightKg * 35), expenditure = round10(expenditure),
            basis = basis, updatedAt = now, reason = reason,
        )
    }

    /** Training-day / rest-day split that keeps the weekly energy identical (carbs move, protein and fat stay). */
    fun forDay(t: NutritionTargets, p: NutritionProfile, trainingDaysPerWeek: Int, isTrainingDay: Boolean): NutritionTargets {
        if (!p.trainingDayCycling || trainingDaysPerWeek !in 1..6) return t
        val bump = 120.0
        val restCut = bump * trainingDaysPerWeek / (7 - trainingDaysPerWeek)
        val dk = if (isTrainingDay) bump else -restCut
        return t.copy(kcal = round10(max(p.minKcal, t.kcal + dk)), carbs = max(0.0, (t.carbs + dk / 4)).roundToInt().toDouble())
    }

    private fun round10(x: Double) = (x / 10).roundToInt() * 10.0
}

/** One day of evidence for the adaptive expenditure estimate. */
data class DayData(val epochDay: Long, val weightKg: Double?, val intakeKcal: Double?, val intakeComplete: Boolean)

/**
 * Adaptive expenditure from energy balance: expenditure ≈ intake − Δstored energy, with stored energy taken from a
 * smoothed weight trend (not daily scale noise). Wearable "active calories" are deliberately NOT added: the weight
 * trend already contains every activity, so adding them would double count.
 */
object AdaptiveExpenditure {

    /** Exponentially smoothed weight trend (≈ 10-day half-life), tolerant of missing weigh-ins. */
    fun trend(days: List<DayData>, alpha: Double = 0.1): Map<Long, Double> {
        val out = LinkedHashMap<Long, Double>()
        var t: Double? = null
        var lastDay: Long? = null
        for (d in days.sortedBy { it.epochDay }) {
            val w = d.weightKg ?: continue
            t = if (t == null) w else {
                val gap = (d.epochDay - lastDay!!).coerceAtLeast(1)
                val a = 1 - Math.pow(1 - alpha, gap.toDouble())
                t + a * (w - t)
            }
            lastDay = d.epochDay
            out[d.epochDay] = t
        }
        return out
    }

    data class Estimate(val expenditure: Double, val confidence: Double, val trendChangeKgPerWeek: Double, val loggedDays: Int)

    /**
     * Estimates daily expenditure over the last [window] days. Days without a complete food log are excluded from the
     * intake average. Blends with [prior] (formula estimate) by how much evidence exists.
     */
    fun estimate(days: List<DayData>, prior: Double, window: Int = 21): Estimate {
        val recent = days.sortedBy { it.epochDay }.takeLast(window)
        val tr = trend(days)
        val trendDays = recent.mapNotNull { d -> tr[d.epochDay]?.let { d.epochDay to it } }
        val logged = recent.filter { it.intakeComplete && it.intakeKcal != null && it.intakeKcal > 400 }
        if (trendDays.size < 2 || logged.size < 5) return Estimate(prior, 0.0, 0.0, logged.size)
        val span = (trendDays.last().first - trendDays.first().first).coerceAtLeast(1)
        val dKg = trendDays.last().second - trendDays.first().second
        val avgIntake = logged.map { it.intakeKcal!! }.average()
        val raw = avgIntake - dKg * Targets.KCAL_PER_KG / span
        val confidence = min(1.0, logged.size / 14.0) * min(1.0, span / 14.0)
        // Bound the data-driven estimate to a plausible band around the formula to resist logging gaps.
        val bounded = raw.coerceIn(prior * 0.7, prior * 1.4)
        return Estimate(prior + (bounded - prior) * confidence, confidence, dKg / span * 7, logged.size)
    }

    /**
     * Weekly check-in: new targets from the adaptive estimate, changed by at most [maxStepKcal] per week so a single odd
     * week never swings targets. Returns null when there is not enough evidence to change anything.
     */
    fun weeklyUpdate(current: NutritionTargets, profile: NutritionProfile, weightKg: Double, days: List<DayData>, now: Long, maxStepKcal: Double = 150.0): NutritionTargets? {
        val prior = Targets.formulaExpenditure(profile, weightKg)
        val est = estimate(days, prior)
        if (est.confidence < 0.35) return null
        val proposal = Targets.build(profile, weightKg, est.expenditure, "ADAPTIVE", now)
        val step = (proposal.kcal - current.kcal).coerceIn(-maxStepKcal, maxStepKcal)
        if (abs(step) < 30) return null
        val reason = "Trend ${"%+.2f".format(est.trendChangeKgPerWeek)} kg/week over ${est.loggedDays} logged days → expenditure ≈ ${est.expenditure.roundToInt()} kcal"
        return Targets.build(profile, weightKg, current.expenditure + step, "ADAPTIVE", now, reason).let { t ->
            if (abs(t.kcal - current.kcal) > maxStepKcal + 10) t.copy(kcal = current.kcal + step) else t
        }
    }

    @Suppress("unused") private fun sigmoid(x: Double) = 1 / (1 + exp(-x))
}
