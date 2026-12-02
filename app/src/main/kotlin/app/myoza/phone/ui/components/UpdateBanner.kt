package app.myoza.phone.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myoza.phone.R
import app.myoza.phone.compat.AppUpdate
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch

/** One calm line when an install (this phone, the watch) should be updated; nothing when all versions fit together. */
@Composable
fun UpdateBanner() {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val required by AppUpdate.required.collectAsState()
    var notice by remember { mutableStateOf<AppUpdate.Notice?>(null) }
    LaunchedEffect(required) {
        runCatching { AppUpdate.refresh(c) }
        // Sync and the watch ping update the inputs in the background; re-check while the screen is open.
        while (true) { notice = runCatching { AppUpdate.notice(c) }.getOrNull(); kotlinx.coroutines.delay(5_000) }
    }
    val n = notice ?: return
    val text = when (n.kind) {
        AppUpdate.Kind.APP_REQUIRED -> stringResource(R.string.update_required)
        AppUpdate.Kind.CLOUD_NEWER -> stringResource(R.string.update_cloud_newer, n.detail ?: "")
        AppUpdate.Kind.WATCH_OUTDATED -> stringResource(R.string.update_watch)
        AppUpdate.Kind.PHONE_OUTDATED_FOR_WATCH -> stringResource(R.string.update_phone_for_watch)
        AppUpdate.Kind.APP_AVAILABLE -> stringResource(R.string.update_available, n.detail ?: "")
    }
    val urgent = n.kind != AppUpdate.Kind.APP_AVAILABLE
    RmCard(highlight = urgent, padding = 14.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = if (urgent) rm.warning else rm.accent, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
            if (!urgent) TextButton(onClick = { scope.launch { AppUpdate.dismissAvailable(c); notice = null } }) { Text(stringResource(R.string.update_later), color = rm.textSecondary) }
            // The watch app is updated from the Play Store on the watch (or the phone's Play Store › manage devices).
            if (n.kind != AppUpdate.Kind.WATCH_OUTDATED) TextButton(onClick = { AppUpdate.openStore(ctx) }) { Text(stringResource(R.string.update_button), color = rm.accent) }
        }
    }
}
