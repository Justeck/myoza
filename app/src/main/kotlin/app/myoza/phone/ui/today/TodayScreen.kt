package app.myoza.phone.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.MeasurementEntity
import app.myoza.data.db.ReportEntity
import app.myoza.domain.model.MetricKind
import app.myoza.domain.model.RoutineStep
import app.myoza.domain.model.evaluate
import app.myoza.domain.programme.SessionEstimator
import app.myoza.phone.R
import app.myoza.phone.ai.ReportService
import app.myoza.phone.ai.StoredProposal
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import app.myoza.phone.workout.TodayInfo
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var info by remember { mutableStateOf<TodayInfo?>(null) }
    val programme by c.programmes.active.collectAsState(initial = null)
    val completed by c.sessions.completedSessions.collectAsState(initial = emptyList())
    val active by c.workout.active.collectAsState(initial = null)
    val profile by c.profiles.profile.collectAsState(initial = null)
    val settings by c.settings.settings.collectAsState(initial = null)
    val latestWeight by c.body.observeLatest(MetricKind.WEIGHT.name).collectAsState(initial = null)
    val reports by c.reports.reports.collectAsState(initial = emptyList())
    var readiness by remember { mutableStateOf<app.myoza.domain.readiness.ReadinessEstimate?>(null) }
    var proposal by remember { mutableStateOf<StoredProposal?>(null) }
    LaunchedEffect(programme, completed.size, active?.sessionId) {
        info = c.today.info(today)
        readiness = runCatching { c.healthManager.readinessToday() }.getOrNull()
        proposal = c.reportService.pendingProposal()
        runCatching { c.reportService.ensureMondayReport() }
    }
    var brief by remember { mutableStateOf<app.myoza.phone.ai.QuickAi.Brief?>(null) }
    LaunchedEffect(info?.workout?.id, info?.doneToday) {
        val inf = info ?: return@LaunchedEffect
        brief = app.myoza.phone.ai.QuickAi.cachedBrief(c, today)?.takeIf { it.workoutId == inf.workout?.id }
        // Generated at most once a day on the cheapest model; runs on the app scope so leaving the screen doesn't waste the call.
        if (brief == null && inf.workout != null && !inf.doneToday) brief = runCatching { c.scope.async { app.myoza.phone.ai.QuickAi.ensureBrief(c, today) }.await() }.getOrNull()
    }
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())

    LazyColumn(
        Modifier.fillMaxSize().background(rm.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("update") { app.myoza.phone.ui.components.UpdateBanner() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Overline(today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)))
                    Spacer(Modifier.height(2.dp))
                    Text(greeting(profile?.displayName), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary)
                }
                IconButton(onClick = { nav.navigate(Routes.BODY) }) { Icon(Icons.Rounded.MonitorWeight, stringResource(R.string.body_title), tint = rm.textSecondary) }
                IconButton(onClick = { nav.navigate(Routes.SETTINGS) }) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings_title), tint = rm.textSecondary) }
            }
        }
        item { WeekStrip(today, info, completed.map { it.date }.toSet()) }
        val i = info
        if (i != null) item {
            if (i.programme == null) {
                RmCard { EmptyState(stringResource(R.string.no_programme_title), stringResource(R.string.no_programme_body), action = stringResource(R.string.set_up_now), onAction = { nav.navigate(Routes.ONBOARDING) }) }
            } else if (i.workout != null) {
                HeroWorkoutCard(i, lang, active != null, onOther = { w -> nav.navigate(Routes.preWorkout(today.toString(), w)) }, onStart = {
                    if (active != null) nav.navigate(Routes.WORKOUT) else nav.navigate(Routes.preWorkout(today.toString(), i.workout.id))
                }, onReport = { completed.firstOrNull { it.date == today.toString() }?.let { s -> reports.firstOrNull { r -> r.refId == s.sessionId }?.let { nav.navigate(Routes.report(it.id)) } ?: nav.navigate(Routes.session(s.sessionId)) } })
            } else {
                RestDayCard(i, onTrainAnyway = { w -> nav.navigate(Routes.preWorkout(today.toString(), w)) })
            }
        }
        brief?.takeIf { active == null && info?.doneToday == false }?.let { b ->
            item {
                RmCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = rm.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Overline(stringResource(R.string.coach_brief), color = rm.accent)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(b.text, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
                    b.focus.forEach { f -> Text("• $f", style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp)) }
                }
            }
        }
        proposal?.let { p ->
            item {
                RmCard(highlight = true) {
                    Overline(stringResource(R.string.coach_proposal), color = rm.accent)
                    Spacer(Modifier.height(6.dp))
                    Text(p.proposal.summary, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(p.proposal.rationale, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton(stringResource(R.string.apply_change), { scope.launch { c.reportService.resolveProposal(true); proposal = null } }, height = 46.dp)
                        SecondaryButton(stringResource(R.string.keep_current), { scope.launch { c.reportService.resolveProposal(false); proposal = null } }, height = 46.dp)
                    }
                }
            }
        }
        readiness?.let { r -> item { ReadinessCard(r) } }
        if (i?.workout != null && !i.doneToday && settings?.weighInBeforeWorkout == true) item {
            WeighCard(latestWeight, profile?.karting, today, onWeigh = { nav.navigate(Routes.weighIn()) })
        } else if (latestWeight != null) item {
            WeighCard(latestWeight, profile?.karting, today, onWeigh = { nav.navigate(Routes.weighIn()) })
        }
        val routine = profile?.morningRoutine.orEmpty()
        if (i?.workout != null && routine.isNotEmpty() && !i.doneToday) item { TimelineCard(routine) }
        if (i?.workout != null && !i.doneToday) settings?.reminders?.bagChecklist?.takeIf { it.isNotEmpty() }?.let { items -> item { BagChecklist(today, items) } }
        val latestReports = reports.take(3)
        if (latestReports.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.latest_reports), action = stringResource(R.string.see_all), onAction = { nav.navigate(Routes.COACH) }) }
            latestReports.forEach { r -> item(r.id) { ReportRow(r) { nav.navigate(Routes.report(r.id)) } } }
        }
    }
}

