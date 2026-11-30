package app.myoza.domain.readiness

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Inputs for the readiness estimate. Every field is optional: capability detection decides what is
 * available. Baselines are rolling 28-day medians computed by the data layer.
 */
data class ReadinessInputs(
    val sleepHours: Double? = null,
    val sleepTargetHours: Double = 8.0,
    val sleepEfficiency: Double? = null,
    val hrvMs: Double? = null,
    val hrvBaselineMs: Double? = null,
    val restingHr: Double? = null,
    val restingHrBaseline: Double? = null,
    /** Average difficulty (1..5) of the last two sessions. */
    val recentDifficulty: Double? = null,
    val daysSinceLastSession: Int? = null,
    /** Discomfort reports in the last 7 days. */
    val recentDiscomfortReports: Int = 0,
)

@Serializable
data class ReadinessComponent(val key: String, val score: Int, val weight: Double)

@Serializable
data class ReadinessEstimate(
    /** 0..100. */
    val score: Int,
    val band: Band,
    val components: List<ReadinessComponent>,
    /** How much data backed this (0..1). */
    val coverage: Double,
) {
    @Serializable
    enum class Band { LOW, MODERATE, GOOD, EXCELLENT }
}

/**
 * Transparent weighted model. Heart rate is never used alone to judge muscular difficulty —
 * it only contributes to systemic recovery, and subjective difficulty keeps the largest weight.
 */
object ReadinessModel {
    fun estimate(i: ReadinessInputs): ReadinessEstimate {
        val parts = mutableListOf<ReadinessComponent>()
        i.sleepHours?.let { h ->
            val ratio = (h / i.sleepTargetHours).coerceIn(0.0, 1.2)
            var s = when {
                ratio >= 1.0 -> 90 + ((ratio - 1.0) * 50).toInt()
                ratio >= 0.85 -> 70 + ((ratio - 0.85) / 0.15 * 20).toInt()
                ratio >= 0.7 -> 45 + ((ratio - 0.7) / 0.15 * 25).toInt()
                else -> (ratio / 0.7 * 45).toInt()
            }
            i.sleepEfficiency?.let { eff -> s = (s * (0.7 + 0.3 * eff.coerceIn(0.0, 1.0))).roundToInt() }
            parts += ReadinessComponent("sleep", s.coerceIn(0, 100), 0.30)
        }
        if (i.hrvMs != null && i.hrvBaselineMs != null && i.hrvBaselineMs > 0) {
            val rel = i.hrvMs / i.hrvBaselineMs
            val s = (70 + (rel - 1.0) * 150).roundToInt().coerceIn(10, 100)
            parts += ReadinessComponent("hrv", s, 0.20)
        }
        if (i.restingHr != null && i.restingHrBaseline != null && i.restingHrBaseline > 0) {
            val delta = i.restingHr - i.restingHrBaseline
            val s = (80 - delta * 6).roundToInt().coerceIn(10, 100)
            parts += ReadinessComponent("resting_hr", s, 0.15)
        }
        i.recentDifficulty?.let { d ->
            val s = (100 - (d - 2.5) * 30).roundToInt().coerceIn(15, 100)
            parts += ReadinessComponent("training_load", s, 0.25)
        }
        i.daysSinceLastSession?.let { days ->
            val s = when (days) { 0 -> 45; 1 -> 75; 2, 3 -> 92; in 4..7 -> 85; else -> 75 }
            parts += ReadinessComponent("recovery_time", s, 0.10)
        }
        if (i.recentDiscomfortReports > 0) {
            parts += ReadinessComponent("discomfort", (80 - i.recentDiscomfortReports * 20).coerceIn(10, 80), 0.15)
        }
        if (parts.isEmpty()) return ReadinessEstimate(70, ReadinessEstimate.Band.GOOD, emptyList(), 0.0)
        val totalW = parts.sumOf { it.weight }
        val score = (parts.sumOf { it.score * it.weight } / totalW).roundToInt().coerceIn(0, 100)
        val band = when {
            score < 40 -> ReadinessEstimate.Band.LOW
            score < 60 -> ReadinessEstimate.Band.MODERATE
            score < 82 -> ReadinessEstimate.Band.GOOD
            else -> ReadinessEstimate.Band.EXCELLENT
        }
        return ReadinessEstimate(score, band, parts, (totalW / 1.15).coerceAtMost(1.0))
    }
}
