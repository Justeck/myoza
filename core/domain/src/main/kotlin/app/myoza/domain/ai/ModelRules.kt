package app.myoza.domain.ai

import kotlinx.serialization.Serializable

/** Capability/price slot a model fills for a provider. */
enum class ModelSlot { CHEAP, MID, TOP }

/** The concrete model ids currently used for each slot of one provider. */
@Serializable
data class Lineup(
    val cheap: String,
    val mid: String,
    val top: String,
    /** When the provider's live model list was last read (0 = bundled defaults). */
    val checkedAt: Long = 0,
    /** "live" (from the provider's model list) or "default". */
    val source: String = "default",
) {
    fun of(slot: ModelSlot) = when (slot) { ModelSlot.CHEAP -> cheap; ModelSlot.MID -> mid; ModelSlot.TOP -> top }
}

/**
 * Deterministic model discovery. Each provider names its models "<generation>-<family>" (or the
 * reverse for Claude); a family keeps its role across generations (Luna/Haiku/Hydrogen are the
 * cheap line, Astra/Fable/Carbon the top line). For every slot we pick the newest release of any
 * family that fills it, so when a provider ships "gemini-4.5-hydrogen" or "gpt-7-luna" the app
 * switches automatically. Families never seen before are classified once by the cheapest model
 * (see the app's ModelCatalog) and passed in as [extraFamilies].
 */
object ModelRules {
    const val OPENAI = "OPENAI"
    const val ANTHROPIC = "ANTHROPIC"
    const val GEMINI = "GEMINI"

    data class Parsed(val provider: String, val id: String, val family: String, val version: List<Int>)

    /** family → slot (null = valid model, but never chosen because another family dominates it). */
    private val families: Map<String, Map<String, ModelSlot?>> = mapOf(
        OPENAI to mapOf(
            "luna" to ModelSlot.CHEAP, "nano" to ModelSlot.CHEAP,
            "terra" to null, "mini" to null,
            "sol" to ModelSlot.MID,
            "astra" to ModelSlot.TOP,
        ),
        ANTHROPIC to mapOf(
            "haiku" to ModelSlot.CHEAP,
            "sonnet" to ModelSlot.MID,
            "opus" to null,
            "fable" to ModelSlot.TOP,
        ),
        GEMINI to mapOf(
            "hydrogen" to ModelSlot.CHEAP, "flash-lite" to ModelSlot.CHEAP,
            "neon" to ModelSlot.MID, "flash" to ModelSlot.MID,
            "argon" to null,
            "carbon" to ModelSlot.TOP, "pro" to ModelSlot.TOP,
        ),
    )

    /** Variants that are not general-purpose text models (or need special access / pricing). */
    private val excluded: Map<String, Set<String>> = mapOf(
        OPENAI to setOf("pro", "cyber", "rosalind", "codex", "chat", "audio", "realtime", "search", "transcribe", "tts", "image", "latest", "preview", "oss", "deep", "instant"),
        ANTHROPIC to setOf("mythos"),
        GEMINI to setOf("embedding", "tts", "image", "live", "aqa", "exp", "preview", "latest", "thinking", "robotics", "computer", "audio", "native"),
    )

    val defaults: Map<String, Lineup> = mapOf(
        OPENAI to Lineup("gpt-6-luna", "gpt-6.2-sol", "gpt-6.2-astra"),
        ANTHROPIC to Lineup("claude-haiku-5-5", "claude-sonnet-5-5", "claude-fable-5-2"),
        GEMINI to Lineup("gemini-4-hydrogen", "gemini-4-neon", "gemini-4-carbon"),
    )

    private val openAiRe = Regex("""^gpt-(\d+(?:\.\d+)*)-([a-z]+)$""")
    private val claudeRe = Regex("""^claude-([a-z]+)-(\d{1,2})(?:-(\d{1,2}))?$""")
    private val geminiRe = Regex("""^gemini-(\d+(?:\.\d+)*)-([a-z]+(?:-lite)?)$""")

    /** Parses a general-purpose model id of [provider] (known or unknown family); null for variants/snapshots. */
    fun parse(provider: String, id: String): Parsed? {
        val p = when (provider) {
            OPENAI -> openAiRe.matchEntire(id)?.let { m -> Parsed(provider, id, m.groupValues[2], m.groupValues[1].split('.').map(String::toInt)) }
            ANTHROPIC -> claudeRe.matchEntire(id)?.let { m -> Parsed(provider, id, m.groupValues[1], listOfNotNull(m.groupValues[2].toInt(), m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt())) }
            GEMINI -> geminiRe.matchEntire(id)?.let { m -> Parsed(provider, id, m.groupValues[2], m.groupValues[1].split('.').map(String::toInt)) }
            else -> null
        } ?: return null
        if (excluded[provider].orEmpty().any { p.family == it || p.family.startsWith("$it-") }) return null
        return p
    }

    /** Parses an id of any provider. */
    fun parseAny(id: String): Parsed? = listOf(OPENAI, ANTHROPIC, GEMINI).firstNotNullOfOrNull { parse(it, id) }

    fun familyOf(id: String): Parsed? = parseAny(id)

    fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }

    val versionOrder: Comparator<Parsed> = Comparator { a, b -> compareVersions(a.version, b.version).takeIf { it != 0 } ?: b.id.compareTo(a.id) }

    fun isKnownFamily(provider: String, family: String) = families[provider]?.containsKey(family) == true

    fun slotOf(provider: String, family: String, extraFamilies: Map<String, ModelSlot?> = emptyMap()): ModelSlot? =
        families[provider]?.get(family) ?: extraFamilies[family]

    /**
     * Families in [ids] that the rules don't know yet and that are at least as new as the newest
     * known release — the only ones worth asking a model about.
     */
    fun unknownFamilies(provider: String, ids: Collection<String>, alreadyClassified: Set<String> = emptySet()): Map<String, String> {
        val parsed = ids.mapNotNull { parse(provider, it) }
        val newestKnown = parsed.filter { isKnownFamily(provider, it.family) }.maxWithOrNull(versionOrder)
        return parsed.filter { !isKnownFamily(provider, it.family) && it.family !in alreadyClassified }
            .filter { newestKnown == null || compareVersions(it.version, newestKnown.version) >= 0 }
            .groupBy { it.family }
            .mapValues { (_, v) -> v.maxWith(versionOrder).id }
    }

    /** Picks the newest model for each slot from a provider's live list; slots with no candidate keep [fallback]. */
    fun resolve(provider: String, ids: Collection<String>, extraFamilies: Map<String, ModelSlot?> = emptyMap(), fallback: Lineup? = defaults[provider], now: Long = 0): Lineup? {
        val parsed = ids.mapNotNull { parse(provider, it) }
        fun best(slot: ModelSlot) = parsed.filter { slotOf(provider, it.family, extraFamilies) == slot }.maxWithOrNull(versionOrder)?.id
        val cheap = best(ModelSlot.CHEAP) ?: fallback?.cheap ?: return null
        val top = best(ModelSlot.TOP) ?: fallback?.top ?: return null
        val mid = best(ModelSlot.MID) ?: fallback?.mid ?: top
        return Lineup(cheap, mid, top, checkedAt = now, source = if (parsed.isEmpty()) "default" else "live")
    }
}
