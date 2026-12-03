package `fun`.kirari.llm.core

import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReasoningSettingsTest {
    @Test
    fun defaultLeavesEachProvidersPayloadUntouched() {
        for (kind in ProviderKind.entries) {
            assertEquals("{}", payload(kind, ReasoningSettings()))
        }
    }

    @Test
    fun deepSeekUsesIndependentThinkingSwitchAndEffort() {
        val endpoint = "https://api.deepseek.com/v1"
        assertEquals(
            """{"thinking":{"type":"enabled"},"reasoning_effort":"max"}""",
            payload(ProviderKind.OPENAI_COMPATIBLE, enabled(ReasoningEffort.MAX), endpoint, "deepseek-flash")
        )
        assertEquals(
            """{"thinking":{"type":"disabled"}}""",
            payload(ProviderKind.OPENAI_COMPATIBLE, ReasoningSettings(ThinkingMode.DISABLED), endpoint, "deepseek-flash")
        )
    }

    @Test
    fun otherProvidersUseTheirOwnReasoningFields() {
        assertEquals(
            """{"reasoning_effort":"low"}""",
            payload(ProviderKind.OPENAI_COMPATIBLE, enabled(ReasoningEffort.LOW))
        )
        assertEquals(
            """{"reasoning":{"effort":"none"}}""",
            payload(ProviderKind.OPENAI_RESPONSES, ReasoningSettings(ThinkingMode.DISABLED))
        )
        assertEquals(
            """{"thinking":{"type":"adaptive"},"output_config":{"effort":"high"}}""",
            payload(ProviderKind.ANTHROPIC, enabled(ReasoningEffort.HIGH), model = "claude-sonnet-4-6")
        )
        assertEquals(
            """{"max_tokens":8192,"thinking":{"type":"enabled","budget_tokens":4096}}""",
            payload(ProviderKind.ANTHROPIC, enabled(ReasoningEffort.MEDIUM), model = "claude-sonnet-4-5")
        )
        assertEquals(
            """{"generationConfig":{"thinkingConfig":{"thinkingBudget":0}}}""",
            payload(ProviderKind.GOOGLE, ReasoningSettings(ThinkingMode.DISABLED), model = "gemini-2.5-flash")
        )
        assertEquals(
            """{"generationConfig":{"thinkingConfig":{"thinkingLevel":"LOW"}}}""",
            payload(ProviderKind.GOOGLE, enabled(ReasoningEffort.LOW), model = "gemini-3-pro-preview")
        )
        assertFalse(reasoningOptions(ProviderKind.GOOGLE, "https://example.com", "gemini-3-pro-preview").canDisable)
    }

    private fun enabled(effort: ReasoningEffort) = ReasoningSettings(ThinkingMode.ENABLED, effort)

    private fun payload(
        kind: ProviderKind,
        reasoning: ReasoningSettings,
        endpoint: String = "https://example.com",
        model: String = "test-model"
    ): String = buildJsonObject {
        putReasoningSettings(StreamRequest(
            provider = ProviderConfig(kind, endpoint),
            model = model,
            firstDeltaTimeoutMillis = 1_000,
            trustAllHttpsCertificates = false,
            reasoning = reasoning
        ))
    }.toString()
}
