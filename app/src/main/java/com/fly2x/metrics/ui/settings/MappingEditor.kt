package com.fly2x.metrics.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fly2x.metrics.data.apps.InstalledApp
import com.fly2x.metrics.data.settings.DefaultMappings
import com.fly2x.metrics.data.settings.MetricInfo
import com.fly2x.metrics.data.settings.PackageMetricMapping
import com.fly2x.metrics.ui.components.GlassCard
import com.fly2x.metrics.ui.theme.Fly2xColors

/**
 * 包名 → 指标 key 映射编辑。
 *
 * 两列都提供下拉菜单：只列出「已经存在但当前没有被其它行使用」的应用与网站指标，
 * 同时保留手动输入能力（例如通过 adb 查到、但没有桌面图标的包名）。
 */
@Composable
fun MappingEditor(
    mappings: List<PackageMetricMapping>,
    squatsMetricKey: String,
    pushUpsMetricKey: String,
    knownMetricKeys: Set<String>,
    installedApps: List<InstalledApp>,
    availableMetrics: List<MetricInfo>,
    onUpdate: (Int, PackageMetricMapping) -> Unit,
    onWorkoutKeyChange: (WorkoutMetricKeyKind, String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onRestoreDefaults: () -> Unit,
) {
    val usedPackages = mappings.map { it.packageName.trim() }.filter { it.isNotEmpty() }.toSet()
    val usedKeys = mappings.map { it.metricKey.trim() }.filter { it.isNotEmpty() }.toSet()

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "包名 → 指标映射",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "点右侧箭头从已安装应用 / 网站指标中选择（只显示未使用的），也可以手动输入",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        mappings.forEachIndexed { index, mapping ->
            if (index > 0) Spacer(Modifier.height(10.dp))
            MappingRow(
                mapping = mapping,
                knownMetricKeys = knownMetricKeys,
                packageOptions = buildPackageOptions(
                    used = usedPackages,
                    current = mapping.packageName,
                    installedApps = installedApps,
                ),
                metricOptions = buildMetricOptions(
                    available = availableMetrics,
                    used = usedKeys,
                    current = mapping.metricKey,
                ),
                onChange = { onUpdate(index, it) },
                onRemove = { onRemove(index) },
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "锻炼指标字段",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "深蹲、俯卧撑上传时使用的服务器指标 key；请先在服务器上创建对应指标",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        WorkoutKeyField(
            label = "深蹲指标 key",
            value = squatsMetricKey,
            knownMetricKeys = knownMetricKeys,
            availableMetrics = availableMetrics,
            onValueChange = { onWorkoutKeyChange(WorkoutMetricKeyKind.SQUATS, it) },
        )
        Spacer(Modifier.height(10.dp))
        WorkoutKeyField(
            label = "俯卧撑指标 key",
            value = pushUpsMetricKey,
            knownMetricKeys = knownMetricKeys,
            availableMetrics = availableMetrics,
            onValueChange = { onWorkoutKeyChange(WorkoutMetricKeyKind.PUSH_UPS, it) },
        )

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onAdd, shape = RoundedCornerShape(14.dp)) {
                Text("新增映射")
            }
            TextButton(onClick = onRestoreDefaults) {
                Text("恢复默认")
            }
        }
    }
}

@Composable
private fun WorkoutKeyField(
    label: String,
    value: String,
    knownMetricKeys: Set<String>,
    availableMetrics: List<MetricInfo>,
    onValueChange: (String) -> Unit,
) {
    val keyMissing = value.isNotBlank() &&
        knownMetricKeys.isNotEmpty() &&
        value !in knownMetricKeys
    val options = availableMetrics
        .filter { it.type != "text" }
        .sortedBy { it.name }
        .map { PickerOption(value = it.key, title = it.name, subtitle = it.key) }

    PickerField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        options = options,
        emptyHint = "没有可用指标（可先点「测试连接」刷新指标列表）",
        isError = keyMissing,
        supportingText = if (keyMissing) {
            { Text("服务器缓存里没有这个 key，上传时会跳过") }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
        onPicked = { onValueChange(it.value) },
    )
}

