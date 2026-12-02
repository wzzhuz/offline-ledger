package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.RepaymentMode
import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.installment.InstallmentPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 113 批：账单周期口径与分期互锁，纯 JVM。 */
class BillingCycleTest {

    @Test
    fun billing_day_1_current_period_matches_bank_screenshot() {
        val p = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202612)
        assertEquals(20261102, p.fromLocalDate)
        assertEquals(20261201, p.toLocalDate)
        assertEquals("11/02–12/01", p.rangeLabel)
        assertEquals("12月账单", p.label)
    }

    @Test
    fun billing_day_5_matches_example_hint() {
        val p = BillingCycle.periodFor(BillingCycleConfig(billingDay = 5), 202602)
        assertEquals(20260106, p.fromLocalDate)
        assertEquals(20260205, p.toLocalDate)
    }

    @Test
    fun billing_day_excluded_shifts_one_day_back() {
        val p = BillingCycle.periodFor(
            BillingCycleConfig(billingDay = 1, billingDayIncluded = false), 202612
        )
        assertEquals(20261101, p.fromLocalDate)
        assertEquals(20261130, p.toLocalDate)
    }

    @Test
    fun repayment_after_billing_and_fixed_day() {
        val after = BillingCycle.periodFor(
            BillingCycleConfig(
                billingDay = 1, repaymentMode = RepaymentMode.AFTER_BILLING,
                repaymentValue = 8
            ), 202612
        )
        assertEquals(20261209, after.dueLocalDate)
        val fixed = BillingCycle.periodFor(
            BillingCycleConfig(
                billingDay = 1, repaymentMode = RepaymentMode.FIXED_DAY,
                repaymentValue = 4
            ), 202612
        )
        assertEquals(20261204, fixed.dueLocalDate)
        // 固定还款日早于出账日 → 顺延次月
        val next = BillingCycle.periodFor(
            BillingCycleConfig(
                billingDay = 25, repaymentMode = RepaymentMode.FIXED_DAY,
                repaymentValue = 4
            ), 202612
        )
        assertEquals(20270104, next.dueLocalDate)
    }

    @Test
    fun short_month_clamps_to_last_day() {
        val p = BillingCycle.periodFor(BillingCycleConfig(billingDay = 28), 202602)
        assertEquals(20260228, p.toLocalDate)
    }

    private fun plan() = InstallmentPlan(
        id = "ip-1", recordId = 9L, accountId = 3L,
        amountCents = 100000L, perPeriodCents = 20000L, totalPeriods = 5,
        firstYearMonth = 202612, currencyCode = "CNY",
        billingDayOfMonth = 1
    )

    @Test
    fun installment_is_spread_one_period_at_a_time() {
        val plans = listOf(plan())
        val dec = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202612)
        val nov = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202611)
        assertEquals(20000L, BillingCycle.installmentCentsInRange(
            plans, 3L, dec.fromLocalDate, dec.toLocalDate))
        assertEquals(0L, BillingCycle.installmentCentsInRange(
            plans, 3L, nov.fromLocalDate, nov.toLocalDate))
        assertEquals(setOf(9L), BillingCycle.excludedRecordIds(plans, 3L))
    }

    /** 3A 恒等式：|本期账单| == |全额余额 + 未到期|，不需要手算扣未到期。 */
    @Test
    fun billing_amount_matches_reconcile_amount() {
        val plans = listOf(plan())
        val today = 20261201
        val balanceCents = -138000L               // 分期 1000 + 其他消费 380，全额
        val otherExpenseCents = 38000L
        val dec = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202612)
        val installment = BillingCycle.installmentCentsInRange(
            plans, 3L, dec.fromLocalDate, dec.toLocalDate)
        val billingAmount = otherExpenseCents + installment
        val reconcile = InstallmentMath.reconcileCents(balanceCents, plans, today)
        assertEquals(58000L, billingAmount)
        assertEquals(-58000L, reconcile)
        assertEquals(billingAmount, kotlin.math.abs(reconcile))
        assertTrue(InstallmentMath.periodBillingDate(plan(), 1) <= today)
    }

    /** 使用者原话：「还款日通常会下个月，数字比出账日小是正常的」。 */
    @Test
    fun repayment_day_9_with_billing_day_20_rolls_to_next_month() {
        val p = BillingCycle.periodFor(
            BillingCycleConfig(
                billingDay = 20, repaymentMode = RepaymentMode.FIXED_DAY,
                repaymentValue = 9
            ), 202612
        )
        assertEquals(20270109, p.dueLocalDate)
    }

    @Test
    fun config_of_rejects_disabled_or_invalid() {
        assertTrue(BillingCycleConfig.of(null, null, null, true, false) == null)
        assertTrue(BillingCycleConfig.of(31, null, null, true, true) == null)
        assertTrue(BillingCycleConfig.of(1, "FIXED_DAY", 4, true, true) != null)
    }
}
