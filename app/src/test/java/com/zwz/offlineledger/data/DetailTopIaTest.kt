package com.zwz.offlineledger.data

import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.data.paging.DetailGranularity
import com.zwz.offlineledger.data.paging.DetailTimeMode
import com.zwz.offlineledger.data.paging.RecordFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 119 批：年粒度左右箭头 + 时间模式三态收进 ⋮。
 *
 * 回归「按年时点 ‹ › 标题与列表都不动」「切全部再切按年被悄悄打回按月」。
 * 纯 JVM，不依赖 Android / Room。
 */
class DetailTopIaTest {

    private val nov = 202611

    @Test
    fun `step is one month for month granularity and twelve for year`() {
        assertEquals(1, RecordFilter(nov).switchStep())
        assertEquals(12, RecordFilter(nov, granularity = DetailGranularity.YEAR).switchStep())
    }

    @Test
    fun `year granularity arrow really moves a whole year`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, granularity = DetailGranularity.YEAR
        )
        val target = MonthRange.shift(f.displayYearMonth(), -1 * f.switchStep())
        assertEquals(202511, target)
        val moved = f.copy(yearMonth = target, revision = f.revision + 1)
        assertEquals(20250101, moved.effectiveFromDate())
        assertEquals(20251231, moved.effectiveToDate())
        assertEquals("2025 年", moved.displayPeriodLabel())
    }

    @Test
    fun `timeMode derives from granularity and allMonths`() {
        assertEquals(DetailTimeMode.MONTH, RecordFilter.currentMonth().timeMode())
        assertEquals(
            DetailTimeMode.YEAR,
            RecordFilter(nov, granularity = DetailGranularity.YEAR).timeMode()
        )
        assertEquals(DetailTimeMode.ALL, RecordFilter(nov, allMonths = true).timeMode())
        assertNull(
            RecordFilter(nov, fromDate = 20261001, toDate = 20261031).timeMode()
        )
    }

    @Test
    fun `all mode keeps granularity so year is not lost`() {
        val year = RecordFilter.currentMonth().copy(
            yearMonth = nov, granularity = DetailGranularity.YEAR
        )
        val all = year.withTimeMode(DetailTimeMode.ALL)
        assertTrue(all.allMonths)
        assertEquals(DetailGranularity.YEAR, all.granularity)
        assertEquals("全部记录", all.displayPeriodLabel())
        val back = all.withTimeMode(DetailTimeMode.YEAR)
        assertFalse(back.allMonths)
        assertEquals(DetailGranularity.YEAR, back.granularity)
        assertEquals("2026 年", back.displayPeriodLabel())
    }

    @Test
    fun `switching mode clears custom range and keeps other conditions`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, accountId = 7L, tagName = "家用",
            fromDate = 20261001, toDate = 20261031,
            periodDisplayName = "2026-10"
        )
        val next = f.withTimeMode(DetailTimeMode.MONTH)
        assertNull(next.fromDate)
        assertNull(next.toDate)
        assertNull(next.periodDisplayName)
        assertEquals(7L, next.accountId)
        assertEquals("家用", next.tagName)
        assertEquals(f.revision + 1, next.revision)
        assertEquals(20261101, next.effectiveFromDate())
    }

    @Test
    fun `time summary says by month or by year`() {
        val month = RecordFilter.currentMonth().copy(yearMonth = nov)
        assertTrue(month.timeSummary().contains("按月 2026-11"))
        val year = RecordFilter.currentMonth().copy(
            yearMonth = nov, granularity = DetailGranularity.YEAR
        )
        assertTrue(year.timeSummary().contains("按年 2026 年"))
    }
}
