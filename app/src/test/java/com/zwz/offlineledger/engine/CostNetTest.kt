package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class CostNetTest {

    @Test fun `cost 10 income 30 gives net income 20`() {
        assertEquals(2000L, CostNet.netIncome(3000L, 1000L))
        assertEquals(0L, CostNet.netExpense(3000L, 1000L))
        assertEquals(2000L, CostNet.incomeDisplay(3000L, 3000L, 1000L))
        assertEquals(0L, CostNet.expenseDisplay(0L, 3000L, 1000L))
        assertEquals(2000L, CostNet.balance(3000L, 1000L))
    }

    @Test fun `cost 10 income 10 gives zero`() {
        assertEquals(0L, CostNet.netIncome(1000L, 1000L))
        assertEquals(0L, CostNet.netExpense(1000L, 1000L))
        assertEquals(0L, CostNet.incomeDisplay(1000L, 1000L, 1000L))
        assertEquals(0L, CostNet.expenseDisplay(0L, 1000L, 1000L))
        assertEquals(0L, CostNet.balance(1000L, 1000L))
    }

    @Test fun `cost 10 income 5 gives net expense 5`() {
        assertEquals(0L, CostNet.netIncome(500L, 1000L))
        assertEquals(500L, CostNet.netExpense(500L, 1000L))
        assertEquals(0L, CostNet.incomeDisplay(500L, 500L, 1000L))
        assertEquals(500L, CostNet.expenseDisplay(0L, 500L, 1000L))
        assertEquals(-500L, CostNet.balance(500L, 1000L))
    }

    @Test fun `ordinary income is not eaten by a loss`() {
        // 普通收入 100 + 中奖 5 / 成本 10 → 收入 100 / 支出 5 / 结余 95
        assertEquals(10000L, CostNet.incomeDisplay(10500L, 500L, 1000L))
        assertEquals(500L, CostNet.expenseDisplay(0L, 500L, 1000L))
        assertEquals(9500L, CostNet.balance(10500L, 1000L))
    }

    @Test fun `balance equals income display minus expense display`() {
        val cases = listOf(Triple(3000L, 3000L, 1000L), Triple(1000L, 1000L, 1000L),
            Triple(500L, 500L, 1000L), Triple(10500L, 500L, 1000L))
        cases.forEach { (income, gross, cost) ->
            val inc = CostNet.incomeDisplay(income, gross, cost)
            val exp = CostNet.expenseDisplay(0L, gross, cost)
            assertEquals(inc - exp, CostNet.balance(income, cost))
        }
    }

    @Test fun `cross month cumulative is arrival minus cost`() {
        // t1 月只有成本支出（不计入收支），t2 月聚合到账 3000 / 成本 1000
        val t1 = CostNet.balance(0L, 0L)
        val t2 = CostNet.balance(3000L, 1000L)
        assertEquals(2000L, t1 + t2)
    }
}
