package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.billing.BillingAmountBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdownRecord
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 174 批：本期消费净额（含分期摊入）纯 JVM 派生公式，简化口径只读。 */
class BillingNetSummaryTest {

    private val accountId = 7L
    private val period = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202612)

    private fun rec(id: Long, type: String, cents: Long, date: Int = 20261115) =
        BillingBreakdownRecord(
            id = id, type = type, amountCents = cents, localDate = date,
            timestamp = BillingCycle.epochMillis(date, 12)
        )

    @Test
    fun net_matches_formula_and_equivalent_expression() {
        val coarse = listOf(
            rec(1L, "EXPENSE", 10000L),
            rec(2L, "INCOME", 500L),
            rec(3L, "SETTLEMENT", 300L),
            rec(4L, "TRANSFER", 4000L),
            rec(5L, "UNKNOWN", 200L)
        )
        val b = BillingAmountBreakdown.build(coarse, period, emptyList(), accountId)
        assertEquals(10000L - 500L - 300L, b.netConsumptionCents)
        assertEquals(
            b.totalCents - 2L * (b.incomeCents + b.settlementCents) - b.otherCents,
            b.netConsumptionCents
        )
        assertEquals(200L, b.otherCents)
    }

    @Test
    fun income_and_settlement_reduce_net_instead_of_adding() {
        val base = BillingAmountBreakdown.build(
            listOf(rec(1L, "EXPENSE", 10000L)), period, emptyList(), accountId
        )
        val withRefund = BillingAmountBreakdown.build(
            listOf(rec(1L, "EXPENSE", 10000L), rec(2L, "INCOME", 500L),
                rec(3L, "SETTLEMENT", 300L)), period, emptyList(), accountId
        )
        assertEquals(base.netConsumptionCents - 800L, withRefund.netConsumptionCents)
        assertEquals(base.totalCents + 800L, withRefund.totalCents)
    }

    @Test
    fun installment_is_added_into_net() {
        val plan = com.zwz.offlineledger.core.installment.InstallmentPlan(
            id = "p1", recordId = 99L, accountId = accountId,
            amountCents = 6000L, perPeriodCents = 2000L, totalPeriods = 3,
            firstYearMonth = 202612, currencyCode = "CNY", billingDayOfMonth = 1
        )
        val b = BillingAmountBreakdown.build(
            listOf(rec(1L, "EXPENSE", 10000L), rec(99L, "EXPENSE", 6000L)),
            period, listOf(plan), accountId
        )
        assertEquals(2000L, b.installmentCents)
        assertEquals(12000L, b.netConsumptionCents)
        assertEquals(b.totalCents - 2L * (b.incomeCents + b.settlementCents) - b.otherCents,
            b.netConsumptionCents)
    }

    @Test
    fun empty_state_is_zero_and_no_side_effect() {
        val b = BillingAmountBreakdown.build(emptyList(), period, emptyList(), accountId)
        assertEquals(0L, b.netConsumptionCents)
        assertEquals(0L, b.totalCents)
        assertTrue(b.detailIds.isEmpty())
    }

    @Test
    fun total_and_detail_ids_are_untouched() {
        val coarse = listOf(
            rec(1L, "EXPENSE", 10000L), rec(2L, "INCOME", 500L),
            rec(3L, "SETTLEMENT", 300L), rec(4L, "TRANSFER", 4000L)
        )
        val b = BillingAmountBreakdown.build(coarse, period, emptyList(), accountId)
        assertEquals(10800L, b.totalCents)
        assertEquals(setOf(1L, 2L, 3L), b.detailIds.toSet())
        assertEquals(9200L, b.netConsumptionCents)
    }
}
