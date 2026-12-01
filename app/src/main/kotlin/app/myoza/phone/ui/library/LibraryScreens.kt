package app.myoza.phone.ui.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.MachineEntity
import app.myoza.designsystem.demo.ExerciseDemo
import app.myoza.domain.model.BodyRegion
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.region
import app.myoza.phone.R
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.progress.regionLabel
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun LibraryScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var query by remember { mutableStateOf("") }
    var region by remember { mutableStateOf<BodyRegion?>(null) }
    val settings by c.settings.settings.collectAsState(initial = null)
    val collator = remember(lang) { java.text.Collator.getInstance(Locale.forLanguageTag(lang)).apply { strength = java.text.Collator.PRIMARY } }
    val list = ExerciseCatalog.liftingExercises.filter { e ->
        (region == null || e.primary.firstOrNull()?.region() == region) &&
            (query.isBlank() || c.texts.name(e.id, lang).contains(query, true) || (settings?.let { c.texts.machineName(e.id, lang, it.machineLanguage) } ?: "").contains(query, true))
    }.let { l ->
        // "All" is an A–Z index (locale-aware); the region tabs keep the curated movement order.
        if (region == null) l.sortedWith(compareBy(collator) { c.texts.name(it.id, lang) }) else l
    }
    Column(Modifier.fillMaxSize().background(rm.background).statusBarsPadding()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tab_library), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { nav.navigate(Routes.GYM) }) { Icon(Icons.Rounded.Store, null, tint = rm.accent); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.my_gym), color = rm.accent) }
        }
        OutlinedTextField(query, { query = it }, placeholder = { Text(stringResource(R.string.search_exercises)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), shape = RoundedCornerShape(18.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectPill(stringResource(R.string.all), region == null, { region = null })
            BodyRegion.entries.filter { it != BodyRegion.CARDIO }.forEach { r -> SelectPill(regionLabel(r), region == r, { region = r }) }
        }
        LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 96.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { e ->
                Column(Modifier.clip(RoundedCornerShape(20.dp)).background(rm.surfaceRaised).border(1.dp, rm.outline, RoundedCornerShape(20.dp)).clickable { nav.navigate(Routes.exercise(e.id)) }) {
                    Box(Modifier.fillMaxWidth().height(120.dp).background(rm.surface)) { ExerciseDemo(e.id, Modifier.fillMaxSize().padding(6.dp), staticProgress = 0.55f) }
                    Column(Modifier.padding(12.dp)) {
                        Text(c.texts.text(e.id, lang)?.shortName ?: e.id, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val m = settings?.let { c.texts.machineName(e.id, lang, it.machineLanguage) }
                        Text(m ?: regionLabel(e.primary.first().region()), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun ExerciseDetailScreen(nav: NavHostController, exerciseId: String) {
    val c = LocalContainer.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val t = c.texts.text(exerciseId, lang)
    val def = ExerciseCatalog[exerciseId]
    val settings by c.settings.settings.collectAsState(initial = null)
    var machines by remember { mutableStateOf<List<MachineEntity>>(emptyList()) }
    LaunchedEffect(exerciseId) { machines = c.machines.forExercise(exerciseId) }
    var expanded by remember { mutableStateOf(false) }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(t?.shortName ?: exerciseId, onBack = { nav.popBackStack() }, actions = {
        IconButton(onClick = { nav.navigate(Routes.history(exerciseId)) }) { Icon(Icons.Rounded.Insights, stringResource(R.string.history)) }
    }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(28.dp)).background(rm.surface).border(1.dp, rm.outline, RoundedCornerShape(28.dp))) {
                    ExerciseDemo(exerciseId, Modifier.fillMaxSize().padding(12.dp), description = t?.name ?: "")
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(0f to R.string.start_position, 1f to R.string.finish_position).forEach { (p, label) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(rm.surface).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ExerciseDemo(exerciseId, Modifier.fillMaxWidth().height(100.dp), staticProgress = p)
                            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = rm.textSecondary)
                        }
                    }
                }
                if (!app.myoza.designsystem.demo.Demos.isDedicated(exerciseId)) Text(stringResource(R.string.demo_shared_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            item {
                Text(t?.name ?: exerciseId, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
                settings?.let { s -> c.texts.machineName(exerciseId, lang, s.machineLanguage)?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = rm.accentBright) } }
                def?.let { d ->
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        d.primary.forEach { Pill(muscleLabel(it), color = rm.onAccent, background = rm.accent) }
                        d.secondary.forEach { Pill(muscleLabel(it)) }
                    }
                }
            }
            if (!t?.commonMistake.isNullOrBlank()) item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(rm.warning.copy(alpha = 0.1f)).padding(14.dp)) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = rm.warning)
                    Spacer(Modifier.width(10.dp))
                    Column { Overline(stringResource(R.string.common_mistake), color = rm.warning); Text(t!!.commonMistake, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary) }
                }
            }
            if (t != null) {
                item { StepList(stringResource(R.string.setup), t.setup, Icons.Rounded.Tune) }
                item { StepList(stringResource(R.string.execution), t.execution, Icons.Rounded.PlayCircle) }
                if (t.cues.isNotEmpty()) item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { t.cues.forEach { Pill("“$it”", color = rm.textPrimary) } }
                }
                if (t.tutorial.isNotBlank()) item {
                    RmCard(onClick = { expanded = !expanded }, modifier = Modifier.animateContentSize()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.detailed_tutorial), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = rm.textSecondary)
                        }
                        if (expanded) Text(t.tutorial, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            item { ExerciseAskCard(exerciseId) }
            item {
                SectionHeader(stringResource(R.string.my_machines), action = stringResource(R.string.add), onAction = { nav.navigate(Routes.machine(null, exerciseId)) })
                if (machines.isEmpty()) Text(stringResource(R.string.no_machine_yet), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                machines.forEach { m -> MachineRow(m) { nav.navigate(Routes.machine(m.id, exerciseId)) } }
            }
            val alts = ExerciseCatalog.alternativesFor(exerciseId).take(6)
            if (alts.isNotEmpty()) item {
                SectionHeader(stringResource(R.string.alternatives))
                alts.forEach { a ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { nav.navigate(Routes.exercise(a.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(rm.surface)) { ExerciseDemo(a.id, Modifier.fillMaxSize().padding(2.dp), staticProgress = 0.5f) }
                        Spacer(Modifier.width(12.dp))
                        Text(c.texts.name(a.id, lang), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
                    }
                }
            }
        }
    }
}

/** Quick AI help for one exercise (cheapest model): personal setup (cached) or a free question. Hidden without a key. */
@Composable
private fun ExerciseAskCard(exerciseId: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var aiOk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    if (!aiOk) return
    var question by remember(exerciseId) { mutableStateOf("") }
    var answer by remember(exerciseId) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun show(o: app.myoza.phone.ai.AiOutcome<String>) {
        answer = when (o) {
            is app.myoza.phone.ai.AiOutcome.Ok -> o.value
            is app.myoza.phone.ai.AiOutcome.Unavailable -> ctx.getString(R.string.ai_unavailable_x, o.reason.name.lowercase().replace('_', ' '))
        }
    }
    fun ask(block: suspend () -> app.myoza.phone.ai.AiOutcome<String>) {
        if (busy) return
        busy = true
        scope.launch { show(c.scope.async { block() }.await()); busy = false }
    }
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = rm.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ask_coach_exercise), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton(stringResource(R.string.setup_for_me), { ask { app.myoza.phone.ai.QuickAi.exerciseSetup(c, exerciseId) } }, height = 42.dp, icon = Icons.Rounded.Tune)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            question, { question = it.take(500) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            placeholder = { Text(stringResource(R.string.ask_exercise_hint), color = rm.textTertiary) },
            trailingIcon = {
                IconButton(onClick = { val q = question.trim(); if (q.isNotEmpty()) { question = ""; ask { app.myoza.phone.ai.QuickAi.exerciseQuestion(c, exerciseId, q) } } }, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), tint = rm.accent)
                }
            },
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = rm.accent)
        answer?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.padding(top = 10.dp)) }
    }
}

