package app.myoza.phone.ui.coach

import app.myoza.domain.compat.decodeLenient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.MyozaJson
import app.myoza.domain.summary.Takeaway
import app.myoza.domain.summary.Trend
import app.myoza.domain.summary.WorkoutSummary
import app.myoza.phone.R
import app.myoza.phone.ai.*
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import app.myoza.phone.ui.today.ReportRow
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun CoachScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val reports by c.reports.reports.collectAsState(initial = emptyList())
    val programme by c.programmes.active.collectAsState(initial = null)
    val usage by c.reports.usage.collectAsState(initial = emptyList())
    var aiOk by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    LazyColumn(Modifier.fillMaxSize().background(rm.background).statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.tab_coach), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary) }
        if (!aiOk) item {
            RmCard(onClick = { nav.navigate(Routes.AI) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, null, tint = rm.warning); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.ai_not_configured), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary); Text(stringResource(R.string.ai_not_configured_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RmCard(Modifier.weight(1f), onClick = { nav.navigate(Routes.chat("coach")) }) {
                    Icon(Icons.Rounded.Forum, null, tint = rm.accent); Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.ask_coach), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(stringResource(R.string.ask_coach_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
                RmCard(Modifier.weight(1f), onClick = { nav.navigate(Routes.PROGRAMME) }) {
                    Icon(Icons.Rounded.ViewTimeline, null, tint = rm.accent); Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.programme), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(programme?.let { "${it.name} · v${it.version}" } ?: "—", style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item {
            RmCard(onClick = { nav.navigate(Routes.PLAN_IMPORT) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DocumentScanner, null, tint = rm.accent); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.import_gym_plan), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary); Text(stringResource(R.string.import_gym_plan_sub), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
                }
            }
        }
        item { SectionHeader(stringResource(R.string.reports)) }
        if (reports.isEmpty()) item { Text(stringResource(R.string.no_reports_yet), style = MaterialTheme.typography.bodyMedium, color = rm.textTertiary) }
        items(reports, key = { it.id }) { r -> ReportRow(r) { nav.navigate(Routes.report(r.id)) } }
        if (usage.isNotEmpty()) item {
            val month = usage.filter { it.at > System.currentTimeMillis() - 30L * 86_400_000 }
            Text(stringResource(R.string.ai_usage_30d, month.size, String.format(Locale.US, "%.3f", month.sumOf { it.costUsd })), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun ReportScreen(nav: NavHostController, reportId: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val r by c.reports.observe(reportId).collectAsState(initial = null)
    val report = r
    var generating by remember { mutableStateOf(false) }
    LaunchedEffect(report?.id) { report?.takeIf { !it.read }?.let { c.reports.save(it.copy(read = true)) } }
    val title = when (report?.type) { ReportService.TYPE_WORKOUT -> stringResource(R.string.report_workout); ReportService.TYPE_FRIDAY -> stringResource(R.string.report_friday); else -> stringResource(R.string.report_monday) }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(title, onBack = { if (!nav.popBackStack()) nav.navigate(Routes.TODAY) }) }) { pad ->
        if (report == null) return@Scaffold
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // ---- AI layer
            item {
                when (report.aiStatus) {
                    "DONE" -> if (report.type == ReportService.TYPE_WORKOUT) runCatching { MyozaJson.decodeLenient(WorkoutAiReport.serializer(), report.aiText!!) }.getOrNull()?.let { AiWorkout(it, report.aiModel) }
                    else runCatching { MyozaJson.decodeLenient(WeeklyAiReport.serializer(), report.aiText!!) }.getOrNull()?.let { AiWeekly(it, report.aiModel) }
                    "PENDING" -> RmCard {
                        var slow by remember { mutableStateOf(false) }
                        LaunchedEffect(report.id) { kotlinx.coroutines.delay(25_000); slow = true }
                        Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp), color = rm.accent, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text(stringResource(R.string.ai_writing), color = rm.textSecondary) }
                        if (slow) TextButton(onClick = { c.scope.launch { if (report.type == ReportService.TYPE_WORKOUT) c.reportService.generateWorkoutAi(report.id) else c.reportService.generateWeeklyAi(report.id) } }) { Text(stringResource(R.string.generate_ai_report), color = rm.accent) }
                    }
                    else -> RmCard {
                        Text(if (report.aiStatus == "SKIPPED") stringResource(R.string.ai_skipped) else stringResource(R.string.ai_failed), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(stringResource(R.string.generate_ai_report), {
                            generating = true
                            c.scope.launch { if (report.type == ReportService.TYPE_WORKOUT) c.reportService.generateWorkoutAi(report.id) else c.reportService.generateWeeklyAi(report.id); generating = false }
                        }, enabled = !generating, icon = Icons.Rounded.AutoAwesome)
                    }
                }
            }
            // ---- deterministic local layer (always available)
            item {
                if (report.type == ReportService.TYPE_WORKOUT) runCatching { MyozaJson.decodeLenient(WorkoutSummary.serializer(), report.localJson) }.getOrNull()?.let { LocalWorkout(it, nav) }
                else runCatching { MyozaJson.decodeLenient(WeeklySummary.serializer(), report.localJson) }.getOrNull()?.let { LocalWeekly(it) }
            }
        }
    }
}

@Composable
private fun AiWorkout(a: WorkoutAiReport, model: String?) {
    var deep by remember { mutableStateOf(false) }
    RmCard(highlight = true, padding = 20.dp) {
        Overline(stringResource(R.string.coach_report), color = rm.accent)
        Text(a.headline, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary, modifier = Modifier.padding(vertical = 6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.background.copy(alpha = 0.5f)).padding(12.dp)) {
            Icon(Icons.Rounded.Lightbulb, null, tint = rm.accentBright); Spacer(Modifier.width(10.dp))
            Text(a.takeaway, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
        }
        Spacer(Modifier.height(10.dp))
        Text(a.summary, style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary)
        BulletBlock(stringResource(R.string.highlights), a.highlights, Icons.AutoMirrored.Rounded.TrendingUp, rm.success)
        BulletBlock(stringResource(R.string.watch_outs), a.concerns, Icons.Rounded.WarningAmber, rm.warning)
        BulletBlock(stringResource(R.string.next_time), a.adjustments, Icons.Rounded.Tune, rm.accent)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { deep = !deep }) { Text(stringResource(if (deep) R.string.hide_analysis else R.string.deeper_analysis), color = rm.accent) }
        if (deep) MarkdownText(a.deeperAnalysis)
        model?.let { Text(stringResource(R.string.ai_generated_by, it), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun AiWeekly(a: WeeklyAiReport, model: String?) {
    var deep by remember { mutableStateOf(false) }
    RmCard(highlight = true, padding = 20.dp) {
        Overline(stringResource(R.string.coach_report), color = rm.accent)
        Text(a.headline, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary, modifier = Modifier.padding(vertical = 6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.background.copy(alpha = 0.5f)).padding(12.dp)) {
            Icon(Icons.Rounded.Lightbulb, null, tint = rm.accentBright); Spacer(Modifier.width(10.dp)); Text(a.takeaway, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
        }
        Spacer(Modifier.height(10.dp))
        Text(a.summary, style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary)
        BulletBlock(stringResource(R.string.wins), a.wins, Icons.Rounded.EmojiEvents, rm.success)
        BulletBlock(stringResource(R.string.watch_outs), a.concerns, Icons.Rounded.WarningAmber, rm.warning)
        BulletBlock(stringResource(R.string.trends), a.trends, Icons.Rounded.Insights, rm.info)
        BulletBlock(stringResource(R.string.next_week_focus), a.nextWeekFocus, Icons.Rounded.Flag, rm.accent)
        a.proposal?.let { p -> if (p.ops.isNotEmpty()) BulletBlock(stringResource(R.string.programme_change), listOf(p.summary, p.rationale), Icons.Rounded.ViewTimeline, rm.accentBright) }
        TextButton(onClick = { deep = !deep }) { Text(stringResource(if (deep) R.string.hide_analysis else R.string.deeper_analysis), color = rm.accent) }
        if (deep) MarkdownText(a.deeperAnalysis)
        model?.let { Text(stringResource(R.string.ai_generated_by, it), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun BulletBlock(title: String, items: List<String>, icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color) {
    if (items.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Overline(title, color = color) }
    items.forEach { Row(Modifier.padding(top = 4.dp)) { Text("•", color = color, modifier = Modifier.width(14.dp)); Text(it, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary) } }
}

@Composable
private fun LocalWorkout(s: WorkoutSummary, nav: NavHostController) {
    val c = LocalContainer.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    RmCard(padding = 18.dp) {
        Overline(stringResource(R.string.session_facts))
        Text(s.workoutName, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
        Text(stringResource(takeawayText(s.takeaway)), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.completion), "${s.completionPct}%", Modifier.weight(1f))
            StatTile(stringResource(R.string.sets), "${s.completedSets}/${s.plannedSets}", Modifier.weight(1f))
            StatTile(stringResource(R.string.duration), "${s.durationMin}", Modifier.weight(1f), unit = "min")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.volume), fmtKg(s.totalVolumeKg), Modifier.weight(1f), unit = "kg")
            StatTile(stringResource(R.string.avg_difficulty), s.avgDifficulty?.let { fmtKg(it) } ?: "—", Modifier.weight(1f))
            StatTile(stringResource(R.string.cycling), s.cardioMinutes?.let { fmtKg(it) } ?: "—", Modifier.weight(1f), unit = "min")
        }
        s.weighInKg?.let { Text(stringResource(R.string.weighed_x, fmtKg(it)), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 8.dp)) }
    }
    Spacer(Modifier.height(12.dp))
    s.exercises.filter { it.sets.isNotEmpty() }.forEach { e ->
        RmCard(padding = 14.dp, modifier = Modifier.padding(bottom = 10.dp), onClick = { nav.navigate(Routes.history(e.exerciseId)) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.texts.name(e.exerciseId, lang), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, modifier = Modifier.weight(1f))
                when (e.trend) {
                    Trend.UP -> Pill(stringResource(R.string.trend_up), color = rm.success, icon = Icons.AutoMirrored.Rounded.TrendingUp)
                    Trend.DOWN -> Pill(stringResource(R.string.trend_down), color = rm.warning, icon = Icons.AutoMirrored.Rounded.TrendingDown)
                    Trend.SAME -> Pill(stringResource(R.string.trend_same))
                    Trend.NEW -> Pill(stringResource(R.string.trend_new), color = rm.info)
                }
                if (e.isPersonalRecord) Icon(Icons.Rounded.EmojiEvents, null, tint = rm.accent, modifier = Modifier.padding(start = 6.dp).size(18.dp))
            }
            Text(e.sets.filter { it.kind != app.myoza.domain.session.SetKind.WARMUP }.joinToString("   ") { ltr("${fmtKg(it.weightKg)}×${it.reps}") + (it.difficulty?.let { d -> "@$d" } ?: "") }, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
            e.next?.let { RecommendationLineCompact(it) }
        }
    }
}

@Composable
private fun RecommendationLineCompact(r: app.myoza.domain.progression.Recommendation) {
    app.myoza.phone.ui.workout.RecommendationLine(r)
}

@Composable
private fun LocalWeekly(w: WeeklySummary) {
    RmCard(padding = 18.dp) {
        Overline(stringResource(R.string.week_numbers))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.sessions), "${w.completedSessions}/${w.plannedSessions}", Modifier.weight(1f))
            StatTile(stringResource(R.string.sets), "${w.workingSets}", Modifier.weight(1f))
            StatTile(stringResource(R.string.cycling), fmtKg(w.cardioMinutes), Modifier.weight(1f), unit = "min")
        }
        Spacer(Modifier.height(12.dp))
        BarList(w.setsByRegion.entries.sortedByDescending { it.value }.map { it.key.lowercase().replaceFirstChar { c -> c.uppercase() } to it.value })
        val bits = listOfNotNull(
            w.avgSleepHours?.let { stringResource(R.string.avg_sleep_x, fmtKg(it)) },
            w.avgRestingHr?.let { stringResource(R.string.avg_rhr_x, it.toInt()) },
            w.avgHrv?.let { stringResource(R.string.avg_hrv_x, it.toInt()) },
            if (w.weightStartKg != null && w.weightEndKg != null) stringResource(R.string.weight_change_x, fmtKg(w.weightStartKg), fmtKg(w.weightEndKg)) else null,
        )
        if (bits.isNotEmpty()) Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 10.dp))
    }
}

private fun takeawayText(t: Takeaway) = when (t) {
    Takeaway.FIRST_SESSION -> R.string.tk_first; Takeaway.NEW_RECORDS -> R.string.tk_records; Takeaway.SOLID_PROGRESS -> R.string.tk_progress
    Takeaway.CONSISTENCY -> R.string.tk_consistency; Takeaway.EARLY_FINISH -> R.string.tk_early; Takeaway.HIGH_EFFORT -> R.string.tk_effort
    Takeaway.DISCOMFORT -> R.string.tk_discomfort; Takeaway.CALIBRATION -> R.string.tk_calibration
}

@Composable
fun ChatScreen(nav: NavHostController, thread: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val messages by c.reports.thread(thread).collectAsState(initial = emptyList())
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
        if (messages.lastOrNull()?.role == "assistant") error = null // a queued answer arrived
    }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.ask_coach), onBack = { nav.popBackStack() }) },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(rm.surface).navigationBarsPadding().imePadding().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, placeholder = { Text(stringResource(R.string.message_coach)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp), maxLines = 4)
                Spacer(Modifier.width(8.dp))
                RoundIconButton(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), background = rm.accent, tint = rm.onAccent) {
                    val text = input.trim(); if (text.isEmpty() || busy) return@RoundIconButton
                    input = ""; busy = true; error = null
                    scope.launch { error = c.scope.async { CoachChat.send(c, thread, text) }.await(); busy = false }
                }
            }
        }) { pad ->
        LazyColumn(Modifier.padding(pad), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (messages.isEmpty()) item { Text(stringResource(R.string.coach_chat_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            items(messages, key = { it.id }) { m ->
                val mine = m.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(20.dp)).background(if (mine) rm.accent else rm.surfaceRaised).padding(14.dp)) {
                        if (mine) Text(m.content, color = rm.onAccent, style = MaterialTheme.typography.bodyMedium) else MarkdownText(m.content)
                    }
                }
            }
            if (busy) item { Row { CircularProgressIndicator(Modifier.size(18.dp), color = rm.accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.thinking), color = rm.textTertiary) } }
            error?.let { item { Text(it, color = rm.warning, style = MaterialTheme.typography.bodySmall) } }
        }
    }
}

