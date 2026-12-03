package com.zwz.offlineledger.data

import com.zwz.offlineledger.data.paging.RecordFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 120 批：删掉概览区币种行的依据。
 *
 * showMonthOverview() 要求 activeCount() == 0，而 currencyCode 计入
 * activeCount —— 所以概览可见时 overview.currencyCode 必为 null，
 * 「当前币种：xxx」是永远走不到的死分支，整行恒定显示「全部币种…」。
 * 若以后放开这个前提，本测试会挂，提醒重新审视是否需要恢复币种说明。
 */
class DetailOverviewCurrencyTest {

    @Test
    fun `overview visible implies no currency filter`() {
        val f = RecordFilter.currentMonth()
        assertTrue(f.showMonthOverview())
        assertEquals(0, f.activeCount())
        assertNull(f.currencyCode)
    }

    @Test
    fun `picking a currency hides the whole month overview`() {
        val f = RecordFilter.currentMonth().copy(currencyCode = "CNY")
        assertEquals(1, f.activeCount())
        assertFalse(f.showMonthOverview())
    }

    @Test
    fun `any single condition also hides overview`() {
        for (f in listOf(
            RecordFilter.currentMonth().copy(accountId = 7L),
            RecordFilter.currentMonth().copy(tagName = "家用"),
            RecordFilter.currentMonth().copy(fromDate = 20261101)
        )) {
            assertFalse(f.showMonthOverview())
        }
    }
}
