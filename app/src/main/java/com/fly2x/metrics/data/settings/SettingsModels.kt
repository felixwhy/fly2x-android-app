package com.fly2x.metrics.data.settings

import org.json.JSONArray
import org.json.JSONObject

/**
 * 「包名 → 网站指标 key」映射。
 * 屏幕总时长不是一个真实包名，用 [DefaultMappings.SCREEN_TOTAL_PACKAGE] 这个伪包名占位。
 */
data class PackageMetricMapping(
    val packageName: String,
    val label: String,
    val metricKey: String,
    val enabled: Boolean = true,
)

data class AppSettings(
    val baseUrl: String = DefaultMappings.DEFAULT_BASE_URL,
    val token: String = "",
    val autoCheckEnabled: Boolean = true,
    val lastAutoCheckDate: String? = null,
    val lastAutoCheckAt: Long? = null,
    val lastAutoCheckSummary: String? = null,
    val mappings: List<PackageMetricMapping> = DefaultMappings.items,
    val squatsMetricKey: String = DefaultMappings.DEFAULT_SQUATS_METRIC_KEY,
    val pushUpsMetricKey: String = DefaultMappings.DEFAULT_PUSH_UPS_METRIC_KEY,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && token.isNotBlank()
}

/** `GET /api/v1/metrics` 的字典项。 */
data class MetricInfo(
    val key: String,
    val name: String,
    val unit: String,
    val type: String,
)

/** 指标白名单缓存，默认 24 小时内有效。 */
data class MetricCache(
    val metrics: List<MetricInfo> = emptyList(),
    val fetchedAt: Long = 0L,
) {
    val keys: Set<String> get() = metrics.map { it.key }.toSet()

    fun isFresh(now: Long, ttlMillis: Long = DEFAULT_TTL_MILLIS): Boolean =
        metrics.isNotEmpty() && now - fetchedAt in 0 until ttlMillis

    fun nameOf(key: String): String? = metrics.firstOrNull { it.key == key }?.name

    fun unitOf(key: String): String? = metrics.firstOrNull { it.key == key }?.unit

    companion object {
        const val DEFAULT_TTL_MILLIS = 24L * 60 * 60 * 1000
    }
}

object DefaultMappings {
    const val DEFAULT_BASE_URL = "https://fly2x.com"

    /** 伪包名：代表「所有应用前台时长之和」。 */
    const val SCREEN_TOTAL_PACKAGE = "__screen_total__"

    const val DEFAULT_SQUATS_METRIC_KEY = "squats"
    const val DEFAULT_PUSH_UPS_METRIC_KEY = "push_ups"

    val items: List<PackageMetricMapping> = listOf(
        PackageMetricMapping(SCREEN_TOTAL_PACKAGE, "屏幕总时长", "screen_time_total"),
        PackageMetricMapping("com.zhihu.android", "知乎", "screen_zhihu"),
        PackageMetricMapping("tv.danmaku.bili", "哔哩哔哩", "screen_bilibili"),
        PackageMetricMapping("com.xingin.xhs", "小红书", "screen_xiaohongshu"),
        PackageMetricMapping("com.twitter.android", "Twitter", "screen_twitter"),
    )
}

/** 映射表与指标缓存的 JSON 编解码。 */
object SettingsJson {
    fun encodeMappings(mappings: List<PackageMetricMapping>): String {
        val array = JSONArray()
        mappings.forEach { mapping ->
            array.put(
                JSONObject()
                    .put("packageName", mapping.packageName)
                    .put("label", mapping.label)
                    .put("metricKey", mapping.metricKey)
                    .put("enabled", mapping.enabled),
            )
        }
        return array.toString()
    }

    fun decodeMappings(raw: String?): List<PackageMetricMapping> {
        if (raw.isNullOrBlank()) return DefaultMappings.items
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val packageName = item.optString("packageName")
                    val metricKey = item.optString("metricKey")
                    if (packageName.isBlank() || metricKey.isBlank()) continue
                    add(
                        PackageMetricMapping(
                            packageName = packageName,
                            label = item.optString("label").ifBlank { packageName },
                            metricKey = metricKey,
                            enabled = item.optBoolean("enabled", true),
                        ),
                    )
                }
            }
        }.getOrElse { DefaultMappings.items }
    }

    fun encodeMetrics(cache: MetricCache): String {
        val array = JSONArray()
        cache.metrics.forEach { metric ->
            array.put(
                JSONObject()
                    .put("key", metric.key)
                    .put("name", metric.name)
                    .put("unit", metric.unit)
                    .put("type", metric.type),
            )
        }
        return JSONObject()
            .put("fetchedAt", cache.fetchedAt)
            .put("metrics", array)
            .toString()
    }

    fun decodeMetrics(raw: String?): MetricCache? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val array = root.optJSONArray("metrics") ?: JSONArray()
            val metrics = buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val key = item.optString("key")
                    if (key.isBlank()) continue
                    add(
                        MetricInfo(
                            key = key,
                            name = item.optString("name").ifBlank { key },
                            unit = item.optString("unit"),
                            type = item.optString("type").ifBlank { "number" },
                        ),
                    )
                }
            }
            MetricCache(metrics = metrics, fetchedAt = root.optLong("fetchedAt", 0L))
        }.getOrNull()
    }
}
