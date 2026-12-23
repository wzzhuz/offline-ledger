package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 199 批：双线对账 / 双条件阈值 / 打结点间对比。 */
class InvestmentAnalysisTest {
    private val knot = KnotPointRow(1L, 9L, 1000L, 10800000L)
    private fun closed(id: Long, gain: Long) = SecurityRow(
        id, 9L, "股票$id", 0L, 900L, 10000000L, 10000000L + gain, 0L,
        null, null
    )

    @Test fun realizedAndFloatingGain() {
        assertEquals(800000L, InvestmentAnalysisEngine.realizedGain(closed(1L, 800000L)))
        val open = SecurityRow(2L, 9L, "未清仓", 0L, null, 10000000L, null, 1000L,
            10500000L, 1000L)
        assertEquals(499000L, InvestmentAnalysisEngine.floatingGain(open))
        assertEquals(1299000L, InvestmentAnalysisEngine.stockGainTotal(listOf(closed(1L, 800000L), open)))
    }

    @Test fun knotGainAndImpliedCash() {
        assertEquals(800000L, InvestmentAnalysisEngine.knotGain(10000000L, 10800000L))
        val open = SecurityRow(2L, 9L, "未清仓", 0L, null, 10000000L, null, 0L,
            4200000L, 1000L)
        assertEquals(6600000L, InvestmentAnalysisEngine.impliedCash(10800000L, listOf(open)))
        assertEquals(4200000L, InvestmentAnalysisEngine.markValueTotal(listOf(open)))
    }

    @Test fun threshold_doubleCondition() {
        val cfg = AnalysisConfig()
        // 大额账户：1% × 100000.00 元 = 1000.00 元 > 固定 100.00 元
        assertEquals(100000L, InvestmentAnalysisEngine.threshold(10000000L, cfg))
        // 小额账户：固定 100.00 元兜底，防比例误判
        assertEquals(10000L, InvestmentAnalysisEngine.threshold(1000L, cfg))
        assertEquals(100L, InvestmentAnalysisEngine.thresholdBasis(0L))
        assertTrue(InvestmentAnalysisEngine.exceeds(200000L, 10000000L, cfg))
        assertFalse(InvestmentAnalysisEngine.exceeds(10000L, 10000000L, cfg))
        assertFalse(InvestmentAnalysisEngine.exceeds(5000L, 1000L, cfg))
    }

    @Test fun crossCheck_consistent() {
        val rows = listOf(closed(1L, 800000L))
        val c = InvestmentAnalysisEngine.crossCheck(knot, 10000000L, rows)
        assertEquals(0L, c.gainLineDiffCents)
        assertEquals(0L, c.balanceLineDiffCents)
        assertEquals(10800000L, c.impliedCashCents)
        assertFalse(c.exceeded)
        assertTrue(c.reasons.isEmpty())
    }

    @Test fun crossCheck_exceeded_onlyPrompt() {
        val rows = listOf(closed(1L, 100000L)) // 少登记 7000.00 元收益
        val c = InvestmentAnalysisEngine.crossCheck(knot, 10000000L, rows)
        assertEquals(-700000L, c.gainLineDiffCents)
        assertTrue(c.exceeded)
        assertEquals(7, c.reasons.size)
        // 只读派生：结果对象里没有任何写库句柄
        assertTrue(c.reasons.all { it.isNotBlank() })
    }

    @Test fun knotTimeline_vsPrevious() {
        val k1 = KnotPointRow(1L, 9L, 0L, 10000000L)
        val k2 = KnotPointRow(2L, 9L, 365L * 24 * 3600 * 1000, 10800000L)
        val byKnot = mapOf(k1.id to 10000000L, k2.id to 10000000L)
        val list = InvestmentAnalysisEngine.knotTimeline(
            listOf(k1, k2),
            netInOf = { byKnot[it.id] ?: 0L },
            flowsOf = { emptyList() }
        )
        assertEquals(2, list.size)
        assertEquals(null, list[0].vsPrevious)
        val d = list[1].vsPrevious!!
        assertEquals(800000L, d.deltaRemainingCents)
        assertEquals(800000L, d.deltaGainCents)
        assertEquals(0L, d.intervalNetInCents)
        assertEquals("分母：上一个打结点净投入", d.denominatorLabel)
        assertEquals(800000L, list[1].gainCents)
    }

    @Test fun triple_degradesWhenXirrNoSolution() {
        val t = InvestmentAnalysisEngine.tripleFor(
            800000L, 10000000L, 0L, 365L * 24 * 3600 * 1000,
            listOf(0L to 100L, 1000L to 200L)
        )
        assertTrue(t.simple != null)
        assertTrue(t.cagr != null)
        assertTrue(t.xirr == null)
        assertTrue(t.xirrDegraded)
    }
}
