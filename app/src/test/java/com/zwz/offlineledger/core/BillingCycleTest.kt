package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.RepaymentMode
import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.installment.InstallmentPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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


/** 第 116 批：账单日日切时刻，纯 JVM。银行未公布几点，故这里只验证机制、不猜值。 */
class BillingCutoffTest {

    private fun cfg(cutoff: Int? = 23, included: Boolean = true) =
        BillingCycleConfig(billingDay = 1, billingDayIncluded = included, cutoffHour = cutoff)

    @Test
    fun cutoff_23_keeps_display_range_but_shifts_late_transaction() {
        val dec = BillingCycle.periodFor(cfg(), 202612)
        val jan = BillingCycle.periodFor(cfg(), 202701)
        assertEquals("11/02–12/01", dec.rangeLabel)
        assertEquals(20261102, dec.fromLocalDate)
        assertEquals(20261201, dec.toLocalDate)
        assertEquals(20261101, dec.queryFromLocalDate)
        assertEquals(23, dec.cutoffHour)

        val early = BillingCycle.epochMillis(20261201, 22, 10)
        val late = BillingCycle.epochMillis(20261201, 23, 30)
        assertTrue(dec.contains(20261201, early))
        assertFalse(dec.contains(20261201, late))
        assertTrue(jan.contains(20261201, late))
        assertTrue(dec.isShiftedToNext(20261201, late))
        assertFalse(dec.isShiftedToNext(20261201, early))
    }

    @Test
    fun previous_billing_day_hour_boundary_belongs_to_correct_period() {
        val nov = BillingCycle.periodFor(cfg(), 202611)
        val dec = BillingCycle.periodFor(cfg(), 202612)
        assertTrue(nov.contains(20261101, BillingCycle.epochMillis(20261101, 22, 0)))
        assertFalse(dec.contains(20261101, BillingCycle.epochMillis(20261101, 22, 0)))
        assertTrue(dec.contains(20261101, BillingCycle.epochMillis(20261101, 23, 30)))
    }

    @Test
    fun null_cutoff_is_exactly_the_old_whole_day_behavior() {
        val p = BillingCycle.periodFor(cfg(cutoff = null), 202612)
        assertNull(p.cutoffHour)
        assertNull(p.toEpochMilli)
        assertEquals(20261102, p.queryFromLocalDate)
        assertTrue(p.contains(20261201, BillingCycle.epochMillis(20261201, 23, 30)))
        assertFalse(p.isShiftedToNext(20261201, BillingCycle.epochMillis(20261201, 23, 30)))
    }

    @Test
    fun cutoff_is_ignored_when_billing_day_goes_to_next_period() {
        val p = BillingCycle.periodFor(cfg(included = false), 202612)
        assertNull(p.cutoffHour)
        assertEquals(20261101, p.queryFromLocalDate)
        assertEquals(20261130, p.toLocalDate)
        assertFalse(p.contains(20261201, BillingCycle.epochMillis(20261201, 23, 30)))
    }

    @Test
    fun twenty_four_period_total_is_unchanged_each_transaction_counted_once() {
        val periods = BillingCycle.history(cfg(), 202701, 24)
        val stamps = listOf(
            BillingCycle.epochMillis(20261201, 22, 10),
            BillingCycle.epochMillis(20261201, 23, 30),
            BillingCycle.epochMillis(20261115, 10, 0)
        )
        stamps.forEach { ts ->
            val hits = periods.count { p ->
                val ld = java.time.Instant.ofEpochMilli(ts)
                    .atZone(com.zwz.offlineledger.core.time.LedgerClock.zoneId)
                    .let { it.year * 10000 + it.monthValue * 100 + it.dayOfMonth }
                p.contains(ld, ts)
            }
            assertEquals(1, hits)
        }
    }

    @Test
    fun config_of_validates_cutoff_hour_range_and_round_trips() {
        assertNull(BillingCycleConfig.of(1, null, null, true, true, 24))
        assertNull(BillingCycleConfig.of(1, null, null, true, true, -1))
        assertNotNull(BillingCycleConfig.of(1, null, null, true, true, 0))
        assertEquals(23, BillingCycleConfig.of(1, null, null, true, true, 23)!!.cutoffHour)
        assertNull(BillingCycleConfig.of(1, null, null, true, true, null)!!.cutoffHour)
    }
}
