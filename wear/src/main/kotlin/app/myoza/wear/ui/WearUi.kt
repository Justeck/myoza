package app.myoza.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import app.myoza.designsystem.LocalMyozaPalette
import app.myoza.designsystem.MyozaFonts
import app.myoza.designsystem.MyozaPalette
import app.myoza.domain.session.*
import app.myoza.sync.TodayPayload
import app.myoza.wear.R
import app.myoza.wear.WearApp
import app.myoza.wear.WearContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.min

@Composable
fun WearTheme(p: MyozaPalette, content: @Composable () -> Unit) {
    val scheme = ColorScheme(
        primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentDim, onPrimaryContainer = p.accentBright,
        secondary = p.accentBright, onSecondary = p.onAccent, secondaryContainer = p.surfaceHigh, onSecondaryContainer = p.textPrimary,
        tertiary = p.info, onTertiary = p.background, surfaceContainerLow = p.surface, surfaceContainer = p.surfaceRaised, surfaceContainerHigh = p.surfaceHigh,
        onSurface = p.textPrimary, onSurfaceVariant = p.textSecondary, outline = p.outlineStrong, outlineVariant = p.outline,
        background = Color.Black, onBackground = p.textPrimary, error = p.danger, onError = p.onAccent,
    )
    CompositionLocalProvider(LocalMyozaPalette provides p) { MaterialTheme(colorScheme = scheme, content = content) }
}

internal val pal: MyozaPalette @Composable get() = LocalMyozaPalette.current
private val bigNum = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.Bold, fontSize = 46.sp, lineHeight = 46.sp)
private val midNum = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 30.sp)

@Composable
private fun container(): WearContainer = (androidx.compose.ui.platform.LocalContext.current.applicationContext as WearApp).container

/** Round-screen page: time text on top, optional EdgeButton hugging the bottom edge. */
@Composable
fun Screen(edgeButton: (@Composable BoxScope.() -> Unit)? = null, content: @Composable BoxScope.(PaddingValues) -> Unit) {
    ScreenScaffold(scrollState = rememberScrollState(), timeText = { TimeText() }, scrollIndicator = {}) { _ ->
        Box(Modifier.fillMaxSize()) {
            content(PaddingValues(top = 34.dp, bottom = if (edgeButton != null) 84.dp else 18.dp))
            if (edgeButton != null) Box(Modifier.align(Alignment.BottomCenter)) { edgeButton() }
        }
    }
}

@Composable
fun rememberWearNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    return now
}

fun clock(ms: Long): String { val t = (ms / 1000).coerceAtLeast(0); return String.format(Locale.getDefault(), "%d:%02d", t / 60, t % 60) }
fun kg(v: Double?): String = when { v == null -> "—"; v % 1.0 == 0.0 -> v.toInt().toString(); else -> String.format(Locale.getDefault(), "%.1f", v) }

@Composable
fun WearRoot(onStartService: () -> Unit) {
    val c = container()
    // Wait for the first database emission so the home screen never flashes during start-up.
    val loaded by produceState<Pair<Boolean, SessionState?>>(false to null) { c.workout.active.collect { value = true to it } }
    val today by c.today.collectAsState(initial = null)
    val active = loaded.second
    LaunchedEffect(active?.sessionId) { if (active != null) onStartService() }
    AppScaffold {
        when {
            !loaded.first -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Mark() }
            active == null -> {
                // Swipe left for food (only once the phone has food data).
                val pages = if (today?.nutrition != null) 2 else 1
                val pager = androidx.compose.foundation.pager.rememberPagerState { pages }
                androidx.compose.foundation.pager.HorizontalPager(pager) { page ->
                    if (page == 0) HomeScreen(today, onStarted = onStartService) else FoodPage(today)
                }
            }
            else -> ActiveWorkout(active, today)
        }
    }
}

// --------------------------------------------------------------------------- home

