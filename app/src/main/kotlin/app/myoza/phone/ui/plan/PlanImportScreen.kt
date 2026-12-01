package app.myoza.phone.ui.plan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myoza.phone.R
import app.myoza.phone.ai.PlanReview
import app.myoza.phone.ai.WireProgramme
import app.myoza.phone.photos.Images
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Import a plan from the gym ("scheda"): photos, PDF/text file or pasted text → AI transcription,
 * honest critique for this athlete, an improved version with every change explained, a choice between
 * the two, and a chat to ask questions or adjust either plan. Works offline by queueing the analysis.
 */
@Composable
fun PlanImportScreen(onDone: () -> Unit, onSkip: (() -> Unit)? = null) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var imp by remember { mutableStateOf<PlanReview.Import?>(null) }
    var aiOk by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        aiOk = c.ai.available()
        imp = PlanReview.latest(c)?.takeIf { it.status != "APPLIED" || onSkip == null } ?: PlanReview.newImport()
    }
    // Follow background progress (queued analysis finishing, chat updates).
    LaunchedEffect(imp?.id, imp?.status) {
        while (imp?.status in setOf("QUEUED", "WORKING")) { delay(2000); imp = imp?.let { PlanReview.get(c, it.id) } ?: imp }
    }
    val cur = imp ?: return
    fun update(i: PlanReview.Import) { imp = i; c.scope.launch { PlanReview.save(c, i) } }

    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.import_gym_plan), onBack = onDone) }) { pad ->
        Box(Modifier.padding(pad)) {
            when (cur.status) {
                "NEW", "FAILED" -> InputStep(cur, aiOk, onChange = ::update, onAnalyse = {
                    scope.launch { imp = cur.copy(status = "WORKING"); imp = c.scope.async { PlanReview.analyse(c, cur) }.await() }
                }, onSkip = onSkip)
                "QUEUED" -> Waiting(stringResource(R.string.plan_queued), onCancel = { update(PlanReview.newImport()) })
                "WORKING" -> Waiting(stringResource(R.string.plan_working), onCancel = null)
                else -> ResultStep(cur, onReload = { scope.launch { imp = PlanReview.get(c, cur.id) } }, onDone = onDone, onStartOver = { update(PlanReview.newImport()) })
            }
        }
    }
}

