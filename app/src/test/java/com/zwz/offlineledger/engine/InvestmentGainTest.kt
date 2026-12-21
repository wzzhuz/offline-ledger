package com.zwz.offlineledger.engine

import com.zwz.offlineledger.data.model.LedgerAccount
import com.zwz.offlineledger.data.model.LedgerRecord
import com.zwz.offlineledger.data.model.RecordType
import org.junit.Assert.assertEquals
import org.junit.Test

/** 第 186 批：INVESTMENT 余额联动两处等价 + 三类验算 + 展示层单一真相。 */
class InvestmentGainTest {

    private val bank = 1L
    private val invest = 2L
    private val accounts = listOf(
        LedgerAccount(bank, 10000000L), LedgerAccount(invest, 0L)
    )

    private fun inv(amount: Long, principal: Long, from: Long, to: Long) = LedgerRecord(
        id = 1L, type = RecordType.INVESTMENT, amountCents = amount,
        fromAccountId = from, toAccountId = to, principalCents = principal
    )

    @Test
    fun `buy term deposit moves principal without income`() {
        val r = inv(5000000L, 5000000L, bank, invest)
        val b = LedgerEngine.computeBalances(accounts, listOf(r))
        assertEquals(5000000L, b[bank])
        assertEquals(5000000L, b[invest])
        assertEquals(10000000L, LedgerEngine.netWorth(accounts, b))
        assertEquals(0L, InvestmentGain.of(r))
        assertEquals(0L, LedgerEngine.totalIncome(listOf(r)))
        assertEquals(0L, LedgerEngine.totalExpense(listOf(r)))
    }

    @Test
    fun `maturity with interest keeps investment account at zero`() {
        val buy = inv(5000000L, 5000000L, bank, invest)
        val mature = inv(5050000L, 5000000L, invest, bank)
        val b = LedgerEngine.computeBalances(accounts, listOf(buy, mature))
        assertEquals(10050000L, b[bank])
        assertEquals(0L, b[invest])
        assertEquals(10050000L, LedgerEngine.netWorth(accounts, b))
        assertEquals(50000L, InvestmentGain.total(listOf(buy, mature)))
    }

    @Test
    fun `stock clearance with loss needs no extra expense row`() {
        val buy = inv(10000000L, 10000000L, bank, invest)
        val clear = inv(9200000L, 10000000L, invest, bank)
        val b = LedgerEngine.computeBalances(accounts, listOf(buy, clear))
        assertEquals(9200000L, b[bank])
        assertEquals(0L, b[invest])
        assertEquals(-800000L, InvestmentGain.total(listOf(buy, clear)))
        assertEquals(0L, LedgerEngine.totalExpense(listOf(buy, clear)))
    }

    @Test
    fun `old null principal is compatible`() {
        val r = LedgerRecord(
            id = 3L, type = RecordType.INVESTMENT, amountCents = 700L,
            fromAccountId = bank, toAccountId = invest
        )
        assertEquals(0L, InvestmentGain.of(r))
        val b = LedgerEngine.computeBalances(accounts, listOf(r))
        assertEquals(10000000L, LedgerEngine.netWorth(accounts, b))
    }

    @Test
    fun `display switch uses single derived truth`() {
        assertEquals(1300L, InvestmentGain.incomeDisplay(800L, 500L))
        assertEquals(800L, InvestmentGain.incomeDisplay(800L, -500L))
        assertEquals(600L, InvestmentGain.expenseDisplay(100L, -500L))
        assertEquals(100L, InvestmentGain.expenseDisplay(100L, 500L))
    }
}
