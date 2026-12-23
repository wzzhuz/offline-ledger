package com.zwz.offlineledger.core.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 198 批：投资组卡守恒与简化年化。 */
class InvestmentLotMathTest {
    private fun buy(id: Long, d: Int, v: Long) = LotRecordRow(id, d, v, v)
    private fun exit(id: Long, d: Int, v: Long, principal: Long? = null) =
        LotRecordRow(id, d, v, principal)

    @Test
    fun `一笔买入对多笔取回 收益与账户口径同源`() {
        val r = InvestmentLotMath.summarize(
            1L, RecordLinkRegistry.STATUS_OPEN,
            listOf(buy(1, 20230101, 10000000)),
            listOf(exit(2, 20230601, 3000000), exit(3, 20230901, 3000000),
                   exit(4, 20240101, 4100000, 4000000))
        )
        assertEquals(10000000L, r.investedCents)
        assertEquals(10100000L, r.returnedCents)
        assertEquals(100000L, r.gainCents)
        assertTrue(r.exits.last().isSettlement)
        assertTrue(r.holdDays > 300)
        assertTrue(r.annualRate != null)
    }

    @Test
    fun `Σ组收益等于投入到账差 不产生写库`() {
        val r = InvestmentLotMath.summarize(
            2L, RecordLinkRegistry.STATUS_CLOSED,
            listOf(buy(1, 20220101, 50000000)),
            listOf(exit(2, 20240926, 10013083), exit(3, 20240926, 40052333, 39986917))
        )
        assertEquals(65416L, r.gainCents)
        assertEquals(r.returnedCents - r.investedCents, r.gainCents)
    }

    @Test
    fun `亏损组年化为负且可展示`() {
        val r = InvestmentLotMath.summarize(
            3L, RecordLinkRegistry.STATUS_CLOSED,
            listOf(buy(1, 20230101, 10000000)),
            listOf(exit(2, 20240101, 9200000, 10000000))
        )
        assertEquals(-800000L, r.gainCents)
        assertTrue(r.annualRate!! < 0.0)
    }
}
