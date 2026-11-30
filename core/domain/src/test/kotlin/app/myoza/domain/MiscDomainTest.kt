package app.myoza.domain

import app.myoza.domain.model.*
import app.myoza.domain.programme.*
import app.myoza.domain.readiness.*
import app.myoza.domain.sensors.RepCounter
import app.myoza.domain.session.*
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class MiscDomainTest {
    @Test fun builtInProgrammesValidate() {
        BuiltInProgrammes.all.forEach { p ->
            assertThat(ProgrammeValidator.validate(p).errors).isEmpty()
        }
        assertThat(BuiltInProgrammes.upperLowerAesthetic.workout("A")!!.workingSets).isEqualTo(19)
        assertThat(BuiltInProgrammes.upperLowerAesthetic.workout("B")!!.workingSets).isEqualTo(18)
    }

    @Test fun strictRestDayConstraintRejectsWednesday() {
        val base = BuiltInProgrammes.upperLowerAesthetic
        val p = base.copy(schedule = base.schedule + (3 to "A"))
        val r = ProgrammeValidator.validate(p, listOf(Constraint(ConstraintKind.REST_DAY, "3", strict = true)))
        assertThat(r.ok).isFalse()
        assertThat(r.errors.map { it.code }).contains("constraint_rest_day")
    }

    @Test fun unknownExerciseIsRejected() {
        val base = BuiltInProgrammes.upperLowerAesthetic
        val proposal = ProgrammeChangeProposal("x", "y", listOf(ProgrammeOp.ReplaceExercise("A", "a1", "not_real")))
        val changed = ProgrammeChanges.apply(base, proposal, 1)
        assertThat(changed.version).isEqualTo(base.version + 1)
        assertThat(ProgrammeValidator.validate(changed).ok).isFalse()
    }

    @Test fun adaptationCapsSetsAndRaisesRir() {
        val p = BuiltInProgrammes.upperLowerAesthetic
        val plan = SessionPlanner.plan(PlannerContext(p, "A", "2026-12-07", 0, { emptyList() }, { null }, { null }), "x")
        assertThat(plan.exercises.all { it.sets.size <= 2 }).isTrue()
        assertThat(plan.exercises.first().targetRir).isEqualTo(3)
        assertThat(plan.exercises.first().sets.first().weightKg).isNull()
        assertThat(plan.adaptationSession).isEqualTo(1)
        val later = SessionPlanner.plan(PlannerContext(p, "A", "2026-12-07", 8, { emptyList() }, { null }, { null }), "x")
        assertThat(later.exercises.first().sets).hasSize(3)
        assertThat(later.adaptationSession).isNull()
    }

    @Test fun repCounterCountsSyntheticReps() {
        val rnd = Random(4)
        listOf(8, 12, 15).forEach { target ->
            val c = RepCounter()
            val hz = 50.0
            val repSec = 2.8
            repeat(100) { c.add(rnd.nextDouble(-0.05, 0.05), 9.81, rnd.nextDouble(-0.05, 0.05)) }
            val n = (target * repSec * hz).toInt()
            for (i in 0 until n) {
                val t = i / hz
                val a = 2.2 * sin(2 * PI * t / repSec)
                c.add(0.6 * a + rnd.nextDouble(-0.2, 0.2), 9.81 + 0.8 * a, rnd.nextDouble(-0.2, 0.2))
            }
            repeat(100) { c.add(0.0, 9.81, 0.0) }
            assertThat(c.reps).isIn((target - 1)..(target + 1))
        }
    }

    @Test fun repCounterIgnoresStillness() {
        val c = RepCounter()
        val rnd = Random(1)
        repeat(2000) { c.add(rnd.nextDouble(-0.08, 0.08), 9.81 + rnd.nextDouble(-0.08, 0.08), 0.0) }
        assertThat(c.reps).isAtMost(1)
    }

    @Test fun readinessUsesAvailableSignalsOnly() {
        assertThat(ReadinessModel.estimate(ReadinessInputs()).coverage).isEqualTo(0.0)
        val bad = ReadinessModel.estimate(ReadinessInputs(sleepHours = 4.5, hrvMs = 30.0, hrvBaselineMs = 55.0, restingHr = 66.0, restingHrBaseline = 56.0))
        val good = ReadinessModel.estimate(ReadinessInputs(sleepHours = 8.2, hrvMs = 60.0, hrvBaselineMs = 55.0, restingHr = 55.0, restingHrBaseline = 56.0))
        assertThat(bad.score).isLessThan(good.score)
        assertThat(bad.band).isAnyOf(ReadinessEstimate.Band.LOW, ReadinessEstimate.Band.MODERATE)
    }

    @Test fun kartingCalculator() {
        val r = KartingConfig(targetTotalKg = 85.0, equipmentKg = 3.5).evaluate(80.0)
        assertThat(r.totalKg).isEqualTo(83.5)
        assertThat(r.withinTarget).isTrue()
    }

    @Test fun programmeJsonRoundTrip() {
        val json = MyozaPrettyJson.encodeToString(ProgrammeDefinition.serializer(), BuiltInProgrammes.upperLowerAesthetic)
        assertThat(json).contains("schema")
        val back = MyozaJson.decodeFromString(ProgrammeDefinition.serializer(), json)
        assertThat(back).isEqualTo(BuiltInProgrammes.upperLowerAesthetic)
    }
}
