package com.zwz.offlineledger.core.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 206 批：收入行认领为退款的纯 JVM 口径锁。 */
class RefundClaimRulesTest {

    private fun ok() = RefundClaimInput(
        incomeType = "INCOME", incomeAmountCents = 10000L,
        incomeCurrency = "CNY", incomeToAccountId = 2L,
        targetAccountCurrency = "CNY", originalType = "EXPENSE",
        originalAmountCents = 30000L, originalCurrency = "CNY",
        alreadySettledCents = 0L, alreadyClaimed = false
    )

    @Test fun normalClaimPasses() { assertNull(RefundClaimRules.validate(ok())) }

    @Test fun onlyIncomeCanBeClaimed() {
        assertEquals("只有收入行能认领为退款",
            RefundClaimRules.validate(ok().copy(incomeType = "SETTLEMENT")))
    }

    @Test fun originalMustBeExpense() {
        assertEquals("关联记录必须是支出",
            RefundClaimRules.validate(ok().copy(originalType = "INCOME")))
    }

    @Test fun duplicateClaimRejected() {
        assertEquals("该记录已认领为退款",
            RefundClaimRules.validate(ok().copy(alreadyClaimed = true)))
    }

    @Test fun cumulativeCannotExceedOriginal() {
        assertEquals("累计退款超过原支出金额",
            RefundClaimRules.validate(ok().copy(alreadySettledCents = 25000L)))
    }

    @Test fun currencyOfTargetAccountMustMatchOriginal() {
        assertEquals("到账账户币种与原支出不一致",
            RefundClaimRules.validate(ok().copy(targetAccountCurrency = "HKD")))
    }

    @Test fun restOfOriginalCapacityIsUsable() {
        assertNull(RefundClaimRules.validate(ok().copy(alreadySettledCents = 20000L)))
    }
}
