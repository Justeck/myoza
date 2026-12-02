package app.myoza.phone.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Payloads
import app.myoza.phone.R
import app.myoza.phone.account.MyozaApi
import app.myoza.phone.content.Sharing
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** Opens a private share link: preview first, then the user decides to save a copy (or use a shared programme). */
@Composable
fun SharedItemScreen(nav: NavHostController, token: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var shared by remember { mutableStateOf<Sharing.Shared?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(token) {
        error = null
        runCatching { Sharing.open(token) }.onSuccess { shared = it }.onFailure { e ->
            error = when ((e as? MyozaApi.ApiException)?.code) { 404, 410 -> R.string.share_gone; 401 -> R.string.share_sign_in; null -> R.string.share_offline; else -> R.string.share_invalid }
        }
    }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.shared_with_you), onBack = { nav.popBackStack() }) }) { pad ->
        val s = shared
        if (s == null) {
            Box(Modifier.padding(pad).fillMaxSize()) {
                if (error != null) EmptyState(stringResource(error!!), "", icon = Icons.Rounded.LinkOff)
                else CircularProgressIndicator(Modifier.padding(32.dp))
            }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                RmCard {
                    Overline(kindLabel(s.kind))
                    Text(s.title, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    preview(s, lang, c).forEach { line -> Text(line, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
                }
            }
            item {
                PrimaryButton(stringResource(R.string.save_to_my_library), {
                    busy = true
                    scope.launch {
                        val id = Sharing.save(c, s)
                        busy = false
                        nav.popBackStack()
                        when (s.kind) {
                            ContentKind.RECIPE -> nav.navigate(Routes.recipe(id))
                            ContentKind.EXERCISE -> nav.navigate(Routes.exercise(id))
                            else -> nav.navigate(Routes.MY_LIBRARY)
                        }
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy)
            }
            if (s.kind == ContentKind.PROGRAMME) item {
                SecondaryButton(stringResource(R.string.use_as_my_programme), {
                    busy = true
                    scope.launch {
                        Sharing.save(c, s)
                        val p = Payloads.programme(s.payload)
                        c.programmes.activate(p, "SHARED", summary = s.title)
                            .onSuccess { nav.popBackStack(); nav.navigate(Routes.PROGRAMME) }
                            .onFailure { note = c.appContext.getString(R.string.shared_programme_invalid) }
                        busy = false
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy)
            }
            note?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.danger) } }
            item { Text(stringResource(R.string.shared_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
        }
    }
}

internal fun preview(s: Sharing.Shared, lang: String, c: app.myoza.phone.AppContainer): List<String> = runCatching {
    when (s.kind) {
        ContentKind.RECIPE -> Payloads.recipe(s.payload).let { r ->
            listOfNotNull(
                "${r.servings.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }} × · " + listOfNotNull(r.prepMin, r.cookMin).sum().takeIf { it > 0 }?.let { "$it min" }.orEmpty(),
                r.perServing?.let { n -> "${(n.kcal ?: 0.0).roundToInt()} kcal · ${(n.protein ?: 0.0).roundToInt()} g protein / serving" },
            ) + r.ingredients.take(12).map { "• " + it.text }
        }
        ContentKind.PROGRAMME -> Payloads.programme(s.payload).let { p ->
            listOf(p.schedule.entries.sortedBy { it.key }.joinToString(" · ") { "${app.myoza.phone.ai.CoachContext.dayName(it.key)} ${it.value}" }) +
                p.workouts.map { w -> "${w.name}: " + w.exercises.joinToString(", ") { c.texts.name(it.exerciseId, lang) } }
        }
        ContentKind.WORKOUT -> Payloads.workout(s.payload).exercises.map { "• ${c.texts.name(it.exerciseId, lang)} ${it.sets}×${it.repMin}-${it.repMax}" }
        ContentKind.EXERCISE -> Payloads.exercise(s.payload).let { e -> listOf(e.def.primary.joinToString { m -> m.name.lowercase().replace('_', ' ') }, e.text.cues.firstOrNull().orEmpty()) }
        ContentKind.SUPPLEMENT -> Payloads.supplement(s.payload).let { listOf("${it.dose} ${it.doseUnit} · ${it.schedule.lowercase().replace('_', ' ')}") }
        ContentKind.MEAL -> Payloads.meal(s.payload).items.map { "• ${it.name}" }
        ContentKind.MEAL_PLAN -> Payloads.mealPlan(s.payload).let { listOf("${it.days} days · ${it.meals.size} meals") }
        else -> emptyList()
    }
}.getOrDefault(emptyList()).filter { it.isNotBlank() }

/** Share icon: creates a private link for this template and opens the Android share sheet. */
@Composable
fun ShareAction(kind: ContentKind, title: String, payload: suspend () -> String?) {
    if (!Sharing.canShare(kind)) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    IconButton(enabled = !busy, onClick = {
        busy = true
        scope.launch {
            runCatching { Sharing.create(kind, title, payload() ?: error("empty")) }
                .onSuccess { ctx.startActivity(Sharing.sendIntent(ctx, title, it)) }
                .onFailure { android.widget.Toast.makeText(ctx, R.string.share_failed, android.widget.Toast.LENGTH_LONG).show() }
            busy = false
        }
    }) { Icon(androidx.compose.material.icons.Icons.Rounded.Share, stringResource(R.string.share), tint = rm.textSecondary) }
}
