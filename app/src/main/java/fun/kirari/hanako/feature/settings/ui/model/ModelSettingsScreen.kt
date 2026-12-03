package `fun`.kirari.hanako.feature.settings.ui.model

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `fun`.kirari.hanako.core.data.AppSettings
import `fun`.kirari.hanako.core.data.ModelPurpose
import `fun`.kirari.hanako.core.data.displayName
import `fun`.kirari.hanako.core.data.isLocalOcrSelection
import `fun`.kirari.hanako.core.data.modelSelectionFor
import `fun`.kirari.hanako.core.data.resolveModelName
import `fun`.kirari.hanako.core.data.resolveModelProvider
import `fun`.kirari.llm.core.ReasoningSettings
import `fun`.kirari.llm.core.reasoningOptions

@Composable
fun ModelSettingsScreen(
    settings: AppSettings,
    onPickModel: (ModelPurpose) -> Unit,
    onUpdateReasoning: (String, String, ReasoningSettings) -> Unit
) {
    var reasoningTarget by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    val purposes = ModelPurpose.entries
    val reasoningGroups = purposes.mapNotNull { purpose ->
        val provider = settings.resolveModelProvider(purpose) ?: return@mapNotNull null
        val model = settings.resolveModelName(purpose)
        if (model.isBlank()) return@mapNotNull null

        val configured = provider.reasoningByModel[model]
        val options = reasoningOptions(provider.kind, provider.baseUrl, model)
        if (configured == null && options.efforts.isEmpty() && !options.canDisable) return@mapNotNull null
        (provider.id to model) to purpose
    }.groupBy(keySelector = { it.first }, valueTransform = { it.second })

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item("task_models") {
            ModelSettingsGroup(title = "任务模型") {
                purposes.forEachIndexed { index, purpose ->
                    if (index > 0) ModelSettingsDivider()
                    ModelPurposeItem(
                        settings = settings,
                        purpose = purpose,
                        onPick = { onPickModel(purpose) }
                    )
                }
            }
        }

        if (reasoningGroups.isNotEmpty()) {
            item("reasoning") {
                ModelSettingsGroup(title = "思考设置") {
                    reasoningGroups.entries.forEachIndexed { index, (key, tasks) ->
                        if (index > 0) ModelSettingsDivider()
                        val provider = checkNotNull(settings.resolveModelProvider(tasks.first()))
                        val (_, model) = key
                        val usage = tasks.joinToString("、") { it.displayName }
                        ModelSettingsItem(
                            title = model,
                            detail = "${provider.name} · 用于 $usage",
                            status = (provider.reasoningByModel[model] ?: ReasoningSettings()).summaryLabel(),
                            actionLabel = "调整 ${provider.name} 的 $model 思考设置",
                            onClick = { reasoningTarget = key }
                        )
                    }
                }
            }
        }
    }

    val target = reasoningTarget
    val tasks = reasoningGroups[target]
    if (target != null && tasks != null) {
        val (providerId, model) = target
        val provider = checkNotNull(settings.resolveModelProvider(tasks.first()))
        ReasoningSettingsDialog(
            modelName = model,
            providerName = provider.name,
            options = reasoningOptions(provider.kind, provider.baseUrl, model),
            settings = provider.reasoningByModel[model] ?: ReasoningSettings(),
            onDismiss = { reasoningTarget = null },
            onSave = { reasoning ->
                onUpdateReasoning(providerId, model, reasoning)
                reasoningTarget = null
            }
        )
    }
}

@Composable
private fun ModelSettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            content()
        }
    }
}

@Composable
private fun ModelSettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun ModelPurposeItem(settings: AppSettings, purpose: ModelPurpose, onPick: () -> Unit) {
    val provider = settings.resolveModelProvider(purpose)
    val model = settings.resolveModelName(purpose)
    val detail = when {
        settings.modelSelectionFor(purpose).isLocalOcrSelection() -> "本地设备 · $model"
        provider == null -> "未选择"
        model.isBlank() -> provider.name
        else -> "${provider.name} · $model"
    }
    ModelSettingsItem(
        title = "${purpose.displayName}模型",
        detail = detail,
        actionLabel = "选择${purpose.displayName}模型",
        onClick = onPick,
        leadingContent = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = purposeIcon(purpose),
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp).size(20.dp)
                )
            }
        }
    )
}

@Composable
private fun ModelSettingsItem(
    title: String,
    detail: String,
    actionLabel: String,
    onClick: () -> Unit,
    status: String? = null,
    leadingContent: (@Composable () -> Unit)? = null
) {
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        },
        supportingContent = {
            Text(detail, style = MaterialTheme.typography.bodySmall)
        },
        leadingContent = leadingContent,
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                status?.let {
                    Text(
                        it,
                        modifier = Modifier.widthIn(max = 88.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

private fun purposeIcon(purpose: ModelPurpose): ImageVector = when (purpose) {
    ModelPurpose.OCR -> Icons.Outlined.DocumentScanner
    ModelPurpose.TEXT -> Icons.AutoMirrored.Outlined.Chat
    ModelPurpose.VISION -> Icons.Outlined.Image
}