@Composable
fun muscleLabel(m: app.myoza.domain.model.MuscleGroup): String {
    val id = when (m) {
        app.myoza.domain.model.MuscleGroup.CHEST -> R.string.m_chest; app.myoza.domain.model.MuscleGroup.UPPER_CHEST -> R.string.m_upper_chest
        app.myoza.domain.model.MuscleGroup.LATS -> R.string.m_lats; app.myoza.domain.model.MuscleGroup.UPPER_BACK -> R.string.m_upper_back
        app.myoza.domain.model.MuscleGroup.LOWER_BACK -> R.string.m_lower_back; app.myoza.domain.model.MuscleGroup.FRONT_DELTS -> R.string.m_front_delts
        app.myoza.domain.model.MuscleGroup.SIDE_DELTS -> R.string.m_side_delts; app.myoza.domain.model.MuscleGroup.REAR_DELTS -> R.string.m_rear_delts
        app.myoza.domain.model.MuscleGroup.BICEPS -> R.string.m_biceps; app.myoza.domain.model.MuscleGroup.TRICEPS -> R.string.m_triceps
        app.myoza.domain.model.MuscleGroup.FOREARMS -> R.string.m_forearms; app.myoza.domain.model.MuscleGroup.ABS -> R.string.m_abs
        app.myoza.domain.model.MuscleGroup.OBLIQUES -> R.string.m_obliques; app.myoza.domain.model.MuscleGroup.QUADS -> R.string.m_quads
        app.myoza.domain.model.MuscleGroup.HAMSTRINGS -> R.string.m_hamstrings; app.myoza.domain.model.MuscleGroup.GLUTES -> R.string.m_glutes
        app.myoza.domain.model.MuscleGroup.CALVES -> R.string.m_calves; app.myoza.domain.model.MuscleGroup.ADDUCTORS -> R.string.m_adductors
        app.myoza.domain.model.MuscleGroup.CARDIO -> R.string.region_cardio
    }
    return stringResource(id)
}

