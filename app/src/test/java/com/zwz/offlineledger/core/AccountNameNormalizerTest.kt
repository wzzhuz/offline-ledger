package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountNameNormalizerTest {

    @Test fun stripsCreditCardKind() =
        assertEquals("交通银行", stripCardKind("交通银行信用卡"))

    @Test fun stripsDebitCardKind() =
        assertEquals("中国银行", stripCardKind("中国银行储蓄卡"))

    @Test fun stripsDebitAlias() =
        assertEquals("招商银行", stripCardKind("招商银行借记卡"))

    @Test fun plainNameIsUnchanged() =
        assertEquals("交通银行", stripCardKind("交通银行"))

    @Test fun kindOnlyNameIsNotWiped() =
        assertEquals("信用卡", stripCardKind("信用卡"))

    @Test fun trimsAround() =
        assertEquals("交通银行", stripCardKind(" 交通银行信用卡 "))
}