@Composable
private fun HomeScreen(today: TodayPayload?, onStarted: () -> Unit) {
    val c = container()
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    // Finished today's session already (on either device)? Don't offer to start it again.
    val doneToday by produceState(false, today?.date) {
        value = today != null && c.sessions.completed().any { it.date == today.date && it.status == "COMPLETED" }
    }
    Screen(edgeButton = {
        when {
            today?.plan != null && !today.isRestDay && !doneToday -> EdgeButton(onClick = {
                scope.launch {
                    val plan = today.plan!!
                    // Start with a fresh session id so a stale plan never collides with history.
                    c.workout.start(plan.copy(sessionId = java.util.UUID.randomUUID().toString()))
                    onStarted()
                }
            }, buttonSize = EdgeButtonSize.Medium) { Text(stringResource(R.string.start)) }
            else -> EdgeButton(onClick = { syncing = true; scope.launch { c.refreshFromDataLayer(); c.pingPhone(); delay(1500); syncing = false } }, buttonSize = EdgeButtonSize.Small) {
                Text(if (syncing) "…" else stringResource(R.string.sync))
            }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Mark()
            Spacer(Modifier.height(6.dp))
            // Version check against the phone (docs/COMPATIBILITY.md): say which device needs updating.
            today?.phone?.let { ph ->
                val msg = when {
                    ph.requiresUpdateOfMe() || ph.dataVersion > app.myoza.domain.compat.Compat.DATA_VERSION -> R.string.update_watch_app
                    ph.requiresUpdateOfPeer() -> R.string.update_phone_app
                    else -> null
                }
                if (msg != null) Text(stringResource(msg), style = MaterialTheme.typography.bodySmall, color = pal.warning, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 4.dp))
            }
            when {
                today == null -> {
                    Text(stringResource(R.string.open_phone), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = pal.textSecondary)
                }
                doneToday -> {
                    Text(stringResource(R.string.done_today), style = MaterialTheme.typography.titleLarge, color = pal.textPrimary, textAlign = TextAlign.Center)
                    today.nextWorkoutLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = pal.textSecondary, textAlign = TextAlign.Center) }
                }
                today.isRestDay -> {
                    Text(stringResource(R.string.rest_day), style = MaterialTheme.typography.titleLarge, color = pal.textPrimary)
                    today.nextWorkoutLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = pal.textSecondary, textAlign = TextAlign.Center) }
                }
                else -> {
                    Text(stringResource(R.string.today), style = MaterialTheme.typography.labelSmall, color = pal.accent)
                    Text(today.workoutName ?: "", style = MaterialTheme.typography.titleLarge, color = pal.textPrimary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val p = today.plan
                    if (p != null) Text(stringResource(R.string.ex_sets_min, p.exercises.size, p.exercises.sumOf { it.sets.size }, today.estimatedMinutes ?: SessionMinutes.fallback(p)), style = MaterialTheme.typography.bodySmall, color = pal.textSecondary, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun Mark() {
    // Myoza mark: two-tone M (training + nutrition), same geometry as the launcher icon (108-unit viewport).
    Canvas(Modifier.size(26.dp)) {
        val k = size.width / 108f
        fun path(vararg pts: Float) = androidx.compose.ui.graphics.Path().apply {
            moveTo(pts[0] * k, pts[1] * k); var i = 2; while (i < pts.size) { lineTo(pts[i] * k, pts[i + 1] * k); i += 2 }; close()
        }
        drawPath(path(20f, 82f, 20f, 26f, 36.25f, 26f, 54f, 48.4f, 54f, 67.25f, 33f, 50.7f, 33f, 82f), Color(0xFFFF6B1F))
        drawPath(path(54f, 48.4f, 71.75f, 26f, 88f, 26f, 88f, 82f, 75f, 82f, 75f, 50.7f, 54f, 67.25f), Color(0xFFFFB15C))
    }
}

// --------------------------------------------------------------------------- active workout

@Composable
private fun ActiveWorkout(s: SessionState, today: TodayPayload?) {
    val pager = rememberPagerState(pageCount = { 3 })
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> MainPage(s, today)
                1 -> ExerciseQueue(s, today)
                else -> ActionsPage(s)
            }
        }
        HorizontalPageIndicator(pagerState = pager, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
    }
}

private fun nameOf(today: TodayPayload?, id: String) = today?.texts?.get(id)?.name ?: id.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun MainPage(s: SessionState, today: TodayPayload?) {
    val pending = s.awaitingConfirmation.lastOrNull()
    var editWeight by remember { mutableStateOf(false) }
    when {
        editWeight -> WeightEditor(s, onDone = { editWeight = false })
        pending != null -> ConfirmFlow(s, pending)
        s.stage == Stage.PREPARE || s.stage == Stage.WEIGH_IN -> PrepareScreen(s)
        s.stage == Stage.CARDIO -> CardioScreen(s)
        s.stage == Stage.WELLNESS || s.stage == Stage.COOLDOWN || s.cardio.endedAt != null -> FinishScreen(s)
        s.liftingComplete && s.activeKey == null && s.activeSetId == null -> LiftingDone(s)
        else -> SetScreen(s, today, onEditWeight = { editWeight = true })
    }
}

@Composable
private fun PrepareScreen(s: SessionState) {
    val c = container(); val scope = rememberCoroutineScope()
    Screen(edgeButton = { EdgeButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.stage(sid, Stage.LIFTING) } } }) { Text(stringResource(R.string.begin)) } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(s.plan.workoutName, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = pal.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.prepare_hint), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = pal.textSecondary)
        }
    }
}

