package com.zwz.offlineledger.core.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 102 批：文本特征分类规则 + 草稿整数金额的纯 JVM 契约。 */
class TextCategoryRulesTest {

    private val parkingRaw = """
当前状态
支付成功
支付时间
2026年11月14日 14:34:06
商品
苏A777XG-南京国际博览中心P1停车场
商户全称
厦门泊云速停车科技有限公司
支付方式
中国银行储蓄卡(7375)
交易单号
4500000547202611149225367137
""".trimIndent()

    private val plainRaw = """
当前状态
支付成功
支付时间
2026年11月25日 09:37:46
商品
1005855838 朱文志快递
商户全称
中国邮政速递物流股份有限公司南京市分公司
支付方式
零钱通
交易单号
4500000390202611251184637158
""".trimIndent()

    @Test
    fun `default rules hit parking keyword and plate number`() {
        assertEquals(
            "养车 > 停车",
            TextIntakeInspector.matchTextCategory(parkingRaw, TextIntakeRules.DEFAULT),
        )
        // 只给车牌、不出现「停车」二字，也 MUST 命中伪关键词
        val plateOnly = "商品\n苏A777XG\n商户全称\n某某公司"
        assertEquals(
            "养车 > 停车",
            TextIntakeInspector.matchTextCategory(plateOnly, TextIntakeRules.DEFAULT),
        )
    }

    @Test
    fun `no hit returns null and does not guess`() {
        assertNull(TextIntakeInspector.matchTextCategory(plainRaw, TextIntakeRules.DEFAULT))
    }

    @Test
    fun `patch adds a new keyword rule`() {
        val pr = TextIntakeRules.withPatch("文本分类 话费 = 日常")
        val r = pr.rules
        assertEquals("日常", TextIntakeInspector.matchTextCategory("商品\n话费充值", r))
        assertTrue(pr.invalidLines.isEmpty())
    }

    @Test
    fun `same key overrides default target`() {
        val r = TextIntakeRules.withPatch("文本分类 停车 = 交通").rules
        assertEquals("交通", TextIntakeInspector.matchTextCategory(parkingRaw, r))
    }

    @Test
    fun `invalid text category line is reported`() {
        val pr = TextIntakeRules.withPatch("文本分类 停车 = ")
        val r = pr.rules
        assertTrue(pr.invalidLines.isNotEmpty())
        assertEquals(
            "养车 > 停车",
            TextIntakeInspector.matchTextCategory(parkingRaw, r),
        )
    }

    @Test
    fun `patch does not change amount or status guards`() {
        val base = TextIntakeRules.DEFAULT
        val patched = TextIntakeRules.withPatch(
            "文本分类 停车 = 日常\n状态词 += 付款完成"
        ).rules
        assertEquals(base.categoryMap, patched.categoryMap)
        assertEquals(base.discountWords, patched.discountWords)
        assertEquals(base.noiseLabels, patched.noiseLabels)
        assertEquals("日常", patched.textCategoryRules["停车"])
        assertTrue(patched.statusWords.contains("付款完成"))
        // 默认基线本身仍指向养车 > 停车，覆盖层只影响本次 patch 结果
        assertEquals("养车 > 停车", base.textCategoryRules["停车"])
    }

    @Test
    fun `from injects text category label into draft`() {
        val p = TextIntakeInspector.from("clipboard", parkingRaw)
        assertEquals("养车 > 停车", p.commitDraft?.textCategoryLabel)
        // 微信仍是半自动草稿，文本分类 MUST NOT 放宽金额门槛
        assertFalse(p.readyForAutoCommit)
    }

    @Test
    fun `from leaves label null when nothing matched`() {
        val p = TextIntakeInspector.from("clipboard", plainRaw)
        assertNull(p.commitDraft?.textCategoryLabel)
    }

    @Test
    fun `manual amount accepts integer and one decimal`() {
        assertEquals(1200L, TextIntakeInspector.yuanToCentsAbs("12"))
        assertEquals(1250L, TextIntakeInspector.yuanToCentsAbs("12.5"))
        assertEquals(1256L, TextIntakeInspector.yuanToCentsAbs("12.56"))
        assertNull(TextIntakeInspector.yuanToCentsAbs("12."))
        assertNull(TextIntakeInspector.yuanToCentsAbs("12.567"))
        assertNull(TextIntakeInspector.yuanToCentsAbs("12元"))
    }
}
