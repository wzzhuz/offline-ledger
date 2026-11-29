package com.zwz.offlineledger.core.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryInferenceTest {

    private val standards = listOf(
        "南京青谷酒店管理有限公司",
        "南京优芙得餐饮管理有限公司",
        "南京福宝潮玩",
        "科巷冰糖藕",
    )

    private fun cats() = listOf(
        CategoryInference.CategoryRef(1L, null, 0, "EXPENSE", false),
        CategoryInference.CategoryRef(1001L, 1L, 1, "EXPENSE", false),
        CategoryInference.CategoryRef(2L, null, 0, "INCOME", false),
        CategoryInference.CategoryRef(9L, null, 0, "EXPENSE", true),
    )

    @Test fun fullNameIsItselfNoFakeHit() {
        assertEquals(listOf("南京青谷酒店管理有限公司"),
            CategoryInference.resolveKeys("南京青谷酒店管理有限公司", standards))
    }

    @Test fun fragmentResolvesToUniqueStandard() {
        assertEquals("南京青谷酒店管理有限公司",
            CategoryInference.completionTarget("青谷", standards))
    }

    @Test fun singleCharIsNotAutoCompleted() {
        assertNull(CategoryInference.completionTarget("青", listOf("南京青谷酒店管理有限公司")))
    }

    @Test fun shortFragmentIsNotAutoCompleted() {
        assertNull(CategoryInference.completionTarget("南京", listOf("南京青谷酒店管理有限公司", "南京福宝潮玩")))
    }

    @Test fun ambiguousFragmentNeverGuessed() {
        assertNull(CategoryInference.completionTarget("南京", standards))
    }

    @Test fun pickLatestWithSecondLevel() {
        val rows = listOf(
            CategoryInference.HistoryRow(1001L, 1L, "南京福宝潮玩"),
            CategoryInference.HistoryRow(1L, 1L, "南京福宝潮玩"),
        )
        assertEquals(CategoryInference.Pick(1001L, 1L),
            CategoryInference.pick(rows, "EXPENSE", cats()))
    }

    @Test fun archivedOrWrongTypeSkipsToNext() {
        val rows = listOf(
            CategoryInference.HistoryRow(9L, 9L, "归档分类"),
            CategoryInference.HistoryRow(2L, 2L, "收入分类"),
            CategoryInference.HistoryRow(1L, 1L, "有效分类"),
        )
        assertEquals(CategoryInference.Pick(1L, 1L),
            CategoryInference.pick(rows, "EXPENSE", cats()))
    }

    @Test fun allInvalidReturnsNull() {
        assertNull(CategoryInference.pick(
            listOf(CategoryInference.HistoryRow(2L, 2L, "收入分类")), "EXPENSE", cats()))
    }

    @Test fun fragmentCandidatesListedButNeverGuessed() {
        val all = listOf("青谷", "南京青谷酒店管理有限公司", "科巷", "科巷冰糖藕", "吴婷")
        val c = CategoryInference.fragmentCandidates(all, standards)
        assertEquals(setOf("青谷", "科巷"), c.map { it.first }.toSet())
        assertEquals(listOf("南京青谷酒店管理有限公司"), c.first { it.first == "青谷" }.second)
    }
}
