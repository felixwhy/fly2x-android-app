package com.fly2x.metrics.data.remote

/** 服务器已存在的一条记录（只关心日期与指标 key）。 */
data class ServerEntry(
    val date: String,
    val metric: String,
)

/** 统计指定日期的屏幕时间记录，兼容应用映射使用自定义指标 key。 */
fun Iterable<ServerEntry>.countScreenTimeEntries(date: String, mappedMetricKeys: Set<String> = emptySet()): Int =
    count { it.date == date && (it.metric.startsWith("screen_") || it.metric in mappedMetricKeys) }

/** 写入回执汇总。 */
data class WriteSummary(
    val created: Int = 0,
    val updated: Int = 0,
    val total: Int = 0,
) {
    operator fun plus(other: WriteSummary): WriteSummary = WriteSummary(
        created = created + other.created,
        updated = updated + other.updated,
        total = total + other.total,
    )
}

/** 待上传记录：与网站 `POST /api/v1/life-entries` 的单条结构一致。 */
data class SyncRecord(
    val date: String,
    val metric: String,
    val value: Double,
    val source: String = SOURCE,
) {
    companion object {
        const val SOURCE = "redmi-k80-sync"
    }
}