@Composable
private fun InputStep(imp: PlanReview.Import, aiOk: Boolean, onChange: (PlanReview.Import) -> Unit, onAnalyse: () -> Unit, onSkip: (() -> Unit)?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun addBitmaps(bmps: List<Bitmap>) {
        val start = imp.images.size
        val names = bmps.mapIndexed { i, b -> "plans/${imp.id}_${start + i + 1}.jpg".also { Images.save(b, File(ctx.filesDir, it), 88) } }
        onChange(imp.copy(images = (imp.images + names).take(8)))
    }
    val photos = app.myoza.phone.photos.rememberPhotoInput(maxPick = 8) { uris ->
        busy = true
        scope.launch { addBitmaps(withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { Images.load(ctx, it, 2000) }.getOrNull() } }); busy = false }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val type = ctx.contentResolver.getType(uri).orEmpty()
            withContext(Dispatchers.IO) {
                when {
                    type == "application/pdf" -> renderPdf(ctx, uri)
                    type.startsWith("image/") -> listOfNotNull(runCatching { Images.load(ctx, uri, 2000) }.getOrNull())
                    else -> { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().take(60_000).toByteArray().decodeToString() }?.let { t -> withContext(Dispatchers.Main) { onChange(imp.copy(text = (imp.text + "\n" + t).trim())) } }; emptyList() }
                }
            }.let { if (it.isNotEmpty()) addBitmaps(it) }
            busy = false
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.plan_import_title), style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
            Text(stringResource(R.string.plan_import_body), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.take_photo), { photos.takePhoto() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoCamera, height = 44.dp)
                SecondaryButton(stringResource(R.string.choose_photos), { photos.pickPhotos() }, Modifier.weight(1f), icon = Icons.Rounded.PhotoLibrary, height = 44.dp)
            }
            SecondaryButton(stringResource(R.string.choose_file), { files.launch(arrayOf("application/pdf", "image/*", "text/*")) }, Modifier.fillMaxWidth().padding(top = 8.dp), icon = Icons.Rounded.Description, height = 44.dp)
        }
        if (imp.images.isNotEmpty()) item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                imp.images.forEach { path ->
                    val b = remember(path) { runCatching { BitmapFactory.decodeFile(File(ctx.filesDir, path).path, BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull() }
                    Box(Modifier.size(90.dp, 120.dp).clip(RoundedCornerShape(12.dp)).background(rm.surface)) { b?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
                }
            }
        }
        item {
            OutlinedTextField(imp.text, { onChange(imp.copy(text = it.take(12_000))) }, label = { Text(stringResource(R.string.paste_plan)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp), shape = RoundedCornerShape(14.dp))
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = rm.accent) }
        imp.error?.let { item { Text(stringResource(R.string.plan_failed_x, it), color = rm.warning, style = MaterialTheme.typography.bodySmall) } }
        item {
            if (!aiOk) Text(stringResource(R.string.plan_needs_ai), style = MaterialTheme.typography.bodySmall, color = rm.warning)
            PrimaryButton(stringResource(R.string.analyse_plan), onAnalyse, Modifier.fillMaxWidth(), icon = Icons.Rounded.AutoAwesome, enabled = aiOk && (imp.images.isNotEmpty() || imp.text.isNotBlank()))
            Text(stringResource(R.string.plan_offline_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
            onSkip?.let { TextButton(onClick = it, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.skip_for_now), color = rm.accent) } }
        }
    }
}

private fun renderPdf(ctx: android.content.Context, uri: Uri): List<Bitmap> {
    val tmp = File(ctx.cacheDir, "plan-import.pdf")
    ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } ?: return emptyList()
    return ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { r ->
            (0 until minOf(r.pageCount, 6)).map { i ->
                r.openPage(i).use { p ->
                    val scale = 1600f / maxOf(p.width, p.height)
                    Bitmap.createBitmap((p.width * scale).toInt(), (p.height * scale).toInt(), Bitmap.Config.ARGB_8888).also { b ->
                        b.eraseColor(android.graphics.Color.WHITE); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    }.also { tmp.delete() }
}

@Composable
private fun Waiting(text: String, onCancel: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = rm.accent)
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
        onCancel?.let { TextButton(onClick = it, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.cancel), color = rm.accent) } }
    }
}

