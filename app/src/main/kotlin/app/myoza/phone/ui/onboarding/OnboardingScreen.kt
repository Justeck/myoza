package app.myoza.phone.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.myoza.domain.MyozaJson
import app.myoza.domain.model.*
import app.myoza.domain.programme.ProgrammeGenerator
import app.myoza.domain.programme.SessionEstimator
import app.myoza.phone.R
import app.myoza.phone.ai.*
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.progress.regionLabel
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.Locale

/** Shared draft so users can switch between the visual consultation and the AI conversation freely. */
@Serializable
data class OnboardingDraft(
    val profile: UserProfile = UserProfile(),
    val days: List<Int> = listOf(1, 2, 4, 5),
    val liftingMinutes: Int = 60,
    val cardio: Boolean = true,
    val strictRestDays: Boolean = true,
)

private const val DRAFT_KEY = "onboarding.draft"
private const val THREAD = "onboarding"

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(OnboardingDraft()) }
    var mode by remember { mutableStateOf("welcome") }
    val seed = remember { c.today.personalSeed() }
    // Completing setup may recreate the activity (language change); react to the persisted flag.
    val settings by c.settings.settings.collectAsState(initial = null)
    LaunchedEffect(settings?.onboardingComplete) { if (settings?.onboardingComplete == true) onDone() }
    LaunchedEffect(Unit) { c.kv.get(DRAFT_KEY, OnboardingDraft.serializer())?.let { draft = it } }
    fun save(d: OnboardingDraft) { draft = d; scope.launch { c.kv.put(DRAFT_KEY, OnboardingDraft.serializer(), d) } }

    Box(Modifier.fillMaxSize().background(rm.background).statusBarsPadding().navigationBarsPadding()) {
        when (mode) {
            "welcome" -> Welcome(
                seedName = seed?.profile?.displayName,
                onSeed = { scope.launch { c.scope.async { c.today.applyPersonalSeed() }.await(); onDone() } },
                onGuided = { mode = "guided" }, onChat = { mode = "chat" },
            )
            "guided" -> Guided(step, draft, onStep = { step = it }, onChange = ::save, onChat = { mode = "chat" }, onGenerate = { mode = "generate" })
            "chat" -> ConversationalOnboarding(draft, onChange = ::save, onGuided = { mode = "guided" }, onGenerate = { mode = "generate" })
            "generate" -> Generate(draft, onBack = { mode = "guided" }, onDone = onDone)
        }
    }
}

@Composable
private fun Welcome(seedName: String?, onSeed: () -> Unit, onGuided: () -> Unit, onChat: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Image(painterResource(R.drawable.ic_myoza_mark), null, Modifier.size(72.dp))
        Spacer(Modifier.height(20.dp))
        Text("Myoza", style = MaterialTheme.typography.displayMedium, color = rm.textPrimary)
        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.titleMedium, color = rm.textSecondary)
        Spacer(Modifier.height(36.dp))
        if (seedName != null) {
            RmCard(highlight = true, onClick = onSeed) {
                Overline(stringResource(R.string.personal_setup_found), color = rm.accent)
                Text(stringResource(R.string.use_my_setup_x, seedName), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary)
                Text(stringResource(R.string.use_my_setup_body), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary)
            }
            Spacer(Modifier.height(12.dp))
        }
        RmCard(onClick = onGuided) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Tune, null, tint = rm.accent); Spacer(Modifier.width(12.dp))
                Column { Text(stringResource(R.string.guided_consultation), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary); Text(stringResource(R.string.guided_consultation_sub), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
            }
        }
        Spacer(Modifier.height(12.dp))
        RmCard(onClick = onChat) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Forum, null, tint = rm.accent); Spacer(Modifier.width(12.dp))
                Column { Text(stringResource(R.string.talk_to_coach), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary); Text(stringResource(R.string.talk_to_coach_sub), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary) }
            }
        }
    }
}

private const val STEPS = 6

