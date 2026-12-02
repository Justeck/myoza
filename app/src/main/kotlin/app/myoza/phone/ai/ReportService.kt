package app.myoza.phone.ai

import app.myoza.domain.compat.decodeLenient
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.myoza.data.db.ReportEntity
import app.myoza.domain.MyozaJson
import app.myoza.domain.model.CoachAutonomy
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.region
import app.myoza.domain.programme.ProgrammeChangeProposal
import app.myoza.domain.programme.ProgrammeChanges
import app.myoza.domain.programme.ProgrammeValidator
import app.myoza.domain.session.SetKind
import app.myoza.domain.summary.WorkoutSummarizer
import app.myoza.domain.summary.WorkoutSummary
import app.myoza.phone.AppContainer
import app.myoza.phone.MainActivity
import app.myoza.phone.Notifications
import app.myoza.phone.R
import app.myoza.phone.i18n.ExerciseTexts
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Serializable
data class WeeklySummary(
    val weekStart: String,
    val type: String,
    val plannedSessions: Int,
    val completedSessions: Int,
    val workingSets: Int,
    val volumeKg: Double,
    val setsByRegion: Map<String, Int>,
    val avgDifficulty: Double?,
    val personalRecords: List<String>,
    val cardioMinutes: Double,
    val weightStartKg: Double?,
    val weightEndKg: Double?,
    val avgSleepHours: Double?,
    val avgRestingHr: Double?,
    val avgHrv: Double?,
    val previousWeekSets: Int?,
    val previousWeekVolumeKg: Double?,
)

@Serializable
data class StoredProposal(val proposal: ProgrammeChangeProposal, val reportId: String, val createdAt: Long, val status: String = "PENDING")

/**
 * Produces the three automatic analyses: after every workout, Friday (pre-rest weekly) and
 * Monday (post-rest weekly). A deterministic local summary is always created immediately; the
 * AI layer enriches it asynchronously and is retried when connectivity returns.
 */
class ReportService(private val c: AppContainer) {
    private val lock = Mutex()

    private suspend fun lang(): String {
        val s = c.settings.current()
        return ExerciseTexts.normalize(if (s.uiLanguage == "system") java.util.Locale.getDefault().toLanguageTag() else s.uiLanguage)
    }

