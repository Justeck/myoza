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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.pluralStringResource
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
import app.myoza.domain.model.BodyRegion
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.ExerciseDefinition
import app.myoza.domain.model.EquipmentType
import app.myoza.domain.model.LoadType
import app.myoza.domain.model.ExerciseSource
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

/** Filters for the exercise library (all optional; empty = no restriction). */
data class LibraryFilter(
    val region: BodyRegion? = null,
    val equipment: Set<EquipmentType> = emptySet(),
    val categories: Set<String> = emptySet(),
    val difficulty: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val unilateralOnly: Boolean = false,
    val bodyweightOnly: Boolean = false,
    val myEquipmentOnly: Boolean = false,
) {
    val activeCount get() = equipment.size + categories.size + difficulty.size + tags.size +
        listOf(unilateralOnly, bodyweightOnly, myEquipmentOnly).count { it }
}

private val MARKS = Regex("\\p{M}+")
fun foldSearch(s: String): String = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(MARKS, "")

/** Tags worth exposing as filters (RepDB "tags"/"goals" vocabulary). */
private val FILTER_TAGS = listOf("knee_safe", "no_axial_load", "home_friendly", "beginner_friendly", "low_impact", "hypertrophy", "strength", "mobility", "fat_loss", "rehab")

@Composable
fun LibraryScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var query by rememberSaveable { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter()) }
    var showFilters by remember { mutableStateOf(false) }
    val settings by c.settings.settings.collectAsState(initial = null)
    val profile by c.profiles.profile.collectAsState(initial = null)
    val collator = remember(lang) { java.text.Collator.getInstance(Locale.forLanguageTag(lang)).apply { strength = java.text.Collator.PRIMARY } }
    val machineLang = settings?.machineLanguage
    val revision by ExerciseCatalog.revision.collectAsState()
    // Search index built once per language: accent-free name + aliases + English name + machine name.
    val index = remember(lang, machineLang, revision) {
        ExerciseCatalog.library.associate { e ->
            e.id to foldSearch(c.texts.searchText(e.id, lang) + " | " + (machineLang?.let { c.texts.machineName(e.id, lang, it) } ?: ""))
        }
    }
    val owned = profile?.availableEquipment?.toSet()
    val list = remember(query, filter, index, owned) {
        val q = foldSearch(query.trim())
        val words = q.split(' ').filter { it.isNotBlank() }
        ExerciseCatalog.library.filter { e ->
            (filter.region == null || e.primary.firstOrNull()?.region() == filter.region) &&
                (filter.equipment.isEmpty() || e.equipment in filter.equipment) &&
                (filter.categories.isEmpty() || (e.category ?: "strength") in filter.categories) &&
                (filter.difficulty.isEmpty() || e.difficulty in filter.difficulty) &&
                (filter.tags.isEmpty() || filter.tags.all { it in e.tags }) &&
                (!filter.unilateralOnly || e.unilateral) &&
                (!filter.bodyweightOnly || e.loadType == LoadType.BODYWEIGHT || e.equipment == EquipmentType.BODYWEIGHT) &&
                (!filter.myEquipmentOnly || owned == null || e.equipment in owned || e.equipment == EquipmentType.BODYWEIGHT) &&
                (words.isEmpty() || words.all { w -> index[e.id]?.contains(w) == true })
        }.let { l ->
            if (q.isNotEmpty()) {
                // Best matches first: name starts with the query, then curated exercises, then A–Z.
                l.sortedWith(
                    compareBy<ExerciseDefinition>({ if (foldSearch(c.texts.name(it.id, lang)).startsWith(q)) 0 else 1 }, { if (it.source == ExerciseSource.CURATED) 0 else 1 })
                        .thenBy(collator) { c.texts.name(it.id, lang) },
                )
            } else l.sortedWith(compareBy(collator) { c.texts.name(it.id, lang) })
        }
    }
    Column(Modifier.fillMaxSize().background(rm.background).statusBarsPadding()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tab_library), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { nav.navigate(Routes.GYM) }) { Icon(Icons.Rounded.Store, null, tint = rm.accent); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.my_gym), color = rm.accent) }
        }
        Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query, { query = it }, placeholder = { Text(stringResource(R.string.search_exercises)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) } },
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            BadgedBox(badge = { if (filter.activeCount > 0) Badge(containerColor = rm.accent, contentColor = rm.onAccent) { Text("${filter.activeCount}") } }) {
                FilledTonalIconButton(onClick = { showFilters = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.filters)) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectPill(stringResource(R.string.all), filter.region == null, { filter = filter.copy(region = null) })
            BodyRegion.entries.forEach { r -> SelectPill(regionLabel(r), filter.region == r, { filter = filter.copy(region = if (filter.region == r) null else r) }) }
        }
        Text(pluralStringResource(R.plurals.n_exercises, list.size, list.size), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary, modifier = Modifier.padding(start = 20.dp, top = 8.dp))
        if (list.isEmpty()) EmptyState(
            stringResource(R.string.no_exercise_found), stringResource(R.string.no_exercise_found_body), icon = Icons.Rounded.SearchOff,
            action = stringResource(R.string.create_exercise), onAction = { nav.navigate(Routes.customExercise(query.trim())) },
        )
        LazyVerticalGrid(GridCells.Adaptive(160.dp), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 96.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { e -> ExerciseTile(e, lang, machineLang) { nav.navigate(Routes.exercise(e.id)) } }
        }
    }
    if (showFilters) LibraryFilterSheet(filter, onChange = { filter = it }, onDismiss = { showFilters = false })
}

