package app.myoza.phone.ui.food

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.nutrition.*
import app.myoza.phone.R
import app.myoza.phone.nutrition.NutritionService
import app.myoza.phone.nutrition.RecipePacks
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val imageCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}
private val http = okhttp3.OkHttpClient()

/** Recipe photo: local file if saved, otherwise loaded online (kept in memory only); gradient placeholder offline. */
@Composable
fun RecipeImage(recipe: Recipe, modifier: Modifier, cacheToDisk: Boolean = false) {
    val c = LocalContainer.current
    var img by remember(recipe.id) { mutableStateOf(imageCache.get(recipe.id)) }
    LaunchedEffect(recipe.id, cacheToDisk) {
        if (img != null && !cacheToDisk) return@LaunchedEffect
        img = withContext(Dispatchers.IO) {
            runCatching {
                val src = if (cacheToDisk) c.recipePacks.cachePhoto(recipe) ?: c.recipePacks.photo(recipe) else c.recipePacks.photo(recipe)
                val bytes = when (src) {
                    is File -> src.readBytes()
                    is String -> http.newCall(okhttp3.Request.Builder().url(src).build()).execute().use { if (it.isSuccessful) it.body.bytes() else null }
                    else -> null
                } ?: return@runCatching null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = if (cacheToDisk) 1 else 2 })?.asImageBitmap()
            }.getOrNull()?.also { imageCache.put(recipe.id, it) }
        }
    }
    // No photo (Myoza originals): a calm, cuisine-tinted gradient with a meal-type icon instead of an empty box.
    val hue = remember(recipe.cuisine) { ((recipe.cuisine ?: recipe.title).hashCode().toUInt().toLong() % 360).toFloat() }
    val tint = androidx.compose.ui.graphics.Color.hsv(hue, 0.45f, 0.42f)
    Box(modifier.background(Brush.linearGradient(listOf(if (img == null) tint else rm.surfaceHigh, rm.accent.copy(alpha = 0.30f), rm.surfaceHigh)))) {
        img?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            ?: Icon(mealIcon(recipe), null, tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f), modifier = Modifier.align(Alignment.Center).fillMaxSize(0.34f))
    }
}

/** "Chicken breast, cooked: 900 g raw" → "Chicken breast, cooked"; "900 g mixed potatoes" → "mixed potatoes" (the scaled grams are shown separately). */
internal fun ingredientName(text: String): String {
    val beforeColon = text.substringBefore(':').trim()
    if (text.contains(':') && beforeColon.isNotEmpty()) return beforeColon
    return text.replace(Regex("^\\s*[\\d.,/½¼¾]+\\s*(g|kg|ml|l|oz|lb|cups?|tbsp|tsp)?\\b\\.?\\s*(of\\s+)?", RegexOption.IGNORE_CASE), "").ifBlank { text }
}

private fun mealIcon(r: Recipe) = when {
    "DESSERT" in r.mealTypes -> Icons.Rounded.Cake
    "DRINK" in r.mealTypes -> Icons.Rounded.LocalDrink
    "BREAKFAST" in r.mealTypes -> Icons.Rounded.BakeryDining
    "SNACK" in r.mealTypes -> Icons.Rounded.Cookie
    "vegan" in r.diets || "vegetarian" in r.diets -> Icons.Rounded.Eco
    else -> Icons.Rounded.RestaurantMenu
}