/** Coach conversation: sends compact context + the thread; may return a validated programme proposal. */
object CoachChat {
    suspend fun send(c: app.myoza.phone.AppContainer, thread: String, text: String): String? {
        c.reports.addMessage(thread, "user", text)
        // No signal in the gym: keep the question and answer it automatically once back online.
        if (c.ai.available() && !app.myoza.phone.ai.Net.online(c.appContext)) {
            app.myoza.phone.ai.AiQueue.enqueue(c, app.myoza.phone.ai.AiQueue.COACH_CHAT, thread)
            return c.appContext.getString(R.string.queued_offline)
        }
        val err = answer(c, thread)
        if (err == OFFLINE) {
            app.myoza.phone.ai.AiQueue.enqueue(c, app.myoza.phone.ai.AiQueue.COACH_CHAT, thread)
            return c.appContext.getString(R.string.queued_offline)
        }
        return err
    }

    private const val OFFLINE = "<offline>"

    /** Answers the latest user message in [thread]. Returns null on success, otherwise a message (or [OFFLINE]). */
    suspend fun answer(c: app.myoza.phone.AppContainer, thread: String): String? {
        val s = c.settings.current()
        val lang = ExerciseTexts.normalize(if (s.uiLanguage == "system") Locale.getDefault().toLanguageTag() else s.uiLanguage)
        val history = c.reports.threadMessages(thread).takeLast(12).map { AiMessage(it.role, it.content) }
        val context = CoachContext.athlete(c) + "\n" + CoachContext.programme(c) + "\n" + CoachContext.recentSessions(c, 6) + "\n" + CoachContext.health(c, 5) + "\n" + CoachContext.nutrition(c, 7) +
            "\nValid exercise ids: ${CoachContext.exerciseIds()}\nIf the user asks for a programme change, return it in 'proposal' (validated before applying); otherwise proposal = null."
        val msgs = listOf(AiMessage("user", "CONTEXT (not from the user):\n$context")) + listOf(AiMessage("assistant", "Understood.")) + history
        val system = CoachContext.system(c, "You are chatting with the athlete in the app.", lang)
        // The cheapest model answers first; it hands over to the stronger model (balanced on Economy, top on Max)
        // only when the question needs real judgement.
        var outcome = c.ai.run(AiTask.COACH_CHAT, system, msgs, AiSchemas.coachReply, CoachReply.serializer(), "coach_reply")
        if (outcome is AiOutcome.Ok && outcome.value.escalate) {
            val deep = c.ai.run(AiTask.COACH_CHAT_DEEP, system, msgs, AiSchemas.coachReply, CoachReply.serializer(), "coach_reply")
            if (deep is AiOutcome.Ok) outcome = deep
        }
        return when (val out = outcome) {
            is AiOutcome.Ok -> {
                c.reports.addMessage(thread, "assistant", out.value.reply)
                out.value.memoryUpdates.take(3).forEach { c.reports.putMemory(it.key.take(40), it.value.take(200)) }
                out.value.proposal?.let { p -> c.reportService.handleProposal(p.toProposal(), "chat", c.profiles.current().coachAutonomy) }
                null
            }
            is AiOutcome.Unavailable -> if (out.reason == AiOutcome.Reason.OFFLINE) OFFLINE else c.appContext.getString(R.string.ai_unavailable_x, out.reason.name.lowercase().replace('_', ' '))
        }
    }
}

@Suppress("unused") private val unusedNumerals = Numerals.small
