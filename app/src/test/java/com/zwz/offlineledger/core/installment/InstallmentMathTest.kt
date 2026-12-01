package com.zwz.offlineledger.core.installment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 104 批：真机例子。
 * 分期 1000 元（5 × 200）+ 其他消费 380 → 一次性记账后信用卡余额 -1380 元。
 * 银行每月 5 日出账、11/14 消费 → 首期实际出现在 12/5 那期账单。
 * v0.2.82 按月份粗算会在 11 月就把首期算成已出，对账金额整整差一期。
 */
class InstallmentMathTest {

    /** 11/14 消费、每月 5 日出账 → 首期出账月自动推断为 202612。 */
    private fun plan(
        firstYm: Int = 202612,
        billingDay: Int = 5,
        id: String = "ip-test"
    ) = InstallmentPlan(
        id = id,
        recordId = 1L,
        accountId = 7L,
        amountCents = 138000L,
        perPeriodCents = 20000L,
        totalPeriods = 5,
        firstYearMonth = firstYm,
        currencyCode = "CNY",
        feeOrTailCents = 38000L,
        billingDayOfMonth = billingDay,
        createdAt = 1L
    )

    @Test
    fun firstPeriodNotYetDue_reconcileEqualsBankBill() {
        val p = plan()
        // 11/14：首期 12/5 未到，5 期全未到期 → 对账 -380（只有其他消费 380 上账单）
        assertEquals(20261205, InstallmentMath.periodBillingDate(p, 1))
        assertEquals(0, InstallmentMath.elapsedPeriods(p, 20261114))
        assertEquals(100000L, InstallmentMath.unbilledCents(p, 20261114))
        assertEquals(-38000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 20261114))
        // 12/5 首期出账 → 对账 -580，与银行账单一致
        assertEquals(1, InstallmentMath.elapsedPeriods(p, 20261205))
        assertEquals(-58000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 20261205))
    }

    @Test
    fun everyBillingDate_tracksBankBillAndRepayment() {
        val p = plan()
        // 每月 5 日出账、出账后还清当期：出账日对账 = 当期应还，还款后 = 0
        val dates = listOf(20261205, 20270105, 20270205, 20270305, 20270405)
        val balancesBeforeRepay = listOf(-138000L, -80000L, -60000L, -40000L, -20000L)
        dates.forEachIndexed { i, date ->
            assertEquals("第 ${i + 1} 期已出", i + 1, InstallmentMath.elapsedPeriods(p, date))
            assertEquals(
                "第 ${i + 1} 期出账日对账",
                if (i == 0) -58000L else -20000L,
                InstallmentMath.reconcileCents(balancesBeforeRepay[i], listOf(p), date)
            )
            val afterRepay = balancesBeforeRepay[i] + (if (i == 0) 58000L else 20000L)
            assertEquals(
                "第 ${i + 1} 期还款后对账归零",
                0L,
                InstallmentMath.reconcileCents(afterRepay, listOf(p), date)
            )
        }
        // 全部还清后未到期归零
        assertEquals(0L, InstallmentMath.unbilledCents(p, 20270405))
        assertEquals(0L, InstallmentMath.reconcileCents(0L, listOf(p), 20270405))
    }

    @Test
    fun inferFirstYearMonthAndShortMonths() {
        assertEquals(202612, InstallmentMath.inferFirstYearMonth(20261114, 5))
        assertEquals(202611, InstallmentMath.inferFirstYearMonth(20261103, 5))
        assertEquals(202701, InstallmentMath.inferFirstYearMonth(20261231, 5))
        assertEquals(12, InstallmentMath.monthsBetween(202601, 202701))
        assertEquals(202701, InstallmentMath.addMonths(202612, 1))
        assertEquals(202612, InstallmentMath.addMonths(202701, -1))
        // 账单日 28 在 2026 年 2 月 clamp 到 28，不产生非法日期
        val feb = plan(firstYm = 202602, billingDay = 28)
        assertEquals(20260228, InstallmentMath.periodBillingDate(feb, 1))
    }

    @Test
    fun settledPlanDropsUnbilled() {
        val settled = plan().copy(settled = true)
        assertEquals(0L, InstallmentMath.unbilledCents(settled, 20261205))
        assertEquals(5, InstallmentMath.elapsedPeriods(settled, 20261114))
        assertEquals(-138000L, InstallmentMath.reconcileCents(-138000L, listOf(settled), 20261205))
    }

    @Test
    fun multiplePlansSumUp() {
        val a = plan()
        val b = plan(id = "ip-test-2", firstYm = 202701).copy(
            perPeriodCents = 10000L, totalPeriods = 3, amountCents = 30000L,
            feeOrTailCents = 0L
        )
        // a 未到期 5×200 = 1000；b 首期 2027/1，11 月全未到期 3×100 = 300
        assertEquals(130000L, InstallmentMath.unbilledCents(a, 20261114) +
            InstallmentMath.unbilledCents(b, 20261114))
        assertEquals(-8000L, InstallmentMath.reconcileCents(-138000L, listOf(a, b), 20261114))
    }

    @Test
    fun feeOrTailIsKeptButNotUsedInReconcile() {
        val p = plan()
        assertEquals(38000L, p.amountCents - p.perPeriodCents * p.totalPeriods)
        assertEquals(38000L, p.feeOrTailCents)
        assertEquals(-38000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 20261114))
    }

    @Test
    fun codecRoundTripDirtyRowsAndLegacyElevenSegments() {
        val list = listOf(plan(), plan(id = "ip-test-2", firstYm = 202701))
        val back = InstallmentCodec.decode(InstallmentCodec.encode(list))
        assertEquals(2, back.size)
        assertEquals(list.map { it.id }, back.map { it.id })
        assertTrue(back.all { it.billingDayOfMonth == 5 && !it.settled })
        // 脏行（段数不足）一律剔除
        assertEquals(2, InstallmentCodec.decode("bad-line\u0002" + InstallmentCodec.encode(list)).size)
        // 非法账单日 / 期数被 normalize 剔除
        assertEquals(0, InstallmentCodec.decode(InstallmentCodec.encode(
            listOf(plan().copy(billingDayOfMonth = 31))
        )).size)
        assertEquals(0, InstallmentCodec.decode(InstallmentCodec.encode(
            listOf(plan().copy(totalPeriods = 1))
        )).size)
        // 第 103 批旧串只有 11 段（无账单日）→ 解码后按 1 日兼容
        val legacy = "ip-old\u00011\u00017\u0001138000\u000120000\u00015\u0001202612\u0001CNY" +
            "\u000138000\u00010\u00011"
        val decoded = InstallmentCodec.decode(legacy)
        assertEquals(1, decoded.size)
        assertEquals(1, decoded[0].billingDayOfMonth)
        assertEquals(20261201, InstallmentMath.periodBillingDate(decoded[0], 1))
    }
}
