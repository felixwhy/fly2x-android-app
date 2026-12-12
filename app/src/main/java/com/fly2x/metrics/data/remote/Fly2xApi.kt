package com.fly2x.metrics.data.remote

import com.fly2x.metrics.data.settings.MetricInfo
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.math.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * fly2x.com 生活指标 API 客户端（OkHttp + org.json，避免额外编译器插件）。
 *
 * 关键契约：
 * - 写入必须发送**裸 JSON 数组**，不能包 `{"records": [...]}`；
 * - 批量最多 100 条，超出自动分片；
 * - 指标必须存在且启用，调用方需先用 [fetchMetrics] 拿白名单；
 * - 认证走 `Authorization: Bearer <token>`。
 */
class Fly2xApi(
    private val client: OkHttpClient = defaultClient(),
) {

    suspend fun fetchMetrics(baseUrl: String, token: String): List<MetricInfo> = withContext(Dispatchers.IO) {
        val request = authorized(token)
            .url("${normalizeBaseUrl(baseUrl)}/api/v1/metrics")
            .get()
            .build()
        parseMetrics(execute(request))
    }

    /** 读取指定日期区间的全部记录，自动遍历服务器分页。 */
    suspend fun fetchEntries(
        baseUrl: String,
        token: String,
        from: String,
        to: String,
    ): List<ServerEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<ServerEntry>()
        var page = 1
        var lastPage: Int
        do {
            ensureActive()
            val url = "${normalizeBaseUrl(baseUrl)}/api/v1/life-entries".toHttpUrl().newBuilder()
                .addQueryParameter("from", from)
                .addQueryParameter("to", to)
                .addQueryParameter("per_page", "500")
                .addQueryParameter("page", page.toString())
                .build()
            val request = authorized(token).url(url).get().build()
            val body = execute(request)
            entries += parseEntries(body)
            val meta = JSONObject(body).optJSONObject("meta")
            lastPage = (meta?.optJSONObject("pagination") ?: meta)?.optInt("last_page", page) ?: page
            page++
        } while (page <= lastPage)
        entries
    }

    /** 批量写入；任一分片失败即抛出 [UploadException]，其中带有已完成部分的汇总。 */
    suspend fun postEntries(
        baseUrl: String,
        token: String,
        records: List<SyncRecord>,
    ): WriteSummary = withContext(Dispatchers.IO) {
        var accumulated = WriteSummary()
        records.chunked(MAX_BATCH_SIZE).forEach { chunk ->
            try {
                accumulated += postChunk(baseUrl, token, chunk)
            } catch (e: ApiException) {
                throw UploadException(accumulated, e)
            }
        }
        accumulated
    }

    private fun postChunk(baseUrl: String, token: String, records: List<SyncRecord>): WriteSummary {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject()
                    .put("date", record.date)
                    .put("metric", record.metric)
                    .put("value", round2(record.value))
                    .put("source", record.source),
            )
        }
        val request = authorized(token)
            .url("${normalizeBaseUrl(baseUrl)}/api/v1/life-entries")
            .post(array.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return parseWriteSummary(execute(request), records.size)
    }

    private fun authorized(token: String): Request.Builder =
        Request.Builder()
            .header("Authorization", "Bearer ${token.trim()}")
            .header("Accept", "application/json")
            .header("User-Agent", "Fly2xMetrics/1.0.0")

    private fun execute(request: Request): String {
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw parseApiException(response.code, body)
                body
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException.network(describeNetworkError(e))
        }
    }

    private fun parseMetrics(body: String): List<MetricInfo> = runCatching {
        val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
        buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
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
    }.getOrElse {
        throw ApiException(status = 200, code = "invalid_response", message = "指标列表响应格式不正确")
    }

    private fun parseEntries(body: String): List<ServerEntry> = runCatching {
        val data = JSONObject(body).optJSONArray("data") ?: error("记录列表缺少 data 数组")
        buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val metric = item.optString("metric")
                if (metric.isBlank()) continue
                val rawValue = item.opt("value")
                val value = when (rawValue) {
                    is Number -> rawValue.toDouble().takeIf { it.isFinite() }
                    is String -> rawValue.toDoubleOrNull()?.takeIf { it.isFinite() }
                    else -> null
                }
                add(ServerEntry(date = item.optString("date"), metric = metric, value = value))
            }
        }
    }.getOrElse {
        throw ApiException(status = 200, code = "invalid_response", message = "记录列表响应格式不正确")
    }

    private fun parseWriteSummary(body: String, fallbackTotal: Int): WriteSummary = runCatching {
        val root = JSONObject(body)
        val summary = root.optJSONObject("meta")?.optJSONObject("summary")
        if (summary != null) {
            WriteSummary(
                created = summary.optInt("created"),
                updated = summary.optInt("updated"),
                total = summary.optInt("total", fallbackTotal),
            )
        } else {
            val data = root.optJSONArray("data") ?: JSONArray()
            var created = 0
            var updated = 0
            for (index in 0 until data.length()) {
                when (data.optJSONObject(index)?.optString("status")) {
                    "created" -> created++
                    "updated" -> updated++
                }
            }
            WriteSummary(created = created, updated = updated, total = data.length())
        }
    }.getOrElse { WriteSummary(total = fallbackTotal) }

    private fun parseApiException(status: Int, body: String): ApiException {
        if (body.isBlank()) {
            return ApiException(
                status = status,
                code = ApiException.defaultCodeFor(status),
                message = "HTTP $status",
                retryable = status == 429 || status >= 500,
            )
        }
        return runCatching {
            val root = JSONObject(body)
            val error = root.optJSONObject("error")
            val code = error?.optString("code").orEmpty().ifBlank { ApiException.defaultCodeFor(status) }
            val message = error?.optString("message").orEmpty().ifBlank {
                root.optString("message").ifBlank { "HTTP $status" }
            }
            val fields = buildMap {
                val errors = root.optJSONObject("errors") ?: return@buildMap
                errors.keys().forEach { field ->
                    val value = errors.optJSONArray(field)?.optString(0)
                        ?: errors.optString(field)
                    if (value.isNotBlank()) put(field, value)
                }
            }
            ApiException(
                status = status,
                code = code,
                message = message,
                fieldErrors = fields,
                retryable = status == 429 || status >= 500,
            )
        }.getOrElse {
            ApiException(
                status = status,
                code = ApiException.defaultCodeFor(status),
                message = "HTTP $status",
                retryable = status == 429 || status >= 500,
            )
        }
    }

    private fun describeNetworkError(e: IOException): String = when (e) {
        is UnknownHostException -> "无法解析服务器地址，请检查网络或服务地址"
        is SocketTimeoutException -> "连接超时，请检查网络后重试"
        is SSLException -> "HTTPS 连接失败：${e.message.orEmpty()}"
        else -> "网络连接失败：${e.message.orEmpty()}"
    }

    companion object {
        const val MAX_BATCH_SIZE = 100
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        /** 允许用户只填 `fly2x.com`，自动补全 https 并去掉末尾斜杠。 */
        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }

        fun isValidBaseUrl(raw: String): Boolean =
            normalizeBaseUrl(raw).toHttpUrlSafe() != null

        private fun String.toHttpUrlSafe() = runCatching { toHttpUrl() }.getOrNull()

        private fun round2(value: Double): Double = round(value * 100) / 100
    }
}

/** 分片上传中途失败：已完成部分在 [summary] 里。 */
class UploadException(
    val summary: WriteSummary,
    val error: ApiException,
) : Exception(error.message, error)
