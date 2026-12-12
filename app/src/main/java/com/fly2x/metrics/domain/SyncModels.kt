package com.fly2x.metrics.domain

import com.fly2x.metrics.data.manual.ManualEntry
import com.fly2x.metrics.data.remote.SyncRecord
import com.fly2x.metrics.data.settings.AppSettings
import com.fly2x.metrics.data.settings.MetricCache

/** 本地采集到的指定日期原始数据。 */
data class CollectedMetrics(
    val date: String,
    val usageTotalMinutes: Int?,
    val usagePerPackageMinutes: Map<String, Int>,
    val usagePermissionGranted: Boolean,
    val usageHint: String? = null,
)

enum class RecordOrigin { AUTO, MANUAL }

fun RecordOrigin.label(): String = when (this) {
    RecordOrigin.AUTO -> "自动采集"
    RecordOrigin.MANUAL -> "手动补录"
}

/** 待上传的一条指标。 */
data class PendingRecord(
    val metricKey: String,
    val label: String,
    val value: Double,
    val origin: RecordOrigin,
)

data class BuildResult(
    val records: List<PendingRecord>,
    /** 被跳过的项及原因，展示与日志使用。 */
    val skipped: List<String>,
) {
    fun toSyncRecords(date: String): List<SyncRecord> =
        records.map { SyncRecord(date = date, metric = it.metricKey, value = it.value) }

    fun valueOf(metricKey: String): PendingRecord? =
        records.firstOrNull { it.metricKey == metricKey }
}

/** 预览用：采集结果 + 手动补录 + 组装结果 + 白名单。 */
data class CollectSnapshot(
    val date: String,
    val settings: AppSettings,
    val collected: CollectedMetrics,
    val manual: ManualEntry?,
    val build: BuildResult,
    val whitelist: MetricCache?,
)

enum class SyncMode { AUTO, MANUAL }

sealed interface SyncResult {
    data class Success(
        val created: Int,
        val updated: Int,
        val uploaded: Int,
        val skipped: Int,
        val message: String,
        /** 完全没有采集到数据（通常是没授权），此时不记录「今天已检查」，便于稍后重试。 */
        val nothingCollected: Boolean = false,
    ) : SyncResult

    data class Failure(
        val message: String,
        val retryable: Boolean,
        val code: String? = null,
    ) : SyncResult
}

/** 启动自动补传的状态机结果。 */
sealed interface AutoCheckResult {
    data object BeforeEight : AutoCheckResult
    data object AlreadyChecked : AutoCheckResult
    data object Disabled : AutoCheckResult
    data object NotConfigured : AutoCheckResult
    data object Busy : AutoCheckResult
    data class UpToDate(val at: Long) : AutoCheckResult
    data class Backfilled(val count: Int, val at: Long) : AutoCheckResult
    data class Failed(val message: String, val retryable: Boolean) : AutoCheckResult
}
