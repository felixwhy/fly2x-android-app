package com.fly2x.metrics.data.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncLogJsonTest {

    @Test
    fun preservesDataDatesForSuccessfulAndFailedSyncs() {
        val logs = listOf(
            SyncLogEntry(at = 1000L, trigger = "manual", ok = true, created = 3, date = "2026-11-10"),
            SyncLogEntry(at = 2000L, trigger = "auto", ok = false, message = "网络错误", date = "2026-11-11"),
        )

        assertEquals(logs, SyncLogJson.decode(SyncLogJson.encode(logs)))
    }

    @Test
    fun retainsLegacyLogsWithoutGuessingTheirDataDate() {
        val raw = """[{"at":1000,"trigger":"manual","ok":true,"created":2,"message":"已上传 2 条"}]"""
        val log = SyncLogJson.decode(raw).single()

        assertNull(log.date)
        assertEquals(2, log.created)
        assertEquals("已上传 2 条", log.message)
        assertEquals(listOf(log), SyncLogJson.decode(SyncLogJson.encode(listOf(log))))
    }

    @Test
    fun treatsNullAndBlankDatesAsUnknown() {
        val raw = """[
            {"at":1,"ok":true,"date":null},
            {"at":2,"ok":true,"date":""},
            {"at":3,"ok":true,"date":"null"}
        ]"""

        val logs = SyncLogJson.decode(raw)
        assertEquals(3, logs.size)
        assertTrue(logs.all { it.date == null })
    }

    @Test
    fun handlesEmptyAndInvalidStoredLogs() {
        assertTrue(SyncLogJson.decode(null).isEmpty())
        assertTrue(SyncLogJson.decode("").isEmpty())
        assertTrue(SyncLogJson.decode("not json").isEmpty())
    }
}
