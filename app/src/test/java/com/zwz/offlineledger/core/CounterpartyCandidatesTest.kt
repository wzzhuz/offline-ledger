package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 175 批：收款方「不再推荐」保序过滤，纯 JVM 唯一出口。 */
class CounterpartyCandidatesTest {

    @Test
    fun hidden_name_is_removed_without_reordering() {
        val items = listOf("昨天去的店", "三年前的店", "盒马", "地铁")
        val out = CounterpartyCandidates.applyHidden(items, setOf("三年前的店"))
        assertEquals(listOf("昨天去的店", "盒马", "地铁"), out)
    }

    @Test
    fun dao_recency_order_is_never_resorted() {
        // DAO 已按 MAX(timestamp) DESC 排好；过滤 MUST NOT 重排或二次去重。
        val items = listOf("盒马", "盒马 ", "地铁", "咖啡")
        val out = CounterpartyCandidates.applyHidden(items, emptySet())
        assertEquals(items, out)
        assertEquals(4, out.size)
    }

    @Test
    fun empty_hidden_is_noop() {
        val items = listOf("A", "B", "C")
        assertEquals(items, CounterpartyCandidates.applyHidden(items, emptySet()))
    }

    @Test
    fun all_hidden_gives_empty() {
        val items = listOf("A", "B")
        assertTrue(CounterpartyCandidates.applyHidden(items, setOf("A", "B")).isEmpty())
    }

    @Test
    fun trim_boundary_and_exact_match() {
        val items = listOf(" 盒马 ", "盒马")
        val out = CounterpartyCandidates.applyHidden(items, setOf("盒马"))
        assertTrue(out.isEmpty())
        assertEquals(listOf(" 盒马 ", "盒马"),
            CounterpartyCandidates.applyHidden(items, setOf("盒")))
    }

    @Test
    fun hide_then_unhide_restores_order() {
        val items = listOf("昨天", "前天", "去年")
        val hidden = setOf("前天")
        val filtered = CounterpartyCandidates.applyHidden(items, hidden)
        assertEquals(listOf("昨天", "去年"), filtered)
        val restored = CounterpartyCandidates.applyHidden(items, hidden - "前天")
        assertEquals(items, restored)
    }

    @Test
    fun empty_candidates_are_safe() {
        assertTrue(CounterpartyCandidates.applyHidden(emptyList(), setOf("X")).isEmpty())
    }
}
