package app.myoza.phone.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.navigation.NavHostController
import app.myoza.data.settings.AiProvider
import app.myoza.data.settings.AiTier
import app.myoza.data.settings.AppSettings
import app.myoza.data.settings.WeightUnit
import app.myoza.designsystem.MyozaThemes
import app.myoza.domain.model.CoachAutonomy
import app.myoza.phone.BuildConfig
import app.myoza.phone.R
import app.myoza.phone.ai.AiModels
import app.myoza.phone.ai.AiTask
import app.myoza.phone.health.HealthManager
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.reminders.ReminderScheduler
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.Routes
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
private fun settingsState(): Pair<AppSettings?, (suspend ((AppSettings) -> AppSettings) -> Unit)> {
    val c = LocalContainer.current
    val s by c.settings.settings.collectAsState(initial = null)
    return s to { f -> c.settings.update(f); c.today.publishToday() }
}

@Composable
fun SettingsScreen(nav: NavHostController) {
    val (s, update) = settingsState()
    val scope = rememberCoroutineScope()
    val st = s ?: return
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.settings_title), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
            item {
                val acct = LocalContainer.current.accounts.active
                SettingRow(acct?.displayName?.ifBlank { null } ?: stringResource(R.string.account), acct?.email?.ifBlank { null } ?: stringResource(R.string.local_account), icon = Icons.Rounded.AccountCircle, onClick = { nav.navigate(Routes.ACCOUNT) })
            }
            item { Spacer(Modifier.height(12.dp)); Overline(stringResource(R.string.general)) }
            item { SettingRow(stringResource(R.string.appearance_language), stringResource(R.string.appearance_language_sub), icon = Icons.Rounded.Palette, onClick = { nav.navigate(Routes.APPEARANCE) }) }
            item { SettingRow(stringResource(R.string.ai_coach), stringResource(R.string.ai_coach_sub), icon = Icons.Rounded.AutoAwesome, onClick = { nav.navigate(Routes.AI) }) }
            item { SettingRow(stringResource(R.string.programme), null, icon = Icons.Rounded.ViewTimeline, onClick = { nav.navigate(Routes.PROGRAMME) }) }
            item { SettingRow(stringResource(R.string.my_gym), stringResource(R.string.my_gym_sub), icon = Icons.Rounded.Store, onClick = { nav.navigate(Routes.GYM) }) }
            item { Spacer(Modifier.height(12.dp)); Overline(stringResource(R.string.workout)) }
            item { SettingRow(stringResource(R.string.discreet_mode), stringResource(R.string.discreet_mode_sub), icon = Icons.Rounded.VisibilityOff, trailing = { RmSwitch(st.discreetMode) { v -> scope.launch { update { it.copy(discreetMode = v) } } } }) }
            item { SettingRow(stringResource(R.string.rep_detection), stringResource(R.string.rep_detection_sub), icon = Icons.Rounded.Watch, trailing = { RmSwitch(st.repDetection) { v -> scope.launch { update { it.copy(repDetection = v) } } } }) }
            item { SettingRow(stringResource(R.string.haptics), stringResource(R.string.haptics_sub), icon = Icons.Rounded.Vibration, trailing = { RmSwitch(st.haptics) { v -> scope.launch { update { it.copy(haptics = v) } } } }) }
            item { SettingRow(stringResource(R.string.keep_screen_on), null, icon = Icons.Rounded.LightMode, trailing = { RmSwitch(st.keepScreenOn) { v -> scope.launch { update { it.copy(keepScreenOn = v) } } } }) }
            item { SettingRow(stringResource(R.string.weigh_in_prompt), null, icon = Icons.Rounded.MonitorWeight, trailing = { RmSwitch(st.weighInBeforeWorkout) { v -> scope.launch { update { it.copy(weighInBeforeWorkout = v) } } } }) }
            item { SettingRow(stringResource(R.string.sauna_stage), stringResource(R.string.sauna_stage_sub), icon = Icons.Rounded.HotTub, trailing = { RmSwitch(st.saunaEnabled) { v -> scope.launch { update { it.copy(saunaEnabled = v) } } } }) }
            item { SettingRow(stringResource(R.string.units), if (st.units == WeightUnit.KG) "kg" else "lb", icon = Icons.Rounded.Straighten, onClick = { scope.launch { update { it.copy(units = if (it.units == WeightUnit.KG) WeightUnit.LB else WeightUnit.KG) } } }) }
            item { Spacer(Modifier.height(12.dp)); Overline(stringResource(R.string.data_health)) }
            item { SettingRow(stringResource(R.string.health_connect), stringResource(R.string.health_connect_sub), icon = Icons.Rounded.Favorite, onClick = { nav.navigate(Routes.HEALTH) }) }
            item { SettingRow(stringResource(R.string.daily_reminders), stringResource(R.string.daily_reminders_sub), icon = Icons.Rounded.Notifications, onClick = { nav.navigate(Routes.REMINDERS) }) }
            item { SettingRow(stringResource(R.string.backup_export), stringResource(R.string.backup_export_sub), icon = Icons.Rounded.Backup, onClick = { nav.navigate(Routes.DATA) }) }
            item { SettingRow(stringResource(R.string.send_feedback), stringResource(R.string.send_feedback_sub), icon = Icons.Rounded.RateReview, onClick = { nav.navigate(Routes.FEEDBACK) }) }
            item { SettingRow(stringResource(R.string.share_creations), stringResource(R.string.share_creations_sub), icon = Icons.Rounded.VolunteerActivism, trailing = { RmSwitch(st.shareCreations) { v -> scope.launch { update { it.copy(shareCreations = v) } } } }) }
            item { SettingRow(stringResource(R.string.goals_and_targets), stringResource(R.string.nutrition_settings_sub), icon = Icons.Rounded.Restaurant, onClick = { nav.navigate(Routes.NUTRITION_SETTINGS) }) }
            item { Spacer(Modifier.height(12.dp)); Overline(stringResource(R.string.about)) }
            item { SettingRow(stringResource(R.string.about_myoza), "v${BuildConfig.VERSION_NAME}", icon = Icons.Rounded.Info, onClick = { nav.navigate(Routes.ABOUT) }) }
            if (BuildConfig.DEBUG) item { SettingRow(stringResource(R.string.developer_tools), stringResource(R.string.developer_tools_sub), icon = Icons.Rounded.Code, onClick = { nav.navigate(Routes.DEV) }) }
        }
    }
}

