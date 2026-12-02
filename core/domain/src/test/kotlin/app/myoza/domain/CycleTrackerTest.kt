package app.myoza.domain

import app.myoza.domain.cycle.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CycleTrackerTest {
    private val d = { s: String -> LocalDate.parse(s) }
    private fun ok(e: Edit) = (e as Edit.Ok).data

    private val history = CycleData(periods = listOf(
        Period("2026-08-01", "2026-08-05"), Period("2026-08-30", "2026-09-03"),
        Period("2026-09-28", "2026-10-03"), Period("2026-10-27", "2026-10-31"),
    ))

    @Test fun averagesComeFromOwnCycles() {
        val s = CycleTracker.stats(history)
        assertEquals(listOf(29, 29, 29), s.cycles)
        assertEquals(29, s.avgCycle)
        assertEquals(5, s.avgPeriod)
        assertEquals(true, s.regular)
    }

    @Test fun defaultsUntilEnoughData() {
        val one = CycleData(periods = listOf(Period("2026-11-01")), settings = CycleSettings(typicalCycle = 31, typicalPeriod = 4))
        val s = CycleTracker.stats(one)
        assertEquals(31, s.avgCycle); assertEquals(4, s.avgPeriod); assertNull(s.regular)
    }

    @Test fun statusPhasesAndLateness() {
        val st = CycleTracker.status(history, d("2026-11-10"))!!
        assertEquals(15, st.day)
        assertEquals(Phase.OVULATION, st.phase) // ovulation ≈ day 15 of a 29-day cycle
        assertEquals(d("2026-11-25"), st.nextStart)
        val late = CycleTracker.status(history, d("2026-11-28"))!!
        assertEquals(-3, late.daysUntilNext)
        assertEquals(Phase.LUTEAL, late.phase)
        assertTrue(CycleTracker.status(history, d("2026-10-29"))!!.inPeriod)
    }

    @Test fun accidentalStartCanBeRemovedAndDataIsUnchanged() {
        val today = d("2026-12-02")
        val started = ok(CycleTracker.startPeriod(history, today, today))
        assertTrue(CycleTracker.status(started, today)!!.inPeriod)
        val undone = CycleTracker.deletePeriod(started, today.toString())
        assertEquals(history, undone)
    }

    @Test fun endAndEditPeriods() {
        val today = d("2026-11-27")
        var data = ok(CycleTracker.startPeriod(history, d("2026-11-25"), today))
        data = ok(CycleTracker.endPeriod(data, d("2026-11-27"), today))
        assertEquals("2026-11-27", data.periods.last().end)
        assertEquals(Edit.Rejected(Edit.Reason.END_BEFORE_START), CycleTracker.editPeriod(data, "2026-11-25", d("2026-11-25"), d("2026-11-20"), today))
        assertEquals(Edit.Rejected(Edit.Reason.OVERLAP), CycleTracker.editPeriod(data, "2026-11-25", d("2026-10-30"), d("2026-11-02"), today))
        data = ok(CycleTracker.editPeriod(data, "2026-11-25", d("2026-11-24"), d("2026-11-28").minusDays(1), today))
        assertEquals(Period("2026-11-24", "2026-11-27"), data.periods.last())
    }

    @Test fun rejectsFutureDuplicateAndOverlongEntries() {
        val today = d("2026-11-10")
        assertEquals(Edit.Rejected(Edit.Reason.FUTURE), CycleTracker.startPeriod(history, d("2026-11-11"), today))
        assertEquals(Edit.Rejected(Edit.Reason.OVERLAP), CycleTracker.startPeriod(history, d("2026-10-29"), today))
        assertEquals(Edit.Rejected(Edit.Reason.OVERLAP), CycleTracker.startPeriod(history, d("2026-11-05"), today))
        assertEquals(Edit.Rejected(Edit.Reason.TOO_LONG), CycleTracker.endPeriod(history, d("2026-11-10"), today))
    }

    @Test fun earlierStartOfSamePeriodMovesIt() {
        val today = d("2026-11-27")
        val data = ok(CycleTracker.startPeriod(history, d("2026-11-26"), today))
        val moved = ok(CycleTracker.startPeriod(data, d("2026-11-24"), today))
        assertEquals("2026-11-24", moved.periods.last().start)
        assertEquals(5, moved.periods.size)
    }

    @Test fun forgottenOpenPeriodIsClosedWhenNextStarts() {
        val data = CycleData(periods = listOf(Period("2026-10-01")))
        val next = ok(CycleTracker.startPeriod(data, d("2026-10-30"), d("2026-10-30")))
        assertEquals(Period("2026-10-01", "2026-10-05"), next.periods.first())
    }

    @Test fun calendarKinds() {
        val today = d("2026-11-10")
        assertEquals(DayKind.PERIOD, CycleTracker.dayKind(history, d("2026-10-28"), today))
        assertEquals(DayKind.PREDICTED_PERIOD, CycleTracker.dayKind(history, d("2026-11-25"), today))
        assertEquals(DayKind.OVULATION, CycleTracker.dayKind(history, d("2026-11-10"), today))
        assertEquals(DayKind.NONE, CycleTracker.dayKind(history, d("2026-11-20"), today))
        val noFertile = history.copy(settings = CycleSettings(showFertile = false))
        assertEquals(DayKind.NONE, CycleTracker.dayKind(noFertile, d("2026-11-10"), today))
    }

    @Test fun dayLogsUpsertAndClear() {
        var data = CycleTracker.setDay(history, DayLog("2026-11-01", flow = Flow.LIGHT, symptoms = setOf(Symptom.CRAMPS)))
        assertEquals(Flow.LIGHT, CycleTracker.day(data, d("2026-11-01")).flow)
        data = CycleTracker.setDay(data, DayLog("2026-11-01"))
        assertTrue(data.days.isEmpty())
    }

    @Test fun migratesOldStartList() {
        val m = CycleTracker.fromStarts(listOf(d("2026-11-02"), d("2026-10-01"), d("2026-11-02")))
        assertEquals(listOf(Period("2026-10-01"), Period("2026-11-02")), m.periods)
    }
}