/** Rest ring drawn around the round screen edge. */
@Composable
private fun EdgeRing(progress: Float, color: Color) {
    val track = pal.surfaceHigh
    Canvas(Modifier.fillMaxSize().padding(3.dp)) {
        val stroke = 7.dp.toPx()
        val d = min(size.width, size.height) - stroke
        val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
        drawArc(track, -90f, 360f, false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun SetScreen(s: SessionState, today: TodayPayload?, onEditWeight: () -> Unit) {
    val c = container(); val scope = rememberCoroutineScope()
    val now = rememberWearNow()
    val haptic = LocalHapticFeedback.current
    val ex = s.activeExercise ?: return
    val set = s.activeSet
    val done = s.completedWorkingSets(ex.key).size
    val target = s.nextTarget(ex.key)
    val restMs = s.restRemainingMs(now)
    val hr by c.sensors.heartRate.collectAsState()
    val reps by c.sensors.liveReps.collectAsState()
    val bodyweight = app.myoza.domain.model.ExerciseCatalog[ex.exerciseId]?.loadType == app.myoza.domain.model.LoadType.BODYWEIGHT
    Box(Modifier.fillMaxSize()) {
        if (restMs != null && restMs > 0 && set == null) {
            val total = ((s.restEndsAt ?: now) - (s.restStartedAt ?: now)).coerceAtLeast(1)
            EdgeRing(restMs / total.toFloat(), pal.accent)
        } else if (set != null) EdgeRing(1f, pal.accentDim)
        Screen(edgeButton = {
            if (set == null) EdgeButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); scope.launch { c.workout.startSet() } }, buttonSize = EdgeButtonSize.Medium) {
                Text(stringResource(if (s.remainingSets(ex.key) == 0) R.string.extra_set else R.string.start_set))
            } else EdgeButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch { val d = c.sensors.endSet(); c.workout.endSet(d.reps, d.confidence, d.avgHr, d.maxHr) }
            }, buttonSize = EdgeButtonSize.Medium, colors = ButtonDefaults.buttonColors(containerColor = pal.textPrimary, contentColor = Color.Black)) { Text(stringResource(R.string.end_set)) }
        }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(nameOf(today, ex.exerciseId), style = MaterialTheme.typography.titleSmall, color = pal.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                today?.texts?.get(ex.exerciseId)?.machineName?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = pal.accentBright, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(stringResource(R.string.set_x_of_y, done + 1, maxOf(ex.targets.size, done + 1)), style = MaterialTheme.typography.labelSmall, color = pal.textTertiary)
                Spacer(Modifier.height(2.dp))
                when {
                    set != null -> {
                        Text(clock(now - (set.startedAt ?: now)), style = bigNum, color = pal.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (reps > 0) Text("~$reps", style = MaterialTheme.typography.labelMedium, color = pal.info)
                            hr?.let { Text("♥ $it", style = MaterialTheme.typography.labelMedium, color = pal.danger) }
                        }
                    }
                    restMs != null && restMs > 0 -> {
                        Text(clock(restMs), style = bigNum, color = pal.accent, modifier = Modifier.clickable { scope.launch { c.workout.act { cmd, sid -> cmd.adjustRest(sid, 30) } } })
                        Text(if (bodyweight) stringResource(R.string.reps_x, target?.repMin ?: 0, target?.repMax ?: 0) else "${kg(s.nextWeight(ex.key))} kg · ${target?.repMin}–${target?.repMax}", style = MaterialTheme.typography.labelMedium, color = pal.textSecondary)
                    }
                    else -> {
                        if (!bodyweight) {
                            val w = s.nextWeight(ex.key)
                            if (w == null) Text(stringResource(R.string.set_weight), style = MaterialTheme.typography.titleMedium, color = pal.accentBright,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(pal.accentDim).clickable(onClick = onEditWeight).padding(horizontal = 14.dp, vertical = 8.dp))
                            else Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.clickable(onClick = onEditWeight)) {
                                Text(kg(w), style = bigNum, color = pal.textPrimary)
                                Text(" kg", style = MaterialTheme.typography.labelMedium, color = pal.textTertiary, modifier = Modifier.padding(bottom = 6.dp))
                            }
                        }
                        Text(stringResource(R.string.reps_x, target?.repMin ?: 0, target?.repMax ?: 0), style = MaterialTheme.typography.titleSmall, color = pal.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeightEditor(s: SessionState, onDone: () -> Unit) {
    val c = container(); val scope = rememberCoroutineScope()
    val ex = s.activeExercise ?: run { onDone(); return }
    var w by remember { mutableDoubleStateOf(s.nextWeight(ex.key) ?: 0.0) }
    val step = if (ex.incrementKg > 0) ex.incrementKg else 2.5
    val focus = remember { FocusRequester() }
    var acc by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Screen(edgeButton = { EdgeButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.weight(sid, ex.key, w) }; onDone() } }) { Text(stringResource(R.string.done)) } }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).onRotaryScrollEvent { e ->
                acc += e.verticalScrollPixels
                while (acc > 40f) { w += step; acc -= 40f }
                while (acc < -40f) { w = (w - step).coerceAtLeast(0.0); acc += 40f }
                true
            }.focusRequester(focus).focusable(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.weight), style = MaterialTheme.typography.labelSmall, color = pal.textTertiary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundStep("−") { w = (w - step).coerceAtLeast(0.0) }
                Text(kg(w), style = bigNum, color = pal.textPrimary, modifier = Modifier.padding(horizontal = 10.dp))
                RoundStep("+") { w += step }
            }
            Text(stringResource(R.string.turn_crown), style = MaterialTheme.typography.labelSmall, color = pal.textTertiary)
        }
    }
}

