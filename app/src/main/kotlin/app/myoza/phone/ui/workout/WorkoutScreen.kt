package app.myoza.phone.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.session.SessionState
import app.myoza.domain.session.Stage
import app.myoza.phone.R
import app.myoza.phone.ai.ReportService
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Live clock for timers; ticks 4×/s while a workout screen is visible. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    return now
}

@Composable
fun WorkoutScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    // (loaded, state): only treat "no session" as final once the first value has arrived.
    val loaded by produceState<Pair<Boolean, SessionState?>>(false to null) { c.workout.active.collect { value = true to it } }
    val stateOrNull = loaded.second
    val settings by c.settings.settings.collectAsState(initial = null)
    var lastSessionId by remember { mutableStateOf<String?>(null) }
    var showList by remember { mutableStateOf(false) }
    var showEnd by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(settings?.keepScreenOn) { view.keepScreenOn = settings?.keepScreenOn == true; onDispose { view.keepScreenOn = false } }

    val s = stateOrNull
    LaunchedEffect(s?.sessionId) { if (s != null) lastSessionId = s.sessionId }
    if (!loaded.first) {
        Box(Modifier.fillMaxSize().background(rm.background), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = rm.accent) }
        return
    }
    if (s == null) {
        // Session finished (here or on the watch): go to its report.
        LaunchedEffect(Unit) {
            val sid = lastSessionId
            if (sid != null) {
                delay(300)
                var report = c.reports.find(ReportService.TYPE_WORKOUT, sid)
                if (report == null) { c.reportService.onSessionCompleted(sid); report = c.reports.find(ReportService.TYPE_WORKOUT, sid) }
                nav.navigate(report?.let { Routes.report(it.id) } ?: Routes.session(sid)) { popUpTo(Routes.TODAY) }
            } else nav.popBackStack()
        }
        Box(Modifier.fillMaxSize().background(rm.background), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = rm.accent) }
        return
    }
    val now = rememberNow()
    BackHandler { nav.popBackStack() }

    Scaffold(
        containerColor = rm.background,
        topBar = {
            WorkoutTopBar(s, now, onBack = { nav.popBackStack() }, onList = { showList = true }, menu = menu, onMenu = { menu = it },
                onPause = { scope.launch { c.workout.act { cmd, sid -> if (s.isPaused) cmd.resume(sid) else cmd.pause(sid) } } },
                onEnd = { showEnd = true })
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            AnimatedContent(targetState = stageGroup(s), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "stage") { g ->
                when (g) {
                    StageGroup.PREPARE -> PrepareStage(s, onWeighIn = { nav.navigate(Routes.weighIn(s.sessionId)) })
                    StageGroup.LIFTING -> LiftingStage(s, now, onOpenExercise = { nav.navigate(Routes.exercise(it)) }, onOpenList = { showList = true }, onMachine = { ex, m -> nav.navigate(Routes.machine(m, ex)) })
                    StageGroup.LIFTING_DONE -> LiftingDoneStage(s)
                    StageGroup.CARDIO -> CardioStage(s, now)
                    StageGroup.COOLDOWN -> CooldownStage(s, now, onFinish = { scope.launch { c.workout.act { cmd, sid -> cmd.end(sid, early = false) } } })
                    StageGroup.WELLNESS -> SaunaStage(s, now, onFinish = { scope.launch { c.workout.act { cmd, sid -> cmd.wellnessEnd(sid) }; c.workout.act { cmd, sid -> cmd.end(sid, early = false) } } })
                }
            }
            if (s.isPaused) PausedOverlay(onResume = { scope.launch { c.workout.act { cmd, sid -> cmd.resume(sid) } } })
        }
    }
    // Discreet Set Mode: the whole screen goes pure black with one grey button (phone only; brightness untouched).
    val discreet = settings?.discreetMode == true && s.activeSetId != null
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    DisposableEffect(discreet) {
        val w = activity?.window
        val ctl = w?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        if (discreet) { ctl?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; ctl?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
        else ctl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { ctl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    if (discreet) androidx.compose.ui.window.Dialog(
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { dw ->
            SideEffect {
                dw.setDimAmount(0f)
                val c2 = androidx.core.view.WindowCompat.getInsetsController(dw, dw.decorView)
                c2.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c2.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
        DiscreetOverlay(onEnd = { scope.launch { c.workout.endSet() } })
    }

    if (showList) ExerciseListSheet(s, onDismiss = { showList = false })
    if (showEnd) EndWorkoutDialog(s, onDismiss = { showEnd = false }, onEnd = { early ->
        showEnd = false
        scope.launch { c.workout.act { cmd, sid -> cmd.end(sid, early) } }
    }, onDiscard = {
        showEnd = false
        scope.launch { c.workout.act { cmd, sid -> cmd.discard(sid) }; nav.popBackStack(Routes.TODAY, false) }
    })
}

enum class StageGroup { PREPARE, LIFTING, LIFTING_DONE, CARDIO, COOLDOWN, WELLNESS }

fun stageGroup(s: SessionState): StageGroup = when {
    s.stage == Stage.WELLNESS -> StageGroup.WELLNESS
    s.stage == Stage.COOLDOWN || s.cardio.endedAt != null -> StageGroup.COOLDOWN
    s.stage == Stage.CARDIO -> StageGroup.CARDIO
    s.stage == Stage.PREPARE || s.stage == Stage.WEIGH_IN -> StageGroup.PREPARE
    s.activeSetId == null && s.awaitingConfirmation.isEmpty() && s.liftingComplete && s.activeKey == null -> StageGroup.LIFTING_DONE
    else -> StageGroup.LIFTING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutTopBar(s: SessionState, now: Long, onBack: () -> Unit, onList: () -> Unit, menu: Boolean, onMenu: (Boolean) -> Unit, onPause: () -> Unit, onEnd: () -> Unit) {
    val eta = Instant.ofEpochMilli(now + s.estimatedRemainingMs(now)).atZone(ZoneId.systemDefault()).toLocalTime()
    Column(Modifier.background(rm.background)) {
        TopAppBar(
            title = {
                Column {
                    Text(s.plan.workoutName, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${fmtClock(s.elapsedMs(now))} · ${stringResource(R.string.done_around, eta.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))}", style = MaterialTheme.typography.labelMedium, color = rm.textTertiary)
                }
            },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.minimize)) } },
            actions = {
                IconButton(onClick = onList) { Icon(Icons.Rounded.FormatListNumbered, stringResource(R.string.exercises)) }
                IconButton(onClick = onPause) { Icon(if (s.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, stringResource(if (s.isPaused) R.string.resume else R.string.pause)) }
                Box {
                    IconButton(onClick = { onMenu(true) }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(menu, { onMenu(false) }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.end_workout)) }, leadingIcon = { Icon(Icons.Rounded.Flag, null) }, onClick = { onMenu(false); onEnd() })
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = rm.background, navigationIconContentColor = rm.textPrimary, actionIconContentColor = rm.textSecondary),
        )
        val total = s.totalPlannedWorkingSets.coerceAtLeast(1)
        LinearProgressIndicator(
            progress = { (s.totalCompletedWorkingSets.toFloat() / total).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp), color = rm.accent, trackColor = rm.surfaceHigh, drawStopIndicator = {},
        )
    }
}

@Composable
private fun PausedOverlay(onResume: () -> Unit) {
    Box(Modifier.fillMaxSize().background(rm.background.copy(alpha = 0.92f)).clickable(MutableInteractionSource(), null) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Pause, null, tint = rm.accent, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.workout_paused), style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
            Text(stringResource(R.string.timers_frozen), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
            Spacer(Modifier.height(24.dp))
            PrimaryButton(stringResource(R.string.resume), onResume, icon = Icons.Rounded.PlayArrow)
        }
    }
}

