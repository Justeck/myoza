package app.myoza.phone.ui.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myoza.domain.nutrition.FoodPreferences
import app.myoza.domain.nutrition.NutritionGoal
import app.myoza.phone.R
import app.myoza.phone.nutrition.NutritionService
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.food.allergenLabel
import app.myoza.phone.ui.food.dietLabel
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch

/**
 * Step 2: food, in under a minute. Strict requirements (allergies, diet) are separated from preferences; everything
 * can be changed later in Goals and targets. Targets are calculated locally from the basics just entered.
 */
@Composable
internal fun FoodStep(onBack: () -> Unit, onNext: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var goal by remember { mutableStateOf(NutritionGoal.MAINTAIN) }
    var allergies by remember { mutableStateOf(setOf<String>()) }
    var diets by remember { mutableStateOf(setOf<String>()) }
    var dislikes by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf<Int?>(30) }
    var tracking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { goal = c.nutrition.nutritionProfile().goal }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepHeader(2, stringResource(R.string.food_step_title), stringResource(R.string.food_step_sub))
            Overline(stringResource(R.string.goal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(NutritionGoal.LOSE to R.string.goal_lose, NutritionGoal.MAINTAIN to R.string.goal_maintain, NutritionGoal.RECOMP to R.string.goal_recomp, NutritionGoal.GAIN to R.string.goal_gain)
                    .forEach { (g, r) -> SelectPill(stringResource(r), goal == g, { goal = g }) }
            }
            Overline(stringResource(R.string.allergies_strict))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("gluten", "milk", "eggs", "nuts", "peanuts", "fish", "crustaceans", "soy", "sesame").forEach { a ->
                    SelectPill(allergenLabel(a), a in allergies, { allergies = if (a in allergies) allergies - a else allergies + a })
                }
            }
            Overline(stringResource(R.string.diet))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("vegetarian", "vegan", "pescatarian", "lactose_free", "halal").forEach { d -> SelectPill(dietLabel(d), d in diets, { diets = if (d in diets) diets - d else diets + d }) }
            }
            OutlinedTextField(dislikes, { dislikes = it.take(200) }, label = { Text(stringResource(R.string.foods_i_dislike)) }, modifier = Modifier.fillMaxWidth())
            Overline(stringResource(R.string.weekday_cooking_time))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, null).forEach { m -> SelectPill(m?.let { "≤ $it min" } ?: stringResource(R.string.any), minutes == m, { minutes = m }) }
            }
            SettingRow(stringResource(R.string.count_calories), stringResource(R.string.count_calories_sub), trailing = { RmSwitch(tracking) { tracking = it } })
            Text(stringResource(R.string.nutrition_disclaimer), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.back), onBack, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.next), {
                scope.launch {
                    val p = c.nutrition.nutritionProfile()
                    c.nutrition.saveProfile(p.copy(goal = goal, rateKgPerWeek = when (goal) { NutritionGoal.LOSE -> -0.4; NutritionGoal.GAIN -> 0.25; else -> 0.0 }))
                    c.kv.put(NutritionService.K_PREFS, FoodPreferences.serializer(), FoodPreferences(allergies = allergies, diets = diets,
                        dislikes = dislikes.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet(), maxMinutes = minutes))
                    c.settings.update { it.copy(nutritionNumbers = tracking) }
                    onNext()
                }
            }, Modifier.weight(2f))
        }
    }
}
