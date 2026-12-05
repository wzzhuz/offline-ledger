package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 第 148 批：支出 / 结余统一按退款净额的纯 JVM 契约。
 * 使用者实测场景：车票 500，退票扣手续费 30、实退 470。
 */
class SettlementNetTest {

    @Test
    fun sameMonthRefundNetsExpenseAndBalance() {
        // 500.00 支出 − 470.00 退款 = 净支出 30.00；无收入时结余 −30.00
        assertEquals(30_00L, SettlementNet.netExpense(500_00L, 470_00L))
        assertEquals(-30_00L, SettlementNet.balance(0L, 500_00L, 470_00L))
        assertEquals(30_00L, SettlementNet.netPoint(500_00L, 470_00L))
    }

    @Test
    fun crossMonthPureRefundKeepsPositiveCashFlow() {
        // 本月无支出、只有上月车票的 470 退款：支出展示钳制为 0，
        // 但结余 MUST 是 +470，不能因为钳制被抹平。
        assertEquals(0L, SettlementNet.netExpense(0L, 470_00L))
        assertEquals(470_00L, SettlementNet.balance(0L, 0L, 470_00L))
        assertEquals(-470_00L, SettlementNet.netPoint(0L, 470_00L))
    }

    @Test
    fun refundBeyondExpenseIsClampedOnlyForDisplay() {
        assertEquals(0L, SettlementNet.netExpense(100_00L, 130_00L))
        assertEquals(30_00L, SettlementNet.balance(0L, 100_00L, 130_00L))
        assertEquals(-30_00L, SettlementNet.netPoint(100_00L, 130_00L))
    }

    @Test
    fun noRefundIsIdentity() {
        assertEquals(500_00L, SettlementNet.netExpense(500_00L, 0L))
        assertEquals(-500_00L, SettlementNet.balance(0L, 500_00L, 0L))
        assertEquals(500_00L, SettlementNet.netPoint(500_00L, 0L))
    }

    @Test
    fun incomeIsUnaffectedByRefund() {
        // 退款不是收入：收入列一分不动，只冲减支出。
        assertEquals(170_00L, SettlementNet.balance(200_00L, 500_00L, 470_00L))
    }
}
