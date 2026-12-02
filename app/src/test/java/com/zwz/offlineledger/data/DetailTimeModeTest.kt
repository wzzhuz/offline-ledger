package com.zwz.offlineledger.data

import com.zwz.offlineledger.data.paging.FilterField
import com.zwz.offlineledger.data.paging.RecordFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 118 批：时间模式（按月 / 全部 / 范围）是独立显式维度。
 *
 * 回归「加了账户或分类筛选后想按月切换查看却做不到」「顶部显示当前月、
 * 实际却是全部记录」。纯 JVM，不依赖 Android / Room。
 */
class DetailTimeModeTest {

    private val nov = 202611

    @Test
    fun `month mode really filters by month even with other conditions`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, accountId = 7L, tagName = "家用", allMonths = false
        )
        assertEquals(20261101, f.effectiveFromDate())
        assertEquals(20261130, f.effectiveToDate())
        assertEquals(2, f.activeCount())
        assertFalse(f.showMonthOverview())
        assertTrue(f.displayPeriodLabel().contains("2026-11"))
    }

    @Test
    fun `all mode never injects month bounds and title says so`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, accountId = 7L, allMonths = true
        )
        assertNull(f.effectiveFromDate())
        assertNull(f.effectiveToDate())
        assertEquals("全部记录", f.displayPeriodLabel())
        assertTrue(f.timeSummary().contains("全部记录"))
    }

    @Test
    fun `switching months in month mode keeps all other conditions`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, accountId = 7L, allMonths = false
        )
        val moved = f.relocateToMonth(202610)
        assertEquals(7L, moved.accountId)
        assertFalse(moved.allMonths)
        assertEquals(20261001, moved.effectiveFromDate())
        assertEquals(20261031, moved.effectiveToDate())
        assertEquals("2026-10", moved.displayPeriodLabel())
    }

    @Test
    fun `clearing a condition never changes the chosen time mode`() {
        val all = RecordFilter.currentMonth().copy(
            yearMonth = nov, accountId = 7L, allMonths = true
        )
        assertTrue(all.clearField(FilterField.ACCOUNT).allMonths)
        val month = RecordFilter.currentMonth().copy(
            yearMonth = nov, accountId = 7L, allMonths = false
        )
        assertFalse(month.clearField(FilterField.ACCOUNT).allMonths)
    }

    @Test
    fun `clearing an explicit range falls back to month mode`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, fromDate = 20261001, toDate = 20261031
        )
        val next = f.clearField(FilterField.RANGE)
        assertNull(next.fromDate)
        assertNull(next.toDate)
        assertFalse(next.allMonths)
        assertEquals(20261101, next.effectiveFromDate())
    }

    @Test
    fun `explicit range label shows the range not a month`() {
        val f = RecordFilter.currentMonth().copy(
            yearMonth = nov, fromDate = 20261025, toDate = 20261205
        )
        assertFalse(f.displayPeriodLabel().contains("2026-11"))
        assertFalse(f.displayPeriodLabel().contains("不限"))
        assertTrue(f.timeSummary().contains("时间："))
    }
}
