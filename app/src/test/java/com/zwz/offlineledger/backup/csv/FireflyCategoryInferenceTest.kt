package com.zwz.offlineledger.backup.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 第 123 批：FF3 四级分类推断，纯 JVM。 */
class FireflyCategoryInferenceTest {

    private fun root(id: Long, name: String, type: String = "EXPENSE") =
        FireflyCategoryRef(id, name, type, null, 0)

    private fun leaf(id: Long, parent: Long, name: String, type: String = "EXPENSE") =
        FireflyCategoryRef(id, name, type, parent, 1)

    private fun idOf(r: FireflyCategoryRef?): Long = r?.id ?: -1L
    private fun levelOf(r: FireflyCategoryRef?): Int = r?.level ?: -1

    private fun refs() = listOf(
        root(1L, "餐饮"),
        leaf(1001L, 1L, "正餐"),
        leaf(1002L, 1L, "外卖"),
        root(2L, "交通"),
        leaf(2001L, 2L, "公共交通"),
        root(30L, "工资", "INCOME"),
        leaf(30001L, 30L, "工资", "INCOME")
    )

    @Test
    fun `P1 maps to same parent child`() {
        val hit = FireflyCategoryInference.pick(refs(), "EXPENSE", "餐饮", "外卖")
        assertEquals(1002L, idOf(hit))
        assertEquals(1, levelOf(hit))
    }

    @Test
    fun `P2 maps to root when child is blank or unknown`() {
        assertEquals(1L, idOf(FireflyCategoryInference.pick(refs(), "EXPENSE", "餐饮", "")))
        assertEquals(1L, idOf(FireflyCategoryInference.pick(refs(), "EXPENSE", "餐饮", "夜宵")))
    }

    @Test
    fun `P3 maps to globally unique leaf when root is missing`() {
        val hit = FireflyCategoryInference.pick(refs(), "EXPENSE", "生活", "公共交通")
        assertEquals(2001L, idOf(hit))
    }

    @Test
    fun `P4 returns null when nothing matches`() {
        assertNull(FireflyCategoryInference.pick(refs(), "EXPENSE", "未知", "未知"))
        assertNull(FireflyCategoryInference.pick(emptyList(), "EXPENSE", "餐饮", "外卖"))
    }

    @Test
    fun `type isolation prevents expense hitting income category`() {
        assertNull(FireflyCategoryInference.pick(refs(), "EXPENSE", "工资", "工资"))
        assertEquals(30001L,
            idOf(FireflyCategoryInference.pick(refs(), "INCOME", "工资", "工资")))
    }

    @Test
    fun `multiple root hits never guess`() {
        val dup = refs() + root(99L, "餐饮")
        assertNull(FireflyCategoryInference.pick(dup, "EXPENSE", "餐饮", "外卖"))
    }

    @Test
    fun `multiple leaf hits never guess`() {
        // 手工在不同父级下造了同名二级「洗车」
        val dup = refs() + root(3L, "养车") +
            leaf(3001L, 2L, "洗车") + leaf(3002L, 3L, "洗车")
        assertNull(FireflyCategoryInference.pick(dup, "EXPENSE", "生活", "洗车"))
    }

    @Test
    fun `globally unique leaf lands on leaf not new category`() {
        val only = listOf(root(1L, "餐饮"), leaf(1002L, 1L, "外卖"))
        assertEquals(1002L,
            idOf(FireflyCategoryInference.pick(only, "EXPENSE", "其它", "外卖")))
    }
}