@Composable
private fun RoundStep(label: String, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(Modifier.size(44.dp).clip(CircleShape).background(pal.surfaceHigh).clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }, contentAlignment = Alignment.Center) {
        Text(label, style = midNum, color = pal.textPrimary)
    }
}

/** Two quick steps: reps (crown or ±), then a 1–5 difficulty tap that saves. */
@Composable
private fun ConfirmFlow(s: SessionState, set: LoggedSet) {
    val c = container(); val scope = rememberCoroutineScope()
    val ex = s.exercise(set.key)
    val target = ex?.targets?.lastOrNull()
    var reps by remember(set.setId) { mutableIntStateOf(set.reps ?: set.sensorReps ?: target?.repMax ?: 10) }
    LaunchedEffect(set.sensorReps) { if (set.sensorReps != null && set.reps == null) reps = set.sensorReps!! }
    var step by remember(set.setId) { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    var acc by remember { mutableFloatStateOf(0f) }
    val now = rememberWearNow()
    val restMs = s.restRemainingMs(now)
    LaunchedEffect(step) { if (step == 0) focus.requestFocus() }
    if (step == 0) {
        Box(Modifier.fillMaxSize()) {
            if (restMs != null && restMs > 0) EdgeRing(restMs / (((s.restEndsAt ?: now) - (s.restStartedAt ?: now)).coerceAtLeast(1)).toFloat(), pal.accent)
            Screen(edgeButton = { EdgeButton(onClick = { step = 1 }) { Text(stringResource(R.string.next)) } }) { pad ->
                Column(
                    Modifier.fillMaxSize().padding(pad).onRotaryScrollEvent { e ->
                        acc += e.verticalScrollPixels
                        while (acc > 45f) { reps++; acc -= 45f }
                        while (acc < -45f) { reps = (reps - 1).coerceAtLeast(0); acc += 45f }
                        true
                    }.focusRequester(focus).focusable(),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(stringResource(R.string.reps_done), style = MaterialTheme.typography.labelSmall, color = pal.textTertiary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundStep("−") { reps = (reps - 1).coerceAtLeast(0) }
                        Text("$reps", style = bigNum, color = pal.textPrimary, modifier = Modifier.padding(horizontal = 12.dp))
                        RoundStep("+") { reps++ }
                    }
                    set.sensorReps?.let { Text(stringResource(R.string.watch_counted, it), style = MaterialTheme.typography.labelSmall, color = pal.info) }
                    if (restMs != null && restMs > 0) Text(stringResource(R.string.rest_x, clock(restMs)), style = MaterialTheme.typography.labelSmall, color = pal.accent)
                }
            }
        }
    } else {
        val labels = listOf(R.string.d1, R.string.d2, R.string.d3, R.string.d4, R.string.d5)
        val list = rememberScalingLazyListState()
        ScreenScaffold(scrollState = list, timeText = { TimeText() }) { pad ->
            ScalingLazyColumn(state = list, contentPadding = pad, modifier = Modifier.fillMaxSize()) {
                item { ListHeader { Text(stringResource(R.string.how_hard)) } }
                items((1..5).toList()) { d ->
                    Button(
                        onClick = { scope.launch { c.workout.confirm(set.setId, reps, set.weightKg ?: set.plannedWeightKg, d) } },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.difficulty[d - 1].copy(alpha = 0.22f), contentColor = pal.textPrimary),
                        label = { Text("$d · ${stringResource(labels[d - 1])}") },
                    )
                }
                item { Button(onClick = { step = 0 }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors(), label = { Text(stringResource(R.string.back)) }) }
            }
        }
    }
}

