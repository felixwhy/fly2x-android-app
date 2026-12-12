package com.fly2x.metrics.domain

import com.fly2x.metrics.data.manual.ManualEntry
import com.fly2x.metrics.data.settings.DefaultMappings
import com.fly2x.metrics.data.settings.PackageMetricMapping
import kotlin.math.round

/**
 * 把「采集结果 + 手动补录 + 包名映射」组装成待上传记录。
 *
 * 规则：
 * - 屏幕使用时长自动采集，健康指标只来自手动补录；
 * - 同一指标 key 只保留第一条（映射重复会跳过并记录原因）；
 * - 白名单非空时过滤掉服务器不存在的 key（避免整批 422）；
 * - 值为 null 表示没有数据，直接跳过，绝不写 0；
 * - 数值统一保留两位小数。
 */
class RecordBuilder {

    fun build(
        collected: CollectedMetrics,
        mappings: List<PackageMetricMapping>,
        manual: ManualEntry?,
        whitelist: Set<String>?,
        squatsKey: String = DefaultMappings.DEFAULT_SQUATS_METRIC_KEY,
        pushUpsKey: String = DefaultMappings.DEFAULT_PUSH_UPS_METRIC_KEY,
    ): BuildResult {
        val seen = mutableSetOf<String>()
        val records = mutableListOf<PendingRecord>()
        val skipped = mutableListOf<String>()

        mappings.filter { it.enabled }.forEach { mapping ->
            val key = mapping.metricKey.trim()
            if (key.isEmpty()) return@forEach

            if (!seen.add(key)) {
                skipped += "${mapping.label}：指标 $key 重复，已跳过"
                return@forEach
            }
            if (whitelist != null && key !in whitelist) {
                skipped += "${mapping.label}：服务器上不存在指标 $key"
                return@forEach
            }

            val value = if (mapping.packageName == DefaultMappings.SCREEN_TOTAL_PACKAGE) {
                collected.usageTotalMinutes?.toDouble()
            } else {
                collected.usagePerPackageMinutes[mapping.packageName]?.toDouble()
            }

            if (value == null) {
                skipped += "${mapping.label}：没有使用记录"
                return@forEach
            }
            records += PendingRecord(
                metricKey = key,
                label = mapping.label,
                value = round2(value),
                origin = RecordOrigin.AUTO,
            )
        }

        manualMetrics(squatsKey, pushUpsKey).forEach { definition ->
            if (!seen.add(definition.key)) {
                skipped += "${definition.label}：指标 ${definition.key} 与其他映射重复，已跳过"
                return@forEach
            }
            if (whitelist != null && definition.key !in whitelist) {
                skipped += "${definition.label}：服务器上不存在指标 ${definition.key}"
                return@forEach
            }

            val value = definition.manual(manual)
            if (value == null) {
                skipped += "${definition.label}：没有数据"
                return@forEach
            }
            records += PendingRecord(
                metricKey = definition.key,
                label = definition.label,
                value = round2(value),
                origin = RecordOrigin.MANUAL,
            )
        }

        return BuildResult(records = records, skipped = skipped)
    }

    private fun round2(value: Double): Double = round(value * 100) / 100

    private data class ManualMetricDefinition(
        val key: String,
        val label: String,
        val manual: (ManualEntry?) -> Double?,
    )

    private fun manualMetrics(
        squatsKey: String,
        pushUpsKey: String,
    ): List<ManualMetricDefinition> = listOf(
        ManualMetricDefinition(
            key = "steps",
            label = "步数",
            manual = { it?.steps?.toDouble() },
        ),
        ManualMetricDefinition(
            key = "sleep_hours",
            label = "睡眠时长",
            manual = { it?.sleepHours },
        ),
        ManualMetricDefinition(
            key = "sleep_quality",
            label = "睡眠质量",
            manual = { it?.sleepQuality },
        ),
        ManualMetricDefinition(
            key = "exercise_minutes",
            label = "运动时长",
            manual = { it?.exerciseMinutes?.toDouble() },
        ),
        ManualMetricDefinition(
            key = "calories_burn",
            label = "消耗热量",
            manual = { it?.caloriesBurn?.toDouble() },
        ),
        ManualMetricDefinition(
            key = "resting_heart_rate",
            label = "静息心率",
            manual = { it?.restingHeartRate },
        ),
        ManualMetricDefinition(
            key = squatsKey,
            label = "深蹲",
            manual = { it?.squats?.toDouble() },
        ),
        ManualMetricDefinition(
            key = pushUpsKey,
            label = "俯卧撑",
            manual = { it?.pushUps?.toDouble() },
        ),
    )
}
