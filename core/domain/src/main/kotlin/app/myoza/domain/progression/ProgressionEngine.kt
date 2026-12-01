package app.myoza.domain.progression

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Myoza 1–5 difficulty scale mapped to estimated repetitions in reserve.
 * 1 Very easy (5+), 2 Easy (3–4), 3 Ideal (2), 4 Hard (1), 5 Maximum (0).
 */
object Difficulty {
    const val VERY_EASY = 1
    const val EASY = 2
    const val IDEAL = 3
    const val HARD = 4
    const val MAX = 5

    fun toRir(d: Int): Double = when (d) {
        1 -> 5.0; 2 -> 3.5; 3 -> 2.0; 4 -> 1.0; else -> 0.0
    }

    /** Difficulty rating whose RIR is closest to the target RIR. */
    fun forRir(rir: Int): Int = (1..5).minBy { abs(toRir(it) - rir) }
}

@Serializable
enum class ProgressionAction { CALIBRATE, INCREASE, HOLD, DECREASE, DELOAD, TECHNIQUE }

@Serializable
enum class ReasonCode {
    /** No history: user picks a comfortable starting weight. */
    NO_HISTORY,
    /** All sets hit the top of the range with reserve to spare. */
    TOP_OF_RANGE,
    /** Way too easy — larger jump. */
    FAR_TOO_EASY,
    /** Within range: add reps before load. */
    BUILD_REPS,
    /** Missed the bottom of the range or hit failure early. */
    BELOW_RANGE,
    /** Discomfort was reported. */
    DISCOMFORT,
    /** Several sessions without progress. */
    PLATEAU,
    /** Adaptation phase — prioritise technique, conservative loading. */
    ADAPTATION,
    /** Low readiness today. */
    LOW_READINESS,
    /** Different machine than last time — history from another machine is only a hint. */
    DIFFERENT_MACHINE,
}

@Serializable
data class Recommendation(
    val action: ProgressionAction,
    val weightKg: Double?,
    val repTarget: Int?,
    val reason: ReasonCode,
    /** 0..1, how sure the engine is (history depth, consistency). */
    val confidence: Double,
    val previousWeightKg: Double? = null,
)

/** One historical exposure to an exercise (one session). */
data class ExposureSet(val weightKg: Double?, val reps: Int, val difficulty: Int?, val discomfort: Boolean = false, val durationMs: Long? = null)
data class Exposure(val dateEpochDay: Long, val machineId: String?, val sets: List<ExposureSet>)

data class ProgressionInput(
    val repMin: Int,
    val repMax: Int,
    val targetRir: Int,
    val incrementKg: Double,
    /** Most recent first. */
    val history: List<Exposure>,
    val machineId: String? = null,
    val inAdaptation: Boolean = false,
    /** 0..100 or null if unknown. */
    val readiness: Int? = null,
    val minWeightKg: Double = 0.0,
    /** Selectorized stacks often have a fixed step; snap recommendations to it. */
    val weightStepKg: Double? = null,
    /** Bodyweight movements progress by reps beyond the range; loaded movements never do. */
    val bodyweight: Boolean = false,
)

/**
 * Deterministic double-progression engine. No AI, no network.
 *
 * Philosophy: add reps inside the range first; when every working set reaches the top of the
 * range at or below the target effort, add the smallest available load step. Never invent a
 * starting load: with no history the engine asks the user to calibrate.
 */
object ProgressionEngine {

