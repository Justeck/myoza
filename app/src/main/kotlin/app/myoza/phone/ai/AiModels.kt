package app.myoza.phone.ai

import app.myoza.data.settings.AiProvider
import app.myoza.data.settings.AiTier

/** What an AI call is for — drives model selection, token limits and rate guards. */
enum class AiTask(val maxOutputTokens: Int, val hourlyLimit: Int) {
    WORKOUT_REPORT(2500, 12),
    WEEKLY_REPORT(4000, 6),
    COACH_CHAT(1800, 60),
    ONBOARDING(2500, 60),
    PROGRAMME_GENERATION(9000, 8),
    PROGRAMME_ADAPTATION(5000, 8),
    CONNECTION_TEST(60, 20),
}

/** Relative capability needed by a task within a tier. */
private enum class Grade { LIGHT, STANDARD, HEAVY }

private fun AiTask.grade(): Grade = when (this) {
    AiTask.CONNECTION_TEST, AiTask.COACH_CHAT, AiTask.ONBOARDING -> Grade.LIGHT
    AiTask.WORKOUT_REPORT, AiTask.WEEKLY_REPORT -> Grade.STANDARD
    AiTask.PROGRAMME_GENERATION, AiTask.PROGRAMME_ADAPTATION -> Grade.HEAVY
}

data class Price(val inputPerM: Double, val outputPerM: Double, val cachedPerM: Double = inputPerM / 10)

/**
 * Model routing. Economy keeps ordinary analysis on fast, inexpensive models and reserves a
 * stronger model for programme design; Max uses the strongest models for analysis too.
 * Model ids can be overridden in settings and are refreshed from each provider's Models API.
 */
object AiModels {

    data class Lineup(val light: String, val standard: String, val heavy: String)

    private val economy = mapOf(
        AiProvider.OPENAI to Lineup("gpt-6-luna", "gpt-6.2-sol", "gpt-6.2-sol"),
        AiProvider.ANTHROPIC to Lineup("claude-haiku-5-5", "claude-haiku-5-5", "claude-sonnet-5-5"),
        AiProvider.GEMINI to Lineup("gemini-3.8-flash", "gemini-3.8-flash", "gemini-3.1-pro"),
    )
    private val max = mapOf(
        AiProvider.OPENAI to Lineup("gpt-6.2-sol", "gpt-6.2-astra", "gpt-6.2-astra"),
        AiProvider.ANTHROPIC to Lineup("claude-sonnet-5-5", "claude-opus-5-5", "claude-opus-5-5"),
        AiProvider.GEMINI to Lineup("gemini-3.8-flash", "gemini-3.1-pro", "gemini-3.1-pro"),
    )

    fun lineup(provider: AiProvider, tier: AiTier): Lineup? = (if (tier == AiTier.MAX) max else economy)[provider]

    fun modelFor(provider: AiProvider, tier: AiTier, task: AiTask, overrides: Map<String, String> = emptyMap()): String? {
        val l = lineup(provider, tier) ?: return null
        val base = when (task.grade()) { Grade.LIGHT -> l.light; Grade.STANDARD -> l.standard; Grade.HEAVY -> l.heavy }
        return overrides["${provider.name}.${tier.name}.${task.grade().name}"] ?: overrides["${provider.name}.$base"] ?: base
    }

    /** USD per million tokens. Unknown models fall back to a conservative estimate. */
    private val prices = mapOf(
        "gpt-6-luna" to Price(0.10, 0.50, 0.01),
        "gpt-6.2-sol" to Price(2.0, 10.0, 0.10),
        "gpt-6.2-astra" to Price(8.0, 40.0, 0.40),
        "gpt-5.4-mini" to Price(0.25, 2.0, 0.025),
        "claude-haiku-5-5" to Price(0.10, 0.50, 0.01),
        "claude-sonnet-5-5" to Price(2.0, 10.0, 0.10),
        "claude-opus-5-5" to Price(4.0, 20.0, 0.20),
        "gemini-3.8-flash" to Price(0.75, 3.75, 0.075),
        "gemini-3.1-pro" to Price(2.0, 12.0, 0.20),
    )

    fun price(model: String): Price = prices[model] ?: prices.entries.firstOrNull { model.startsWith(it.key) }?.value ?: Price(5.0, 25.0)
    fun isKnownPrice(model: String) = prices.containsKey(model) || prices.keys.any { model.startsWith(it) }

    fun cost(model: String, input: Int, output: Int, cached: Int = 0): Double {
        val p = price(model)
        return ((input - cached).coerceAtLeast(0) * p.inputPerM + cached * p.cachedPerM + output * p.outputPerM) / 1_000_000.0
    }
}
