package com.zwz.offlineledger.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 201 批：投资方向色 / 完全取回态色与徽标的纯 JVM 契约。 */
class InvestmentDisplayTest {
    @Test
    fun `01 投入与收回是两种不同颜色`() {
        assertNotEquals(InvestmentDisplay.accent(1), InvestmentDisplay.accent(-1))
    }

    @Test
    fun `02 已完全取回是第三种颜色`() {
        val closed = InvestmentDisplay.accent(-1, "CLOSED")
        assertNotEquals(closed, InvestmentDisplay.accent(-1))
        assertNotEquals(closed, InvestmentDisplay.accent(1))
        assertEquals(closed, InvestmentDisplay.accent(1, "CLOSED"))
    }

    @Test
    fun `03 徽标只在 CLOSED 出现`() {
        assertEquals("已结清", InvestmentDisplay.closedBadge("CLOSED"))
        assertNull(InvestmentDisplay.closedBadge("OPEN"))
        assertNull(InvestmentDisplay.closedBadge(null))
    }

    @Test
    fun `04 箭头仍按方向区分`() {
        assertNotEquals(InvestmentDisplay.arrow(1), InvestmentDisplay.arrow(-1))
    }
}
