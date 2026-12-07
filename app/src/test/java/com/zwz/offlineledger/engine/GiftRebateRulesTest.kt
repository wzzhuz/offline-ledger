package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 163 批：返红包校验与统计恒等式纯 JVM 单测。 */
class GiftRebateRulesTest {

    @Test
    fun acceptsNormalGiftRebate() {
        assertNull(
            GiftRebateRules.validate(2000L, "EXPENSE", "CNY", "CNY", false)
        )
    }

    @Test
    fun giftMayExceedOriginalExpense() {
        // 红包 300 大于该笔消费 200，MUST NOT 设累计上界
        assertNull(
            GiftRebateRules.validate(30000L, "EXPENSE", "CNY", "CNY", false)
        )
    }

    @Test
    fun rejectsNonPositiveOriginalNonExpenseCrossCurrencyArchived() {
        assertNotNull(GiftRebateRules.validate(0L, "EXPENSE", "CNY", "CNY", false))
        assertNotNull(GiftRebateRules.validate(-1L, "EXPENSE", "CNY", "CNY", false))
        assertNotNull(GiftRebateRules.validate(2000L, "INCOME", "CNY", "CNY", false))
        assertNotNull(GiftRebateRules.validate(2000L, "SETTLEMENT", "CNY", "CNY", false))
        assertNotNull(GiftRebateRules.validate(2000L, "EXPENSE", "CNY", "HKD", false))
        assertNotNull(GiftRebateRules.validate(2000L, "EXPENSE", "CNY", "CNY", true))
    }

    @Test
    fun fourStepLedgerIsSelfConsistent() {
        // 充值 1000（转账不计收支）、加油 200、红包 20、后续加油 820 花完
        val grossExpense = 20000L + 82000L
        val income = 2000L
        assertEquals(102000L, grossExpense)
        assertEquals(2000L, income)
        // 结余 −1000 = 银行实掏 1000
        assertEquals(-100000L, GiftRebateRules.balance(income, grossExpense))
        // 卡侧四条流水合计为 0，与原账逐笔对得上
        assertEquals(0L, 100000L - 20000L + 2000L - 82000L)
    }

    @Test
    fun giftDoesNotReduceExpense() {
        // 与旧 SETTLEMENT 记法的核心差别：支出侧 MUST NOT 被冲减
        val grossExpense = 102000L
        val settlementStyleNet = (grossExpense - 2000L).coerceAtLeast(0L)
        assertEquals(100000L, settlementStyleNet) // 旧记法会少 20 元
        assertEquals(102000L, grossExpense)      // 新记法支出侧一分不减
        assertEquals(-100000L, GiftRebateRules.balance(2000L, grossExpense))
    }
}