/** Browse downloaded recipes; manage region packs. */
@Composable
fun RecipesScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = c.nutrition.lang()
    val recipes by c.recipePacks.recipes.collectAsState()
    var index by remember { mutableStateOf<RecipePacks.Index?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var meal by remember { mutableStateOf<String?>(null) }
    var showPacks by remember { mutableStateOf(false) }
    val installed = remember(recipes) { c.recipePacks.installed() }
    LaunchedEffect(Unit) { c.recipePacks.ensureLoaded(); index = c.recipePacks.index(); if (c.recipePacks.installed().isEmpty()) showPacks = true }
    val list = remember(recipes, query, meal) {
        val q = foldQ(query)
        recipes.filter { r -> (meal == null || meal in r.mealTypes) && (q.isBlank() || foldQ(r.titles[lang] ?: r.title).contains(q) || foldQ(r.title).contains(q) || r.ingredients.any { foldQ(it.text).contains(q) }) }
            .sortedBy { it.titles[lang] ?: it.title }
    }
    var importing by remember { mutableStateOf(false) }
    Scaffold(containerColor = rm.background, topBar = {
        RmTopBar(stringResource(R.string.recipes), onBack = { nav.popBackStack() }, actions = {
            IconButton(onClick = { importing = true }) { Icon(Icons.Rounded.AddLink, stringResource(R.string.import_recipe)) }
            IconButton(onClick = { showPacks = !showPacks }) { Icon(Icons.Rounded.Download, stringResource(R.string.recipe_packs)) }
        })
    }) { pad ->
        if (importing) ImportRecipeDialog(onDismiss = { importing = false }, onSaved = { id -> importing = false; nav.navigate(Routes.editRecipe(id)) })
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showPacks) {
                item {
                    RmCard {
                        Text(stringResource(R.string.recipe_packs), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                        Text(stringResource(R.string.recipe_packs_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                        if (index == null) Text(stringResource(R.string.packs_offline), style = MaterialTheme.typography.bodySmall, color = rm.warning, modifier = Modifier.padding(top = 6.dp))
                        index?.packs?.forEach { p ->
                            val have = p.id in installed
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.title(lang), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
                                    Text(stringResource(R.string.pack_meta, p.recipes, (p.sizeKb / 1024.0).let { "%.1f".format(it) }), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                                }
                                when {
                                    busy == p.id -> CircularProgressIndicator(Modifier.size(22.dp), color = rm.accent, strokeWidth = 2.dp)
                                    have -> TextButton(onClick = { scope.launch { busy = p.id; c.recipePacks.remove(p.id); busy = null } }) { Text(stringResource(R.string.remove), color = rm.textSecondary) }
                                    else -> FilledTonalButton(onClick = { scope.launch { busy = p.id; c.recipePacks.download(p.id); busy = null } }) { Text(stringResource(R.string.download)) }
                                }
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(query, { query = it }, placeholder = { Text(stringResource(R.string.search_recipes)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectPill(stringResource(R.string.all), meal == null, { meal = null })
                    listOf("BREAKFAST" to R.string.breakfast, "LUNCH" to R.string.lunch, "DINNER" to R.string.dinner, "SNACK" to R.string.snacks, "DESSERT" to R.string.desserts).forEach { (k, r) ->
                        SelectPill(stringResource(r), meal == k, { meal = if (meal == k) null else k })
                    }
                }
            }
            if (recipes.isEmpty() && !showPacks) item { EmptyState(stringResource(R.string.no_recipes_yet), stringResource(R.string.no_recipes_yet_body), icon = Icons.Rounded.MenuBook, action = stringResource(R.string.recipe_packs), onAction = { showPacks = true }) }
            items(list, key = { it.id }) { r -> RecipeRow(r, lang) { nav.navigate(Routes.recipe(r.id)) } }
        }
    }
}

@Composable
private fun RecipeRow(r: Recipe, lang: String, servings: Double? = null, reasons: List<String> = emptyList(), onClick: () -> Unit) {
    val st by LocalContainer.current.settings.settings.collectAsState(initial = null)
    // No-numbers mode: recipes still show time and servings, never calories or grams.
    val n = r.perServing?.let { if (servings != null) it * servings else it }?.takeIf { st?.nutritionNumbers != false }
    val servingsLabel = servings?.let { stringResource(R.string.x_servings, fmtAmount(it)) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(rm.surfaceRaised).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RecipeImage(r, Modifier.size(86.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(r.titles[lang] ?: r.title, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val minutes = (r.prepMin ?: 0) + (r.cookMin ?: 0)
            Text(listOfNotNull(n?.kcal?.let { "${it.roundToInt()} kcal" }, n?.protein?.let { "${it.roundToInt()} g ${stringResource(R.string.protein).lowercase()}" },
                minutes.takeIf { it > 0 }?.let { "$it min" }, servingsLabel).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            if (reasons.isNotEmpty()) {
                val labels = reasons.map { reasonLabel(it) }
                Text(labels.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = rm.accentBright)
            }
        }
    }
}

@Composable
private fun reasonLabel(r: String) = when (r) {
    "protein" -> stringResource(R.string.why_protein); "fits" -> stringResource(R.string.why_fits); "likes" -> stringResource(R.string.why_likes)
    "favourite" -> stringResource(R.string.favourite); "quick" -> stringResource(R.string.cat_quick); "training" -> stringResource(R.string.why_training); else -> r
}

private fun foldQ(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/**
 * "What should I eat?" — local recommendations (no AI): recipes from downloaded packs and the user's own, portion-scaled
 * to what is left today, filtered by allergies and diet first.
 */
@Composable
fun SuggestionsCard(nav: NavHostController, day: String, remaining: Nutrients, meal: NutritionService.Meal) {
    val c = LocalContainer.current
    val lang = c.nutrition.lang()
    val recipes by c.recipePacks.recipes.collectAsState()
    var suggestions by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    LaunchedEffect(Unit) { c.recipePacks.ensureLoaded() }
    LaunchedEffect(recipes, remaining.kcal, meal) {
        suggestions = withContext(Dispatchers.Default) { c.nutrition.suggest(recipes, remaining, meal, day) }
    }
    RmCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lightbulb, null, tint = rm.accent); Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.what_to_eat_x, mealLabel(meal).lowercase()), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { nav.navigate(Routes.RECIPES) }) { Text(stringResource(R.string.all_recipes), color = rm.accent) }
        }
        if (recipes.isEmpty()) {
            Text(stringResource(R.string.suggestions_need_pack), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
            SecondaryButton(stringResource(R.string.recipe_packs), { nav.navigate(Routes.RECIPES) }, Modifier.padding(top = 8.dp), icon = Icons.Rounded.Download, height = 44.dp)
        } else if (suggestions.isEmpty()) {
            Text(stringResource(R.string.no_suggestions), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                suggestions.take(3).forEach { s -> RecipeRow(s.recipe, lang, s.servings, s.reasons) { nav.navigate(Routes.recipe(s.recipe.id, s.servings)) } }
            }
        }
    }
}

@Composable
fun RecipeDetailScreen(nav: NavHostController, id: String, suggestedServings: Double?) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = c.nutrition.lang()
    val recipes by c.recipePacks.recipes.collectAsState()
    var mine by remember { mutableStateOf<Recipe?>(null) }
    LaunchedEffect(id) { c.recipePacks.ensureLoaded(); if (c.recipePacks.byId(id) == null) mine = c.library.get(id)?.let { runCatching { Payloads.recipe(it.payload) }.getOrNull() } }
    val r = recipes.firstOrNull { it.id == id } ?: mine ?: return
    var servings by remember(id) { mutableStateOf(suggestedServings ?: 1.0) }
    var meal by remember { mutableStateOf(c.nutrition.mealForNow()) }
    var logged by remember { mutableStateOf(false) }
    val per = r.perServing
    Scaffold(containerColor = rm.background, topBar = {
        RmTopBar(r.titles[lang] ?: r.title, onBack = { nav.popBackStack() }, actions = {
            IconButton(onClick = {
                scope.launch {
                    // "Make it mine": an independent copy in the personal library; the original never changes.
                    val newId = Forks.newId(ContentKind.RECIPE)
                    val copy = Forks.recipe(r.copy(title = r.titles[lang] ?: r.title, steps = r.stepsByLang[lang] ?: r.steps), newId, "")
                    c.library.save(newId, ContentKind.RECIPE, copy.title, Payloads.encode(copy), originId = r.id, originVersion = r.pack, originKind = OriginKind.PACK)
                    nav.navigate(Routes.editRecipe(newId))
                }
            }) { Icon(Icons.Rounded.EditNote, stringResource(R.string.make_it_mine)) }
            app.myoza.phone.ui.library.ShareAction(ContentKind.RECIPE, r.titles[lang] ?: r.title) { Payloads.encode(r) }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { RecipeImage(r, Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(24.dp)), cacheToDisk = true) }
            item {
                Text(r.titles[lang] ?: r.title, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
                val minutes = (r.prepMin ?: 0) + (r.cookMin ?: 0)
                Text(listOfNotNull(minutes.takeIf { it > 0 }?.let { "$it min" }, r.cuisine?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                if (r.allergens.isNotEmpty()) Text(stringResource(R.string.contains_x, r.allergens.joinToString(", ")), style = MaterialTheme.typography.bodySmall, color = rm.warning)
            }
            per?.let { p ->
                item {
                    RmCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.servings), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { servings = (servings - 0.25).coerceAtLeast(0.25) }) { Icon(Icons.Rounded.Remove, null) }
                            Text(fmtAmount(servings), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                            IconButton(onClick = { servings += 0.25 }) { Icon(Icons.Rounded.Add, null) }
                        }
                        val n = p * servings
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            listOf("${(n.kcal ?: 0.0).roundToInt()}" to "kcal", "${(n.protein ?: 0.0).roundToInt()} g" to stringResource(R.string.protein), "${(n.carbs ?: 0.0).roundToInt()} g" to stringResource(R.string.carbs), "${(n.fat ?: 0.0).roundToInt()} g" to stringResource(R.string.fat)).forEach { (v, l) ->
                                Column { Text(v, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary); Text(l, style = MaterialTheme.typography.labelSmall, color = rm.textTertiary) }
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NutritionService.Meal.entries.forEach { m -> SelectPill(mealLabel(m), meal == m, { meal = m }) }
                        }
                        PrimaryButton(if (logged) stringResource(R.string.logged) else stringResource(R.string.add_to_x, mealLabel(meal)), {
                            scope.launch { c.nutrition.logRecipe(r, servings, meal); logged = true }
                        }, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !logged, height = 52.dp)
                    }
                }
            }
            item {
                Overline(if (servings == 1.0) stringResource(R.string.ingredients_for_one) else stringResource(R.string.ingredients_for_x, fmtAmount(servings)))
                val f = servings / r.servings.coerceAtLeast(0.1)
                r.ingredients.forEach { ing ->
                    Text("• " + listOfNotNull(ing.grams?.let { "${(it * f).roundToInt()} g" }, if (ing.grams != null) ingredientName(ing.text) else ing.text).joinToString(" "), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
            }
            val steps = r.stepsByLang[lang] ?: r.steps
            if (steps.isNotEmpty()) item {
                Overline(stringResource(R.string.method))
                steps.forEachIndexed { i, s -> Row(Modifier.padding(top = 6.dp)) { Text("${i + 1}", color = rm.accent, modifier = Modifier.width(22.dp)); Text(s, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) } }
            }
            item { Text(stringResource(R.string.recipe_nutrition_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
        }
    }
}

/** Paste a link to a recipe page; Myoza reads its recipe data and creates an editable personal copy. */
@Composable
private fun ImportRecipeDialog(onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Int?>(null) }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, containerColor = rm.surfaceRaised,
        title = { Text(stringResource(R.string.import_recipe)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.import_recipe_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                OutlinedTextField(url, { url = it.trim(); msg = null }, singleLine = true, label = { Text(stringResource(R.string.recipe_link)) }, modifier = Modifier.fillMaxWidth())
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                msg?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = rm.warning) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && url.length > 8, onClick = {
                busy = true
                scope.launch {
                    when (val r = c.recipeImport.import(url)) {
                        is app.myoza.phone.nutrition.RecipeImport.Outcome.Saved -> onSaved(r.id)
                        app.myoza.phone.nutrition.RecipeImport.Outcome.NoRecipe -> msg = R.string.import_no_recipe
                        app.myoza.phone.nutrition.RecipeImport.Outcome.Failed -> msg = R.string.import_failed
                    }
                    busy = false
                }
            }) { Text(stringResource(R.string.import_action), color = rm.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } })
}
