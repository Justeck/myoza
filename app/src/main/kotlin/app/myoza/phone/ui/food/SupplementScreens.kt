package app.myoza.phone.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.nutrition.Nutrients
import app.myoza.domain.nutrition.Supplement
import app.myoza.phone.R
import app.myoza.phone.nutrition.Supplements
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Today's supplements/medications on the Food screen: only shown once the user has added something. */
@Composable
fun SupplementsCard(nav: NavHostController, day: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var mine by remember { mutableStateOf<List<Pair<String, Supplement>>>(emptyList()) }
    var taken by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(day, refresh) { mine = c.supplements.mine(); taken = c.supplements.takenToday(day) }
    if (mine.isEmpty()) return
    val plan by produceState<app.myoza.domain.model.ProgrammeDefinition?>(null) { value = c.programmes.current() }
    val date = LocalDate.parse(day)
    val training = plan?.schedule?.containsKey(date.dayOfWeek.value) == true
    val due = mine.filter { c.supplements.dueOn(it.second, date, training) || it.second.schedule == "AS_NEEDED" }
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Medication, null, tint = rm.accent); Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.supplements), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { nav.navigate(Routes.SUPPLEMENTS) }) { Text(stringResource(R.string.manage), color = rm.accent) }
        }
        due.forEach { (id, s) ->
            val done = id in taken
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !done) { scope.launch { c.supplements.take(id, s, day); refresh++ } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (done) rm.success else rm.textTertiary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
                    Text("${fmtAmount(s.dose)} ${s.doseUnit}" + (s.times.takeIf { it.isNotEmpty() }?.let { " · " + it.joinToString(", ") } ?: ""), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                }
            }
        }
    }
}

@Composable
fun evidenceColor(e: String): Color = when (e) { "A" -> rm.success; "B" -> rm.accentBright; "C" -> rm.warning; else -> rm.textTertiary }

@Composable
fun evidenceLabel(e: String) = stringResource(when (e) { "A" -> R.string.evidence_a; "B" -> R.string.evidence_b; "C" -> R.string.evidence_c; else -> R.string.evidence_d })

/** Manage supplements and custom medications; add from the evidence-graded catalogue or create your own. */
@Composable
fun SupplementsScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var mine by remember { mutableStateOf<List<Pair<String, Supplement>>>(emptyList()) }
    var editing by remember { mutableStateOf<Pair<String?, Supplement>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) { mine = c.supplements.mine() }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.supplements), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mine.isNotEmpty()) item { Overline(stringResource(R.string.my_supplements)) }
            items(mine, key = { it.first }) { (id, s) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.surfaceRaised).clickable { editing = id to s }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (s.kind == "MEDICATION") Icons.Rounded.Medication else Icons.Rounded.Spa, null, tint = rm.accent); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
                        Text("${fmtAmount(s.dose)} ${s.doseUnit} · ${scheduleLabel(s.schedule)}" + if (s.reminders) " · ${stringResource(R.string.reminders_on)}" else "", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    SecondaryButton(stringResource(R.string.custom_supplement), { editing = null to Supplement(Forks.newId(ContentKind.SUPPLEMENT), "", dose = 1.0, doseUnit = "capsule") }, Modifier.weight(1f), height = 44.dp)
                    SecondaryButton(stringResource(R.string.custom_medication), { editing = null to Supplement(Forks.newId(ContentKind.MEDICATION), "", kind = "MEDICATION", dose = 1.0, doseUnit = "dose") }, Modifier.weight(1f), height = 44.dp)
                }
            }
            item { Overline(stringResource(R.string.supplement_catalogue)); Text(stringResource(R.string.evidence_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
            items(c.supplements.catalogue.items, key = { "cat-" + it.id }) { item ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.surface).clickable {
                    editing = null to Supplement(Forks.newId(ContentKind.SUPPLEMENT), item.name, dose = item.dose, doseUnit = item.unit, catalogueId = item.id,
                        perDose = Nutrients(item.perDose).takeIf { it.values.isNotEmpty() }, note = item.timing)
                }.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.name, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        Pill(evidenceLabel(item.evidence), color = evidenceColor(item.evidence))
                    }
                    Text(item.use, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    Text("${item.range} · ${item.timing}", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                    if (item.caution.isNotBlank()) Text(item.caution, style = MaterialTheme.typography.bodySmall, color = rm.warning)
                }
            }
            item { Text(stringResource(R.string.supplement_disclaimer), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    editing?.let { (id, s) -> SupplementEditSheet(id, s, onDismiss = { editing = null }, onSaved = { editing = null; refresh++ }) }
}

@Composable
private fun scheduleLabel(s: String) = stringResource(when (s) {
    "TRAINING_DAYS" -> R.string.sched_training; "REST_DAYS" -> R.string.sched_rest; "WEEKDAYS" -> R.string.sched_weekdays; "AS_NEEDED" -> R.string.sched_as_needed; else -> R.string.sched_daily
})

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupplementEditSheet(libraryId: String?, initial: Supplement, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial.name) }
    var dose by remember { mutableStateOf(fmtAmount(initial.dose)) }
    var unit by remember { mutableStateOf(initial.doseUnit) }
    var schedule by remember { mutableStateOf(initial.schedule) }
    var days by remember { mutableStateOf(initial.weekdays) }
    var times by remember { mutableStateOf(initial.times.joinToString(", ")) }
    var reminders by remember { mutableStateOf(initial.reminders) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        LazyColumn(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(if (initial.kind == "MEDICATION") stringResource(R.string.custom_medication) else stringResource(R.string.supplement), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary) }
            item { OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dose, { dose = it.take(7) }, label = { Text(stringResource(R.string.dose)) }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(unit, { unit = it.take(16) }, label = { Text(stringResource(R.string.unit)) }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
            item {
                Overline(stringResource(R.string.when_label))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("DAILY", "TRAINING_DAYS", "REST_DAYS", "WEEKDAYS", "AS_NEEDED").forEach { k -> SelectPill(scheduleLabel(k), schedule == k, { schedule = k }) }
                }
                if (schedule == "WEEKDAYS") Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, l -> SelectPill(l, (i + 1) in days, { days = if ((i + 1) in days) days - (i + 1) else days + (i + 1) }) }
                }
            }
            item { OutlinedTextField(times, { times = it.take(40) }, label = { Text(stringResource(R.string.times_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { SettingRow(stringResource(R.string.remind_me), trailing = { RmSwitch(reminders) { reminders = it } }) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (libraryId != null) SecondaryButton(stringResource(R.string.delete), { scope.launch { c.supplements.delete(libraryId); onSaved() } }, Modifier.weight(1f), danger = true)
                    PrimaryButton(stringResource(R.string.save), {
                        scope.launch {
                            val parsedTimes = times.split(',', ' ').map { it.trim() }.filter { Regex("^\\d{1,2}:\\d{2}$").matches(it) }.map { if (it.length == 4) "0$it" else it }
                            val s = initial.copy(name = name.trim(), dose = dose.replace(',', '.').toDoubleOrNull() ?: initial.dose, doseUnit = unit.trim(), schedule = schedule,
                                weekdays = days, times = parsedTimes, reminders = reminders && parsedTimes.isNotEmpty())
                            c.supplements.save(libraryId ?: initial.id, s)
                            onSaved()
                        }
                    }, Modifier.weight(1f), enabled = name.isNotBlank(), height = 52.dp)
                }
            }
        }
    }
}
