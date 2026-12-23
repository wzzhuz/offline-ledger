package com.zwz.offlineledger.engine

import com.zwz.offlineledger.core.record.InvestmentLotMath
import com.zwz.offlineledger.core.record.LotRecordRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 199 批：三口径年化 + 与第 198 批组卡「简化年化」同名同公式。 */
class InvestmentAnnualizedTest {

    @Test fun simpleRate_sameAsInvestmentLotMath() {
        val buys = listOf(LotRecordRow(1L, 20250101, 10000000L, null))
        val exits = listOf(LotRecordRow(2L, 20250701, 10800000L, 10000000L))
        val lot = InvestmentLotMath.summarize(1L, "CLOSED", buys, exits)
        val days = InvestmentAnnualized.holdDays(
            java.time.Instant.parse("2025-01-01T00:00:00Z").toEpochMilli(),
            java.time.Instant.parse("2025-07-01T00:00:00Z").toEpochMilli()
        )
        val own = InvestmentAnnualized.simpleRate(lot.gainCents, lot.investedCents, days)
        assertNotNull(lot.annualRate)
        assertNotNull(own)
        assertEquals(lot.annualRate!!, own!!, 1e-12)
        assertEquals(InvestmentAnnualized.SIMPLE_LABEL, "简化年化（首笔买入至末笔取回）")
    }

    @Test fun simpleRate_invalidDenominator() {
        assertNull(InvestmentAnnualized.simpleRate(100L, 0L, 10))
        assertNull(InvestmentAnnualized.simpleRate(100L, 1000L, 0))
    }

    @Test fun cagr_oneYear() {
        val r = InvestmentAnnualized.cagr(10000000L, 10800000L, 365)
        assertNotNull(r)
        assertEquals(0.08, r!!, 1e-9)
        assertNull(InvestmentAnnualized.cagr(0L, 100L, 365))
        assertNull(InvestmentAnnualized.cagr(100L, 0L, 365))
    }

    @Test fun xirr_simpleTwoFlows() {
        val day = 24L * 3600 * 1000
        val t0 = java.time.Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()
        val flows = listOf(t0 to -10000000L, t0 + 365 * day to 10800000L)
        val r = InvestmentAnnualized.xirr(flows)
        assertNotNull(r)
        assertEquals(0.08, r!!, 1e-4)
    }

    @Test fun xirr_noSolutionDegrades() {
        assertNull(InvestmentAnnualized.xirr(emptyList()))
        assertNull(InvestmentAnnualized.xirr(listOf(0L to -100L)))
        // 全正现金流无解，调用方标「不适用」并降级前两种，不猜值。
        assertNull(InvestmentAnnualized.xirr(listOf(0L to 100L, 1000L to 200L)))
    }

    @Test fun holdDays_businessDays() {
        val a = java.time.Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()
        val b = java.time.Instant.parse("2025-01-11T00:00:00Z").toEpochMilli()
        assertEquals(10, InvestmentAnnualized.holdDays(a, b))
        assertEquals(0, InvestmentAnnualized.holdDays(b, a))
    }
}
