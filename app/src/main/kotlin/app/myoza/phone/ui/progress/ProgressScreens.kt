package app.myoza.phone.ui.progress

import app.myoza.domain.compat.decodeLenient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import app.myoza.data.db.SetRecordEntity
import app.myoza.domain.MyozaJson
import app.myoza.domain.model.BodyRegion
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.MetricKind
import app.myoza.domain.model.region
import app.myoza.domain.progression.ProgressionEngine
import app.myoza.domain.session.Discomfort
import app.myoza.domain.session.LoggedSet
import app.myoza.domain.session.SessionState
import app.myoza.domain.session.SetKind
import app.myoza.domain.summary.WorkoutSummary
import app.myoza.phone.R
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun regionLabel(r: BodyRegion): String = stringResource(when (r) {
    BodyRegion.CHEST -> R.string.region_chest; BodyRegion.BACK -> R.string.region_back; BodyRegion.SHOULDERS -> R.string.region_shoulders
    BodyRegion.ARMS -> R.string.region_arms; BodyRegion.CORE -> R.string.region_core; BodyRegion.LEGS -> R.string.region_legs; BodyRegion.CARDIO -> R.string.region_cardio
})

@Composable
fun ProgressScreen(nav: NavHostController) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(rm.background).statusBarsPadding()) {
        Text(stringResource(R.string.tab_progress), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary, modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 8.dp))
        Row(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.overview, R.string.exercises, R.string.history).forEachIndexed { i, r -> SelectPill(stringResource(r), tab == i, { tab = i }) }
        }
        Spacer(Modifier.height(8.dp))
        when (tab) { 0 -> Overview(nav); 1 -> ExerciseList(nav); else -> HistoryList(nav) }
    }
}

@Composable
private fun Overview(nav: NavHostController) {
    val c = LocalContainer.current
    val sets by c.sessions.allSets.collectAsState(initial = emptyList())
    val sessions by c.sessions.completedSessions.collectAsState(initial = emptyList())
    val measurements by c.body.measurements.collectAsState(initial = emptyList())
    val profile by c.profiles.profile.collectAsState(initial = null)
    val today = LocalDate.now()
    val weekAgo = today.minusDays(6).toEpochDay()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val working = sets.filter { it.kind != SetKind.WARMUP.name }
    val week = working.filter { it.epochDay >= weekAgo }
    val byRegion = BodyRegion.entries.filter { it != BodyRegion.CARDIO }.map { r -> r to week.count { s -> ExerciseCatalog[s.exerciseId]?.primary?.firstOrNull()?.region() == r } }
    val weights = measurements.filter { it.kind == MetricKind.WEIGHT.name }.sortedBy { it.takenAt }.takeLast(30)
    val prs = remember(sessions) { sessions.mapNotNull { s -> s.summaryJson?.let { runCatching { MyozaJson.decodeLenient(WorkoutSummary.serializer(), it) }.getOrNull() } }.flatMap { s -> s.personalRecords.map { it to s.date } }.take(6) }

    LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (sessions.isEmpty()) item { RmCard { EmptyState(stringResource(R.string.no_history_title), stringResource(R.string.no_history_body), icon = Icons.Rounded.Insights) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(stringResource(R.string.sessions), "${sessions.size}", Modifier.weight(1f))
                StatTile(stringResource(R.string.sets_7d), "${week.size}", Modifier.weight(1f))
                StatTile(stringResource(R.string.streak_weeks), "${weekStreak(sessions.map { LocalDate.parse(it.date) }, today)}", Modifier.weight(1f))
            }
        }
        item {
            RmCard {
                Overline(stringResource(R.string.consistency_12w))
                Spacer(Modifier.height(10.dp))
                ConsistencyGrid(sessions.map { it.date }.toSet(), today)
            }
        }
        item {
            RmCard {
                Overline(stringResource(R.string.sets_by_muscle_7d))
                Spacer(Modifier.height(12.dp))
                val prio = profile?.priorityRegions.orEmpty().toSet()
                BarList(byRegion.map { regionLabel(it.first) to it.second }, highlight = byRegion.filter { it.first in prio }.map { regionLabel(it.first) }.toSet())
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.priority_highlighted), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
        }
        if (weights.size >= 2) item {
            RmCard(onClick = { nav.navigate(Routes.BODY) }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) { Overline(stringResource(R.string.body_weight)); Text("${fmtKg(weights.last().value)} kg", style = Numerals.small, color = rm.textPrimary) }
                    val delta = weights.last().value - weights.first().value
                    Pill((if (delta >= 0) "+" else "") + fmtKg(delta) + " kg", color = rm.textSecondary)
                }
                Spacer(Modifier.height(10.dp))
                LineChart(weights.map { it.value }, Modifier.fillMaxWidth().height(120.dp), labels = listOf(fmtDate(weights.first().takenAt), fmtDate(weights.last().takenAt)))
            }
        }
        if (prs.isNotEmpty()) item {
            RmCard {
                Overline(stringResource(R.string.recent_records))
                prs.forEach { (id, date) ->
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EmojiEvents, null, tint = rm.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(c.texts.name(id, lang), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        Text(LocalDate.parse(date).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary)
                    }
                }
                Text(stringResource(R.string.records_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

fun fmtDate(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))

private fun weekStreak(dates: List<LocalDate>, today: LocalDate): Int {
    val weeks = dates.map { it.minusDays((it.dayOfWeek.value - 1).toLong()) }.toSet()
    var w = today.minusDays((today.dayOfWeek.value - 1).toLong())
    if (w !in weeks) w = w.minusWeeks(1)
    var n = 0
    while (w in weeks) { n++; w = w.minusWeeks(1) }
    return n
}

@Composable
private fun ConsistencyGrid(done: Set<String>, today: LocalDate) {
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks(11)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        (0 until 12).forEach { w ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { d ->
                    val date = monday.plusWeeks(w.toLong()).plusDays(d.toLong())
                    val future = date.isAfter(today)
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(3.dp)).background(when {
                        date.toString() in done -> rm.accent
                        future -> rm.surface
                        else -> rm.surfaceHigh
                    }))
                }
            }
        }
    }
}

