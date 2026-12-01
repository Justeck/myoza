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
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.programme), onBack = { nav.popBackStack() }) }) { pad ->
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
                        Text("${w.id} · ${w.name}", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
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
                    SecondaryButton(stringResource(R.string.import_label), { nav.navigate(Routes.CONNECT) }, Modifier.weight(1f), icon = Icons.Rounded.FileDownload)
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
@Composable
fun ConnectScreen(nav: NavHostController, incoming: String?, onHandled: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(incoming ?: "") }
    var parsed by remember { mutableStateOf<ParsedImport?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(incoming) { if (incoming != null) { text = incoming; parsed = MyozaConnect.parse(incoming, c.profiles.current().constraints); onHandled() } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { u -> ctx.contentResolver.openInputStream(u)?.use { s -> text = s.readBytes().toString(Charsets.UTF_8) }; scope.launch { parsed = MyozaConnect.parse(text, c.profiles.current().constraints) } }
    }
    val saveContext = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { u -> scope.launch { val json = exportContext(c); ctx.contentResolver.openOutputStream(u)?.use { it.write(json.toByteArray()) }; result = ctx.getString(R.string.exported) } }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { u -> scope.launch { val json = exportBundle(c); ctx.contentResolver.openOutputStream(u)?.use { it.write(json.toByteArray()) }; result = ctx.getString(R.string.exported) } }
    }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.myoza_connect), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.connect_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item {
                RmCard {
                    Overline(stringResource(R.string.step_1_ask_assistant))
                    Text(stringResource(R.string.copy_instructions_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(vertical = 6.dp))
                    SecondaryButton(stringResource(R.string.copy_ai_instructions), { scope.launch { copy(ctx, assistantInstructions(c)); result = ctx.getString(R.string.copied) } }, icon = Icons.Rounded.ContentCopy)
                }
            }
            item {
                RmCard {
                    Overline(stringResource(R.string.step_2_import))
                    OutlinedTextField(text, { text = it; parsed = null }, placeholder = { Text(stringResource(R.string.paste_json_here)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp), shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(stringResource(R.string.validate), { scope.launch { parsed = MyozaConnect.parse(text, c.profiles.current().constraints) } }, Modifier.weight(1f), height = 48.dp, enabled = text.isNotBlank())
                        SecondaryButton(stringResource(R.string.open_file), { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }, Modifier.weight(1f), height = 48.dp, icon = Icons.Rounded.FolderOpen)
                    }
                }
            }
            parsed?.let { p -> item { ImportPreview(p, onApply = { b ->
                scope.launch {
                    val r = if (b.proposal != null && b.programme == null) {
                        runCatching {
                            val base = c.programmes.current() ?: error("No active programme")
                            val changed = ProgrammeChanges.apply(base, b.proposal!!, System.currentTimeMillis())
                            c.programmes.activate(changed, "import", b.proposal!!.summary, b.proposal!!.rationale, c.profiles.current().constraints.filter { it.strict }).getOrThrow()
                            c.today.publishToday()
                        }
                    } else c.today.applyBundle(b, "import")
                    result = r.fold({ ctx.getString(R.string.imported_ok) }, { ctx.getString(R.string.import_failed_x, it.message ?: "") })
                    if (r.isSuccess) { parsed = null; text = "" }
                }
            }) } }
            result?.let { item { Text(it, color = rm.accent, style = MaterialTheme.typography.bodyMedium) } }
            item {
                RmCard {
                    Overline(stringResource(R.string.export))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        SecondaryButton(stringResource(R.string.share), { scope.launch {
                            val json = exportBundle(c)
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, json), null))
                        } }, Modifier.weight(1f), icon = Icons.Rounded.Share)
                        SecondaryButton(stringResource(R.string.save_file), { save.launch("programme.myoza") }, Modifier.weight(1f), icon = Icons.Rounded.Save)
                    }
                }
            }
            item {
                RmCard {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Hub, null, tint = rm.accent); Spacer(Modifier.width(8.dp)); Overline(stringResource(R.string.mcp_bridge)) }
                    Text(stringResource(R.string.mcp_bridge_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(stringResource(R.string.export_ai_context), { saveContext.launch("context.json") }, icon = Icons.Rounded.Upload)
                }
            }
        }
    }
}

