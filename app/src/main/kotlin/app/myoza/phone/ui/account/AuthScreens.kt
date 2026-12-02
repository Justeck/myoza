package app.myoza.phone.ui.account

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.myoza.phone.R
import app.myoza.phone.account.Accounts
import app.myoza.phone.account.Cloud
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.UUID

/** First screen when nobody is signed in on this phone. */
@Composable
fun AuthFlow() {
    var mode by remember { mutableStateOf("welcome") }
    Box(Modifier.fillMaxSize().background(rm.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        AnimatedContent(mode, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "auth") { m ->
            when (m) {
                "welcome" -> Welcome(onCreate = { mode = "signup" }, onSignIn = { mode = "signin" })
                "signup" -> AuthForm(signUp = true, onSwitch = { mode = "signin" }, onBack = { mode = "welcome" })
                else -> AuthForm(signUp = false, onSwitch = { mode = "signup" }, onBack = { mode = "welcome" })
            }
        }
    }
}

@Composable
private fun Welcome(onCreate: () -> Unit, onSignIn: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(260.dp).background(Brush.verticalGradient(listOf(rm.accent.copy(alpha = 0.28f), rm.background))), contentAlignment = Alignment.BottomStart) {
            Column(Modifier.padding(28.dp)) {
                Image(painterResource(R.drawable.ic_myoza_mark), null, Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text("Myoza", style = MaterialTheme.typography.displayMedium, color = rm.textPrimary)
                Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleMedium, color = rm.textSecondary)
            }
        }
        Column(Modifier.padding(horizontal = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Feature(Icons.Rounded.AutoAwesome, stringResource(R.string.auth_feat_coach))
            Feature(Icons.Rounded.Watch, stringResource(R.string.auth_feat_watch))
            Feature(Icons.Rounded.CloudOff, stringResource(R.string.auth_feat_offline))
            Feature(Icons.Rounded.Lock, stringResource(R.string.auth_feat_private))
            Spacer(Modifier.height(10.dp))
            PrimaryButton(stringResource(R.string.create_account), onCreate, Modifier.fillMaxWidth())
            SecondaryButton(stringResource(R.string.have_account), onSignIn, Modifier.fillMaxWidth())
            if (Cloud.googleAvailable) GoogleButton()
            if (!Cloud.configured) Text(stringResource(R.string.auth_local_mode_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** "Continue with Google": one tap for new and existing accounts (Credential Manager → Firebase). */
@Composable
private fun GoogleButton() {
    val c = LocalContainer.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    SecondaryButton(stringResource(R.string.continue_with_google), {
        busy = true; error = null
        scope.launch {
            runCatching { Cloud.signInWithGoogle(ctx as Activity) }
                .onSuccess { (a, isNew) -> c.accounts.activate(a, isNewAccount = isNew); Accounts.restartApp(ctx as Activity) }
                .onFailure { e -> busy = false; if ((e as? Cloud.AuthError)?.kind != Cloud.AuthError.Kind.CANCELLED) error = ctx.getString(R.string.google_sign_in_failed) }
        }
    }, Modifier.fillMaxWidth(), enabled = !busy)
    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.warning) }
    Text(stringResource(R.string.sharing_disclosure), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
}

@Composable
private fun Feature(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(rm.surfaceRaised, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = rm.accent, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
    }
}

@Composable
private fun AuthForm(signUp: Boolean, onSwitch: () -> Unit, onBack: () -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val local = !Cloud.configured

    fun message(e: Throwable): String = when ((e as? Cloud.AuthError)?.kind) {
        Cloud.AuthError.Kind.OFFLINE -> ctx.getString(R.string.auth_err_offline)
        Cloud.AuthError.Kind.BAD_CREDENTIALS -> ctx.getString(R.string.auth_err_credentials)
        Cloud.AuthError.Kind.EMAIL_IN_USE -> ctx.getString(R.string.auth_err_in_use)
        Cloud.AuthError.Kind.WEAK_PASSWORD -> ctx.getString(R.string.auth_err_weak)
        Cloud.AuthError.Kind.INVALID_EMAIL -> ctx.getString(R.string.auth_err_email)
        else -> ctx.getString(R.string.auth_err_other, e.message ?: "")
    }

    fun submit() {
        error = null; info = null
        if (signUp && name.isBlank()) { error = ctx.getString(R.string.auth_err_name); return }
        if (!local && (email.isBlank() || password.length < 6)) { error = ctx.getString(if (email.isBlank()) R.string.auth_err_email else R.string.auth_err_weak); return }
        busy = true
        scope.launch {
            runCatching {
                if (local) Accounts.Account("local-" + UUID.randomUUID().toString().take(12), "", name.trim(), cloud = false)
                else if (signUp) Cloud.signUp(ctx, name, email, password) else Cloud.signIn(ctx, email, password)
            }.onSuccess { a ->
                c.accounts.activate(a, isNewAccount = signUp)
                Accounts.restartApp(ctx as Activity)
            }.onFailure { error = message(it); busy = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = rm.textPrimary) }
        Text(stringResource(if (signUp) R.string.create_account else R.string.sign_in), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary)
        Text(stringResource(if (signUp) R.string.signup_sub else R.string.signin_sub), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
        Spacer(Modifier.height(4.dp))
        if (signUp) OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.your_name)) }, leadingIcon = { Icon(Icons.Rounded.Person, null) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
        if (!local) {
            OutlinedTextField(email, { email = it.trim() }, label = { Text(stringResource(R.string.email)) }, leadingIcon = { Icon(Icons.Rounded.Email, null) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.password)) }, leadingIcon = { Icon(Icons.Rounded.Key, null) }, singleLine = true,
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null) } },
                supportingText = { if (signUp) Text(stringResource(R.string.password_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
        } else Text(stringResource(R.string.auth_local_mode_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
        error?.let { Text(it, color = rm.danger, style = MaterialTheme.typography.bodyMedium) }
        info?.let { Text(it, color = rm.success, style = MaterialTheme.typography.bodyMedium) }
        PrimaryButton(if (busy) stringResource(R.string.please_wait) else stringResource(if (signUp) R.string.create_account else R.string.sign_in), { if (!busy) submit() }, Modifier.fillMaxWidth(), enabled = !busy)
        if (!signUp && !local) TextButton(onClick = {
            if (email.isBlank()) { error = ctx.getString(R.string.auth_err_email); return@TextButton }
            scope.launch { runCatching { Cloud.sendPasswordReset(ctx, email) }.onSuccess { info = ctx.getString(R.string.reset_sent) }.onFailure { error = message(it) } }
        }) { Text(stringResource(R.string.forgot_password), color = rm.accent) }
        if (!local) TextButton(onClick = onSwitch) { Text(stringResource(if (signUp) R.string.have_account else R.string.no_account), color = rm.accent) }
        if (!local) Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.WifiOff, null, tint = rm.textTertiary, modifier = Modifier.size(16.dp).padding(top = 2.dp)); Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.auth_once_online), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            Text(stringResource(R.string.sharing_disclosure), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** Shown once after signing in to an existing account on a new phone: brings the account's data down. */
@Composable
fun RestoreScreen(onDone: () -> Unit) {
    val c = LocalContainer.current
    var state by remember { mutableStateOf("working") }
    var attempt by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(attempt) {
        state = "working"
        state = runCatching { Cloud.sync(c) }.fold({ c.accounts.needsRestore = false; "done" }, { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e // screen left or recomposed: not a failure
            android.util.Log.w(Cloud.TAG, "Restore failed", e)
            detail = e.javaClass.simpleName + (e.message?.let { ": " + it.take(160) } ?: "")
            "failed"
        })
        if (state == "done") onDone()
    }
    Column(Modifier.fillMaxSize().background(rm.background).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (state == "working") {
            CircularProgressIndicator(color = rm.accent)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.restoring_account), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
        } else {
            Icon(Icons.Rounded.CloudOff, null, tint = rm.warning, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.restore_failed), style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(stringResource(R.string.try_again), { attempt++ }, Modifier.fillMaxWidth())
            SecondaryButton(stringResource(R.string.continue_offline), { c.accounts.needsRestore = false; onDone() }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}
