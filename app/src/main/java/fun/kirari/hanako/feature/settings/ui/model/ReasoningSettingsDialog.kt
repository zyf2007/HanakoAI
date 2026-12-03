package `fun`.kirari.hanako.feature.settings.ui.model

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import `fun`.kirari.llm.core.ReasoningEffort
import `fun`.kirari.llm.core.ReasoningOptions
import `fun`.kirari.llm.core.ReasoningSettings
import `fun`.kirari.llm.core.ThinkingMode

@Composable
internal fun ReasoningSettingsDialog(
    modelName: String,
    providerName: String,
    options: ReasoningOptions,
    settings: ReasoningSettings,
    onDismiss: () -> Unit,
    onSave: (ReasoningSettings) -> Unit
) {
    val modes = buildList {
        add(ThinkingMode.DEFAULT)
        if (options.efforts.isNotEmpty()) add(ThinkingMode.ENABLED)
        if (options.canDisable) add(ThinkingMode.DISABLED)
    }
    var mode by remember(settings, options) {
        mutableStateOf(settings.mode.takeIf { it in modes } ?: ThinkingMode.DEFAULT)
    }
    var effort by remember(settings, options) {
        mutableStateOf(settings.effort?.takeIf { it in options.efforts } ?: options.defaultEffort)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("思考设置") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("$providerName · $modelName", style = MaterialTheme.typography.titleSmall)
                Text("设置按提供方和模型保存。实际可用选项取决于服务端模型。")
                Column(Modifier.selectableGroup()) {
                    modes.forEach { choice ->
                        ReasoningOption(choice.label(), mode == choice) { mode = choice }
                    }
                }
                if (mode == ThinkingMode.ENABLED) {
                    Text("推理强度", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        options.efforts.forEach { choice ->
                            ReasoningOption(choice.label(), effort == choice) { effort = choice }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(ReasoningSettings(mode, effort.takeIf { mode == ThinkingMode.ENABLED }))
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun ReasoningOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}

internal fun ReasoningSettings.summaryLabel(): String = when (mode) {
    ThinkingMode.DEFAULT -> "服务端默认"
    ThinkingMode.ENABLED -> effort?.let { "开启 · ${it.shortLabel()}" } ?: "开启"
    ThinkingMode.DISABLED -> "已关闭"
}

private fun ThinkingMode.label(): String = when (this) {
    ThinkingMode.DEFAULT -> "服务端默认"
    ThinkingMode.ENABLED -> "开启思考"
    ThinkingMode.DISABLED -> "关闭思考"
}

private fun ReasoningEffort.label(): String = "${shortLabel()}（${name.lowercase()}）"

private fun ReasoningEffort.shortLabel(): String = when (this) {
    ReasoningEffort.MINIMAL -> "最低"
    ReasoningEffort.LOW -> "低"
    ReasoningEffort.MEDIUM -> "中"
    ReasoningEffort.HIGH -> "高"
    ReasoningEffort.XHIGH -> "很高"
    ReasoningEffort.MAX -> "最高"
}
