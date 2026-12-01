package app.myoza.phone.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.myoza.designsystem.demo.ExerciseDemo
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.LoadType
import app.myoza.domain.progression.Difficulty
import app.myoza.domain.progression.ProgressionEngine
import app.myoza.domain.session.*
import app.myoza.phone.R
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.sync.LiveHeartRate
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun LiftingStage(s: SessionState, now: Long, onOpenExercise: (String) -> Unit, onOpenList: () -> Unit, onMachine: (String, String?) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val settings by c.settings.settings.collectAsState(initial = null)
    val pending = s.awaitingConfirmation.lastOrNull()
    val ex = pending?.let { p -> s.exercise(p.key) } ?: s.activeExercise
    var showBusy by remember { mutableStateOf(false) }
    var editWeight by remember { mutableStateOf(false) }
    var suggestion by remember { mutableStateOf<Pair<String, Double>?>(null) }

    if (ex == null) { LiftingDoneStage(s); return }
    val text = c.texts.text(ex.exerciseId, lang)
    val secondary = settings?.let { c.texts.machineName(ex.exerciseId, lang, it.machineLanguage) }
    val def = ExerciseCatalog[ex.exerciseId]
    val bodyweight = def?.loadType == LoadType.BODYWEIGHT
    val done = s.completedWorkingSets(ex.key).size
    val setNumber = (done + 1).coerceAtMost(maxOf(ex.targets.size, done + 1))
    val target = s.nextTarget(ex.key)
    val weight = s.nextWeight(ex.key)
    val inSet = s.activeSet
    val restMs = s.restRemainingMs(now)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(10.dp))
        // ---- Header
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(text?.name ?: ex.exerciseId, style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (secondary != null) Text(secondary, style = MaterialTheme.typography.bodyLarge, color = rm.accentBright)
                if (ex.originalExerciseId != ex.exerciseId) Text(stringResource(R.string.substituted_for, c.texts.name(ex.originalExerciseId, lang)), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
            SetDots(total = maxOf(ex.targets.size, done), done = done, active = inSet != null)
        }
        Spacer(Modifier.height(12.dp))
        // ---- Demo + always-visible common mistake
        val compact = pending != null
        if (!compact) Box(Modifier.fillMaxWidth().height(if (inSet != null) 150.dp else 210.dp).clip(RoundedCornerShape(24.dp)).background(rm.surface).border(1.dp, rm.outline, RoundedCornerShape(24.dp)).clickable { onOpenExercise(ex.exerciseId) }) {
            ExerciseDemo(ex.exerciseId, Modifier.fillMaxSize().padding(10.dp), description = text?.name ?: "")
            Row(Modifier.align(Alignment.TopEnd).padding(10.dp)) { Pill(stringResource(R.string.how_to), icon = Icons.Rounded.PlayCircle, background = rm.surfaceHigh.copy(alpha = 0.9f)) }
        }
        if (!compact && !text?.commonMistake.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rm.warning.copy(alpha = 0.10f)).padding(12.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.WarningAmber, null, tint = rm.warning, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(text!!.commonMistake, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
            }
        }
        Spacer(Modifier.height(14.dp))

        when {
            // ---------------- confirmation (rest already running)
            pending != null -> ConfirmSetPanel(s, pending, ex, now, bodyweight, onSaved = { reps, kg, diff ->
                val adj = ProgressionEngine.nextSetAdjustment(kg, reps, diff, target?.repMin ?: 8, target?.repMax ?: 12, ex.targetRir, ex.incrementKg)
                if (adj != null && s.remainingSets(ex.key) > 0 && s.activeKey == ex.key) suggestion = ex.key to adj
            })
            // ---------------- in set
            inSet != null -> InSetPanel(s, inSet, ex, now, bodyweight)
            // ---------------- ready / resting
            else -> {
                if (restMs != null && restMs > 0) RestPanel(s, restMs, now)
                suggestion?.takeIf { it.first == ex.key }?.let { (k, kg) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rm.accentDim).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = rm.accentBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.suggest_next_weight, fmtKg(kg)), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.weight(sid, k, kg) }; suggestion = null } }) { Text(stringResource(R.string.apply), color = rm.accent) }
                        TextButton(onClick = { suggestion = null }) { Text(stringResource(R.string.keep), color = rm.textSecondary) }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                TargetCard(s, ex, setNumber, target, weight, bodyweight, onEditWeight = { editWeight = true },
                    onStep = { delta -> scope.launch { c.workout.act { cmd, sid -> cmd.weight(sid, ex.key, ((weight ?: 0.0) + delta).coerceAtLeast(0.0)) } } })
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    if (s.remainingSets(ex.key) == 0) stringResource(R.string.start_extra_set) else stringResource(R.string.start_set_n, setNumber),
                    { scope.launch { c.workout.startSet() } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow, height = 72.dp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton(stringResource(R.string.machine_busy), { showBusy = true }, Modifier.weight(1f), icon = Icons.Rounded.HourglassTop, height = 48.dp)
                    SecondaryButton(stringResource(R.string.warmup_set), { scope.launch { c.workout.startSet(SetKind.WARMUP) } }, Modifier.weight(1f), icon = Icons.Rounded.LocalFireDepartment, height = 48.dp)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton(stringResource(R.string.add_set), { scope.launch { c.workout.act { cmd, sid -> cmd.addSet(sid, ex.key) } } }, Modifier.weight(1f), icon = Icons.Rounded.Add, height = 48.dp)
                    SecondaryButton(stringResource(R.string.skip), { scope.launch { c.workout.act { cmd, sid -> cmd.skip(sid, ex.key) } } }, Modifier.weight(1f), icon = Icons.Rounded.SkipNext, height = 48.dp)
                    IconButton(onClick = { scope.launch { onMachine(ex.exerciseId, ex.machineId ?: c.machines.defaultFor(ex.exerciseId)?.id) } }) { Icon(Icons.Rounded.Tune, stringResource(R.string.machine_settings), tint = rm.textSecondary) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        UpNext(s, lang, ex.key, onOpenList)
        Spacer(Modifier.height(40.dp))
    }

    if (showBusy) BusyMachineSheet(s, ex, onDismiss = { showBusy = false })
    if (editWeight) WeightDialog(weight, ex.incrementKg, onDismiss = { editWeight = false }) { kg -> editWeight = false; scope.launch { c.workout.act { cmd, sid -> cmd.weight(sid, ex.key, kg) } } }
}