@Composable
fun AppearanceScreen(nav: NavHostController) {
    val (s, update) = settingsState()
    val scope = rememberCoroutineScope()
    val st = s ?: return
    // UI locales: Simplified Chinese must carry its region to match values-zh-rCN.
    val langs = ExerciseTexts.SUPPORTED.map { if (it == "zh") "zh-CN" else it }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.appearance_language), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Overline(stringResource(R.string.theme)) }
            item {
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 400.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), userScrollEnabled = false) {
                    items(MyozaThemes.all, key = { it.id }) { p ->
                        Column(Modifier.clip(RoundedCornerShape(18.dp)).background(p.background).border(2.dp, if (p.id == st.themeId) rm.accent else p.outline, RoundedCornerShape(18.dp)).clickable { scope.launch { update { it.copy(themeId = p.id) } } }.padding(12.dp)) {
                            Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(p.surfaceRaised)) { Box(Modifier.padding(8.dp).size(20.dp).clip(CircleShape).background(p.accent)) }
                            Spacer(Modifier.height(8.dp))
                            Text(themeName(p.id), style = MaterialTheme.typography.labelLarge, color = p.textPrimary)
                        }
                    }
                }
            }
            item { Overline(stringResource(R.string.app_language)) }
            item { LanguagePicker(listOf("system") + langs, st.uiLanguage) { v -> scope.launch { update { it.copy(uiLanguage = v) } } } }
            item { Overline(stringResource(R.string.machine_language)); Text(stringResource(R.string.machine_language_sub), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
            item { LanguagePicker(listOf("off") + langs, st.machineLanguage) { v -> scope.launch { update { it.copy(machineLanguage = v) } } } }
        }
    }
}

@Composable
private fun themeName(id: String) = stringResource(when (id) { "ember" -> R.string.theme_ember; "graphite" -> R.string.theme_graphite; "volt" -> R.string.theme_volt; "crimson" -> R.string.theme_crimson; "glacier" -> R.string.theme_glacier; else -> R.string.theme_sandstone })

