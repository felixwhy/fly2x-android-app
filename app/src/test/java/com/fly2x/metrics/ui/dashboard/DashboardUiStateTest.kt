package com.fly2x.metrics.ui.dashboard

import com.fly2x.metrics.ui.components.StatusTone
import com.fly2x.metrics.util.DateUtils
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardUiStateTest {

    private val date = LocalDate.of(2026, 11, 10)

    @Test
    fun dateLabelsAlwaysFollowTheSelectedDate() {
        val nextDate = date.minusDays(1)
        val state = DashboardUiState(previewDate = date).copy(previewDate = nextDate)

        assertEquals(DateUtils.formatDate(nextDate), state.previewDateLabel)
        assertTrue(state.serverScreenStatusText.startsWith("$nextDate · "))
    }

    @Test
    fun showsTheSelectedDayAndItsServerRecordCount() {
        val state = DashboardUiState(previewDate = date, serverScreenCount = 3)

        assertEquals("$date · 服务器已有 3 条屏幕时间数据", state.serverScreenStatusText)
        assertEquals(StatusTone.SUCCESS, state.serverScreenStatusTone)
    }

    @Test
    fun doesNotDisplayAnOldCountWhileCheckingAnotherDate() {
        val state = DashboardUiState(previewDate = date, serverScreenCount = 3)
            .copy(previewDate = date.minusDays(1), serverScreenLoading = true)

        assertTrue(state.serverScreenStatusText.contains("正在查询"))
        assertFalse(state.serverScreenStatusText.contains("3 条"))
    }

    @Test
    fun distinguishesNoRecordsFromAQueryFailure() {
        val empty = DashboardUiState(previewDate = date, serverScreenCount = 0)
        val failed = DashboardUiState(previewDate = date, serverScreenError = "网络连接失败")

        assertTrue(empty.serverScreenStatusText.contains("0 条"))
        assertTrue(failed.serverScreenStatusText.contains("查询失败"))
        assertFalse(failed.serverScreenStatusText.contains("0 条"))
        assertEquals(StatusTone.WARNING, failed.serverScreenStatusTone)
    }
}
