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
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        bmp ?: return@rememberLauncherForActivityResult
        scope.launch {
            val id = UUID.randomUUID().toString()
            val name = "photos/$id.jpg"
            withContext(Dispatchers.IO) { File(ctx.filesDir, "photos").mkdirs(); File(ctx.filesDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
            c.body.savePhoto(ProgressPhotoEntity(id, System.currentTimeMillis(), name, "front"))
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
            profile?.karting?.takeIf { it.enabled }?.let { k ->
                item {
                    RmCard(onClick = { editKarting = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SportsMotorsports, null, tint = rm.accent); Spacer(Modifier.width(10.dp))
                            Overline(stringResource(R.string.karting_calculator), modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.Edit, null, tint = rm.textTertiary, modifier = Modifier.size(18.dp))
                        }
                        val w = weights.lastOrNull()?.value
                        if (w != null) {
                            val r = k.evaluate(w)
                            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                                Text(fmtKg(r.totalKg), style = Numerals.medium, color = if (r.withinTarget) rm.success else rm.warning)
                                Text(" / ${fmtKg(k.targetTotalKg)} kg", style = MaterialTheme.typography.titleMedium, color = rm.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                            }
                            Text(stringResource(R.string.karting_breakdown, fmtKg(w), fmtKg(k.equipmentKg)), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                            LinearProgressIndicator(progress = { (r.totalKg / k.targetTotalKg).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)), color = if (r.withinTarget) rm.success else rm.warning, trackColor = rm.surfaceHigh, drawStopIndicator = {})
                        } else Text(stringResource(R.string.no_weigh_ins), color = rm.textSecondary)
                        Text(stringResource(R.string.karting_safety), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            item {
                SectionHeader(stringResource(R.string.progress_photos), action = stringResource(R.string.take_photo), onAction = { camera.launch(null) })
                if (photos.isEmpty()) Text(stringResource(R.string.photos_private_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.take(20).forEach { p ->
                        val bmp = remember(p.path) { runCatching { BitmapFactory.decodeFile(File(ctx.filesDir, p.path).path) }.getOrNull() }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(110.dp, 150.dp).clip(RoundedCornerShape(14.dp)).background(rm.surface)) { bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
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
    if (editKarting) profile?.karting?.let { k ->
        KartingDialog(k, onDismiss = { editKarting = false }) { nk -> editKarting = false; scope.launch { c.profiles.update { it.copy(karting = nk) } } }
    }
}

@Composable
private fun KartingDialog(k: KartingConfig, onDismiss: () -> Unit, onSave: (KartingConfig) -> Unit) {
    var gear by remember { mutableStateOf(fmtKg(k.equipmentKg)) }
    var target by remember { mutableStateOf(fmtKg(k.targetTotalKg)) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised, title = { Text(stringResource(R.string.karting_calculator)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(gear, { gear = it }, label = { Text(stringResource(R.string.gear_weight_kg)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(target, { target = it }, label = { Text(stringResource(R.string.target_total_kg)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Text(k.equipmentNotes, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(k.copy(equipmentKg = gear.replace(',', '.').toDoubleOrNull() ?: k.equipmentKg, targetTotalKg = target.replace(',', '.').toDoubleOrNull() ?: k.targetTotalKg)) }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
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
    var name by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf(MetricKind.WEIGHT) }
    var custom by remember { mutableStateOf("") }
    val options = MetricKind.entries.filter { it.isComposition || it == MetricKind.WEIGHT || it == MetricKind.BMI }.filter { it != MetricKind.CUSTOM }
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised, title = { Text(stringResource(R.string.new_scale)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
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
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(ScaleProfile(UUID.randomUUID().toString(), name.trim(), chosen.toList().sortedBy { it.ordinal }, custom.split(',').map { it.trim() }.filter { it.isNotEmpty() })) }) { Text(stringResource(R.string.save), color = rm.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