@Composable
private fun ExerciseTile(e: ExerciseDefinition, lang: String, machineLang: String?, onClick: () -> Unit) {
    val c = LocalContainer.current
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(rm.surfaceRaised).border(1.dp, rm.outline, RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(120.dp).background(rm.surface)) {
            ExerciseMedia(e.id, Modifier.fillMaxSize(), staticProgress = 0.55f, thumbnail = true)
            if (e.source == ExerciseSource.CUSTOM) Pill(stringResource(R.string.unverified), Modifier.align(Alignment.TopStart).padding(6.dp), color = rm.warning) else if (e.custom) Pill(stringResource(R.string.my_version), Modifier.align(Alignment.TopStart).padding(6.dp), color = rm.accent)
        }
        Column(Modifier.padding(12.dp)) {
            Text(c.texts.text(e.id, lang)?.shortName ?: c.texts.name(e.id, lang), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val m = machineLang?.let { c.texts.machineName(e.id, lang, it) }
            Text(m ?: "${regionLabel(e.primary.first().region())} · ${equipmentLabel(e.equipment)}", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryFilterSheet(f: LibraryFilter, onChange: (LibraryFilter) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.filters), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
                if (f.activeCount > 0) TextButton(onClick = { onChange(LibraryFilter(region = f.region)) }) { Text(stringResource(R.string.reset), color = rm.accent) }
            }
            Overline(stringResource(R.string.equipment))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EquipmentType.entries.filter { it != EquipmentType.SAUNA && it != EquipmentType.BENCH }.forEach { eq ->
                    SelectPill(equipmentLabel(eq), eq in f.equipment, { onChange(f.copy(equipment = f.equipment.toggle(eq))) })
                }
            }
            Overline(stringResource(R.string.exercise_type))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("strength", "stretching", "cardio", "plyometrics", "olympic").forEach { k -> SelectPill(categoryLabel(k), k in f.categories, { onChange(f.copy(categories = f.categories.toggle(k))) }) }
            }
            Overline(stringResource(R.string.difficulty))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("beginner", "intermediate", "advanced").forEach { k -> SelectPill(difficultyLabel(k), k in f.difficulty, { onChange(f.copy(difficulty = f.difficulty.toggle(k))) }) }
            }
            val available = remember { ExerciseCatalog.library.flatMap { it.tags }.toSet() }
            val tags = FILTER_TAGS.filter { it in available }
            if (tags.isNotEmpty()) {
                Overline(stringResource(R.string.good_for))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { k -> SelectPill(tagLabel(k), k in f.tags, { onChange(f.copy(tags = f.tags.toggle(k))) }) }
                }
            }
            SettingRow(stringResource(R.string.only_my_equipment), trailing = { RmSwitch(f.myEquipmentOnly) { onChange(f.copy(myEquipmentOnly = it)) } })
            SettingRow(stringResource(R.string.bodyweight_only), trailing = { RmSwitch(f.bodyweightOnly) { onChange(f.copy(bodyweightOnly = it)) } })
            SettingRow(stringResource(R.string.one_side_at_a_time), trailing = { RmSwitch(f.unilateralOnly) { onChange(f.copy(unilateralOnly = it)) } })
        }
    }
}

private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v

