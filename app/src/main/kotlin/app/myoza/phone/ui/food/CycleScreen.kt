package app.myoza.phone.ui.food

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.cycle.*
import androidx.health.connect.client.PermissionController
import app.myoza.phone.R
import app.myoza.phone.health.HealthManager
import app.myoza.phone.nutrition.FoodModules
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

// ---------------------------------------------------------------------------------------------- shared helpers

@Composable
private fun cycleData(): CycleData {
    val c = LocalContainer.current
    LaunchedEffect(Unit) { c.foodModules.cycleData() } // migrates the earlier format on first open
    val d by remember { c.foodModules.observeCycle() }.collectAsState(initial = null)
    return d ?: CycleData()
}

@Composable
fun cycleError(r: Edit.Reason): String = stringResource(when (r) {
    Edit.Reason.FUTURE -> R.string.cycle_err_future
    Edit.Reason.OVERLAP -> R.string.cycle_err_overlap
    Edit.Reason.TOO_LONG -> R.string.cycle_err_long
    Edit.Reason.END_BEFORE_START -> R.string.cycle_err_order
    Edit.Reason.NOT_FOUND -> R.string.cycle_err_none
})

@Composable
private fun phaseName(p: Phase) = stringResource(when (p) {
    Phase.MENSTRUAL -> R.string.phase_name_menstrual; Phase.FOLLICULAR -> R.string.phase_name_follicular
    Phase.OVULATION -> R.string.phase_name_ovulation; Phase.LUTEAL -> R.string.phase_name_luteal
})

@Composable
private fun phaseTip(p: Phase) = stringResource(when (p) {
    Phase.MENSTRUAL -> R.string.phase_menstrual; Phase.FOLLICULAR -> R.string.phase_follicular
    Phase.OVULATION -> R.string.phase_ovulation; Phase.LUTEAL -> R.string.phase_luteal
})

@Composable
private fun headline(s: CycleStatus) =
    if (s.inPeriod) stringResource(R.string.cycle_period_day, s.periodDay ?: s.day) else stringResource(R.string.cycle_day_x, s.day, s.avgCycle)

@Composable
private fun nextLine(s: CycleStatus): String? = when {
    s.inPeriod -> null
    s.daysUntilNext > 0 -> pluralStringResource(R.plurals.cycle_next_in, s.daysUntilNext, s.daysUntilNext)
    s.daysUntilNext == 0 -> stringResource(R.string.cycle_expected_today)
    else -> pluralStringResource(R.plurals.cycle_late, -s.daysUntilNext, -s.daysUntilNext)
}

@Composable
private fun flowLabel(f: Flow?) = stringResource(when (f) {
    null -> R.string.flow_none; Flow.SPOTTING -> R.string.flow_spotting; Flow.LIGHT -> R.string.flow_light
    Flow.MEDIUM -> R.string.flow_medium; Flow.HEAVY -> R.string.flow_heavy
})

@Composable
fun symptomLabel(s: Symptom) = stringResource(when (s) {
    Symptom.CRAMPS -> R.string.symptom_cramps; Symptom.HEADACHE -> R.string.symptom_headache; Symptom.BLOATING -> R.string.symptom_bloating
    Symptom.BREAST_TENDERNESS -> R.string.symptom_breast_tenderness; Symptom.BACK_PAIN -> R.string.symptom_back_pain; Symptom.ACNE -> R.string.symptom_acne
    Symptom.FATIGUE -> R.string.symptom_fatigue; Symptom.CRAVINGS -> R.string.symptom_cravings; Symptom.MOOD_SWINGS -> R.string.symptom_mood_swings
    Symptom.ANXIETY -> R.string.symptom_anxiety; Symptom.IRRITABILITY -> R.string.symptom_irritability; Symptom.POOR_SLEEP -> R.string.symptom_poor_sleep
    Symptom.NAUSEA -> R.string.symptom_nausea; Symptom.DIGESTION -> R.string.symptom_digestion
})

private val shortDate: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun LocalDate.utcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.utcDate() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Material date picker limited to today and earlier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastDatePicker(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.utcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.utcDate().isAfter(today)
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onPick(it.utcDate()) }; onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state) }
}

