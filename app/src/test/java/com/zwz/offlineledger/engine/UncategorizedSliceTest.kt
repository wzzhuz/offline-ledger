package com.zwz.offlineledger.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 167 批：未分类扇区 id 为 null，抵扣表也用 null 键。
 * 修前 slice.id 被 DAO 兜成 0、抵扣表 key 也是 0 但 netSlices 查不到，
 * 或反之折成 0 哨兵；两者都会让未分类抵扣静默丢失、合计漂移。
 */
class UncategorizedSliceTest {

    @Test
    fun `null id slice picks up null key deduction`() {
        val slices = listOf(
            ChartData.ChartSlice(null, "未分类", null, 5000L),
            ChartData.ChartSlice(9L, "餐饮", null, 3000L)
        )
        val deductions: Map<Long?, Long> = mapOf(null to 1000L, 9L to 500L)
        val net = ChartData.netSlices(slices, deductions)
        assertEquals(4000L, net.single { it.id == null }.cents)
        assertEquals(2500L, net.single { it.id == 9L }.cents)
    }

    @Test
    fun `no deduction keeps gross amount`() {
        val slices = listOf(ChartData.ChartSlice(null, "未分类", null, 200L))
        val net = ChartData.netSlices(slices, emptyMap<Long?, Long>())
        assertEquals(200L, net.single().cents)
        assertTrue(net.single().id == null)
    }

    @Test
    fun `uncategorized income cost rows keep null key`() {
        val rows = listOf(
            ShareSlicePolicy.IncomeCostRow(null, null, 3000L, 1000L)
        )
        assertEquals(mapOf<Long?, Long>(null to 1000L),
            ShareSlicePolicy.incomeDeductions(rows, byRoot = true))
    }
}
