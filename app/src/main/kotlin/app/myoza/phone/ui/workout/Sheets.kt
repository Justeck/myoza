package app.myoza.phone.ui.workout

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
import app.myoza.designsystem.demo.ExerciseDemo
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.session.ExerciseState
import app.myoza.domain.session.ExerciseStatus
import app.myoza.domain.session.SessionState
import app.myoza.phone.R
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseListSheet(s: SessionState, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Text(stringResource(R.string.exercises), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.padding(horizontal = 20.dp))
        Text(stringResource(R.string.exercise_list_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(s.exercises.sortedBy { it.order }, key = { it.key }) { e ->
                val done = s.completedWorkingSets(e.key).size
                val active = s.activeKey == e.key
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (active) rm.accentDim else rm.surface)
                        .clickable(enabled = s.activeSetId == null) { scope.launch { c.workout.act { cmd, sid -> cmd.select(sid, e.key) }; onDismiss() } }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusIcon(e.status)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.sets_done_of, done, e.targets.size), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                    when (e.status) {
                        ExerciseStatus.SKIPPED, ExerciseStatus.DONE -> TextButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.restore(sid, e.key) } } }) { Text(stringResource(if (e.status == ExerciseStatus.DONE) R.string.add_set else R.string.restore), color = rm.accent) }
                        ExerciseStatus.PENDING, ExerciseStatus.POSTPONED -> IconButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.postpone(sid, e.key) } } }) { Icon(Icons.Rounded.Schedule, stringResource(R.string.postpone), tint = rm.textTertiary) }
                        ExerciseStatus.ACTIVE -> {}
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StatusIcon(st: ExerciseStatus) {
    val (icon, tint) = when (st) {
        ExerciseStatus.DONE -> Icons.Rounded.CheckCircle to rm.success
        ExerciseStatus.ACTIVE -> Icons.Rounded.PlayCircle to rm.accent
        ExerciseStatus.POSTPONED -> Icons.Rounded.Schedule to rm.warning
        ExerciseStatus.SKIPPED -> Icons.Rounded.RemoveCircleOutline to rm.textTertiary
        ExerciseStatus.PENDING -> Icons.Rounded.RadioButtonUnchecked to rm.textTertiary
    }
    Icon(icon, null, tint = tint)
}

/**
 * Machine busy? Postpone and continue, pick another remaining exercise, or substitute.
 * Myoza never pretends to know which machines are free.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusyMachineSheet(s: SessionState, ex: ExerciseState, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val remaining = s.upNext.filter { it.key != ex.key }
    val used = s.exercises.map { it.exerciseId }.toSet()
    val alternatives = remember(ex.exerciseId) { ExerciseCatalog.alternativesFor(ex.exerciseId, exclude = used).take(6) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(stringResource(R.string.machine_busy_title), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                Text(stringResource(R.string.machine_busy_body), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                Spacer(Modifier.height(8.dp))
                PrimaryButton(stringResource(R.string.postpone_do_next), { scope.launch { c.workout.act { cmd, sid -> cmd.postpone(sid, ex.key, "busy") }; onDismiss() } }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule)
            }
            if (remaining.isNotEmpty()) {
                item { Overline(stringResource(R.string.choose_another_remaining), modifier = Modifier.padding(top = 8.dp)) }
                items(remaining, key = { "r" + it.key }) { e ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rm.surface).clickable {
                        scope.launch { c.workout.act { cmd, sid -> cmd.postpone(sid, ex.key, "busy") }; c.workout.act { cmd, sid -> cmd.select(sid, e.key) }; onDismiss() }
                    }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
                    }
                }
            }
            if (alternatives.isNotEmpty()) {
                item { Overline(stringResource(R.string.substitute_with), modifier = Modifier.padding(top = 8.dp)) }
                items(alternatives, key = { "a" + it.id }) { a ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rm.surface).clickable {
                        scope.launch {
                            val inc = c.machines.defaultFor(a.id)?.incrementKg ?: a.defaultIncrementKg
                            c.workout.act { cmd, sid -> cmd.substitute(sid, ex.key, a.id, null, inc) }
                            onDismiss()
                        }
                    }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(rm.surfaceRaised)) { ExerciseDemo(a.id, Modifier.fillMaxSize().padding(3.dp), staticProgress = 0.5f) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.texts.text(a.id, lang)?.name ?: a.id, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                            Text(stringResource(R.string.same_muscles_new_weight), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                        }
                    }
                }
            }
        }
    }
}