@Composable
private fun greeting(name: String?): String {
    val h = LocalTime.now().hour
    val base = stringResource(when { h < 12 -> R.string.good_morning; h < 18 -> R.string.good_afternoon; else -> R.string.good_evening })
    return if (name.isNullOrBlank()) base else "$base, $name"
}

@Composable
private fun WeekStrip(today: LocalDate, info: TodayInfo?, done: Set<String>) {
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0..6).forEach { d ->
            val date = monday.plusDays(d.toLong())
            val planned = info?.programme?.workoutFor(date.dayOfWeek.value)
            val isToday = date == today
            val isDone = date.toString() in done
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (isToday) rm.surfaceHigh else rm.surface)
                    .border(1.dp, if (isToday) rm.accent.copy(alpha = 0.6f) else rm.outline, RoundedCornerShape(16.dp))
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelMedium, color = if (isToday) rm.textPrimary else rm.textTertiary)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(
                        when { isDone -> rm.accent; planned != null -> rm.accentDim; else -> rm.surfaceHigh },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        isDone -> Icon(Icons.Rounded.Check, null, tint = rm.onAccent, modifier = Modifier.size(14.dp))
                        planned != null -> Text(planned.id.take(1), style = MaterialTheme.typography.labelSmall, color = rm.accentBright)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroWorkoutCard(i: TodayInfo, lang: String, activeSession: Boolean, onOther: (String) -> Unit, onStart: () -> Unit, onReport: () -> Unit) {
    val c = LocalContainer.current
    val w = i.workout ?: return
    val settings by c.settings.settings.collectAsState(initial = null)
    val maxSets = if (i.inAdaptation) i.programme?.adaptation?.maxSetsPerExercise else null
    RmCard(highlight = true, padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.todays_session), color = rm.accent, modifier = Modifier.weight(1f))
            if (i.inAdaptation) Pill(stringResource(R.string.adaptation_n_of, i.completedSessions + 1, i.adaptationTotal ?: 8), color = rm.accentBright, background = rm.accentDim)
            if (!activeSession) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more), tint = rm.textTertiary) }
                    DropdownMenu(menu, { menu = false }) {
                        i.programme?.workouts?.forEach { ow -> DropdownMenuItem(text = { Text(stringResource(R.string.train_anyway_x, ow.name)) }, onClick = { menu = false; onOther(ow.id) }) }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(w.name, style = MaterialTheme.typography.displaySmall, color = rm.textPrimary)
        if (w.focus.isNotBlank()) Text(w.focus, style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val sets = w.exercises.sumOf { if (maxSets != null) minOf(maxSets, it.sets) else it.sets }
            Pill(pluralStringResource(R.plurals.n_sets, sets, sets), icon = Icons.Rounded.Layers)
            Pill(stringResource(R.string.about_minutes, i.estimatedMinutes ?: SessionEstimator.totalMinutes(w, false)), icon = Icons.Rounded.Schedule)
            w.cardio?.let { Pill(stringResource(R.string.cycling_minutes, it.totalMinutes), icon = Icons.AutoMirrored.Rounded.DirectionsBike) }
        }
        Spacer(Modifier.height(16.dp))
        w.exercises.forEachIndexed { idx, e ->
            val name = c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId
            val machine = settings?.let { c.texts.machineName(e.exerciseId, lang, it.machineLanguage) }
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, color = rm.textTertiary, modifier = Modifier.width(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge, color = if (i.doneToday) rm.textTertiary else rm.textPrimary, textDecoration = if (i.doneToday) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (machine != null) Text(machine, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, maxLines = 1)
                }
                Text(ltr("${maxSets?.let { minOf(it, e.sets) } ?: e.sets} × ${e.repMin}–${e.repMax}"), style = MaterialTheme.typography.labelLarge, color = rm.textSecondary)
            }
        }
        Spacer(Modifier.height(18.dp))
        when {
            activeSession -> PrimaryButton(stringResource(R.string.continue_workout), onStart, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
            i.doneToday -> SecondaryButton(stringResource(R.string.completed_view_report), onReport, Modifier.fillMaxWidth(), icon = Icons.Rounded.CheckCircle)
            else -> PrimaryButton(stringResource(R.string.start_workout), onStart, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
        }
    }
}

