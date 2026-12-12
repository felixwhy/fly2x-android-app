package com.fly2x.metrics.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 某一天的屏幕使用结果。
 *
 * [totalMinutes] 为 null 表示「没拿到数据」（无权限或当天没有任何事件），
 * 调用方必须据此跳过上传，而不是写入 0。
 */
data class UsageDay(
    val totalMinutes: Int?,
    val perPackageMinutes: Map<String, Int>,
    val hasPermission: Boolean,
    val hint: String? = null,
)

/**
 * 通过 UsageStatsManager 统计某天各应用的前台时长。
 *
 * 口径：把「应用进入前台」到「离开前台」之间的时间计入该应用，跨零点的区间截断到查询区间；
 * 屏幕总时长取所有应用前台区间的并集（同一时刻只有前台应用，等价于累加）。
 */
class UsageStatsCollector(private val context: Context) {

    fun hasPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        return try {
            @Suppress("DEPRECATION")
            val mode = appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    suspend fun collect(startMillis: Long, endMillis: Long): UsageDay = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext UsageDay(
                totalMinutes = null,
                perPackageMinutes = emptyMap(),
                hasPermission = false,
                hint = "尚未授予「使用情况访问权限」，无法采集屏幕时长",
            )
        }
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext UsageDay(
                totalMinutes = null,
                perPackageMinutes = emptyMap(),
                hasPermission = false,
                hint = "系统不支持使用情况统计",
            )

        val events = try {
            manager.queryEvents(startMillis, endMillis)
        } catch (_: SecurityException) {
            null
        } ?: return@withContext UsageDay(
            totalMinutes = null,
            perPackageMinutes = emptyMap(),
            hasPermission = false,
            hint = "读取使用情况失败，请重新授予权限",
        )

        val millisByPackage = mutableMapOf<String, Long>()
        val event = UsageEvents.Event()
        var currentPackage: String? = null
        var currentStart = 0L
        var sawAnyEvent = false

        fun closeSegment(end: Long) {
            val pkg = currentPackage ?: return
            val segmentEnd = end.coerceIn(currentStart, endMillis)
            val duration = (segmentEnd - currentStart).coerceIn(0L, endMillis - startMillis)
            if (duration > 0) {
                millisByPackage[pkg] = (millisByPackage[pkg] ?: 0L) + duration
            }
            currentPackage = null
            currentStart = 0L
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val timestamp = event.timeStamp.coerceIn(startMillis, endMillis)

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND,
                -> {
                    sawAnyEvent = true
                    if (currentPackage != null && currentPackage != pkg) {
                        closeSegment(timestamp)
                    }
                    if (currentPackage == null) {
                        currentPackage = pkg
                        currentStart = timestamp
                    }
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND,
                -> {
                    if (currentPackage == pkg) {
                        closeSegment(timestamp)
                    }
                }
            }
        }
        closeSegment(endMillis)

        if (!sawAnyEvent || millisByPackage.isEmpty()) {
            return@withContext UsageDay(
                totalMinutes = null,
                perPackageMinutes = emptyMap(),
                hasPermission = true,
                hint = "这一天没有可用的使用记录（可能是刚授权或系统清理了事件）",
            )
        }

        val perPackage = millisByPackage
            .mapValues { (_, millis) -> millis.toMinutesRounded() }
            .filterValues { it > 0 }

        val totalMillis = millisByPackage.values.sum().coerceAtMost(endMillis - startMillis)
        UsageDay(
            totalMinutes = totalMillis.toMinutesRounded(),
            perPackageMinutes = perPackage,
            hasPermission = true,
        )
    }

    private fun Long.toMinutesRounded(): Int = (this / 60_000.0).roundToInt()
}
