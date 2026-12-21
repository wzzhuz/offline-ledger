package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** 第 184 批：流水行账户组合唯一出口的纯 JVM 语义锁。 */
class AccountPairLabelTest {

    /** 转账且两侧都在：两处卡号后四位都在，箭头连接。 */
    @Test
    fun `transfer shows both accounts with card suffix`() {
        assertEquals(
            "招行储蓄卡 (1122) → 花呗 (3344)",
            accountPairLabel(true, "招行储蓄卡", "1122", "花呗", "3344")
        )
    }

    /** 非转账类型 MUST 走原回退链，不出现箭头。 */
    @Test
    fun `non transfer falls back to from account`() {
        assertEquals(
            "招行储蓄卡 (1122)",
            accountPairLabel(false, "招行储蓄卡", "1122", "花呗", "3344")
        )
    }

    /** 转账缺转入：只显示转出，MUST NOT 出现 ` → -` 伪账户。 */
    @Test
    fun `transfer without to account never shows dangling arrow`() {
        val s = accountPairLabel(true, "招行储蓄卡", "1122", null, null)
        assertEquals("招行储蓄卡 (1122)", s)
        assertEquals(false, s.contains(" → "))
    }

    /** 只有转入（收入 / 结算）取转入。 */
    @Test
    fun `only to account is used`() {
        assertEquals(
            "花呗 (3344)",
            accountPairLabel(false, null, null, "花呗", "3344")
        )
    }

    /** 两侧都无回退 `-`，且不误拼箭头。 */
    @Test
    fun `no accounts returns dash`() {
        assertEquals("-", accountPairLabel(true, null, null, null, null))
        assertEquals("-", accountPairLabel(false, null, null, null, null))
    }

    /** 旧库 name 已带后缀：不重复拼 `(1122)(1122)`。 */
    @Test
    fun `legacy embedded suffix is not doubled`() {
        assertEquals(
            "招行储蓄卡 (1122) → 花呗 (3344)",
            accountPairLabel(true, "招行储蓄卡 (1122)", "1122", "花呗", "3344")
        )
        assertEquals(
            "招行储蓄卡 (1122)",
            accountPairLabel(false, "招行储蓄卡 (1122)", "1122", null, null)
        )
    }

    /** 空卡号后缀等同不带后缀，纯名照常显示。 */
    @Test
    fun `blank last4 keeps bare name`() {
        assertEquals("花呗", accountPairLabel(false, null, null, "花呗", ""))
    }
}