@Composable
private fun LanguagePicker(options: List<String>, selected: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { tag ->
            val label = when (tag) {
                "system" -> stringResource(R.string.system_default)
                "off" -> stringResource(R.string.off)
                else -> Locale.forLanguageTag(tag).let { it.getDisplayLanguage(it).replaceFirstChar { c -> c.uppercase() } }
            }
            SelectPill(label, selected == tag, { onPick(tag) })
        }
    }
}

@Composable
fun AiSettingsScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val (s, update) = settingsState()
    val scope = rememberCoroutineScope()
    val st = s ?: return
    val profile by c.profiles.profile.collectAsState(initial = null)
    val usage by c.reports.usage.collectAsState(initial = emptyList())
    var keyInput by remember { mutableStateOf("") }
    var masked by remember(st.aiProvider) { mutableStateOf<String?>(null) }
    var devKey by remember(st.aiProvider) { mutableStateOf(false) }
    var status by remember(st.aiProvider) { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var lineup by remember(st.aiProvider) { mutableStateOf<app.myoza.domain.ai.Lineup?>(null) }
    var checking by remember { mutableStateOf(false) }
    LaunchedEffect(st.aiProvider, status) { masked = c.keyStore.masked(st.aiProvider); devKey = c.keyStore.isDevKey(st.aiProvider); lineup = c.models.lineup(st.aiProvider) }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.ai_coach), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.ai_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item { MyozaAiCard() }
            item {
                Overline(stringResource(R.string.provider))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    listOf(AiProvider.MYOZA to stringResource(R.string.myoza_ai), AiProvider.OPENAI to "ChatGPT", AiProvider.ANTHROPIC to "Claude", AiProvider.GEMINI to "Gemini", AiProvider.NONE to stringResource(R.string.off)).forEach { (p, l) ->
                        SelectPill(l, st.aiProvider == p, { scope.launch { update { it.copy(aiProvider = p) } } })
                    }
                }
            }
            if (st.aiProvider != AiProvider.NONE && st.aiProvider != AiProvider.MYOZA) item {
                RmCard {
                    Overline(stringResource(R.string.api_key))
                    Text(when { devKey -> stringResource(R.string.dev_key_active); masked != null -> stringResource(R.string.key_saved_x, masked!!); else -> stringResource(R.string.no_key) }, style = MaterialTheme.typography.bodyMedium, color = if (masked != null) rm.success else rm.textSecondary, modifier = Modifier.padding(vertical = 6.dp))
                    OutlinedTextField(keyInput, { keyInput = it.trim() }, label = { Text(stringResource(R.string.paste_api_key)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(stringResource(R.string.save_and_test), {
                            testing = true; status = null
                            scope.launch {
                                val key = keyInput.ifBlank { c.keyStore.get(st.aiProvider) ?: "" }
                                val r = c.ai.testConnection(st.aiProvider, key)
                                if (r.isSuccess && keyInput.isNotBlank()) c.keyStore.set(st.aiProvider, keyInput)
                                status = r.fold({ c.appContext.getString(R.string.connected_x, it) }, { c.appContext.getString(R.string.connection_failed_x, it.message ?: "") })
                                keyInput = ""; testing = false
                            }
                        }, enabled = !testing, height = 46.dp)
                        if (masked != null && !devKey) SecondaryButton(stringResource(R.string.remove), { scope.launch { c.keyStore.set(st.aiProvider, null); status = null } }, height = 46.dp, danger = true)
                    }
                    status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp)) }
                    Text(stringResource(R.string.key_security_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (st.aiProvider != AiProvider.NONE && st.aiProvider != AiProvider.MYOZA) item {
                Overline(stringResource(R.string.model_tier))
                Spacer(Modifier.height(6.dp))
                listOf(AiTier.ECONOMY, AiTier.MAX).forEach { tier ->
                    val est = monthlyEstimate(st.aiProvider, tier, usage, lineup)
                    RmCard(Modifier.padding(bottom = 8.dp), highlight = st.aiTier == tier, onClick = { scope.launch { update { it.copy(aiTier = tier) } } }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(if (tier == AiTier.ECONOMY) R.string.tier_economy else R.string.tier_max), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
                            Text("≈ $" + String.format(Locale.US, "%.2f", est) + stringResource(R.string.per_month), style = MaterialTheme.typography.titleSmall, color = rm.accent)
                        }
                        Text(stringResource(if (tier == AiTier.ECONOMY) R.string.tier_economy_desc else R.string.tier_max_desc), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                        lineup?.let { l -> Text(stringResource(R.string.models_line_x, l.cheap, if (tier == AiTier.MAX) l.top else l.mid), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val l = lineup
                    Text(
                        if (l != null && l.source == "live") stringResource(R.string.models_checked_x, java.time.Instant.ofEpochMilli(l.checkedAt).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)))
                        else stringResource(R.string.models_not_checked),
                        style = MaterialTheme.typography.bodySmall, color = rm.textTertiary, modifier = Modifier.weight(1f),
                    )
                    if (masked != null || devKey) TextButton(onClick = { checking = true; scope.launch { lineup = c.models.refresh(st.aiProvider) ?: lineup; checking = false } }, enabled = !checking) {
                        Text(stringResource(if (checking) R.string.checking else R.string.check_models), color = rm.accent)
                    }
                }
                Text(stringResource(R.string.estimate_basis_v2), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
            }
            item {
                Overline(stringResource(R.string.coach_autonomy))
                Spacer(Modifier.height(6.dp))
                listOf(CoachAutonomy.ADVISOR to R.string.autonomy_advisor, CoachAutonomy.BALANCED to R.string.autonomy_balanced, CoachAutonomy.AUTONOMOUS to R.string.autonomy_autonomous).forEach { (a, r) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { scope.launch { c.profiles.update { it.copy(coachAutonomy = a) } } }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(profile?.coachAutonomy == a, { scope.launch { c.profiles.update { it.copy(coachAutonomy = a) } } }, colors = RadioButtonDefaults.colors(selectedColor = rm.accent))
                        Text(stringResource(r), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
                    }
                }
            }
            item { SettingRow(stringResource(R.string.auto_reports), stringResource(R.string.auto_reports_sub), trailing = { RmSwitch(st.aiReports) { v -> scope.launch { update { it.copy(aiReports = v) } } } }) }
            item { SettingRow(stringResource(R.string.share_health_with_ai), stringResource(R.string.share_health_with_ai_sub), trailing = { RmSwitch(st.reportsConsentHealthData) { v -> scope.launch { update { it.copy(reportsConsentHealthData = v) } } } }) }
            item {
                val total = usage.sumOf { it.costUsd }
                RmCard {
                    Overline(stringResource(R.string.usage))
                    Text(stringResource(R.string.usage_total_x, usage.size, String.format(Locale.US, "%.4f", total)), style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary)
                    usage.take(8).forEach { u -> Text("${u.purpose.lowercase()} · ${u.model} · ${u.inputTokens}/${u.outputTokens} tok · $" + String.format(Locale.US, "%.4f", u.costUsd), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary) }
                }
            }
        }
    }
}

private fun monthlyEstimate(provider: AiProvider, tier: AiTier, usage: List<app.myoza.data.db.AiUsageEntity>, lineup: app.myoza.domain.ai.Lineup?) = AiModels.monthlyEstimate(provider, tier, usage, lineup)

@Composable
fun HealthScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val (s, update) = settingsState()
    val scope = rememberCoroutineScope()
    val st = s ?: return
    val status = remember { c.healthManager.status() }
    var granted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var synced by remember { mutableStateOf<Int?>(null) }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { g -> granted = g; scope.launch { update { it.copy(healthConnect = g.isNotEmpty()) }; synced = c.healthManager.sync(14) } }
    LaunchedEffect(Unit) { granted = c.healthManager.granted() }
    val metrics by c.health.observeRange(java.time.LocalDate.now().minusDays(7).toEpochDay(), java.time.LocalDate.now().toEpochDay()).collectAsState(initial = emptyList())
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.health_connect), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.health_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item {
                RmCard {
                    Text(stringResource(when (status) { HealthManager.Status.AVAILABLE -> R.string.hc_available; HealthManager.Status.NEEDS_UPDATE -> R.string.hc_update; HealthManager.Status.UNAVAILABLE -> R.string.hc_unavailable }), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(stringResource(R.string.hc_granted_x, granted.size, c.healthManager.allPermissions.size), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    if (status == HealthManager.Status.AVAILABLE) {
                        PrimaryButton(stringResource(R.string.grant_permissions), { launcher.launch(c.healthManager.allPermissions) }, height = 46.dp)
                        Spacer(Modifier.height(8.dp))
                        SettingRow(stringResource(R.string.use_health_data), trailing = { RmSwitch(st.healthConnect) { v -> scope.launch { update { it.copy(healthConnect = v) } } } })
                        SecondaryButton(stringResource(R.string.sync_now), { scope.launch { synced = c.healthManager.sync(14) } }, height = 44.dp)
                        synced?.let { Text(stringResource(R.string.synced_x, it), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
                    } else if (status == HealthManager.Status.NEEDS_UPDATE) {
                        val ctx = LocalContext.current
                        SecondaryButton(stringResource(R.string.open_play_store), { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.google.android.apps.healthdata"))) })
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.last_7_days)) }
            if (metrics.isEmpty()) item { Text(stringResource(R.string.no_health_data), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
            items(metrics.groupBy { it.type }.entries.toList(), key = { it.key }) { (type, list) ->
                RmCard(padding = 12.dp) {
                    Text(type.replace('_', ' '), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                    Text(list.joinToString(" · ") { fmtKg(it.value) }, style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
                }
            }
            item { Text(stringResource(R.string.health_device_note), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
        }
    }
}

@Composable
fun RemindersScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val (s, update) = settingsState()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val st = s ?: return
    val r = st.reminders
    var newItem by remember { mutableStateOf("") }
    val programme by c.programmes.active.collectAsState(initial = null)
    fun save(f: (app.myoza.data.settings.ReminderSettings) -> app.myoza.data.settings.ReminderSettings) = scope.launch { update { it.copy(reminders = f(it.reminders)) }; ReminderScheduler.scheduleAll(ctx) }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.daily_reminders), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(stringResource(R.string.reminders_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item { SettingRow(stringResource(R.string.morning_prep), r.prepTime, trailing = { RmSwitch(r.morningPrepEnabled) { v -> save { it.copy(morningPrepEnabled = v) } } }) }
            item { TimeField(stringResource(R.string.prep_time), r.prepTime) { t -> save { it.copy(prepTime = t) } } }
            item { SettingRow(stringResource(R.string.departure_reminder), r.departureTime, trailing = { RmSwitch(r.departureEnabled) { v -> save { it.copy(departureEnabled = v) } } }) }
            item { TimeField(stringResource(R.string.departure_time), r.departureTime) { t -> save { it.copy(departureTime = t) } } }
            item {
                RmCard {
                    Overline(stringResource(R.string.alarm))
                    Text(stringResource(R.string.alarm_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(vertical = 6.dp))
                    TimeField(stringResource(R.string.alarm_time), r.alarmTime) { t -> save { it.copy(alarmTime = t) } }
                    SecondaryButton(stringResource(R.string.set_alarm_clock), { runCatching { ctx.startActivity(ReminderScheduler.alarmIntent(ctx, r.alarmTime, programme?.trainingDays ?: emptyList())) } }, icon = Icons.Rounded.Alarm)
                }
            }
            item { Overline(stringResource(R.string.gym_bag), modifier = Modifier.padding(top = 12.dp)) }
            items(r.bagChecklist, key = { it }) { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item, style = MaterialTheme.typography.bodyLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
                    IconButton(onClick = { save { it.copy(bagChecklist = it.bagChecklist - item) } }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove), tint = rm.textTertiary) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newItem, { newItem = it }, label = { Text(stringResource(R.string.add_item)) }, singleLine = true, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (newItem.isNotBlank()) { val v = newItem.trim(); newItem = ""; save { it.copy(bagChecklist = it.bagChecklist + v) } } }) { Icon(Icons.Rounded.Add, stringResource(R.string.add), tint = rm.accent) }
                }
            }
        }
    }
}

@Composable
private fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(text, { text = it.take(5); if (Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(text)) onChange(text) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(), supportingText = { Text("HH:MM") })
}

@Composable
fun DataScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { u -> scope.launch { val json = c.backup.export(); ctx.contentResolver.openOutputStream(u)?.use { it.write(json.toByteArray()) }; msg = ctx.getString(R.string.backup_saved) } }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { u -> scope.launch {
            msg = runCatching {
                val text = ctx.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                val (r, sessions) = c.backup.import(text)
                sessions.forEach { c.sessions.refresh(it) }
                c.today.publishToday()
                ctx.getString(R.string.restore_done_x, r.sessions, r.measurements)
            }.getOrElse { ctx.getString(R.string.restore_failed_x, it.message ?: "") }
        } }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { u -> scope.launch {
            val sets = c.sessions.allSets()
            val out = buildString {
                appendLine("date,session,exercise,kind,weight_kg,reps,difficulty,discomfort,duration_s,sensor_reps,avg_hr,notes")
                sets.forEach { s -> appendLine(listOf(java.time.LocalDate.ofEpochDay(s.epochDay), s.sessionId, s.exerciseId, s.kind, s.weightKg ?: "", s.reps, s.difficulty ?: "", s.discomfort, ((s.endedAt ?: 0) - (s.startedAt ?: s.endedAt ?: 0)) / 1000, s.sensorReps ?: "", s.avgHr ?: "", "\"" + (s.notes ?: "").replace("\"", "'") + "\"").joinToString(",")) }
            }
            ctx.contentResolver.openOutputStream(u)?.use { it.write(out.toByteArray()) }; msg = ctx.getString(R.string.exported)
        } }
    }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.backup_export), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.data_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item { SettingRow(stringResource(R.string.create_backup), stringResource(R.string.create_backup_sub), icon = Icons.Rounded.Backup, onClick = { export.launch("myoza-${java.time.LocalDate.now()}.myoza-backup") }) }
            item { SettingRow(stringResource(R.string.restore_backup), stringResource(R.string.restore_backup_sub), icon = Icons.Rounded.Restore, onClick = { import.launch(arrayOf("*/*")) }) }
            item { SettingRow(stringResource(R.string.export_csv), stringResource(R.string.export_csv_sub), icon = Icons.Rounded.TableChart, onClick = { csv.launch("myoza-sets.csv") }) }
            item { SettingRow(stringResource(R.string.connect_title), stringResource(R.string.connect_row_sub), icon = Icons.Rounded.SyncAlt, onClick = { nav.navigate(Routes.CONNECT) }) }
            msg?.let { item { Text(it, color = rm.accent) } }
        }
    }
}

