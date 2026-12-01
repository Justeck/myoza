package app.myoza.phone.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.MachineEntity
import app.myoza.domain.progression.ProgressionAction
import app.myoza.domain.progression.Recommendation
import app.myoza.domain.session.PlannedExercise
import app.myoza.domain.session.SessionPlan
import app.myoza.designsystem.demo.ExerciseDemo
import app.myoza.phone.R
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

@Composable
fun PreWorkoutScreen(nav: NavHostController, date: String, workoutId: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var plan by remember { mutableStateOf<SessionPlan?>(null) }
    val day = remember(date) { LocalDate.parse(date) }
    LaunchedEffect(refresh) { plan = c.today.plan(day, workoutId) }
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val settings by c.settings.settings.collectAsState(initial = null)
    var editing by remember { mutableStateOf<PlannedExercise?>(null) }
    var starting by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = rm.background,
        topBar = { RmTopBar(stringResource(R.string.review_weights), onBack = { nav.popBackStack() }) },
        bottomBar = {
            Box(Modifier.fillMaxWidth().background(rm.background).navigationBarsPadding().padding(16.dp)) {
                PrimaryButton(stringResource(R.string.start_workout), enabled = plan != null && !starting, onClick = {
                    starting = true
                    scope.launch {
                        c.today.startWorkout(day, workoutId)
                        nav.navigate(Routes.WORKOUT) { popUpTo(Routes.TODAY) }
                    }
                }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
            }
        },
    ) { pad ->
        val p = plan
        if (p == null) { Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = rm.accent) }; return@Scaffold }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(p.workoutName, style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary)
                Text(stringResource(R.string.review_weights_body), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                p.adaptationSession?.let { a ->
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.adaptation_hint, a, p.adaptationTotal ?: 8), style = MaterialTheme.typography.bodySmall, color = rm.accentBright, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(rm.accentDim).padding(12.dp))
                }
            }
            itemsIndexed(p.exercises, key = { _, e -> e.key }) { idx, e ->
                var machine by remember(e.exerciseId) { mutableStateOf<MachineEntity?>(null) }
                LaunchedEffect(e.exerciseId) { machine = c.machines.defaultFor(e.exerciseId) }
                val text = c.texts.text(e.exerciseId, lang)
                val secondary = settings?.let { c.texts.machineName(e.exerciseId, lang, it.machineLanguage) }
                RmCard(padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(rm.surface)) {
                            ExerciseDemo(e.exerciseId, Modifier.fillMaxSize().padding(4.dp), staticProgress = 0.5f)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${idx + 1}. ${text?.name ?: e.exerciseId}", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (secondary != null) Text(secondary, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                            Text(ltr("${e.sets.size} × ${e.sets.first().repMin}–${e.sets.first().repMax}") + " · " + "${stringResource(R.string.rest_sec, e.restSec)}", style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                        }
                        val w = e.sets.first().weightKg
                        Column(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(if (w == null) rm.accentDim else rm.surfaceHigh).clickable { editing = e }.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(if (w == null) stringResource(R.string.set_weight) else fmtKg(w), style = if (w == null) MaterialTheme.typography.labelLarge else Numerals.small, color = if (w == null) rm.accentBright else rm.textPrimary)
                            if (w != null) Text(stringResource(R.string.kg), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    RecommendationLine(e.recommendation)
                    e.previous?.let { prev ->
                        Text(stringResource(R.string.last_time, prev.sets.joinToString("  ") { ltr("${fmtKg(it.weightKg)}×${it.reps}") }), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                    machine?.let { m ->
                        val settingsLine = listOfNotNull(m.seatPosition.takeIf { it.isNotBlank() }?.let { stringResource(R.string.seat_x, it) }, m.backrest.takeIf { it.isNotBlank() }?.let { stringResource(R.string.back_x, it) }, m.padPosition.takeIf { it.isNotBlank() }?.let { stringResource(R.string.pad_x, it) }).joinToString(" · ")
                        if (settingsLine.isNotBlank()) Text(settingsLine, style = MaterialTheme.typography.bodySmall, color = rm.accentBright, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            item {
                p.cardio?.let { cardio ->
                    RmCard(padding = 16.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.DirectionsBike, null, tint = rm.accent)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(stringResource(R.string.cycling_minutes, cardio.totalMinutes), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                                Text(cardio.segments.joinToString(" → ") { "${it.minutes}′ ${it.intensity.name.lowercase()}" }, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(80.dp))
            }
        }
    }

    editing?.let { e ->
        WeightDialog(
            initial = e.sets.first().weightKg, increment = e.incrementKg, onDismiss = { editing = null },
            onConfirm = { kg -> editing = null; scope.launch { c.today.setOverride(day, plan!!.workoutId, e.key, kg); refresh++ } },
        )
    }
}

@Composable
fun RecommendationLine(r: Recommendation?) {
    r ?: return
    val (icon, color, text) = when (r.action) {
        ProgressionAction.CALIBRATE -> Triple(Icons.Rounded.Tune, rm.info, stringResource(if (r.weightKg != null) R.string.rec_calibrate_machine else R.string.rec_calibrate))
        ProgressionAction.INCREASE -> Triple(Icons.AutoMirrored.Rounded.TrendingUp, rm.success, stringResource(R.string.rec_increase, fmtKg(r.weightKg), fmtKg(r.previousWeightKg)))
        ProgressionAction.HOLD -> Triple(Icons.Rounded.Remove, rm.textSecondary, stringResource(R.string.rec_hold, r.repTarget ?: 0))
        ProgressionAction.DECREASE -> Triple(Icons.AutoMirrored.Rounded.TrendingDown, rm.warning, stringResource(R.string.rec_decrease, fmtKg(r.weightKg)))
        ProgressionAction.DELOAD -> Triple(Icons.Rounded.BatteryChargingFull, rm.warning, stringResource(R.string.rec_deload, fmtKg(r.weightKg)))
        ProgressionAction.TECHNIQUE -> Triple(Icons.Rounded.HealthAndSafety, rm.warning, stringResource(R.string.rec_technique))
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** Exact weight entry with increment buttons; never pre-fills an invented value. */
@Composable
fun WeightDialog(initial: Double?, increment: Double, onDismiss: () -> Unit, onConfirm: (Double?) -> Unit) {
    var text by remember { mutableStateOf(initial?.let(::fmtKg) ?: "") }
    val step = if (increment > 0) increment else 2.5
    fun current() = text.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = rm.surfaceRaised,
        title = { Text(stringResource(R.string.weight_kg), color = rm.textPrimary) },
        text = {
            Column {
                BigStepper(
                    value = text.ifBlank { "—" }, unit = stringResource(R.string.kg),
                    onMinus = { text = fmtKg(((current() ?: 0.0) - step).coerceAtLeast(0.0)) },
                    onPlus = { text = fmtKg((current() ?: 0.0) + step) },
                    style = Numerals.medium,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(text, { text = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), label = { Text(stringResource(R.string.exact_value)) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.never_invent_weights), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(current()) }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = { TextButton(onClick = { onConfirm(null) }) { Text(stringResource(R.string.clear), color = rm.textSecondary) } },
    )
}
