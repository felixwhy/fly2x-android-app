package com.fly2x.metrics.data.remote

/**
 * 网站 API 的统一异常。
 *
 * - [status] = 0 表示网络层失败（连接、超时等）；
 * - [code] 对应响应里的 `error.code`，客户端只按它分支；
 * - [retryable] 仅对 429 / 5xx / 网络错误为 true，由调用方决定是否重试。
 */
class ApiException(
    val status: Int,
    val code: String,
    message: String,
    val fieldErrors: Map<String, String> = emptyMap(),
    val retryable: Boolean = false,
) : Exception(message) {

    val isAuthError: Boolean get() = status == 401 || status == 403

    val missingReadAbility: Boolean
        get() = status == 403 && (message.orEmpty().contains("life:read"))

    val missingWriteAbility: Boolean
        get() = status == 403 && (message.orEmpty().contains("life:write"))

    /** 给用户看的一句话说明。 */
    val userHint: String
        get() = when {
            status == 0 -> message.orEmpty().ifBlank { "网络连接失败" }
            status == 401 -> "Token 无效或已过期，请到网站「个人资料 → API 令牌」重新生成"
            missingReadAbility -> "令牌缺少 life:read 作用域，无法读取服务器已有数据"
            missingWriteAbility -> "令牌缺少 life:write 作用域，无法写入数据"
            status == 403 -> "令牌权限不足：${message.orEmpty()}"
            status == 422 -> fieldErrors.entries.firstOrNull()?.let { (field, error) ->
                "校验失败（$field）：$error"
            } ?: "请求校验失败，请检查指标 key 与数值"
            status == 429 -> "请求过于频繁，请稍后重试"
            status >= 500 -> "服务器错误（HTTP $status），请稍后重试"
            else -> message.orEmpty().ifBlank { "请求失败（HTTP $status）" }
        }

    companion object {
        fun network(message: String): ApiException =
            ApiException(status = 0, code = "network_error", message = message, retryable = true)

        fun defaultCodeFor(status: Int): String = when (status) {
            401 -> "unauthenticated"
            403 -> "forbidden"
            404 -> "not_found"
            422 -> "validation_failed"
            429 -> "too_many_requests"
            else -> if (status >= 500) "server_error" else "unexpected"
        }
    }
}
