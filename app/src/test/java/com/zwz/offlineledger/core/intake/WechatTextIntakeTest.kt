package com.zwz.offlineledger.core.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 100 批：7 笔微信「全选 → 复制」实测原文。
 *
 * 微信支付凭证的金额是图片，系统全选复制不到，所以这 7 笔 MUST 全部停留在
 * 预填草稿（消费类）或「不进解析」（资金流转类），MUST NOT 自动落库。
 */
class WechatTextIntakeTest {

    private val parking = """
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

    private val hospital = """
当前状态
支付成功
支付时间
2026年11月25日 09:04:13
商品
1005855838 朱文志挂号
商户全称
江苏省中医院（江苏省中医临床研究院）
收单机构
财付通支付科技有限公司
支付方式
零钱通
交易单号
4500000570202611254955080700
商户单号
20261125090358789553253616
商家小程序
""".trimIndent()

    /** 带原价 / 优惠，但没有实付；22.00 只是可改候选。 */
    private val parkingWithDiscount = """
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
收单机构
财付通支付科技有限公司
支付方式
中国银行储蓄卡(7375)
交易单号
4500000527202611018708607896
商户单号
007e1UOlAZ4itucj
""".trimIndent()

    private val bankCardExpense = """
当前状态
支付成功
支付时间
2026年11月14日 14:34:06
商品
苏A777XG-南京国际博览中心P1停车场
商户全称
厦门泊云速停车科技有限公司
收单机构
银联商务支付股份有限公司
支付方式
中国银行储蓄卡(7375)
交易单号
4500000547202611149225367137
商户单号
30JWCTPCET202611149410933
""".trimIndent()

    private val intoLingqiantong = """
当前状态
已存入零钱
转账说明
微信转账
转账时间
2026年11月26日 14:56:57
收款时间
2026年11月26日 14:57:13
转账单号
1000050001202611260629528036271
""".trimIndent()

    private val qrReceive = """
当前状态
已收钱
收款方备注
二维码收款
收款时间
2026年10月6日 06:50:50
转账单号
10001073012026100600151653547110
""".trimIndent()

    private val transferOut = """
当前状态
对方已收钱
转账说明
房租
转账时间
2026年9月4日 20:34:32
收款时间
2026年9月4日 20:35:39
支付方式
中国银行储蓄卡(7375)
转账单号
1000050001202609040435043621324
""".trimIndent()

    /** 精简支付宝样例，只为证明分派没有伤到原有路径。 */
    private val alipay = """
南京青谷酒店管理有限公司
-12.00
交易成功
支付时间
2026-11-26 17:45:47
付款方式
交通银行信用卡(2203)
收单机构
北京海科融通支付服务有限公司
清算机构
中国银联股份有限公司
收款方全称
南京青谷酒店管理有限公司
订单号
2026112623001455461446630585
账单管理
账单分类
餐饮美食
""".trimIndent()

    @Test
    fun `all four wechat expense samples stay draft and never auto commit`() {
        listOf("零钱通停车" to parking, "零钱通挂号" to hospital,
            "带优惠" to parkingWithDiscount, "银行卡停车" to bankCardExpense
        ).forEach { (name, text) ->
            val p = TextIntakeInspector.from("clipboard", text)
            assertFalse("$name 不得自动落库", p.readyForAutoCommit)
            assertTrue("$name 缺金额提示", p.missing.any { it.contains("实付金额") })
            assertNotNull("$name 必须有可编辑草稿", p.commitDraft)
            assertEquals("$name 来源", "wechat", p.commitDraft!!.importSource)
            assertTrue("$name 单号", p.commitDraft.sourceId.length >= 20)
        }
    }

    @Test
    fun `merchant order number is never used as idempotency key`() {
        val a = TextIntakeInspector.from("clipboard", bankCardExpense).commitDraft!!
        assertEquals("4500000547202611149225367137", a.sourceId)
        val b = TextIntakeInspector.from("clipboard", parkingWithDiscount).commitDraft!!
        assertEquals("4500000527202611018708607896", b.sourceId)
        val c = TextIntakeInspector.from("clipboard", parking).commitDraft!!
        assertEquals("4500000390202611251184637158", c.sourceId)
    }

    @Test
    fun `discount arithmetic yields a reviewable editable candidate`() {
        val d = TextIntakeInspector.from("clipboard", parkingWithDiscount).commitDraft!!
        assertEquals("22.00", d.amountYuan)
        assertEquals(2200L, d.amountCents)
        assertTrue(d.amountNeedsReview)
        assertEquals("30.00", d.originalYuan)
        assertEquals("8.00", d.discountYuan)
        // 第 130 批翻转：候选只指实付；优惠 8.00 是原文明确文本，随草稿保留。
        assertEquals(800L, d.discountCents)
        assertEquals(3000L, d.amountCents + d.discountCents!!) // 原价 = 实付 + 优惠
        assertTrue(TextIntakeInspector.from("clipboard", parkingWithDiscount).warnings
            .any { it.contains("推导") })
    }

    @Test
    fun `middle dot date without zero padding parses to seconds`() {
        val p = TextIntakeInspector.from("clipboard", parkingWithDiscount)
        assertEquals(20261101, p.commitDraft!!.localDate)
        assertTrue(p.hasTime)
        assertTrue(p.commitDraft.timestamp > 0L)
    }

    @Test
    fun `full width parentheses in merchant name are safe`() {
        val a = TextIntakeInspector.from("clipboard", hospital).commitDraft!!
        assertEquals("江苏省中医院（江苏省中医临床研究院）", a.counterparty)
        assertEquals("零钱通", a.accountName)
        assertTrue(a.cardLast4.isEmpty())
        val b = TextIntakeInspector.from("clipboard", parkingWithDiscount).commitDraft!!
        assertEquals("国网汇通金财（北京）信息科技有限公司", b.counterparty)
    }

    @Test
    fun `bank card payment resolves plain name and last four`() {
        val d = TextIntakeInspector.from("clipboard", bankCardExpense).commitDraft!!
        assertEquals("中国银行", d.accountName)
        assertEquals("7375", d.cardLast4)
        assertEquals("厦门泊云速停车科技有限公司", d.counterparty)
        assertEquals("苏A777XG-南京国际博览中心P1停车场", d.note)
        assertEquals(20261114, d.localDate)
    }

    @Test
    fun `lingqiantong without last four warns instead of guessing`() {
        val p = TextIntakeInspector.from("clipboard", parking)
        assertEquals("零钱通", p.commitDraft!!.accountName)
        assertTrue(p.commitDraft.cardLast4.isEmpty())
        assertTrue(p.warnings.any { it.contains("未带尾号") })
    }

    @Test
    fun `transfer and receive samples are not parsed into drafts`() {
        listOf("已存入零钱" to intoLingqiantong, "已收钱" to qrReceive,
            "对方已收钱" to transferOut
        ).forEach { (name, text) ->
            val p = TextIntakeInspector.from("clipboard", text)
            assertFalse("$name", p.readyForAutoCommit)
            assertNull("$name 不得生成草稿", p.commitDraft)
            assertTrue("$name 资金流转提示", p.warnings.any { it.contains("资金流转") })
            assertTrue("$name 不进解析", p.missing.any { it.contains("不进自动记账解析") })
        }
    }

    @Test
    fun `alipay path is untouched by wechat dispatch`() {
        val p = TextIntakeInspector.from("send", alipay)
        assertTrue("missing=" + p.missing, p.readyForAutoCommit)
        assertEquals("alipay", p.commitDraft!!.importSource)
    }

    @Test
    fun `empty clipboard is a safe no op`() {
        val p = TextIntakeInspector.from("empty", "")
        assertFalse(p.readyForAutoCommit)
        assertTrue(p.missing.isNotEmpty())
    }
}


    /** 第 130 批：使用者真机原文 —— 话费充值，优惠行混文字也能取到 ￥5.00。 */
    @Test
    fun `wechat discount text with mixed words keeps discountCents`() {
        val raw = """
原价
￥15.00
优惠
中行财富节5元优惠￥5.00
当前状态
支付成功
支付时间
2026年12月3日 16:22:16
商品
为152****5266用户办理话费充值-订单编号:689012521049041728
商户全称
中移动金融科技有限公司
收单机构
财付通支付科技有限公司
支付方式
中国银行信用卡(7975)
交易单号
4500000593202612036773634962
商户单号
02502026120316220511162205116775
商家小程序
""".trimIndent()
        val p = TextIntakeInspector.from("clipboard", raw)
        val d = p.commitDraft!!
        assertEquals("wechat", d.importSource)
        assertEquals("4500000593202612036773634962", d.sourceId)
        assertEquals("15.00", d.originalYuan)
        assertEquals("5.00", d.discountYuan)
        assertEquals(500L, d.discountCents)
        assertEquals("10.00", d.amountYuan)
        assertEquals(1000L, d.amountCents)
        assertEquals(1500L, d.amountCents + d.discountCents!!)
        assertTrue(d.amountNeedsReview)
        // 微信永远只到草稿，本批不为「带优惠」放宽金额门槛。
        assertFalse(p.readyForAutoCommit)
    }
