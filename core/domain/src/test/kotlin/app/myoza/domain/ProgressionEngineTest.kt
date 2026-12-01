package app.myoza.domain

import app.myoza.domain.progression.*
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProgressionEngineTest {
    private fun exp(vararg sets: Triple<Double?, Int, Int?>, machine: String? = null) =
        Exposure(0, machine, sets.map { ExposureSet(it.first, it.second, it.third) })

    private fun input(vararg history: Exposure, adaptation: Boolean = false, step: Double? = null) =
        ProgressionInput(8, 12, 2, 2.5, history.toList(), inAdaptation = adaptation, weightStepKg = step)

    @Test fun noHistoryNeverInventsWeight() {
        val r = ProgressionEngine.recommend(input())
        assertThat(r.action).isEqualTo(ProgressionAction.CALIBRATE)
        assertThat(r.weightKg).isNull()
    }

    @Test fun loadedExerciseWithoutLoggedWeightNeverTargetsRepsAboveRange() {
        val r = ProgressionEngine.recommend(input(exp(Triple(null, 12, 3), Triple(null, 12, 3))))
        assertThat(r.action).isEqualTo(ProgressionAction.CALIBRATE)
        assertThat(r.repTarget).isAtMost(12)
    }

    @Test fun bodyweightExerciseProgressesRepsBeyondRange() {
        val r = ProgressionEngine.recommend(ProgressionInput(8, 12, 2, 2.5, listOf(exp(Triple(null, 12, 3))), bodyweight = true))
        assertThat(r.action).isEqualTo(ProgressionAction.HOLD)
        assertThat(r.repTarget).isEqualTo(13)
    }

    @Test fun topOfRangeAtIdealEffortIncreases() {
        val r = ProgressionEngine.recommend(input(exp(Triple(40.0, 12, 3), Triple(40.0, 12, 3), Triple(40.0, 12, 3))))
        assertThat(r.action).isEqualTo(ProgressionAction.INCREASE)
        assertThat(r.weightKg).isEqualTo(42.5)
    }

    @Test fun topOfRangeButMaximalEffortHolds() {
        val r = ProgressionEngine.recommend(input(exp(Triple(40.0, 12, 5), Triple(40.0, 12, 5))))
        assertThat(r.action).isEqualTo(ProgressionAction.HOLD)
    }

    @Test fun inRangeBuildsReps() {
        val r = ProgressionEngine.recommend(input(exp(Triple(40.0, 10, 3), Triple(40.0, 9, 4))))
        assertThat(r.action).isEqualTo(ProgressionAction.HOLD)
        assertThat(r.weightKg).isEqualTo(40.0)
        assertThat(r.repTarget).isEqualTo(10)
    }

    @Test fun failureBelowRangeDecreases() {
        val r = ProgressionEngine.recommend(input(exp(Triple(40.0, 6, 5), Triple(40.0, 5, 5))))
        assertThat(r.action).isEqualTo(ProgressionAction.DECREASE)
        assertThat(r.weightKg).isEqualTo(37.5)
    }

    @Test fun farTooEasyJumpsTwoSteps() {
        val r = ProgressionEngine.recommend(input(exp(Triple(40.0, 15, 1), Triple(40.0, 15, 1))))
        assertThat(r.weightKg).isEqualTo(45.0)
        assertThat(r.reason).isEqualTo(ReasonCode.FAR_TOO_EASY)
    }

    @Test fun adaptationRequiresMoreReserveBeforeIncrease() {
        val r = ProgressionEngine.recommend(input(exp(Triple(40.0, 12, 4), Triple(40.0, 12, 4)), adaptation = true))
        assertThat(r.action).isEqualTo(ProgressionAction.HOLD)
    }

    @Test fun discomfortTriggersTechniqueFocus() {
        val e = Exposure(0, null, listOf(ExposureSet(40.0, 10, 3, discomfort = true)))
        assertThat(ProgressionEngine.recommend(input(e)).action).isEqualTo(ProgressionAction.TECHNIQUE)
    }

    @Test fun snapsToMachineStep() {
        val r = ProgressionEngine.recommend(input(exp(Triple(41.0, 12, 3), Triple(41.0, 12, 3)), step = 5.0))
        assertThat(r.weightKg).isEqualTo(45.0)
    }

    @Test fun differentMachineHistoryIsOnlyAHint() {
        val r = ProgressionEngine.recommend(ProgressionInput(8, 12, 2, 2.5, listOf(exp(Triple(40.0, 12, 3), machine = "m1")), machineId = "m2"))
        assertThat(r.reason).isEqualTo(ReasonCode.DIFFERENT_MACHINE)
    }

    @Test fun intraSessionAdjustment() {
        assertThat(ProgressionEngine.nextSetAdjustment(40.0, 12, 1, 8, 12, 2, 2.5)).isEqualTo(42.5)
        assertThat(ProgressionEngine.nextSetAdjustment(40.0, 10, 3, 8, 12, 2, 2.5)).isNull()
        assertThat(ProgressionEngine.nextSetAdjustment(40.0, 5, 5, 8, 12, 2, 2.5)).isEqualTo(37.5)
    }
}
