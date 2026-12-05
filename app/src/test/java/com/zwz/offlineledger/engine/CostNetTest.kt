package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class CostNetTest {

    @Test fun `no win is a plain expense`() {
        // 没中奖：10 元支出照常在统计里，MUST NOT 凭空消失（第 149 批真 bug）
        assertEquals(0L, CostNet.deduction(0L, 0L))
        assertEquals(0L, CostNet.incomeDisplay(0L, 0L, 0L))
        assertEquals(1000L, CostNet.expenseDisplay(1000L, 0L, 0L))
        assertEquals(-1000L, SettlementNet.balance(0L, 1000L, 0L))
    }

    @Test fun `cost 10 income 30 gives net income 20`() {
        assertEquals(1000L, CostNet.deduction(3000L, 1000L))
        assertEquals(2000L, CostNet.netIncome(3000L, 1000L))
        assertEquals(2000L, CostNet.incomeDisplay(3000L, 3000L, 1000L))
        assertEquals(0L, CostNet.expenseDisplay(1000L, 3000L, 1000L))
        assertEquals(2000L, SettlementNet.balance(3000L, 1000L, 0L))
    }

    @Test fun `cost 10 income 10 gives zero`() {
        assertEquals(1000L, CostNet.deduction(1000L, 1000L))
        assertEquals(0L, CostNet.incomeDisplay(1000L, 1000L, 1000L))
        assertEquals(0L, CostNet.expenseDisplay(1000L, 1000L, 1000L))
        assertEquals(0L, SettlementNet.balance(1000L, 1000L, 0L))
    }

    @Test fun `cost 10 income 5 gives net expense 5`() {
        assertEquals(500L, CostNet.deduction(500L, 1000L))
        assertEquals(500L, CostNet.netExpense(500L, 1000L))
        assertEquals(0L, CostNet.incomeDisplay(500L, 500L, 1000L))
        assertEquals(500L, CostNet.expenseDisplay(1000L, 500L, 1000L))
        assertEquals(-500L, SettlementNet.balance(500L, 1000L, 0L))
    }

    @Test fun `ordinary income is not eaten by a loss`() {
        // 普通收入 100 + 中奖 5 / 成本 10 → 收入 100 / 支出 15 / 结余 85
        assertEquals(10000L, CostNet.incomeDisplay(10500L, 500L, 1000L))
        assertEquals(1500L, CostNet.expenseDisplay(2000L, 500L, 1000L))
        assertEquals(8500L, SettlementNet.balance(10500L, 2000L, 0L))
    }

    @Test fun `four scenarios keep the identity`() {
        // incomeDisplay − expenseDisplay == balance（无退款）
        val cases = listOf(
            Triple(0L, 0L, 0L),        // 没中奖
            Triple(3000L, 3000L, 1000L),
            Triple(1000L, 1000L, 1000L),
            Triple(500L, 500L, 1000L)
        )
        cases.forEach { (income, gross, cost) ->
            val base = if (income == 0L && gross == 0L) 1000L else 1000L
            val inc = CostNet.incomeDisplay(income, gross, cost)
            val exp = CostNet.expenseDisplay(base, gross, cost)
            assertEquals(inc - exp, SettlementNet.balance(income, base, 0L))
        }
    }

    @Test fun `cross month cumulative is arrival minus cost`() {
        // t1 月只有成本支出 10，t2 月聚合到账 30 / 成本 10
        val t1Income = CostNet.incomeDisplay(0L, 0L, 0L)
        val t1Expense = CostNet.expenseDisplay(1000L, 0L, 0L)
        val t2Income = CostNet.incomeDisplay(3000L, 3000L, 1000L)
        val t2Expense = CostNet.expenseDisplay(0L, 3000L, 1000L)
        // 累计净结果 = 到账 30 − 成本 10 = 20
        assertEquals(2000L, (t1Income + t2Income) - (t1Expense + t2Expense))
    }
}
