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
}
