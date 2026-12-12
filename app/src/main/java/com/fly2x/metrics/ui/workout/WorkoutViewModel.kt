package com.fly2x.metrics.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fly2x.metrics.data.manual.ManualEntry
import com.fly2x.metrics.data.remote.ApiException
import com.fly2x.metrics.data.remote.Fly2xApi
import com.fly2x.metrics.data.remote.valueFor
import com.fly2x.metrics.data.settings.AppSettings
import com.fly2x.metrics.di.AppContainer
import com.fly2x.metrics.util.DateUtils
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class WorkoutDataSource { NONE, LOCAL, SERVER }

data class WorkoutUiState(
    val date: LocalDate = DateUtils.yesterday(),
    val squats: String = "",
    val pushUps: String = "",
    val loading: Boolean = false,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val source: WorkoutDataSource = WorkoutDataSource.NONE,
) {
    val dateLabel: String get() = DateUtils.formatDate(date)
    val weekdayLabel: String get() = DateUtils.formatWeekday(date)
    val canGoOlder: Boolean get() = date.isAfter(DateUtils.yesterday().minusDays(6))
    val canGoNewer: Boolean get() = date.isBefore(DateUtils.yesterday())
    val sourceLabel: String
        get() = when (source) {
            WorkoutDataSource.NONE -> "该日期暂无数据"
            WorkoutDataSource.LOCAL -> "本地数据 · 未确认已同步"
            WorkoutDataSource.SERVER -> "服务器数据"
        }
}

class WorkoutViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutUiState())
    val uiState = _uiState.asStateFlow()

    private val workoutMutex = Mutex()
    private var loadJob: Job? = null
    private val dirtyDates = mutableSetOf<String>()
    private var lastSettings: AppSettings? = null

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                val previous = lastSettings
                lastSettings = settings
                if (
                    previous != null && (
                        previous.baseUrl != settings.baseUrl ||
                            previous.token != settings.token ||
                            previous.squatsMetricKey != settings.squatsMetricKey ||
                            previous.pushUpsMetricKey != settings.pushUpsMetricKey
                        )
                ) {
                    loadDate(_uiState.value.date)
                }
            }
        }
        loadDate(_uiState.value.date)
    }

    fun previousDay() = shiftDay(-1)

    fun nextDay() = shiftDay(1)

    /** 主动刷新：丢弃本次会话的本地未同步标记，以服务器数据覆盖显示。 */
    fun refreshFromServer() {
        dirtyDates.remove(_uiState.value.date.toString())
        loadDate(_uiState.value.date)
    }

    /** 数值一改动就保存到所选日期的本地记录，供同步链路上传。 */
    fun setWorkoutCount(kind: WorkoutKind, value: String) {
        if (value.isNotEmpty() && value.toIntOrNull() == null) return
        val date = _uiState.value.date.toString()
        _uiState.update { state ->
            val updated = when (kind) {
                WorkoutKind.SQUATS -> state.copy(squats = value)
                WorkoutKind.PUSH_UPS -> state.copy(pushUps = value)
            }
            updated.copy(source = WorkoutDataSource.LOCAL, message = null)
        }
        dirtyDates += date

        viewModelScope.launch {
            workoutMutex.withLock {
                val existing = runCatching { container.manualEntryStore.entry(date) }.getOrNull()
                    ?: ManualEntry()
                val updated = when (kind) {
                    WorkoutKind.SQUATS -> existing.copy(squats = value.toIntOrNull())
                    WorkoutKind.PUSH_UPS -> existing.copy(pushUps = value.toIntOrNull())
                }.copy(updatedAt = System.currentTimeMillis())
                runCatching { container.manualEntryStore.save(date, updated) }
                    .onFailure { setMessage("保存失败：${it.message.orEmpty()}", isError = true) }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun shiftDay(days: Long) {
        val current = _uiState.value.date
        val target = current.plusDays(days)
        val oldest = DateUtils.yesterday().minusDays(6)
        val newest = DateUtils.yesterday()
        if (target == current || target.isBefore(oldest) || target.isAfter(newest)) return
        _uiState.update { it.copy(date = target, source = WorkoutDataSource.NONE, message = null) }
        loadDate(target)
    }

    private fun loadDate(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, message = null) }
            val key = date.toString()
            val entry = runCatching { container.manualEntryStore.entry(key) }.getOrNull()
            if (_uiState.value.date != date) return@launch

            val dirty = key in dirtyDates
            if (!dirty) {
                _uiState.update {
                    it.copy(
                        squats = entry?.squats?.toString().orEmpty(),
                        pushUps = entry?.pushUps?.toString().orEmpty(),
                        source = if (entry != null) WorkoutDataSource.LOCAL else WorkoutDataSource.NONE,
                    )
                }
            }

            val settings = runCatching { container.settingsRepository.current() }.getOrNull()
            if (settings == null || !settings.isConfigured || !Fly2xApi.isValidBaseUrl(settings.baseUrl)) {
                if (_uiState.value.date == date) {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            message = when {
                                settings == null -> "读取设置失败"
                                !settings.isConfigured -> "请先在设置里配置服务连接"
                                else -> "服务地址格式不正确"
                            },
                            messageIsError = settings == null,
                        )
                    }
                }
                return@launch
            }

            runCatching { container.api.fetchEntries(settings.baseUrl, settings.token, key, key) }
                .onSuccess { entries ->
                    if (_uiState.value.date != date) return@onSuccess
                    if (key in dirtyDates) {
                        _uiState.update { it.copy(loading = false) }
                        return@onSuccess
                    }
                    val serverSquats = entries.valueFor(key, settings.squatsMetricKey)?.toCountText()
                    val serverPushUps = entries.valueFor(key, settings.pushUpsMetricKey)?.toCountText()
                    _uiState.update { state ->
                        state.copy(
                            squats = serverSquats ?: entry?.squats?.toString().orEmpty(),
                            pushUps = serverPushUps ?: entry?.pushUps?.toString().orEmpty(),
                            source = when {
                                serverSquats != null || serverPushUps != null -> WorkoutDataSource.SERVER
                                entry != null -> WorkoutDataSource.LOCAL
                                else -> WorkoutDataSource.NONE
                            },
                            loading = false,
                            message = null,
                        )
                    }
                }
                .onFailure { error ->
                    if (_uiState.value.date == date) {
                        val hint = (error as? ApiException)?.userHint
                            ?: error.message.orEmpty().ifBlank { "读取失败" }
                        _uiState.update {
                            it.copy(loading = false, message = "读取服务器失败：$hint", messageIsError = true)
                        }
                    }
                }
        }
    }

    private fun setMessage(text: String, isError: Boolean) {
        _uiState.update { it.copy(message = text, messageIsError = isError) }
    }
}

private fun Double.toCountText(): String {
    val value = coerceAtLeast(0.0)
    return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}
