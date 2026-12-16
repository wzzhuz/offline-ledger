package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.billing.BillingAmountBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdownRecord
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.BillingGapAttributor
import com.zwz.offlineledger.core.installment.InstallmentPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 172 批：金额构成分解与差额归因，纯 JVM。 */
class BillingBreakdownTest {

    private val accountId = 7L
    private val period = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202612)

    private fun rec(
        id: Long, type: String, cents: Long, date: Int = 20261115,
        stat: Boolean = false, currency: String = "CNY",
        discount: Long? = null, ts: Long = BillingCycle.epochMillis(date, 12)
    ) = BillingBreakdownRecord(id, type, cents, date, ts, stat, currency, discount)

    private fun plan(settled: Boolean = false) = InstallmentPlan(
        id = "p1", recordId = 99L, accountId = accountId,
        amountCents = 138000L, perPeriodCents = 2000L, totalPeriods = 3,
        firstYearMonth = 202612, currencyCode = "CNY",
        billingDayOfMonth = 1, settled = settled
    )

    private fun sample() = listOf(
        rec(1L, "EXPENSE", 10000L, discount = 500L),
        rec(2L, "INCOME", 500L),
        rec(3L, "SETTLEMENT", 300L),
        rec(4L, "TRANSFER", 4000L),
        rec(99L, "EXPENSE", 138000L),
        rec(6L, "EXPENSE", 700L, stat = true, currency = "USD")
    )

    @Test
    fun identity_holds_and_lines_are_disjoint() {
        val coarse = sample()
        val b = BillingAmountBreakdown.build(coarse, period, listOf(plan()), accountId)
        val appCents = 10000L + 500L + 300L + 700L + 2000L
        assertEquals(appCents, b.totalCents)
        assertEquals(10700L, b.expenseCents)
        assertEquals(2000L, b.installmentCents)
        val inTotal = b.lines.filter { it.countsInTotal }
        val allIds = inTotal.flatMap { it.ids }
        assertEquals(allIds.size, allIds.distinct().size)
        assertEquals(setOf(1L, 2L, 3L, 6L), b.detailIds.toSet())
        assertFalse(b.detailIds.contains(99L))
        assertFalse(b.detailIds.contains(4L))
    }

    @Test
    fun excluded_settled_plan_is_visible_not_counted() {
        val b = BillingAmountBreakdown.build(sample(), period, listOf(plan(settled = true)), accountId)
        val line = b.line(BillingAmountBreakdown.KEY_EXCLUDED)!!
        assertTrue(line.label.contains("已结清，不摊入"))
        assertFalse(line.countsInTotal)
        assertEquals(listOf(99L), line.ids)
        assertEquals(0L, b.installmentCents)
        assertTrue(b.totalCents < 138000L)
    }

    @Test
    fun transfer_and_diagnostic_lines_never_enter_total() {
        val b = BillingAmountBreakdown.build(sample(), period, listOf(plan()), accountId)
        assertEquals(4000L, b.transferCents)
        val transfer = b.line(BillingAmountBreakdown.KEY_TRANSFER)!!
        assertFalse(transfer.countsInTotal)
        assertEquals(listOf(4L), transfer.ids)
        assertEquals(1, b.statExcludedCount)
        assertEquals(mapOf("CNY" to 3, "USD" to 1), b.currencyCounts)
        assertEquals(500L, b.discountSumCents)
    }

    @Test
    fun currency_tag_does_not_change_amount() {
        val a = BillingAmountBreakdown.build(sample(), period, listOf(plan()), accountId)
        val oneCurrency = sample().map { it.copy(currencyCode = "CNY") }
        val b = BillingAmountBreakdown.build(oneCurrency, period, listOf(plan()), accountId)
        assertEquals(a.totalCents, b.totalCents)
        assertEquals(2, a.currencyCounts.size)
        assertEquals(1, b.currencyCounts.size)
    }

    @Test
    fun gap_refund_double_direction_is_matched_candidate() {
        val b = BillingAmountBreakdown.build(sample(), period, listOf(plan()), accountId)
        val delta = -2L * (b.incomeCents + b.settlementCents)
        val cs = BillingGapAttributor.attribute(b, b.totalCents, b.totalCents + delta)
        assertTrue(cs.any { it.matched && it.reason.contains("退款方向") })
        assertTrue(cs.all { it.reason.startsWith("可能：") })
    }

    @Test
    fun gap_installment_and_discount_shapes() {
        val b = BillingAmountBreakdown.build(sample(), period, listOf(plan()), accountId)
        val c1 = BillingGapAttributor.attribute(b, b.totalCents, b.totalCents + b.installmentCents)
        assertTrue(c1.any { it.matched && it.lineKey == BillingAmountBreakdown.KEY_INSTALLMENT })
        val c2 = BillingGapAttributor.attribute(b, b.totalCents, b.totalCents + b.discountSumCents)
        assertTrue(c2.any { it.matched && it.lineKey == BillingAmountBreakdown.KEY_EXPENSE })
    }

    @Test
    fun gap_transfer_shape_is_diagnostic_only() {
        val b = BillingAmountBreakdown.build(sample(), period, listOf(plan()), accountId)
        val cs = BillingGapAttributor.attribute(b, b.totalCents, b.totalCents + b.transferCents)
        assertTrue(cs.any { it.matched && it.lineKey == BillingAmountBreakdown.KEY_TRANSFER })
        assertEquals(b.totalCents, b.lines.filter { it.countsInTotal }.sumOf { it.amountCents })
    }

    @Test
    fun cutoff_shifted_record_is_visible_and_attributable() {
        val cutoffPeriod = BillingCycle.periodFor(
            BillingCycleConfig(billingDay = 1, cutoffHour = 22), 202612
        )
        val shifted = rec(
            8L, "EXPENSE", 900L, date = 20261201,
            ts = BillingCycle.epochMillis(20261201, 23)
        )
        val b = BillingAmountBreakdown.build(
            sample() + shifted, cutoffPeriod, listOf(plan()), accountId
        )
        assertEquals(listOf(8L), b.shiftedIds)
        assertEquals(900L, b.line(BillingAmountBreakdown.KEY_SHIFTED)!!.amountCents)
        assertFalse(b.detailIds.contains(8L))
        val cs = BillingGapAttributor.attribute(b, b.totalCents, b.totalCents + 900L)
        assertTrue(cs.any { it.matched && it.lineKey == BillingAmountBreakdown.KEY_SHIFTED })
    }

    @Test
    fun empty_state_is_zero_and_no_input_no_candidates() {
        val b = BillingAmountBreakdown.build(emptyList(), period, emptyList(), accountId)
        assertEquals(0L, b.totalCents)
        assertEquals(0, b.detailIds.size)
        assertTrue(b.lines.all { it.amountCents == 0L })
        assertTrue(BillingGapAttributor.attribute(b, 0L, null).isEmpty())
    }

    @Test
    fun attributor_never_claims_the_two_amounts_should_be_equal() {
        val b = BillingAmountBreakdown.build(sample(), period, listOf(plan()), accountId)
        val cs = BillingGapAttributor.attribute(b, b.totalCents, b.totalCents + 123456L)
        assertTrue(cs.isNotEmpty())
        assertTrue(cs.all { it.reason.startsWith("可能：") })
        assertTrue(cs.none { it.reason.contains("应相等") })
        assertTrue(cs.any { it.lineKey == null })
    }
}
