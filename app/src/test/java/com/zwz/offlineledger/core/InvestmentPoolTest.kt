package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.money.Cents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 195 批：成本池重算器的守恒 / 中间态 / 交错顺序验算。 */
class InvestmentPoolTest {
    private fun buy(key: Long, date: Int, yuan: String) = InvestmentPoolRow(
        key, date, 0L, Cents.fromYuan(yuan).value, true
    )
    private fun ret(key: Long, date: Int, yuan: String, settle: Boolean = false) = InvestmentPoolRow(
        key, date, 0L, Cents.fromYuan(yuan).value, false, settle
    )
    private fun yuan(v: Long) = Cents(v).toYuanString()

    @Test
    fun `取回笔数大于买入笔数 灵活定期分批取回收敛`() {
        val rows = listOf(
            buy(1, 20230101, "100000"),
            ret(2, 20230601, "30000"),
            ret(3, 20230901, "30000"),
            ret(4, 20240101, "41000")
        )
        val r = InvestmentPool.recompute(rows)
        assertEquals(10000000L, r.totalInvestedCents)
        assertEquals(10100000L, r.totalReturnedCents)
        assertEquals(100000L, r.gainCents)          // +1000.00 元
        assertEquals(0L, r.endingPoolCents)
        assertEquals(4000000L, r.principals[4])     // 结算行本金 = 池余额 40000
        assertEquals(3000000L, r.principals[2])
        assertEquals(4L, r.settlementKey)
        assertTrue(r.warnings.isEmpty())
    }

    @Test
    fun `取回笔数小于买入笔数 多入一出收敛`() {
        val rows = listOf(
            buy(1, 20230101, "60000"),
            buy(2, 20230401, "40000"),
            ret(3, 20250101, "101500")
        )
        val r = InvestmentPool.recompute(rows)
        assertEquals(10000000L, r.principals[3])
        assertEquals(150000L, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
    }

    @Test
    fun `一笔买入对多笔取回 不依赖互链`() {
        val rows = listOf(
            buy(10, 20220101, "500000"),
            ret(11, 20230101, "100130.83"),
            ret(12, 20230201, "100130.83"),
            ret(13, 20230301, "100130.83"),
            ret(14, 20230401, "100130.83"),
            ret(15, 20230501, "101000")
        )
        val r = InvestmentPool.recompute(rows)
        assertEquals(0L, r.endingPoolCents)
        assertEquals(r.totalReturnedCents - r.totalInvestedCents, r.gainCents)
        assertEquals(50000000L, r.totalInvestedCents)
    }

    @Test
    fun `年份倒序中间态 池为0时不制造假收益也不打穿账户`() {
        // 最新年份先导入：只有取回行，买入行还在更旧年份文件里。
        val r = InvestmentPool.recompute(listOf(ret(1, 20241201, "400523.33")))
        assertEquals(0L, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
        assertEquals(40052333L, r.principals[1])
        assertTrue(r.warnings.any { it.contains("尚未导入") })
    }

    @Test
    fun `数据导全后自动收敛 池不再留挂账`() {
        val early = listOf(ret(1, 20241201, "400523.33", settle = true))
        val full = listOf(buy(2, 20230101, "400000")) + early
        val r = InvestmentPool.recompute(full)
        assertEquals(40000000L, r.principals[1])
        assertEquals(52333L, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
    }

    @Test
    fun `最终结算覆盖 亏损清算不被误判成部分取回`() {
        val rows = listOf(
            buy(1, 20230101, "100000"),
            ret(2, 20240101, "92000", settle = true)
        )
        val r = InvestmentPool.recompute(rows)
        assertEquals(10000000L, r.principals[2])
        assertEquals(-800000L, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
        assertTrue(r.warnings.any { it.contains("累计已实现损益为负") })
    }

    @Test
    fun `累计收益率超上限给警告`() {
        val rows = listOf(buy(1, 20230101, "1000"), ret(2, 20240101, "1500"))
        val r = InvestmentPool.recompute(rows, 0.20)
        assertTrue(r.warnings.any { it.contains("累计收益率") })
    }

    @Test
    fun `自动判定不得写出负收益 疑似亏损清算按无损益并给警告`() {
        // 旧本金被误算 / 买入行未导全时，取回金额小于池余额，
        // MUST NOT 把差额显示成「亏损」。
        val rows = listOf(
            buy(1, 20230101, "500000"),
            ret(2, 20240926, "100130.83"),
            ret(3, 20240926, "400523.33")
        )
        val r = InvestmentPool.recompute(rows)
        org.junit.Assert.assertTrue(r.gainCents >= 0L)
        assertEquals(50000000L, r.totalInvestedCents)
        assertEquals(r.totalReturnedCents - r.totalInvestedCents, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
    }

    @Test
    fun `人工标最终结算才允许真实亏损`() {
        val rows = listOf(
            buy(1, 20230101, "100000"),
            ret(2, 20240101, "92000", settle = true)
        )
        val r = InvestmentPool.recompute(rows)
        assertEquals(-800000L, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
    }

    @Test
    fun `按时间正序处理 输入顺序无关`() {
        val rows = listOf(
            ret(4, 20240101, "41000"),
            buy(1, 20230101, "100000"),
            ret(3, 20230901, "30000"),
            ret(2, 20230601, "30000")
        )
        val r = InvestmentPool.recompute(rows)
        assertEquals(100000L, r.gainCents)
        assertEquals(0L, r.endingPoolCents)
        assertEquals(4L, r.settlementKey)
    }
}