@Composable
fun equipmentLabel(e: EquipmentType): String = stringResource(
    when (e) {
        EquipmentType.SELECTORIZED_MACHINE -> R.string.eq_machines; EquipmentType.PLATE_LOADED_MACHINE -> R.string.eq_plate
        EquipmentType.CABLE -> R.string.eq_cables; EquipmentType.DUMBBELL -> R.string.eq_dumbbells; EquipmentType.BARBELL -> R.string.eq_barbells
        EquipmentType.BODYWEIGHT -> R.string.eq_bodyweight; EquipmentType.BENCH -> R.string.eq_bench; EquipmentType.BIKE -> R.string.eq_bike
        EquipmentType.SAUNA -> R.string.eq_sauna; EquipmentType.KETTLEBELL -> R.string.eq_kettlebell; EquipmentType.BAND -> R.string.eq_band
        EquipmentType.CARDIO_MACHINE -> R.string.eq_cardio_machine; EquipmentType.OTHER -> R.string.eq_other
    },
)

@Composable
fun categoryLabel(k: String): String = stringResource(
    when (k) {
        "stretching" -> R.string.cat_stretching; "cardio" -> R.string.cat_cardio; "plyometrics" -> R.string.cat_plyometrics
        "olympic" -> R.string.cat_olympic; else -> R.string.cat_strength
    },
)

@Composable
fun difficultyLabel(k: String): String = stringResource(when (k) { "beginner" -> R.string.diff_beginner; "advanced" -> R.string.diff_advanced; else -> R.string.diff_intermediate })

@Composable
fun tagLabel(k: String): String = when (k) {
    "knee_safe" -> stringResource(R.string.tag_knee_safe); "no_axial_load" -> stringResource(R.string.tag_no_axial_load)
    "home_friendly" -> stringResource(R.string.tag_home); "beginner_friendly" -> stringResource(R.string.diff_beginner)
    "low_impact" -> stringResource(R.string.tag_low_impact); "hypertrophy" -> stringResource(R.string.tag_hypertrophy)
    "strength" -> stringResource(R.string.cat_strength); "mobility" -> stringResource(R.string.tag_mobility)
    "fat_loss" -> stringResource(R.string.tag_fat_loss); "rehab" -> stringResource(R.string.tag_rehab)
    else -> k.replace('_', ' ')
}

