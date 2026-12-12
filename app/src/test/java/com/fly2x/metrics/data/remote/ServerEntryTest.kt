package com.fly2x.metrics.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerEntryTest {

    private val date = "2026-11-10"

    @Test
    fun countsOnlyScreenTimeEntriesOnTheSelectedDate() {
        val entries = listOf(
            ServerEntry(date, "screen_time_total"),
            ServerEntry(date, "screen_zhihu"),
            ServerEntry(date, "steps"),
            ServerEntry(date, "exercise_minutes"),
            ServerEntry("2026-11-11", "screen_bilibili"),
        )

        assertEquals(2, entries.countScreenTimeEntries(date))
    }

    @Test
    fun includesCustomAppMappingsWithoutDoubleCountingScreenKeys() {
        val entries = listOf(
            ServerEntry(date, "screen_time_total"),
            ServerEntry(date, "wechat_minutes"),
            ServerEntry(date, "steps"),
            ServerEntry("2026-11-11", "wechat_minutes"),
        )

        assertEquals(2, entries.countScreenTimeEntries(date, setOf("screen_time_total", "wechat_minutes")))
    }

    @Test
    fun returnsZeroWhenThereAreNoScreenTimeEntries() {
        assertEquals(0, emptyList<ServerEntry>().countScreenTimeEntries(date))
        assertEquals(0, listOf(ServerEntry(date, "sleep_hours")).countScreenTimeEntries(date))
    }
}
