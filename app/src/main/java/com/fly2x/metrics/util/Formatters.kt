package com.fly2x.metrics.util

import java.text.DecimalFormat
import kotlin.math.roundToInt

object Formatters {

    private val oneDecimal = DecimalFormat("0.0")
    private val plain = DecimalFormat("0.##")
    private val integer = DecimalFormat("#,###")

    /** 385 -> "6 小时 25 分"，45 -> "45 分钟"。 */
    fun minutes(value: Double): String {
        val total = value.roundToInt().coerceAtLeast(0)
        if (total < 60) return "$total 分钟"
        val hours = total / 60
        val rest = total % 60
        return if (rest == 0) "$hours 小时" else "$hours 小时 $rest 分"
    }

    fun number(value: Double): String =
        if (value == value.roundToInt().toDouble()) {
            integer.format(value.roundToInt())
        } else {
            plain.format(value)
        }

    fun hours(value: Double): String = "${oneDecimal.format(value)} 小时"

    /** 指标 → 展示文本（用于仪表盘预览）。 */
    fun metricText(metricKey: String, value: Double): String = when {
        metricKey == "screen_time_total" || metricKey.startsWith("screen_") -> minutes(value)
        metricKey == "steps" -> "${integer.format(value.roundToInt())} 步"
        metricKey == "sleep_hours" -> hours(value)
        metricKey == "sleep_quality" -> "${number(value)} 分"
        metricKey == "exercise_minutes" -> minutes(value)
        metricKey == "calories_burn" || metricKey == "calories_in" -> "${number(value)} 千卡"
        metricKey == "resting_heart_rate" -> "${number(value)} bpm"
        else -> number(value)
    }

    /** 短标签：用于日志、错误提示里对 Token 脱敏。 */
    fun redactToken(token: String): String = when {
        token.isBlank() -> "(未填写)"
        token.length <= 4 -> "****"
        else -> "****${token.takeLast(4)}"
    }

    fun shortError(message: String, maxLength: Int = 120): String =
        if (message.length <= maxLength) message else message.take(maxLength - 1) + "…"
}
