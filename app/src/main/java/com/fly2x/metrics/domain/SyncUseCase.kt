package com.fly2x.metrics.domain

import com.fly2x.metrics.data.log.SyncLogEntry
import com.fly2x.metrics.data.log.SyncLogStore
import com.fly2x.metrics.data.manual.ManualEntryStore
import com.fly2x.metrics.data.remote.ApiException
import com.fly2x.metrics.data.remote.Fly2xApi
import com.fly2x.metrics.data.remote.UploadException
import com.fly2x.metrics.data.settings.AppSettings
import com.fly2x.metrics.data.settings.MetricCache
import com.fly2x.metrics.data.settings.SettingsRepository
import com.fly2x.metrics.data.usage.UsageStatsCollector
import com.fly2x.metrics.util.DateUtils
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex

/**
 * 同步编排：
 * 配置校验 → 采集 → 组装 → 白名单过滤 → （自动模式）查询已有并只补缺失 → 上传 → 写日志。
 *
 * 手动同步与自动补传共用同一套采集/组装逻辑，差别只在：
 * - 自动模式会先读服务器昨日记录，只上传缺失的指标 key，不覆盖已有值；
 * - 手动模式按所选日期全量上传（覆盖语义），用户明确想刷新时使用。
 */
class SyncUseCase(
    private val settingsRepository: SettingsRepository,
    private val manualEntryStore: ManualEntryStore,
    private val usageStatsCollector: UsageStatsCollector,
    private val recordBuilder: RecordBuilder,
    private val api: Fly2xApi,
    private val syncLogStore: SyncLogStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val mutex = Mutex()

    /** 仪表盘预览：只采集本地数据 + 读缓存白名单，不发任何上传请求。 */
    suspend fun snapshot(date: LocalDate = DateUtils.yesterday()): CollectSnapshot {
        val settings = settingsRepository.current()
        val collected = collect(date)
        val manual = manualEntryStore.entry(date.toString())
        val cached = settingsRepository.metricCache()
        val whitelist = cached?.keys?.takeIf { it.isNotEmpty() }
        val build = recordBuilder.build(
            collected,
            settings.mappings,
            manual,
            whitelist,
            settings.squatsMetricKey,
            settings.pushUpsMetricKey,
        )
        return CollectSnapshot(
            date = date.toString(),
            settings = settings,
            collected = collected,
            manual = manual,
            build = build,
            whitelist = cached,
        )
    }

    suspend fun sync(mode: SyncMode, date: LocalDate = DateUtils.yesterday()): SyncResult {
        if (!mutex.tryLock()) {
            return SyncResult.Failure("正在同步中，请稍候", retryable = false, code = "busy")
        }
        try {
            return runSync(mode, date)
        } catch (e: UploadException) {
            val message = "已上传 ${e.summary.total} 条后失败：${e.error.userHint}"
            log(mode, date, ok = false, created = e.summary.created, updated = e.summary.updated, skipped = 0, message = message)
            return SyncResult.Failure(message = message, retryable = e.error.retryable, code = e.error.code)
        } catch (e: ApiException) {
            log(mode, date, ok = false, created = 0, updated = 0, skipped = 0, message = e.userHint)
            return SyncResult.Failure(message = e.userHint, retryable = e.retryable, code = e.code)
        } catch (e: Exception) {
            val message = "同步失败：${e.message ?: e::class.java.simpleName}"
            log(mode, date, ok = false, created = 0, updated = 0, skipped = 0, message = message)
            return SyncResult.Failure(message = message, retryable = false)
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun runSync(mode: SyncMode, date: LocalDate): SyncResult {
        val settings = settingsRepository.current()
        if (!settings.isConfigured) {
            return fail(mode, date, "请先在设置里填写服务地址与 API Token", retryable = false)
        }
        if (!Fly2xApi.isValidBaseUrl(settings.baseUrl)) {
            return fail(mode, date, "服务地址格式不正确，请填写形如 https://fly2x.com 的地址", retryable = false)
        }

        val metrics = ensureWhitelist(settings, force = mode == SyncMode.MANUAL)
        val collected = collect(date)
        val manual = manualEntryStore.entry(date.toString())
        val build = recordBuilder.build(
            collected = collected,
            mappings = settings.mappings,
            manual = manual,
            whitelist = metrics?.keys?.takeIf { it.isNotEmpty() },
            squatsKey = settings.squatsMetricKey,
            pushUpsKey = settings.pushUpsMetricKey,
        )

        var records = build.toSyncRecords(date.toString())
        if (records.isEmpty()) {
            val message = emptyReason(collected, build)
            val nothingCollected = !collected.usagePermissionGranted
            log(mode, date, ok = true, created = 0, updated = 0, skipped = build.skipped.size, message = message)
            return SyncResult.Success(
                created = 0,
                updated = 0,
                uploaded = 0,
                skipped = build.skipped.size,
                message = message,
                nothingCollected = nothingCollected,
            )
        }

        var skippedExisting = 0
        if (mode == SyncMode.AUTO) {
            // 自动补传只补服务器缺失的指标：读取需要 life:read，缺失会抛 403
            val existing = api.fetchEntries(
                baseUrl = settings.baseUrl,
                token = settings.token,
                from = date.toString(),
                to = date.toString(),
            ).map { it.metric }.toSet()

            val before = records.size
            records = records.filterNot { it.metric in existing }
            skippedExisting = before - records.size

            if (records.isEmpty()) {
                val message = "服务器已有昨日数据，无需补传"
                log(mode, date, ok = true, created = 0, updated = 0, skipped = build.skipped.size + skippedExisting, message = message)
                return SyncResult.Success(0, 0, 0, build.skipped.size + skippedExisting, message)
            }
        }

        val summary = api.postEntries(settings.baseUrl, settings.token, records)
        val message = buildMessage(summary.created, summary.updated, skippedExisting)
        log(
            mode = mode,
            date = date,
            ok = true,
            created = summary.created,
            updated = summary.updated,
            skipped = build.skipped.size + skippedExisting,
            message = message,
        )
        return SyncResult.Success(
            created = summary.created,
            updated = summary.updated,
            uploaded = records.size,
            skipped = build.skipped.size + skippedExisting,
            message = message,
        )
    }

    private fun buildMessage(created: Int, updated: Int, skippedExisting: Int): String = buildString {
        append("已上传 ")
        append(created + updated)
        append(" 条（新建 ")
        append(created)
        append("，更新 ")
        append(updated)
        append("）")
        if (skippedExisting > 0) {
            append("，跳过已有 ")
            append(skippedExisting)
            append(" 条")
        }
    }

    private fun emptyReason(collected: CollectedMetrics, build: BuildResult): String = when {
        !collected.usagePermissionGranted ->
            "没有采集到任何数据：请先授予「使用情况访问权限」或手动补录"

        build.skipped.isNotEmpty() -> "没有可上传的数据（${build.skipped.size} 项被跳过）"
        else -> "该日期没有可上传的数据"
    }

    private suspend fun ensureWhitelist(settings: AppSettings, force: Boolean): MetricCache? {
        val cached = settingsRepository.metricCache()
        val now = clock()
        if (!force && cached != null && cached.isFresh(now)) return cached

        return try {
            val metrics = api.fetchMetrics(settings.baseUrl, settings.token)
            if (metrics.isEmpty()) {
                cached
            } else {
                MetricCache(metrics = metrics, fetchedAt = now).also { fresh ->
                    runCatching { settingsRepository.setMetricCache(fresh) }
                }
            }
        } catch (e: ApiException) {
            // 白名单拿不到就用缓存或直接不过滤：真正的权限问题会在读/写记录时以更明确的错误暴露
            cached
        }
    }

    private suspend fun collect(date: LocalDate): CollectedMetrics {
        val startMillis = DateUtils.startOfDayMillis(date)
        val endMillis = DateUtils.startOfDayMillis(date.plusDays(1))
        val usage = usageStatsCollector.collect(startMillis, endMillis)
        return CollectedMetrics(
            date = date.toString(),
            usageTotalMinutes = usage.totalMinutes,
            usagePerPackageMinutes = usage.perPackageMinutes,
            usagePermissionGranted = usage.hasPermission,
            usageHint = usage.hint,
        )
    }

    private suspend fun fail(mode: SyncMode, date: LocalDate, message: String, retryable: Boolean, code: String? = null): SyncResult.Failure {
        log(mode, date, ok = false, created = 0, updated = 0, skipped = 0, message = message)
        return SyncResult.Failure(message = message, retryable = retryable, code = code)
    }

    private suspend fun log(
        mode: SyncMode,
        date: LocalDate,
        ok: Boolean,
        created: Int,
        updated: Int,
        skipped: Int,
        message: String,
    ) {
        runCatching {
            syncLogStore.append(
                SyncLogEntry(
                    at = clock(),
                    trigger = if (mode == SyncMode.AUTO) "auto" else "manual",
                    ok = ok,
                    created = created,
                    updated = updated,
                    skipped = skipped,
                    message = message,
                    date = date.toString(),
                ),
            )
        }
    }
}