@Composable
fun ExerciseDetailScreen(nav: NavHostController, exerciseId: String) {
    val c = LocalContainer.current
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val t = c.texts.text(exerciseId, lang)
    val def = ExerciseCatalog[exerciseId]
    val settings by c.settings.settings.collectAsState(initial = null)
    var machines by remember { mutableStateOf<List<MachineEntity>>(emptyList()) }
    var bodyKg by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(exerciseId) {
        machines = c.machines.forExercise(exerciseId)
        bodyKg = c.body.latest(app.myoza.domain.model.MetricKind.WEIGHT.name)?.value
    }
    var guideOpen by remember { mutableStateOf(false) }
    val source = remember(exerciseId) { ExerciseMediaResolver.sourceFor(exerciseId) }
    Scaffold(containerColor = rm.background, topBar = {
        RmTopBar(t?.shortName ?: exerciseId, onBack = { nav.popBackStack() }, actions = {
            IconButton(onClick = { nav.navigate(Routes.history(exerciseId)) }) { Icon(Icons.Rounded.Insights, stringResource(R.string.history)) }
            val scope = rememberCoroutineScope()
            if (def?.custom == true) {
                // The user's own exercise: edit or share it.
                IconButton(onClick = { nav.navigate(Routes.customExercise(edit = exerciseId)) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit_exercise)) }
                ShareAction(app.myoza.domain.content.ContentKind.EXERCISE, t?.name ?: exerciseId) { c.library.get(exerciseId)?.payload }
            } else if (def != null && t != null) {
                // "Make it mine": an independent copy (own cues, equipment, muscles); the original stays untouched.
                IconButton(onClick = {
                    scope.launch {
                        val id = app.myoza.domain.content.Forks.newId(app.myoza.domain.content.ContentKind.EXERCISE)
                        val copy = app.myoza.domain.content.Forks.exercise(def, t, id)
                        c.library.save(id, app.myoza.domain.content.ContentKind.EXERCISE, t.name, app.myoza.domain.content.Payloads.encode(copy), originId = exerciseId,
                            originKind = if (def.source == app.myoza.domain.model.ExerciseSource.REPDB) app.myoza.domain.content.OriginKind.REPDB else app.myoza.domain.content.OriginKind.OFFICIAL)
                        app.myoza.phone.content.PersonalContent.reloadExercises(c)
                        nav.navigate(Routes.customExercise(edit = id))
                    }
                }) { Icon(Icons.Rounded.EditNote, stringResource(R.string.make_it_mine)) }
            }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Box(Modifier.fillMaxWidth().aspectRatio(1.15f).clip(RoundedCornerShape(28.dp)).background(rm.surface).border(1.dp, rm.outline, RoundedCornerShape(28.dp))) {
                    ExerciseMedia(exerciseId, Modifier.fillMaxSize(), description = t?.name ?: "")
                }
                if (source !is MediaSource.Still) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0f to R.string.start_position, 1f to R.string.finish_position).forEach { (p, label) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(rm.surface).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ExerciseMedia(exerciseId, Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)), staticProgress = p, thumbnail = true)
                                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
                if (source is MediaSource.Procedural && !app.myoza.designsystem.demo.Demos.isDedicated(exerciseId)) Text(stringResource(R.string.demo_shared_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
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
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(equipmentLabel(d.equipment), icon = Icons.Rounded.FitnessCenter)
                        d.difficulty?.let { Pill(difficultyLabel(it), icon = Icons.Rounded.SignalCellularAlt) }
                        d.category?.takeIf { it != "strength" }?.let { Pill(categoryLabel(it)) }
                        if (d.unilateral) Pill(stringResource(R.string.one_side_at_a_time))
                        if (d.source == ExerciseSource.CUSTOM) Pill(stringResource(R.string.unverified), color = rm.warning) else if (d.custom) Pill(stringResource(R.string.my_version), color = rm.accent)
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
            if (t != null && (t.setup.isNotEmpty() || t.execution.isNotEmpty() || t.tutorial.isNotBlank() || t.cues.isNotEmpty())) item {
                RmCard(onClick = { guideOpen = !guideOpen }, modifier = Modifier.animateContentSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = rm.accent); Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.how_to_do_it), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        Icon(if (guideOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = rm.textSecondary)
                    }
                    if (t.tutorial.isNotBlank()) Text(t.tutorial, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 8.dp), maxLines = if (guideOpen) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                    if (guideOpen) {
                        StepBlock(stringResource(R.string.setup), t.setup)
                        StepBlock(stringResource(R.string.execution), t.execution)
                        if (t.cues.isNotEmpty()) {
                            Overline(stringResource(R.string.tips), modifier = Modifier.padding(top = 14.dp))
                            t.cues.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp)) }
                        }
                    }
                }
            }
            if (def?.met != null) item {
                val kg = bodyKg ?: 75.0
                val kcal = app.myoza.domain.model.CatalogLoader.kcalEstimate(def, kg, 10.0) ?: 0.0
                Text(stringResource(R.string.kcal_estimate_x, kcal.toInt(), fmtKg(kg)), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
            item { ExerciseAskCard(exerciseId) }
            item {
                SectionHeader(stringResource(R.string.my_machines), action = stringResource(R.string.add), onAction = { nav.navigate(Routes.machine(null, exerciseId)) })
                if (machines.isEmpty()) Text(stringResource(R.string.no_machine_yet), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                machines.forEach { m -> MachineRow(m) { nav.navigate(Routes.machine(m.id, exerciseId)) } }
            }
            val variations = ExerciseCatalog.variationsOf(exerciseId).take(8)
            if (variations.isNotEmpty()) item { ExerciseLinkList(stringResource(R.string.variations), variations, lang, nav) }
            val alts = ExerciseCatalog.alternativesFor(exerciseId, exclude = variations.map { it.id }.toSet()).take(6)
            if (alts.isNotEmpty()) item { ExerciseLinkList(stringResource(R.string.alternatives), alts, lang, nav) }
        }
    }
}