/** Discreet Set Mode overlay: true black, single unobtrusive control. */
@Composable
private fun DiscreetOverlay(onEnd: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(MutableInteractionSource(), null) {}, contentAlignment = Alignment.BottomCenter) {
        TextButton(onClick = onEnd, modifier = Modifier.padding(bottom = 72.dp).size(width = 180.dp, height = 64.dp)) {
            Text(stringResource(R.string.end_set), color = Color(0xFF3C3C40), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun EndWorkoutDialog(s: SessionState, onDismiss: () -> Unit, onEnd: (Boolean) -> Unit, onDiscard: () -> Unit) {
    var confirmDiscard by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = rm.surfaceRaised,
        title = { Text(stringResource(R.string.end_workout_q), color = rm.textPrimary) },
        text = {
            Column {
                Text(stringResource(R.string.end_workout_body, s.totalCompletedWorkingSets, s.totalPlannedWorkingSets), color = rm.textSecondary)
                if (confirmDiscard) Text(stringResource(R.string.discard_warning), color = rm.danger, modifier = Modifier.padding(top = 10.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onEnd(!s.liftingComplete) }) { Text(stringResource(R.string.save_and_end), color = rm.accent) } },
        dismissButton = {
            Row {
                if (s.sets.isEmpty() || confirmDiscard) TextButton(onClick = { if (confirmDiscard || s.sets.isEmpty()) onDiscard() else confirmDiscard = true }) { Text(stringResource(R.string.discard), color = rm.danger) }
                else TextButton(onClick = { confirmDiscard = true }) { Text(stringResource(R.string.discard), color = rm.textTertiary) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.keep_going), color = rm.textSecondary) }
            }
        },
    )
}