@Composable
private fun ImportPreview(p: ParsedImport, onApply: (MyozaBundle) -> Unit) {
    when (p) {
        is ParsedImport.Failure -> RmCard { Text(p.message, color = rm.danger) }
        is ParsedImport.Bundle -> RmCard(highlight = true) {
            val b = p.bundle
            Overline(stringResource(R.string.preview), color = rm.accent)
            Text(b.title.ifBlank { b.programme?.name ?: b.proposal?.summary ?: "Myoza bundle" }, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
            b.profile?.let { Text(stringResource(R.string.includes_profile), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
            b.programme?.let { prog ->
                prog.workouts.forEach { w -> Text("${w.id} ${w.name}: ${w.exercises.size} ex · ${w.workingSets} sets · ~${SessionEstimator.liftingMinutes(w)} min", style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
                Text(prog.schedule.entries.sortedBy { it.key }.joinToString(" ") { "${CoachContext.dayName(it.key)}·${it.value}" }, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
            b.proposal?.let { Text("${it.summary} (${it.ops.size} changes)", style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
            p.validation?.issues?.forEach { i ->
                Text((if (i.severity == ValidationIssue.Severity.ERROR) "✕ " else "! ") + i.message, style = MaterialTheme.typography.bodySmall, color = if (i.severity == ValidationIssue.Severity.ERROR) rm.danger else rm.warning)
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(stringResource(R.string.apply), { onApply(b) }, Modifier.fillMaxWidth(), enabled = p.validation?.ok != false, height = 50.dp)
        }
    }
}

private fun copy(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Myoza", text))
}

suspend fun exportBundle(c: app.myoza.phone.AppContainer): String =
    MyozaConnect.encode(MyozaBundle(title = c.programmes.current()?.name ?: "", createdBy = "Myoza", programme = c.programmes.current()))

/** Snapshot for external assistants (MCP bridge): profile, constraints, programme, recent training. No photos, no keys. */
suspend fun exportContext(c: app.myoza.phone.AppContainer): String {
    val obj = buildJsonObject {
        put("format", "myoza.context"); put("version", 1)
        put("exportedAt", java.time.Instant.now().toString())
        put("profile", app.myoza.domain.MyozaJson.encodeToJsonElement(app.myoza.domain.model.UserProfile.serializer(), c.profiles.current()))
        c.programmes.current()?.let { put("programme", app.myoza.domain.MyozaJson.encodeToJsonElement(ProgrammeDefinition.serializer(), it)) }
        put("recentTraining", CoachContext.recentSessions(c, 12))
        put("health", CoachContext.health(c, 14))
    }
    return app.myoza.domain.MyozaPrettyJson.encodeToString(JsonObject.serializer(), obj)
}

/** Copy-paste brief for ChatGPT / Claude / Gemini so they answer in Myoza's format. */
suspend fun assistantInstructions(c: app.myoza.phone.AppContainer): String {
    val example = MyozaConnect.encode(MyozaBundle(title = "Example", programme = BuiltInProgrammes.fullBodyBeginner.copy(workouts = BuiltInProgrammes.fullBodyBeginner.workouts.take(1), schedule = mapOf(1 to "F1"))))
    val strict = c.profiles.current().constraints.filter { it.strict }.joinToString("\n") { "- ${it.description.ifBlank { "${it.kind} ${it.value}" }}" }
    return buildString {
        appendLine("You are helping me design a training programme for the Myoza app.")
        appendLine("When we are finished, reply with ONE JSON object in a ```json code block that follows the Myoza bundle format (schema: ${MyozaBundle.SCHEMA_ID}).")
        appendLine("Rules:")
        appendLine("- format = \"myoza.bundle\", version = 1. Put the programme in \"programme\". Optional: \"profile\" (goals, measurements, constraints).")
        appendLine("- schedule maps ISO weekdays (1=Monday … 7=Sunday) to workout ids. Missing days are rest days.")
        appendLine("- Each exercise: key (unique in workout), exerciseId (from the list below), sets 1–10, repMin/repMax, restSec 15–600, targetRir 0–5.")
        appendLine("- Never invent starting weights; Myoza calibrates loads from real sessions.")
        if (strict.isNotBlank()) { appendLine("- My strict requirements:"); appendLine(strict) }
        appendLine("Valid exerciseId values: ${ExerciseCatalog.liftingExercises.joinToString(", ") { it.id }}")
        appendLine("Cardio (optional per workout): {\"exerciseId\":\"upright_bike\",\"segments\":[{\"label\":\"steady\",\"minutes\":20,\"intensity\":\"MODERATE\",\"rpmMin\":75,\"rpmMax\":90}]}")
        appendLine("Example:")
        appendLine("```json"); appendLine(example); appendLine("```")
    }
}

@Suppress("unused") private val unusedProgramme: ProgrammeDefinition? = null