@Composable
private fun ResultStep(imp: PlanReview.Import, onReload: () -> Unit, onDone: () -> Unit, onStartOver: () -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = imp.result ?: return
    val optimal = r.verdict == "OPTIMAL" || r.suggested == null
    var showSuggested by remember(imp.id) { mutableStateOf(!optimal) }
    var applying by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val messages by c.reports.thread(imp.thread).collectAsState(initial = emptyList())
    var input by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    val lang = app.myoza.phone.i18n.ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            RmCard(highlight = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (optimal) Icons.Rounded.Verified else Icons.Rounded.AutoFixHigh, null, tint = if (optimal) rm.success else rm.accent); Spacer(Modifier.width(10.dp))
                    Overline(stringResource(if (optimal) R.string.plan_optimal else R.string.plan_improve), color = if (optimal) rm.success else rm.accent)
                }
                Text(r.headline, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.padding(top = 6.dp))
                MarkdownText(r.assessment, Modifier.padding(top = 8.dp))
            }
        }
        if (r.strengths.isNotEmpty() || r.issues.isNotEmpty()) item {
            RmCard {
                if (r.strengths.isNotEmpty()) { Overline(stringResource(R.string.plan_strengths), color = rm.success); r.strengths.forEach { Text("✓ $it", style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.padding(top = 4.dp)) } }
                if (r.issues.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Overline(stringResource(R.string.plan_issues), color = rm.warning); r.issues.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.padding(top = 4.dp)) } }
            }
        }
        if (!optimal && r.changes.isNotEmpty()) item {
            RmCard {
                Overline(stringResource(R.string.plan_changes))
                r.changes.forEach { ch ->
                    Text(ch.what, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, modifier = Modifier.padding(top = 8.dp))
                    Text(ch.why, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
            }
        }
        item {
            if (!optimal) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectPill(stringResource(R.string.plan_suggested), showSuggested, { showSuggested = true })
                SelectPill(stringResource(R.string.plan_original), !showSuggested, { showSuggested = false })
            }
        }
        item { PlanPreview(if (showSuggested && !optimal) r.suggested!! else r.original, lang) }
        if (r.unmatched.isNotEmpty()) item { Text(stringResource(R.string.plan_unmatched_x, r.unmatched.joinToString(", ")), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
        item {
            if (imp.status == "APPLIED") Text(stringResource(R.string.plan_applied_x, stringResource(if (imp.appliedVersion == "SUGGESTED") R.string.plan_suggested else R.string.plan_original)), color = rm.success, style = MaterialTheme.typography.titleSmall)
            fun apply(suggested: Boolean) {
                applying = true; msg = null
                scope.launch {
                    val res = c.scope.async { PlanReview.apply(c, imp, suggested) }.await()
                    applying = false
                    res.onSuccess { onReload(); onDone() }.onFailure { msg = it.message }
                }
            }
            if (optimal) PrimaryButton(stringResource(R.string.use_this_plan), { apply(false) }, Modifier.fillMaxWidth(), enabled = !applying)
            else {
                PrimaryButton(stringResource(R.string.use_suggested), { apply(true) }, Modifier.fillMaxWidth(), enabled = !applying, icon = Icons.Rounded.AutoAwesome)
                SecondaryButton(stringResource(R.string.keep_original), { apply(false) }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !applying)
            }
            msg?.let { Text(it, color = rm.warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        }
        item { SectionHeader(stringResource(R.string.plan_questions)) }
        items(messages, key = { it.id }) { m ->
            val mine = m.role == "user"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                Box(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp)).background(if (mine) rm.accent else rm.surfaceRaised).padding(12.dp)) {
                    if (mine) Text(m.content, color = rm.onAccent, style = MaterialTheme.typography.bodyMedium) else MarkdownText(m.content)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, placeholder = { Text(stringResource(R.string.ask_about_plan)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp), maxLines = 4)
                Spacer(Modifier.width(8.dp))
                RoundIconButton(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), background = rm.accent, tint = rm.onAccent) {
                    val q = input.trim(); if (q.isEmpty() || asking) return@RoundIconButton
                    input = ""; asking = true
                    scope.launch { msg = c.scope.async { PlanReview.chat(c, imp.id, q) }.await(); asking = false; onReload() }
                }
            }
            if (asking) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = rm.accent)
            TextButton(onClick = onStartOver, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.import_another), color = rm.textSecondary) }
        }
    }
}

@Composable
private fun PlanPreview(p: WireProgramme, lang: String) {
    val c = LocalContainer.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(p.name, style = MaterialTheme.typography.titleMedium, color = rm.accent)
        Text(p.schedule.sortedBy { it.day }.joinToString(" · ") { "${app.myoza.phone.ai.CoachContext.dayName(it.day)} ${it.workoutId}" }, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
        p.workouts.forEach { w ->
            RmCard(padding = 12.dp) {
                Text("${w.id} · ${w.name}", style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                w.exercises.forEach { e ->
                    Text("• ${c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId}  ${e.sets}×${if (e.repMin == e.repMax) "${e.repMin}" else "${e.repMin}–${e.repMax}"} · ${e.restSec}s",
                        style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 2.dp))
                }
                w.cardioMinutes?.takeIf { it > 0 }?.let { Text("+ $it min cardio", style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
            }
        }
    }
}