@Composable
private fun StepList(title: String, steps: List<String>, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    if (steps.isEmpty()) return
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = rm.accent); Spacer(Modifier.width(8.dp)); Text(title, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary) }
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(top = 10.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = rm.accent, modifier = Modifier.width(22.dp))
                Text(s, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
            }
        }
    }
}

@Composable
private fun MachineRow(m: MachineEntity, onClick: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp = remember(m.photoPath) { m.photoPath?.let { runCatching { BitmapFactory.decodeFile(File(ctx.filesDir, it).path) }.getOrNull() } }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(rm.surfaceRaised).clickable(onClick = onClick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(rm.surfaceHigh), contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) else Icon(Icons.Rounded.FitnessCenter, null, tint = rm.textTertiary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.name, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
            Text(listOfNotNull(m.manufacturer.takeIf { it.isNotBlank() }, m.area.takeIf { it.isNotBlank() }, m.seatPosition.takeIf { it.isNotBlank() }?.let { stringResource(R.string.seat_x, it) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (m.isDefault) Pill(stringResource(R.string.default_label), color = rm.accent)
    }
}

@Composable
fun GymScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val machines by c.machines.machines.collectAsState(initial = emptyList())
    val profile by c.profiles.profile.collectAsState(initial = null)
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(profile?.gymName?.ifBlank { null } ?: stringResource(R.string.my_gym), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Text(stringResource(R.string.gym_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            if (machines.isEmpty()) item { EmptyState(stringResource(R.string.no_machines_title), stringResource(R.string.no_machines_body), icon = Icons.Rounded.Store) }
            machines.groupBy { it.area.ifBlank { "—" } }.forEach { (area, list) ->
                item(area) { Overline(area, modifier = Modifier.padding(top = 12.dp)) }
                items(list, key = { it.id }) { m -> Column { MachineRow(m) { nav.navigate(Routes.machine(m.id, m.exerciseId)) }; Text(c.texts.name(m.exerciseId, lang), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.padding(start = 12.dp)) } }
            }
        }
    }
}

@Composable
fun MachineEditScreen(nav: NavHostController, machineId: String?, exerciseId: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var m by remember { mutableStateOf<MachineEntity?>(null) }
    LaunchedEffect(machineId) {
        m = machineId?.let { c.machines.byId(it) } ?: MachineEntity(
            id = c.machines.newId(), exerciseId = exerciseId, name = c.texts.name(exerciseId, lang),
            incrementKg = ExerciseCatalog[exerciseId]?.defaultIncrementKg, createdAt = 0, updatedAt = 0,
        )
    }
    val cur = m ?: return
    val defaultName = remember(exerciseId) { c.texts.name(exerciseId, lang) }
    var shots by remember(cur.id) { mutableStateOf(machinePhotos(ctx, cur.id)) }
    var scanning by remember { mutableStateOf(false) }
    var scanMsg by remember { mutableStateOf<String?>(null) }
    var aiOk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    val input = app.myoza.phone.photos.rememberPhotoInput(maxPick = 4) { uris ->
        scanning = aiOk; scanMsg = null
        c.scope.launch {
            // Save the new photos (first one becomes the machine's cover photo).
            val saved = withContext(Dispatchers.IO) {
                uris.mapNotNull { u -> runCatching { app.myoza.phone.photos.Images.load(ctx, u, 1800) }.getOrNull() }.map { bmp ->
                    val n = machinePhotos(ctx, cur.id).size
                    val f = File(ctx.filesDir, if (n == 0) "machines/${cur.id}.jpg" else "machines/${cur.id}_${n + 1}.jpg")
                    app.myoza.phone.photos.Images.save(bmp, f, 88); bmp
                }
            }
            shots = machinePhotos(ctx, cur.id)
            m = (m ?: cur).let { x -> if (x.photoPath == null && shots.isNotEmpty()) x.copy(photoPath = "machines/${cur.id}.jpg") else x }
            if (!aiOk || saved.isEmpty()) { scanning = false; return@launch }
            // Read all photos together (up to 4) and fill only empty fields, so nothing you typed is overwritten.
            val imgs = withContext(Dispatchers.IO) { shots.takeLast(4).mapNotNull { app.myoza.phone.photos.Images.loadFile(it, 1600) }.map { app.myoza.phone.photos.Images.jpegForAi(it) } }
            when (val out = app.myoza.phone.ai.PhotoScan.machine(c, exerciseId, imgs)) {
                is app.myoza.phone.ai.AiOutcome.Ok -> {
                    val r = out.value
                    fun keep(cur: String, v: String?) = if (cur.isBlank() && !v.isNullOrBlank()) v.trim() else cur
                    val anything = listOf(r.name, r.manufacturer, r.model, r.seatPosition, r.notes).any { !it.isNullOrBlank() } || r.incrementKg != null || r.weightStepKg != null
                    m = (m ?: cur).let { x ->
                        x.copy(
                            name = if ((x.name.isBlank() || x.name == defaultName) && !r.name.isNullOrBlank()) r.name.trim() else x.name,
                            manufacturer = keep(x.manufacturer, r.manufacturer), model = keep(x.model, r.model),
                            seatPosition = keep(x.seatPosition, r.seatPosition), backrest = keep(x.backrest, r.backrest),
                            padPosition = keep(x.padPosition, r.padPosition), grip = keep(x.grip, r.grip),
                            incrementKg = r.incrementKg?.takeIf { it > 0 } ?: x.incrementKg,
                            weightStepKg = x.weightStepKg ?: r.weightStepKg?.takeIf { it > 0 },
                            minWeightKg = if (x.minWeightKg == 0.0) r.minWeightKg ?: 0.0 else x.minWeightKg,
                            maxWeightKg = x.maxWeightKg ?: r.maxWeightKg?.takeIf { it > 0 },
                            notes = if (x.notes.isBlank()) r.notes?.trim().orEmpty() else x.notes,
                        )
                    }
                    scanMsg = ctx.getString(if (anything) R.string.scan_filled else R.string.scan_nothing)
                }
                is app.myoza.phone.ai.AiOutcome.Unavailable -> scanMsg = ctx.getString(R.string.ai_unavailable_x, out.reason.name.lowercase().replace('_', ' '))
            }
            scanning = false
        }
    }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.machine_settings), onBack = { nav.popBackStack() }) },
        bottomBar = { Box(Modifier.navigationBarsPadding().padding(16.dp)) { PrimaryButton(stringResource(R.string.save), { scope.launch { c.machines.save(m ?: cur); nav.popBackStack() } }, Modifier.fillMaxWidth()) } }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                if (shots.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(22.dp)).background(rm.surface).clickable { input.takePhoto() }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                            Icon(Icons.Rounded.PhotoCamera, null, tint = rm.textTertiary)
                            Text(stringResource(R.string.take_machine_photo), color = rm.textTertiary)
                            if (aiOk) Text(stringResource(R.string.machine_scan_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                } else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shots.forEach { f ->
                        val b = remember(f.path, shots.size) { runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull() }
                        Box(Modifier.size(120.dp, 150.dp).clip(RoundedCornerShape(16.dp)).background(rm.surface)) { b?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    SecondaryButton(stringResource(R.string.take_photo), { input.takePhoto() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoCamera, height = 44.dp)
                    SecondaryButton(stringResource(R.string.choose_photos), { input.pickPhotos() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoLibrary, height = 44.dp)
                }
                if (scanning) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = rm.accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.reading_machine), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
                scanMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.accentBright, modifier = Modifier.padding(top = 6.dp)) }
                Text(stringResource(R.string.machine_history_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            item { Field(stringResource(R.string.name), cur.name) { m = cur.copy(name = it) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(stringResource(R.string.manufacturer), cur.manufacturer, Modifier.weight(1f)) { m = cur.copy(manufacturer = it) }; Field(stringResource(R.string.model), cur.model, Modifier.weight(1f)) { m = cur.copy(model = it) } } }
            item { Field(stringResource(R.string.gym_area), cur.area) { m = cur.copy(area = it) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(stringResource(R.string.seat), cur.seatPosition, Modifier.weight(1f)) { m = cur.copy(seatPosition = it) }; Field(stringResource(R.string.backrest), cur.backrest, Modifier.weight(1f)) { m = cur.copy(backrest = it) } } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(stringResource(R.string.pad), cur.padPosition, Modifier.weight(1f)) { m = cur.copy(padPosition = it) }; Field(stringResource(R.string.grip), cur.grip, Modifier.weight(1f)) { m = cur.copy(grip = it) } } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(stringResource(R.string.increment_kg), cur.incrementKg?.let(::fmtKg) ?: "", Modifier.weight(1f), numeric = true) { m = cur.copy(incrementKg = it.replace(',', '.').toDoubleOrNull()) }
                    Field(stringResource(R.string.stack_step_kg), cur.weightStepKg?.let(::fmtKg) ?: "", Modifier.weight(1f), numeric = true) { m = cur.copy(weightStepKg = it.replace(',', '.').toDoubleOrNull()) }
                }
            }
            item { Field(stringResource(R.string.notes), cur.notes, singleLine = false) { m = cur.copy(notes = it) } }
            item { SettingRow(stringResource(R.string.default_for_exercise), trailing = { RmSwitch(cur.isDefault) { m = cur.copy(isDefault = it) } }) }
        }
    }
}

/** Photos of one machine: machines/<id>.jpg (cover) then machines/<id>_2.jpg … */
private fun machinePhotos(ctx: android.content.Context, id: String): List<File> {
    val dir = File(ctx.filesDir, "machines")
    return (listOf(File(dir, "$id.jpg")) + (2..8).map { File(dir, "${id}_$it.jpg") }).filter { it.exists() }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier, numeric: Boolean = false, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = singleLine, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default)
}