/** "Today / Yesterday / Pick a date" chooser used for period start and end. */
@Composable
private fun WhenDialog(title: String, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    if (picking) { PastDatePicker(LocalDate.now(), { onPick(it) }, onDismiss); return }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = rm.surfaceRaised,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(stringResource(R.string.cycle_today), { onPick(LocalDate.now()); onDismiss() }, Modifier.fillMaxWidth(), height = 52.dp)
                SecondaryButton(stringResource(R.string.cycle_yesterday), { onPick(LocalDate.now().minusDays(1)); onDismiss() }, Modifier.fillMaxWidth())
                SecondaryButton(stringResource(R.string.cycle_pick_date), { picking = true }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------------------------------------------------------------------------------------- Food tab card

/** Compact card on the Food tab: where you are, one main action, undo, and a way into the full screen. */
@Composable
fun CycleCard(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val data = cycleData()
    val today = LocalDate.now()
    val s = remember(data) { CycleTracker.status(data, today) }
    var ask by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    var message by remember { mutableStateOf<Pair<String, CycleData?>?>(null) }
    LaunchedEffect(message) { if (message != null) { delay(8_000); message = null } }
    val msgStart = stringResource(R.string.cycle_logged_start)
    val msgEnd = stringResource(R.string.cycle_logged_end)
    val errors = Edit.Reason.entries.associateWith { cycleError(it) }

    fun apply(e: Edit, okMsg: String) {
        when (e) {
            is Edit.Ok -> { val before = data; scope.launch { c.foodModules.saveCycle(e.data) }; message = okMsg to before }
            is Edit.Rejected -> message = errors.getValue(e.reason) to null
        }
    }

    RmCard(onClick = { nav.navigate(Routes.CYCLE) }) {
        Overline(stringResource(R.string.module_cycle))
        if (s == null) {
            Text(stringResource(R.string.cycle_setup), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
        } else {
            Text(headline(s), style = MaterialTheme.typography.titleMedium, color = if (s.inPeriod) rm.danger else rm.textPrimary, modifier = Modifier.padding(top = 4.dp))
            Text(phaseName(s.phase) + (nextLine(s)?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
            if (s.askEnd) Text(stringResource(R.string.cycle_did_it_end), style = MaterialTheme.typography.bodySmall, color = rm.warning, modifier = Modifier.padding(top = 4.dp))
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                s == null -> PrimaryButton(stringResource(R.string.cycle_log_start), { ask = true }, Modifier.weight(1f), height = 52.dp)
                s.inPeriod || s.askEnd -> SecondaryButton(stringResource(R.string.cycle_period_ended), { ask = false }, Modifier.weight(1f))
                else -> SecondaryButton(stringResource(R.string.cycle_period_started), { ask = true }, Modifier.weight(1f))
            }
            SecondaryButton(stringResource(R.string.cycle_open), { nav.navigate(Routes.CYCLE) }, Modifier.weight(1f))
        }
        message?.let { (text, undo) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text, style = MaterialTheme.typography.bodySmall, color = if (undo == null) rm.warning else rm.textSecondary, modifier = Modifier.weight(1f))
                if (undo != null) TextButton(onClick = { scope.launch { c.foodModules.saveCycle(undo) }; message = null }) { Text(stringResource(R.string.cycle_undo), color = rm.accent) }
            }
        }
    }
    when (ask) {
        true -> WhenDialog(stringResource(R.string.cycle_when_started), { apply(CycleTracker.startPeriod(data, it, LocalDate.now()), msgStart) }, { ask = null })
        false -> WhenDialog(stringResource(R.string.cycle_when_ended), { apply(CycleTracker.endPeriod(data, it, LocalDate.now()), msgEnd) }, { ask = null })
        null -> {}
    }
}

// ---------------------------------------------------------------------------------------------- full screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val data = cycleData()
    val today = LocalDate.now()
    val s = remember(data) { CycleTracker.status(data, today) }
    val stats = remember(data) { CycleTracker.stats(data) }
    val snack = remember { SnackbarHostState() }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var dayOpen by remember { mutableStateOf<LocalDate?>(null) }
    var ask by remember { mutableStateOf<Boolean?>(null) }
    var editing by remember { mutableStateOf<Period?>(null) }
    var deleting by remember { mutableStateOf<Period?>(null) }
    var deleteAll by remember { mutableStateOf(false) }
    val undoLabel = stringResource(R.string.cycle_undo)
    val errors = Edit.Reason.entries.associateWith { cycleError(it) }
    val msgStart = stringResource(R.string.cycle_logged_start)
    val msgEnd = stringResource(R.string.cycle_logged_end)
    val msgRemoved = stringResource(R.string.cycle_removed)
    val ctx = LocalContext.current
    val hcAvailable = remember { c.healthManager.status() == HealthManager.Status.AVAILABLE }
    var hcConnected by remember { mutableStateOf(false) }
    var hcPerms by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importing by remember { mutableStateOf(false) }
    fun runImport(silent: Boolean) {
        if (importing) return
        importing = true
        scope.launch {
            val r = runCatching { c.foodModules.importCycleFromHealth() }.getOrNull()
            importing = false
            val res = ctx.resources
            val text = when {
                r == null -> res.getString(R.string.cycle_hc_denied)
                r.periodsAdded + r.daysAdded == 0 -> res.getString(R.string.cycle_hc_nothing)
                else -> listOfNotNull(
                    r.periodsAdded.takeIf { it > 0 }?.let { res.getQuantityString(R.plurals.cycle_hc_imported, it, it) },
                    r.daysAdded.takeIf { it > 0 }?.let { res.getQuantityString(R.plurals.cycle_hc_days, it, it) },
                ).joinToString(" · ")
            }
            if (!silent || (r != null && r.periodsAdded + r.daysAdded > 0)) { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(text, duration = SnackbarDuration.Long) }
        }
    }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { g ->
        hcConnected = hcPerms.any { it in g }
        if (hcConnected) runImport(false) else scope.launch {
            snack.currentSnackbarData?.dismiss()
            if (snack.showSnackbar(ctx.getString(R.string.cycle_hc_denied), ctx.getString(R.string.cycle_hc_open), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed)
                runCatching { ctx.startActivity(androidx.health.connect.client.HealthConnectClient.getHealthConnectManageDataIntent(ctx)) }
        }
    }
    LaunchedEffect(Unit) {
        if (hcAvailable) {
            hcPerms = c.healthManager.cyclePermissions()
            hcConnected = c.healthManager.hasCyclePermission()
            if (hcConnected) runImport(true)
        }
    }

    fun save(new: CycleData, msg: String? = null) {
        val before = data
        scope.launch {
            c.foodModules.saveCycle(new)
            if (msg != null) {
                snack.currentSnackbarData?.dismiss()
                if (snack.showSnackbar(msg, undoLabel, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) c.foodModules.saveCycle(before)
            }
        }
    }
    fun apply(e: Edit, msg: String): Boolean = when (e) {
        is Edit.Ok -> { save(e.data, msg); true }
        is Edit.Rejected -> { scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(errors.getValue(e.reason)) }; false }
    }
    fun settings(f: (CycleSettings) -> CycleSettings) = save(data.copy(settings = f(data.settings)))

    Scaffold(containerColor = rm.background, snackbarHost = { SnackbarHost(snack) }, topBar = { RmTopBar(stringResource(R.string.cycle_title), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Status
            item("status") {
                RmCard(highlight = s?.inPeriod == true) {
                    if (s == null) {
                        Text(stringResource(R.string.cycle_setup), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
                        PrimaryButton(stringResource(R.string.cycle_log_start), { ask = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
                    } else {
                        Overline(phaseName(s.phase), color = if (s.inPeriod) rm.danger else rm.accent)
                        Text(headline(s), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = rm.textPrimary, modifier = Modifier.padding(top = 4.dp))
                        nextLine(s)?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = if (s.daysUntilNext < 0) rm.warning else rm.textSecondary) }
                        if (s.askEnd) Text(stringResource(R.string.cycle_did_it_end), style = MaterialTheme.typography.bodyMedium, color = rm.warning, modifier = Modifier.padding(top = 6.dp))
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (s.inPeriod || s.askEnd) PrimaryButton(stringResource(R.string.cycle_period_ended), { ask = false }, Modifier.weight(1f), height = 52.dp)
                            else PrimaryButton(stringResource(R.string.cycle_period_started), { ask = true }, Modifier.weight(1f), height = 52.dp)
                            SecondaryButton(stringResource(R.string.cycle_today), { dayOpen = today }, Modifier.weight(1f), icon = Icons.Rounded.Edit)
                        }
                    }
                }
            }
            // Calendar
            item("calendar") {
                RmCard(padding = 14.dp) {
                    Overline(stringResource(R.string.cycle_calendar))
                    CycleCalendar(data, month, today, { month = it }, { dayOpen = it })
                    Legend(data.settings.showFertile)
                    Text(stringResource(R.string.cycle_tap_day), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
                }
            }
            // Phase tips
            if (s != null && data.settings.phaseTips) item("tips") {
                RmCard {
                    Overline(stringResource(R.string.cycle_this_phase))
                    Text(phaseTip(s.phase), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.padding(top = 4.dp))
                    Text(stringResource(R.string.cycle_tips_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
                }
            }
            // Insights
            item("insights") {
                RmCard {
                    Overline(stringResource(R.string.cycle_insights))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(stringResource(R.string.cycle_avg_cycle), stats.avgCycle.toString(), Modifier.weight(1f), unit = stringResource(R.string.cycle_days))
                        StatTile(stringResource(R.string.cycle_avg_period), stats.avgPeriod.toString(), Modifier.weight(1f), unit = stringResource(R.string.cycle_days))
                    }
                    val v = stats.variation
                    Text(
                        when { v == null -> stringResource(R.string.cycle_need_more); v <= 7 -> stringResource(R.string.cycle_regular, maxOf(v, 1)); else -> stringResource(R.string.cycle_irregular, v) },
                        style = MaterialTheme.typography.bodyMedium, color = if (v != null && v > 7) rm.warning else rm.textSecondary, modifier = Modifier.padding(top = 10.dp),
                    )
                    val common = CycleTracker.commonSymptoms(data)
                    if (common.isNotEmpty()) Text(stringResource(R.string.cycle_common_symptoms, common.map { symptomLabel(it.first) }.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
            }
            // History
            item("history") {
                RmCard {
                    Overline(stringResource(R.string.cycle_history))
                    val ps = data.periods.sortedByDescending { it.start }
                    if (ps.isEmpty()) Text(stringResource(R.string.cycle_no_history), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
                    ps.forEachIndexed { i, p ->
                        val next = ps.getOrNull(i - 1)
                        HistoryRow(p, next, { editing = p }, { deleting = p })
                    }
                }
            }
            // Health Connect import
            if (hcAvailable) item("health") {
                RmCard {
                    Overline(stringResource(R.string.cycle_hc_title))
                    Text(stringResource(if (hcConnected) R.string.cycle_hc_connected else R.string.cycle_hc_body), style = MaterialTheme.typography.bodyMedium,
                        color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
                    data.lastImportAt?.let { at ->
                        Text(stringResource(R.string.cycle_hc_last, Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT))),
                            style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (hcConnected) SecondaryButton(stringResource(R.string.cycle_hc_import_again), { runImport(false) }, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !importing)
                    else PrimaryButton(stringResource(R.string.cycle_hc_import), { if (hcPerms.isNotEmpty()) hcLauncher.launch(hcPerms) }, Modifier.fillMaxWidth().padding(top = 10.dp), height = 52.dp, enabled = !importing)
                }
            }
            // Settings
            item("settings") { CycleSettingsCard(data.settings, ::settings, onDeleteAll = { deleteAll = true }, onTurnOff = {
                scope.launch { c.settings.update { it.copy(foodModules = it.foodModules - FoodModules.CYCLE) }; nav.popBackStack() }
            }) }
            item("privacy") { Text(stringResource(R.string.cycle_privacy), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) }
        }
    }

    when (ask) {
        true -> WhenDialog(stringResource(R.string.cycle_when_started), { apply(CycleTracker.startPeriod(data, it, LocalDate.now()), msgStart) }, { ask = null })
        false -> WhenDialog(stringResource(R.string.cycle_when_ended), { apply(CycleTracker.endPeriod(data, it, LocalDate.now()), msgEnd) }, { ask = null })
        null -> {}
    }
    dayOpen?.let { date ->
        DaySheet(data, date, today,
            onSave = { save(CycleTracker.setDay(data, it)) },
            onStart = { apply(CycleTracker.startPeriod(data, date, today), msgStart) },
            onEnd = { apply(CycleTracker.endPeriod(data, date, today), msgEnd) },
            onRemove = { p -> save(CycleTracker.deletePeriod(data, p.start), msgRemoved); dayOpen = null },
            onDismiss = { dayOpen = null })
    }
    editing?.let { p -> EditPeriodDialog(p, { start, end -> if (apply(CycleTracker.editPeriod(data, p.start, start, end, LocalDate.now()), msgStart)) editing = null }, { editing = null }) }
    deleting?.let { p ->
        AlertDialog(onDismissRequest = { deleting = null }, containerColor = rm.surfaceRaised,
            title = { Text(stringResource(R.string.cycle_delete_confirm)) },
            text = { Text(LocalDate.parse(p.start).format(shortDate)) },
            confirmButton = { TextButton(onClick = { save(CycleTracker.deletePeriod(data, p.start), msgRemoved); deleting = null }) { Text(stringResource(R.string.delete), color = rm.danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } })
    }
    if (deleteAll) AlertDialog(onDismissRequest = { deleteAll = false }, containerColor = rm.surfaceRaised,
        title = { Text(stringResource(R.string.cycle_delete_all)) },
        text = { Text(stringResource(R.string.cycle_delete_all_confirm)) },
        confirmButton = { TextButton(onClick = { scope.launch { c.foodModules.deleteCycleData() }; deleteAll = false }) { Text(stringResource(R.string.delete), color = rm.danger) } },
        dismissButton = { TextButton(onClick = { deleteAll = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun HistoryRow(p: Period, nextNewer: Period?, onEdit: () -> Unit, onDelete: () -> Unit) {
    val start = p.startDate
    val title = p.endDate?.let { stringResource(R.string.cycle_history_range, start.format(shortDate), it.format(shortDate)) }
        ?: stringResource(R.string.cycle_history_ongoing, start.format(shortDate))
    val len = p.endDate?.let { ChronoUnit.DAYS.between(start, it).toInt() + 1 }
    val cycle = nextNewer?.let { ChronoUnit.DAYS.between(start, it.startDate).toInt() }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
            val parts = listOfNotNull(len?.let { pluralStringResource(R.plurals.cycle_n_days, it, it) },
                cycle?.let { stringResource(R.string.cycle_length_x, pluralStringResource(R.plurals.cycle_n_days, it, it)) },
                p.source?.let { stringResource(R.string.cycle_from_hc) })
            if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
        }
        IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, stringResource(R.string.cycle_edit), tint = rm.textSecondary) }
        IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = rm.textSecondary) }
    }
}

@Composable
private fun Legend(fertile: Boolean) {
    @Composable fun item(color: Color, outline: Boolean, label: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).then(if (outline) Modifier.border(1.5.dp, color, CircleShape) else Modifier.background(color)))
            Spacer(Modifier.width(5.dp)); Text(label, style = MaterialTheme.typography.labelSmall, color = rm.textSecondary)
        }
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item(rm.danger, false, stringResource(R.string.cycle_legend_period))
        item(rm.danger, true, stringResource(R.string.cycle_legend_expected))
        if (fertile) { item(rm.info.copy(alpha = 0.35f), false, stringResource(R.string.cycle_legend_fertile)); item(rm.info, false, stringResource(R.string.cycle_legend_ovulation)) }
    }
}

@Composable
private fun CycleCalendar(data: CycleData, month: YearMonth, today: LocalDate, onMonth: (YearMonth) -> Unit, onDay: (LocalDate) -> Unit) {
    val locale = Locale.getDefault()
    val firstDow = WeekFields.of(locale).firstDayOfWeek
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMonth(month.minusMonths(1)) }) { Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.cycle_prev_month)) }
        Text(month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.uppercase() } + " " + month.year,
            style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { onMonth(month.plusMonths(1)) }) { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cycle_next_month)) }
    }
    Row(Modifier.fillMaxWidth()) {
        (0 until 7).forEach { i ->
            Text(firstDow.plus(i.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, locale), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    val first = month.atDay(1)
    val lead = (first.dayOfWeek.value - firstDow.value + 7) % 7
    val cells = lead + month.lengthOfMonth()
    val logged = remember(data) { data.days.map { it.date }.toSet() }
    val kinds = remember(data, month, today) { (1..month.lengthOfMonth()).associateWith { CycleTracker.dayKind(data, month.atDay(it), today) } }
    (0 until (cells + 6) / 7).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { col ->
                val n = row * 7 + col - lead + 1
                Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                    if (n in 1..month.lengthOfMonth()) {
                        val date = month.atDay(n)
                        val kind = kinds.getValue(n)
                        val (bg, fg) = when (kind) {
                            DayKind.PERIOD -> rm.danger to Color.White
                            DayKind.OVULATION -> rm.info to Color.White
                            DayKind.FERTILE -> rm.info.copy(alpha = 0.22f) to rm.textPrimary
                            else -> Color.Transparent to (if (date.isAfter(today)) rm.textTertiary else rm.textPrimary)
                        }
                        Box(
                            Modifier.fillMaxSize().clip(CircleShape).background(bg)
                                .then(if (kind == DayKind.PREDICTED_PERIOD) Modifier.border(1.5.dp, rm.danger, CircleShape) else Modifier)
                                .then(if (date == today) Modifier.border(2.dp, rm.accent, CircleShape) else Modifier)
                                .clickable { onDay(date) }
                                .semantics { contentDescription = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(n.toString(), style = MaterialTheme.typography.bodyMedium, color = fg, fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal)
                            if (date.toString() in logged) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp).clip(CircleShape).background(if (kind == DayKind.PERIOD) Color.White else rm.accent))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DaySheet(
    data: CycleData, date: LocalDate, today: LocalDate,
    onSave: (DayLog) -> Unit, onStart: () -> Unit, onEnd: () -> Unit, onRemove: (Period) -> Unit, onDismiss: () -> Unit,
) {
    val log = CycleTracker.day(data, date)
    var note by remember(date) { mutableStateOf(log.note) }
    val future = date.isAfter(today)
    val inPeriod = CycleTracker.dayKind(data, date, today) == DayKind.PERIOD
    val period = data.periods.sortedBy { it.start }.lastOrNull { !it.startDate.isAfter(date) }
    val canEnd = !future && period != null && ChronoUnit.DAYS.between(period.startDate, date) in 0..(CycleTracker.MAX_PERIOD_DAYS - 1).toLong() &&
        (period.end == null || period.end != date.toString())
    fun close() { if (note != log.note) onSave(CycleTracker.day(data, date).copy(note = note)); onDismiss() }
    ModalBottomSheet(onDismissRequest = ::close, containerColor = rm.surfaceRaised) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
            if (inPeriod && period != null) Pill(stringResource(R.string.cycle_period_day, ChronoUnit.DAYS.between(period.startDate, date).toInt() + 1), color = Color.White, background = rm.danger)
            if (future) { Text(stringResource(R.string.cycle_future_day), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary); return@Column }
            // Period dates
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!inPeriod) SecondaryButton(stringResource(R.string.cycle_start_here), onStart, height = 44.dp)
                if (canEnd) SecondaryButton(stringResource(R.string.cycle_end_here), onEnd, height = 44.dp)
                if (inPeriod && period != null) SecondaryButton(stringResource(R.string.cycle_remove_period), { onRemove(period) }, height = 44.dp, danger = true)
            }
            // Flow
            Overline(stringResource(R.string.cycle_flow))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf<Flow?>(null) + Flow.entries).forEach { f -> SelectPill(flowLabel(f), log.flow == f, { onSave(log.copy(flow = f, note = note)) }) }
            }
            // Symptoms
            Overline(stringResource(R.string.cycle_symptoms))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Symptom.entries.forEach { sym ->
                    val on = sym in log.symptoms
                    FilterChip(selected = on, onClick = { onSave(log.copy(symptoms = if (on) log.symptoms - sym else log.symptoms + sym, note = note)) }, label = { Text(symptomLabel(sym)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = rm.accent, selectedLabelColor = rm.onAccent, labelColor = rm.textSecondary))
                }
            }
            // Energy
            Overline(stringResource(R.string.cycle_energy))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..5).forEach { e -> SelectPill(e.toString(), log.energy == e, { onSave(log.copy(energy = if (log.energy == e) null else e, note = note)) }) }
            }
            Text(stringResource(R.string.cycle_energy_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.cycle_note)) }, minLines = 2)
            PrimaryButton(stringResource(R.string.close), ::close, Modifier.fillMaxWidth(), height = 52.dp)
        }
    }
}

