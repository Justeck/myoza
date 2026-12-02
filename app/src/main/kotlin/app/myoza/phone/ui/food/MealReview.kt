package app.myoza.phone.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.NutritionEngine
import app.myoza.domain.nutrition.Nutrients
import app.myoza.phone.R
import app.myoza.phone.nutrition.MealRecognition
import app.myoza.phone.nutrition.NutritionService.Meal
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Review step for photo/description logging: every recognised item can be re-matched, re-weighed or removed before
 * anything is saved. Totals are calculated by the engine from the matched foods, never by the AI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealReviewSheet(result: MealRecognition.Result.Ok, meal: Meal, day: String, photo: Boolean, onDismiss: () -> Unit, onLogged: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = c.nutrition.lang()
    var lines by remember { mutableStateOf(result.lines) }
    var addFat by remember { mutableStateOf(result.hiddenFatsLikely) }
    var oil by remember { mutableStateOf<Food?>(null) }
    LaunchedEffect(Unit) { oil = c.nutrition.search("olive oil").firstOrNull()?.food }
    val total = Nutrients.sum(lines.mapNotNull { l -> l.food?.let { NutritionEngine.forGrams(it, l.grams) } }) +
        (if (addFat) oil?.let { NutritionEngine.forGrams(it, 10.0) } ?: Nutrients.EMPTY else Nutrients.EMPTY)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        LazyColumn(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(stringResource(R.string.check_your_meal), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                Text(stringResource(if (photo) R.string.photo_estimate_note else R.string.text_estimate_note), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                if (result.comment.isNotBlank()) Text(result.comment, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp))
            }
            itemsIndexed(lines) { i, l ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.surface).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.food?.displayName(lang) ?: l.label, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(if (l.food == null) stringResource(R.string.not_matched) else "${l.food.let { NutritionEngine.forGrams(it, l.grams).kcal?.roundToInt() ?: 0 }} kcal" +
                                if (l.confidence < 0.5) " · ${stringResource(R.string.uncertain)}" else "", style = MaterialTheme.typography.bodySmall, color = if (l.food == null) rm.warning else rm.textTertiary)
                        }
                        var g by remember(l) { mutableStateOf(l.grams.roundToInt().toString()) }
                        OutlinedTextField(g, { v -> g = v.take(5); v.toDoubleOrNull()?.let { x -> lines = lines.toMutableList().also { it[i] = l.copy(grams = x) } } },
                            suffix = { Text("g") }, singleLine = true, modifier = Modifier.width(100.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        IconButton(onClick = { lines = lines.toMutableList().also { it.removeAt(i) } }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove), tint = rm.textTertiary) }
                    }
                    if (l.candidates.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        l.candidates.take(5).forEach { f -> SelectPill(f.displayName(lang).take(28), l.food?.id == f.id, { lines = lines.toMutableList().also { it[i] = l.copy(food = f) } }) }
                    }
                }
            }
            item {
                SettingRow(stringResource(R.string.cooked_with_fat), stringResource(R.string.cooked_with_fat_sub), trailing = { RmSwitch(addFat) { addFat = it } })
            }
            item {
                Text("${(total.kcal ?: 0.0).roundToInt()} kcal · ${(total.protein ?: 0.0).roundToInt()} g ${stringResource(R.string.protein).lowercase()}", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                PrimaryButton(stringResource(R.string.add_to_x, mealLabel(meal)), {
                    scope.launch {
                        val conf = if (photo) "PHOTO" else "ESTIMATE"
                        lines.forEach { l -> l.food?.let { c.nutrition.logFood(it, l.grams, "g", meal, day, conf) } }
                        if (addFat) oil?.let { c.nutrition.logFood(it, 10.0, "g", meal, day, "ESTIMATE") }
                        onLogged()
                    }
                }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = lines.any { it.food != null })
            }
        }
    }
}
