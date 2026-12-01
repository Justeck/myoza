package app.myoza.phone.ui.account

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.phone.R
import app.myoza.phone.account.Accounts
import app.myoza.phone.account.Cloud
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AccountScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val a = c.accounts.active ?: return
    val active by c.workout.active.collectAsState(initial = null)
    var lastSync by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var linking by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { lastSync = Cloud.lastSync(c) }

    fun fmt(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT))

    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.account), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                RmCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountCircle, null, tint = rm.accent, modifier = Modifier.size(44.dp)); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.displayName.ifBlank { stringResource(R.string.account) }, style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                            Text(a.email.ifBlank { stringResource(R.string.local_account) }, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (a.cloud) Icons.Rounded.CloudDone else Icons.Rounded.PhoneAndroid, null, tint = if (a.cloud) rm.success else rm.textTertiary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                !a.cloud -> stringResource(R.string.local_account_body)
                                lastSync != null -> stringResource(R.string.synced_at_x, fmt(lastSync!!))
                                else -> stringResource(R.string.not_synced_yet)
                            }, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary,
                        )
                    }
                    Text(stringResource(if (a.cloud) R.string.offline_promise else R.string.offline_promise_local), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (a.cloud && Cloud.configured && Cloud.currentUid(ctx) != a.uid) item {
                // The cloud session was lost (password changed, app data cleared…): sign in again to resume backups.
                RmCard(highlight = true) {
                    Text(stringResource(R.string.reauth_needed), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
                    PrimaryButton(stringResource(R.string.sign_in), { linking = true }, Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
            if (a.cloud) item {
                SecondaryButton(if (busy == "sync") stringResource(R.string.please_wait) else stringResource(R.string.sync_now), {
                    busy = "sync"; msg = null
                    scope.launch {
                        msg = runCatching { c.scope.async { Cloud.sync(c) }.await() }.fold({ ctx.getString(R.string.sync_done) }, { ctx.getString(R.string.sync_failed_x, it.message ?: "") })
                        busy = null
                    }
                }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Sync, enabled = busy == null)
            }
            if (!a.cloud && Cloud.configured) item {
                PrimaryButton(stringResource(R.string.move_to_cloud), { linking = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.CloudUpload)
                Text(stringResource(R.string.move_to_cloud_body), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            msg?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) } }
            if (a.cloud) item {
                SecondaryButton(stringResource(R.string.sign_out_switch), { if (active != null) msg = ctx.getString(R.string.finish_workout_first) else confirm = "signout" }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.Logout)
            }
            item {
                TextButton(onClick = { if (active != null) msg = ctx.getString(R.string.finish_workout_first) else confirm = "delete" }) {
                    Text(stringResource(if (a.cloud) R.string.delete_account else R.string.delete_local_account), color = rm.danger)
                }
            }
        }
    }

    when (confirm) {
        "signout" -> AlertDialog(onDismissRequest = { confirm = null }, containerColor = rm.surfaceRaised,
            title = { Text(stringResource(R.string.sign_out_q)) }, text = { Text(stringResource(R.string.sign_out_body)) },
            confirmButton = { TextButton(onClick = {
                confirm = null; busy = "signout"
                scope.launch {
                    // Try to back up first; if offline, unsynced changes stay in this account's local file and upload next sign-in here.
                    val synced = c.scope.async { withTimeoutOrNull(20_000) { runCatching { Cloud.sync(c) }.isSuccess } ?: false }.await()
                    if (!synced) msg = ctx.getString(R.string.signed_out_unsynced)
                    Cloud.signOut(ctx); c.accounts.signOutLocally()
                    Accounts.restartApp(ctx as Activity)
                }
            }) { Text(stringResource(R.string.sign_out), color = rm.accent) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } })
        "delete" -> AlertDialog(onDismissRequest = { confirm = null }, containerColor = rm.surfaceRaised,
            title = { Text(stringResource(if (a.cloud) R.string.delete_account else R.string.delete_local_account)) },
            text = { Text(stringResource(if (a.cloud) R.string.delete_account_body else R.string.delete_local_body)) },
            confirmButton = { TextButton(onClick = {
                confirm = null; busy = "delete"
                scope.launch {
                    val ok = if (a.cloud) runCatching { c.scope.async { Cloud.deleteAccount(ctx) }.await() }.onFailure { msg = ctx.getString(R.string.delete_needs_recent_login) }.isSuccess else true
                    if (ok) {
                        Cloud.signOut(ctx); c.accounts.signOutLocally(); c.accounts.deleteLocalData(a.uid)
                        Accounts.restartApp(ctx as Activity)
                    } else busy = null
                }
            }) { Text(stringResource(R.string.delete_permanently), color = rm.danger) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } })
    }
    if (linking) LinkCloudDialog(onDismiss = { linking = false }, reauthEmail = a.email.takeIf { a.cloud })
}

/** Local account → cloud account: creates (or signs in to) a cloud login and carries all local data over. */
@Composable
private fun LinkCloudDialog(onDismiss: () -> Unit, reauthEmail: String? = null) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(reauthEmail.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var existing by remember { mutableStateOf(reauthEmail != null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = rm.surfaceRaised, title = { Text(stringResource(R.string.move_to_cloud)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row { SelectPill(stringResource(R.string.create_account), !existing, { existing = false }); Spacer(Modifier.width(8.dp)); SelectPill(stringResource(R.string.sign_in), existing, { existing = true }) }
                OutlinedTextField(email, { email = it.trim() }, label = { Text(stringResource(R.string.email)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), shape = RoundedCornerShape(14.dp))
                OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.password)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(14.dp))
                error?.let { Text(it, color = rm.danger, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            busy = true; error = null
            scope.launch {
                runCatching {
                    if (reauthEmail != null) {
                        val acct = Cloud.signIn(ctx, email, password)
                        require(acct.uid == c.accounts.active?.uid) { ctx.getString(R.string.reauth_wrong_account) }
                        onDismiss(); return@launch
                    }
                    val name = c.accounts.active?.displayName.orEmpty()
                    val acct = if (existing) Cloud.signIn(ctx, email, password) else Cloud.signUp(ctx, name, email, password)
                    // Hand the local data to the new account: it is imported on the next start, then uploaded.
                    File(ctx.filesDir, Accounts.PENDING_IMPORT).writeText(c.scope.async { c.backup.export() }.await())
                    c.accounts.active?.uid?.let { File(ctx.filesDir, Accounts.PENDING_KEYS_FROM).writeText(it) }
                    c.accounts.activate(acct.copy(displayName = acct.displayName.ifBlank { name }), isNewAccount = false)
                    c.accounts.needsRestore = false
                    Accounts.restartApp(ctx as Activity)
                }.onFailure { error = it.message; busy = false }
            }
        }) { Text(stringResource(R.string.continue_label), color = rm.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