@Composable
private fun ExerciseLinkList(title: String, list: List<ExerciseDefinition>, lang: String, nav: NavHostController) {
    val c = LocalContainer.current
    Column {
        SectionHeader(title)
        list.forEach { a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { nav.navigate(Routes.exercise(a.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(rm.surface)) { ExerciseMedia(a.id, Modifier.fillMaxSize(), staticProgress = 0.5f, thumbnail = true) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.texts.name(a.id, lang), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
                    Text(equipmentLabel(a.equipment), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
            }
        }
    }
}

@Composable
private fun StepBlock(title: String, steps: List<String>) {
    if (steps.isEmpty()) return
    Overline(title, modifier = Modifier.padding(top = 14.dp))
    steps.forEachIndexed { i, s ->
        Row(Modifier.padding(top = 6.dp)) {
            Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = rm.accent, modifier = Modifier.width(22.dp))
            Text(s, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        }
    }
}

/** Quick AI help for one exercise (cheapest model). Works offline too: questions are queued. Hidden without a key. */
@Composable
private fun ExerciseAskCard(exerciseId: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var aiOk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    if (!aiOk) return
    val thread = remember(exerciseId) { app.myoza.phone.ai.QuickAi.exerciseThread(exerciseId) }
    val messages by c.reports.thread(thread).collectAsState(initial = emptyList())
    var question by remember(exerciseId) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    fun ask(q: String, display: String = q) {
        if (busy) return
        busy = true; note = null
        scope.launch {
            val r = c.scope.async { app.myoza.phone.ai.QuickAi.askExercise(c, exerciseId, q, display) }.await()
            if (r == app.myoza.phone.ai.QuickAi.AskResult.QUEUED) note = ctx.getString(R.string.queued_offline)
            busy = false
        }
    }
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = rm.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ask_coach_exercise), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
        }
        messages.takeLast(4).forEach { m ->
            Text(m.content, style = if (m.role == "user") MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                color = if (m.role == "user") rm.accentBright else rm.textPrimary, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton(stringResource(R.string.setup_for_me), { ask(app.myoza.phone.ai.QuickAi.SETUP_QUESTION, ctx.getString(R.string.setup_for_me)) }, height = 42.dp, icon = Icons.Rounded.Tune)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            question, { question = it.take(500) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            placeholder = { Text(stringResource(R.string.ask_exercise_hint), color = rm.textTertiary) },
            trailingIcon = {
                IconButton(onClick = { val q = question.trim(); if (q.isNotEmpty()) { question = ""; ask(q) } }, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), tint = rm.accent)
                }
            },
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = rm.accent)
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp)) }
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
    var shots by remember(cur.id) { mutableStateOf(app.myoza.phone.ai.PhotoScan.machinePhotos(ctx, cur.id)) }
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
                    val n = app.myoza.phone.ai.PhotoScan.machinePhotos(ctx, cur.id).size
                    val f = File(ctx.filesDir, if (n == 0) "machines/${cur.id}.jpg" else "machines/${cur.id}_${n + 1}.jpg")
                    app.myoza.phone.photos.Images.save(bmp, f, 88); bmp
                }
            }
            shots = app.myoza.phone.ai.PhotoScan.machinePhotos(ctx, cur.id)
            m = (m ?: cur).let { x -> if (x.photoPath == null && shots.isNotEmpty()) x.copy(photoPath = "machines/${cur.id}.jpg") else x }
            if (!aiOk || saved.isEmpty()) { scanning = false; return@launch }
            // Offline (gym basement): keep the photos, fill the fields automatically once there is a connection.
            if (!app.myoza.phone.ai.Net.online(ctx)) {
                app.myoza.phone.ai.AiQueue.enqueue(c, app.myoza.phone.ai.AiQueue.MACHINE_SCAN, cur.id, exerciseId)
                scanMsg = ctx.getString(R.string.scan_queued_machine); scanning = false; return@launch
            }
            // Read all photos together (up to 4) and fill only empty fields, so nothing you typed is overwritten.
            val imgs = withContext(Dispatchers.IO) { shots.takeLast(4).mapNotNull { app.myoza.phone.photos.Images.loadFile(it, 1600) }.map { app.myoza.phone.photos.Images.jpegForAi(it) } }
            when (val out = app.myoza.phone.ai.PhotoScan.machine(c, exerciseId, imgs)) {
                is app.myoza.phone.ai.AiOutcome.Ok -> {
                    val r = out.value
                    val anything = listOf(r.name, r.manufacturer, r.model, r.seatPosition, r.notes).any { !it.isNullOrBlank() } || r.incrementKg != null || r.weightStepKg != null
                    m = app.myoza.phone.ai.PhotoScan.merge(m ?: cur, r, defaultName)
                    scanMsg = ctx.getString(if (anything) R.string.scan_filled else R.string.scan_nothing)
                }
                is app.myoza.phone.ai.AiOutcome.Unavailable -> if (out.reason == app.myoza.phone.ai.AiOutcome.Reason.OFFLINE) {
                    app.myoza.phone.ai.AiQueue.enqueue(c, app.myoza.phone.ai.AiQueue.MACHINE_SCAN, cur.id, exerciseId); scanMsg = ctx.getString(R.string.scan_queued_machine)
                } else scanMsg = ctx.getString(R.string.ai_unavailable_x, out.reason.name.lowercase().replace('_', ' '))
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

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier, numeric: Boolean = false, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = singleLine, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default)
}
