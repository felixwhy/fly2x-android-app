package com.fly2x.metrics.ui.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.fly2x.metrics.data.settings.PackageMetricMapping
import com.fly2x.metrics.ui.components.GlassCard
import com.fly2x.metrics.ui.components.PrimaryActionButton
import com.fly2x.metrics.ui.components.StatusPill
import com.fly2x.metrics.ui.components.StatusTone
import com.fly2x.metrics.ui.theme.Fly2xColors
import com.fly2x.metrics.util.PermissionUtils

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBaseUrlChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onToggleShowToken: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onUpdateMapping: (Int, PackageMetricMapping) -> Unit,
    onAddMapping: () -> Unit,
    onRemoveMapping: (Int) -> Unit,
    onRestoreDefaults: () -> Unit,
    onWorkoutKeyChange: (WorkoutMetricKeyKind, String) -> Unit,
    onSave: () -> Unit,
    onTestConnection: () -> Unit,
    onCheckNow: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LifecycleResumeEffect(Unit) {
        onRefreshPermissions()
        onPauseOrDispose { }
    }

    LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "设置",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "服务连接、权限与采集映射",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onSave, enabled = state.dirty && !state.saving) {
                        Text(if (state.saving) "保存中…" else "保存")
                    }
                }
            }

            if (state.message != null) {
                item {
                    Banner(
                        text = state.message,
                        isError = state.messageIsError,
                        onDismiss = onDismissMessage,
                    )
                }
            }

            item {
                GlassCard {
                    Text(
                        text = "服务连接",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.baseUrl,
                        onValueChange = onBaseUrlChange,
                        label = { Text("服务地址") },
                        placeholder = { Text("https://fly2x.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.token,
                        onValueChange = onTokenChange,
                        label = { Text("API Token") },
                        singleLine = true,
                        visualTransformation = if (state.showToken) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onToggleShowToken) {
                            Text(if (state.showToken) "隐藏 Token" else "显示 Token")
                        }
                    }
                    Text(
                        text = "在网站「个人资料 → API 令牌」创建，勾选 life:read + life:write，建议选择永不过期。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onTestConnection,
                        enabled = !state.testing,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (state.testing) "测试中…" else "测试连接")
                    }
                    state.testResult?.let { result ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = result.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (result.ok) Fly2xColors.Success else Fly2xColors.Danger,
                        )
                    }
                }
            }

            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "自动补传",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "每天 08:00 后首次打开 App 时，检查服务器昨日数据并只补传缺失项，不覆盖已有记录。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = state.autoCheckEnabled,
                            onCheckedChange = onToggleAutoCheck,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.lastAutoCheckText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onCheckNow,
                        enabled = !state.checking,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (state.checking) "检查中…" else "立即检查并补传")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "手动触发同样要求本机时间在 08:00 之后。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                PermissionsCard(state = state)
            }

            item {
                MappingEditor(
                    mappings = state.mappings,
                    squatsMetricKey = state.squatsMetricKey,
                    pushUpsMetricKey = state.pushUpsMetricKey,
                    knownMetricKeys = state.knownMetricKeys,
                    installedApps = state.installedApps,
                    availableMetrics = state.availableMetrics,
                    onUpdate = onUpdateMapping,
                    onWorkoutKeyChange = onWorkoutKeyChange,
                    onAdd = onAddMapping,
                    onRemove = onRemoveMapping,
                    onRestoreDefaults = onRestoreDefaults,
                )
            }

            item {
                PrimaryActionButton(
                    text = if (state.dirty) "保存设置" else "设置已保存",
                    subtitle = if (state.dirty) "保存服务地址、Token 与映射" else "修改后会变为可保存",
                    enabled = state.dirty && !state.saving,
                    loading = state.saving,
                    onClick = onSave,
                )
            }
        }
}

@Composable
private fun PermissionsCard(
    state: SettingsUiState,
) {
    val context = LocalContext.current

    fun launch(intent: Intent) {
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    GlassCard {
        Text(
            text = "权限检查",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "跳转到系统设置授权后，返回 App 会自动刷新状态。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(8.dp))

        PermissionRow(
            title = "使用情况访问权限",
            detail = "统计各应用前台时长",
            label = if (state.usagePermissionGranted) "已授权" else "未授权",
            tone = if (state.usagePermissionGranted) StatusTone.SUCCESS else StatusTone.WARNING,
            actionText = if (state.usagePermissionGranted) null else "去授权",
            onAction = { launch(PermissionUtils.usageAccessSettingsIntent()) },
        )

        PermissionRow(
            title = "电池优化",
            detail = "允许 App 在后台保持登录状态（无定时任务，仅影响打开即同步）",
            label = if (state.batteryOptimizationIgnored) "不受限制" else "受系统限制",
            tone = if (state.batteryOptimizationIgnored) StatusTone.SUCCESS else StatusTone.WARNING,
            actionText = if (state.batteryOptimizationIgnored) null else "去设置",
            onAction = { launch(PermissionUtils.batteryOptimizationIntent()) },
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    detail: String,
    label: String,
    tone: StatusTone,
    actionText: String?,
    onAction: () -> Unit,
) {
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        StatusPill(text = label, tone = tone)
        if (actionText != null) {
            TextButton(onClick = onAction) {
                Text(actionText)
            }
        }
    }
}

@Composable
private fun Banner(text: String, isError: Boolean, onDismiss: () -> Unit) {
    val color = if (isError) Fly2xColors.Danger else Fly2xColors.Success
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.12f))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isError) Icons.Filled.Warning else Icons.Filled.Check,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.weight(1f),
        )
    }
}
