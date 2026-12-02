package app.myoza.phone.ui.library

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.data.db.LibraryItemEntity
import app.myoza.domain.content.ContentKind
import app.myoza.phone.R
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch

/** The user's own things: everything they created, made their own, or imported, for fitness and food. */
@Composable
fun MyLibraryScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val all by c.library.observeAll().collectAsState(initial = emptyList())
    var kind by remember { mutableStateOf<ContentKind?>(null) }
    val list = all.filter { kind == null || it.kind == kind!!.name }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.my_library), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectPill(stringResource(R.string.all), kind == null, { kind = null })
                    ContentKind.entries.filter { k -> all.any { it.kind == k.name } }.forEach { k -> SelectPill(kindLabel(k), kind == k, { kind = k }) }
                }
            }
            if (list.isEmpty()) item { EmptyState(stringResource(R.string.my_library_empty), stringResource(R.string.my_library_empty_body), icon = Icons.Rounded.Bookmarks) }
            items(list, key = { it.id }) { item -> LibraryRow(item, onOpen = { open(nav, item) }, onToggleFav = { scope.launch { c.library.setFavourite(item.id, !item.favorite) } }) }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { nav.navigate(Routes.customExercise()) }, label = { Text(stringResource(R.string.create_exercise)) }, leadingIcon = { Icon(Icons.Rounded.FitnessCenter, null) })
                }
            }
        }
    }
}

private fun open(nav: NavHostController, item: LibraryItemEntity) {
    when (item.kind) {
        ContentKind.EXERCISE.name -> nav.navigate(Routes.exercise(item.id))
        ContentKind.RECIPE.name -> nav.navigate(Routes.recipe(item.id))
        else -> nav.navigate(Routes.libraryItem(item.id))
    }
}

@Composable
private fun LibraryRow(item: LibraryItemEntity, onOpen: () -> Unit, onToggleFav: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rm.surfaceRaised).clickable(onClick = onOpen).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(kindIcon(item.kind), null, tint = rm.accent)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val kind = ContentKind.entries.firstOrNull { it.name == item.kind }
            Text(listOfNotNull(kind?.let { kindLabel(it) }, if (item.originId != null) stringResource(R.string.my_version) else null,
                if (item.keepPrivate) stringResource(R.string.private_label) else null).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
        }
        ContentKind.entries.firstOrNull { it.name == item.kind }?.let { k -> ShareAction(k, item.title) { item.payload } }
        IconButton(onClick = onToggleFav) { Icon(if (item.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.favourite), tint = if (item.favorite) rm.accent else rm.textTertiary) }
    }
}

private fun kindIcon(k: String) = when (k) {
    "EXERCISE" -> Icons.Rounded.FitnessCenter; "WORKOUT" -> Icons.Rounded.ListAlt; "PROGRAMME" -> Icons.Rounded.CalendarMonth
    "FOOD" -> Icons.Rounded.Egg; "RECIPE" -> Icons.Rounded.MenuBook; "MEAL" -> Icons.Rounded.Restaurant; "MEAL_PLAN" -> Icons.Rounded.EventNote
    "SUPPLEMENT" -> Icons.Rounded.Medication; else -> Icons.Rounded.Medication
}

@Composable
fun kindLabel(k: ContentKind): String = stringResource(when (k) {
    ContentKind.EXERCISE -> R.string.kind_exercises; ContentKind.WORKOUT -> R.string.kind_workouts; ContentKind.PROGRAMME -> R.string.kind_programmes
    ContentKind.FOOD -> R.string.kind_foods; ContentKind.RECIPE -> R.string.kind_recipes; ContentKind.MEAL -> R.string.kind_meals
    ContentKind.MEAL_PLAN -> R.string.kind_meal_plans; ContentKind.SUPPLEMENT -> R.string.kind_supplements; ContentKind.MEDICATION -> R.string.kind_medications
})