@Composable
private fun LiftingDone(s: SessionState) {
    val c = container(); val scope = rememberCoroutineScope()
    Screen(edgeButton = {
        EdgeButton(onClick = { scope.launch { if (s.plan.cardio != null) c.workout.act { cmd, sid -> cmd.cardioStart(sid) } else c.workout.act { cmd, sid -> cmd.end(sid, false) } } }) {
            Text(stringResource(if (s.plan.cardio != null) R.string.start_cycling else R.string.finish))
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.weights_done), style = MaterialTheme.typography.titleMedium, color = pal.textPrimary)
            Text(stringResource(R.string.sets_logged, s.totalCompletedWorkingSets), style = MaterialTheme.typography.bodySmall, color = pal.textSecondary)
        }
    }
}

@Composable
private fun CardioScreen(s: SessionState) {
    val c = container(); val scope = rememberCoroutineScope()
    val now = rememberWearNow()
    val hr by c.sensors.heartRate.collectAsState()
    val plan = s.plan.cardio ?: return
    val start = s.cardio.startedAt ?: now
    val elapsed = (s.pausedAt ?: now) - start
    val minutes = elapsed / 60_000.0
    var acc = 0.0
    var seg = plan.segments.last()
    for (sg in plan.segments) { if (minutes < acc + sg.minutes) { seg = sg; break }; acc += sg.minutes }
    Box(Modifier.fillMaxSize()) {
        EdgeRing((minutes / plan.totalMinutes).toFloat(), pal.info)
        Screen(edgeButton = { EdgeButton(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.cardioEnd(sid, avgHr = hr) } } }) { Text(stringResource(R.string.end)) } }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.cycling), style = MaterialTheme.typography.labelSmall, color = pal.textTertiary)
                Text(clock(elapsed), style = bigNum, color = pal.textPrimary)
                Text("${seg.intensity.name.lowercase()} · ⁦${seg.rpmMin ?: 75}–${seg.rpmMax ?: 90} rpm⁩", style = MaterialTheme.typography.labelSmall, color = pal.textSecondary)
                hr?.let { Text("♥ $it", style = MaterialTheme.typography.labelMedium, color = pal.danger) }
            }
        }
    }
}

