package com.zwz.offlineledger.backup.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 123 批：FF3 账户名尾号解析，纯 JVM。 */
class FireflyAccountNameTest {

    private fun check(raw: String, name: String, last4: String?) {
        val p = FireflyAccountName.parse(raw)
        assertEquals(name, p.pureName)
        if (last4 == null) assertNull(p.cardLast4)
        else assertEquals(last4, p.cardLast4)
    }

    @Test
    fun `bare trailing four digits are extracted`() {
        check("交通银行信用卡2203", "交通银行信用卡", "2203")
        check("中国银行9565", "中国银行", "9565")
        check("中国银行7375", "中国银行", "7375")
    }

    @Test
    fun `separated trailing four digits are extracted`() {
        check("中国石化加油卡-5663", "中国石化加油卡", "5663")
        check("招商银行 1122", "招商银行", "1122")
        check("招商银行_1122", "招商银行", "1122")
    }

    @Test
    fun `paren suffix reuses csv matcher`() {
        check("招商银行(1122)", "招商银行", "1122")
        check("工商银行 (1122)", "工商银行", "1122")
        check("招商银行（1122）", "招商银行", "1122")
    }

    @Test
    fun `names without four digit suffix are untouched`() {
        check("支付宝花呗", "支付宝花呗", null)
        check("美团月付", "美团月付", null)
        check("我的卡 (12)", "我的卡 (12)", null)
        check("东兴证券资金", "东兴证券资金", null)
    }

    @Test
    fun `pure numeric and one char base are not extracted`() {
        check("1234", "1234", null)
        check("A1234", "A1234", null)
        check("(1122)", "(1122)", null)
    }

    @Test
    fun `resolveAccount picks the right card by last4`() {
        val refs = listOf(
            AccountRef(1L, "中国银行", "9565"),
            AccountRef(2L, "中国银行", "7375")
        )
        val p = FireflyAccountName.parse("中国银行7375")
        val m = resolveAccount(refs, ParsedAccount(p.pureName, p.cardLast4))
        assertNull(FireflyAccountName.parse("支付宝花呗").cardLast4)
        val hitId = (m as? AccountMatch.Unique)?.ref?.id ?: -1L
        assertEquals(2L, hitId)
    }

    @Test
    fun `card kind normalization still applies after parsing`() {
        // 本机叫「交通银行」，FF3 叫「交通银行信用卡2203」
        val refs = listOf(AccountRef(7L, "交通银行", "2203"))
        val p = FireflyAccountName.parse("交通银行信用卡2203")
        val m = resolveAccount(refs, ParsedAccount(p.pureName, p.cardLast4))
        val hitId = (m as? AccountMatch.Unique)?.ref?.id ?: -1L
        assertEquals(7L, hitId)
    }
}
