package app.myoza.phone.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.nutrition.*
import app.myoza.phone.R
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Create or edit a personal recipe. Every change recalculates nutrition instantly and deterministically from the
 * food database (no AI): swap chicken for beef or 100 g → 150 g of pasta and the numbers follow.
 */
@Composable
fun RecipeEditScreen(nav: NavHostController, editId: String?) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = c.nutrition.lang()
    var id by remember { mutableStateOf(editId) }
    var title by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("2") }
    var ingredients by remember { mutableStateOf(listOf<Ingredient>()) }
    var steps by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf<Pair<String?, String?>>(null to null) }
    val foods = remember { mutableStateMapOf<String, Food>() }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(editId) {
        val item = editId?.let { c.library.get(it) } ?: return@LaunchedEffect
        val r = runCatching { Payloads.recipe(item.payload) }.getOrNull() ?: return@LaunchedEffect
        title = r.title; servings = fmtAmount(r.servings); ingredients = r.ingredients; steps = r.steps.joinToString("\n")
        origin = item.originId to item.originVersion
        r.ingredients.mapNotNull { it.foodId }.distinct().forEach { fid -> c.nutrition.food(fid)?.let { foods[fid] = it } }
    }
    val recipe = Recipe(id = id ?: "draft", title = title.ifBlank { "Recipe" }, servings = servings.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.25) ?: 1.0,
        ingredients = ingredients, steps = steps.lines().map { it.trim() }.filter { it.isNotEmpty() })
    val nutrition = remember(ingredients, servings, foods.size) { NutritionEngine.recipe(recipe, { foods[it] }) }

    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(if (editId == null) R.string.new_recipe else R.string.edit_recipe), onBack = { nav.popBackStack() }) },
        bottomBar = {
            Box(Modifier.navigationBarsPadding().padding(16.dp)) {
                PrimaryButton(stringResource(R.string.save), {
                    scope.launch {
                        val rid = id ?: Forks.newId(ContentKind.RECIPE)
                        val allergens = ingredients.mapNotNull { it.foodId }.flatMap { foods[it]?.allergens ?: emptySet() }.toSet()
                        val toSave = recipe.copy(id = rid, perServing = null, allergens = allergens, allergensKnown = ingredients.all { i -> i.foodId != null && foods[i.foodId]?.allergensKnown == true })
                        c.library.save(rid, ContentKind.RECIPE, toSave.title, Payloads.encode(toSave), originId = origin.first, originVersion = origin.second,
                            originKind = if (origin.first != null) OriginKind.PACK else OriginKind.SCRATCH)
                        id = rid
                        nav.popBackStack()
                    }
                }, Modifier.fillMaxWidth(), enabled = title.isNotBlank() && ingredients.isNotEmpty())
            }
        }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { OutlinedTextField(title, { title = it.take(80) }, label = { Text(stringResource(R.string.recipe_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item {
                OutlinedTextField(servings, { servings = it.take(4) }, label = { Text(stringResource(R.string.servings)) }, singleLine = true, modifier = Modifier.width(140.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            item {
                RmCard {
                    Overline(stringResource(R.string.per_serving))
                    val p = nutrition.perServing
                    Text("${(p.kcal ?: 0.0).roundToInt()} kcal · ${(p.protein ?: 0.0).roundToInt()} g ${stringResource(R.string.protein).lowercase()} · ${(p.carbs ?: 0.0).roundToInt()} g ${stringResource(R.string.carbs).lowercase()} · ${(p.fat ?: 0.0).roundToInt()} g ${stringResource(R.string.fat).lowercase()}",
                        style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    if (nutrition.unresolved.isNotEmpty()) Text(stringResource(R.string.unmatched_ingredients_x, nutrition.unresolved.joinToString(", ") { it.text }), style = MaterialTheme.typography.bodySmall, color = rm.warning)
                    if (nutrition.estimatedUnits) Text(stringResource(R.string.estimated_conversion), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                }
            }
            item { Overline(stringResource(R.string.ingredients)) }
            itemsIndexed(ingredients) { i, ing ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.surfaceRaised).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ing.foodId?.let { foods[it]?.displayName(lang) } ?: ing.text, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ing.foodId == null) Text(stringResource(R.string.not_matched), style = MaterialTheme.typography.labelSmall, color = rm.warning)
                    }
                    var grams by remember(ing) { mutableStateOf(ing.grams?.roundToInt()?.toString() ?: "") }
                    OutlinedTextField(grams, { v -> grams = v.take(5); v.toDoubleOrNull()?.let { g -> ingredients = ingredients.toMutableList().also { it[i] = ing.copy(grams = g, amount = g, unit = "g") } } },
                        suffix = { Text("g") }, singleLine = true, modifier = Modifier.width(104.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    IconButton(onClick = { ingredients = ingredients.toMutableList().also { it.removeAt(i) } }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove), tint = rm.textTertiary) }
                }
            }
            item { SecondaryButton(stringResource(R.string.add_ingredient), { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add, height = 48.dp) }
            item { OutlinedTextField(steps, { steps = it.take(4000) }, label = { Text(stringResource(R.string.steps_one_per_line)) }, modifier = Modifier.fillMaxWidth(), minLines = 4) }
        }
    }
    if (adding) IngredientPicker(onDismiss = { adding = false }) { food, grams ->
        foods[food.id] = food
        ingredients = ingredients + Ingredient(foodId = food.id, text = food.displayName(lang), amount = grams, unit = "g", grams = grams)
        adding = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IngredientPicker(onDismiss: () -> Unit, onPick: (Food, Double) -> Unit) {
    val c = LocalContainer.current
    val lang = c.nutrition.lang()
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Food>>(emptyList()) }
    var grams by remember { mutableStateOf("100") }
    LaunchedEffect(q) { if (q.trim().length < 2) { hits = emptyList(); return@LaunchedEffect }; delay(200); hits = c.nutrition.search(q).map { it.food }.take(25) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).heightIn(min = 300.dp, max = 640.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(q, { q = it }, placeholder = { Text(stringResource(R.string.search_food)) }, singleLine = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(grams, { grams = it.take(5) }, suffix = { Text("g") }, singleLine = true, modifier = Modifier.width(100.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(hits) { _, f ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(rm.surface).clickable { onPick(f, grams.toDoubleOrNull() ?: 100.0) }.padding(12.dp)) {
                        Text(f.displayName(lang), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${(f.per100.kcal ?: 0.0).roundToInt()} kcal/100g", style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
                    }
                }
            }
        }
    }
}
