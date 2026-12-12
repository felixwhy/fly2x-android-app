package com.fly2x.metrics.data.manual

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.manualDataStore by preferencesDataStore(name = "fly2x_manual")

/**
 * 某一天的手动补录值。字段为 null 表示「没有手动填写」，此时沿用自动采集值。
 */
data class ManualEntry(
    val steps: Int? = null,
    val sleepHours: Double? = null,
    val sleepQuality: Double? = null,
    val exerciseMinutes: Int? = null,
    val caloriesBurn: Int? = null,
    val restingHeartRate: Double? = null,
    val squats: Int? = null,
    val pushUps: Int? = null,
    val updatedAt: Long = 0L,
) {
    val isEmpty: Boolean
        get() = steps == null &&
            sleepHours == null &&
            sleepQuality == null &&
            exerciseMinutes == null &&
            caloriesBurn == null &&
            restingHeartRate == null &&
            squats == null &&
            pushUps == null

    fun hasValueFor(metricKey: String): Boolean = when (metricKey) {
        "steps" -> steps != null
        "sleep_hours" -> sleepHours != null
        "sleep_quality" -> sleepQuality != null
        "exercise_minutes" -> exerciseMinutes != null
        "calories_burn" -> caloriesBurn != null
        "resting_heart_rate" -> restingHeartRate != null
        "squats" -> squats != null
        "push_ups" -> pushUps != null
        else -> false
    }
}

class ManualEntryStore(context: Context) {

    private val dataStore = context.applicationContext.manualDataStore

    val entries: Flow<Map<String, ManualEntry>> = dataStore.data.map { prefs ->
        decode(prefs[Keys.ENTRIES])
    }

    suspend fun entry(date: String): ManualEntry? = entries.first()[date]

    suspend fun save(date: String, entry: ManualEntry) {
        dataStore.edit { prefs ->
            val all = decode(prefs[Keys.ENTRIES]).toMutableMap()
            if (entry.isEmpty) {
                all.remove(date)
            } else {
                all[date] = entry
            }
            prefs[Keys.ENTRIES] = encode(all)
        }
    }

    private fun encode(all: Map<String, ManualEntry>): String {
        val root = JSONObject()
        all.forEach { (date, entry) ->
            val item = JSONObject()
            entry.steps?.let { item.put("steps", it) }
            entry.sleepHours?.let { item.put("sleepHours", it) }
            entry.sleepQuality?.let { item.put("sleepQuality", it) }
            entry.exerciseMinutes?.let { item.put("exerciseMinutes", it) }
            entry.caloriesBurn?.let { item.put("caloriesBurn", it) }
            entry.restingHeartRate?.let { item.put("restingHeartRate", it) }
            entry.squats?.let { item.put("squats", it) }
            entry.pushUps?.let { item.put("pushUps", it) }
            item.put("updatedAt", entry.updatedAt)
            root.put(date, item)
        }
        return root.toString()
    }

    private fun decode(raw: String?): Map<String, ManualEntry> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                root.keys().forEach { date ->
                    val item = root.optJSONObject(date) ?: return@forEach
                    put(
                        date,
                        ManualEntry(
                            steps = item.optIntOrNull("steps"),
                            sleepHours = item.optDoubleOrNull("sleepHours"),
                            sleepQuality = item.optDoubleOrNull("sleepQuality"),
                            exerciseMinutes = item.optIntOrNull("exerciseMinutes"),
                            caloriesBurn = item.optIntOrNull("caloriesBurn"),
                            restingHeartRate = item.optDoubleOrNull("restingHeartRate"),
                            squats = item.optIntOrNull("squats"),
                            pushUps = item.optIntOrNull("pushUps"),
                            updatedAt = item.optLong("updatedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrElse { emptyMap() }
    }

    private fun JSONObject.optIntOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) optDouble(key).toInt() else null

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key) else null

    private object Keys {
        val ENTRIES = stringPreferencesKey("manual_entries")
    }
}