@Composable
private fun RestDayCard(i: TodayInfo, onTrainAnyway: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    RmCard(padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.rest_day), modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more), tint = rm.textTertiary) }
                DropdownMenu(menu, { menu = false }) {
                    i.programme?.workouts?.forEach { w ->
                        DropdownMenuItem(text = { Text(stringResource(R.string.train_anyway_x, w.name)) }, onClick = { menu = false; onTrainAnyway(w.id) })
                    }
                }
            }
        }
        Text(stringResource(R.string.recover_title), style = MaterialTheme.typography.displaySmall, color = rm.textPrimary)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.recover_body), style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary)
        i.nextWorkout?.let { nw ->
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EventAvailable, null, tint = rm.accent)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.next_session, i.nextDate!!.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()), nw.name), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
            }
        }
    }
}

@Composable
private fun ReadinessCard(r: app.myoza.domain.readiness.ReadinessEstimate) {
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(r.score / 100f, Modifier.size(64.dp), stroke = 7.dp, color = when (r.band) {
                app.myoza.domain.readiness.ReadinessEstimate.Band.LOW -> rm.danger
                app.myoza.domain.readiness.ReadinessEstimate.Band.MODERATE -> rm.warning
                else -> rm.success
            }) { Text("${r.score}", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Overline(stringResource(R.string.readiness_estimate))
                Text(stringResource(when (r.band) {
                    app.myoza.domain.readiness.ReadinessEstimate.Band.LOW -> R.string.readiness_low
                    app.myoza.domain.readiness.ReadinessEstimate.Band.MODERATE -> R.string.readiness_moderate
                    app.myoza.domain.readiness.ReadinessEstimate.Band.GOOD -> R.string.readiness_good
                    app.myoza.domain.readiness.ReadinessEstimate.Band.EXCELLENT -> R.string.readiness_excellent
                }), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                Text(stringResource(R.string.readiness_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
        }
    }
}

@Composable
private fun WeighCard(latest: MeasurementEntity?, karting: app.myoza.domain.model.KartingConfig?, today: LocalDate, onWeigh: () -> Unit) {
    val weighedToday = latest?.let { java.time.Instant.ofEpochMilli(it.takenAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today } == true
    RmCard(onClick = onWeigh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MonitorWeight, null, tint = rm.accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (weighedToday) stringResource(R.string.weighed_in_today) else stringResource(R.string.weigh_in_reminder), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                Text(latest?.let { stringResource(R.string.last_weight, fmtKg(it.value)) } ?: stringResource(R.string.no_weigh_ins), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
            }
            if (latest != null && karting?.enabled == true) {
                val r = karting.evaluate(latest.value)
                Pill(
                    when {
                        karting.equipmentKg <= 0 && weightGoalUsesGear(karting.kind) -> stringResource(R.string.set_gear)
                        r.withinTarget -> stringResource(R.string.karting_margin, fmtKg(r.marginKg))
                        else -> stringResource(R.string.over_by_x, fmtKg(-r.marginKg))
                    },
                    color = if (r.withinTarget) rm.success else rm.warning, background = rm.surfaceHigh, icon = weightGoalIcon(karting.kind),
                )
            } else if (!weighedToday) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
        }
    }
}

@Composable
private fun TimelineCard(routine: List<RoutineStep>) {
    val now = LocalTime.now()
    RmCard {
        Overline(stringResource(R.string.morning_plan))
        Spacer(Modifier.height(10.dp))
        routine.forEach { step ->
            val start = runCatching { LocalTime.parse(step.start) }.getOrNull()
            val end = runCatching { LocalTime.parse(step.end) }.getOrNull()
            val current = start != null && end != null && !now.isBefore(start) && now.isBefore(end)
            val past = end != null && !now.isBefore(end)
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(when { current -> rm.accent; past -> rm.textTertiary; else -> rm.surfaceHigh }))
                Spacer(Modifier.width(12.dp))
                Text(step.start, style = MaterialTheme.typography.labelLarge, color = if (current) rm.accent else rm.textTertiary, modifier = Modifier.width(52.dp))
                Text(step.label, style = MaterialTheme.typography.bodyMedium, color = if (current) rm.textPrimary else if (past) rm.textTertiary else rm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun BagChecklist(today: LocalDate, items: List<String>) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val key = "bag.$today"
    val ser = SetSerializer(String.serializer())
    val checked by c.kv.observe(key, ser).collectAsState(initial = emptySet())
    val set = checked ?: emptySet()
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.gym_bag), modifier = Modifier.weight(1f))
            Text("${set.size}/${items.size}", style = MaterialTheme.typography.labelLarge, color = if (set.size == items.size) rm.success else rm.textTertiary)
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                val on = item in set
                SelectPill(item, on, onClick = { scope.launch { c.kv.put(key, ser, if (on) set - item else set + item) } })
            }
        }
    }
}

@Composable
fun ReportRow(r: ReportEntity, onClick: () -> Unit) {
    val title = when (r.type) {
        ReportService.TYPE_WORKOUT -> stringResource(R.string.report_workout)
        ReportService.TYPE_FRIDAY -> stringResource(R.string.report_friday)
        else -> stringResource(R.string.report_monday)
    }
    RmCard(onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (r.type == ReportService.TYPE_WORKOUT) Icons.AutoMirrored.Rounded.Assignment else Icons.Rounded.CalendarMonth, null, tint = rm.accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                Text(java.time.Instant.ofEpochMilli(r.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
            Pill(
                when (r.aiStatus) { "DONE" -> stringResource(R.string.ai_ready); "PENDING" -> stringResource(R.string.ai_pending); "SKIPPED" -> stringResource(R.string.local_only); else -> stringResource(R.string.ai_retry_later) },
                color = if (r.aiStatus == "DONE") rm.accent else rm.textTertiary,
            )
        }
    }
}
