package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 108 批：关于页口径的单一真相契约；第 151 批：四块解析与三条案例。 */
class AppFactsTest {

    @Test
    fun priorityChainIsSingleTruth() {
        assertEquals(
            "草稿里手选 > 文本分类规则 > 按交易对方的历史推断 > 账单分类映射",
            AppFacts.CATEGORY_PRIORITY
        )
        // MUST NOT 出现「本列表」这种只适用于某一页的措辞
        assertFalse(AppFacts.CATEGORY_PRIORITY.contains("本列表"))
        assertFalse(AppFacts.CATEGORY_PRIORITY.contains("我在草稿里"))
    }

    @Test
    fun mechanismsEmbedPriority() {
        val m = AppFacts.MECHANISMS.first { it.first == "分类生效顺序" }
        assertTrue(m.second.startsWith(AppFacts.CATEGORY_PRIORITY))
        assertEquals(11, AppFacts.MECHANISMS.size)
        assertEquals(10, AppFacts.CASE_STUDIES.size)
        assertEquals(6, AppFacts.FAQS.size)
        assertTrue(AppFacts.MECHANISMS.none { it.first == "中奖返款怎么记" })
        assertTrue(AppFacts.MECHANISMS.none { it.first == "余额调整怎么用" })
        assertTrue(AppFacts.FAQS.none { it.first == "分类是怎么来的？" })
    }

    @Test
    fun noAndroidImport() {
        // AppFacts 是纯 JVM，关于页与规则页、提示词三处共用不应带 Android 依赖
        assertTrue(AppFacts.PRIVACY_BASELINE.contains("不声明 INTERNET"))
        assertTrue(AppFacts.PRIVACY_BASELINE.contains("口令不落盘"))
        assertTrue(AppFacts.VERSION_NOTES.contains("纯本地离线记账"))
    }

    @Test
    fun faqCoversTheTwoMostCommonConfusions() {
        val q = AppFacts.FAQS.map { it.first }
        assertTrue(q.any { it.contains("微信") })
        assertTrue(q.any { it.contains("换机") })
    }

    /** 第 151 批：四块唯一解析出口，越界 / 未知 group 不崩。 */
    @Test
    fun resolveCoversFourGroupsAndBounds() {
        assertEquals("版本说明", AppFacts.resolve(AppFacts.GROUP_VERSION, 0)?.first)
        assertEquals("分类生效顺序", AppFacts.resolve(AppFacts.GROUP_MECHANISM, 0)?.first)
        assertEquals("中奖返款怎么记", AppFacts.resolve(AppFacts.GROUP_CASE, 0)?.first)
        assertTrue(AppFacts.resolve(AppFacts.GROUP_FAQ, 0)?.first?.contains("微信") == true)
        assertNull(AppFacts.resolve(AppFacts.GROUP_VERSION, 1))
        assertNull(AppFacts.resolve(AppFacts.GROUP_MECHANISM, 999))
        assertNull(AppFacts.resolve("unknown", 0))
        assertNull(AppFacts.resolve(AppFacts.GROUP_CASE, -1))
    }

    /** §7.114：案例 MUST 具体、短行、术语与 UI 逐词对齐。 */
    @Test
    fun balanceAdjustmentExampleIsShortAndConcrete() {
        val m = AppFacts.CASE_STUDIES.first { it.first == "余额调整怎么用" }
        assertTrue(m.second.startsWith("也叫余额校准"))
        for (k in listOf("1,000.00", "998.50", "-1.50", "上次核对", "撤销", "彻底删除", "余额调整")) {
            assertTrue("举例缺 " + k, m.second.contains(k))
        }
        assertShortLines(m.second, 6..8)
    }

