package app.myoza.phone.ai

import app.myoza.data.settings.AiProvider
import app.myoza.data.settings.AiTier
import app.myoza.domain.ai.Lineup
import app.myoza.domain.ai.ModelRules
import app.myoza.domain.ai.ModelSlot

/** How much judgement a task needs. Drives which model slot it gets. */
enum class Complexity { SIMPLE, NUANCED, COMPLEX }

/** What an AI call is for — drives model selection, effort, token limits and rate guards. */
enum class AiTask(val maxOutputTokens: Int, val hourlyLimit: Int, val complexity: Complexity) {
    /** Short answers, extraction, one-liners: always the cheapest current model. */
    CONNECTION_TEST(60, 20, Complexity.SIMPLE),
    COACH_CHAT(1800, 60, Complexity.SIMPLE),
    ONBOARDING(2500, 60, Complexity.SIMPLE),
    DAILY_BRIEF(1200, 6, Complexity.SIMPLE),
    /** Reading machine/scale photos (+ a quick web lookup of the model's specs). */
    PHOTO_SCAN(3000, 20, Complexity.SIMPLE),
    MODEL_CLASSIFY(1500, 6, Complexity.SIMPLE),

    /** Interpretation with nuance: Economy → balanced model, Max → top model. */
    COACH_CHAT_DEEP(2500, 30, Complexity.NUANCED),
    WORKOUT_REPORT(2500, 12, Complexity.NUANCED),
    WEEKLY_REPORT(4000, 6, Complexity.NUANCED),

    /** Programme design: Economy → balanced model with more thinking, Max → top model with high effort. */
    PROGRAMME_GENERATION(9000, 8, Complexity.COMPLEX),
    PROGRAMME_ADAPTATION(5000, 8, Complexity.COMPLEX),
}

data class Price(val inputPerM: Double, val outputPerM: Double, val cachedPerM: Double = inputPerM / 10)

/**
 * Task → model slot → concrete model. The concrete ids per slot come from [ModelCatalog], which
 * reads each provider's live model list, so new releases are picked up without an app update.
 */
object AiModels {

    fun slotFor(tier: AiTier, complexity: Complexity): ModelSlot = when (complexity) {
        Complexity.SIMPLE -> ModelSlot.CHEAP
        Complexity.NUANCED, Complexity.COMPLEX -> if (tier == AiTier.MAX) ModelSlot.TOP else ModelSlot.MID
    }

    fun effortFor(tier: AiTier, complexity: Complexity): String = when (complexity) {
        Complexity.SIMPLE -> "low"
        Complexity.NUANCED -> if (tier == AiTier.MAX) "medium" else "low"
        Complexity.COMPLEX -> if (tier == AiTier.MAX) "high" else "medium"
    }

    fun modelFor(provider: AiProvider, tier: AiTier, task: AiTask, lineup: Lineup? = ModelRules.defaults[provider.name], overrides: Map<String, String> = emptyMap()): String? {
        val l = lineup ?: return null
        val slot = slotFor(tier, task.complexity)
        val base = l.of(slot)
        return overrides["${provider.name}.${slot.name}"] ?: overrides["${provider.name}.$base"] ?: base
    }

    /** USD per million tokens (standard tier, short context), checked 1 Dec 2026. */
    private val prices = mapOf(
        "gpt-6-luna" to Price(0.10, 0.50, 0.01),
        "gpt-6.1-terra" to Price(1.0, 5.0, 0.05),
        "gpt-6.2-sol" to Price(2.0, 10.0, 0.10),
        "gpt-6.1-sol" to Price(2.0, 10.0, 0.10),
        "gpt-6.2-astra" to Price(8.0, 40.0, 0.40),
        "gpt-6-astra" to Price(10.0, 50.0, 1.0),
        "gpt-5.6-luna" to Price(0.20, 1.20, 0.02),
        "gpt-5.4-mini" to Price(0.25, 2.0, 0.025),
        "claude-haiku-5-5" to Price(0.10, 0.50, 0.01),
        "claude-sonnet-5-5" to Price(2.0, 10.0, 0.10),
        "claude-opus-5-5" to Price(4.0, 20.0, 0.20),
        "claude-fable-5-2" to Price(8.0, 40.0, 0.20),
        "gemini-4-hydrogen" to Price(1.50, 7.50, 0.075),
        "gemini-4-neon" to Price(3.0, 15.0, 0.15),
        "gemini-4-carbon" to Price(4.0, 20.0, 0.20),
        "gemini-4-argon" to Price(4.0, 20.0, 0.20),
        "gemini-3.8-flash" to Price(0.75, 3.75, 0.075),
        "gemini-3.1-pro" to Price(2.0, 12.0, 0.20),
    )

    /** Exact id, else the newest priced model of the same family (e.g. a new "luna"), else a conservative estimate. */
    fun price(model: String): Price {
        prices[model]?.let { return it }
        val fam = ModelRules.familyOf(model)
        if (fam != null) prices.keys.mapNotNull { k -> ModelRules.parseAny(k)?.takeIf { it.family == fam.family && it.provider == fam.provider } }
            .maxWithOrNull(ModelRules.versionOrder)?.let { return prices.getValue(it.id) }
        return Price(5.0, 25.0)
    }

    fun isKnownPrice(model: String) = prices.containsKey(model)

    fun cost(model: String, input: Int, output: Int, cached: Int = 0): Double {
        val p = price(model)
        return ((input - cached).coerceAtLeast(0) * p.inputPerM + cached * p.cachedPerM + output * p.outputPerM) / 1_000_000.0
    }
}
