package app.myoza.phone.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.myoza.domain.model.CardioIntensity
import app.myoza.domain.session.SessionState
import app.myoza.domain.session.Stage
import app.myoza.phone.R
import app.myoza.phone.sync.LiveHeartRate
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch

@Composable
fun PrepareStage(s: SessionState, onWeighIn: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsState(initial = null)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.prepare_title), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary)
        Text(stringResource(R.string.prepare_body), style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary)
        if (settings?.weighInBeforeWorkout != false) {
            RmCard(onClick = onWeighIn, highlight = s.weighInKg == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (s.weighInKg != null) Icons.Rounded.CheckCircle else Icons.Rounded.MonitorWeight, null, tint = if (s.weighInKg != null) rm.success else rm.accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (s.weighInKg != null) stringResource(R.string.weighed_x, fmtKg(s.weighInKg)) else stringResource(R.string.step_weigh_in), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                        Text(stringResource(R.string.step_weigh_in_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
                }
            }
        }
        RmCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = rm.accent)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.step_warmup), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(stringResource(R.string.step_warmup_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
            }
        }
        s.plan.adaptationSession?.let {
            RmCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.School, null, tint = rm.info)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.adaptation_hint, it, s.plan.adaptationTotal ?: 8), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(stringResource(R.string.begin_lifting), { scope.launch { c.workout.act { cmd, sid -> cmd.stage(sid, Stage.LIFTING) } } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.FitnessCenter, height = 68.dp)
    }
}

@Composable
fun CardioStage(s: SessionState, now: Long) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val plan = s.plan.cardio ?: return
    val start = s.cardio.startedAt ?: now
    val elapsedMin = ((s.pausedAt ?: now) - start) / 60_000.0
    var acc = 0.0
    var idx = plan.segments.lastIndex
    for ((i, seg) in plan.segments.withIndex()) { if (elapsedMin < acc + seg.minutes) { idx = i; break }; acc += seg.minutes }
    val seg = plan.segments[idx]
    val segStart = plan.segments.take(idx).sumOf { it.minutes }
    val segProgress = ((elapsedMin - segStart) / seg.minutes).toFloat().coerceIn(0f, 1f)
    val totalProgress = (elapsedMin / plan.totalMinutes).toFloat().coerceIn(0f, 1f)
    val hr by LiveHeartRate.sample.collectAsState()
    var finishing by remember { mutableStateOf(false) }
    var diff by remember { mutableStateOf<Int?>(null) }
    var rpm by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)).background(rm.surface)) { app.myoza.phone.ui.components.ExerciseMedia("upright_bike", Modifier.fillMaxSize().padding(8.dp)) }
        Spacer(Modifier.height(16.dp))
        Ring(totalProgress, Modifier.size(220.dp), stroke = 12.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fmtClock(((s.pausedAt ?: now) - start)), style = Numerals.big, color = rm.textPrimary)
                Text(stringResource(R.string.of_minutes, plan.totalMinutes), style = MaterialTheme.typography.labelLarge, color = rm.textTertiary)
            }
        }
        Spacer(Modifier.height(16.dp))
        RmCard(Modifier.fillMaxWidth(), highlight = true) {
            Overline(stringResource(R.string.segment_n_of, idx + 1, plan.segments.size), color = rm.accent)
            Text(stringResource(when (seg.intensity) { CardioIntensity.EASY -> R.string.intensity_easy; CardioIntensity.MODERATE -> R.string.intensity_moderate; CardioIntensity.HARD -> R.string.intensity_hard }), style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
            Text(stringResource(R.string.cycling_guidance, seg.rpmMin ?: 75, seg.rpmMax ?: 90), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { segProgress }, Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = rm.accent, trackColor = rm.surfaceHigh, drawStopIndicator = {})
            hr?.takeIf { now - it.at < 15_000 }?.let { Text("♥ ${it.bpm} bpm", style = MaterialTheme.typography.titleMedium, color = rm.danger, modifier = Modifier.padding(top = 10.dp)) }
        }
        Spacer(Modifier.height(16.dp))
        if (!finishing) {
            PrimaryButton(stringResource(R.string.end_cycling), { finishing = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Stop)
        } else {
            RmCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.how_was_cycling), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                Spacer(Modifier.height(8.dp))
                DifficultySelector(diff, { diff = it }, compact = true)
                OutlinedTextField(rpm, { rpm = it.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.avg_rpm_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Spacer(Modifier.height(10.dp))
                PrimaryButton(stringResource(R.string.save), { scope.launch { c.workout.act { cmd, sid -> cmd.cardioEnd(sid, avgRpm = rpm.toIntOrNull(), avgHr = hr?.bpm, difficulty = diff) } } }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun CooldownStage(s: SessionState, now: Long, onFinish: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsState(initial = null)
    val since = s.cardio.endedAt ?: now
    val cool = s.plan.cooldownMinutes * 60_000L
    val remaining = (cool - (now - since)).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        Ring(1f - remaining / cool.coerceAtLeast(1).toFloat(), Modifier.size(200.dp), color = rm.info) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.WaterDrop, null, tint = rm.info)
                Text(fmtClock(remaining), style = Numerals.medium, color = rm.textPrimary)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.cooldown_title), style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
        Text(stringResource(R.string.cooldown_body), style = MaterialTheme.typography.bodyLarge, color = rm.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (s.plan.wellness != null && settings?.saunaEnabled != false) {
            PrimaryButton(stringResource(R.string.start_sauna), { scope.launch { c.workout.act { cmd, sid -> cmd.wellnessStart(sid) } } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.HotTub)
            Spacer(Modifier.height(10.dp))
            SecondaryButton(stringResource(R.string.skip_sauna_finish), onFinish, Modifier.fillMaxWidth(), icon = Icons.Rounded.Flag)
        } else {
            PrimaryButton(stringResource(R.string.finish_workout), onFinish, Modifier.fillMaxWidth(), icon = Icons.Rounded.Flag)
        }
    }
}

@Composable
fun SaunaStage(s: SessionState, now: Long, onFinish: () -> Unit) {
    val planned = (s.plan.wellness?.minutes ?: 15) * 60_000L
    val start = s.wellness.startedAt ?: now
    val elapsed = (s.pausedAt ?: now) - start
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)).background(rm.surface)) { app.myoza.phone.ui.components.ExerciseMedia("sauna", Modifier.fillMaxSize().padding(8.dp)) }
        Spacer(Modifier.height(16.dp))
        Ring((elapsed / planned.toFloat()).coerceIn(0f, 1f), Modifier.size(200.dp), color = rm.warning) {
            Text(fmtClock((planned - elapsed).coerceAtLeast(0)), style = Numerals.medium, color = rm.textPrimary)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.sauna_title), style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(rm.warning.copy(alpha = 0.1f)).padding(12.dp)) {
            Icon(Icons.Rounded.HealthAndSafety, null, tint = rm.warning)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.sauna_safety), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(stringResource(R.string.finish_workout), onFinish, Modifier.fillMaxWidth(), icon = Icons.Rounded.Flag)
    }
}
