package com.zwz.offlineledger.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RecordTimeTextTest {

    /** 支付宝实测原文里的时间，按 Asia/Shanghai 还原成 epochMilli。 */
    private val ts = LocalDateTime.of(2026, 11, 26, 17, 45, 47)
        .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()

    @Test fun externalSourceShowsSeconds() {
        assertEquals("2026-11-26 17:45:47", RecordTimeText.detail(ts, true))
    }

    @Test fun manualRecordStaysAtMinute() {
        assertEquals("2026-11-26 17:45", RecordTimeText.detail(ts, false))
        assertFalse(RecordTimeText.detail(ts, false).endsWith(":47"))
    }

    @Test fun datePartIsFromFrozenZone() {
        assertTrue(RecordTimeText.detail(ts, true).startsWith("2026-11-26 "))
    }
}
