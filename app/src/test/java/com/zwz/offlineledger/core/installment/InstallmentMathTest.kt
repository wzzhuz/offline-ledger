package com.zwz.offlineledger.core.installment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 103 批：使用者真机例子。
 * 分期 1000 元（5 × 200）+ 其他消费 380 → 一次性记账后信用卡余额 -1380 元，
 * 银行 App 当期账单 -580 元。逐月还款后两个金额必须始终对得上，且净资产恒定。
 */
class InstallmentMathTest {

    private fun plan(firstYm: Int = 202612) = InstallmentPlan(
        id = "ip-test",
        recordId = 1L,
        accountId = 7L,
        amountCents = 138000L,
        perPeriodCents = 20000L,
        totalPeriods = 5,
        firstYearMonth = firstYm,
        currencyCode = "CNY",
        feeOrTailCents = 38000L,
        createdAt = 1L
    )

    @Test
    fun firstMonth_reconcileEqualsBankBill() {
        // 建立当月：全额 -1380，未到期 4 期 = 800 → 对账 -580（与银行账单一致）
        assertEquals(80000L, InstallmentMath.unbilledCents(plan(), 202612))
        assertEquals(-58000L, InstallmentMath.reconcileCents(-138000L, listOf(plan()), 202612))
    }

    @Test
    fun everyMonth_reconcileTracksBankBillAfterRepayment() {
        val p = plan()
        // 余额：建立 -1380；还 580 后 -800；此后每期再还 200
        val balances = listOf(-138000L, -80000L, -60000L, -40000L, -20000L)
        val months = listOf(202612, 202701, 202702, 202703, 202704)
        val expected = listOf(-58000L, -20000L, -20000L, -20000L, -20000L)
        months.forEachIndexed { i, ym ->
            assertEquals(
                "第 ${i + 1} 期对账金额",
                expected[i],
                InstallmentMath.reconcileCents(balances[i], listOf(p), ym)
            )
        }
        // 全部还清：余额 0、未到期 0
        assertEquals(0L, InstallmentMath.reconcileCents(0L, listOf(p), 202704))
        assertEquals(0L, InstallmentMath.unbilledCents(p, 202704))
    }

    @Test
    fun elapsedPeriodsCrossYearAndClamp() {
        assertEquals(12, InstallmentMath.monthsBetween(202601, 202701))
        assertEquals(1, InstallmentMath.elapsedPeriods(plan(202612), 202612))
        assertEquals(2, InstallmentMath.elapsedPeriods(plan(202612), 202701))
        // 未到首期 / 远超期数都封顶，不会出现负数或超总期数
        assertEquals(0, InstallmentMath.elapsedPeriods(plan(202612), 202611))
        assertEquals(5, InstallmentMath.elapsedPeriods(plan(202612), 203001))
    }

    @Test
    fun settledPlanDropsUnbilled() {
        val settled = plan().copy(settled = true)
        assertEquals(0L, InstallmentMath.unbilledCents(settled, 202612))
        assertEquals(-138000L, InstallmentMath.reconcileCents(-138000L, listOf(settled), 202612))
    }

    @Test
    fun feeOrTailIsKeptButNotUsedInReconcile() {
        // 3B：每期×期数 100000 与本笔 138000 差 38000，显式存字段，不参与对账计算
        val p = plan()
        assertEquals(38000L, p.amountCents - p.perPeriodCents * p.totalPeriods)
        assertEquals(38000L, p.feeOrTailCents)
        assertEquals(-58000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 202612))
    }

    @Test
    fun codecRoundTripAndDirtyRowsSkipped() {
        val list = listOf(plan(), plan().copy(id = "ip-test-2", firstYearMonth = 202701))
        val back = InstallmentCodec.decode(InstallmentCodec.encode(list))
        assertEquals(2, back.size)
        assertEquals(list.map { it.id }, back.map { it.id })
        assertTrue(back.all { it.feeOrTailCents == 38000L && !it.settled })
        // 脏行（段数不足 / 期数非法 / 重复 id）一律剔除
        val dirty = InstallmentCodec.decode("bad-line\u0002" + InstallmentCodec.encode(list))
        assertEquals(2, dirty.size)
        assertEquals(0, InstallmentCodec.decode(InstallmentCodec.encode(
            listOf(plan().copy(totalPeriods = 1))
        )).size)
    }
}
