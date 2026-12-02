package app.myoza.phone.ui.onboarding

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import app.myoza.data.db.MeasurementEntity
import app.myoza.data.settings.AiProvider
import app.myoza.data.settings.AiTier
import app.myoza.domain.ai.ModelRules
import app.myoza.domain.model.MetricKind
import app.myoza.domain.model.PrimaryGoal
import app.myoza.domain.model.Sex
import app.myoza.phone.R
import app.myoza.phone.ai.AiModels
import app.myoza.phone.ai.Net
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** Step 1 after sign-up: the basics every feature needs. */
@Composable
internal fun BasicsStep(d: OnboardingDraft, weight: String, onWeight: (String) -> Unit, onChange: (OnboardingDraft) -> Unit, onNext: () -> Unit) {
    val p = d.profile
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepHeader(1, stringResource(R.string.basics_title), stringResource(R.string.basics_sub))
            OutlinedTextField(p.displayName, { onChange(d.copy(profile = p.copy(displayName = it.take(40)))) }, label = { Text(stringResource(R.string.your_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Sex.MALE to R.string.sex_male, Sex.FEMALE to R.string.sex_female, Sex.UNSPECIFIED to R.string.sex_unspecified).forEach { (sx, r) -> SelectPill(stringResource(r), p.sex == sx, { onChange(d.copy(profile = p.copy(sex = sx))) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(stringResource(R.string.age), p.birthYear?.let { (LocalDate.now().year - it).toString() } ?: "", Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it in 12..100 }?.let { onChange(d.copy(profile = p.copy(birthYear = LocalDate.now().year - it))) } }
                NumberField(stringResource(R.string.height_cm), p.heightCm?.toInt()?.toString() ?: "", Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it in 120.0..230.0 }?.let { onChange(d.copy(profile = p.copy(heightCm = it))) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(stringResource(R.string.current_weight_kg), weight, Modifier.weight(1f), onWeight)
                NumberField(stringResource(R.string.target_weight_kg), p.targetWeightMinKg?.let { fmtKg(it + 1.5) } ?: "", Modifier.weight(1f)) { v -> v.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..250.0 }?.let { onChange(d.copy(profile = p.copy(targetWeightMinKg = it - 1.5, targetWeightMaxKg = it + 1.5))) } }
            }
            Text(stringResource(R.string.q_goal), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.padding(top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PrimaryGoal.AESTHETICS to R.string.goal_aesthetics, PrimaryGoal.STRENGTH to R.string.goal_strength, PrimaryGoal.GENERAL_FITNESS to R.string.goal_general, PrimaryGoal.FAT_LOSS to R.string.goal_fat_loss, PrimaryGoal.ENDURANCE to R.string.goal_endurance).forEach { (g, r) ->
                    SelectPill(stringResource(r), p.goal == g, { onChange(d.copy(profile = p.copy(goal = g))) })
                }
            }
        }
        PrimaryButton(stringResource(R.string.next), onNext, Modifier.fillMaxWidth().padding(16.dp), enabled = p.displayName.isNotBlank())
    }
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(text, { text = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5); onChange(text) }, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier, shape = RoundedCornerShape(14.dp))
}

@Composable
internal fun StepHeader(n: Int, title: String, sub: String) {
    Text(stringResource(R.string.step_x_of_y, n, 4), style = MaterialTheme.typography.labelLarge, color = rm.accent)
    Text(title, style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary)
    Text(sub, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
}

internal suspend fun saveBasics(c: app.myoza.phone.AppContainer, d: OnboardingDraft, weight: String) {
    c.profiles.set(c.profiles.current().let { cur -> d.profile.copy(constraints = cur.constraints.ifEmpty { d.profile.constraints }) })
    weight.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..300.0 }?.let { w ->
        c.body.record(listOf(MeasurementEntity(UUID.randomUUID().toString(), System.currentTimeMillis(), MetricKind.WEIGHT.name, w, null, null, "MANUAL", null, UUID.randomUUID().toString())))
    }
    if (d.profile.displayName.isNotBlank()) c.accounts.updateName(d.profile.displayName)
}

private data class ProviderInfo(val p: AiProvider, val name: String, val site: String, val keyUrl: String, val billingUrl: String, val steps: Int)

private val providers = listOf(
    ProviderInfo(AiProvider.OPENAI, "ChatGPT (OpenAI)", "platform.openai.com", "https://platform.openai.com/api-keys", "https://platform.openai.com/settings/organization/billing", R.string.guide_openai),
    ProviderInfo(AiProvider.ANTHROPIC, "Claude (Anthropic)", "console.anthropic.com", "https://console.anthropic.com/settings/keys", "https://console.anthropic.com/settings/billing", R.string.guide_anthropic),
    ProviderInfo(AiProvider.GEMINI, "Gemini (Google)", "aistudio.google.com", "https://aistudio.google.com/apikey", "https://aistudio.google.com/usage", R.string.guide_gemini),
)

/** Step 2: connect an AI provider with the user's own key — guided, priced, testable, skippable (with a warning). */
@Composable
internal fun AiSetupStep(onBack: () -> Unit, onDone: () -> Unit) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsState(initial = null)
    var provider by remember { mutableStateOf(AiProvider.OPENAI) }
    var tier by remember { mutableStateOf(AiTier.ECONOMY) }
    var key by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var connected by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(true) }
    var skipDialog by remember { mutableStateOf(false) }
    var byok by remember { mutableStateOf(false) }
    LaunchedEffect(settings?.aiProvider) { settings?.aiProvider?.takeIf { it != AiProvider.NONE && it != AiProvider.MYOZA }?.let { provider = it }; connected = c.ai.available() }
    val info = providers.first { it.p == provider }
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepHeader(3, stringResource(R.string.ai_setup_title), stringResource(R.string.ai_setup_sub_myoza))
            // Myoza AI first (no key to manage); own key is the smaller, still clearly available option.
            val cloud = c.accounts.active?.cloud == true
            RmCard(highlight = settings?.aiProvider == AiProvider.MYOZA, onClick = if (cloud) ({ scope.launch { c.settings.update { it.copy(aiProvider = AiProvider.MYOZA) }; connected = true } }) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = rm.accent); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.myoza_ai), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                    Pill(stringResource(R.string.recommended), color = rm.accent)
                }
                Text(stringResource(R.string.myoza_ai_onboarding), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 4.dp))
                if (!cloud) Text(stringResource(R.string.myoza_ai_needs_account), style = MaterialTheme.typography.bodySmall, color = rm.warning, modifier = Modifier.padding(top = 4.dp))
                else if (settings?.aiProvider == AiProvider.MYOZA) Text(stringResource(R.string.myoza_ai_selected), style = MaterialTheme.typography.bodySmall, color = rm.success, modifier = Modifier.padding(top = 4.dp))
            }
            TextButton(onClick = { byok = !byok }) { Text(stringResource(if (byok) R.string.hide_own_key else R.string.use_own_key), color = rm.textSecondary) }
            if (byok) providers.forEach { pi ->
                val eco = AiModels.monthlyEstimate(pi.p, AiTier.ECONOMY, emptyList(), ModelRules.defaults[pi.p.name])
                val max = AiModels.monthlyEstimate(pi.p, AiTier.MAX, emptyList(), ModelRules.defaults[pi.p.name])
                RmCard(highlight = provider == pi.p, onClick = { provider = pi.p; status = null; connected = false }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(pi.name, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                        if (provider == pi.p) Icon(Icons.Rounded.CheckCircle, null, tint = rm.accent)
                    }
                    Text(stringResource(R.string.ai_cost_line_x, String.format(Locale.US, "%.2f", eco), String.format(Locale.US, "%.2f", max)), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
            }
            if (byok) RmCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MenuBook, null, tint = rm.accent); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ai_guide_title_x, info.name), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showGuide = !showGuide }) { Text(stringResource(if (showGuide) R.string.hide else R.string.show), color = rm.accent) }
                }
                if (showGuide) {
                    MarkdownText(stringResource(info.steps), Modifier.padding(top = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        SecondaryButton(stringResource(R.string.open_billing), { open(info.billingUrl) }, Modifier.weight(1f), height = 40.dp)
                        SecondaryButton(stringResource(R.string.open_api_keys), { open(info.keyUrl) }, Modifier.weight(1f), height = 40.dp)
                    }
                    Text(stringResource(R.string.ai_subscription_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (byok) OutlinedTextField(key, { key = it.trim(); connected = false }, label = { Text(stringResource(R.string.paste_api_key)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            if (byok) SecondaryButton(if (testing) stringResource(R.string.thinking) else stringResource(R.string.save_and_test), {
                if (key.isBlank()) return@SecondaryButton
                if (!Net.online(ctx)) { status = ctx.getString(R.string.auth_err_offline); return@SecondaryButton }
                testing = true; status = null
                scope.launch {
                    val r = c.scope.async { c.ai.testConnection(provider, key) }.await()
                    if (r.isSuccess) {
                        c.keyStore.set(provider, key)
                        c.settings.update { it.copy(aiProvider = provider, aiTier = tier) }
                        connected = true; key = ""; status = ctx.getString(R.string.connected_x, r.getOrNull())
                    } else status = ctx.getString(R.string.connection_failed_x, r.exceptionOrNull()?.message ?: "")
                    testing = false
                }
            }, Modifier.fillMaxWidth(), enabled = !testing && key.isNotBlank(), icon = Icons.Rounded.Key)
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (connected) rm.success else rm.warning) }
            if (byok) Text(stringResource(R.string.model_tier), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
            if (byok) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectPill(stringResource(R.string.tier_economy), tier == AiTier.ECONOMY, { tier = AiTier.ECONOMY; scope.launch { c.settings.update { it.copy(aiTier = AiTier.ECONOMY) } } })
                SelectPill(stringResource(R.string.tier_max), tier == AiTier.MAX, { tier = AiTier.MAX; scope.launch { c.settings.update { it.copy(aiTier = AiTier.MAX) } } })
            }
            if (byok) Text(stringResource(if (tier == AiTier.ECONOMY) R.string.tier_economy_desc else R.string.tier_max_desc), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
            if (byok) Text(stringResource(R.string.key_security_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton(stringResource(R.string.back), onBack, Modifier.weight(1f))
            if (connected) PrimaryButton(stringResource(R.string.next), onDone, Modifier.weight(2f))
            else TextButton(onClick = { skipDialog = true }, modifier = Modifier.weight(2f)) { Text(stringResource(R.string.continue_without_ai), color = rm.textSecondary) }
        }
    }
    if (skipDialog) AlertDialog(onDismissRequest = { skipDialog = false }, containerColor = rm.surfaceRaised,
        icon = { Icon(Icons.Rounded.SentimentDissatisfied, null, tint = rm.warning) },
        title = { Text(stringResource(R.string.skip_ai_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.skip_ai_body), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
                listOf(R.string.miss_reports, R.string.miss_chat, R.string.miss_plan, R.string.miss_brief, R.string.miss_scan, R.string.miss_adapt).forEach {
                    Row { Icon(Icons.Rounded.Close, null, tint = rm.danger, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
                }
                Text(stringResource(R.string.skip_ai_cost), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { Button(onClick = { skipDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = rm.accent, contentColor = rm.onAccent)) { Text(stringResource(R.string.ill_add_key)) } },
        dismissButton = { TextButton(onClick = {
            skipDialog = false
            scope.launch { c.settings.update { it.copy(aiProvider = AiProvider.NONE) }; onDone() }
        }) { Text(stringResource(R.string.skip_ai_confirm), color = rm.textTertiary) } })
}

/** Step 3: where the plan comes from. */
@Composable
internal fun PlanChoiceStep(seedName: String?, aiOn: Boolean, onSeed: () -> Unit, onImport: () -> Unit, onChat: () -> Unit, onGuided: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepHeader(4, stringResource(R.string.plan_choice_title), stringResource(R.string.plan_choice_sub))
            if (seedName != null) RmCard(highlight = true, onClick = onSeed) {
                Overline(stringResource(R.string.personal_setup_found), color = rm.accent)
                Text(stringResource(R.string.use_my_setup_x, seedName), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                Text(stringResource(R.string.use_my_setup_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
            }
            ChoiceRow(Icons.Rounded.DocumentScanner, stringResource(R.string.choice_import), stringResource(if (aiOn) R.string.choice_import_sub else R.string.needs_ai), enabled = aiOn, onClick = onImport)
            ChoiceRow(Icons.Rounded.Forum, stringResource(R.string.choice_chat), stringResource(if (aiOn) R.string.choice_chat_sub else R.string.needs_ai), enabled = aiOn, onClick = onChat)
            ChoiceRow(Icons.Rounded.Tune, stringResource(R.string.guided_consultation), stringResource(R.string.guided_consultation_sub), enabled = true, onClick = onGuided)
        }
        SecondaryButton(stringResource(R.string.back), onBack, Modifier.fillMaxWidth().padding(16.dp))
    }
}

@Composable
private fun ChoiceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, enabled: Boolean, onClick: () -> Unit) {
    RmCard(onClick = if (enabled) onClick else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (enabled) rm.accent else rm.textTertiary); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) rm.textPrimary else rm.textTertiary)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
            }
        }
    }
}