@Composable
private fun ExerciseList(nav: NavHostController) {
    val c = LocalContainer.current
    val sets by c.sessions.allSets.collectAsState(initial = emptyList())
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val grouped = sets.filter { it.kind != SetKind.WARMUP.name }.groupBy { it.exerciseId }.entries.sortedByDescending { it.value.maxOf { s -> s.epochDay } }
    LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (grouped.isEmpty()) item { RmCard { EmptyState(stringResource(R.string.no_history_title), stringResource(R.string.no_history_body)) } }
        items(grouped, key = { it.key }) { (id, list) ->
            val best = list.filter { it.weightKg != null && it.reps > 0 }.maxOfOrNull { ProgressionEngine.estimatedOneRepMax(it.weightKg!!, it.reps) }
            val lastDay = list.maxOf { it.epochDay }
            val last = list.filter { it.epochDay == lastDay }
            RmCard(onClick = { nav.navigate(Routes.history(id)) }, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.texts.name(id, lang), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.last_time, last.joinToString("  ") { ltr("${fmtKg(it.weightKg)}×${it.reps}") }), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    best?.let { Column(horizontalAlignment = Alignment.End) { Text(fmtKg(it), style = Numerals.small, color = rm.accent); Text(stringResource(R.string.e1rm_est), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary) } }
                }
            }
        }
    }
}

@Composable
private fun HistoryList(nav: NavHostController) {
    val c = LocalContainer.current
    val sessions by c.sessions.completedSessions.collectAsState(initial = emptyList())
    LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sessions.isEmpty()) item { RmCard { EmptyState(stringResource(R.string.no_history_title), stringResource(R.string.no_history_body)) } }
        items(sessions, key = { it.sessionId }) { s ->
            RmCard(onClick = { nav.navigate(Routes.session(s.sessionId)) }, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.workoutName, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                        Text(LocalDate.parse(s.date).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${s.completedSets}/${s.plannedSets}", style = Numerals.small, color = rm.textPrimary)
                        Text(stringResource(R.string.minutes_short, s.durationMin), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
                    }
                }
            }
        }
    }
}

