package app.myoza.domain

import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.programme.BuiltInProgrammes
import app.myoza.domain.session.*
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SessionReducerTest {
    private var now = 1_000_000L
    private val clock = { now }
    private val phone = SessionCommands(Origin.PHONE, clock)
    private val watch = SessionCommands(Origin.WATCH, clock)
    private val log = mutableListOf<SessionEvent>()

    private fun plan(): SessionPlan = SessionPlanner.plan(
        PlannerContext(
            programme = BuiltInProgrammes.upperLowerAesthetic, workoutId = "A", date = "2026-12-07",
            completedSessions = 10, history = { emptyList() }, previous = { null }, machine = { null },
            weightOverrides = mapOf("a1" to 40.0, "a2" to 45.0),
        ), "s1",
    )

    private fun emit(e: SessionEvent): SessionState {
        log += e; phone.observe(e.lamport); watch.observe(e.lamport)
        return SessionReducer.replay(log)!!
    }

    @Test fun fullExerciseFlowAdvancesAndRests() {
        emit(phone.start(plan()))
        var s = SessionReducer.replay(log)!!
        assertThat(s.activeKey).isEqualTo("a1")
        assertThat(s.exercise("a1")!!.targets).hasSize(3)
        repeat(3) {
            val start = phone.startSet("s1", "a1")
            s = emit(start)
            assertThat(s.activeSet!!.plannedWeightKg).isEqualTo(40.0)
            now += 40_000
            s = emit(phone.endSet("s1", start.setId, sensorReps = 10))
            assertThat(s.restEndsAt).isEqualTo(now + 120_000)
            s = emit(phone.confirm("s1", start.setId, 10, 40.0, 3))
            now += 120_000
        }
        assertThat(s.exercise("a1")!!.status).isEqualTo(ExerciseStatus.DONE)
        assertThat(s.activeKey).isEqualTo("a2")
        assertThat(s.totalCompletedWorkingSets).isEqualTo(3)
    }

    @Test fun startOnWatchEndOnPhoneConverges() {
        emit(phone.start(plan()))
        val start = watch.startSet("s1", "a1")
        emit(start)
        now += 30_000
        emit(phone.endSet("s1", start.setId))
        val s = emit(watch.confirm("s1", start.setId, 11, 40.0, 2))
        val shuffled = SessionReducer.replay(log.reversed())!!
        assertThat(shuffled.sets).isEqualTo(s.sets)
        assertThat(s.sets.single().reps).isEqualTo(11)
        assertThat(s.sets.single().durationMs).isEqualTo(30_000)
    }

    @Test fun duplicateEventsAreIgnored() {
        emit(phone.start(plan()))
        val start = phone.startSet("s1", "a1")
        emit(start); emit(start)
        val s = emit(phone.endSet("s1", start.setId))
        assertThat(s.sets).hasSize(1)
        val a = phone.startSet("s1", "a1")
        val b = watch.startSet("s1", "a1")
        val s2 = SessionReducer.replay(log + a + b)!!
        assertThat(s2.sets).hasSize(2)
    }

    @Test fun postponeMovesExerciseToEndAndSkipAdvances() {
        emit(phone.start(plan()))
        var s = emit(phone.postpone("s1", "a1"))
        assertThat(s.activeKey).isEqualTo("a2")
        assertThat(s.upNext.last().key).isEqualTo("a1")
        s = emit(phone.skip("s1", "a2"))
        assertThat(s.activeKey).isEqualTo("a3")
        s = emit(phone.select("s1", "a1"))
        assertThat(s.activeKey).isEqualTo("a1")
        assertThat(s.exercise("a3")!!.status).isEqualTo(ExerciseStatus.PENDING)
    }

    @Test fun pauseFreezesRestTimer() {
        emit(phone.start(plan()))
        val st = phone.startSet("s1", "a1"); emit(st)
        emit(phone.endSet("s1", st.setId))
        now += 20_000
        emit(phone.pause("s1"))
        now += 300_000
        var s = SessionReducer.replay(log)!!
        assertThat(s.restRemainingMs(now)).isEqualTo(100_000)
        s = emit(phone.resume("s1"))
        assertThat(s.restRemainingMs(now)).isEqualTo(100_000)
    }

    @Test fun endingEarlyPreservesSetsAndActiveSet() {
        emit(phone.start(plan()))
        val st = phone.startSet("s1", "a1"); emit(st)
        emit(phone.confirm("s1", st.setId, 9, 40.0, 4))
        val st2 = phone.startSet("s1", "a1"); emit(st2)
        now += 15_000
        val s = emit(phone.end("s1", early = true))
        assertThat(s.sets).hasSize(2)
        assertThat(s.sets[1].endedAt).isEqualTo(now)
        assertThat(s.endedEarly).isTrue()
        val fixed = emit(phone.confirm("s1", st2.setId, 6, 40.0, 5))
        assertThat(fixed.sets[1].reps).isEqualTo(6)
    }

    @Test fun extraSetsBeyondPrescriptionAreKept() {
        emit(phone.start(plan()))
        repeat(4) {
            val st = phone.startSet("s1", "a1"); emit(st)
            emit(phone.confirm("s1", st.setId, 12, 40.0, 2))
            if (it == 2) emit(phone.select("s1", "a1"))
        }
        val s = SessionReducer.replay(log)!!
        assertThat(s.sets.filter { it.key == "a1" }).hasSize(4)
        assertThat(s.sets.last().kind).isEqualTo(SetKind.EXTRA)
    }

    @Test fun weightEditAppliesToRemainingSetsOnly() {
        emit(phone.start(plan()))
        val st = phone.startSet("s1", "a1"); emit(st)
        emit(phone.confirm("s1", st.setId, 10, 40.0, 3))
        val s = emit(watch.weight("s1", "a1", 42.5))
        assertThat(s.exercise("a1")!!.targets.map { it.weightKg }).containsExactly(40.0, 42.5, 42.5).inOrder()
        assertThat(s.nextWeight("a1")).isEqualTo(42.5)
    }

    @Test fun substitutionKeepsCompletedSets() {
        emit(phone.start(plan()))
        val st = phone.startSet("s1", "a2"); emit(st)
        emit(phone.confirm("s1", st.setId, 10, 45.0, 3))
        val s = emit(phone.substitute("s1", "a2", "assisted_pull_up", null, 5.0))
        assertThat(s.exercise("a2")!!.exerciseId).isEqualTo("assisted_pull_up")
        assertThat(s.sets.single().exerciseId).isEqualTo("lat_pulldown")
        assertThat(ExerciseCatalog.contains("assisted_pull_up")).isTrue()
    }

    @Test fun eventsSerializeRoundTrip() {
        val e = phone.start(plan())
        val json = MyozaWireJson.encodeToString(SessionEvent.serializer(), e)
        assertThat(MyozaWireJson.decodeFromString(SessionEvent.serializer(), json)).isEqualTo(e)
    }
}
