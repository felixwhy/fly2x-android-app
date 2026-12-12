package com.fly2x.metrics.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fly2x.metrics.data.apps.InstalledApp
import com.fly2x.metrics.data.remote.ApiException
import com.fly2x.metrics.data.remote.Fly2xApi
import com.fly2x.metrics.data.settings.DefaultMappings
import com.fly2x.metrics.data.settings.MetricCache
import com.fly2x.metrics.data.settings.MetricInfo
import com.fly2x.metrics.data.settings.PackageMetricMapping
import com.fly2x.metrics.di.AppContainer
import com.fly2x.metrics.domain.AutoCheckResult
import com.fly2x.metrics.util.DateUtils
import com.fly2x.metrics.util.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkoutMetricKeyKind { SQUATS, PUSH_UPS }

data class TestResultUi(
    val ok: Boolean,
    val message: String,
)

data class SettingsUiState(
    val baseUrl: String = DefaultMappings.DEFAULT_BASE_URL,
    val token: String = "",
    val showToken: Boolean = false,
    val autoCheckEnabled: Boolean = true,
    val mappings: List<PackageMetricMapping> = DefaultMappings.items,
    val squatsMetricKey: String = DefaultMappings.DEFAULT_SQUATS_METRIC_KEY,
    val pushUpsMetricKey: String = DefaultMappings.DEFAULT_PUSH_UPS_METRIC_KEY,
    val knownMetricKeys: Set<String> = emptySet(),
    /** 网站指标字典（来自 `/api/v1/metrics` 缓存），下拉菜单用。 */
    val availableMetrics: List<MetricInfo> = emptyList(),
    /** 本机有桌面图标的应用，下拉菜单用。 */
    val installedApps: List<InstalledApp> = emptyList(),
    val testing: Boolean = false,
    val saving: Boolean = false,
    val checking: Boolean = false,
    val dirty: Boolean = false,
    val testResult: TestResultUi? = null,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val usagePermissionGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val lastAutoCheckText: String = "还没有自动检查记录",
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            container.settingsRepository.settings.collect { settings ->
                _uiState.update { state ->
                    val autoText = if (settings.lastAutoCheckDate == null) {
                        "还没有自动检查记录"
                    } else {
                        "上次检查 ${settings.lastAutoCheckDate} ${settings.lastAutoCheckSummary.orEmpty()}".trim()
                    }
                    if (state.dirty) {
                        state.copy(lastAutoCheckText = autoText)
                    } else {
                        state.copy(
                            baseUrl = settings.baseUrl,
                            token = settings.token,
                            autoCheckEnabled = settings.autoCheckEnabled,
                            mappings = settings.mappings,
                            squatsMetricKey = settings.squatsMetricKey,
                            pushUpsMetricKey = settings.pushUpsMetricKey,
                            dirty = false,
                            lastAutoCheckText = autoText,
                        )
                    }
                }
            }
        }
        refreshPermissions()
        loadInstalledApps()
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            val apps = runCatching { container.installedAppsProvider.load() }
                .getOrElse { emptyList() }
            _uiState.update { it.copy(installedApps = apps) }
        }
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            val cache = runCatching { container.settingsRepository.metricCache() }.getOrNull()
            _uiState.update {
                it.copy(
                    usagePermissionGranted = container.usageStatsCollector.hasPermission(),
                    batteryOptimizationIgnored = PermissionUtils.batteryOptimizationIgnored(container.appContext),
                    knownMetricKeys = cache?.keys.orEmpty(),
                    availableMetrics = cache?.metrics.orEmpty(),
                )
            }
            if (_uiState.value.installedApps.isEmpty()) {
                loadInstalledApps()
            }
        }
    }

    fun setBaseUrl(value: String) {
        _uiState.update { it.copy(baseUrl = value, dirty = true, message = null) }
    }

    fun setToken(value: String) {
        _uiState.update { it.copy(token = value, dirty = true, message = null) }
    }

    fun toggleShowToken() {
        _uiState.update { it.copy(showToken = !it.showToken) }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoCheckEnabled = enabled, dirty = true) }
        viewModelScope.launch { container.settingsRepository.setAutoCheckEnabled(enabled) }
    }

    fun updateMapping(index: Int, mapping: PackageMetricMapping) {
        _uiState.update { state ->
            val next = state.mappings.toMutableList()
            if (index in next.indices) next[index] = mapping
            state.copy(mappings = next, dirty = true)
        }
    }

    fun addMapping() {
        _uiState.update { state ->
            state.copy(
                mappings = state.mappings + PackageMetricMapping(
                    packageName = "",
                    label = "",
                    metricKey = "",
                    enabled = true,
                ),
                dirty = true,
            )
        }
    }

    fun removeMapping(index: Int) {
        _uiState.update { state ->
            val next = state.mappings.toMutableList()
            if (index in next.indices) next.removeAt(index)
            state.copy(mappings = next, dirty = true)
        }
    }

    fun setWorkoutMetricKey(kind: WorkoutMetricKeyKind, value: String) {
        _uiState.update { state ->
            when (kind) {
                WorkoutMetricKeyKind.SQUATS -> state.copy(squatsMetricKey = value, dirty = true, message = null)
                WorkoutMetricKeyKind.PUSH_UPS -> state.copy(pushUpsMetricKey = value, dirty = true, message = null)
            }
        }
    }

    fun restoreDefaultMappings() {
        _uiState.update {
            it.copy(
                mappings = DefaultMappings.items,
                squatsMetricKey = DefaultMappings.DEFAULT_SQUATS_METRIC_KEY,
                pushUpsMetricKey = DefaultMappings.DEFAULT_PUSH_UPS_METRIC_KEY,
                dirty = true,
            )
        }
    }

    fun save() {
        val state = _uiState.value
        if (!Fly2xApi.isValidBaseUrl(state.baseUrl)) {
            setMessage("服务地址格式不正确，请填写形如 https://fly2x.com 的地址", true)
            return
        }
        if (state.token.isBlank()) {
            setMessage("请填写 API Token", true)
            return
        }
        val squatsKey = state.squatsMetricKey.trim()
        val pushUpsKey = state.pushUpsMetricKey.trim()
        if (squatsKey.isBlank() || pushUpsKey.isBlank()) {
            setMessage("请填写深蹲和俯卧撑对应的指标 key", true)
            return
        }
        if (squatsKey == pushUpsKey) {
            setMessage("深蹲和俯卧撑不能使用同一个指标 key", true)
            return
        }
        val mappingKeys = state.mappings.map { it.metricKey.trim() }.toSet()
        if (squatsKey in mappingKeys || pushUpsKey in mappingKeys) {
            setMessage("锻炼指标 key 不能与包名映射里的 key 重复", true)
            return
        }

        val cleaned = state.mappings
            .map {
                it.copy(
                    packageName = it.packageName.trim(),
                    label = it.label.trim(),
                    metricKey = it.metricKey.trim(),
                )
            }
            .filter { it.packageName.isNotEmpty() && it.metricKey.isNotEmpty() }

        viewModelScope.launch {
            _uiState.update { it.copy(saving = true) }
            runCatching {
                container.settingsRepository.setBaseUrl(state.baseUrl.trim())
                container.settingsRepository.setToken(state.token.trim())
                container.settingsRepository.setAutoCheckEnabled(state.autoCheckEnabled)
                container.settingsRepository.setMappings(cleaned)
                container.settingsRepository.setWorkoutMetricKeys(squatsKey, pushUpsKey)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        saving = false,
                        dirty = false,
                        mappings = cleaned,
                        squatsMetricKey = squatsKey,
                        pushUpsMetricKey = pushUpsKey,
                        message = "设置已保存",
                        messageIsError = false,
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        saving = false,
                        message = "保存失败：${error.message.orEmpty()}",
                        messageIsError = true,
                    )
                }
            }
        }
    }

    fun testConnection() {
        val state = _uiState.value
        val baseUrl = Fly2xApi.normalizeBaseUrl(state.baseUrl)
        if (!Fly2xApi.isValidBaseUrl(baseUrl)) {
            _uiState.update { it.copy(testResult = TestResultUi(false, "服务地址格式不正确")) }
            return
        }
        if (state.token.isBlank()) {
            _uiState.update { it.copy(testResult = TestResultUi(false, "请先填写 API Token")) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(testing = true, testResult = null) }
            val yesterday = DateUtils.yesterday().toString()
            try {
                val metrics = container.api.fetchMetrics(baseUrl, state.token.trim())
                val entries = container.api.fetchEntries(baseUrl, state.token.trim(), yesterday, yesterday)
                runCatching {
                    container.settingsRepository.setMetricCache(
                        MetricCache(metrics = metrics, fetchedAt = System.currentTimeMillis()),
                    )
                }
                _uiState.update {
                    it.copy(
                        testing = false,
                        knownMetricKeys = metrics.map { metric -> metric.key }.toSet(),
                        availableMetrics = metrics,
                        testResult = TestResultUi(
                            ok = true,
                            message = "连接成功：可用指标 ${metrics.size} 个，昨日已有记录 ${entries.size} 条",
                        ),
                    )
                }
            } catch (e: ApiException) {
                _uiState.update {
                    it.copy(testing = false, testResult = TestResultUi(ok = false, message = e.userHint))
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        testing = false,
                        testResult = TestResultUi(ok = false, message = "连接失败：${e.message.orEmpty()}"),
                    )
                }
            }
        }
    }

    fun checkNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(checking = true, message = null) }
            val result = runCatching { container.autoSyncGate.checkAndBackfill(force = true) }
                .getOrElse { AutoCheckResult.Failed(it.message.orEmpty(), retryable = false) }
            val (text, isError) = when (result) {
                is AutoCheckResult.Backfilled -> "已补传 ${result.count} 项" to false
                is AutoCheckResult.UpToDate -> "服务器已有昨日数据，无需补传" to false
                AutoCheckResult.BeforeEight -> "现在早于 8:00，暂不能同步" to true
                AutoCheckResult.NotConfigured -> "请先保存服务地址与 API Token" to true
                AutoCheckResult.Disabled -> "自动补传已关闭" to true
                AutoCheckResult.AlreadyChecked -> "今天已经检查过了" to false
                AutoCheckResult.Busy -> "正在检查中，请稍候" to true
                is AutoCheckResult.Failed -> "检查失败：${result.message}" to true
            }
            _uiState.update { it.copy(checking = false, message = text, messageIsError = isError) }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun setMessage(text: String, isError: Boolean) {
        _uiState.update { it.copy(message = text, messageIsError = isError) }
    }
}
