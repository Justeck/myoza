package app.myoza.data.settings

import kotlinx.serialization.Serializable

@Serializable
/** MYOZA = managed AI through Myoza (subscription allowance / credits); the others are bring-your-own-key. */
enum class AiProvider { OPENAI, ANTHROPIC, GEMINI, NONE, MYOZA }

@Serializable
enum class AiTier { ECONOMY, MAX }

@Serializable
enum class WeightUnit { KG, LB }

@Serializable
data class ReminderSettings(
    val morningPrepEnabled: Boolean = true,
    /** Local time "HH:mm" for the wake/prep card on training days. */
    val prepTime: String = "05:45",
    val departureEnabled: Boolean = true,
    val departureTime: String = "06:20",
    val weighInReminder: Boolean = true,
    val bagChecklist: List<String> = listOf("Towel", "Water bottle", "Shoes", "Lock", "Flip-flops", "Shower kit", "Headphones", "Change of clothes"),
    val weeklyReports: Boolean = true,
    val alarmIntegration: Boolean = false,
    val alarmTime: String = "05:30",
)

@Serializable
data class AppSettings(
    val themeId: String = "ember",
    /** "system" or a BCP-47 tag (en, it, fr, es, de, pt, ru, zh-CN, ar). */
    val uiLanguage: String = "system",
    /** Secondary language for exercise and machine names; "off" hides it. */
    val machineLanguage: String = "off",
    val discreetMode: Boolean = false,
    val repDetection: Boolean = true,
    val units: WeightUnit = WeightUnit.KG,
    val haptics: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** Managed Myoza AI is the default; bring-your-own-key providers remain available. */
    val aiProvider: AiProvider = AiProvider.MYOZA,
    val aiTier: AiTier = AiTier.ECONOMY,
    val aiReports: Boolean = true,
    /** Optional monthly soft limit in USD; null = unlimited. */
    val aiMonthlyLimitUsd: Double? = null,
    val healthConnect: Boolean = false,
    val reminders: ReminderSettings = ReminderSettings(),
    val onboardingComplete: Boolean = false,
    val personalSeedApplied: Boolean = false,
    val weighInBeforeWorkout: Boolean = true,
    val activeScaleProfileId: String? = null,
    val saunaEnabled: Boolean = true,
    val saunaMedicalAck: Boolean = false,
    val showWarmupSuggestions: Boolean = true,
    val reportsConsentHealthData: Boolean = true,
    /** Opt-in: on-device background removal + pose/size/lighting alignment of progress photos. */
    val photoAnalysis: Boolean = false,
    /** Send original templates you create (never history, diary or body data) to the Myoza review queue. Disclosed at sign-up. */
    val shareCreations: Boolean = true,
    /** false = "no-numbers" food mode: log meals and get guidance without calorie counts. */
    val nutritionNumbers: Boolean = true,
    /** Optional food modules the user switched on: DRINKS, FASTING, EATING_OUT, CYCLE (all off by default). */
    val foodModules: Set<String> = emptySet(),
)
