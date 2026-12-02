package app.myoza.phone.ui.coach

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.connect.ParsedImport
import app.myoza.domain.connect.MyozaBundle
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.model.ProgrammeExercise
import app.myoza.domain.programme.*
import app.myoza.phone.R
import app.myoza.phone.ai.CoachContext
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun ProgrammeScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val p by c.programmes.active.collectAsState(initial = null)
    val versions by c.programmes.versions.collectAsState(initial = emptyList())
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var edit by remember { mutableStateOf<Pair<String, ProgrammeExercise>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.programme), onBack = { nav.popBackStack() }, actions = {
        if (p != null) app.myoza.phone.ui.library.ShareAction(app.myoza.domain.content.ContentKind.PROGRAMME, p!!.name) {
            c.programmes.current()?.let { p -> app.myoza.domain.content.Payloads.encode(p) }
        }
    }) }) { pad ->
        val prog = p
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (prog == null) { item { EmptyState(stringResource(R.string.no_programme_title), stringResource(R.string.no_programme_body), action = stringResource(R.string.set_up_now), onAction = { nav.navigate(Routes.ONBOARDING) }) }; return@LazyColumn }
            item {
                Text(prog.name, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
                Text(stringResource(R.string.version_x, prog.version) + " · " + prog.schedule.entries.sortedBy { it.key }.joinToString(" ") { "${CoachContext.dayName(it.key)}·${it.value}" }, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                message?.let { Text(it, color = rm.warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
            prog.workouts.forEach { w ->
                item(w.id) {
                    RmCard(padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${w.id} · ${w.name}", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                            // "Make it mine": an independent copy in My library (start it any day, edit, share); the programme is unchanged.
                            IconButton(onClick = { scope.launch {
                                val id = app.myoza.domain.content.Forks.newId(app.myoza.domain.content.ContentKind.WORKOUT)
                                val copy = app.myoza.domain.content.Forks.workout(w, id, "")
                                c.library.save(id, app.myoza.domain.content.ContentKind.WORKOUT, "${prog.name} · ${w.name}", app.myoza.domain.content.Payloads.encode(copy), originId = prog.id, originVersion = prog.version.toString())
                                nav.navigate(Routes.libraryItem(id))
                            } }) { Icon(Icons.Rounded.EditNote, stringResource(R.string.make_it_mine), tint = rm.textSecondary) }
                        }
                        Text(stringResource(R.string.est_minutes_x, SessionEstimator.liftingMinutes(w)), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                        w.exercises.forEach { e ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { edit = w.id to e }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                                Text(ltr("${e.sets}×${e.repMin}–${e.repMax} · ${e.restSec}s"), style = MaterialTheme.typography.labelMedium, color = rm.textSecondary)
                                Icon(Icons.Rounded.Edit, null, tint = rm.textTertiary, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(stringResource(R.string.ask_coach_change), { nav.navigate(Routes.chat("coach")) }, Modifier.weight(1f), icon = Icons.Rounded.AutoAwesome)
                    SecondaryButton(stringResource(R.string.import_label), { nav.navigate(Routes.PLAN_IMPORT) }, Modifier.weight(1f), icon = Icons.Rounded.FileDownload)
                }
            }
            item { SectionHeader(stringResource(R.string.version_history)) }
            items(versions, key = { it.rowId }) { v ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (v.active) rm.accentDim else rm.surfaceRaised).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("v${v.programme.version} · ${v.source}", style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                        Text(Instant.ofEpochMilli(v.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
                        if (v.summary.isNotBlank()) Text(v.summary, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                    if (v.active) Pill(stringResource(R.string.active), color = rm.accent)
                    else TextButton(onClick = { scope.launch { c.programmes.revertTo(v.rowId).onFailure { message = it.message }; c.today.publishToday() } }) { Text(stringResource(R.string.restore), color = rm.accent) }
                }
            }
        }
    }
    edit?.let { (wid, e) ->
        EditPrescriptionDialog(e, onDismiss = { edit = null }) { op ->
            edit = null
            scope.launch {
                val base = c.programmes.current() ?: return@launch
                val changed = ProgrammeChanges.apply(base, ProgrammeChangeProposal("Manual edit", "", listOf(op.withWorkout(wid))), System.currentTimeMillis())
                c.programmes.activate(changed, "user", "Edited ${e.exerciseId}", "", c.profiles.current().constraints.filter { it.strict }).onFailure { message = it.message }
                c.today.publishToday()
            }
        }
    }
}

private fun ProgrammeOp.withWorkout(w: String) = when (this) {
    is ProgrammeOp.SetPrescription -> copy(workoutId = w)
    is ProgrammeOp.ReplaceExercise -> copy(workoutId = w)
    is ProgrammeOp.RemoveExercise -> copy(workoutId = w)
    else -> this
}

@Composable
private fun EditPrescriptionDialog(e: ProgrammeExercise, onDismiss: () -> Unit, onSave: (ProgrammeOp) -> Unit) {
    var sets by remember { mutableIntStateOf(e.sets) }
    var min by remember { mutableIntStateOf(e.repMin) }
    var max by remember { mutableIntStateOf(e.repMax) }
    var rest by remember { mutableIntStateOf(e.restSec) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised, title = { Text(stringResource(R.string.edit_prescription)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Overline(stringResource(R.string.sets)); BigStepper("$sets", "", { sets = (sets - 1).coerceAtLeast(1) }, { sets = (sets + 1).coerceAtMost(10) }, style = app.myoza.phone.ui.theme.Numerals.small)
                Overline(stringResource(R.string.rep_min)); BigStepper("$min", "", { min = (min - 1).coerceAtLeast(1) }, { min = (min + 1).coerceAtMost(max) }, style = app.myoza.phone.ui.theme.Numerals.small)
                Overline(stringResource(R.string.rep_max)); BigStepper("$max", "", { max = (max - 1).coerceAtLeast(min) }, { max = (max + 1).coerceAtMost(50) }, style = app.myoza.phone.ui.theme.Numerals.small)
                Overline(stringResource(R.string.rest_seconds)); BigStepper("$rest", "s", { rest = (rest - 15).coerceAtLeast(15) }, { rest = (rest + 15).coerceAtMost(600) }, style = app.myoza.phone.ui.theme.Numerals.small)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(ProgrammeOp.SetPrescription("", e.key, sets, min, max, rest)) }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = { TextButton(onClick = { onSave(ProgrammeOp.RemoveExercise("", e.key)) }) { Text(stringResource(R.string.remove), color = rm.danger) } })
}

/** Myoza Connect: import/export programmes, instructions for external AI assistants, MCP bridge info. */
