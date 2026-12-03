package com.zwz.offlineledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 121 批：补种比对与手工 id 下限，纯 JVM，不依赖 Room / android.jar。 */
class PresetCategorySyncTest {

    private fun row(id: Long, parent: Long? = null, name: String = "n$id") =
        PresetCategoryRow(id, name, "EXPENSE", parent, if (parent == null) 0 else 1,
            "home", 1, true)

    @Test
    fun `manual id never enters preset range`() {
        assertEquals(100_000L, PresetCategorySync.nextManualId(34_004L))
        assertEquals(100_000L, PresetCategorySync.nextManualId(0L))
        assertEquals(100_138L, PresetCategorySync.nextManualId(100_137L))
        assertEquals(100_000L, PresetCategorySync.MANUAL_CATEGORY_ID_FLOOR)
        assertEquals(99_999L, PresetCategorySync.PRESET_ID_CEILING)
    }

    @Test
    fun `missing is by id and existing rows are never touched`() {
        val preset = listOf(row(11L), row(11_001L, 11L), row(11_009L, 11L, "家用"))
        val existing = setOf(11L, 11_001L)
        val missing = PresetCategorySync.missing(preset, existing)
        assertEquals(1, missing.size)
        assertEquals(11_009L, missing.single().id)
        assertEquals("家用", missing.single().name)
    }

    @Test
    fun `archived renamed and disabled presets still count as existing`() {
        val preset = listOf(row(11_001L, 11L), row(11_009L, 11L))
        // 比对只认 id，不认名称 / enabled / isArchived / sortOrder
        val missing = PresetCategorySync.missing(preset, setOf(11_001L))
        assertEquals(listOf(11_009L), missing.map { it.id })
    }

    @Test
    fun `missing is parent first then id`() {
        val preset = listOf(row(11_009L, 11L), row(12L), row(11_002L, 11L))
        val missing = PresetCategorySync.missing(preset, emptySet())
        assertEquals(listOf(12L, 11_002L, 11_009L), missing.map { it.id })
    }

    @Test
    fun `rows outside preset ceiling are never inserted`() {
        val preset = listOf(row(100_001L), row(11_009L, 11L))
        assertEquals(listOf(11_009L), PresetCategorySync.missing(preset, emptySet()).map { it.id })
    }

    @Test
    fun `occupied id is skipped and reported`() {
        val chosen = listOf(row(11_009L, 11L), row(11_010L, 11L))
        val (insertable, skipped) = PresetCategorySync.partition(chosen, setOf(11_009L))
        assertEquals(listOf(11_010L), insertable.map { it.id })
        assertEquals(listOf(11_009L), skipped.map { it.id })
    }

    @Test
    fun `v4 home expense follows parent times 1000 rule`() {
        val home = row(11_009L, 11L, "家用")
        assertEquals(11L, home.id / 1000L)
        assertEquals(11L, home.parentId!!)
    }

    private fun existing(id: Long, name: String, icon: String = "home", on: Boolean = true) =
        com.zwz.offlineledger.core.ExistingCategoryRow(id, name, icon, on)

    @Test
    fun `diff splits missing and outdated by id`() {
        val preset = listOf(row(11L), row(11_001L, 11L, "加油"), row(11_009L, 11L, "家用"))
        val cur = listOf(
            // row() 的默认名是 "n11"，这里必须一致，否则 11L 会被判成字段差异
            existing(11L, "n11"),
            existing(11_001L, "加油充电"),
            existing(11_009L, "家用", "heart-handshake", false)
        )
        val diff = PresetCategorySync.diff(preset, cur)
        assertTrue(diff.missing.isEmpty())
        assertEquals(listOf(11_001L, 11_009L), diff.outdated.map { it.id })
    }

    @Test
    fun `changed only compares name iconKey and enabled`() {
        assertTrue(PresetCategorySync.changed(
            row(11_001L, 11L, "加油"), existing(11_001L, "加油充电")))
        assertTrue(PresetCategorySync.changed(
            row(11_009L, 11L, "家用"), existing(11_009L, "家用", "flower", false)))
        // 归档 / 排序不在 ExistingCategoryRow 里，天然不参与比较
        assertFalse(PresetCategorySync.changed(
            row(11_001L, 11L, "理发美容"),
            existing(11_001L, "理发美容", "home", true)))
    }

    @Test
    fun `rows outside preset ceiling never enter diff`() {
        val preset = listOf(row(100_001L), row(11_009L, 11L))
        val diff = PresetCategorySync.diff(preset, emptyList())
        assertEquals(listOf(11_009L), diff.missing.map { it.id })
        assertTrue(diff.outdated.isEmpty())
    }

    @Test
    fun `v5 car rows are all enabled in diff`() {
        val preset = (3001L..3010L).map { row(it, 3L, "n$it") }
        val cur = listOf(existing(3001L, "加油充电"), existing(3007L, "年检上牌", "file", false))
        val diff = PresetCategorySync.diff(preset, cur)
        assertEquals(listOf(3001L, 3007L), diff.outdated.map { it.id })
        assertEquals(8, diff.missing.size)
    }
}
