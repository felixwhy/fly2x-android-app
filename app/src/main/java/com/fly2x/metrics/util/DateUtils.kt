package com.fly2x.metrics.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateUtils {

    /** 自动补传 / 手动同步的时间门槛：本机 08:00。 */
    val SYNC_GATE: LocalTime = LocalTime.of(8, 0)

    fun yesterday(): LocalDate = LocalDate.now().minusDays(1)

    fun today(): LocalDate = LocalDate.now()

    fun startOfDayMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun isAfterSyncGate(now: LocalDateTime = LocalDateTime.now()): Boolean =
        !now.toLocalTime().isBefore(SYNC_GATE)

    fun formatDate(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("M 月 d 日", Locale.CHINA))

    fun formatWeekday(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("EEEE", Locale.CHINA))

    fun formatDateTime(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("M-d HH:mm", Locale.CHINA))

    fun formatTime(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
}
