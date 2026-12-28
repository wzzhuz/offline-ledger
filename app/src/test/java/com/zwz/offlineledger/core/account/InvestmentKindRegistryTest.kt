package com.zwz.offlineledger.core.account

import com.zwz.offlineledger.data.model.AccountType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 203 批：品种注册表 + 账户表单规格的可见性口径。 */
class InvestmentKindRegistryTest {

    @Test fun nullKind_noSpecialSections() {
        assertNull(InvestmentKindRegistry.specOf(null))
        assertNull(InvestmentKindRegistry.specOf(""))
    }

    @Test fun security_showsOnlySecurityAnalysis() {
        val s = InvestmentKindRegistry.specOf("SECURITY")!!
        assertTrue(s.showsSecurityAnalysis)
        assertFalse(s.showsDepositLots)
        assertTrue(s.bankFlowRecognizable)
    }

    @Test fun deposit_showsOnlyDepositLots() {
        val s = InvestmentKindRegistry.specOf("DEPOSIT")!!
        assertTrue(s.showsDepositLots)
        assertFalse(s.showsSecurityAnalysis)
        assertTrue(s.bankFlowRecognizable)
    }

    @Test fun moneyFund_wealth_other_showNothing() {
        for (k in listOf("MONEY_FUND", "WEALTH", "OTHER")) {
            val s = InvestmentKindRegistry.specOf(k)!!
            assertFalse(s.bankFlowRecognizable)
            assertFalse(s.showsSecurityAnalysis)
            assertFalse(s.showsDepositLots)
        }
    }

    @Test fun custom_kind_labelAndNoSpecials() {
        val raw = InvestmentKindRegistry.encodeCustom("国债逆回购")
        assertTrue(InvestmentKindRegistry.isCustom(raw))
        val s = InvestmentKindRegistry.specOf(raw)!!
        assertEquals("国债逆回购", s.label)
        assertFalse(s.bankFlowRecognizable)
        assertFalse(s.showsSecurityAnalysis)
        assertFalse(s.showsDepositLots)
        assertTrue(InvestmentKindRegistry.options(raw).any { it.first == raw })
    }

    @Test fun formSpec_cardKindAndRecognitionAreScoped() {
        val bank = AccountFormSpec.of(AccountType.INVESTMENT, "DEPOSIT")
        assertTrue(bank.showInvestmentKind)
        assertFalse(bank.showCardKind)
        assertTrue(bank.showBankRecognition)
        assertFalse(bank.showBilling)

        val cash = AccountFormSpec.of(AccountType.INVESTMENT, "MONEY_FUND")
        assertFalse(cash.showBankRecognition)
        assertFalse(cash.showCardKind)

        val unspecified = AccountFormSpec.of(AccountType.INVESTMENT, null)
        assertFalse(unspecified.showBankRecognition)

        assertTrue(AccountFormSpec.of(AccountType.ASSET, null).showCardKind)
        assertTrue(AccountFormSpec.of(AccountType.LIABILITY, null).showBilling)
        assertFalse(AccountFormSpec.of(AccountType.PREPAID, null).showCardKind)
    }
}
