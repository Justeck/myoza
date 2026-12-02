package app.myoza.phone.ui.food

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.FoodLogEntity
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.nutrition.*
import app.myoza.phone.R
import app.myoza.phone.nutrition.NutritionService.Meal
import app.myoza.phone.nutrition.OpenFoodFacts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Fast logging: search (personal → cached products → generic database), barcode, label photo, quick add, recents. */
@Composable
fun LogFoodScreen(nav: NavHostController, mealName: String?, day: String?) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val theDay = day?.ifBlank { null } ?: c.nutrition.today()
    var meal by remember { mutableStateOf(mealName?.let { runCatching { Meal.valueOf(it) }.getOrNull() } ?: c.nutrition.mealForNow()) }
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<app.myoza.phone.nutrition.NutritionService.Hit>>(emptyList()) }
    var recent by remember { mutableStateOf<List<FoodLogEntity>>(emptyList()) }
    var picked by remember { mutableStateOf<Food?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var quickAdd by remember { mutableStateOf(false) }
    var labelDraft by remember { mutableStateOf<LabelDraft?>(null) }
    var review by remember { mutableStateOf<Pair<app.myoza.phone.nutrition.MealRecognition.Result.Ok, Boolean>?>(null) }
    var describing by remember { mutableStateOf(false) }
    fun handle(r: app.myoza.phone.nutrition.MealRecognition.Result, photo: Boolean) {
        busy = false
        when (r) {
            is app.myoza.phone.nutrition.MealRecognition.Result.Ok -> if (r.lines.isEmpty()) message = ctx.getString(R.string.nothing_recognised) else review = r to photo
            is app.myoza.phone.nutrition.MealRecognition.Result.NeedsAi -> message = ctx.getString(when (r.reason) {
                null -> R.string.needs_ai_for_this; app.myoza.phone.ai.AiOutcome.Reason.OFFLINE -> R.string.queued_offline_meal
                app.myoza.phone.ai.AiOutcome.Reason.BUDGET -> R.string.allowance_used_up; else -> R.string.ai_try_again })
        }
    }
    val mealPhoto = app.myoza.phone.photos.rememberPhotoInput(maxPick = 1) { uris ->
        busy = true; message = null
        scope.launch {
            val jpeg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { app.myoza.phone.photos.Images.jpegForAi(app.myoza.phone.photos.Images.load(ctx, uris.first(), 1280)) }.getOrNull()
            }
            if (jpeg == null) { busy = false; message = ctx.getString(R.string.photo_failed); return@launch }
            handle(c.meals.fromPhoto(jpeg), photo = true)
        }
    }
    LaunchedEffect(meal) { recent = c.nutrition.usual(meal, 12) + c.food.recent(14).filter { it.kind != "WATER" }.distinctBy { it.refId ?: it.name }.take(12) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { hits = emptyList(); return@LaunchedEffect }
        delay(220)
        hits = c.nutrition.search(query)
    }
    val labelInput = app.myoza.phone.photos.rememberPhotoInput(maxPick = 1) { uris ->
        busy = true; message = null
        scope.launch {
            val parsed = readLabel(ctx, uris.first())
            busy = false
            if (parsed == null) message = ctx.getString(R.string.label_not_read)
            labelDraft = LabelDraft(barcode = labelDraft?.barcode, result = parsed)
        }
    }
    fun scan() {
        val scanner = com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx,
            com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder().setBarcodeFormats(
                com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_13, com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_8,
                com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_A, com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_E).build())
        scanner.startScan().addOnSuccessListener { bc ->
            val code = bc.rawValue ?: return@addOnSuccessListener
            busy = true; message = null
            scope.launch {
                when (val r = c.nutrition.barcode(code)) {
                    is OpenFoodFacts.Lookup.Found -> picked = r.food
                    OpenFoodFacts.Lookup.NotFound -> { message = ctx.getString(R.string.barcode_not_found); labelDraft = LabelDraft(barcode = code, result = null) }
                    is OpenFoodFacts.Lookup.Failed -> { message = ctx.getString(R.string.barcode_offline); labelDraft = LabelDraft(barcode = code, result = null) }
                }
                busy = false
            }
        }.addOnFailureListener { message = ctx.getString(R.string.scanner_unavailable) }
    }

    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.add_food), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Meal.entries.forEach { m -> SelectPill(mealLabel(m), meal == m, { meal = m }) } }
            }
            item {
                OutlinedTextField(query, { query = it }, placeholder = { Text(stringResource(R.string.search_food)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp))
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(Icons.Rounded.PhotoCamera, stringResource(R.string.photo_of_meal)) { mealPhoto.takePhoto() }
                    ActionTile(Icons.Rounded.PhotoLibrary, stringResource(R.string.meal_from_gallery)) { mealPhoto.pickPhotos() }
                    ActionTile(Icons.Rounded.EditNote, stringResource(R.string.describe_meal)) { describing = true }
                    ActionTile(Icons.Rounded.QrCodeScanner, stringResource(R.string.scan_barcode)) { scan() }
                    ActionTile(Icons.Rounded.DocumentScanner, stringResource(R.string.photo_of_label)) { labelInput.takePhoto() }
                    ActionTile(Icons.Rounded.Bolt, stringResource(R.string.quick_add)) { quickAdd = true }
                    ActionTile(Icons.Rounded.ContentCopy, stringResource(R.string.copy_yesterday)) {
                        scope.launch {
                            val n = c.nutrition.copyMeal(java.time.LocalDate.parse(theDay).minusDays(1).toString(), meal, theDay)
                            message = if (n > 0) ctx.getString(R.string.copied_n, n) else ctx.getString(R.string.nothing_to_copy)
                        }
                    }
                }
            }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = rm.accent) }
            message?.let { m -> item { Text(m, style = MaterialTheme.typography.bodyMedium, color = rm.accentBright) } }
            if (query.trim().length >= 2) {
                if (hits.isEmpty()) item { Text(stringResource(R.string.no_food_found), style = MaterialTheme.typography.bodyMedium, color = rm.textTertiary) }
                items(hits, key = { it.food.id }) { h -> FoodRow(h.food, h.origin) { picked = h.food } }
            } else {
                if (recent.isNotEmpty()) item { Overline(stringResource(R.string.recent_and_usual)) }
                items(recent, key = { "r" + it.id }) { e ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { scope.launch { c.nutrition.repeat(e, meal, theDay); nav.popBackStack() } }.background(rm.surfaceRaised).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(amountLabel(e), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                        }
                        Text("${(c.food.nutrientsOf(e).kcal ?: 0.0).roundToInt()} kcal", style = MaterialTheme.typography.labelLarge, color = rm.textSecondary)
                        Icon(Icons.Rounded.Add, stringResource(R.string.add), tint = rm.accent, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
    picked?.let { f -> PortionSheet(f, meal, onDismiss = { picked = null }, onLogged = { picked = null; nav.popBackStack() }, day = theDay) }
    review?.let { (r, photo) -> MealReviewSheet(r, meal, theDay, photo, onDismiss = { review = null }, onLogged = { review = null; nav.popBackStack() }) }
    if (describing) DescribeSheet(onDismiss = { describing = false }) { text, out -> describing = false; busy = true; message = null
        scope.launch {
            // Eating out: restaurant portions and hidden fats are larger than home cooking, so the review starts with them included.
            val r = c.meals.fromText(if (out) "Restaurant or takeaway portion: $text" else text)
            handle(if (out && r is app.myoza.phone.nutrition.MealRecognition.Result.Ok) r.copy(hiddenFatsLikely = true) else r, photo = false)
        }
    }
    if (quickAdd) QuickAddSheet(meal, theDay, onDismiss = { quickAdd = false }, onDone = { quickAdd = false; nav.popBackStack() })
    labelDraft?.let { d -> LabelFoodSheet(d, onRetake = { labelInput.takePhoto() }, onDismiss = { labelDraft = null }, onSaved = { food -> labelDraft = null; picked = food }) }
}

@Composable
private fun ActionTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.width(96.dp).clip(RoundedCornerShape(18.dp)).background(rm.surfaceRaised).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = rm.accent)
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = rm.textPrimary, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun FoodRow(f: Food, origin: String, onClick: () -> Unit) {
    val lang = LocalContainer.current.nutrition.lang()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(rm.surfaceRaised).clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(f.displayName(lang), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(f.brand, f.defaultServing?.let { "${it.label} = ${it.grams.roundToInt()} g" }, sourceLabel(f, origin)).joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${(f.per100.kcal ?: 0.0).roundToInt()} kcal", style = MaterialTheme.typography.labelLarge, color = rm.textPrimary)
            Text(if (f.perMl) "/100 ml" else "/100 g", style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
        }
    }
}

@Composable
private fun sourceLabel(f: Food, origin: String): String? = when {
    origin == "MINE" -> stringResource(R.string.src_mine)
    f.source == FoodSource.OFF -> "Open Food Facts"
    f.source == FoodSource.LABEL_OCR || f.source == FoodSource.USER -> stringResource(R.string.src_mine)
    f.quality == DataQuality.ANALYSED -> stringResource(R.string.src_verified)
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortionSheet(food: Food, meal: Meal, day: String, onDismiss: () -> Unit, onLogged: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = c.nutrition.lang()
    val units = remember(food) { buildList { add("g"); if (food.perMl || food.densityGPerMl != null) add("ml"); food.servings.forEach { add(it.label) }; if (food.servings.isNotEmpty()) add("serving") }.distinct() }
    var unit by remember(food) { mutableStateOf(food.defaultServing?.label ?: "g") }
    var amount by remember(food) { mutableStateOf(if (food.defaultServing != null) "1" else "100") }
    var m by remember { mutableStateOf(meal) }
    val a = amount.replace(',', '.').toDoubleOrNull()
    val preview = a?.let { NutritionEngine.forAmount(food, it, unit) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(food.displayName(lang), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
            food.brand?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(amount, { amount = it.take(7) }, singleLine = true, modifier = Modifier.width(110.dp), label = { Text(stringResource(R.string.amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    units.forEach { u -> SelectPill(u, unit == u, { unit = u; if (u == "g" || u == "ml") amount = "100" else if (amount.toDoubleOrNull()?.let { it > 20 } == true) amount = "1" }) }
                }
            }
            preview?.let { (n, g) ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Stat("${(n.kcal ?: 0.0).roundToInt()}", "kcal"); Stat(fmtG(n.protein), stringResource(R.string.protein)); Stat(fmtG(n.carbs), stringResource(R.string.carbs)); Stat(fmtG(n.fat), stringResource(R.string.fat))
                }
                Text("= ${g.grams.roundToInt()} g" + if (g.estimated) " · ${stringResource(R.string.estimated_conversion)}" else "", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            } ?: Text(stringResource(R.string.unit_unknown), style = MaterialTheme.typography.bodySmall, color = rm.warning)
            if (food.allergens.isNotEmpty()) Text(stringResource(R.string.contains_x, food.allergens.joinToString(", ")), style = MaterialTheme.typography.bodySmall, color = rm.warning)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Meal.entries.forEach { x -> SelectPill(mealLabel(x), m == x, { m = x }) } }
            PrimaryButton(stringResource(R.string.add_to_x, mealLabel(m)), {
                scope.launch { if (a != null && c.nutrition.logFood(food, a, unit, m, day) != null) onLogged() }
            }, Modifier.fillMaxWidth(), enabled = preview != null)
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column { Text(value, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary); Text(label, style = MaterialTheme.typography.labelSmall, color = rm.textTertiary) }
}

private fun fmtG(v: Double?) = v?.let { if (it < 10) "%.1f".format(it) else it.roundToInt().toString() } ?: "–"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddSheet(meal: Meal, day: String, onDismiss: () -> Unit, onDone: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.quick_add), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
            OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.what_was_it)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(kcal, { kcal = it.take(5) }, label = { Text("kcal") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(protein, { protein = it.take(4) }, label = { Text(stringResource(R.string.protein_g)) }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            PrimaryButton(stringResource(R.string.add), {
                scope.launch { kcal.toDoubleOrNull()?.let { c.nutrition.logQuick(name.ifBlank { "Quick add" }, it, protein.replace(',', '.').toDoubleOrNull(), null, null, meal, day); onDone() } }
            }, Modifier.fillMaxWidth(), enabled = kcal.toDoubleOrNull() != null)
        }
    }
}

data class LabelDraft(val barcode: String?, val result: LabelParser.Result?)

/** Reads a nutrition label photo on-device (ML Kit text recognition, Latin script) and parses it. */
private suspend fun readLabel(ctx: android.content.Context, uri: Uri): LabelParser.Result? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val img = com.google.mlkit.vision.common.InputImage.fromFilePath(ctx, uri)
        val rec = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        val text = rec.process(img).await().text
        LabelParser.parse(text)
    }.getOrNull()
}

/**
 * A product that is not in any database: the user confirms/corrects the label values and names it. It is saved to
 * their own foods immediately (and, unless kept private, sent to the review queue with its barcode).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabelFoodSheet(d: LabelDraft, onRetake: () -> Unit, onDismiss: () -> Unit, onSaved: (Food) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val r = d.result
    val sg = r?.servingGrams
    val per = if (r?.perServing == true && sg != null) 100.0 / sg else 1.0
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    val fields = listOf(N.KCAL to "kcal", N.PROTEIN to "protein", N.CARBS to "carbs", N.SUGAR to "sugar", N.FAT to "fat", N.SAT_FAT to "satFat", N.FIBER to "fiber", N.SALT to "salt")
    val values = remember(r) { mutableStateMapOf<String, String>().apply { fields.forEach { (k, _) -> r?.per100?.get(k)?.let { put(k, fmtG(it * per).replace(",", ".")) } } } }
    var serving by remember(r) { mutableStateOf(r?.servingGrams?.roundToInt()?.toString() ?: "") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        LazyColumn(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.new_product), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary) }
            item {
                Text(if (r == null) stringResource(R.string.label_take_photo_hint) else stringResource(R.string.label_check_values), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                d.barcode?.let { Text(stringResource(R.string.barcode_x, it), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
                SecondaryButton(stringResource(R.string.photo_of_label), onRetake, Modifier.padding(top = 6.dp), icon = Icons.Rounded.DocumentScanner, height = 44.dp)
            }
            item { OutlinedTextField(name, { name = it.take(80) }, label = { Text(stringResource(R.string.product_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(brand, { brand = it.take(60) }, label = { Text(stringResource(R.string.brand)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { Overline(stringResource(R.string.per_100g)) }
            items(fields.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (k, _) ->
                        OutlinedTextField(values[k] ?: "", { values[k] = it.take(6) }, label = { Text(if (k == N.KCAL) "kcal" else nutrientLabel(k)) }, singleLine = true,
                            modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                }
            }
            item { OutlinedTextField(serving, { serving = it.take(5) }, label = { Text(stringResource(R.string.serving_size_g)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
            item {
                val kcalOk = values[N.KCAL]?.replace(',', '.')?.toDoubleOrNull() != null
                PrimaryButton(stringResource(R.string.save_and_log), {
                    scope.launch {
                        val n = Nutrients(fields.mapNotNull { (k, _) -> values[k]?.replace(',', '.')?.toDoubleOrNull()?.let { k to it } }.toMap()).completed()
                        val id = d.barcode?.let { "user:$it" } ?: app.myoza.domain.content.Forks.newId(ContentKind.FOOD)
                        val food = Food(id = id, name = name.ifBlank { brand.ifBlank { "Product" } }, brand = brand.ifBlank { null }, barcode = d.barcode, per100 = n,
                            servings = serving.toDoubleOrNull()?.let { listOf(Serving("serving", it, default = true)) } ?: emptyList(),
                            source = if (r != null) FoodSource.LABEL_OCR else FoodSource.USER, quality = DataQuality.USER)
                        c.food.cache(food, food.source.name)
                        c.library.save(id, ContentKind.FOOD, food.name, Payloads.encode(food), originKind = OriginKind.SCRATCH)
                        onSaved(food)
                    }
                }, Modifier.fillMaxWidth(), enabled = kcalOk && (name.isNotBlank() || brand.isNotBlank()))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DescribeSheet(onDismiss: () -> Unit, onSubmit: (String, Boolean) -> Unit) {
    val c = LocalContainer.current
    var text by remember { mutableStateOf("") }
    val st by c.settings.settings.collectAsState(initial = null)
    val outAvailable = st?.foodModules?.contains(app.myoza.phone.nutrition.FoodModules.EATING_OUT) == true
    var out by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.describe_meal), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
            OutlinedTextField(text, { text = it.take(400) }, placeholder = { Text(stringResource(R.string.describe_meal_hint)) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Text(stringResource(R.string.describe_meal_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            if (outAvailable) {
                SettingRow(stringResource(R.string.eating_out_toggle), stringResource(R.string.eating_out_tip), trailing = { RmSwitch(out) { out = it } })
            }
            PrimaryButton(stringResource(R.string.continue_label), { onSubmit(text.trim(), out) }, Modifier.fillMaxWidth(), enabled = text.trim().length > 2)
        }
    }
}