@Composable
private fun EditPeriodDialog(p: Period, onSave: (LocalDate, LocalDate?) -> Unit, onDismiss: () -> Unit) {
    var start by remember { mutableStateOf(p.startDate) }
    var end by remember { mutableStateOf(p.endDate) }
    var picking by remember { mutableStateOf(0) } // 1 = start, 2 = end
    when (picking) {
        1 -> { PastDatePicker(start, { start = it }, { picking = 0 }); return }
        2 -> { PastDatePicker(end ?: start, { end = it }, { picking = 0 }); return }
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = rm.surfaceRaised,
        title = { Text(stringResource(R.string.cycle_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow(stringResource(R.string.cycle_first_day), start.format(shortDate), onClick = { picking = 1 })
                SettingRow(stringResource(R.string.cycle_last_day), end?.format(shortDate) ?: stringResource(R.string.cycle_ongoing), onClick = { picking = 2 })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.cycle_ongoing), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                    RmSwitch(end == null) { on -> end = if (on) null else start.plusDays(4).coerceAtMost(LocalDate.now()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(start, end) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun LocalDate.coerceAtMost(max: LocalDate) = if (isAfter(max)) max else this

@Composable
private fun CycleSettingsCard(s: CycleSettings, update: ((CycleSettings) -> CycleSettings) -> Unit, onDeleteAll: () -> Unit, onTurnOff: () -> Unit) {
    RmCard {
        Overline(stringResource(R.string.cycle_settings))
        LengthRow(stringResource(R.string.cycle_typical_cycle), s.typicalCycle, 21..45) { v -> update { it.copy(typicalCycle = v) } }
        LengthRow(stringResource(R.string.cycle_typical_period), s.typicalPeriod, 2..10) { v -> update { it.copy(typicalPeriod = v) } }
        Text(stringResource(R.string.cycle_typical_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.cycle_reminder), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
        Row(Modifier.padding(top = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 1, 2, 3).forEach { d ->
                SelectPill(if (d == 0) stringResource(R.string.cycle_reminder_off) else stringResource(R.string.cycle_reminder_days, d), s.reminderDays == d, { update { it.copy(reminderDays = d) } })
            }
        }
        SettingRow(stringResource(R.string.cycle_show_fertile), stringResource(R.string.cycle_show_fertile_body), trailing = { RmSwitch(s.showFertile) { v -> update { it.copy(showFertile = v) } } })
        SettingRow(stringResource(R.string.cycle_phase_tips), stringResource(R.string.cycle_phase_tips_body), trailing = { RmSwitch(s.phaseTips) { v -> update { it.copy(phaseTips = v) } } })
        SettingRow(stringResource(R.string.cycle_coach_sees), stringResource(R.string.cycle_coach_sees_body), trailing = { RmSwitch(s.coachSees) { v -> update { it.copy(coachSees = v) } } })
        SettingRow(stringResource(R.string.cycle_turn_off), stringResource(R.string.cycle_turn_off_body), onClick = onTurnOff)
        SecondaryButton(stringResource(R.string.cycle_delete_all), onDeleteAll, Modifier.fillMaxWidth().padding(top = 8.dp), danger = true)
    }
}

@Composable
private fun LengthRow(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
        RoundIconButton(Icons.Rounded.Remove, "-", size = 40.dp) { onChange((value - 1).coerceIn(range)) }
        Text(pluralStringResource(R.plurals.cycle_n_days, value, value), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary,
            modifier = Modifier.widthIn(min = 76.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RoundIconButton(Icons.Rounded.Add, "+", size = 40.dp) { onChange((value + 1).coerceIn(range)) }
    }
}
