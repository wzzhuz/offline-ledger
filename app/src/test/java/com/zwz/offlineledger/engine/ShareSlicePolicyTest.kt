package com.zwz.offlineledger.engine

import com.zwz.offlineledger.ui.stats.ShareDimension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 161 批：分类占比卡收支切换的纯 JVM 口径契约。 */
class ShareSlicePolicyTest {

    private fun row(
        categoryId: Long?, rootCategoryId: Long?, gross: Long, cost: Long
    ) = ShareSlicePolicy.IncomeCostRow(categoryId, rootCategoryId, gross, cost)

    @Test
    fun `dimension defaults to expense and toggles both ways`() {
        assertEquals(ShareDimension.EXPENSE, ShareDimension.EXPENSE.toggled.toggled)
        assertEquals(ShareDimension.INCOME, ShareDimension.EXPENSE.toggled)
        assertEquals(ShareDimension.EXPENSE, ShareDimension.INCOME.toggled)
        assertEquals("EXPENSE", ShareDimension.EXPENSE.type)
        assertEquals("INCOME", ShareDimension.INCOME.type)
    }

    @Test
    fun `deduction is grouped by income own category not cost category`() {
        // 成本支出在分类 1，返款 INCOME 自身选了收入分类 90（一级 9）。
        // 若错用成本分类分组，抵扣会挂到 1 上，收入分类 90 的 30 元不会被减。
        val rows = listOf(row(categoryId = 90L, rootCategoryId = 9L, gross = 3000L, cost = 1000L))
        val byRoot = ShareSlicePolicy.incomeDeductions(rows, byRoot = true)
        val byChild = ShareSlicePolicy.incomeDeductions(rows, byRoot = false)
        assertEquals(mapOf(9L to 1000L), byRoot)
        assertEquals(mapOf(90L to 1000L), byChild)
        assertFalse(byRoot.containsKey(1L))
        assertFalse(byChild.containsKey(1L))
    }

    @Test
    fun `deduction is min of gross and cost and sums per group`() {
        // 中奖 5 / 成本 10 → 只冲掉 5；中奖 30 / 成本 10 → 冲掉 10。
        val rows = listOf(
            row(90L, 9L, 500L, 1000L),
            row(91L, 9L, 3000L, 1000L),
            row(92L, 8L, 1000L, 1000L)
        )
        assertEquals(mapOf(9L to 1500L, 8L to 1000L),
            ShareSlicePolicy.incomeDeductions(rows, byRoot = true))
        assertEquals(mapOf(90L to 500L, 91L to 1000L, 92L to 1000L),
            ShareSlicePolicy.incomeDeductions(rows, byRoot = false))
    }

    @Test
    fun `income slices are clamped at zero and never negative`() {
        val income = listOf(
            ChartData.ChartSlice(90L, "中奖", null, 500L),
            ChartData.ChartSlice(10L, "工资", null, 80000L)
        )
        val deduct = ShareSlicePolicy.incomeDeductions(
            listOf(row(90L, 9L, 500L, 1000L)), byRoot = false
        )
        val slices = ChartData.netSlices(income, deduct)
        assertTrue(slices.none { it.cents < 0L })
        // 中奖那条被全额冲掉不绘制，工资原样保留。
        assertEquals(listOf(80000L), slices.map { it.cents })
    }

    @Test
    fun `income center uses incomeDisplay single source of truth`() {
        // 工资 800 + 中奖 30 / 成本 10 → 净收入 820，MUST NOT 是 830 或 800。
        assertEquals(82000L, ShareSlicePolicy.incomeTotal(83000L, 3000L, 1000L))
        // 工资 800 + 中奖 10 / 成本 10 → 净收入 800（中奖那 10 全被本金冲掉）
        assertEquals(80000L, ShareSlicePolicy.incomeTotal(81000L, 1000L, 1000L))
        // 中奖 5 / 成本 10（净亏损）→ 收入侧只冲 5，普通收入不被吃掉
        assertEquals(80000L, ShareSlicePolicy.incomeTotal(80500L, 500L, 1000L))
    }

    @Test
    fun `settlement deductions never enter income side`() {
        // 报销 100 只冲支出；收入侧中心仍是工资 800。
        val settle = 10000L
        val incomeTotal = ShareSlicePolicy.incomeTotal(80000L, 0L, 0L)
        val expenseNet = SettlementNet.netExpense(10000L, settle)
        assertEquals(80000L, incomeTotal)
        assertEquals(0L, expenseNet)
    }

    @Test
    fun `two dimensions keep independent totals checks`() {
        val expenseSlices = listOf(ChartData.ChartSlice(1L, "餐饮", null, 10000L))
        val incomeSlices = listOf(
            ChartData.ChartSlice(9L, "工资", null, 80000L),
            ChartData.ChartSlice(10L, "中奖", null, 2000L)
        )
        val expenseCheck = ChartData.checkTotals(expenseSlices, expenseSlices, 10000L)
        val incomeCheck = ChartData.checkTotals(incomeSlices, incomeSlices, 82000L)
        assertTrue(expenseCheck.consistent)
        assertTrue(incomeCheck.consistent)
        // 跨维度取分母会立刻不一致，证明两套 MUST 独立。
        assertFalse(ChartData.checkTotals(incomeSlices, incomeSlices, 10000L).consistent)
    }

    @Test
    fun `null category keys fall into the unclassified bucket`() {
        val rows = listOf(row(null, null, 3000L, 1000L))
        // 第 167 批：空 key 保持 null「未分类」，MUST NOT 折成 0L 哨兵。
        assertEquals(mapOf<Long?, Long>(null to 1000L),
            ShareSlicePolicy.incomeDeductions(rows, byRoot = true))
        assertEquals(mapOf<Long?, Long>(null to 1000L),
            ShareSlicePolicy.incomeDeductions(rows, byRoot = false))
    }
}
