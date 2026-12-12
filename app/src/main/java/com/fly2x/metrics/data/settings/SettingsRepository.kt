package com.fly2x.metrics.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "fly2x_settings")

/**
 * 全部配置都放在 Preferences DataStore 里：服务地址、Token、自动补传开关、
 * 当日检查标记、包名映射、指标白名单缓存。
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.settingsDataStore

    val settings: Flow<AppSettings> = dataStore.data.map { it.toAppSettings() }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setBaseUrl(baseUrl: String) {
        dataStore.edit { it[Keys.BASE_URL] = baseUrl.trim() }
    }

    suspend fun setToken(token: String) {
        dataStore.edit { it[Keys.TOKEN] = token.trim() }
    }

    suspend fun setAutoCheckEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CHECK_ENABLED] = enabled }
    }

    suspend fun setMappings(mappings: List<PackageMetricMapping>) {
        dataStore.edit { it[Keys.MAPPINGS] = SettingsJson.encodeMappings(mappings) }
    }

    suspend fun setWorkoutMetricKeys(squatsKey: String, pushUpsKey: String) {
        dataStore.edit {
            it[Keys.SQUATS_METRIC_KEY] = squatsKey.trim()
            it[Keys.PUSH_UPS_METRIC_KEY] = pushUpsKey.trim()
        }
    }

    /** 自动检查成功后写入「今天已检查」，失败不写，便于下次打开重试。 */
    suspend fun markAutoCheck(date: String, at: Long, summary: String) {
        dataStore.edit {
            it[Keys.LAST_AUTO_CHECK_DATE] = date
            it[Keys.LAST_AUTO_CHECK_AT] = at
            it[Keys.LAST_AUTO_CHECK_SUMMARY] = summary
        }
    }

    suspend fun metricCache(): MetricCache? =
        SettingsJson.decodeMetrics(dataStore.data.first()[Keys.METRIC_CACHE])

    suspend fun setMetricCache(cache: MetricCache) {
        dataStore.edit { it[Keys.METRIC_CACHE] = SettingsJson.encodeMetrics(cache) }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        baseUrl = this[Keys.BASE_URL] ?: DefaultMappings.DEFAULT_BASE_URL,
        token = this[Keys.TOKEN].orEmpty(),
        autoCheckEnabled = this[Keys.AUTO_CHECK_ENABLED] ?: true,
        lastAutoCheckDate = this[Keys.LAST_AUTO_CHECK_DATE],
        lastAutoCheckAt = this[Keys.LAST_AUTO_CHECK_AT],
        lastAutoCheckSummary = this[Keys.LAST_AUTO_CHECK_SUMMARY],
        mappings = SettingsJson.decodeMappings(this[Keys.MAPPINGS]),
        squatsMetricKey = this[Keys.SQUATS_METRIC_KEY] ?: DefaultMappings.DEFAULT_SQUATS_METRIC_KEY,
        pushUpsMetricKey = this[Keys.PUSH_UPS_METRIC_KEY] ?: DefaultMappings.DEFAULT_PUSH_UPS_METRIC_KEY,
    )

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val TOKEN = stringPreferencesKey("token")
        val AUTO_CHECK_ENABLED = booleanPreferencesKey("auto_check_enabled")
        val LAST_AUTO_CHECK_DATE = stringPreferencesKey("last_auto_check_date")
        val LAST_AUTO_CHECK_AT = longPreferencesKey("last_auto_check_at")
        val LAST_AUTO_CHECK_SUMMARY = stringPreferencesKey("last_auto_check_summary")
        val MAPPINGS = stringPreferencesKey("package_metric_mappings")
        val SQUATS_METRIC_KEY = stringPreferencesKey("squats_metric_key")
        val PUSH_UPS_METRIC_KEY = stringPreferencesKey("push_ups_metric_key")
        val METRIC_CACHE = stringPreferencesKey("metric_cache")
    }
}
