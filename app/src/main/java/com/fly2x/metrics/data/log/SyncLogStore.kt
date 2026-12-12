package com.fly2x.metrics.data.log

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.logDataStore by preferencesDataStore(name = "fly2x_sync_logs")

/** 同步日志：[trigger] 为 auto / manual，[date] 为数据日期，旧日志可能未记录。 */
data class SyncLogEntry(
    val at: Long,
    val trigger: String,
    val ok: Boolean,
    val created: Int = 0,
    val updated: Int = 0,
    val skipped: Int = 0,
    val message: String = "",
    val date: String? = null,
)

class SyncLogStore(context: Context) {

    private val dataStore = context.applicationContext.logDataStore

    val logs: Flow<List<SyncLogEntry>> = dataStore.data.map { prefs ->
        SyncLogJson.decode(prefs[Keys.LOGS])
    }

    suspend fun append(entry: SyncLogEntry) {
        dataStore.edit { prefs ->
            val current = SyncLogJson.decode(prefs[Keys.LOGS])
            val next = (listOf(entry) + current).take(MAX_ENTRIES)
            prefs[Keys.LOGS] = SyncLogJson.encode(next)
        }
    }

    suspend fun latest(): SyncLogEntry? = logs.first().firstOrNull()

    private object Keys {
        val LOGS = stringPreferencesKey("logs")
    }

    companion object {
        const val MAX_ENTRIES = 20
    }
}

internal object SyncLogJson {

    fun encode(entries: List<SyncLogEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("at", entry.at)
                    .put("trigger", entry.trigger)
                    .put("ok", entry.ok)
                    .put("created", entry.created)
                    .put("updated", entry.updated)
                    .put("skipped", entry.skipped)
                    .put("message", entry.message)
                    .put("date", entry.date),
            )
        }
        return array.toString()
    }

    fun decode(raw: String?): List<SyncLogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(
                        SyncLogEntry(
                            at = item.optLong("at"),
                            trigger = item.optString("trigger").ifBlank { "manual" },
                            ok = item.optBoolean("ok"),
                            created = item.optInt("created"),
                            updated = item.optInt("updated"),
                            skipped = item.optInt("skipped"),
                            message = item.optString("message"),
                            date = item.optString("date").takeUnless { it.isBlank() || it == "null" },
                        ),
                    )
                }
            }
        }.getOrElse { emptyList() }
    }
}
