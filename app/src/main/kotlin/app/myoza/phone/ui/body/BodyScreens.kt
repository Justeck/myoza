package app.myoza.phone.ui.body

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.MeasurementEntity
import app.myoza.data.db.ProgressPhotoEntity
import app.myoza.domain.model.KartingConfig
import app.myoza.domain.model.WeightGoalKind
import app.myoza.domain.model.MetricKind
import app.myoza.domain.model.ScaleProfile
import app.myoza.domain.model.evaluate
import app.myoza.phone.R
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.progress.fmtDate
import app.myoza.phone.ui.theme.Numerals
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@Composable
fun metricLabel(k: MetricKind): String = stringResource(when (k) {
    MetricKind.WEIGHT -> R.string.mk_weight; MetricKind.BODY_FAT_PERCENT -> R.string.mk_body_fat; MetricKind.FAT_MASS -> R.string.mk_fat_mass
    MetricKind.MUSCLE_MASS -> R.string.mk_muscle; MetricKind.SKELETAL_MUSCLE_MASS -> R.string.mk_skeletal; MetricKind.BONE_MASS -> R.string.mk_bone
    MetricKind.BODY_WATER_PERCENT -> R.string.mk_water; MetricKind.VISCERAL_FAT -> R.string.mk_visceral; MetricKind.BMI -> R.string.mk_bmi
    MetricKind.BMR -> R.string.mk_bmr; MetricKind.METABOLIC_AGE -> R.string.mk_meta_age; MetricKind.PROTEIN_PERCENT -> R.string.mk_protein
    MetricKind.CUSTOM -> R.string.mk_custom; MetricKind.WAIST_CM -> R.string.mk_waist; MetricKind.CHEST_CM -> R.string.mk_chest
    MetricKind.SHOULDERS_CM -> R.string.mk_shoulders; MetricKind.ARM_CM -> R.string.mk_arm; MetricKind.THIGH_CM -> R.string.mk_thigh
    MetricKind.NECK_CM -> R.string.mk_neck; MetricKind.HIPS_CM -> R.string.mk_hips; MetricKind.CALF_CM -> R.string.mk_calf
})

