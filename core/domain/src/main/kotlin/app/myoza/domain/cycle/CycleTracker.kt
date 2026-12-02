package app.myoza.domain.cycle

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * Menstrual cycle tracking: logged periods (start + optional end), optional per-day logs (flow, symptoms, energy, note)
 * and simple calendar-based estimates. Everything here is deterministic and local; estimates are averages of the
 * user's own recent cycles, not medical predictions and never contraception.
 */

@Serializable enum class Flow { SPOTTING, LIGHT, MEDIUM, HEAVY }

@Serializable enum class Symptom {
    CRAMPS, HEADACHE, BLOATING, BREAST_TENDERNESS, BACK_PAIN, ACNE, FATIGUE, CRAVINGS,
    MOOD_SWINGS, ANXIETY, IRRITABILITY, POOR_SLEEP, NAUSEA, DIGESTION,
}

/** A logged period. Dates are ISO (yyyy-mm-dd); [end] is inclusive and null while the period is ongoing. */
@Serializable data class Period(
    val start: String,
    val end: String? = null,
    /** Where it came from: null = logged in Myoza, [SOURCE_HEALTH_CONNECT] = imported. */
    val source: String? = null,
) {
    val startDate: LocalDate get() = LocalDate.parse(start)
    val endDate: LocalDate? get() = end?.let(LocalDate::parse)
}

@Serializable data class DayLog(
    val date: String,
    val flow: Flow? = null,
    val symptoms: Set<Symptom> = emptySet(),
    /** 1 (very low) … 5 (very high). */
    val energy: Int? = null,
    val note: String = "",
) {
    val isEmpty: Boolean get() = flow == null && symptoms.isEmpty() && energy == null && note.isBlank()
}

@Serializable data class CycleSettings(
    /** Used until two cycles have been logged. */
    val typicalCycle: Int = 28,
    val typicalPeriod: Int = 5,
    val showFertile: Boolean = true,
    /** Days before the expected start to send a reminder; 0 = off. */
    val reminderDays: Int = 2,
    /** The coach may see the current phase (never the raw log). */
    val coachSees: Boolean = true,
    val phaseTips: Boolean = true,
)

@Serializable data class CycleData(
    val periods: List<Period> = emptyList(),
    val days: List<DayLog> = emptyList(),
    val settings: CycleSettings = CycleSettings(),
    /** Expected start date a reminder was already sent for. */
    val remindedFor: String? = null,
    /** Start dates of imported periods the user removed or moved: never imported again. */
    val ignoredImports: Set<String> = emptySet(),
    /** Last successful Health Connect import (epoch ms). */
    val lastImportAt: Long? = null,
)

const val SOURCE_HEALTH_CONNECT = "health_connect"

enum class Phase { MENSTRUAL, FOLLICULAR, OVULATION, LUTEAL }

enum class DayKind { PERIOD, PREDICTED_PERIOD, OVULATION, FERTILE, NONE }

data class CycleStatus(
    /** 1-based day of the current cycle. */
    val day: Int,
    val avgCycle: Int,
    val avgPeriod: Int,
    val phase: Phase,
    val inPeriod: Boolean,
    /** Day of the current period (1-based) when [inPeriod]. */
    val periodDay: Int?,
    val nextStart: LocalDate,
    /** Days until [nextStart]; negative when late. */
    val daysUntilNext: Int,
    /** An ongoing period that has run long enough that the user probably forgot to log its end. */
    val askEnd: Boolean,
)

data class CycleStats(
    val cycles: List<Int>,
    val periodLengths: List<Int>,
    val avgCycle: Int,
    val avgPeriod: Int,
    /** Shortest-to-longest spread of recent cycles; null until two cycles exist. */
    val variation: Int?,
) {
    /** Common clinical rule of thumb: cycles varying by 7 days or less are considered regular. */
    val regular: Boolean? get() = variation?.let { it <= 7 }
}

sealed interface Edit {
    data class Ok(val data: CycleData) : Edit
    data class Rejected(val reason: Reason) : Edit
    enum class Reason { FUTURE, OVERLAP, TOO_LONG, END_BEFORE_START, NOT_FOUND }
}

