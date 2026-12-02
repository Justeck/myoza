package app.myoza.phone.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.model.*
import app.myoza.phone.R
import app.myoza.phone.content.PersonalContent
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Create a new exercise (or edit one of the user's own). Similar existing exercises are suggested first so people
 * don't make duplicates by accident, but they are always free to create their own version. Custom exercises are
 * marked "unverified" and get a neutral placeholder instead of a borrowed illustration.
 */
@Composable
fun CustomExerciseScreen(nav: NavHostController, initialName: String, editId: String? = null) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var name by remember { mutableStateOf(initialName) }
    var equipment by remember { mutableStateOf(EquipmentType.SELECTORIZED_MACHINE) }
    var primary by remember { mutableStateOf(setOf<MuscleGroup>()) }
    var secondary by remember { mutableStateOf(setOf<MuscleGroup>()) }
    var loadType by remember { mutableStateOf(LoadType.EXTERNAL_WEIGHT) }
    var unilateral by remember { mutableStateOf(false) }
    var steps by remember { mutableStateOf("") }
    var mistake by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var keepPrivate by remember { mutableStateOf(false) }
    var original by remember { mutableStateOf<app.myoza.domain.content.CustomExercise?>(null) }
    LaunchedEffect(editId) {
        val item = editId?.let { c.library.get(it) } ?: return@LaunchedEffect
        val ex = runCatching { Payloads.exercise(item.payload) }.getOrNull() ?: return@LaunchedEffect
        original = ex
        name = ex.text.name; equipment = ex.def.equipment; primary = ex.def.primary.toSet(); secondary = ex.def.secondary.toSet()
        loadType = ex.def.loadType; unilateral = ex.def.unilateral; steps = ex.text.execution.joinToString("\n"); mistake = ex.text.commonMistake
        notes = ex.text.tutorial; keepPrivate = item.keepPrivate
    }
    // Duplicate check: words of the name against the library search text (accent-insensitive).
    val similar = remember(name) {
        val words = foldSearch(name).split(' ').filter { it.length >= 3 }
        if (words.isEmpty()) emptyList() else ExerciseCatalog.library.filter { !it.custom }
            .map { e -> e to words.count { w -> foldSearch(c.texts.searchText(e.id, lang)).contains(w) } }
            .filter { it.second >= maxOf(1, words.size - 1) }.sortedByDescending { it.second }.take(4).map { it.first }
    }
    val canSave = name.isNotBlank() && primary.isNotEmpty()
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(if (editId == null) R.string.create_exercise else R.string.edit_exercise), onBack = { nav.popBackStack() }) },
        bottomBar = {
            Box(Modifier.navigationBarsPadding().padding(16.dp)) {
                PrimaryButton(stringResource(R.string.save), {
                    scope.launch {
                        val id = editId ?: Forks.newId(ContentKind.EXERCISE)
                        val pattern = guessPattern(primary.first(), name)
                        val def = ExerciseDefinition(
                            id = id, equipment = equipment, pattern = pattern, primary = primary.toList(), secondary = (secondary - primary).toList(),
                            loadType = loadType, unilateral = unilateral, repDetectability = if (pattern in setOf(MovementPattern.SQUAT, MovementPattern.KNEE_FLEXION, MovementPattern.KNEE_EXTENSION, MovementPattern.PLANTAR_FLEXION)) RepDetectability.LOW else RepDetectability.MEDIUM,
                            defaultIncrementKg = when (equipment) { EquipmentType.DUMBBELL -> 2.0; EquipmentType.PLATE_LOADED_MACHINE -> 5.0; EquipmentType.BODYWEIGHT, EquipmentType.BAND -> 0.0; else -> 2.5 },
                        )
                        val text = ExerciseText(name = name.trim(), execution = steps.lines().map { it.trim() }.filter { it.isNotEmpty() }, commonMistake = mistake.trim(), tutorial = notes.trim())
                        // Editing keeps everything the form does not show (a fork's illustration, MET, alternatives, cues, aliases).
                        val payload = original?.let { o ->
                            Payloads.encode(app.myoza.domain.content.CustomExercise(
                                o.def.copy(equipment = def.equipment, pattern = def.pattern, primary = def.primary, secondary = def.secondary, loadType = def.loadType, unilateral = def.unilateral),
                                o.text.copy(name = text.name, execution = text.execution, commonMistake = text.commonMistake, tutorial = text.tutorial)))
                        } ?: Payloads.encode(Forks.newExercise(id, def, text))
                        c.library.save(id, ContentKind.EXERCISE, name.trim(), payload, originKind = OriginKind.SCRATCH)
                        c.library.setPrivate(id, keepPrivate)
                        PersonalContent.reloadExercises(c)
                        nav.popBackStack()
                        nav.navigate(Routes.exercise(id))
                    }
                }, Modifier.fillMaxWidth(), enabled = canSave)
            }
        }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            }
            if (similar.isNotEmpty() && editId == null) item {
                RmCard {
                    Text(stringResource(R.string.already_exists_q), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                    similar.forEach { e ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.navigate(Routes.exercise(e.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(rm.surface)) { ExerciseMedia(e.id, Modifier.fillMaxSize(), staticProgress = 0.5f, thumbnail = true) }
                            Spacer(Modifier.width(10.dp))
                            Text(c.texts.name(e.id, lang), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rm.textTertiary)
                        }
                    }
                    Text(stringResource(R.string.create_anyway_hint), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp))
                }
            }
            item {
                Overline(stringResource(R.string.equipment))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EquipmentType.entries.filter { it != EquipmentType.SAUNA && it != EquipmentType.BENCH }.forEach { eq -> SelectPill(equipmentLabel(eq), equipment == eq, { equipment = eq }) }
                }
            }
            item {
                Overline(stringResource(R.string.main_muscles))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.entries.forEach { m -> SelectPill(muscleLabel(m), m in primary, { primary = if (m in primary) primary - m else primary + m }) }
                }
            }
            if (primary.isNotEmpty()) item {
                Overline(stringResource(R.string.also_works))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.entries.filter { it !in primary }.forEach { m -> SelectPill(muscleLabel(m), m in secondary, { secondary = if (m in secondary) secondary - m else secondary + m }) }
                }
            }
            item {
                Overline(stringResource(R.string.measured_by))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(LoadType.EXTERNAL_WEIGHT to R.string.load_weight, LoadType.BODYWEIGHT to R.string.eq_bodyweight, LoadType.ASSISTED to R.string.load_assisted, LoadType.DURATION to R.string.load_time).forEach { (lt, r) ->
                        SelectPill(stringResource(r), loadType == lt, { loadType = lt })
                    }
                }
                SettingRow(stringResource(R.string.one_side_at_a_time), trailing = { RmSwitch(unilateral) { unilateral = it } })
            }
            item { OutlinedTextField(steps, { steps = it.take(2000) }, label = { Text(stringResource(R.string.steps_one_per_line)) }, modifier = Modifier.fillMaxWidth(), minLines = 3, shape = RoundedCornerShape(14.dp)) }
            item { OutlinedTextField(mistake, { mistake = it.take(200) }, label = { Text(stringResource(R.string.common_mistake)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) }
            item { OutlinedTextField(notes, { notes = it.take(1000) }, label = { Text(stringResource(R.string.notes)) }, modifier = Modifier.fillMaxWidth(), minLines = 2, shape = RoundedCornerShape(14.dp)) }
            item {
                SettingRow(stringResource(R.string.keep_private), subtitle = stringResource(R.string.keep_private_body), trailing = { RmSwitch(keepPrivate) { keepPrivate = it } })
                Text(stringResource(R.string.unverified_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
        }
    }
}

private fun guessPattern(m: MuscleGroup, name: String): MovementPattern {
    val n = name.lowercase()
    return when {
        "curl" in n && m == MuscleGroup.HAMSTRINGS -> MovementPattern.KNEE_FLEXION
        "extension" in n && m == MuscleGroup.QUADS -> MovementPattern.KNEE_EXTENSION
        "row" in n -> MovementPattern.HORIZONTAL_PULL
        "pulldown" in n || "pull-up" in n || "pull up" in n || "trazion" in n -> MovementPattern.VERTICAL_PULL
        "fly" in n || "croci" in n -> MovementPattern.CHEST_FLY
        else -> when (m) {
            MuscleGroup.CHEST, MuscleGroup.UPPER_CHEST -> MovementPattern.HORIZONTAL_PUSH
            MuscleGroup.LATS -> MovementPattern.VERTICAL_PULL
            MuscleGroup.UPPER_BACK, MuscleGroup.LOWER_BACK -> MovementPattern.HORIZONTAL_PULL
            MuscleGroup.FRONT_DELTS -> MovementPattern.VERTICAL_PUSH
            MuscleGroup.SIDE_DELTS -> MovementPattern.SHOULDER_ABDUCTION
            MuscleGroup.REAR_DELTS -> MovementPattern.REAR_DELT_FLY
            MuscleGroup.BICEPS, MuscleGroup.FOREARMS -> MovementPattern.ELBOW_FLEXION
            MuscleGroup.TRICEPS -> MovementPattern.ELBOW_EXTENSION
            MuscleGroup.ABS, MuscleGroup.OBLIQUES -> MovementPattern.SPINAL_FLEXION
            MuscleGroup.QUADS -> MovementPattern.SQUAT
            MuscleGroup.HAMSTRINGS -> MovementPattern.HIP_HINGE
            MuscleGroup.GLUTES, MuscleGroup.ADDUCTORS -> MovementPattern.HIP_EXTENSION
            MuscleGroup.CALVES -> MovementPattern.PLANTAR_FLEXION
            MuscleGroup.CARDIO -> MovementPattern.CONDITIONING
        }
    }
}