@Composable
fun BodyScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val measurements by c.body.measurements.collectAsState(initial = emptyList())
    val photos by c.body.photos.collectAsState(initial = emptyList())
    val profile by c.profiles.profile.collectAsState(initial = null)
    var editKarting by remember { mutableStateOf(false) }
    val weights = measurements.filter { it.kind == MetricKind.WEIGHT.name }.sortedBy { it.takenAt }
    val settings by c.settings.settings.collectAsState(initial = null)
    var photoBusy by remember { mutableStateOf(false) }
    var photoMsg by remember { mutableStateOf<String?>(null) }
    var showAligned by remember { mutableStateOf(true) }
    var viewing by remember { mutableStateOf<ProgressPhotoEntity?>(null) }
    var photoTick by remember { mutableIntStateOf(0) }
    // Catch up: align photos added before analysis was on or before the on-device model finished downloading.
    LaunchedEffect(settings?.photoAnalysis, photos.size) {
        if (settings?.photoAnalysis == true && photos.any { !app.myoza.phone.photos.ProgressPhotos.aligned(c, it).exists() } && !photoBusy) {
            photoBusy = true
            val done = c.scope.async { app.myoza.phone.photos.ProgressPhotos.alignMissing(c, photos) }.await()
            photoBusy = false; photoTick++
            if (done == 0) photoMsg = ctx.getString(R.string.photo_model_pending)
        }
    }
    val photoInput = app.myoza.phone.photos.rememberPhotoInput(maxPick = 4) { uris ->
        photoBusy = true; photoMsg = null
        c.scope.launch {
            runCatching { uris.forEach { app.myoza.phone.photos.ProgressPhotos.add(c, it) } }.onFailure { photoMsg = it.message }
            photoBusy = false; photoTick++
        }
    }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.body_title), onBack = { nav.popBackStack() }) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.weighIn()) }, containerColor = rm.accent, contentColor = rm.onAccent, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text(stringResource(R.string.new_measurement)) }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val latestByKind = measurements.groupBy { it.kind }.mapValues { it.value.maxBy { m -> m.takenAt } }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricKind.entries.mapNotNull { k -> latestByKind[k.name]?.let { k to it } }.forEach { (k, m) ->
                        StatTile(metricLabel(k), fmtKg(m.value), Modifier.width(128.dp), unit = k.unit)
                    }
                }
                Text(stringResource(R.string.composition_disclaimer), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            if (weights.size >= 2) item {
                RmCard {
                    Overline(stringResource(R.string.body_weight))
                    LineChart(weights.takeLast(60).map { it.value }, Modifier.fillMaxWidth().height(150.dp).padding(top = 8.dp), labels = listOf(fmtDate(weights.first().takenAt), fmtDate(weights.last().takenAt)))
                    profile?.targetWeightMinKg?.let { Text(stringResource(R.string.target_range_x, fmtKg(it), fmtKg(profile?.targetWeightMaxKg)), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            val goal = profile?.karting?.takeIf { it.enabled }
            if (goal == null && profile != null) item {
                SecondaryButton(stringResource(R.string.add_weight_goal), { editKarting = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Flag, height = 46.dp)
            }
            goal?.let { k ->
                item {
                    RmCard(onClick = { editKarting = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(weightGoalIcon(k.kind), null, tint = rm.accent); Spacer(Modifier.width(10.dp))
                            Overline(weightGoalTitle(k), modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.Edit, null, tint = rm.textTertiary, modifier = Modifier.size(18.dp))
                        }
                        val w = weights.lastOrNull()?.value
                        if (w != null) {
                            val r = k.evaluate(w)
                            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                                Text(fmtKg(r.totalKg), style = Numerals.medium, color = if (r.withinTarget) rm.success else rm.warning)
                                Text(" / ${fmtKg(k.targetTotalKg)} kg", style = MaterialTheme.typography.titleMedium, color = rm.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                            }
                            if (k.equipmentKg > 0) Text(stringResource(R.string.karting_breakdown, fmtKg(w), fmtKg(k.equipmentKg)), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                            Text(if (r.withinTarget) stringResource(R.string.karting_margin, fmtKg(r.marginKg)) else stringResource(R.string.over_by_x, fmtKg(-r.marginKg)), style = MaterialTheme.typography.bodySmall, color = if (r.withinTarget) rm.success else rm.warning)
                            LinearProgressIndicator(progress = { (r.totalKg / k.targetTotalKg).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)), color = if (r.withinTarget) rm.success else rm.warning, trackColor = rm.surfaceHigh, drawStopIndicator = {})
                        } else Text(stringResource(R.string.no_weigh_ins), color = rm.textSecondary)
                        Text(stringResource(R.string.karting_safety), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            item {
                SectionHeader(stringResource(R.string.progress_photos))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    SecondaryButton(stringResource(R.string.take_photo), { photoInput.takePhoto() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoCamera, height = 44.dp)
                    SecondaryButton(stringResource(R.string.choose_photos), { photoInput.pickPhotos() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoLibrary, height = 44.dp)
                }
                val analysis = settings?.photoAnalysis == true
                SettingRow(stringResource(R.string.photo_analysis), stringResource(R.string.photo_analysis_sub), trailing = {
                    RmSwitch(analysis) { v ->
                        scope.launch { c.settings.update { it.copy(photoAnalysis = v) } }
                        if (v) c.scope.launch { app.myoza.phone.photos.PhotoAligner.ensureModel(ctx) }
                    }
                })
                if (photoBusy) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = rm.accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.photo_processing), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
                photoMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.warning) }
                if (photos.isEmpty()) Text(stringResource(R.string.photos_private_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                if (analysis && photos.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    SelectPill(stringResource(R.string.photos_aligned), showAligned, { showAligned = true })
                    SelectPill(stringResource(R.string.photos_original), !showAligned, { showAligned = false })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.take(30).forEach { p ->
                        val file = if (analysis && showAligned) app.myoza.phone.photos.ProgressPhotos.aligned(c, p).takeIf { it.exists() } ?: app.myoza.phone.photos.ProgressPhotos.original(c, p) else app.myoza.phone.photos.ProgressPhotos.original(c, p)
                        val bmp = remember(file.path, photoTick) { runCatching { BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull() }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(110.dp, 150.dp).clip(RoundedCornerShape(14.dp)).background(rm.surface).clickable { viewing = p }) { bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
                            Text(fmtDate(p.takenAt), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
                        }
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.measurement_log)) }
            measurements.groupBy { it.groupId ?: it.id }.entries.sortedByDescending { it.value.first().takenAt }.take(40).forEach { (gid, list) ->
                item(gid) {
                    RmCard(padding = 12.dp) {
                        Text(fmtDate(list.first().takenAt), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                        Text(list.joinToString(" · ") { m -> "${runCatching { MetricKind.valueOf(m.kind) }.getOrNull()?.let { k -> k.name.lowercase().replace('_', ' ') } ?: m.customLabel} ${fmtKg(m.value)}" }, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                }
            }
        }
    }
    viewing?.let { p -> PhotoCompareDialog(p, photos, settings?.photoAnalysis == true && showAligned, photoTick) { viewing = null } }
    if (editKarting) profile?.let { p ->
        val k = p.karting?.takeIf { it.enabled } ?: KartingConfig(kind = WeightGoalKind.HEALTH, equipmentKg = 0.0, equipmentNotes = "", targetTotalKg = p.targetWeightMaxKg ?: weights.lastOrNull()?.value ?: 80.0)
        KartingDialog(k, onDismiss = { editKarting = false }) { nk -> editKarting = false; scope.launch { c.profiles.update { it.copy(karting = nk) } } }
    }
}

/** Side by side: the chosen photo and the first one, aligned versions when available. */
@Composable
private fun PhotoCompareDialog(p: ProgressPhotoEntity, all: List<ProgressPhotoEntity>, aligned: Boolean, tick: Int, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val first = all.minByOrNull { it.takenAt }?.takeIf { it.id != p.id }
    fun fileOf(x: ProgressPhotoEntity) = if (aligned) app.myoza.phone.photos.ProgressPhotos.aligned(c, x).takeIf { it.exists() } ?: app.myoza.phone.photos.ProgressPhotos.original(c, x) else app.myoza.phone.photos.ProgressPhotos.original(c, x)
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised, confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(first, p).forEach { x ->
                    val bmp = remember(x.id, aligned, tick) { runCatching { BitmapFactory.decodeFile(fileOf(x).path, BitmapFactory.Options().apply { inSampleSize = 2 }) }.getOrNull() }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp)).background(rm.surface)) { bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) } }
                        Text(fmtDate(x.takenAt), style = MaterialTheme.typography.labelSmall, color = rm.textSecondary)
                    }
                }
            }
        })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KartingDialog(k: KartingConfig, onDismiss: () -> Unit, onSave: (KartingConfig) -> Unit) {
    var kind by remember { mutableStateOf(k.kind) }
    var label by remember { mutableStateOf(k.label) }
    var gear by remember { mutableStateOf(fmtKg(k.equipmentKg)) }
    var target by remember { mutableStateOf(fmtKg(k.targetTotalKg)) }
    var notes by remember { mutableStateOf(k.equipmentNotes) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised,
        title = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(weightGoalIcon(kind), null, tint = rm.accent); Spacer(Modifier.width(10.dp)); Text(stringResource(R.string.weight_goal)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.weight_goal_what_for), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeightGoalKind.entries.forEach { kd -> SelectPill(weightGoalKindLabel(kd), kind == kd, { kind = kd }) }
                }
                if (kind == WeightGoalKind.CUSTOM) OutlinedTextField(label, { label = it.take(40) }, label = { Text(stringResource(R.string.goal_name)) }, singleLine = true)
                OutlinedTextField(target, { target = it }, label = { Text(stringResource(R.string.target_total_kg)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(gear, { gear = it }, label = { Text(stringResource(R.string.gear_weight_kg)) }, supportingText = { Text(stringResource(R.string.gear_hint)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                if ((gear.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0) OutlinedTextField(notes, { notes = it.take(120) }, label = { Text(stringResource(R.string.gear_items)) })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(k.copy(enabled = true, kind = kind, label = if (kind == WeightGoalKind.CUSTOM) label.trim() else "", equipmentNotes = notes.trim(), equipmentKg = gear.replace(',', '.').toDoubleOrNull() ?: k.equipmentKg, targetTotalKg = target.replace(',', '.').toDoubleOrNull() ?: k.targetTotalKg)) }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = {
            Row {
                if (k.enabled) TextButton(onClick = { onSave(k.copy(enabled = false)) }) { Text(stringResource(R.string.remove), color = rm.danger) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        })
}

/** Weigh-in with configurable scale profiles: each scale shows exactly the fields it provides. */
@Composable
fun WeighInScreen(nav: NavHostController, sessionId: String?) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val scales by c.body.scales.collectAsState(initial = emptyList())
    val settings by c.settings.settings.collectAsState(initial = null)
    val active = scales.filter { !it.archived }
    val selected = active.firstOrNull { it.id == settings?.activeScaleProfileId } ?: active.firstOrNull()
    var creating by remember { mutableStateOf(false) }
    var circumferences by remember { mutableStateOf(false) }
    val values = remember { mutableStateMapOf<String, String>() }
    val fields: List<MetricKind> = (selected?.metrics ?: listOf(MetricKind.WEIGHT)) + if (circumferences) listOf(MetricKind.WAIST_CM, MetricKind.CHEST_CM, MetricKind.SHOULDERS_CM, MetricKind.ARM_CM, MetricKind.THIGH_CM, MetricKind.NECK_CM) else emptyList()
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.weigh_in), onBack = { nav.popBackStack() }) },
        bottomBar = {
            Box(Modifier.navigationBarsPadding().padding(16.dp)) {
                PrimaryButton(stringResource(R.string.save), {
                    scope.launch {
                        val group = UUID.randomUUID().toString(); val now = System.currentTimeMillis()
                        val rows = fields.mapNotNull { k -> values[k.name]?.replace(',', '.')?.toDoubleOrNull()?.let { v -> MeasurementEntity(UUID.randomUUID().toString(), now, k.name, v, null, selected?.id, "MANUAL", sessionId, group) } } +
                            (selected?.customLabels ?: emptyList()).mapNotNull { l -> values["custom:$l"]?.replace(',', '.')?.toDoubleOrNull()?.let { v -> MeasurementEntity(UUID.randomUUID().toString(), now, MetricKind.CUSTOM.name, v, l, selected?.id, "MANUAL", sessionId, group) } }
                        if (rows.isNotEmpty()) c.body.record(rows)
                        rows.firstOrNull { it.kind == MetricKind.WEIGHT.name }?.let { w ->
                            if (sessionId != null) c.workout.dispatch { it.weighIn(sessionId, w.value, w.id) }
                        }
                        nav.popBackStack()
                    }
                }, Modifier.fillMaxWidth())
            }
        }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Overline(stringResource(R.string.scale_profile))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    active.forEach { s -> SelectPill(s.name, s.id == selected?.id, { scope.launch { c.settings.update { it.copy(activeScaleProfileId = s.id) } } }) }
                    SelectPill("+ " + stringResource(R.string.new_scale), false, { creating = true })
                }
                if (active.isEmpty()) Text(stringResource(R.string.scale_profile_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            fields.forEach { k ->
                item(k.name) {
                    OutlinedTextField(values[k.name] ?: "", { values[k.name] = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) },
                        label = { Text(metricLabel(k) + if (k.unit.isNotBlank()) " (${k.unit})" else "") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                }
            }
            selected?.customLabels?.forEach { l ->
                item("c$l") { OutlinedTextField(values["custom:$l"] ?: "", { values["custom:$l"] = it }, label = { Text(l) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()) }
            }
            item { SettingRow(stringResource(R.string.add_circumferences), trailing = { RmSwitch(circumferences) { circumferences = it } }) }
            item { Text(stringResource(R.string.weigh_in_guidance), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
        }
    }
    if (creating) ScaleDialog(onDismiss = { creating = false }) { sp -> creating = false; scope.launch { c.body.saveScale(sp); c.settings.update { it.copy(activeScaleProfileId = sp.id) } } }
}

@Composable
private fun ScaleDialog(onDismiss: () -> Unit, onSave: (ScaleProfile) -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf(MetricKind.WEIGHT) }
    var custom by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var scanMsg by remember { mutableStateOf<String?>(null) }
    var aiOk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    val options = MetricKind.entries.filter { it.isComposition || it == MetricKind.WEIGHT || it == MetricKind.BMI }.filter { it != MetricKind.CUSTOM }
    val scaleId = remember { UUID.randomUUID().toString() }
    var queued by remember { mutableStateOf(false) }
    val input = app.myoza.phone.photos.rememberPhotoInput(maxPick = 4) { uris ->
        scanning = true; scanMsg = null
        c.scope.launch {
            // Keep the photos with the profile so the scan can also run later (offline).
            val bmps = withContext(Dispatchers.IO) { uris.mapNotNull { u -> runCatching { app.myoza.phone.photos.Images.load(ctx, u, 1600) }.getOrNull() } }
            withContext(Dispatchers.IO) { bmps.forEachIndexed { i, b -> app.myoza.phone.photos.Images.save(b, java.io.File(ctx.filesDir, "scales/${scaleId}_${i + 1}.jpg"), 85) } }
            if (!app.myoza.phone.ai.Net.online(ctx)) { queued = true; scanMsg = ctx.getString(R.string.scan_queued_scale); scanning = false; return@launch }
            val imgs = bmps.map { app.myoza.phone.photos.Images.jpegForAi(it) }
            when (val out = app.myoza.phone.ai.PhotoScan.scale(c, imgs)) {
                is app.myoza.phone.ai.AiOutcome.Ok -> {
                    val r = out.value
                    val guess = r.name?.trim()?.takeIf { it.isNotEmpty() } ?: listOfNotNull(r.brand?.trim(), r.model?.trim()).filter { it.isNotEmpty() }.joinToString(" ")
                    if (name.isBlank() && guess.isNotEmpty()) name = guess
                    val kinds = r.metrics.mapNotNull { k -> runCatching { MetricKind.valueOf(k) }.getOrNull() }.filter { it in options }
                    if (kinds.isNotEmpty()) { chosen.clear(); chosen.add(MetricKind.WEIGHT); kinds.forEach { if (it !in chosen) chosen.add(it) } }
                    if (custom.isBlank() && r.otherMetrics.isNotEmpty()) custom = r.otherMetrics.take(6).joinToString(", ")
                    if (notes.isBlank()) notes = r.notes?.trim().orEmpty()
                    scanMsg = ctx.getString(if (guess.isEmpty() && kinds.isEmpty()) R.string.scan_nothing else R.string.scan_filled)
                }
                is app.myoza.phone.ai.AiOutcome.Unavailable -> if (out.reason == app.myoza.phone.ai.AiOutcome.Reason.OFFLINE) { queued = true; scanMsg = ctx.getString(R.string.scan_queued_scale) }
                    else scanMsg = ctx.getString(R.string.ai_unavailable_x, out.reason.name.lowercase().replace('_', ' '))
            }
            scanning = false
        }
    }
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised, title = { Text(stringResource(R.string.new_scale)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (aiOk) item {
                    Text(stringResource(R.string.scale_scan_hint), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        SecondaryButton(stringResource(R.string.take_photo), { input.takePhoto() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoCamera, height = 42.dp)
                        SecondaryButton(stringResource(R.string.choose_photos), { input.pickPhotos() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoLibrary, height = 42.dp)
                    }
                    if (scanning) Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = rm.accent, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.reading_scale), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    }
                    scanMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.accentBright) }
                }
                item { OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.scale_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { Text(stringResource(R.string.scale_fields_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(vertical = 6.dp)) }
                options.forEach { k ->
                    item(k.name) {
                        Row(Modifier.fillMaxWidth().clickable { if (k in chosen) chosen.remove(k) else chosen.add(k) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(k in chosen, { if (it) chosen.add(k) else chosen.remove(k) }, colors = CheckboxDefaults.colors(checkedColor = rm.accent))
                            Text(metricLabel(k), color = rm.textPrimary)
                        }
                    }
                }
                item { OutlinedTextField(custom, { custom = it }, label = { Text(stringResource(R.string.custom_fields_comma)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { OutlinedTextField(notes, { notes = it.take(400) }, label = { Text(stringResource(R.string.notes)) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
            onSave(ScaleProfile(scaleId, name.trim(), chosen.toList().sortedBy { it.ordinal }, custom.split(',').map { it.trim() }.filter { it.isNotEmpty() }, notes.trim()))
            if (queued) c.scope.launch { app.myoza.phone.ai.AiQueue.enqueue(c, app.myoza.phone.ai.AiQueue.SCALE_SCAN, scaleId) }
        }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
