package app.myoza.phone.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.LibraryItemEntity
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Payloads
import app.myoza.phone.R
import app.myoza.phone.content.Sharing
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale

/** A personal workout, programme, meal, plan or supplement from My library: preview plus the one action that fits. */
@Composable
fun LibraryItemScreen(nav: NavHostController, id: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    var item by remember { mutableStateOf<LibraryItemEntity?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) { item = c.library.get(id) }
    val it = item ?: return
    val kind = ContentKind.entries.firstOrNull { k -> k.name == it.kind } ?: return
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(it.title, onBack = { nav.popBackStack() }, actions = { ShareAction(kind, it.title) { it.payload } }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                RmCard {
                    Overline(kindLabel(kind))
                    preview(Sharing.Shared(kind, it.title, it.payload, true), lang, c).forEach { line -> Text(line, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
                }
            }
            when (kind) {
                ContentKind.WORKOUT -> item {
                    PrimaryButton(stringResource(R.string.start_this_workout), {
                        scope.launch {
                            val sid = runCatching { c.today.startLibraryWorkout(Payloads.workout(it.payload)) }.getOrNull()
                            if (sid != null) { c.library.markUsed(it.id); nav.navigate(Routes.WORKOUT) } else note = c.appContext.getString(R.string.workout_needs_programme)
                        }
                    }, Modifier.fillMaxWidth())
                }
                ContentKind.MEAL -> item {
                    PrimaryButton(stringResource(R.string.log_now), {
                        scope.launch {
                            val sm = Payloads.meal(it.payload)
                            val meal = sm.mealType?.let { m -> runCatching { app.myoza.phone.nutrition.NutritionService.Meal.valueOf(m) }.getOrNull() } ?: c.nutrition.mealForNow()
                            c.nutrition.logSavedMeal(sm, meal); nav.navigate(Routes.FOOD)
                        }
                    }, Modifier.fillMaxWidth())
                }
                ContentKind.MEAL_PLAN -> item { PrimaryButton(stringResource(R.string.week_plan), { nav.navigate(Routes.MEAL_PLAN) }, Modifier.fillMaxWidth()) }
                ContentKind.PROGRAMME -> item {
                    PrimaryButton(stringResource(R.string.use_as_my_programme), {
                        scope.launch {
                            c.programmes.activate(Payloads.programme(it.payload), "LIBRARY", summary = it.title)
                                .onSuccess { nav.navigate(Routes.PROGRAMME) }
                                .onFailure { note = c.appContext.getString(R.string.shared_programme_invalid) }
                        }
                    }, Modifier.fillMaxWidth())
                }
                else -> {}
            }
            note?.let { n -> item { Text(n, style = MaterialTheme.typography.bodySmall, color = rm.warning) } }
            item {
                TextButton(onClick = { scope.launch { c.library.delete(it.id); nav.popBackStack() } }) { Text(stringResource(R.string.delete_from_library), color = rm.textTertiary) }
            }
        }
    }
}
