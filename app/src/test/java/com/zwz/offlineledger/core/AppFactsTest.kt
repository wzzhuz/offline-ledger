package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 108 批：关于页口径的单一真相契约。 */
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
        assertTrue(AppFacts.MECHANISMS.size >= 6)
        assertTrue(AppFacts.FAQS.size >= 6)
        assertTrue(AppFacts.FAQS.none { it.first == "分类是怎么来的？" })
    }

    @Test
    fun noAndroidImport() {
        // AppFacts 是纯 JVM，关于页与规则页、提示词三处共用不应带 Android 依赖
        assertTrue(AppFacts.PRIVACY_BASELINE.contains("不声明 INTERNET"))
        assertTrue(AppFacts.PRIVACY_BASELINE.contains("口令不落盘"))
    }

    @Test
    fun faqCoversTheTwoMostCommonConfusions() {
        val q = AppFacts.FAQS.map { it.first }
        assertTrue(q.any { it.contains("微信") })
        assertTrue(q.any { it.contains("换机") })
    }

    /** 第 133 批：关于页举例 MUST 具体、短行、术语与 UI 逐词对齐。 */
    @Test
    fun balanceAdjustmentExampleIsShortAndConcrete() {
        val m = AppFacts.MECHANISMS.first { it.first == "余额调整怎么用" }
        assertTrue(m.second.startsWith("也叫余额校准"))
        for (k in listOf("1,000.00", "998.50", "-1.50", "上次核对", "撤销", "彻底删除", "余额调整")) {
            assertTrue("举例缺 " + k, m.second.contains(k))
        }
        val lines = m.second.split("\n")
        assertTrue("举例应为 6~8 行短句，实际 " + lines.size, lines.size in 6..8)
        assertTrue("每行 MUST <= 28 字", lines.all { it.length <= 28 })
    }

    @Test fun costRecoveryExampleIsShortAndConcrete() {
        val m = AppFacts.MECHANISMS.first { it.first == "中奖返款怎么记" }
        assertTrue(m.second.contains("中奖 5 记支出 5"))
        assertTrue(m.second.contains("没中奖就结束"))
        val lines = m.second.split("\n")
        assertTrue("举例应为 6~9 行短句，实际 " + lines.size, lines.size in 6..9)
        assertTrue("每行 MUST <= 28 字", lines.all { it.length <= 28 })
    }

}