@Composable
fun ExerciseHistoryScreen(nav: NavHostController, exerciseId: String) {
    val c = LocalContainer.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val all by c.sessions.allSets.collectAsState(initial = emptyList())
    val sets = all.filter { it.exerciseId == exerciseId && it.kind != SetKind.WARMUP.name }
    val bySession = sets.groupBy { it.sessionId }.values.sortedBy { it.first().epochDay }
    val e1rm = bySession.mapNotNull { l -> l.filter { it.weightKg != null && it.reps > 0 }.maxOfOrNull { ProgressionEngine.estimatedOneRepMax(it.weightKg!!, it.reps) } }
    val top = bySession.mapNotNull { l -> l.mapNotNull { it.weightKg }.maxOrNull() }
    val machines = sets.mapNotNull { it.machineId }.distinct()
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(c.texts.name(exerciseId, lang), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (e1rm.size >= 2) item {
                RmCard {
                    Overline(stringResource(R.string.e1rm_trend))
                    LineChart(e1rm, Modifier.fillMaxWidth().height(150.dp).padding(top = 8.dp))
                    Text(stringResource(R.string.e1rm_disclaimer), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (top.size >= 2) item { RmCard { Overline(stringResource(R.string.top_set_weight)); LineChart(top, Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp), color = rm.info) } }
            if (machines.size > 1) item { Text(stringResource(R.string.multiple_machines_note), style = MaterialTheme.typography.bodySmall, color = rm.warning) }
            items(bySession.reversed(), key = { it.first().sessionId }) { l ->
                RmCard(onClick = { nav.navigate(Routes.session(l.first().sessionId)) }, padding = 14.dp) {
                    Text(LocalDate.ofEpochDay(l.first().epochDay).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                    l.forEachIndexed { i, s -> SetLine(i + 1, s) }
                }
            }
        }
    }
}

@Composable
private fun SetLine(n: Int, s: SetRecordEntity) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$n", style = MaterialTheme.typography.labelMedium, color = rm.textTertiary, modifier = Modifier.width(20.dp))
        Text("${fmtKg(s.weightKg)} kg × ${s.reps}", style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
        s.difficulty?.let { Pill("$it", color = rm.onAccent, background = rm.difficulty[it - 1]) }
        if (s.kind == SetKind.EXTRA.name) Pill(stringResource(R.string.extra), modifier = Modifier.padding(start = 4.dp))
    }
}

/** Session detail with editable history (edits are new events; nothing is overwritten silently). */
@Composable
fun SessionDetailScreen(nav: NavHostController, sessionId: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val state by c.sessions.observeState(sessionId).collectAsState(initial = null)
    var editing by remember { mutableStateOf<LoggedSet?>(null) }
    var deleting by remember { mutableStateOf<LoggedSet?>(null) }
    val s = state
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(s?.plan?.workoutName ?: "", onBack = { nav.popBackStack() }, actions = {
        IconButton(onClick = { scope.launch { c.reports.find("WORKOUT", sessionId)?.let { nav.navigate(Routes.report(it.id)) } } }) { Icon(Icons.AutoMirrored.Rounded.Assignment, stringResource(R.string.report_workout)) }
    }) }) { pad ->
        if (s == null) return@Scaffold
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SessionHeader(s) }
            s.exercises.forEach { ex ->
                val list = s.sets.filter { it.key == ex.key && it.endedAt != null }
                if (list.isEmpty()) return@forEach
                item(ex.key) {
                    RmCard(padding = 14.dp) {
                        Text(c.texts.name(ex.exerciseId, lang), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                        list.forEachIndexed { i, set ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { editing = set }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (set.kind == SetKind.WARMUP) "W" else "${i + 1}", style = MaterialTheme.typography.labelMedium, color = rm.textTertiary, modifier = Modifier.width(22.dp))
                                Text("${fmtKg(set.weightKg ?: set.plannedWeightKg)} kg × ${set.reps ?: "?"}", style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                                set.durationMs?.let { Text(fmtClock(it), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.padding(end = 8.dp)) }
                                set.avgHr?.let { Text("♥$it", style = MaterialTheme.typography.labelSmall, color = rm.danger, modifier = Modifier.padding(end = 8.dp)) }
                                set.difficulty?.let { Pill("$it", color = rm.onAccent, background = rm.difficulty[it - 1]) }
                                if (!set.confirmed) Pill(stringResource(R.string.unconfirmed), color = rm.warning)
                                if (set.discomfort != Discomfort.NONE) Icon(Icons.Rounded.HealthAndSafety, null, tint = rm.warning, modifier = Modifier.size(16.dp).padding(start = 4.dp))
                            }
                        }
                    }
                }
            }
            if (s.cardio.minutes != null) item {
                RmCard(padding = 14.dp) {
                    Text(stringResource(R.string.cycling), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(listOfNotNull(stringResource(R.string.minutes_short, s.cardio.minutes!!.toInt()), s.cardio.avgRpm?.let { "$it rpm" }, s.cardio.avgHr?.let { "♥ $it" }).joinToString(" · "), color = rm.textSecondary)
                }
            }
            if (s.notes.isNotEmpty()) item { RmCard { s.notes.forEach { Text(it, color = rm.textSecondary) } } }
        }
    }
    editing?.let { set ->
        EditSetDialog(set, onDismiss = { editing = null }, onSave = { reps, kg, d ->
            editing = null
            scope.launch {
                val cmd = c.workout.commands
                c.workout.dispatch { it.confirm(sessionId, set.setId, reps, kg, d, set.discomfort, set.notes) }
                @Suppress("UNUSED_VARIABLE") val unused = cmd
            }
        }, onDelete = { editing = null; deleting = set })
    }
    deleting?.let { set ->
        AlertDialog(onDismissRequest = { deleting = null }, containerColor = rm.surfaceRaised,
            title = { Text(stringResource(R.string.delete_set_q)) }, text = { Text(stringResource(R.string.delete_set_body)) },
            confirmButton = { TextButton(onClick = { deleting = null; scope.launch { c.workout.dispatch { it.deleteSet(sessionId, set.setId) } } }) { Text(stringResource(R.string.delete), color = rm.danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun SessionHeader(s: SessionState) {
    Column {
        Text(LocalDate.parse(s.plan.date).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(stringResource(R.string.sets), "${s.totalCompletedWorkingSets}/${s.exercises.sumOf { it.targets.size }}", Modifier.weight(1f))
            StatTile(stringResource(R.string.duration), fmtClock(s.elapsedMs(s.endedAt ?: s.startedAt)), Modifier.weight(1f))
            StatTile(stringResource(R.string.volume), fmtKg(s.sets.filter { it.kind != SetKind.WARMUP }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }), Modifier.weight(1f), unit = "kg")
        }
        Text(stringResource(R.string.tap_set_to_edit), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun EditSetDialog(set: LoggedSet, onDismiss: () -> Unit, onSave: (Int, Double?, Int?) -> Unit, onDelete: () -> Unit) {
    var reps by remember { mutableIntStateOf(set.reps ?: 0) }
    var kg by remember { mutableStateOf(set.weightKg ?: set.plannedWeightKg) }
    var diff by remember { mutableStateOf(set.difficulty) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = rm.surfaceRaised,
        title = { Text(stringResource(R.string.edit_set)) },
        text = {
            Column {
                Overline(stringResource(R.string.reps))
                BigStepper("$reps", "", { reps = (reps - 1).coerceAtLeast(0) }, { reps++ }, style = Numerals.medium)
                Overline(stringResource(R.string.weight_kg))
                BigStepper(fmtKg(kg), "kg", { kg = ((kg ?: 0.0) - 0.5).coerceAtLeast(0.0) }, { kg = (kg ?: 0.0) + 0.5 }, style = Numerals.medium)
                Spacer(Modifier.height(8.dp))
                DifficultySelector(diff, { diff = it }, compact = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(reps, kg, diff) }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = rm.danger) } },
    )
}
