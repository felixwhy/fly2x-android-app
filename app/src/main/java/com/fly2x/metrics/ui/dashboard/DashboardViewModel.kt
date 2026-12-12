package com.fly2x.metrics.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fly2x.metrics.data.log.SyncLogEntry
import com.fly2x.metrics.data.manual.ManualEntry
import com.fly2x.metrics.data.remote.ApiException
import com.fly2x.metrics.data.remote.Fly2xApi
import com.fly2x.metrics.data.remote.countScreenTimeEntries
import com.fly2x.metrics.data.settings.AppSettings
import com.fly2x.metrics.data.settings.DefaultMappings
import com.fly2x.metrics.di.AppContainer
import com.fly2x.metrics.domain.AutoCheckResult
import com.fly2x.metrics.domain.CollectSnapshot
import com.fly2x.metrics.domain.SyncMode
import com.fly2x.metrics.domain.SyncResult
import com.fly2x.metrics.domain.label
import com.fly2x.metrics.ui.components.MetricRowUi
import com.fly2x.metrics.ui.components.StatusTone
import com.fly2x.metrics.ui.workout.WorkoutKind
import com.fly2x.metrics.util.DateUtils
import com.fly2x.metrics.util.Formatters
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AutoStatusUi(
    val label: String = "待检查",
    val tone: StatusTone = StatusTone.NEUTRAL,
    val headline: String = "进入前台后自动检查",
    val detail: String = "只补传服务器缺失的指标，不覆盖已有记录",
)

data class DashboardUiState(
    val loading: Boolean = true,
    val syncing: Boolean = false,
    val previewDate: LocalDate = DateUtils.yesterday(),
    val screenRows: List<MetricRowUi> = emptyList(),
    val serverScreenCount: Int? = null,
    val serverScreenLoading: Boolean = false,
    val serverScreenError: String? = null,
    val autoStatus: AutoStatusUi = AutoStatusUi(),
    val lastSyncText: String = "还没有同步记录",
    val logs: List<SyncLogEntry> = emptyList(),
    val message: String? = null,
    val messageIsError: Boolean = false,
    val showGateDialog: Boolean = false,
    val showManualSheet: Boolean = false,
    val manualDate: LocalDate = previewDate,
    val manualEntry: ManualEntry = ManualEntry(),
    val squats: String = "",
    val pushUps: String = "",
    val settings: AppSettings = AppSettings(),
    val usagePermissionGranted: Boolean = false,
    val afterGate: Boolean = DateUtils.isAfterSyncGate(),
) {
    val previewDateLabel: String get() = DateUtils.formatDate(previewDate)
    val previewIsYesterday: Boolean get() = previewDate == DateUtils.yesterday()
    val serverScreenStatusText: String
        get() = "$previewDate · " + when {
            serverScreenLoading -> "正在查询服务器屏幕时间数据…"
            serverScreenError != null -> "查询失败：$serverScreenError"
            serverScreenCount != null -> "服务器已有 $serverScreenCount 条屏幕时间数据"
            else -> "尚未查询服务器屏幕时间数据"
        }
    val serverScreenStatusTone: StatusTone
        get() = when {
            serverScreenLoading -> StatusTone.NEUTRAL
            serverScreenError != null -> StatusTone.WARNING
            (serverScreenCount ?: 0) > 0 -> StatusTone.SUCCESS
            else -> StatusTone.NEUTRAL
        }
}

class DashboardViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DashboardUiState(
            usagePermissionGranted = container.usageStatsCollector.hasPermission(),
        ),
    )
    val uiState = _uiState.asStateFlow()

    private var lastGateResult: AutoCheckResult? = null
    private var refreshJob: Job? = null
    private var serverCheckJob: Job? = null
    private val workoutMutex = Mutex()

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                val previous = _uiState.value.settings
                _uiState.update { it.copy(settings = settings) }
                refreshAutoStatus()
                if (
                    settings.baseUrl != previous.baseUrl || settings.token != previous.token ||
                    settings.mappings != previous.mappings
                ) {
                    refreshServerScreenCount()
                }
            }
        }
        viewModelScope.launch {
            container.syncLogStore.logs.collect { logs ->
                _uiState.update { it.copy(logs = logs, lastSyncText = lastSyncText(logs)) }
            }
        }
        viewModelScope.launch {
            container.autoSyncGate.lastResult.collect { result ->
                if (result != null) applyAutoResult(result)
            }
        }
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        val date = _uiState.value.previewDate
        loadWorkoutCounts(date)
        _uiState.update { it.copy(loading = true, afterGate = DateUtils.isAfterSyncGate()) }
        refreshServerScreenCount()
        refreshJob = viewModelScope.launch {
            val snapshot = try {
                container.syncUseCase.snapshot(date)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val usageGranted = container.usageStatsCollector.hasPermission()

            if (_uiState.value.previewDate != date) return@launch

            if (snapshot == null) {
                _uiState.update {
                    it.copy(loading = false, message = "读取本地数据失败", messageIsError = true)
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    loading = false,
                    screenRows = buildScreenRows(snapshot),
                    usagePermissionGranted = usageGranted,
                )
            }
            refreshAutoStatus()
        }
    }

    private fun refreshServerScreenCount() {
        serverCheckJob?.cancel()
        val state = _uiState.value
        val date = state.previewDate
        val settings = state.settings
        val error = when {
            !settings.isConfigured -> "请先在设置里配置服务连接"
            !Fly2xApi.isValidBaseUrl(settings.baseUrl) -> "服务地址格式不正确"
            else -> null
        }
        _uiState.update {
            it.copy(serverScreenCount = null, serverScreenLoading = error == null, serverScreenError = error)
        }
        if (error != null) return

        serverCheckJob = viewModelScope.launch {
            var count: Int? = null
            var queryError: String? = null
            try {
                val entries = container.api.fetchEntries(
                    baseUrl = settings.baseUrl,
                    token = settings.token,
                    from = date.toString(),
                    to = date.toString(),
                )
                val mappedKeys = settings.mappings.filter { it.enabled }.map { it.metricKey }.toSet()
                count = entries.countScreenTimeEntries(date.toString(), mappedKeys)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                queryError = e.userHint
            } catch (e: Exception) {
                queryError = e.message ?: "读取服务器数据失败"
            }

            _uiState.update {
                if (
                    it.previewDate != date || it.settings.baseUrl != settings.baseUrl ||
                    it.settings.token != settings.token || it.settings.mappings != settings.mappings
                ) {
                    it
                } else {
                    it.copy(serverScreenCount = count, serverScreenLoading = false, serverScreenError = queryError)
                }
            }
        }
    }

    fun onResumed() {
        _uiState.update {
            it.copy(
                afterGate = DateUtils.isAfterSyncGate(),
                usagePermissionGranted = container.usageStatsCollector.hasPermission(),
            )
        }
        refresh()
    }

    fun syncNow() {
        syncDate(_uiState.value.previewDate)
    }

    private fun syncDate(date: LocalDate) {
        if (!DateUtils.isAfterSyncGate()) {
            _uiState.update { it.copy(showGateDialog = true) }
            return
        }
        if (_uiState.value.syncing) return

        _uiState.update { it.copy(syncing = true, message = null) }
        viewModelScope.launch {
            val result = runCatching { container.syncUseCase.sync(SyncMode.MANUAL, date) }
                .getOrElse { SyncResult.Failure(it.message ?: "同步失败", retryable = false) }
            _uiState.update { it.copy(syncing = false) }

            when (result) {
                is SyncResult.Success -> {
                    setMessage("$date：${result.message}", isError = false)
                    refresh()
                }

                is SyncResult.Failure -> {
                    setMessage("$date：${result.message}", isError = true)
                    refreshServerScreenCount()
                }
            }
        }
    }

    fun previousPreviewDay() {
        if (_uiState.value.syncing) return
        val minDate = DateUtils.yesterday().minusDays(6)
        val next = _uiState.value.previewDate.minusDays(1)
        if (next.isBefore(minDate)) return
        selectPreviewDate(next)
    }

    fun nextPreviewDay() {
        if (_uiState.value.syncing) return
        val target = _uiState.value.previewDate.plusDays(1)
        if (target.isAfter(DateUtils.yesterday())) return
        selectPreviewDate(target)
    }

    private fun selectPreviewDate(date: LocalDate) {
        _uiState.update {
            it.copy(
                previewDate = date,
                screenRows = emptyList(),
                serverScreenCount = null,
                serverScreenLoading = true,
                serverScreenError = null,
            )
        }
        refresh()
    }

    fun openManualSheet() {
        val date = _uiState.value.previewDate
        viewModelScope.launch {
            val entry = runCatching { container.manualEntryStore.entry(date.toString()) }.getOrNull()
            if (_uiState.value.previewDate != date) return@launch
            _uiState.update {
                it.copy(
                    showManualSheet = true,
                    manualEntry = entry ?: ManualEntry(),
                    manualDate = date,
                )
            }
        }
    }

    fun closeManualSheet() {
        _uiState.update { it.copy(showManualSheet = false) }
    }

    /** 锻炼页输入变化时调用：更新 UI 并持久化到当天手动补录记录，供同步一并上传。 */
    fun setWorkoutCount(kind: WorkoutKind, value: String) {
        if (value.isNotEmpty() && value.toIntOrNull() == null) return
        _uiState.update {
            when (kind) {
                WorkoutKind.SQUATS -> it.copy(squats = value)
                WorkoutKind.PUSH_UPS -> it.copy(pushUps = value)
            }
        }
        val date = _uiState.value.previewDate.toString()
        viewModelScope.launch {
            workoutMutex.withLock {
                val entry = runCatching { container.manualEntryStore.entry(date) }.getOrNull() ?: ManualEntry()
                val updated = when (kind) {
                    WorkoutKind.SQUATS -> entry.copy(squats = value.toIntOrNull())
                    WorkoutKind.PUSH_UPS -> entry.copy(pushUps = value.toIntOrNull())
                }.copy(updatedAt = System.currentTimeMillis())
                runCatching { container.manualEntryStore.save(date, updated) }
            }
        }
    }

    fun clearWorkoutCount(kind: WorkoutKind) = setWorkoutCount(kind, "")

    private fun loadWorkoutCounts(date: LocalDate) {
        viewModelScope.launch {
            val entry = runCatching { container.manualEntryStore.entry(date.toString()) }.getOrNull()
            if (_uiState.value.previewDate != date) return@launch
            _uiState.update {
                it.copy(
                    squats = entry?.squats?.toString().orEmpty(),
                    pushUps = entry?.pushUps?.toString().orEmpty(),
                )
            }
        }
    }

    fun saveManualEntry(entry: ManualEntry, syncAfterSave: Boolean) {
        val date = _uiState.value.manualDate
        viewModelScope.launch {
            workoutMutex.withLock {
                val existing = runCatching { container.manualEntryStore.entry(date.toString()) }.getOrNull()
                val merged = entry.copy(
                    squats = existing?.squats,
                    pushUps = existing?.pushUps,
                    updatedAt = System.currentTimeMillis(),
                )
                runCatching { container.manualEntryStore.save(date.toString(), merged) }
                    .onFailure {
                        setMessage("保存失败：${it.message.orEmpty()}", isError = true)
                        return@launch
                    }
            }

            _uiState.update { it.copy(showManualSheet = false) }

            if (!syncAfterSave) {
                setMessage("手动数据已保存", isError = false)
                refresh()
                return@launch
            }

            if (!DateUtils.isAfterSyncGate()) {
                setMessage("已保存。当前早于 8:00，只保存不上传", isError = false)
                refresh()
                return@launch
            }

            syncDate(date)
        }
    }

    fun dismissGateDialog() {
        _uiState.update { it.copy(showGateDialog = false) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun setMessage(text: String, isError: Boolean) {
        _uiState.update { it.copy(message = text, messageIsError = isError) }
    }

    private fun applyAutoResult(result: AutoCheckResult) {
        lastGateResult = result
        refreshAutoStatus()
        when (result) {
            is AutoCheckResult.Backfilled -> {
                setMessage("已自动补传 ${result.count} 项昨日数据", isError = false)
                refresh()
            }

            is AutoCheckResult.Failed -> setMessage("自动补传失败：${result.message}", isError = true)
            else -> Unit
        }
    }

    private fun refreshAutoStatus() {
        val status = computeAutoStatus(_uiState.value.settings, lastGateResult)
        _uiState.update { it.copy(autoStatus = status) }
    }

    private fun computeAutoStatus(settings: AppSettings, result: AutoCheckResult?): AutoStatusUi {
        val today = DateUtils.today().toString()
        return when {
            !settings.isConfigured -> AutoStatusUi(
                label = "未配置",
                tone = StatusTone.WARNING,
                headline = "先完成服务连接",
                detail = "填写服务地址与 API Token 后即可自动补传",
            )

            !settings.autoCheckEnabled -> AutoStatusUi(
                label = "已关闭",
                tone = StatusTone.NEUTRAL,
                headline = "自动补传已关闭",
                detail = "可以在设置里重新开启",
            )

            !DateUtils.isAfterSyncGate() -> AutoStatusUi(
                label = "未到 8 点",
                tone = StatusTone.WARNING,
                headline = "早上 8:00 后自动检查",
                detail = "服务器按 UTC 判定日期，8 点前同步可能被拒绝",
            )

            result is AutoCheckResult.Backfilled -> AutoStatusUi(
                label = "已补传",
                tone = StatusTone.SUCCESS,
                headline = "已自动补传 ${result.count} 项",
                detail = "检查完成于 ${DateUtils.formatTime(result.at)}",
            )

            result is AutoCheckResult.UpToDate -> AutoStatusUi(
                label = "已是最新",
                tone = StatusTone.SUCCESS,
                headline = "服务器已有昨日数据",
                detail = "检查完成于 ${DateUtils.formatTime(result.at)}",
            )

            result is AutoCheckResult.Failed -> AutoStatusUi(
                label = "失败",
                tone = StatusTone.DANGER,
                headline = "自动补传失败",
                detail = result.message,
            )

            result is AutoCheckResult.Busy -> AutoStatusUi(
                label = "检查中",
                tone = StatusTone.WARNING,
                headline = "正在检查服务器数据",
                detail = "请稍候",
            )

            settings.lastAutoCheckDate == today -> AutoStatusUi(
                label = "今日已检查",
                tone = StatusTone.SUCCESS,
                headline = "今天的自动检查已完成",
                detail = settings.lastAutoCheckSummary.orEmpty(),
            )

            else -> AutoStatusUi(
                label = "待检查",
                tone = StatusTone.NEUTRAL,
                headline = "进入前台后自动检查",
                detail = "只补传服务器缺失的指标，不覆盖已有记录",
            )
        }
    }

    private fun buildScreenRows(snapshot: CollectSnapshot): List<MetricRowUi> =
        snapshot.settings.mappings
            .filter { it.enabled }
            .map { mapping ->
                val minutes = if (mapping.packageName == DefaultMappings.SCREEN_TOTAL_PACKAGE) {
                    snapshot.collected.usageTotalMinutes
                } else {
                    snapshot.collected.usagePerPackageMinutes[mapping.packageName]
                }
                val record = snapshot.build.valueOf(mapping.metricKey)
                MetricRowUi(
                    label = mapping.label,
                    value = minutes?.let { Formatters.minutes(it.toDouble()) },
                    source = record?.origin?.label(),
                )
            }

    private fun lastSyncText(logs: List<SyncLogEntry>): String {
        val latest = logs.firstOrNull() ?: return "还没有同步记录"
        val trigger = if (latest.trigger == "auto") "自动" else "手动"
        val status = if (latest.ok) "成功" else "失败"
        return "上次$trigger$status · ${DateUtils.formatDateTime(latest.at)}"
    }
}