@Composable
private fun Guided(step: Int, d: OnboardingDraft, onStep: (Int) -> Unit, onChange: (OnboardingDraft) -> Unit, onChat: () -> Unit, onGenerate: () -> Unit) {
    val p = d.profile
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(progress = { (step + 1) / STEPS.toFloat() }, Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)), color = rm.accent, trackColor = rm.surfaceHigh, drawStopIndicator = {})
            TextButton(onClick = onChat) { Icon(Icons.Rounded.Forum, null, tint = rm.accent); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.switch_to_chat), color = rm.accent) }
        }
        AnimatedContent(step, transitionSpec = { slideInHorizontally { it / 3 } togetherWith slideOutHorizontally { -it / 3 } }, modifier = Modifier.weight(1f), label = "step") { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (s) {
                    0 -> {
                        Q(stringResource(R.string.q_goal))
                        listOf(PrimaryGoal.AESTHETICS to R.string.goal_aesthetics, PrimaryGoal.STRENGTH to R.string.goal_strength, PrimaryGoal.GENERAL_FITNESS to R.string.goal_general, PrimaryGoal.FAT_LOSS to R.string.goal_fat_loss, PrimaryGoal.ENDURANCE to R.string.goal_endurance).forEach { (g, r) ->
                            ChoiceCard(stringResource(r), p.goal == g) { onChange(d.copy(profile = p.copy(goal = g))) }
                        }
                        Q(stringResource(R.string.q_priorities))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BodyRegion.entries.filter { it != BodyRegion.CARDIO }.forEach { r ->
                                SelectPill(regionLabel(r), r in p.priorityRegions, { onChange(d.copy(profile = p.copy(priorityRegions = if (r in p.priorityRegions) p.priorityRegions - r else p.priorityRegions + r))) })
                            }
                        }
                        OutlinedTextField(p.physiqueReference, { onChange(d.copy(profile = p.copy(physiqueReference = it))) }, label = { Text(stringResource(R.string.physique_reference)) }, modifier = Modifier.fillMaxWidth())
                    }
                    1 -> {
                        Q(stringResource(R.string.q_about_you))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(Sex.MALE to R.string.sex_male, Sex.FEMALE to R.string.sex_female, Sex.UNSPECIFIED to R.string.sex_unspecified).forEach { (sx, r) -> SelectPill(stringResource(r), p.sex == sx, { onChange(d.copy(profile = p.copy(sex = sx))) }) }
                        }
                        SliderRow(stringResource(R.string.age), (LocalDate.now().year - (p.birthYear ?: 1996)).toFloat(), 14f..85f, "") { onChange(d.copy(profile = p.copy(birthYear = LocalDate.now().year - it.toInt()))) }
                        SliderRow(stringResource(R.string.height_cm), (p.heightCm ?: 175.0).toFloat(), 140f..215f, "cm") { onChange(d.copy(profile = p.copy(heightCm = it.toInt().toDouble()))) }
                        SliderRow(stringResource(R.string.target_weight), (p.targetWeightMinKg ?: 75.0).toFloat(), 40f..140f, "kg") { onChange(d.copy(profile = p.copy(targetWeightMinKg = it.toInt().toDouble(), targetWeightMaxKg = it.toInt() + 3.0))) }
                        Text(stringResource(R.string.measurements_later), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                    }
                    2 -> {
                        Q(stringResource(R.string.q_experience))
                        listOf(ExperienceLevel.NEW to R.string.exp_new, ExperienceLevel.RETURNING to R.string.exp_returning, ExperienceLevel.INTERMEDIATE to R.string.exp_intermediate, ExperienceLevel.ADVANCED to R.string.exp_advanced).forEach { (e, r) ->
                            ChoiceCard(stringResource(r), p.experience == e) { onChange(d.copy(profile = p.copy(experience = e))) }
                        }
                        OutlinedTextField(p.limitations.joinToString(", "), { onChange(d.copy(profile = p.copy(limitations = it.split(',').map(String::trim).filter(String::isNotEmpty)))) }, label = { Text(stringResource(R.string.limitations_injuries)) }, modifier = Modifier.fillMaxWidth())
                    }
                    3 -> {
                        Q(stringResource(R.string.q_schedule))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            (1..7).forEach { day ->
                                val label = java.time.DayOfWeek.of(day).getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
                                SelectPill(label, day in d.days, { onChange(d.copy(days = if (day in d.days) d.days - day else (d.days + day).sorted())) }, Modifier.weight(1f))
                            }
                        }
                        SliderRow(stringResource(R.string.lifting_minutes), d.liftingMinutes.toFloat(), 30f..120f, "min") { onChange(d.copy(liftingMinutes = (it / 5).toInt() * 5)) }
                        SettingRow(stringResource(R.string.rest_days_strict), stringResource(R.string.rest_days_strict_sub), trailing = { RmSwitch(d.strictRestDays) { onChange(d.copy(strictRestDays = it)) } })
                        SettingRow(stringResource(R.string.include_cycling), null, trailing = { RmSwitch(d.cardio) { onChange(d.copy(cardio = it)) } })
                    }
                    4 -> {
                        Q(stringResource(R.string.q_equipment))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(EquipmentType.SELECTORIZED_MACHINE to R.string.eq_machines, EquipmentType.PLATE_LOADED_MACHINE to R.string.eq_plate, EquipmentType.CABLE to R.string.eq_cables, EquipmentType.DUMBBELL to R.string.eq_dumbbells, EquipmentType.BARBELL to R.string.eq_barbells, EquipmentType.BIKE to R.string.eq_bike, EquipmentType.SAUNA to R.string.eq_sauna).forEach { (e, r) ->
                                SelectPill(stringResource(r), e in p.availableEquipment, { onChange(d.copy(profile = p.copy(availableEquipment = if (e in p.availableEquipment) p.availableEquipment - e else p.availableEquipment + e))) })
                            }
                        }
                        OutlinedTextField(p.gymName, { onChange(d.copy(profile = p.copy(gymName = it))) }, label = { Text(stringResource(R.string.gym_name)) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(p.likes.joinToString(", "), { onChange(d.copy(profile = p.copy(likes = it.split(',').map(String::trim).filter(String::isNotEmpty)))) }, label = { Text(stringResource(R.string.likes)) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(p.dislikes.joinToString(", "), { onChange(d.copy(profile = p.copy(dislikes = it.split(',').map(String::trim).filter(String::isNotEmpty)))) }, label = { Text(stringResource(R.string.dislikes)) }, modifier = Modifier.fillMaxWidth())
                    }
                    else -> {
                        Q(stringResource(R.string.q_recovery_coach))
                        SliderRow(stringResource(R.string.sleep_target), (p.sleepTargetHours ?: 8.0).toFloat(), 5f..10f, "h") { onChange(d.copy(profile = p.copy(sleepTargetHours = (it * 2).toInt() / 2.0))) }
                        OutlinedTextField(p.lifestyleNotes, { onChange(d.copy(profile = p.copy(lifestyleNotes = it))) }, label = { Text(stringResource(R.string.lifestyle)) }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(p.dietNotes, { onChange(d.copy(profile = p.copy(dietNotes = it))) }, label = { Text(stringResource(R.string.diet_preferences)) }, modifier = Modifier.fillMaxWidth())
                        Q(stringResource(R.string.coach_autonomy))
                        listOf(CoachAutonomy.ADVISOR to R.string.autonomy_advisor, CoachAutonomy.BALANCED to R.string.autonomy_balanced, CoachAutonomy.AUTONOMOUS to R.string.autonomy_autonomous).forEach { (a, r) ->
                            ChoiceCard(stringResource(r), p.coachAutonomy == a) { onChange(d.copy(profile = p.copy(coachAutonomy = a))) }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) SecondaryButton(stringResource(R.string.back), { onStep(step - 1) }, Modifier.weight(1f))
            PrimaryButton(if (step < STEPS - 1) stringResource(R.string.next) else stringResource(R.string.build_programme), { if (step < STEPS - 1) onStep(step + 1) else onGenerate() }, Modifier.weight(2f))
        }
    }
}

@Composable private fun Q(text: String) = Text(text, style = MaterialTheme.typography.headlineSmall, color = rm.textPrimary, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun ChoiceCard(text: String, selected: Boolean, onClick: () -> Unit) {
    RmCard(highlight = selected, onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = rm.accent)
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String, onChange: (Float) -> Unit) {
    Column {
        Row { Text(label, style = MaterialTheme.typography.titleSmall, color = rm.textSecondary, modifier = Modifier.weight(1f)); Text("${value.toInt()} $unit", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary) }
        Slider(value, onChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = rm.accent, activeTrackColor = rm.accent, inactiveTrackColor = rm.surfaceHigh))
    }
}

@Serializable
data class OnboardingAiReply(val reply: String, val profile: ProfilePatch, val readyToBuild: Boolean)

@Serializable
data class ProfilePatch(
    val sex: String? = null, val age: Int? = null, val heightCm: Double? = null, val targetWeightKg: Double? = null,
    val goal: String? = null, val priorityRegions: List<String>? = null, val experience: String? = null,
    val trainingDays: List<Int>? = null, val liftingMinutes: Int? = null, val equipment: List<String>? = null,
    val likes: List<String>? = null, val dislikes: List<String>? = null, val limitations: List<String>? = null,
    val physiqueReference: String? = null, val lifestyle: String? = null, val diet: String? = null, val sleepHours: Double? = null,
)

private val patchSchema = S.obj(
    "reply" to S.str("Your next message to the athlete: brief, warm, ask at most 2 questions"),
    "profile" to S.obj(
        "sex" to S.enum(listOf("MALE", "FEMALE", "OTHER", "UNSPECIFIED"), nullable = true), "age" to S.int(nullable = true), "heightCm" to S.num(nullable = true),
        "targetWeightKg" to S.num(nullable = true), "goal" to S.enum(PrimaryGoal.entries.map { it.name }, nullable = true),
        "priorityRegions" to buildNullableArr(), "experience" to S.enum(ExperienceLevel.entries.map { it.name }, nullable = true),
        "trainingDays" to kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("array"), kotlinx.serialization.json.JsonPrimitive("null")))); put("items", kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("integer")) }) },
        "liftingMinutes" to S.int(nullable = true), "equipment" to buildNullableArr(), "likes" to buildNullableArr(), "dislikes" to buildNullableArr(),
        "limitations" to buildNullableArr(), "physiqueReference" to S.str(nullable = true), "lifestyle" to S.str(nullable = true), "diet" to S.str(nullable = true), "sleepHours" to S.num(nullable = true),
        desc = "Everything learned so far (null when unknown)",
    ),
    "readyToBuild" to S.bool("true once goals, schedule, experience and equipment are known"),
)

