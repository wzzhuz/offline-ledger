package com.zwz.offlineledger.core.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 101 批：草稿页选择器字段的纯 JVM 契约。
 * 这些字段只在 UI / Repository 层消费，Inspector 产出的草稿 MUST 保持默认空值，
 * 由 Activity 预填、由使用者改或清空，MUST NOT 由解析器猜。
 */
class TextIntakeDraftPickerTest {

    private val wechat = """
当前状态
支付成功
支付时间
2026年11月25日 09:37:46
商品
1005855838 朱文志快递
商户全称
中国邮政速递物流股份有限公司南京市分公司
收单机构
财付通支付科技有限公司
支付方式
零钱通
交易单号
4500000390202611251184637158
商户单号
20261125093739169855666716
商家小程序
""".trimIndent()

    @Test
    fun `inspector keeps picker fields empty for wechat draft`() {
        val d = TextIntakeInspector.from("clipboard", wechat).commitDraft!!
        assertNull("账户必须由用户选，零钱通无尾号不得猜", d.accountId)
        assertNull("分类默认值由 Activity 推断预填，不由解析器猜", d.categoryId)
        assertFalse(d.categoryTouched)
        assertEquals("wechat", d.importSource)
    }

    @Test
    fun `copy carries explicit account and category choices`() {
        val d = TextIntakeInspector.from("clipboard", wechat).commitDraft!!
        val edited = d.copy(accountId = 7L, categoryId = 1003L, categoryTouched = true)
        assertEquals(7L, edited.accountId)
        assertEquals(1003L, edited.categoryId)
        assertTrue(edited.categoryTouched)
        // copy 不得动幂等键与来源
        assertEquals(d.sourceId, edited.sourceId)
        assertEquals(d.importSource, edited.importSource)
    }

    @Test
    fun `clearing category is distinguishable from never touched`() {
        val d = TextIntakeInspector.from("clipboard", wechat).commitDraft!!
        val cleared = d.copy(categoryId = null, categoryTouched = true)
        assertNull(cleared.categoryId)
        assertTrue("清空 MUST 带 touched，否则会被历史推断回填", cleared.categoryTouched)
        assertFalse(d.categoryTouched)
    }

    @Test
    fun `amount review flag is independent from picker fields`() {
        val discounted = """
原价
￥30.00
优惠
支付超给利8元优惠￥8.00
当前状态
支付成功
支付时间
2026年11月1日 12:50:06
商品
生活缴费
商户全称
国网汇通金财（北京）信息科技有限公司
支付方式
中国银行储蓄卡(7375)
交易单号
4500000527202611018708607896
""".trimIndent()
        val d = TextIntakeInspector.from("clipboard", discounted).commitDraft!!
        assertEquals("22.00", d.amountYuan)
        assertTrue(d.amountNeedsReview)
        // 第 130 批翻转：优惠是原文真值，随草稿保留；候选只指实付。
        assertEquals(800L, d.discountCents)
        assertNull(d.accountId)
        val picked = d.copy(accountId = 3L, categoryId = 1L, categoryTouched = true)
        assertTrue(picked.amountNeedsReview)
        assertEquals("22.00", picked.amountYuan)
    }
}
