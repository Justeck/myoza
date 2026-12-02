package app.myoza.phone.ui.food

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myoza.data.db.FoodLogEntity
import app.myoza.phone.R
import app.myoza.phone.nutrition.FoodModules
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/** Cards for the optional food modules; each appears only when its module is switched on. */
@Composable
fun ModuleCards(modules: Set<String>, day: String, entries: List<FoodLogEntity>, numbers: Boolean) {
    val today = day == LocalDate.now().toString()
    if (FoodModules.DRINKS in modules) DrinksCard(day, entries, numbers)
    if (FoodModules.FASTING in modules && today) FastingCard()
    if (FoodModules.CYCLE in modules && today) CycleCard()
}

@Composable
private fun DrinksCard(day: String, entries: List<FoodLogEntity>, numbers: Boolean) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val s = remember(entries) { c.foodModules.drinkSummary(entries) }
    RmCard {
        Overline(stringResource(R.string.module_drinks))
        val caffeine = if (numbers) stringResource(R.string.caffeine_x_mg, s.caffeineMg.roundToInt()) else stringResource(
            when { s.caffeineMg == 0.0 -> R.string.caffeine_none; s.caffeineMg <= FoodModules.CAFFEINE_REFERENCE_MG -> R.string.caffeine_ok; else -> R.string.caffeine_high })
        Text(caffeine, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
        if (numbers && s.caffeineMg > FoodModules.CAFFEINE_REFERENCE_MG) Text(stringResource(R.string.caffeine_high), style = MaterialTheme.typography.bodySmall, color = rm.warning)
        if (s.lateCaffeine) Text(stringResource(R.string.caffeine_late), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
        if (s.alcoholG > 0) Text(
            if (numbers) stringResource(R.string.alcohol_x, "%.1f".format(s.standardDrinks), s.alcoholG.roundToInt()) else stringResource(R.string.alcohol_words),
            style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            c.foodModules.drinks.forEach { d ->
                val name = drinkLabel(d.id)
                SuggestionChip(onClick = { scope.launch { c.foodModules.logDrink(d, name, day) } }, label = { Text("+ $name") })
            }
        }
    }
}

@Composable
private fun drinkLabel(id: String) = stringResource(when (id) {
    "espresso" -> R.string.drink_espresso; "coffee" -> R.string.drink_coffee; "tea" -> R.string.drink_tea; "energy" -> R.string.drink_energy
    "cola" -> R.string.drink_cola; "beer" -> R.string.drink_beer; "wine" -> R.string.drink_wine; else -> R.string.drink_spirit
})

@Composable
private fun FastingCard() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var f by remember { mutableStateOf<FoodModules.Fast?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { f = c.foodModules.fast(); while (true) { delay(60_000); now = System.currentTimeMillis() } }
    val fast = f ?: return
    RmCard {
        Overline(stringResource(R.string.module_fasting))
        val start = fast.startedAt
        if (start != null) {
            val h = (now - start) / 3_600_000.0
            Text(stringResource(R.string.fasting_for, h.toInt(), ((h % 1) * 60).toInt(), fast.targetHours), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
            LinearProgressIndicator(progress = { (h / fast.targetHours).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            if (h >= fast.targetHours) Text(stringResource(R.string.fasting_done), style = MaterialTheme.typography.bodySmall, color = rm.accent)
            SecondaryButton(stringResource(R.string.end_fast), { scope.launch { c.foodModules.endFast(); f = c.foodModules.fast() } }, Modifier.fillMaxWidth())
        } else {
            fast.lastMealAt?.let { Text(stringResource(R.string.last_meal_at, Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(12, 14, 16, 18).forEach { h -> SelectPill("$h h", fast.targetHours == h, { scope.launch { c.foodModules.setFastHours(h); f = c.foodModules.fast() } }) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(stringResource(R.string.start_fast_now), { scope.launch { c.foodModules.startFast(); f = c.foodModules.fast() } }, Modifier.weight(1f))
                fast.lastMealAt?.let { last -> SecondaryButton(stringResource(R.string.from_last_meal), { scope.launch { c.foodModules.startFast(last); f = c.foodModules.fast() } }, Modifier.weight(1f)) }
            }
        }
        Text(stringResource(R.string.fasting_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun CycleCard() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var cy by remember { mutableStateOf<FoodModules.Cycle?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cy = c.foodModules.cycle(); loaded = true }
    if (!loaded) return
    RmCard {
        Overline(stringResource(R.string.module_cycle))
        val k = cy
        if (k == null) Text(stringResource(R.string.cycle_setup), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        else {
            Text(stringResource(R.string.cycle_day_x, k.day, k.length), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
            Text(stringResource(when (k.phase) {
                FoodModules.Phase.MENSTRUAL -> R.string.phase_menstrual; FoodModules.Phase.FOLLICULAR -> R.string.phase_follicular
                FoodModules.Phase.OVULATION -> R.string.phase_ovulation; FoodModules.Phase.LUTEAL -> R.string.phase_luteal
            }), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        }
        SecondaryButton(stringResource(R.string.period_started_today), { scope.launch { c.foodModules.logPeriodStart(); cy = c.foodModules.cycle() } }, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

/** Settings rows for the modules (Goals & targets). */
@Composable
fun ModuleSettings() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val st by c.settings.settings.collectAsState(initial = null)
    val on = st?.foodModules ?: return
    fun toggle(m: String, v: Boolean) { scope.launch { c.settings.update { it.copy(foodModules = if (v) it.foodModules + m else it.foodModules - m) } } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Overline(stringResource(R.string.optional_modules))
        listOf(
            Triple(FoodModules.DRINKS, R.string.module_drinks, R.string.module_drinks_body),
            Triple(FoodModules.FASTING, R.string.module_fasting, R.string.module_fasting_body),
            Triple(FoodModules.EATING_OUT, R.string.module_eating_out, R.string.module_eating_out_body),
            Triple(FoodModules.CYCLE, R.string.module_cycle, R.string.module_cycle_body),
        ).forEach { (m, t, b) -> SettingRow(stringResource(t), stringResource(b), trailing = { RmSwitch(m in on) { v -> toggle(m, v) } }) }
    }
}