object CycleTracker {
    const val MAX_PERIOD_DAYS = 14
    /** An ongoing period stops counting as "in progress" after this many days (the end was probably not logged). */
    const val OPEN_PERIOD_CAP = 10
    private val PLAUSIBLE_CYCLE = 15..60

    private fun days(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()
    private fun sorted(p: List<Period>) = p.sortedBy { it.start }

    /** Upgrade from the earlier format (a plain list of start dates). */
    fun fromStarts(starts: List<LocalDate>): CycleData = CycleData(periods = starts.distinct().sorted().map { Period(it.toString()) })

    // ------------------------------------------------------------------ editing

    /** Logs a period starting on [date]. A start a few days before an existing period moves that period's start. */
    fun startPeriod(data: CycleData, date: LocalDate, today: LocalDate): Edit {
        if (date.isAfter(today)) return Edit.Rejected(Edit.Reason.FUTURE)
        val ps = sorted(data.periods)
        if (ps.any { covers(it, date, today, data) }) return Edit.Rejected(Edit.Reason.OVERLAP)
        // Earlier start of the same period (logged late): pull the start back.
        ps.firstOrNull { days(date, it.startDate) in 1..7 }?.let { p ->
            return Edit.Ok(data.copy(periods = sorted(ps - p + p.copy(start = date.toString()))))
        }
        // A new start too close to a previous one is almost certainly a mistake.
        if (ps.any { kotlin.math.abs(days(it.startDate, date)) < 10 }) return Edit.Rejected(Edit.Reason.OVERLAP)
        // Close a forgotten open period before starting the next one.
        val closed = ps.map { p ->
            if (p.end == null && p.startDate.isBefore(date)) p.copy(end = minOf(p.startDate.plusDays(stats(data).avgPeriod - 1L), date.minusDays(1)).toString()) else p
        }
        return Edit.Ok(data.copy(periods = sorted(closed + Period(date.toString()))))
    }

    /** Marks [date] as the last day of the most recent period that started on or before it. */
    fun endPeriod(data: CycleData, date: LocalDate, today: LocalDate): Edit {
        if (date.isAfter(today)) return Edit.Rejected(Edit.Reason.FUTURE)
        val p = sorted(data.periods).lastOrNull { !it.startDate.isAfter(date) } ?: return Edit.Rejected(Edit.Reason.NOT_FOUND)
        val len = days(p.startDate, date) + 1
        if (len > MAX_PERIOD_DAYS) return Edit.Rejected(Edit.Reason.TOO_LONG)
        return Edit.Ok(data.copy(periods = sorted(data.periods - p + p.copy(end = date.toString()))))
    }

    /** Replaces the period that started on [oldStart] with new dates (end null = still ongoing). */
    fun editPeriod(data: CycleData, oldStart: String, start: LocalDate, end: LocalDate?, today: LocalDate): Edit {
        val p = data.periods.firstOrNull { it.start == oldStart } ?: return Edit.Rejected(Edit.Reason.NOT_FOUND)
        if (start.isAfter(today) || end?.isAfter(today) == true) return Edit.Rejected(Edit.Reason.FUTURE)
        if (end != null && end.isBefore(start)) return Edit.Rejected(Edit.Reason.END_BEFORE_START)
        if (end != null && days(start, end) + 1 > MAX_PERIOD_DAYS) return Edit.Rejected(Edit.Reason.TOO_LONG)
        val others = data.periods - p
        val newEnd = end ?: start.plusDays(OPEN_PERIOD_CAP - 1L)
        if (others.any { o -> !o.startDate.isAfter(newEnd) && !(o.endDate ?: o.startDate.plusDays(OPEN_PERIOD_CAP - 1L)).isBefore(start) })
            return Edit.Rejected(Edit.Reason.OVERLAP)
        val ignored = if (p.source != null && p.start != start.toString()) data.ignoredImports + p.start else data.ignoredImports
        return Edit.Ok(data.copy(periods = sorted(others + Period(start.toString(), end?.toString(), p.source)), ignoredImports = ignored))
    }

    fun deletePeriod(data: CycleData, start: String): CycleData {
        val p = data.periods.firstOrNull { it.start == start } ?: return data
        return data.copy(periods = data.periods - p, ignoredImports = if (p.source != null) data.ignoredImports + start else data.ignoredImports)
    }

    fun setDay(data: CycleData, log: DayLog): CycleData {
        val rest = data.days.filterNot { it.date == log.date }
        return data.copy(days = (if (log.isEmpty) rest else rest + log).sortedBy { it.date })
    }

    fun day(data: CycleData, date: LocalDate): DayLog = data.days.firstOrNull { it.date == date.toString() } ?: DayLog(date.toString())

    // ------------------------------------------------------------------ statistics and estimates

    /** Effective last day of a period: logged end, else the average length (capped) while it is open. */
    fun effectiveEnd(p: Period, avgPeriod: Int): LocalDate = p.endDate ?: p.startDate.plusDays((avgPeriod.coerceAtLeast(1) - 1).toLong())

    /**
     * Last day a logged period occupies: its logged end; for the newest open period, today while it is plausibly still
     * running (up to [OPEN_PERIOD_CAP] days), else the average length.
     */
    private fun loggedEnd(p: Period, isLast: Boolean, today: LocalDate, avgPeriod: Int): LocalDate = p.endDate ?: when {
        isLast && days(p.startDate, today) + 1 in 1..OPEN_PERIOD_CAP -> today
        else -> effectiveEnd(p, avgPeriod)
    }

    private fun covers(p: Period, date: LocalDate, today: LocalDate, data: CycleData): Boolean {
        val ps = sorted(data.periods)
        val end = loggedEnd(p, p == ps.last(), today, stats(data).avgPeriod)
        return !date.isBefore(p.startDate) && !date.isAfter(end)
    }

    fun stats(data: CycleData): CycleStats {
        val ps = sorted(data.periods)
        val cycles = ps.zipWithNext { a, b -> days(a.startDate, b.startDate) }.filter { it in PLAUSIBLE_CYCLE }.takeLast(6)
        val lens = ps.mapNotNull { p -> p.endDate?.let { days(p.startDate, it) + 1 } }.filter { it in 1..MAX_PERIOD_DAYS }.takeLast(6)
        val avgCycle = if (cycles.isEmpty()) data.settings.typicalCycle else Math.round(cycles.average()).toInt()
        val avgPeriod = if (lens.isEmpty()) data.settings.typicalPeriod else Math.round(lens.average()).toInt()
        return CycleStats(cycles, lens, avgCycle, avgPeriod, if (cycles.size >= 2) cycles.max() - cycles.min() else null)
    }

    fun status(data: CycleData, today: LocalDate): CycleStatus? {
        val last = sorted(data.periods).lastOrNull { !it.startDate.isAfter(today) } ?: return null
        val st = stats(data)
        val day = days(last.startDate, today) + 1
        val inPeriod = if (last.end != null) !today.isAfter(last.endDate) else day <= OPEN_PERIOD_CAP
        val next = last.startDate.plusDays(st.avgCycle.toLong())
        val ovulation = st.avgCycle - 14
        val phase = when {
            inPeriod -> Phase.MENSTRUAL
            day < ovulation - 1 -> Phase.FOLLICULAR
            day <= ovulation + 1 -> Phase.OVULATION
            else -> Phase.LUTEAL
        }
        return CycleStatus(
            day = day, avgCycle = st.avgCycle, avgPeriod = st.avgPeriod, phase = phase, inPeriod = inPeriod,
            periodDay = if (inPeriod) day else null, nextStart = next, daysUntilNext = days(today, next),
            askEnd = last.end == null && day > st.avgPeriod + 2,
        )
    }

    /** What a calendar cell shows. Logged periods win over estimates; estimates are only drawn from today on. */
    fun dayKind(data: CycleData, date: LocalDate, today: LocalDate): DayKind {
        val ps = sorted(data.periods)
        if (ps.isEmpty()) return DayKind.NONE
        val st = stats(data)
        if (ps.any { p -> !date.isBefore(p.startDate) && !date.isAfter(loggedEnd(p, p == ps.last(), today, st.avgPeriod)) }) return DayKind.PERIOD
        if (date.isBefore(today)) return DayKind.NONE
        val last = ps.lastOrNull { !it.startDate.isAfter(today) } ?: return DayKind.NONE
        // Rest of a period that is still running.
        if (last.end == null && days(last.startDate, today) + 1 <= OPEN_PERIOD_CAP && date.isAfter(today) && !date.isAfter(effectiveEnd(last, st.avgPeriod)))
            return DayKind.PREDICTED_PERIOD
        // Estimated next starts; a late period is expected "from today".
        val first = last.startDate.plusDays(st.avgCycle.toLong()).let { if (it.isBefore(today)) today else it }
        val starts = listOf(last.startDate) + (0 until 12).map { first.plusDays(it.toLong() * st.avgCycle) }
        for ((i, s) in starts.withIndex()) {
            if (s.isAfter(date)) break
            if (i > 0 && !date.isAfter(s.plusDays(st.avgPeriod - 1L))) return DayKind.PREDICTED_PERIOD
        }
        if (data.settings.showFertile) for (s in starts) {
            val ov = s.plusDays(st.avgCycle - 15L) // day (avgCycle - 14), matching status()
            if (date == ov) return DayKind.OVULATION
            if (!date.isBefore(ov.minusDays(5)) && !date.isAfter(ov.plusDays(1))) return DayKind.FERTILE
        }
        return DayKind.NONE
    }

    // ------------------------------------------------------------------ import (Health Connect)

    /** Groups days with flow into periods (a gap of one day without flow still counts as the same period). */
    fun periodsFromFlowDays(days: Collection<LocalDate>): List<Pair<LocalDate, LocalDate>> {
        val out = mutableListOf<Pair<LocalDate, LocalDate>>()
        for (d in days.sorted().distinct()) {
            val last = out.lastOrNull()
            if (last != null && days(last.second, d) <= 2) out[out.lastIndex] = last.first to d else out += d to d
        }
        return out.filter { days(it.first, it.second) + 1 <= MAX_PERIOD_DAYS }
    }

    data class ImportResult(val data: CycleData, val periodsAdded: Int, val daysAdded: Int)

    /**
     * Merges imported periods and flow days into [data]. The user's own entries always win: overlapping imports are
     * skipped, existing flow is never overwritten, and imports the user removed stay removed. Idempotent.
     */
    fun mergeImport(data: CycleData, periods: List<Pair<LocalDate, LocalDate?>>, flowDays: Map<LocalDate, Flow?>, today: LocalDate): ImportResult {
        val fromFlow = periodsFromFlowDays(flowDays.keys.filter { !it.isAfter(today) })
            .filter { (s, e) -> periods.none { (ps, pe) -> !s.isAfter(pe ?: ps.plusDays(OPEN_PERIOD_CAP - 1L)) && !(e).isBefore(ps) } }
        var current = data
        var added = 0
        for ((s, rawEnd) in (periods + fromFlow).sortedBy { it.first }) {
            if (s.isAfter(today) || s.toString() in current.ignoredImports) continue
            val e = rawEnd?.let { minOf(it, s.plusDays(MAX_PERIOD_DAYS - 1L), today) }
            val ps = sorted(current.periods)
            val same = ps.firstOrNull { it.start == s.toString() }
            if (same != null) {
                if (same.end == null && e != null) current = current.copy(periods = sorted(ps - same + same.copy(end = e.toString())))
                continue
            }
            val avg = stats(current).avgPeriod
            val newEnd = e ?: s.plusDays(OPEN_PERIOD_CAP - 1L)
            val overlaps = ps.any { o -> !o.startDate.isAfter(newEnd) && !(o.endDate ?: effectiveEnd(o, avg)).isBefore(s) }
            // Starts closer than 10 days to a logged one are almost certainly the same period, recorded differently.
            if (overlaps || ps.any { kotlin.math.abs(days(it.startDate, s)) < 10 }) continue
            current = current.copy(periods = sorted(ps + Period(s.toString(), e?.toString(), SOURCE_HEALTH_CONNECT)))
            added++
        }
        var daysAdded = 0
        for ((d, f) in flowDays.entries.sortedBy { it.key }) {
            if (f == null || d.isAfter(today)) continue
            val log = day(current, d)
            if (log.flow == null) { current = setDay(current, log.copy(flow = f)); daysAdded++ }
        }
        return ImportResult(current, added, daysAdded)
    }

    /** Symptoms logged most often in recent cycles (for insights). */
    fun commonSymptoms(data: CycleData, limit: Int = 3): List<Pair<Symptom, Int>> =
        data.days.flatMap { it.symptoms }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(limit).map { it.key to it.value }
}
