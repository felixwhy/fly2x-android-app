package com.fly2x.metrics.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.fly2x.metrics.data.log.SyncLogEntry
import com.fly2x.metrics.data.manual.ManualEntry
import com.fly2x.metrics.ui.components.GlassCard
import com.fly2x.metrics.ui.components.MetricPreviewCard
import com.fly2x.metrics.ui.components.PrimaryActionButton
import com.fly2x.metrics.ui.components.SectionHeader
import com.fly2x.metrics.ui.components.StatusCard
import com.fly2x.metrics.ui.components.StatusPill
import com.fly2x.metrics.ui.components.StatusTone
import com.fly2x.metrics.ui.components.isDarkTheme
import com.fly2x.metrics.ui.manual.ManualEntrySheet
import com.fly2x.metrics.ui.theme.Fly2xColors
import com.fly2x.metrics.util.DateUtils
import com.fly2x.metrics.util.Formatters

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onSync: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenManual: () -> Unit,
    onDismissGate: () -> Unit,
    onCloseManual: () -> Unit,
    onSaveManual: (ManualEntry, Boolean) -> Unit,
    onClearMessage: () -> Unit,
    onResumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LifecycleResumeEffect(Unit) {
        onResumed()
        onPauseOrDispose { }
    }

    LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { DashboardTopBar(state, onOpenSettings) }

            item {
                AnimatedVisibility(
                    visible = state.message != null,
                    enter = fadeIn() + slideInVertically { -it / 3 },
                    exit = fadeOut(),
                ) {
                    MessageBanner(
                        text = state.message.orEmpty(),
                        isError = state.messageIsError,
                        onDismiss = onClearMessage,
                    )
                }
            }

            item { DateSwitcher(state, onPreviousDay, onNextDay) }

            item {
                PrimaryActionButton(
                    text = if (state.syncing) "正在同步…" else "同步所选日期数据",
                    subtitle = if (state.afterGate) "全量覆盖上传 ${state.previewDateLabel} 的数据" else "8:00 前仅可预览，不同步",
                    enabled = !state.syncing,
                    loading = state.syncing,
                    onClick = onSync,
                )
            }

            item {
                StatusCard(
                    statusLabel = state.autoStatus.label,
                    statusTone = state.autoStatus.tone,
                    headline = state.autoStatus.headline,
                    detail = state.autoStatus.detail,
                    serverStatusText = state.serverScreenStatusText,
                    serverStatusTone = state.serverScreenStatusTone,
                    serverChecking = state.serverScreenLoading,
                    lastSyncText = state.lastSyncText,
                    onOpenSettings = onOpenSettings,
                )
            }

            item {
                MetricPreviewCard(
                    title = "屏幕使用",
                    subtitle = if (state.usagePermissionGranted) {
                        "当日各应用前台时长（分钟）"
                    } else {
                        "尚未授予使用情况访问权限"
                    },
                    rows = state.screenRows,
                    loading = state.loading,
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenManual,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("手动补录")
                    }
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("刷新数据")
                    }
                }
            }

            if (!state.usagePermissionGranted) {
                item {
                    PermissionHintCard(onOpenSettings = onOpenSettings)
                }
            }

            item {
                SectionHeader(
                    title = "同步日志",
                    subtitle = "最近 ${state.logs.size} / 20 条",
                )
            }

            if (state.logs.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            text = "还没有日志。手动同步或自动补传后会出现在这里。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(state.logs, key = { "${it.at}-${it.trigger}-${it.date}-${it.created}-${it.updated}" }) { log ->
                    LogRow(log)
                }
            }
        }

        if (state.showGateDialog) {
            AlertDialog(
                onDismissRequest = onDismissGate,
                icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = Fly2xColors.Warning) },
                title = { Text("现在还不能同步") },
                text = {
                    Text(
                        "为避免本机与服务器（UTC）的日期差异导致写入被拒绝，" +
                            "手动同步仅在本机 08:00 后开放。\n\n建议 08:00 之后再同步，或先把数据手动补录保存。",
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismissGate) { Text("知道了") }
                },
            )
        }

        if (state.showManualSheet) {
            ManualEntrySheet(
                entry = state.manualEntry,
                targetDateLabel = DateUtils.formatDate(state.manualDate),
                canSync = state.afterGate,
                onDismiss = onCloseManual,
                onSave = onSaveManual,
            )
        }
}

@Composable
private fun DashboardTopBar(state: DashboardUiState, onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = if (state.previewIsYesterday) "昨日概览" else "当日概览",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${DateUtils.formatWeekday(state.previewDate)} · 数据同步到 fly2x.com",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "设置",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun DateSwitcher(
    state: DashboardUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
) {
    val dark = isDarkTheme()
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.6f else 0.9f))
            .border(
                1.dp,
                if (dark) Fly2xColors.BorderDark else Fly2xColors.BorderLight,
                RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPreviousDay,
            enabled = !state.syncing,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                Icons.Filled.KeyboardArrowLeft,
                contentDescription = "前一天",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (state.syncing) 0.3f else 1f),
            )
        }
        Text(
            text = state.previewDateLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(
            onClick = onNextDay,
            enabled = !state.syncing && !state.previewIsYesterday,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = "后一天",
                tint = if (state.syncing || state.previewIsYesterday) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun MessageBanner(text: String, isError: Boolean, onDismiss: () -> Unit) {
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

@Composable
private fun PermissionHintCard(
    onOpenSettings: () -> Unit,
) {
    GlassCard {
        Text(
            text = "还需要授权",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "· 使用情况访问权限：用于统计各 App 前台时长",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onOpenSettings, shape = RoundedCornerShape(14.dp)) {
            Text("去授权")
        }
    }
}

@Composable
private fun LogRow(log: SyncLogEntry) {
    var expanded by remember { mutableStateOf(false) }
    val tone = when {
        !log.ok -> StatusTone.DANGER
        log.created + log.updated > 0 -> StatusTone.SUCCESS
        else -> StatusTone.NEUTRAL
    }
    val trigger = if (log.trigger == "auto") "自动" else "手动"
    val counts = buildList {
        if (log.created > 0) add("新建 ${log.created}")
        if (log.updated > 0) add("更新 ${log.updated}")
        if (log.skipped > 0) add("跳过 ${log.skipped}")
    }.joinToString(" · ")

    GlassCard(
        modifier = Modifier.clickable { expanded = !expanded },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(text = if (log.ok) "成功" else "失败", tone = tone)
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$trigger · ${DateUtils.formatDateTime(log.at)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (counts.isBlank()) "0 条" else counts,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = log.date?.let { "同步 $it 的数据" } ?: "历史日志未记录数据日期",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
        if (expanded || !log.ok) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = log.message.ifBlank { "没有更多信息" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (log.ok) MaterialTheme.colorScheme.onSurfaceVariant else Fly2xColors.Danger,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (log.ok && !expanded && log.message.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = Formatters.shortError(log.message, 60),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