@Composable
private fun MappingRow(
    mapping: PackageMetricMapping,
    knownMetricKeys: Set<String>,
    packageOptions: List<PickerOption>,
    metricOptions: List<PickerOption>,
    onChange: (PackageMetricMapping) -> Unit,
    onRemove: () -> Unit,
) {
    val keyMissing = mapping.metricKey.isNotBlank() &&
        knownMetricKeys.isNotEmpty() &&
        mapping.metricKey !in knownMetricKeys

    val metricErrorText: (@Composable () -> Unit)? = if (keyMissing) {
        { Text("服务器缓存里没有这个 key，上传时会跳过") }
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(
                width = 1.dp,
                color = if (keyMissing) Fly2xColors.Danger.copy(alpha = 0.5f) else Color.Transparent,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = mapping.label,
                onValueChange = { onChange(mapping.copy(label = it)) },
                label = { Text("名称") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
            Switch(
                checked = mapping.enabled,
                onCheckedChange = { onChange(mapping.copy(enabled = it)) },
            )
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = Fly2xColors.Danger,
                )
            }
        }

        PickerField(
            value = mapping.packageName,
            onValueChange = { onChange(mapping.copy(packageName = it)) },
            label = "应用包名",
            options = packageOptions,
            emptyHint = "没有未使用的应用（可手动输入包名）",
            modifier = Modifier.fillMaxWidth(),
            onPicked = { option ->
                onChange(
                    mapping.copy(
                        packageName = option.value,
                        label = if (mapping.label.isBlank()) {
                            option.title.substringBefore("（")
                        } else {
                            mapping.label
                        },
                    ),
                )
            },
        )

        PickerField(
            value = mapping.metricKey,
            onValueChange = { onChange(mapping.copy(metricKey = it)) },
            label = "网站指标",
            options = metricOptions,
            emptyHint = if (metricOptions.isEmpty()) {
                "没有未使用的指标（可先点「测试连接」同步指标列表）"
            } else {
                "没有可选指标"
            },
            isError = keyMissing,
            supportingText = metricErrorText,
            modifier = Modifier.fillMaxWidth(),
            onPicked = { option -> onChange(mapping.copy(metricKey = option.value)) },
        )
    }
}

private data class PickerOption(
    val value: String,
    val title: String,
    val subtitle: String? = null,
)

private fun buildPackageOptions(
    used: Set<String>,
    current: String,
    installedApps: List<InstalledApp>,
): List<PickerOption> {
    val total = PickerOption(
        value = DefaultMappings.SCREEN_TOTAL_PACKAGE,
        title = "屏幕总时长",
        subtitle = "所有应用前台时长合计（伪包名）",
    )
    val apps = installedApps.map { app ->
        PickerOption(
            value = app.packageName,
            title = app.label,
            subtitle = app.packageName,
        )
    }
    return (listOf(total) + apps).filter { it.value == current || it.value !in used }
}

private fun buildMetricOptions(
    available: List<MetricInfo>,
    used: Set<String>,
    current: String,
): List<PickerOption> = available
    .filter { it.type != "text" }
    // 屏幕类指标排前面，其余按名称排序
    .sortedWith(compareBy({ !it.key.startsWith("screen") }, { it.name }))
    .map { metric ->
        PickerOption(
            value = metric.key,
            title = metric.name,
            subtitle = if (metric.unit.isBlank()) metric.key else "${metric.key} · ${metric.unit}",
        )
    }
    .filter { it.value == current || it.value !in used }

@Composable
private fun PickerField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    options: List<PickerOption>,
    emptyHint: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    onPicked: (PickerOption) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            isError = isError,
            supportingText = supportingText,
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "选择$label",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(max = 340.dp),
        ) {
            if (options.isEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = emptyHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    enabled = false,
                    onClick = { expanded = false },
                )
            } else {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (option.subtitle != null) {
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onPicked(option)
                        },
                    )
                }
            }
        }
    }
}
