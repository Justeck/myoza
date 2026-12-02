package app.myoza.phone.ui.food

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.FoodLogEntity
import app.myoza.domain.nutrition.N
import app.myoza.domain.nutrition.NutritionTargets
import app.myoza.phone.R
import app.myoza.phone.nutrition.NutritionService.Meal
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/**
 * The food diary. Calories and protein first; carbs, fat and micronutrients one tap away. Logging is built around
 * habits: each meal shows what the user usually eats there as one-tap chips.
 */
@Composable
fun FoodScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val entries by c.food.observeDay(day).collectAsState(initial = emptyList())
    var targets by remember { mutableStateOf<NutritionTargets?>(null) }
    LaunchedEffect(day) { targets = c.nutrition.targetsFor(day) }
    val totals = remember(entries) { c.nutrition.totals(entries) }
    var details by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FoodLogEntity?>(null) }
    val date = LocalDate.parse(day)
    val settings by c.settings.settings.collectAsState(initial = null)
    val numbers = settings?.nutritionNumbers ?: true

    LazyColumn(Modifier.fillMaxSize().background(rm.background).statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tab_food), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = { day = date.minusDays(1).toString() }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous_day)) }
                Text(dayLabel(date), style = MaterialTheme.typography.labelLarge, color = rm.textSecondary)
                IconButton(onClick = { day = date.plusDays(1).toString() }, enabled = date.isBefore(LocalDate.now())) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next_day)) }
            }
        }
        if (!numbers) item { targets?.let { NoNumbersSummary(totals, it, entries) } }
        if (numbers) item {
            val t = targets
            RmCard(onClick = { details = !details }, modifier = Modifier.animateContentSize()) {
                val kcal = totals.nutrients.kcal ?: 0.0
                val protein = totals.nutrients.protein ?: 0.0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(progress = if (t != null) (kcal / t.kcal).toFloat().coerceIn(0f, 1f) else 0f, modifier = Modifier.size(104.dp), stroke = 10.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val left = (t?.kcal ?: 0.0) - kcal
                            Text(left.roundToInt().coerceAtLeast(0).toString(), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                            Text(stringResource(if (left >= 0) R.string.kcal_left else R.string.kcal_over), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MacroLine(stringResource(R.string.calories), kcal, t?.kcal, "kcal", rm.accent)
                        MacroLine(stringResource(R.string.protein), protein, t?.protein, "g", rm.accentBright, incomplete = N.PROTEIN in totals.nutrients.incomplete)
                    }
                }
                if (details && t != null) {
                    Spacer(Modifier.height(14.dp))
                    MacroLine(stringResource(R.string.carbs), totals.nutrients.carbs ?: 0.0, t.carbs, "g", rm.textSecondary, incomplete = N.CARBS in totals.nutrients.incomplete)
                    Spacer(Modifier.height(8.dp))
                    MacroLine(stringResource(R.string.fat), totals.nutrients.fat ?: 0.0, t.fat, "g", rm.textSecondary, incomplete = N.FAT in totals.nutrients.incomplete)
                    Spacer(Modifier.height(8.dp))
                    MacroLine(stringResource(R.string.fiber), totals.nutrients[N.FIBER] ?: 0.0, t.fiber, "g", rm.textSecondary, incomplete = N.FIBER in totals.nutrients.incomplete || N.FIBER !in totals.nutrients.values)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        (N.DETAIL + N.MICROS).forEach { k ->
                            totals.nutrients[k]?.let { v -> Pill("${nutrientLabel(k)} ${fmtNutrient(k, v)}${if (k in totals.nutrients.incomplete) "+" else ""}") }
                        }
                    }
                    if (totals.nutrients.incomplete.isNotEmpty()) Text(stringResource(R.string.incomplete_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
                    Text(if (t.basis == "ADAPTIVE") stringResource(R.string.targets_adaptive) else stringResource(R.string.targets_formula), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
                } else Text(stringResource(R.string.tap_for_details), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item { WaterRow(totals.waterMl, targets?.waterMl) { ml -> scope.launch { c.nutrition.logWater(ml, day) } } }
        targets?.let { t ->
            if (day == LocalDate.now().toString()) item {
                val left = app.myoza.domain.nutrition.Nutrients.of(
                    N.KCAL to (t.kcal - (totals.nutrients.kcal ?: 0.0)).coerceAtLeast(0.0), N.PROTEIN to (t.protein - (totals.nutrients.protein ?: 0.0)).coerceAtLeast(0.0))
                SuggestionsCard(nav, day, left, c.nutrition.mealForNow())
            }
        }
        item { SupplementsCard(nav, day) }
        settings?.foodModules?.takeIf { it.isNotEmpty() }?.let { mods -> item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ModuleCards(mods, day, entries, numbers, nav) } } }
        Meal.entries.forEach { meal ->
            item(meal.name) {
                MealSection(meal, entries.filter { it.meal == meal.name && it.kind != "WATER" }, day, numbers,
                    onAdd = { nav.navigate(Routes.logFood(meal.name, day)) }, onEdit = { editing = it })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                AssistChip(onClick = { nav.navigate(Routes.NUTRITION_SETTINGS) }, label = { Text(stringResource(R.string.goals_and_targets)) }, leadingIcon = { Icon(Icons.Rounded.Flag, null) })
                AssistChip(onClick = { nav.navigate(Routes.RECIPES) }, label = { Text(stringResource(R.string.recipes)) }, leadingIcon = { Icon(Icons.Rounded.MenuBook, null) })
                AssistChip(onClick = { nav.navigate(Routes.MEAL_PLAN) }, label = { Text(stringResource(R.string.week_plan)) }, leadingIcon = { Icon(Icons.Rounded.EventNote, null) })
                AssistChip(onClick = { nav.navigate(Routes.editRecipe()) }, label = { Text(stringResource(R.string.new_recipe)) }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
                AssistChip(onClick = { nav.navigate(Routes.SUPPLEMENTS) }, label = { Text(stringResource(R.string.supplements)) }, leadingIcon = { Icon(Icons.Rounded.Medication, null) })
                AssistChip(onClick = { nav.navigate(Routes.MY_LIBRARY) }, label = { Text(stringResource(R.string.my_library)) }, leadingIcon = { Icon(Icons.Rounded.Bookmarks, null) })
            }
        }
    }
    editing?.let { e -> EntryEditSheet(e, onDismiss = { editing = null }) }
}

@Composable
private fun MealSection(meal: Meal, items: List<FoodLogEntity>, day: String, numbers: Boolean, onAdd: () -> Unit, onEdit: (FoodLogEntity) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var usual by remember(meal, day) { mutableStateOf<List<FoodLogEntity>>(emptyList()) }
    LaunchedEffect(meal, day, items.size) { usual = c.nutrition.usual(meal).filter { u -> items.none { (it.refId ?: it.name) == (u.refId ?: u.name) } } }
    val kcal = items.sumOf { c.food.nutrientsOf(it).kcal ?: 0.0 }
    var saved by remember(meal) { mutableStateOf<List<app.myoza.domain.nutrition.SavedMeal>>(emptyList()) }
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(meal, items.size) { saved = c.nutrition.savedMeals().filter { it.mealType == null || it.mealType == meal.name } }
    val mealName = mealLabel(meal)
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(mealName, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            if (numbers && items.isNotEmpty()) Text("${kcal.roundToInt()} kcal", style = MaterialTheme.typography.labelLarge, color = rm.textSecondary)
            if (items.size >= 2) IconButton(onClick = { naming = true }) { Icon(Icons.Rounded.BookmarkAdd, stringResource(R.string.save_meal), tint = rm.textSecondary) }
            IconButton(onClick = onAdd) { Icon(Icons.Rounded.AddCircle, stringResource(R.string.add_food), tint = rm.accent) }
        }
        if (saved.isNotEmpty() && items.isEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                saved.forEach { sm -> AssistChip(onClick = { scope.launch { c.nutrition.logSavedMeal(sm, meal, day) } }, label = { Text(sm.title, maxLines = 1) }, leadingIcon = { Icon(Icons.Rounded.Bookmark, null) }) }
            }
        }
        if (naming) {
            var title by remember { mutableStateOf("") }
            AlertDialog(onDismissRequest = { naming = false }, containerColor = rm.surfaceRaised,
                title = { Text(stringResource(R.string.save_meal)) },
                text = { OutlinedTextField(title, { title = it.take(60) }, singleLine = true, placeholder = { Text(stringResource(R.string.save_meal_hint, mealName.lowercase())) }) },
                confirmButton = { TextButton(onClick = { val t = title.ifBlank { mealName }; naming = false; scope.launch { c.nutrition.saveMeal(t, meal, items); saved = c.nutrition.savedMeals().filter { it.mealType == null || it.mealType == meal.name } } }) { Text(stringResource(R.string.save), color = rm.accent) } },
                dismissButton = { TextButton(onClick = { naming = false }) { Text(stringResource(R.string.cancel)) } })
        }
        items.forEach { e ->
            val n = c.food.nutrientsOf(e)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onEdit(e) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(amountLabel(e) + if (e.confidence != "EXACT") " · ${stringResource(R.string.estimate)}" else "", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                }
                if (numbers) Text("${(n.kcal ?: 0.0).roundToInt()}", style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
            }
        }
        if (usual.isNotEmpty()) {
            if (items.isEmpty()) Text(stringResource(R.string.your_usual), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                usual.forEach { u ->
                    SuggestionChip(onClick = { scope.launch { c.nutrition.repeat(u, meal, day) } }, label = { Text("+ ${u.name.take(22)} · ${amountLabel(u)}", maxLines = 1) })
                }
            }
        } else if (items.isEmpty()) {
            Text(stringResource(R.string.nothing_logged_yet), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
        }
    }
}

@Composable
private fun WaterRow(ml: Double, target: Double?, onAdd: (Double) -> Unit) {
    RmCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WaterDrop, null, tint = rm.accentBright)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.water), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                Text("${(ml / 1000).let { "%.1f".format(it) }} / ${((target ?: 2500.0) / 1000).let { "%.1f".format(it) }} L", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
            FilledTonalButton(onClick = { onAdd(250.0) }) { Text("+250 ml") }
            Spacer(Modifier.width(6.dp))
            FilledTonalButton(onClick = { onAdd(500.0) }) { Text("+500") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryEditSheet(e: FoodLogEntity, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var amount by remember { mutableStateOf(fmtAmount(e.amount)) }
    var meal by remember { mutableStateOf(e.meal) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(e.name, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
            OutlinedTextField(amount, { amount = it.take(7) }, label = { Text(stringResource(R.string.amount_x, e.unit)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Meal.entries.forEach { m -> SelectPill(mealLabel(m), meal == m.name, { meal = m.name }) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.delete), { scope.launch { c.food.delete(e.id); onDismiss() } }, Modifier.weight(1f), danger = true)
                PrimaryButton(stringResource(R.string.save), {
                    scope.launch {
                        val a = amount.replace(',', '.').toDoubleOrNull()
                        if (a != null && a > 0) {
                            // Scale the stored snapshot proportionally: deterministic, no lookup needed.
                            val f = a / e.amount
                            val n = c.food.nutrientsOf(e) * f
                            c.food.update(e.copy(amount = a, grams = e.grams?.times(f), meal = meal,
                                nutrients = app.myoza.domain.MyozaJson.encodeToString(app.myoza.domain.nutrition.Nutrients.serializer(), n.rounded())))
                        }
                        onDismiss()
                    }
                }, Modifier.weight(1f), height = 52.dp)
            }
        }
    }
}

@Composable
fun MacroLine(label: String, value: Double, target: Double?, unit: String, color: androidx.compose.ui.graphics.Color, incomplete: Boolean = false) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.labelLarge, color = rm.textSecondary, modifier = Modifier.weight(1f))
            Text("${value.roundToInt()}${if (incomplete) "+" else ""}${target?.let { " / ${it.roundToInt()}" } ?: ""} $unit", style = MaterialTheme.typography.labelLarge, color = rm.textPrimary)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(progress = { if (target != null && target > 0) (value / target).toFloat().coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = color, trackColor = rm.surfaceHigh)
    }
}

@Composable
fun mealLabel(m: Meal) = stringResource(when (m) { Meal.BREAKFAST -> R.string.breakfast; Meal.LUNCH -> R.string.lunch; Meal.DINNER -> R.string.dinner; Meal.SNACK -> R.string.snacks })

@Composable
fun nutrientLabel(k: String): String = stringResource(when (k) {
    N.FIBER -> R.string.fiber; N.SUGAR -> R.string.n_sugar; N.SAT_FAT -> R.string.n_sat_fat; N.SALT -> R.string.n_salt; N.ALCOHOL -> R.string.n_alcohol
    N.CAFFEINE -> R.string.n_caffeine; N.SODIUM -> R.string.n_sodium; N.POTASSIUM -> R.string.n_potassium; N.CALCIUM -> R.string.n_calcium
    N.IRON -> R.string.n_iron; N.MAGNESIUM -> R.string.n_magnesium; N.ZINC -> R.string.n_zinc; N.VIT_C -> R.string.n_vit_c; N.VIT_D -> R.string.n_vit_d
    N.VIT_B12 -> R.string.n_vit_b12; N.VIT_A -> R.string.n_vit_a; N.FOLATE -> R.string.n_folate; N.OMEGA3 -> R.string.n_omega3
    N.PROTEIN -> R.string.protein; N.CARBS -> R.string.carbs; N.FAT -> R.string.fat; else -> R.string.calories
})

fun fmtNutrient(k: String, v: Double): String = when (N.unit(k)) {
    "g" -> if (v < 10) "%.1f g".format(v) else "${v.roundToInt()} g"
    else -> "${v.roundToInt()} ${N.unit(k)}"
}

fun fmtAmount(a: Double) = if (a % 1.0 == 0.0) a.toInt().toString() else "%.1f".format(a)

@Composable
fun amountLabel(e: FoodLogEntity): String = when (e.unit) {
    "g", "ml" -> "${fmtAmount(e.amount)} ${e.unit}"
    "serving" -> if (e.amount == 1.0) stringResource(R.string.one_serving) else stringResource(R.string.n_servings, fmtAmount(e.amount))
    else -> "${fmtAmount(e.amount)} ${e.unit}" + (e.grams?.let { " (${it.roundToInt()} g)" } ?: "")
}

@Composable
private fun dayLabel(d: LocalDate): String = when (d) {
    LocalDate.now() -> stringResource(R.string.today)
    LocalDate.now().minusDays(1) -> stringResource(R.string.yesterday)
    else -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

/**
 * "No numbers" mode: the same guidance without calorie or gram figures — how the day is going in words, so people who
 * prefer not to count still get direction. Water stays visible (it is not a calorie number).
 */
@Composable
private fun NoNumbersSummary(totals: app.myoza.phone.nutrition.NutritionService.DayTotals, t: NutritionTargets, entries: List<FoodLogEntity>) {
    val kcalShare = (totals.nutrients.kcal ?: 0.0) / t.kcal.coerceAtLeast(1.0)
    val proteinShare = (totals.nutrients.protein ?: 0.0) / t.protein.coerceAtLeast(1.0)
    val meals = entries.filter { it.kind != "WATER" && it.kind != "SUPPLEMENT" && it.kind != "MEDICATION" }.map { it.meal }.toSet().size
    RmCard {
        Text(stringResource(R.string.today_so_far), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
        Spacer(Modifier.height(8.dp))
        val energy = when {
            entries.none { it.kind != "WATER" } -> R.string.nn_energy_none
            kcalShare < 0.45 -> R.string.nn_energy_room
            kcalShare < 0.9 -> R.string.nn_energy_on_track
            kcalShare <= 1.08 -> R.string.nn_energy_done
            else -> R.string.nn_energy_over
        }
        val protein = when {
            proteinShare >= 0.9 -> R.string.nn_protein_good
            proteinShare >= kcalShare * 0.8 -> R.string.nn_protein_on_track
            else -> R.string.nn_protein_low
        }
        Text(stringResource(energy), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(protein), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        Spacer(Modifier.height(4.dp))
        Text(pluralStringResource(R.plurals.nn_meals_logged, meals, meals), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
    }
}
