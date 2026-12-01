package app.myoza.domain

import app.myoza.domain.ai.ModelRules
import app.myoza.domain.ai.ModelRules.ANTHROPIC
import app.myoza.domain.ai.ModelRules.GEMINI
import app.myoza.domain.ai.ModelRules.OPENAI
import app.myoza.domain.ai.ModelSlot
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ModelRulesTest {

    private val gemini = listOf(
        "gemini-2.5-flash", "gemini-2.5-pro", "gemini-3.1-pro", "gemini-3.8-flash", "gemini-3.8-flash-lite", "gemini-3.8-flash-preview-09-2026",
        "gemini-4-hydrogen", "gemini-4-neon", "gemini-4-carbon", "gemini-4-argon", "gemini-4-carbon-preview", "gemini-embedding-002", "gemini-4-neon-tts",
    )
    private val openai = listOf(
        "gpt-5.4-mini", "gpt-5.4-nano", "gpt-5.6-luna", "gpt-5.6-sol", "gpt-5.6-terra", "gpt-6-luna", "gpt-6-sol", "gpt-6.1-sol", "gpt-6.2-sol",
        "gpt-6-astra", "gpt-6.2-astra", "gpt-6.1-terra", "gpt-6-cyber", "gpt-6.2-astra-healthcare", "gpt-6.2-sol-2026-10-01", "text-embedding-4", "gpt-6-pro",
    )
    private val claude = listOf(
        "claude-haiku-4-5-20251001", "claude-haiku-4-5", "claude-haiku-5-5", "claude-sonnet-4-6", "claude-sonnet-5", "claude-sonnet-5-5",
        "claude-opus-4-8", "claude-opus-5", "claude-opus-5-5", "claude-fable-5", "claude-fable-5-1", "claude-fable-5-2", "claude-mythos-5-2",
    )

    @Test fun geminiPicksGemini4Elements() {
        val l = ModelRules.resolve(GEMINI, gemini)!!
        assertThat(l.cheap).isEqualTo("gemini-4-hydrogen")
        assertThat(l.mid).isEqualTo("gemini-4-neon")
        assertThat(l.top).isEqualTo("gemini-4-carbon")
        assertThat(l.source).isEqualTo("live")
    }

    @Test fun openAiPicksNewestPerLineAndSkipsVariants() {
        val l = ModelRules.resolve(OPENAI, openai)!!
        assertThat(l.cheap).isEqualTo("gpt-6-luna")
        assertThat(l.mid).isEqualTo("gpt-6.2-sol")
        assertThat(l.top).isEqualTo("gpt-6.2-astra")
    }

    @Test fun claudePicksHaikuSonnetFableNotMythos() {
        val l = ModelRules.resolve(ANTHROPIC, claude)!!
        assertThat(l.cheap).isEqualTo("claude-haiku-5-5")
        assertThat(l.mid).isEqualTo("claude-sonnet-5-5")
        assertThat(l.top).isEqualTo("claude-fable-5-2")
    }

    @Test fun newerGenerationOfKnownFamilyIsAdoptedAutomatically() {
        val l = ModelRules.resolve(GEMINI, gemini + "gemini-4.5-hydrogen" + "gemini-5-carbon")!!
        assertThat(l.cheap).isEqualTo("gemini-4.5-hydrogen")
        assertThat(l.top).isEqualTo("gemini-5-carbon")
        assertThat(ModelRules.resolve(OPENAI, openai + "gpt-7-luna")!!.cheap).isEqualTo("gpt-7-luna")
        assertThat(ModelRules.resolve(ANTHROPIC, claude + "claude-haiku-6")!!.cheap).isEqualTo("claude-haiku-6")
    }

    @Test fun unknownNewFamiliesAreReportedAndUsableOnceClassified() {
        val ids = gemini + "gemini-5-oxygen" + "gemini-5-xenon"
        val unknown = ModelRules.unknownFamilies(GEMINI, ids)
        assertThat(unknown.keys).containsExactly("oxygen", "xenon")
        // Old unknown families (older than the newest known release) are not worth asking about.
        assertThat(ModelRules.unknownFamilies(GEMINI, gemini + "gemini-2-ultra")).isEmpty()
        val l = ModelRules.resolve(GEMINI, ids, mapOf("oxygen" to ModelSlot.CHEAP, "xenon" to ModelSlot.TOP))!!
        assertThat(l.cheap).isEqualTo("gemini-5-oxygen")
        assertThat(l.mid).isEqualTo("gemini-4-neon")
        assertThat(l.top).isEqualTo("gemini-5-xenon")
        assertThat(ModelRules.unknownFamilies(GEMINI, ids, setOf("oxygen", "xenon"))).isEmpty()
    }

    @Test fun emptyOrUnparseableListFallsBackToDefaults() {
        val l = ModelRules.resolve(GEMINI, listOf("text-bison-001"))!!
        assertThat(l).isEqualTo(ModelRules.defaults[GEMINI]!!.copy(checkedAt = 0, source = "default"))
        assertThat(ModelRules.parse(OPENAI, "gpt-6.2-sol-2026-10-01")).isNull()
        assertThat(ModelRules.parse(ANTHROPIC, "claude-haiku-4-5-20251001")).isNull()
        assertThat(ModelRules.parse(GEMINI, "gemini-3.8-flash-lite")!!.family).isEqualTo("flash-lite")
    }
}