    fun recommend(input: ProgressionInput): Recommendation {
        val relevant = input.history.filter { it.sets.any { s -> s.weightKg != null || s.reps > 0 } }
        val sameMachine = if (input.machineId == null) relevant else relevant.filter { it.machineId == null || it.machineId == input.machineId }
        val usedOtherMachine = input.machineId != null && sameMachine.isEmpty() && relevant.isNotEmpty()
        val history = if (usedOtherMachine) relevant else sameMachine
        val last = history.firstOrNull()
            ?: return Recommendation(ProgressionAction.CALIBRATE, null, input.repMin + (input.repMax - input.repMin) / 2, ReasonCode.NO_HISTORY, 0.0)

        val working = last.sets.filter { it.reps > 0 }
        val lastWeight = working.mapNotNull { it.weightKg }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val confidenceBase = (0.35 + 0.15 * history.size.coerceAtMost(4)).coerceAtMost(0.95)

        if (usedOtherMachine) {
            return Recommendation(ProgressionAction.CALIBRATE, lastWeight, input.repMin, ReasonCode.DIFFERENT_MACHINE, 0.25, lastWeight)
        }
        if (lastWeight == null) {
            val best = working.maxOfOrNull { it.reps } ?: input.repMin
            // Bodyweight movement: progress reps only.
            if (input.bodyweight) return Recommendation(ProgressionAction.HOLD, null, (best + 1).coerceAtMost(input.repMax + 5), ReasonCode.BUILD_REPS, confidenceBase)
            // Loaded movement logged without a weight: never push reps past the range — ask for a weight instead.
            return Recommendation(ProgressionAction.CALIBRATE, null, (best + 1).coerceIn(input.repMin, input.repMax), ReasonCode.NO_HISTORY, 0.2)
        }

        val atWeight = working.filter { it.weightKg == lastWeight }
        val targetRir = if (input.inAdaptation) max(input.targetRir, 3) else input.targetRir
        val rirs = atWeight.mapNotNull { it.difficulty?.let(Difficulty::toRir) }
        val avgRir = if (rirs.isEmpty()) null else rirs.average()
        val allTop = atWeight.isNotEmpty() && atWeight.all { it.reps >= input.repMax }
        val anyBelow = atWeight.any { it.reps < input.repMin }
        val firstSetFailure = atWeight.firstOrNull()?.let { it.difficulty == Difficulty.MAX && it.reps < input.repMin } == true
        val discomfort = last.sets.any { it.discomfort }
        val minReps = atWeight.minOfOrNull { it.reps } ?: input.repMin

        if (discomfort) {
            return Recommendation(ProgressionAction.TECHNIQUE, snap(lastWeight - input.incrementKg, input), input.repMin, ReasonCode.DISCOMFORT, confidenceBase, lastWeight)
        }
        if (input.readiness != null && input.readiness < 35) {
            return Recommendation(ProgressionAction.HOLD, lastWeight, minReps.coerceIn(input.repMin, input.repMax), ReasonCode.LOW_READINESS, confidenceBase * 0.8, lastWeight)
        }
        if (firstSetFailure || (anyBelow && (avgRir == null || avgRir < 1.0))) {
            return Recommendation(ProgressionAction.DECREASE, snap(lastWeight - input.incrementKg, input), input.repMin + 1, ReasonCode.BELOW_RANGE, confidenceBase, lastWeight)
        }

        val reserveOk = avgRir == null || avgRir >= targetRir - 0.25
        if (allTop && reserveOk) {
            val farTooEasy = avgRir != null && avgRir >= 4.5 && atWeight.all { it.reps >= input.repMax + 2 }
            val steps = if (farTooEasy && !input.inAdaptation) 2 else 1
            return Recommendation(
                ProgressionAction.INCREASE, snap(lastWeight + steps * input.incrementKg, input), input.repMin,
                if (steps == 2) ReasonCode.FAR_TOO_EASY else ReasonCode.TOP_OF_RANGE, confidenceBase, lastWeight,
            )
        }

        if (isPlateau(history, input)) {
            return Recommendation(ProgressionAction.DELOAD, snap(lastWeight * 0.9, input), input.repMax, ReasonCode.PLATEAU, confidenceBase * 0.8, lastWeight)
        }

        val repTarget = (minReps + 1).coerceIn(input.repMin, input.repMax)
        val reason = if (input.inAdaptation) ReasonCode.ADAPTATION else ReasonCode.BUILD_REPS
        return Recommendation(ProgressionAction.HOLD, lastWeight, repTarget, reason, confidenceBase, lastWeight)
    }

    /** Three or more consecutive exposures at the same weight with no rep gains and high effort. */
    private fun isPlateau(history: List<Exposure>, input: ProgressionInput): Boolean {
        if (history.size < 4) return false
        val recent = history.take(4)
        val weights = recent.map { e -> e.sets.mapNotNull { it.weightKg }.maxOrNull() }
        if (weights.any { it == null } || weights.distinct().size != 1) return false
        val bestReps = recent.map { e -> e.sets.sumOf { it.reps } }
        val hard = recent.all { e -> e.sets.mapNotNull { it.difficulty }.let { d -> d.isNotEmpty() && d.average() >= 4.0 } }
        return hard && bestReps.first() <= bestReps.last()
    }

    /**
     * In-session autoregulation: after a confirmed set, suggest the weight for the next set.
     * Returns null when the current weight should be kept.
     */
    fun nextSetAdjustment(
        weightKg: Double?, reps: Int, difficulty: Int?, repMin: Int, repMax: Int, targetRir: Int, incrementKg: Double,
    ): Double? {
        if (weightKg == null || difficulty == null || incrementKg <= 0) return null
        val rir = Difficulty.toRir(difficulty)
        return when {
            difficulty == Difficulty.VERY_EASY && reps >= repMax -> weightKg + incrementKg
            reps >= repMax + 3 && rir >= targetRir -> weightKg + incrementKg
            difficulty == Difficulty.MAX && reps < repMin -> (weightKg - incrementKg).coerceAtLeast(0.0)
            else -> null
        }
    }

    /** Suggested warm-up: ~50% of working weight for 10 easy reps, rounded to the increment. */
    fun warmupWeight(workingKg: Double?, incrementKg: Double): Double? {
        if (workingKg == null || workingKg <= 0) return null
        val step = if (incrementKg > 0) incrementKg else 2.5
        return floor(workingKg * 0.5 / step) * step
    }

    private fun snap(kg: Double, input: ProgressionInput): Double {
        val step = input.weightStepKg ?: return round2(kg.coerceAtLeast(input.minWeightKg))
        if (step <= 0) return round2(kg)
        val snapped = (kg / step).roundToInt() * step
        return round2(snapped.coerceAtLeast(input.minWeightKg))
    }

    private fun round2(v: Double) = (v * 100).roundToInt() / 100.0

    /** Epley estimated one-rep max, used only for trend charts (labelled as estimate). */
    fun estimatedOneRepMax(weightKg: Double, reps: Int, difficulty: Int? = null): Double {
        val rir = difficulty?.let(Difficulty::toRir) ?: 0.0
        val effectiveReps = reps + rir
        return if (effectiveReps <= 1) weightKg else weightKg * (1 + effectiveReps / 30.0)
    }
}