@Composable
private fun SetDots(total: Int, done: Int, active: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 10.dp)) {
        repeat(total.coerceAtMost(10)) { i ->
            val color = when {
                i < done -> rm.accent
                i == done && active -> rm.accentBright
                else -> rm.surfaceHigh
            }
            Box(Modifier.size(if (i == done && active) 12.dp else 10.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun TargetCard(s: SessionState, ex: ExerciseState, setNumber: Int, target: SetTarget?, weight: Double?, bodyweight: Boolean, onEditWeight: () -> Unit, onStep: (Double) -> Unit) {
    val prev = s.plan.exercises.firstOrNull { it.key == ex.key }?.previous
    RmCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.set_n_of, setNumber, maxOf(ex.targets.size, setNumber)), modifier = Modifier.weight(1f))
            Text(stringResource(R.string.leave_rir, ex.targetRir), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary)
        }
        Spacer(Modifier.height(8.dp))
        if (!bodyweight) {
            if (weight == null) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(rm.accentDim).clickable(onClick = onEditWeight).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.choose_starting_weight), style = MaterialTheme.typography.titleMedium, color = rm.accentBright)
                    Text(stringResource(R.string.choose_starting_weight_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, textAlign = TextAlign.Center)
                }
            } else {
                BigStepper(fmtKg(weight), stringResource(R.string.kg), onMinus = { onStep(-ex.incrementKg.coerceAtLeast(0.5)) }, onPlus = { onStep(ex.incrementKg.coerceAtLeast(0.5)) }, onValueClick = onEditWeight,
                    minusDesc = stringResource(R.string.decrease_weight), plusDesc = stringResource(R.string.increase_weight))
            }
            Spacer(Modifier.height(10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.reps_range, target?.repMin ?: 0, target?.repMax ?: 0), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = rm.textPrimary, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.rest_sec, ex.restSec), style = MaterialTheme.typography.labelLarge, color = rm.textSecondary)
        }
        prev?.let { Text(stringResource(R.string.last_time, it.sets.joinToString("  ") { p -> ltr("${fmtKg(p.weightKg)}×${p.reps}") + (p.difficulty?.let { d -> " @$d" } ?: "") }), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp)) }
        if (setNumber == 1) RecommendationLine(s.plan.exercises.firstOrNull { it.key == ex.key }?.recommendation)
    }
}

