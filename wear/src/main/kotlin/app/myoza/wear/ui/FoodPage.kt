package app.myoza.wear.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.*
import app.myoza.domain.MyozaWireJson
import app.myoza.sync.TodayPayload
import app.myoza.sync.WatchFoodAction
import app.myoza.sync.WearPaths
import app.myoza.wear.R
import app.myoza.wear.WearApp
import kotlinx.coroutines.launch

/**
 * Food on the wrist: today's calories/protein at a glance, water in one tap, the user's usual items and due
 * supplements. Everything else stays on the phone; the watch remains first of all a workout controller.
 */
@Composable
fun FoodPage(today: TodayPayload?) {
    val c = (androidx.compose.ui.platform.LocalContext.current.applicationContext as WearApp).container
    val scope = rememberCoroutineScope()
    val n = today?.nutrition
    var sent by remember { mutableStateOf<String?>(null) }
    fun send(a: WatchFoodAction, label: String) {
        scope.launch {
            val ok = c.sync.sendMessage(WearPaths.FOOD, MyozaWireJson.encodeToString(WatchFoodAction.serializer(), a).toByteArray(), WearPaths.CAP_PHONE) > 0
            sent = if (ok) label else null
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 30.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        item { Text(stringResource(R.string.food), style = MaterialTheme.typography.labelSmall, color = pal.accent) }
        if (n == null) {
            item { Text(stringResource(R.string.food_on_phone), style = MaterialTheme.typography.bodySmall, color = pal.textSecondary, textAlign = TextAlign.Center) }
            return@LazyColumn
        }
        if (n.showNumbers) item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${n.kcal} / ${n.kcalTarget}", style = MaterialTheme.typography.titleLarge, color = pal.textPrimary)
                Text("kcal · ${n.protein}/${n.proteinTarget} g " + stringResource(R.string.protein_short), style = MaterialTheme.typography.bodySmall, color = pal.textSecondary)
                LinearProgressIndicator(progress = { (n.kcal.toFloat() / n.kcalTarget.coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        item {
            Button(onClick = { send(WatchFoodAction("WATER", ml = 250), "+250 ml") }, modifier = Modifier.fillMaxWidth(),
                label = { Text("+250 ml " + stringResource(R.string.water)) }, secondaryLabel = { Text("${"%.1f".format(n.waterMl / 1000.0)} / ${"%.1f".format(n.waterTargetMl / 1000.0)} L") })
        }
        if (n.usual.isNotEmpty()) item { Text(stringResource(R.string.your_usual), style = MaterialTheme.typography.labelSmall, color = pal.textSecondary) }
        items(n.usual) { u ->
            FilledTonalButton(onClick = { send(WatchFoodAction("REPEAT", entryId = u.entryId), u.name) }, modifier = Modifier.fillMaxWidth(),
                label = { Text(u.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, secondaryLabel = if (n.showNumbers) ({ Text("${u.kcal} kcal") }) else null)
        }
        if (n.supplementsDue.isNotEmpty()) item { Text(stringResource(R.string.supplements), style = MaterialTheme.typography.labelSmall, color = pal.textSecondary) }
        items(n.supplementsDue) { s ->
            FilledTonalButton(onClick = { send(WatchFoodAction("SUPPLEMENT", entryId = s.entryId), s.name) }, modifier = Modifier.fillMaxWidth(),
                label = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, secondaryLabel = { Text(stringResource(R.string.mark_taken)) })
        }
        sent?.let { item { Text(stringResource(R.string.logged_x, it), style = MaterialTheme.typography.bodySmall, color = pal.accent, textAlign = TextAlign.Center) } }
    }
}

/** Rough duration when the phone sent no estimate: each set plus its rest, rounded up to 5 minutes. */
object SessionMinutes {
    fun fallback(p: app.myoza.domain.session.SessionPlan): Int {
        val sec = p.exercises.sumOf { e -> e.sets.size * (45 + e.restSec) }
        return ((sec / 60 + 4) / 5) * 5
    }
}