private fun buildNullableArr() = kotlinx.serialization.json.buildJsonObject {
    put("type", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive("array"), kotlinx.serialization.json.JsonPrimitive("null"))))
    put("items", kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("string")) })
}

private fun OnboardingDraft.merge(p: ProfilePatch): OnboardingDraft {
    val pr = profile
    return copy(
        profile = pr.copy(
            sex = p.sex?.let { runCatching { Sex.valueOf(it) }.getOrNull() } ?: pr.sex,
            birthYear = p.age?.let { LocalDate.now().year - it } ?: pr.birthYear,
            heightCm = p.heightCm ?: pr.heightCm,
            targetWeightMinKg = p.targetWeightKg?.minus(1.5) ?: pr.targetWeightMinKg, targetWeightMaxKg = p.targetWeightKg?.plus(1.5) ?: pr.targetWeightMaxKg,
            goal = p.goal?.let { runCatching { PrimaryGoal.valueOf(it) }.getOrNull() } ?: pr.goal,
            priorityRegions = p.priorityRegions?.mapNotNull { runCatching { BodyRegion.valueOf(it.uppercase()) }.getOrNull() } ?: pr.priorityRegions,
            experience = p.experience?.let { runCatching { ExperienceLevel.valueOf(it) }.getOrNull() } ?: pr.experience,
            availableEquipment = p.equipment?.mapNotNull { runCatching { EquipmentType.valueOf(it.uppercase()) }.getOrNull() }?.takeIf { it.isNotEmpty() } ?: pr.availableEquipment,
            likes = p.likes ?: pr.likes, dislikes = p.dislikes ?: pr.dislikes, limitations = p.limitations ?: pr.limitations,
            physiqueReference = p.physiqueReference ?: pr.physiqueReference, lifestyleNotes = p.lifestyle ?: pr.lifestyleNotes,
            dietNotes = p.diet ?: pr.dietNotes, sleepTargetHours = p.sleepHours ?: pr.sleepTargetHours,
        ),
        days = p.trainingDays?.filter { it in 1..7 }?.takeIf { it.isNotEmpty() } ?: days,
        liftingMinutes = p.liftingMinutes ?: liftingMinutes,
    )
}

