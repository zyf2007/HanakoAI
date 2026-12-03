package `fun`.kirari.llm.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Serializable
enum class ThinkingMode { DEFAULT, ENABLED, DISABLED }

@Serializable
enum class ReasoningEffort { MINIMAL, LOW, MEDIUM, HIGH, XHIGH, MAX }

@Serializable
data class ReasoningSettings(
    val mode: ThinkingMode = ThinkingMode.DEFAULT,
    val effort: ReasoningEffort? = null
)

data class ReasoningOptions(
    val efforts: List<ReasoningEffort>,
    val defaultEffort: ReasoningEffort,
    val canDisable: Boolean
)

private val standard = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH)
private val claudeVersion = Regex("^claude-(?:opus|sonnet|haiku|fable|mythos)-(\\d+)(?:-(\\d))?(?:-|$)")

internal fun String.isDeepSeekEndpoint() = toHttpUrlOrNull()?.host == "api.deepseek.com"

fun reasoningOptions(kind: ProviderKind, baseUrl: String, model: String): ReasoningOptions {
    val modelId = model.lowercase().removePrefix("models/")
    if (baseUrl.isDeepSeekEndpoint()) {
        return ReasoningOptions(
            listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.MAX),
            ReasoningEffort.HIGH,
            canDisable = true
        )
    }
    return when (kind) {
        ProviderKind.OPENAI_COMPATIBLE, ProviderKind.OPENAI_RESPONSES, ProviderKind.KIRARI_NETWORK ->
            ReasoningOptions(
                ReasoningEffort.entries,
                ReasoningEffort.MEDIUM,
                canDisable = !modelId.startsWith("gpt-6") && !modelId.startsWith("o1") &&
                    !modelId.startsWith("o3") && !modelId.startsWith("o4")
            )

        ProviderKind.ANTHROPIC -> ReasoningOptions(
            if (usesClaudeAdaptiveThinking(modelId)) standard + listOf(ReasoningEffort.XHIGH, ReasoningEffort.MAX) else standard,
            ReasoningEffort.HIGH,
            canDisable = !modelId.startsWith("claude-fable-") && !modelId.startsWith("claude-mythos-") &&
                !modelId.startsWith("claude-opus-5") && !modelId.startsWith("claude-sonnet-5-5")
        )

        ProviderKind.GOOGLE -> ReasoningOptions(
            when {
                modelId.startsWith("gemini-2.5") -> standard
                modelId.startsWith("gemini-3") && modelId.contains("-pro") -> listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)
                modelId.startsWith("gemini-4-neon") || modelId.startsWith("gemini-4-hydrogen") -> standard + ReasoningEffort.XHIGH
                modelId.startsWith("gemini-4") || modelId.startsWith("gemini-3.8") -> standard
                modelId.startsWith("gemini-3") -> listOf(ReasoningEffort.MINIMAL) + standard
                else -> emptyList()
            },
            ReasoningEffort.HIGH,
            canDisable = modelId.startsWith("gemini-2.5") && !modelId.contains("-pro")
        )
    }
}

private fun usesClaudeAdaptiveThinking(model: String): Boolean {
    val version = claudeVersion.find(model)?.groupValues ?: return false
    val major = version[1].toIntOrNull() ?: return false
    val minor = version[2].toIntOrNull() ?: 0
    return major >= 5 || (major == 4 && minor >= 6)
}

internal fun JsonObjectBuilder.putReasoningSettings(request: StreamRequest) {
    val settings = request.reasoning
    if (settings.mode == ThinkingMode.DEFAULT) return

    val provider = request.provider
    val options = reasoningOptions(provider.kind, provider.baseUrl, request.model)
    val enabled = settings.mode == ThinkingMode.ENABLED
    val effort = settings.effort ?: options.defaultEffort
    require(if (enabled) effort in options.efforts else options.canDisable) {
        "当前模型不支持所选思考设置，请在模型设置中调整"
    }
    val effortValue = if (enabled) effort.name.lowercase() else "none"
    val isDeepSeek = provider.baseUrl.isDeepSeekEndpoint()

    when (provider.kind) {
        ProviderKind.OPENAI_COMPATIBLE, ProviderKind.KIRARI_NETWORK -> {
            if (isDeepSeek) {
                putJsonObject("thinking") { put("type", if (enabled) "enabled" else "disabled") }
                if (enabled) put("reasoning_effort", effortValue)
            } else {
                put("reasoning_effort", effortValue)
            }
        }

        ProviderKind.OPENAI_RESPONSES -> putJsonObject("reasoning") { put("effort", effortValue) }

        ProviderKind.ANTHROPIC -> {
            val adaptive = usesClaudeAdaptiveThinking(request.model.lowercase())
            when {
                !enabled -> putJsonObject("thinking") { put("type", "disabled") }
                isDeepSeek || adaptive -> {
                    putJsonObject("thinking") { put("type", if (isDeepSeek) "enabled" else "adaptive") }
                    putJsonObject("output_config") { put("effort", effortValue) }
                }
                else -> {
                    val budget = effort.tokenBudget()
                    put("max_tokens", budget + 4096)
                    putJsonObject("thinking") {
                        put("type", "enabled")
                        put("budget_tokens", budget)
                    }
                }
            }
        }

        ProviderKind.GOOGLE -> putJsonObject("generationConfig") {
            putJsonObject("thinkingConfig") {
                if (request.model.lowercase().removePrefix("models/").startsWith("gemini-2.5")) {
                    put("thinkingBudget", if (enabled) effort.tokenBudget() else 0)
                } else {
                    put("thinkingLevel", effortValue.uppercase())
                }
            }
        }
    }
}

private fun ReasoningEffort.tokenBudget(): Int = when (this) {
    ReasoningEffort.LOW -> 1024
    ReasoningEffort.MEDIUM -> 4096
    ReasoningEffort.HIGH -> 8192
    else -> error("Unsupported thinking budget: $this")
}
