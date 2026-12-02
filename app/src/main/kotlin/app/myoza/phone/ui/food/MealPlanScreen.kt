package app.myoza.phone.ui.food

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.nutrition.MealPlan
import app.myoza.domain.nutrition.WeekPlanner
import app.myoza.phone.R
import app.myoza.phone.nutrition.NutritionService.Meal
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Optional week plan (local, no AI) and its shopping list. */
@Composable
fun MealPlanScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val recipes by c.recipePacks.recipes.collectAsState()
    val st by c.settings.settings.collectAsState(initial = null)
    val numbers = st?.nutritionNumbers ?: true
    var current by remember { mutableStateOf<Pair<MealPlan, LocalDate>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var snack by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Int?>(null) }
    var shopping by remember { mutableStateOf<List<WeekPlanner.ShoppingItem>>(emptyList()) }
    var checked by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) { c.recipePacks.ensureLoaded(); current = c.nutrition.currentPlan(); loaded = true }
    LaunchedEffect(current, recipes) { current?.let { (p, _) -> shopping = c.nutrition.shoppingList(p, recipes); checked = c.nutrition.checkedItems() } }

    fun create() {
        busy = true; note = null
        scope.launch {
            val meals = listOf("BREAKFAST", "LUNCH", "DINNER") + if (snack) listOf("SNACK") else emptyList()
            val p = c.nutrition.createWeekPlan(recipes, meals)
            if (p == null) note = R.string.plan_needs_recipes else { current = c.nutrition.currentPlan(); tab = 0 }
            busy = false
        }
    }

    Scaffold(containerColor = rm.background, topBar = {
        RmTopBar(stringResource(R.string.week_plan), onBack = { nav.popBackStack() }, actions = {
            if (current != null && tab == 1) IconButton(onClick = {
                val text = shopping.filter { it.key !in checked }.joinToString("\n") { i -> "• " + i.name + (i.grams?.let { g -> " — ${grams(g)}" } ?: "") }
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), ctx.getString(R.string.share)))
            }) { Icon(Icons.Rounded.Share, stringResource(R.string.share)) }
        })
    }) { pad ->
        if (!loaded) return@Scaffold
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val cur = current
            if (cur == null) {
                item { EmptyState(stringResource(R.string.week_plan), stringResource(R.string.week_plan_body), icon = Icons.Rounded.EventNote) }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SelectPill(stringResource(R.string.plan_tab), tab == 0, { tab = 0 })
                        SelectPill(stringResource(R.string.shopping_list), tab == 1, { tab = 1 })
                    }
                }
                if (tab == 0) {
                    val (plan, start) = cur
                    (0 until plan.days).forEach { d ->
                        val date = start.plusDays(d.toLong())
                        val meals = plan.meals.filter { it.day == d }
                        item("day$d") {
                            RmCard(padding = 14.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()).replaceFirstChar { it.uppercase() } + " " + date.dayOfMonth,
                                        style = MaterialTheme.typography.titleMedium, color = if (date == LocalDate.now()) rm.accent else rm.textPrimary, modifier = Modifier.weight(1f))
                                    if (numbers) Text("${meals.sumOf { it.nutrients?.kcal ?: 0.0 }.roundToInt()} kcal", style = MaterialTheme.typography.labelMedium, color = rm.textSecondary)
                                }
                                meals.forEach { m ->
                                    val r = recipes.firstOrNull { it.id == m.recipeId }
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = m.recipeId != null) { nav.navigate(Routes.recipe(m.recipeId!!, m.servings)) }.padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text(mealLabel(Meal.valueOf(m.mealType)), style = MaterialTheme.typography.labelMedium, color = rm.textTertiary, modifier = Modifier.width(84.dp))
                                        Text(r?.titles?.get(c.nutrition.lang()) ?: m.title, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("×" + fmtAmount(m.servings), style = MaterialTheme.typography.labelMedium, color = rm.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (shopping.isEmpty()) item { Text(stringResource(R.string.shopping_empty), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
                    items(shopping, key = { it.key }) { i ->
                        val on = i.key in checked
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { scope.launch { c.nutrition.setChecked(i.key, !on); checked = c.nutrition.checkedItems() } }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, { v -> scope.launch { c.nutrition.setChecked(i.key, v); checked = c.nutrition.checkedItems() } })
                            Column(Modifier.weight(1f)) {
                                Text(i.name, style = MaterialTheme.typography.bodyLarge, color = if (on) rm.textTertiary else rm.textPrimary,
                                    textDecoration = if (on) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (i.foodId != null && i.lines.isNotEmpty()) Text(i.lines.first(), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            i.grams?.let { Text(grams(it), style = MaterialTheme.typography.labelLarge, color = rm.textSecondary) }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    SettingRow(stringResource(R.string.plan_include_snack), null, trailing = { RmSwitch(snack) { snack = it } })
                    PrimaryButton(stringResource(if (current == null) R.string.create_week_plan else R.string.new_week_plan), { create() }, Modifier.fillMaxWidth(), enabled = !busy)
                    note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = rm.warning) }
                    Text(stringResource(R.string.week_plan_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                }
            }
        }
    }
}

private fun grams(g: Double) = if (g >= 1000) "%.1f kg".format(g / 1000) else "${(g / 5).roundToInt() * 5} g"