@Composable
fun AboutScreen(nav: NavHostController) {
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.about_myoza), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Myoza ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleLarge, color = rm.textPrimary) }
            item { Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item { RmCard { Overline(stringResource(R.string.privacy)); Text(stringResource(R.string.privacy_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) } }
            item { RmCard { Overline(stringResource(R.string.disclaimer)); Text(stringResource(R.string.disclaimer_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) } }
            item { RmCard { Overline(stringResource(R.string.licenses)); Text(stringResource(R.string.licenses_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) } }
            item { SettingRow(stringResource(R.string.credits), stringResource(R.string.credits_sub), icon = Icons.Rounded.Favorite, onClick = { nav.navigate(app.myoza.phone.ui.Routes.CREDITS) }) }
        }
    }
}

/** Third-party data credits. The RepDB line is a licence requirement and must stay visible. */
@Composable
fun CreditsScreen(nav: NavHostController) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.credits), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.credits_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            items(CREDITS) { (line, url) ->
                RmCard(onClick = { uri.openUri(url) }) {
                    Text(line, style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                    Text(url, style = MaterialTheme.typography.bodySmall, color = rm.accentBright)
                }
            }
        }
    }
}

/** (visible text, link). Data credits required by licences; shown verbatim (not translated) where the licence specifies wording. */
val CREDITS = listOf(
    "Exercise data by RepDB (repdb.co)" to "https://repdb.co",
)

