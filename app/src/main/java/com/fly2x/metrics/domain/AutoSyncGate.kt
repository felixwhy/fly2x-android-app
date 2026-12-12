package com.fly2x.metrics.domain

import com.fly2x.metrics.data.settings.SettingsRepository
import com.fly2x.metrics.util.DateUtils
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/**
 * 启动时的自动补传闸门。
 *
 * 规则（用户明确要求）：
 * - 本机时间早于 08:00：什么都不做，主页提示稍后可自动补传；
 * - 08:00 后当天第一次进入前台：检查服务器昨日数据，只补缺失的指标；
 * - 检查成功（含「已是最新」）后记录「今天已检查」，当天不再重复；
 * - 失败（网络、权限、未配置）不记录，下次进入前台重试；
 * - 手动触发（force）同样受 08:00 门槛约束。
 */
class AutoSyncGate(
    private val settingsRepository: SettingsRepository,
    private val syncUseCase: SyncUseCase,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val state = MutableStateFlow<AutoCheckResult?>(null)
    val lastResult: StateFlow<AutoCheckResult?> = state.asStateFlow()

    private val mutex = Mutex()

    suspend fun checkAndBackfill(force: Boolean = false): AutoCheckResult {
        if (!mutex.tryLock()) {
            val busy = AutoCheckResult.Busy
            state.value = busy
            return busy
        }
        val result = try {
            evaluate(force)
        } finally {
            mutex.unlock()
        }
        state.value = result
        return result
    }

    private suspend fun evaluate(force: Boolean): AutoCheckResult {
        val settings = settingsRepository.current()

        if (!force && !settings.autoCheckEnabled) return AutoCheckResult.Disabled
        if (!DateUtils.isAfterSyncGate()) return AutoCheckResult.BeforeEight
        if (!settings.isConfigured) return AutoCheckResult.NotConfigured

        val today = LocalDate.now().toString()
        if (!force && settings.lastAutoCheckDate == today) return AutoCheckResult.AlreadyChecked

        return when (val result = syncUseCase.sync(SyncMode.AUTO)) {
            is SyncResult.Success -> {
                val at = clock()
                if (!result.nothingCollected) {
                    runCatching { settingsRepository.markAutoCheck(today, at, result.message) }
                }
                if (result.uploaded > 0) {
                    AutoCheckResult.Backfilled(result.uploaded, at)
                } else {
                    AutoCheckResult.UpToDate(at)
                }
            }

            is SyncResult.Failure -> AutoCheckResult.Failed(result.message, result.retryable)
        }
    }
}