@Composable
private fun ConversationalOnboarding(d: OnboardingDraft, onChange: (OnboardingDraft) -> Unit, onGuided: () -> Unit, onGenerate: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val messages by c.reports.thread(THREAD).collectAsState(initial = emptyList())
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var aiOk by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    val state = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) state.animateScrollToItem(messages.size - 1) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.talk_to_coach), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = onGuided) { Text(stringResource(R.string.switch_to_cards), color = rm.accent) }
        }
        LazyColumn(Modifier.weight(1f), state = state, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(if (aiOk) stringResource(R.string.onboarding_chat_intro) else stringResource(R.string.onboarding_chat_needs_key), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            items(messages, key = { it.id }) { m ->
                val mine = m.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(20.dp)).background(if (mine) rm.accent else rm.surfaceRaised).padding(14.dp)) {
                        Text(m.content, color = if (mine) rm.onAccent else rm.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (busy) item { CircularProgressIndicator(Modifier.size(20.dp), color = rm.accent, strokeWidth = 2.dp) }
            error?.let { item { Text(it, color = rm.warning) } }
        }
        if (ready || messages.size >= 6) PrimaryButton(stringResource(R.string.build_programme), onGenerate, Modifier.fillMaxWidth().padding(horizontal = 16.dp), height = 50.dp)
        Row(Modifier.fillMaxWidth().imePadding().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, placeholder = { Text(stringResource(R.string.tell_coach)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp), maxLines = 4, enabled = aiOk)
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), background = rm.accent, tint = rm.onAccent) {
                val text = input.trim(); if (text.isEmpty() || busy || !aiOk) return@RoundIconButton
                input = ""; busy = true; error = null
                scope.launch {
                    c.reports.addMessage(THREAD, "user", text)
                    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
                    val known = MyozaJson.encodeToString(OnboardingDraft.serializer(), d)
                    val history = c.reports.threadMessages(THREAD).takeLast(16).map { AiMessage(it.role, it.content) }
                    val sys = "You are Myoza Coach running a friendly first consultation (in ${CoachContext.languageName(lang)}). Learn: goals & desired physique, experience, measurements, equipment, schedule & available time, preferences, limitations, recovery & sleep, lifestyle, diet, strict requirements, desired coaching autonomy. Ask at most two questions per turn. Never invent numbers. Already known (from the visual form): $known"
                    when (val out = c.ai.run(AiTask.ONBOARDING, sys, history, patchSchema, OnboardingAiReply.serializer(), "onboarding")) {
                        is AiOutcome.Ok -> { c.reports.addMessage(THREAD, "assistant", out.value.reply); onChange(d.merge(out.value.profile)); ready = out.value.readyToBuild }
                        is AiOutcome.Unavailable -> error = c.appContext.getString(R.string.ai_unavailable_x, out.reason.name.lowercase())
                    }
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun Generate(d: OnboardingDraft, onBack: () -> Unit, onDone: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val lang = ExerciseTexts.normalize(Locale.getDefault().toLanguageTag())
    val profile = remember(d) {
        val restDays = if (d.strictRestDays) (1..7).filter { it !in d.days }.map { Constraint(ConstraintKind.REST_DAY, "$it", "Rest day", true) } else emptyList()
        d.profile.copy(constraints = (d.profile.constraints.filter { it.kind != ConstraintKind.REST_DAY } + restDays))
    }
    var programme by remember(d) { mutableStateOf(ProgrammeGenerator.generate(ProgrammeGenerator.Input(d.days, d.liftingMinutes, profile, d.cardio))) }
    var refining by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var aiOk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { aiOk = c.ai.available() }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(stringResource(R.string.your_programme), style = MaterialTheme.typography.headlineMedium, color = rm.textPrimary)
                Text(programme.name, style = MaterialTheme.typography.titleMedium, color = rm.accent)
                Text(programme.schedule.entries.sortedBy { it.key }.joinToString(" · ") { "${CoachContext.dayName(it.key)} ${it.value}" }, style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.textTertiary) }
            }
            items(programme.workouts, key = { it.id }) { w ->
                RmCard {
                    Text("${w.id} · ${w.name}", style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                    Text(stringResource(R.string.est_minutes_x, SessionEstimator.liftingMinutes(w)), style = MaterialTheme.typography.bodySmall, color = rm.textTertiary)
                    w.exercises.forEach { e -> Text("• ${c.texts.text(e.exerciseId, lang)?.shortName ?: e.exerciseId}  ${e.sets}×${e.repMin}–${e.repMax}", style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 3.dp)) }
                }
            }
            if (aiOk) item {
                SecondaryButton(if (refining) stringResource(R.string.thinking) else stringResource(R.string.refine_with_ai), {
                    refining = true
                    scope.launch {
                        val r = ProgrammeAi.design(c, profile, d, programme)
                        r.onSuccess { programme = it; note = c.appContext.getString(R.string.refined_by_ai) }.onFailure { note = it.message }
                        refining = false
                    }
                }, Modifier.fillMaxWidth(), enabled = !refining, icon = Icons.Rounded.AutoAwesome)
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.back), onBack, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.start_with_this), {
                scope.launch {
                    c.scope.async {
                        c.profiles.set(profile)
                        c.programmes.activate(programme, "onboarding", programme.name, "", profile.constraints.filter { it.strict })
                        c.settings.update { it.copy(onboardingComplete = true) }
                        c.today.publishToday()
                    }.await()
                    onDone()
                }
            }, Modifier.weight(2f))
        }
    }
}

@Suppress("unused") private val unusedAlign = TextAlign.Center