/** Debug-only tools for emulator testing. Simulated data is labelled and never shipped in release builds. */
@Composable
fun DeveloperScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.developer_tools), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.dev_warning), style = MaterialTheme.typography.bodySmall, color = rm.warning) }
            item { SettingRow("Simulate heart-rate stream (SIMULATED)", "Feeds 30 s of synthetic BPM into the live HR display", onClick = {
                scope.launch { repeat(15) { i -> app.myoza.phone.sync.LiveHeartRate.update(app.myoza.sync.HeartRateSample(110 + (i * 3) % 25, System.currentTimeMillis())); kotlinx.coroutines.delay(2000) } }
            }) }
            item { SettingRow("Simulate watch rep estimate (SIMULATED)", "Attaches sensorReps=10 to the latest set", onClick = {
                scope.launch { val s = c.workout.state(); val set = s?.sets?.lastOrNull(); if (s != null && set != null) { c.workout.dispatch { it.observe(s.sessionId, set.setId, 10, 0.8, 128, 141) }; msg = "Observed" } }
            }) }
            item { SettingRow("Insert SIMULATED Health Connect data", "7 days of sleep, HRV, resting HR, steps", onClick = {
                scope.launch { msg = runCatching { "inserted " + c.healthManager.insertSimulatedData() + ", synced " + c.healthManager.sync(14) }.getOrElse { "failed: ${it.message}" } }
            }) }
            item { SettingRow("Insert SIMULATED cycle data (emulator only)", "3 past periods with flow into Health Connect", onClick = {
                scope.launch { msg = runCatching { "inserted " + c.healthManager.insertSimulatedCycle() }.getOrElse { "failed: ${it.message}" } }
            }) }
            item { SettingRow("Post morning reminders now", "Prep + departure notifications (forced)", onClick = {
                c.scope.launch { val ctx = c.appContext; msg = "posted=" + app.myoza.phone.reminders.DailyReminders.post(ctx, app.myoza.phone.reminders.ReminderScheduler.Kind.PREP, true) + "/" + app.myoza.phone.reminders.DailyReminders.post(ctx, app.myoza.phone.reminders.ReminderScheduler.Kind.DEPART, true) }
            }) }
            item { SettingRow("Reset onboarding (keeps all data)", "Shows the welcome/consultation again", onClick = {
                c.scope.launch { c.settings.update { it.copy(onboardingComplete = false) }; c.kv.putString("onboarding.draft", "{}") }
                nav.navigate(app.myoza.phone.ui.Routes.ONBOARDING) { popUpTo(0) }
            }) }
            item { SettingRow("Demo gallery", "All exercise demonstrations at start / mid / finish", onClick = { nav.navigate("dev/demos") }) }
            item { SettingRow("Re-apply personal seed", null, onClick = { scope.launch { msg = "seed=" + c.today.applyPersonalSeed() } }) }
            item { SettingRow("Publish today to watch", null, onClick = { scope.launch { c.today.publishToday(); msg = "nodes=" + c.wearSync.connectedNodes() } }) }
            item { SettingRow("Reconcile with watch", null, onClick = { scope.launch { c.workout.reconcile(); msg = "reconciled" } }) }
            item { SettingRow("Retry AI reports", null, onClick = { c.scope.launch { c.reportService.retryPending(); msg = "retried" } }) }
            item { SettingRow("Generate Friday report now", null, onClick = { c.scope.launch { c.reportService.weekly(app.myoza.phone.ai.ReportService.TYPE_FRIDAY, java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)); msg = "done" } }) }
            item { SettingRow("Generate Monday report now", null, onClick = { c.scope.launch { c.reportService.weekly(app.myoza.phone.ai.ReportService.TYPE_MONDAY, java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)); msg = "done" } }) }
            msg?.let { item { Text(it, color = rm.accent) } }
        }
    }
}

/** Debug gallery: every demonstration at start / mid / finish, for visual accuracy review. */
@Composable
fun DemoGalleryScreen(nav: NavHostController) {
    val keys = remember { app.myoza.designsystem.demo.Demos.keys.sorted() }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar("Demo gallery", onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(keys, key = { it }) { k ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(rm.surfaceRaised).padding(8.dp)) {
                    Text(k, style = MaterialTheme.typography.labelLarge, color = rm.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0f, 0.5f, 1f).forEach { t ->
                            Box(Modifier.weight(1f).height(170.dp).clip(RoundedCornerShape(10.dp)).background(rm.surface)) {
                                app.myoza.designsystem.demo.ExerciseDemo(k, Modifier.fillMaxSize(), staticProgress = t)
                            }
                        }
                    }
                }
            }
        }
    }
}