@Composable
private fun InSetPanel(s: SessionState, set: LoggedSet, ex: ExerciseState, now: Long, bodyweight: Boolean) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val hr by LiveHeartRate.sample.collectAsState()
    RmCard(highlight = true, padding = 22.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Overline(if (set.kind == SetKind.WARMUP) stringResource(R.string.warmup_set) else stringResource(R.string.set_in_progress), color = rm.accent)
            Text(fmtClock(now - (set.startedAt ?: now)), style = Numerals.huge, color = rm.textPrimary)
            val t = s.nextTarget(ex.key)
            Text(
                listOfNotNull(set.plannedWeightKg?.takeIf { !bodyweight }?.let { "${fmtKg(it)} ${stringResource(R.string.kg)}" }, t?.let { stringResource(R.string.reps_range, it.repMin, it.repMax) }).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium, color = rm.textSecondary,
            )
            hr?.takeIf { now - it.at < 15_000 }?.let { Pill("♥ ${it.bpm}", color = rm.danger, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    Spacer(Modifier.height(14.dp))
    PrimaryButton(stringResource(R.string.end_set), { scope.launch { c.workout.endSet() } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Stop, height = 80.dp)
    Text(stringResource(R.string.end_set_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)
}

@Composable
private fun RestPanel(s: SessionState, restMs: Long, now: Long) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val total = ((s.restEndsAt ?: now) - (s.restStartedAt ?: now)).coerceAtLeast(1)
    RmCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(restMs / total.toFloat(), Modifier.size(96.dp), stroke = 8.dp) { Text(fmtClock(restMs), style = Numerals.small, color = rm.textPrimary) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Overline(stringResource(R.string.resting))
                Text(stringResource(R.string.rest_hint), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectPill("+30s", false, { scope.launch { c.workout.act { cmd, sid -> cmd.adjustRest(sid, 30) } } })
                    SelectPill("−15s", false, { scope.launch { c.workout.act { cmd, sid -> cmd.adjustRest(sid, -15) } } })
                    SelectPill(stringResource(R.string.skip), false, { scope.launch { c.workout.act { cmd, sid -> cmd.skipRest(sid) } } })
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

/** Quick confirmation after every set. The user's answer always wins over the sensor estimate. */
@Composable
private fun ConfirmSetPanel(s: SessionState, set: LoggedSet, ex: ExerciseState, now: Long, bodyweight: Boolean, onSaved: (Int, Double?, Int?) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val target = ex.targets.getOrNull(s.completedWorkingSets(ex.key).indexOfFirst { it.setId == set.setId }) ?: ex.targets.lastOrNull()
    var reps by remember(set.setId) { mutableIntStateOf(set.reps ?: set.sensorReps ?: target?.repMax ?: 10) }
    LaunchedEffect(set.sensorReps) { if (set.reps == null && set.sensorReps != null) reps = set.sensorReps!! }
    var kg by remember(set.setId) { mutableStateOf(set.weightKg ?: set.plannedWeightKg) }
    var diff by remember(set.setId) { mutableStateOf<Int?>(null) }
    var discomfort by remember(set.setId) { mutableStateOf(Discomfort.NONE) }
    var notes by remember(set.setId) { mutableStateOf("") }
    var showMore by remember(set.setId) { mutableStateOf(false) }
    val restMs = s.restRemainingMs(now)
    if (restMs != null && restMs > 0) RestPanel(s, restMs, now)
    RmCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.how_did_it_go), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
            set.durationMs?.let { Pill(fmtClock(it), icon = Icons.Rounded.Timer) }
        }
        set.sensorReps?.let {
            Text(stringResource(R.string.watch_counted, it), style = MaterialTheme.typography.bodySmall, color = rm.info, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.height(10.dp))
        Overline(stringResource(R.string.reps))
        BigStepper("$reps", "", onMinus = { reps = (reps - 1).coerceAtLeast(0) }, onPlus = { reps++ }, style = Numerals.medium, minusDesc = stringResource(R.string.fewer_reps), plusDesc = stringResource(R.string.more_reps))
        if (!bodyweight) {
            Overline(stringResource(R.string.weight_kg))
            BigStepper(fmtKg(kg), stringResource(R.string.kg), onMinus = { kg = ((kg ?: 0.0) - ex.incrementKg.coerceAtLeast(0.5)).coerceAtLeast(0.0) }, onPlus = { kg = (kg ?: 0.0) + ex.incrementKg.coerceAtLeast(0.5) }, style = Numerals.medium)
        }
        Spacer(Modifier.height(8.dp))
        Overline(stringResource(R.string.difficulty))
        Spacer(Modifier.height(6.dp))
        DifficultySelector(diff, { diff = it })
        Spacer(Modifier.height(10.dp))
        AnimatedVisibility(showMore, enter = expandVertically() + fadeIn()) {
            Column {
                Overline(stringResource(R.string.discomfort))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    SelectPill(stringResource(R.string.none), discomfort == Discomfort.NONE, { discomfort = Discomfort.NONE })
                    SelectPill(stringResource(R.string.mild), discomfort == Discomfort.MILD, { discomfort = Discomfort.MILD })
                    SelectPill(stringResource(R.string.pain), discomfort == Discomfort.PAIN, { discomfort = Discomfort.PAIN })
                }
                OutlinedTextField(notes, { notes = it.take(280) }, label = { Text(stringResource(R.string.notes_optional)) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                if (discomfort == Discomfort.PAIN) Text(stringResource(R.string.pain_advice), style = MaterialTheme.typography.bodySmall, color = rm.warning, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (!showMore) TextButton(onClick = { showMore = true }) { Text(stringResource(R.string.add_notes_discomfort), color = rm.textSecondary) }
        Spacer(Modifier.height(6.dp))
        PrimaryButton(stringResource(R.string.save_set), {
            scope.launch {
                c.workout.confirm(set.setId, reps, if (bodyweight) null else kg, diff, discomfort, notes.ifBlank { null })
                onSaved(reps, kg, diff)
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
        if (diff == null) Text(stringResource(R.string.difficulty_helps), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun UpNext(s: SessionState, lang: String, shownKey: String, onOpenList: () -> Unit) {
    val c = LocalContainer.current
    // Exclude the exercise on screen (while confirming a final set, activeKey has already moved on).
    val next = s.upNext.filter { it.key != shownKey }.take(3)
    if (next.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(rm.surface).clickable(onClick = onOpenList).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.up_next), modifier = Modifier.weight(1f))
            Text(stringResource(R.string.n_left, s.upNext.size), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary)
        }
        next.forEach { e ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (e.status == ExerciseStatus.POSTPONED) Icon(Icons.Rounded.Schedule, null, tint = rm.warning, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                Text(c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ltr("${e.targets.size} × ${e.targets.firstOrNull()?.let { "${it.repMin}–${it.repMax}" } ?: ""}"), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary)
            }
        }
    }
}

@Composable
fun LiftingDoneStage(s: SessionState) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.EmojiEvents, null, tint = rm.accent, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.weights_done), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary, textAlign = TextAlign.Center)
        Text(stringResource(R.string.weights_done_body, s.totalCompletedWorkingSets), style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        if (s.plan.cardio != null && s.cardio.startedAt == null) {
            PrimaryButton(stringResource(R.string.start_cycling), { scope.launch { c.workout.act { cmd, sid -> cmd.cardioStart(sid) } } }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.DirectionsBike)
            Spacer(Modifier.height(10.dp))
            SecondaryButton(stringResource(R.string.skip_cycling), { scope.launch { c.workout.act { cmd, sid -> cmd.stage(sid, Stage.COOLDOWN) } } }, Modifier.fillMaxWidth())
        } else {
            PrimaryButton(stringResource(R.string.finish_workout), { scope.launch { c.workout.act { cmd, sid -> cmd.end(sid, false) } } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Flag)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.select(sid, s.exercises.last().key) } } }) { Text(stringResource(R.string.do_more_sets), color = rm.textSecondary) }
    }
}

@Suppress("unused") private val unusedDifficulty = Difficulty.IDEAL