    suspend fun onSessionCompleted(sessionId: String) = lock.withLock {
        val state = c.sessions.state(sessionId) ?: return@withLock
        if (state.discarded || state.endedAt == null) return@withLock
        if (c.sessions.session(sessionId)?.summaryJson != null && c.reports.find(TYPE_WORKOUT, sessionId) != null) return@withLock
        val programme = c.programmes.current()
        val tpl = programme?.workout(state.plan.workoutId)
        val first = c.sessions.completed().none { it.sessionId != sessionId }
        val hist = state.exercises.map { it.exerciseId }.distinct().associateWith { c.sessions.exposures(it, excludeSessionId = sessionId) }
        val summary = WorkoutSummarizer.summarize(
            state,
            history = { id -> hist[id] ?: emptyList() },
            increment = { key -> state.exercise(key)?.incrementKg ?: 2.5 },
            repRange = { key -> tpl?.exercises?.firstOrNull { it.key == key }?.let { it.repMin to it.repMax } ?: state.exercise(key)?.targets?.firstOrNull()?.let { it.repMin to it.repMax } ?: (8 to 12) },
            isFirstSession = first,
        )
        val json = MyozaJson.encodeToString(WorkoutSummary.serializer(), summary)
        c.sessions.saveSummary(sessionId, json)
        val report = c.reports.upsertLocal(TYPE_WORKOUT, sessionId, lang(), json)
        if (!c.settings.current().aiReports || !c.ai.available()) c.reports.save(report.copy(aiStatus = "SKIPPED"))
        notify(R.string.notif_report_ready_title, R.string.notif_report_ready_body, report.id)
        c.scope.launch { generateWorkoutAi(report.id) }
        // End of the training week → Friday (pre-rest) report.
        val date = LocalDate.parse(state.plan.date)
        val remainingThisWeek = programme?.trainingDays?.any { it > date.dayOfWeek.value } ?: false
        if (!remainingThisWeek) c.scope.launch { weekly(TYPE_FRIDAY, date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    }

    suspend fun generateWorkoutAi(reportId: String) {
        val r = c.reports.byId(reportId) ?: return
        if (r.aiStatus == "DONE") return
        if (!c.settings.current().aiReports || !c.ai.available()) { c.reports.save(r.copy(aiStatus = "SKIPPED")); return }
        val language = lang()
        val user = buildString {
            appendLine(CoachContext.athlete(c)); appendLine(CoachContext.programme(c)); appendLine(CoachContext.recentSessions(c, 6)); appendLine(CoachContext.health(c, 3))
            appendLine("TODAY'S WORKOUT SUMMARY (computed locally, authoritative):"); appendLine(r.localJson)
            appendLine("Write the post-workout report for the ride home: concise summary, most important takeaway, concrete adjustments. Use exercise names in ${CoachContext.languageName(language)}, not ids.")
        }
        val out = c.ai.run(AiTask.WORKOUT_REPORT, CoachContext.system(c, "You write short post-workout reports.", language), listOf(AiMessage("user", user)), AiSchemas.workoutReport, WorkoutAiReport.serializer(), "workout_report")
        save(r, out, WorkoutAiReport.serializer()) { it.memoryUpdates }
    }

    /** Weekly report: FRIDAY = review before the rest days, MONDAY = recovery check before the new week. */
    suspend fun weekly(type: String, weekStart: LocalDate): ReportEntity? {
        val refId = weekStart.toString()
        val local = weeklyLocal(type, weekStart)
        val existing = c.reports.find(type, refId)
        val r = c.reports.upsertLocal(type, refId, lang(), MyozaJson.encodeToString(WeeklySummary.serializer(), local))
        if (existing == null) notify(if (type == TYPE_FRIDAY) R.string.notif_weekly_friday else R.string.notif_weekly_monday, R.string.notif_weekly_body, r.id)
        generateWeeklyAi(r.id)
        return c.reports.byId(r.id)
    }

    /** Call on app start / morning worker. Creates Monday's report on the first training day of a week. */
    suspend fun ensureMondayReport(today: LocalDate = LocalDate.now()) {
        val p = c.programmes.current() ?: return
        val first = p.trainingDays.minOrNull() ?: return
        if (today.dayOfWeek.value != first) return
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (c.reports.find(TYPE_MONDAY, weekStart.toString()) != null) return
        if (c.sessions.completed().isEmpty()) return
        weekly(TYPE_MONDAY, weekStart)
    }

    private suspend fun weeklyLocal(type: String, weekStart: LocalDate): WeeklySummary {
        val reviewStart = if (type == TYPE_MONDAY) weekStart.minusWeeks(1) else weekStart
        val end = reviewStart.plusDays(6)
        val sessions = c.sessions.completedBetween(reviewStart, end)
        val prev = c.sessions.completedBetween(reviewStart.minusWeeks(1), reviewStart.minusDays(1))
        val sets = sessions.flatMap { c.sessions.setsForSession(it.sessionId) }.filter { it.kind != SetKind.WARMUP.name }
        val byRegion = sets.groupBy { ExerciseCatalog[it.exerciseId]?.primary?.firstOrNull()?.region()?.name ?: "OTHER" }.mapValues { it.value.size }
        val prs = sessions.mapNotNull { s -> s.summaryJson?.let { runCatching { MyozaJson.decodeLenient(WorkoutSummary.serializer(), it) }.getOrNull() } }.flatMap { it.personalRecords }.distinct()
        val weights = c.body.allMeasurements().filter { it.kind == "WEIGHT" }.sortedBy { it.takenAt }
        val zone = java.time.ZoneId.systemDefault()
        fun dayOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val inWeek = weights.filter { dayOf(it.takenAt) in reviewStart..end }
        val healthFrom = if (type == TYPE_MONDAY) weekStart.minusDays(3).toEpochDay() else reviewStart.toEpochDay()
        val healthTo = if (type == TYPE_MONDAY) weekStart.toEpochDay() else end.toEpochDay()
        suspend fun avg(t: String) = c.health.range(t, healthFrom, healthTo).map { it.value }.takeIf { it.isNotEmpty() }?.average()
        val planned = c.programmes.current()?.schedule?.size ?: 0
        return WeeklySummary(
            weekStart = reviewStart.toString(), type = type, plannedSessions = planned, completedSessions = sessions.size,
            workingSets = sets.size, volumeKg = sets.sumOf { (it.weightKg ?: 0.0) * it.reps }, setsByRegion = byRegion,
            avgDifficulty = sets.mapNotNull { it.difficulty }.takeIf { it.isNotEmpty() }?.average(), personalRecords = prs,
            cardioMinutes = sessions.sumOf { it.cardioMin ?: 0.0 }, weightStartKg = inWeek.firstOrNull()?.value, weightEndKg = inWeek.lastOrNull()?.value,
            avgSleepHours = avg(app.myoza.data.repo.HealthRepository.SLEEP_HOURS), avgRestingHr = avg(app.myoza.data.repo.HealthRepository.RESTING_HR), avgHrv = avg(app.myoza.data.repo.HealthRepository.HRV_MS),
            previousWeekSets = prev.sumOf { it.completedSets }.takeIf { prev.isNotEmpty() }, previousWeekVolumeKg = prev.sumOf { it.volumeKg }.takeIf { prev.isNotEmpty() },
        )
    }

    suspend fun generateWeeklyAi(reportId: String) {
        val r = c.reports.byId(reportId) ?: return
        if (r.aiStatus == "DONE") return
        if (!c.settings.current().aiReports || !c.ai.available()) { c.reports.save(r.copy(aiStatus = "SKIPPED")); return }
        val language = lang()
        val friday = if (r.type == TYPE_MONDAY) c.reports.recent(TYPE_FRIDAY, 1).firstOrNull()?.aiText else null
        val autonomy = c.profiles.current().coachAutonomy
        val role = if (r.type == TYPE_FRIDAY) "You write the Friday end-of-week review before the rest days." else "You write the Monday pre-week briefing after the weekend rest, building on Friday's review rather than repeating it."
        val user = buildString {
            appendLine(CoachContext.athlete(c)); appendLine(CoachContext.programme(c)); appendLine(CoachContext.recentSessions(c, 10)); appendLine(CoachContext.health(c, if (r.type == TYPE_MONDAY) 4 else 7)); appendLine(CoachContext.nutrition(c, 7))
            appendLine("WEEKLY NUMBERS (computed locally):"); appendLine(r.localJson)
            friday?.let { appendLine("FRIDAY REVIEW (already delivered):"); appendLine(it.take(2500)) }
            appendLine("Valid exercise ids: ${CoachContext.exerciseIds()}")
            appendLine(
                when (autonomy) {
                    CoachAutonomy.ADVISOR -> "You may propose a programme change; it will only be shown as a suggestion."
                    CoachAutonomy.BALANCED -> "Propose a programme change only if the data clearly supports it. Minor changes may be applied automatically."
                    CoachAutonomy.AUTONOMOUS -> "You are authorised to adapt the programme when the data supports it (it is applied automatically, announced, and reversible). Keep changes conservative and within strict constraints. Return null when no change is warranted."
                },
            )
        }
        val out = c.ai.run(AiTask.WEEKLY_REPORT, CoachContext.system(c, role, language), listOf(AiMessage("user", user)), AiSchemas.weeklyReport, WeeklyAiReport.serializer(), "weekly_report")
        save(r, out, WeeklyAiReport.serializer()) { it.memoryUpdates }
        if (out is AiOutcome.Ok) out.value.proposal?.let { handleProposal(it.toProposal(), r.id, autonomy) }
    }

    /** Validates a coach proposal; applies it automatically when autonomy allows, else stores it for approval. */
    suspend fun handleProposal(p: ProgrammeChangeProposal, reportId: String, autonomy: CoachAutonomy) {
        if (p.ops.isEmpty()) return
        val base = c.programmes.current() ?: return
        val strict = c.profiles.current().constraints.filter { it.strict }
        val candidate = runCatching { ProgrammeChanges.apply(base, p, System.currentTimeMillis()) }.getOrNull() ?: return
        if (!ProgrammeValidator.validate(candidate, strict).ok) return
        val auto = autonomy == CoachAutonomy.AUTONOMOUS || (autonomy == CoachAutonomy.BALANCED && p.magnitude == ProgrammeChangeProposal.Magnitude.MINOR)
        if (auto) {
            c.programmes.activate(candidate, "coach", p.summary, p.rationale, strict)
            c.today.publishToday()
        } else {
            c.kv.put(KEY_PROPOSAL, StoredProposal.serializer(), StoredProposal(p, reportId, System.currentTimeMillis()))
        }
    }

    suspend fun pendingProposal(): StoredProposal? = c.kv.get(KEY_PROPOSAL, StoredProposal.serializer())?.takeIf { it.status == "PENDING" }

    suspend fun resolveProposal(accept: Boolean): Result<Unit> {
        val sp = pendingProposal() ?: return Result.success(Unit)
        c.kv.put(KEY_PROPOSAL, StoredProposal.serializer(), sp.copy(status = if (accept) "ACCEPTED" else "REJECTED"))
        if (!accept) return Result.success(Unit)
        val base = c.programmes.current() ?: return Result.failure(IllegalStateException("No programme"))
        val candidate = ProgrammeChanges.apply(base, sp.proposal, System.currentTimeMillis())
        val strict = c.profiles.current().constraints.filter { it.strict }
        return c.programmes.activate(candidate, "coach", sp.proposal.summary, sp.proposal.rationale, strict).map { c.today.publishToday() }
    }

    private suspend fun <T> save(r: ReportEntity, out: AiOutcome<T>, ser: kotlinx.serialization.KSerializer<T>, memory: (T) -> List<MemoryUpdate>) {
        when (out) {
            is AiOutcome.Ok -> {
                c.reports.save(r.copy(aiText = MyozaJson.encodeToString(ser, out.value), aiModel = out.model, aiStatus = "DONE", aiError = null, attempts = r.attempts + 1, language = lang()))
                memory(out.value).take(3).forEach { c.reports.putMemory(it.key.take(40), it.value.take(200)) }
            }
            is AiOutcome.Unavailable -> {
                val status = when (out.reason) {
                    AiOutcome.Reason.NO_KEY, AiOutcome.Reason.NO_PROVIDER, AiOutcome.Reason.BUDGET, AiOutcome.Reason.REFUSED -> "SKIPPED"
                    else -> "FAILED"
                }
                c.reports.save(r.copy(aiStatus = status, aiError = "${out.reason}: ${out.detail.take(160)}", attempts = r.attempts + 1))
            }
        }
    }

    /** Retries AI enrichment for reports that failed (e.g. offline at the gym). */
    suspend fun retryPending() {
        if (!c.ai.available()) return
        c.reports.pendingAi().forEach { r ->
            when (r.type) {
                TYPE_WORKOUT -> generateWorkoutAi(r.id)
                else -> generateWeeklyAi(r.id)
            }
        }
        runCatching { ensureMondayReport() }
    }

    private fun notify(titleRes: Int, bodyRes: Int, reportId: String) {
        val ctx = c.appContext
        val intent = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_REPORT_ID, reportId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, reportId.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, Notifications.CHANNEL_REPORTS)
            .setSmallIcon(R.drawable.ic_stat_myoza).setContentTitle(ctx.getString(titleRes)).setContentText(ctx.getString(bodyRes))
            .setAutoCancel(true).setContentIntent(pi).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(Notifications.REPORT_ID + (reportId.hashCode() and 0xff), n) }
    }

    companion object {
        const val TYPE_WORKOUT = "WORKOUT"
        const val TYPE_FRIDAY = "WEEKLY_FRIDAY"
        const val TYPE_MONDAY = "WEEKLY_MONDAY"
        const val KEY_PROPOSAL = "coach.pending_proposal"
        @Suppress("unused") private val s = String.serializer()
    }
}