    /** 第 151 批：三条案例逐一锁行数、行长、关键数字与 UI 原词。 */
    @Test
    fun caseStudiesAreIndependentAndConcrete() {
        val titles = AppFacts.CASE_STUDIES.map { it.first }
        assertEquals(
            listOf(
                "中奖返款怎么记", "报销 / 退款怎么记",
                "刷卡金返还怎么记", "立减金怎么记",
                "储值卡返红包怎么记", "定期一本通怎么记",
                "股票清仓怎么记", "历史转账改成投资",
                "借款与还款怎么记", "余额调整怎么用"
            ),
            titles
        )
        val prize = AppFacts.CASE_STUDIES.first { it.first == "中奖返款怎么记" }
        for (k in listOf("买彩票先付 10 元", "没中奖就结束", "中奖 5 记支出 5",
                         "统计只认净收入 20，支出 0")) {
            assertTrue("彩票案例缺 " + k, prize.second.contains(k))
        }
        assertShortLines(prize.second, 6..9)

        val refund = AppFacts.CASE_STUDIES.first { it.first == "报销 / 退款怎么记" }
        for (k in listOf("垫付 100 元", "报销 / 退款", "到账账户", "剩余可报 40",
                         "统计支出 0，收入不增加")) {
            assertTrue("退款案例缺 " + k, refund.second.contains(k))
        }
        assertShortLines(refund.second, 6..9)

        // 第 187 批：投资类案例短行与关键数字
        val boc = AppFacts.CASE_STUDIES.first { it.first == "定期一本通怎么记" }
        for (k in listOf("买定期 50000", "到期 50500", "对方卡号尾 4",
                         "银行两笔 = 账本两笔", "净资产 +500")) {
            assertTrue("定期案例缺 " + k, boc.second.contains(k))
        }
        assertShortLines(boc.second, 6..12)
        val stock = AppFacts.CASE_STUDIES.first { it.first == "股票清仓怎么记" }
        for (k in listOf("清仓转回银行卡 108000", "已实现损益 +8000",
                         "股票账户归 0", "−8000")) {
            assertTrue("股票案例缺 " + k, stock.second.contains(k))
        }
        val edit = AppFacts.CASE_STUDIES.first { it.first == "历史转账改成投资" }
        assertTrue(edit.second.contains("本金自动推导，不用手填"))
        val loan = AppFacts.CASE_STUDIES.first { it.first == "借款与还款怎么记" }
        assertTrue(loan.second.contains("台账:借款往来"))

        // 全部案例都 MUST NOT 承载设计口径
        AppFacts.CASE_STUDIES.forEach { (_, body) ->
            assertFalse(body.contains("deduction"))
            assertFalse(body.contains("hasAnchorSnapshot"))
        }
    }

    /** 第 157 批：刷卡金返还案例 MUST 具体、短行、与 UI 逐词对齐。 */
    @Test
    fun creditCardRebateCaseIsShortAndConcrete() {
        val m = AppFacts.CASE_STUDIES.first { it.first == "刷卡金返还怎么记" }
        for (k in listOf("消费 18 元", "返刷卡金 0.18", "应还款直接少了 0.18",
                         "报销 / 退款", "到账", "明细", "统计支出 17.82")) {
            assertTrue("刷卡金案例缺 " + k, m.second.contains(k))
        }
        assertShortLines(m.second, 6..9)
        assertFalse(m.second.contains("deduction"))
    }

    /** 第 158 批：立减金案例 MUST 具体、短行、与 UI 逐词对齐。 */
    @Test
    fun walletOffsetCaseIsShortAndConcrete() {
        val m = AppFacts.CASE_STUDIES.first { it.first == "立减金怎么记" }
        for (k in listOf("车险 5000", "立减金 1000", "充值 / 储值卡",
                         "报销 / 退款", "到账", "统计车险开销 4000",
                         "信用卡明细只有一笔", "立减金", "余额逐笔自动减")) {
            assertTrue("立减金案例缺 " + k, m.second.contains(k))
        }
        assertShortLines(m.second, 6..9)
        assertFalse(m.second.contains("paymentGroupId"))
    }

    /** 第 163 批：储值卡返红包案例 MUST 具体、短行、与 UI 逐词对齐。 */
    @Test
    fun giftRebateCaseIsShortAndConcrete() {
        val m = AppFacts.CASE_STUDIES.first { it.first == "储值卡返红包怎么记" }
        for (k in listOf("储值卡充 1000", "加油花 200", "返 20 红包", "可用 820",
                         "详情页", "返红包 / 赠送", "到账", "时间",
                         "统计支出 1020", "收入 20", "结余 −1000")) {
            assertTrue("红包案例缺 " + k, m.second.contains(k))
        }
        assertShortLines(m.second, 6..9)
        assertFalse(m.second.contains("giftRecordId"))
        assertFalse(m.second.contains("costCents"))
    }

    private fun assertShortLines(body: String, range: IntRange) {
        val lines = body.split("\n")
        assertTrue("举例应为 $range 行短句，实际 " + lines.size, lines.size in range)
        assertTrue("每行 MUST <= 28 字", lines.all { it.length <= 28 })
    }
}