@Composable
private fun FinishScreen(s: SessionState) {
    val c = container(); val scope = rememberCoroutineScope()
    val now = rememberWearNow()
    Screen(edgeButton = { EdgeButton(onClick = { scope.launch { if (s.stage == Stage.WELLNESS) c.workout.act { cmd, sid -> cmd.wellnessEnd(sid) }; c.workout.act { cmd, sid -> cmd.end(sid, false) } } }) { Text(stringResource(R.string.finish)) } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (s.stage == Stage.WELLNESS) {
                Text(stringResource(R.string.sauna), style = MaterialTheme.typography.labelSmall, color = pal.warning)
                Text(clock(now - (s.wellness.startedAt ?: now)), style = bigNum, color = pal.textPrimary)
                Text(stringResource(R.string.sauna_hint), style = MaterialTheme.typography.labelSmall, color = pal.textSecondary, textAlign = TextAlign.Center)
            } else {
                Text(stringResource(R.string.cooldown), style = MaterialTheme.typography.titleSmall, color = pal.info)
                Spacer(Modifier.height(6.dp))
                if (s.plan.wellness != null) Button(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.wellnessStart(sid) } } }, label = { Text(stringResource(R.string.start_sauna)) }, colors = ButtonDefaults.filledTonalButtonColors())
            }
        }
    }
}

@Composable
private fun ExerciseQueue(s: SessionState, today: TodayPayload?) {
    val c = container(); val scope = rememberCoroutineScope()
    val list = rememberScalingLazyListState()
    ScreenScaffold(scrollState = list, timeText = { TimeText() }) { pad ->
        ScalingLazyColumn(state = list, contentPadding = pad, modifier = Modifier.fillMaxSize()) {
            item { ListHeader { Text(stringResource(R.string.exercises)) } }
            items(s.exercises.sortedBy { it.order }) { e ->
                val done = s.completedWorkingSets(e.key).size
                val mark = when (e.status) { ExerciseStatus.DONE -> "✓"; ExerciseStatus.SKIPPED -> "–"; ExerciseStatus.POSTPONED -> "⏱"; ExerciseStatus.ACTIVE -> "▶"; else -> "" }
                Button(
                    onClick = { scope.launch { if (e.status == ExerciseStatus.SKIPPED) c.workout.act { cmd, sid -> cmd.restore(sid, e.key) }; c.workout.act { cmd, sid -> cmd.select(sid, e.key) } } },
                    enabled = s.activeSetId == null, modifier = Modifier.fillMaxWidth(),
                    colors = if (s.activeKey == e.key) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                    label = { Text("$mark ${nameOf(today, e.exerciseId)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = { Text("$done/${e.targets.size}") },
                )
            }
        }
    }
}

@Composable
private fun ActionsPage(s: SessionState) {
    val c = container(); val scope = rememberCoroutineScope()
    val list = rememberScalingLazyListState()
    var confirmEnd by remember { mutableStateOf(false) }
    val key = s.activeKey
    ScreenScaffold(scrollState = list, timeText = { TimeText() }) { pad ->
        ScalingLazyColumn(state = list, contentPadding = pad, modifier = Modifier.fillMaxSize()) {
            item { ListHeader { Text(stringResource(R.string.actions)) } }
            if (key != null && s.activeSetId == null) {
                item { Button(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.postpone(sid, key, "busy") } } }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.machine_busy)) }, secondaryLabel = { Text(stringResource(R.string.do_later)) }, colors = ButtonDefaults.filledTonalButtonColors()) }
                item { Button(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.skip(sid, key) } } }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.skip_exercise)) }, colors = ButtonDefaults.filledTonalButtonColors()) }
                item { Button(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.addSet(sid, key) } } }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.add_set)) }, colors = ButtonDefaults.filledTonalButtonColors()) }
                item { Button(onClick = { scope.launch { c.workout.act { cmd, sid -> cmd.skipRest(sid) } } }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.skip_rest)) }, colors = ButtonDefaults.filledTonalButtonColors()) }
            }
            item { Button(onClick = { scope.launch { c.workout.act { cmd, sid -> if (s.isPaused) cmd.resume(sid) else cmd.pause(sid) } } }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(if (s.isPaused) R.string.resume else R.string.pause)) }, colors = ButtonDefaults.filledTonalButtonColors()) }
            item {
                Button(onClick = { if (confirmEnd) scope.launch { c.workout.act { cmd, sid -> cmd.end(sid, !s.liftingComplete) } } else confirmEnd = true }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(if (confirmEnd) R.string.tap_to_confirm else R.string.end_workout)) },
                    colors = ButtonDefaults.buttonColors(containerColor = pal.danger.copy(alpha = 0.25f), contentColor = pal.textPrimary))
            }
        }
    }
}
