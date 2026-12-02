package app.myoza.phone.ui.food

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.nutrition.*
import app.myoza.phone.R
import app.myoza.phone.nutrition.NutritionService
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Nutrition goal, targets (with how they were calculated), strict requirements and preferences. */
@Composable
fun NutritionSettingsScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf<NutritionProfile?>(null) }
    var t by remember { mutableStateOf<NutritionTargets?>(null) }
    var prefs by remember { mutableStateOf(FoodPreferences()) }
    LaunchedEffect(Unit) {
        p = c.nutrition.nutritionProfile(); t = c.nutrition.targets()
        prefs = c.kv.get(NutritionService.K_PREFS, FoodPreferences.serializer()) ?: FoodPreferences()
    }
    val prof = p ?: return
    fun save(np: NutritionProfile) { p = np; scope.launch { c.nutrition.saveProfile(np); t = c.nutrition.targets() } }
    fun savePrefs(np: FoodPreferences) { prefs = np; scope.launch { c.kv.put(NutritionService.K_PREFS, FoodPreferences.serializer(), np) } }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.goals_and_targets), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            t?.let { tt ->
                item {
                    RmCard {
                        Overline(stringResource(R.string.daily_targets))
                        Text("${tt.kcal.roundToInt()} kcal · ${tt.protein.roundToInt()} g ${stringResource(R.string.protein).lowercase()}", style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                        Text("${stringResource(R.string.carbs)} ${tt.carbs.roundToInt()} g · ${stringResource(R.string.fat)} ${tt.fat.roundToInt()} g · ${stringResource(R.string.fiber)} ${tt.fiber.roundToInt()} g", style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                        Text(stringResource(R.string.expenditure_x, tt.expenditure.roundToInt()) + " · " + if (tt.basis == "ADAPTIVE") stringResource(R.string.targets_adaptive) else stringResource(R.string.targets_formula),
                            style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
                        if (tt.reason.isNotBlank()) Text(tt.reason, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                        if (tt.basis == "ADAPTIVE") TextButton(onClick = { scope.launch { c.nutrition.undoLastTargetChange(); t = c.nutrition.targets() } }) { Text(stringResource(R.string.undo_last_change), color = rm.accent) }
                    }
                }
            }
            item {
                Overline(stringResource(R.string.goal))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(NutritionGoal.LOSE to R.string.goal_lose, NutritionGoal.MAINTAIN to R.string.goal_maintain, NutritionGoal.RECOMP to R.string.goal_recomp, NutritionGoal.GAIN to R.string.goal_gain).forEach { (g, r) ->
                        SelectPill(stringResource(r), prof.goal == g, { save(prof.copy(goal = g, rateKgPerWeek = when (g) { NutritionGoal.LOSE -> -0.4; NutritionGoal.GAIN -> 0.25; else -> 0.0 })) })
                    }
                }
            }
            if (prof.goal == NutritionGoal.LOSE || prof.goal == NutritionGoal.GAIN) item {
                Overline(stringResource(R.string.pace_per_week))
                val options = if (prof.goal == NutritionGoal.LOSE) listOf(-0.25, -0.4, -0.6, -0.8) else listOf(0.1, 0.25, 0.4)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { options.forEach { r -> SelectPill("${"%+.2f".format(r)} kg", prof.rateKgPerWeek == r, { save(prof.copy(rateKgPerWeek = r)) }) } }
            }
            item {
                Overline(stringResource(R.string.daily_activity))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.3 to R.string.act_low, 1.45 to R.string.act_light, 1.6 to R.string.act_moderate, 1.75 to R.string.act_high).forEach { (f, r) -> SelectPill(stringResource(r), kotlin.math.abs(prof.activityFactor - f) < 0.01, { save(prof.copy(activityFactor = f)) }) }
                }
                Text(stringResource(R.string.activity_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp))
            }
            item {
                Overline(stringResource(R.string.protein_per_kg))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(1.6, 1.8, 2.0, 2.2).forEach { g -> SelectPill("$g g/kg", prof.proteinGPerKg == g, { save(prof.copy(proteinGPerKg = g)) }) } }
            }
            item {
                val st by c.settings.settings.collectAsState(initial = null)
                SettingRow(stringResource(R.string.count_calories), stringResource(R.string.count_calories_sub),
                    trailing = { RmSwitch(st?.nutritionNumbers ?: true) { v -> scope.launch { c.settings.update { it.copy(nutritionNumbers = v) } } } })
            }
            item { SettingRow(stringResource(R.string.training_day_cycling), stringResource(R.string.training_day_cycling_body), trailing = { RmSwitch(prof.trainingDayCycling) { save(prof.copy(trainingDayCycling = it)) } }) }
            item {
                Overline(stringResource(R.string.allergies_strict))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Allergens.ALL.forEach { a -> SelectPill(allergenLabel(a), a in prefs.allergies, { savePrefs(prefs.copy(allergies = if (a in prefs.allergies) prefs.allergies - a else prefs.allergies + a)) }) }
                }
                Text(stringResource(R.string.allergy_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp))
            }
            item {
                Overline(stringResource(R.string.diet))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("vegetarian", "vegan", "pescatarian", "gluten_free", "lactose_free", "halal", "kosher").forEach { d ->
                        SelectPill(dietLabel(d), d in prefs.diets, { savePrefs(prefs.copy(diets = if (d in prefs.diets) prefs.diets - d else prefs.diets + d)) })
                    }
                }
            }
            item {
                var dislikes by remember(prefs.dislikes) { mutableStateOf(prefs.dislikes.joinToString(", ")) }
                OutlinedTextField(dislikes, { dislikes = it.take(300); savePrefs(prefs.copy(dislikes = dislikes.split(',').map { s -> s.trim() }.filter { s -> s.isNotEmpty() }.toSet())) },
                    label = { Text(stringResource(R.string.foods_i_dislike)) }, modifier = Modifier.fillMaxWidth())
            }
            item {
                var minutes by remember(prefs.maxMinutes) { mutableStateOf(prefs.maxMinutes?.toString() ?: "") }
                OutlinedTextField(minutes, { minutes = it.take(3); savePrefs(prefs.copy(maxMinutes = minutes.toIntOrNull())) }, label = { Text(stringResource(R.string.max_cooking_minutes)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            item { ModuleSettings() }
            item { Text(stringResource(R.string.nutrition_disclaimer), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
        }
    }
}

@Composable
fun allergenLabel(a: String): String = stringResource(when (a) {
    "gluten" -> R.string.al_gluten; "crustaceans" -> R.string.al_crustaceans; "eggs" -> R.string.al_eggs; "fish" -> R.string.al_fish; "peanuts" -> R.string.al_peanuts
    "soy" -> R.string.al_soy; "milk" -> R.string.al_milk; "nuts" -> R.string.al_nuts; "celery" -> R.string.al_celery; "mustard" -> R.string.al_mustard
    "sesame" -> R.string.al_sesame; "sulphites" -> R.string.al_sulphites; "lupin" -> R.string.al_lupin; else -> R.string.al_molluscs
})

@Composable
fun dietLabel(d: String): String = stringResource(when (d) {
    "vegetarian" -> R.string.diet_vegetarian; "vegan" -> R.string.diet_vegan; "pescatarian" -> R.string.diet_pescatarian; "gluten_free" -> R.string.diet_gluten_free
    "lactose_free" -> R.string.diet_lactose_free; "halal" -> R.string.diet_halal; else -> R.string.diet_kosher
})
