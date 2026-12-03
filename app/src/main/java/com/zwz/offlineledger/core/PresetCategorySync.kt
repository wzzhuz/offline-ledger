package com.zwz.offlineledger.core

/**
 * 第 121 批：补充预制分类的纯 JVM 比对出口，以及手工分类的 ID 分配出口。
 *
 * 零 Context / 零 DI / 零表结构变更，可直接写 JVM 单测（与 CategoryDeletionPolicy 同构）。
 * 预制 id 永久占用 1..99999；手工 / CSV / Firefly 新建分类一律 >= 100000，
 * 老库已有的小 id 行一个不动，AUTOINCREMENT 空洞仍不回填。
 */
data class PresetCategoryRow(
    val id: Long,
    val name: String,
    val type: String,
    val parentId: Long?,
    val level: Int,
    val iconName: String,
    val sortOrder: Int,
    val enabled: Boolean
)

data class PresetSyncOutcome(
    val inserted: Int,
    val skippedIds: List<Long>
)

object PresetCategorySync {

    const val MANUAL_CATEGORY_ID_FLOOR = 100_000L
    const val PRESET_ID_CEILING = 99_999L

    /** 单调不重复：老库最大 id 低于下限时直接跳到下限，高于下限时继续 +1。 */
    fun nextManualId(maxExistingId: Long): Long =
        maxOf(maxExistingId + 1L, MANUAL_CATEGORY_ID_FLOOR)

    /**
     * 按 id 比对：命中即算「已存在、不补」——
     * 无论该行被改名 / 归档 / 停用 / 调过排序，MUST NOT 覆盖、改回或复活。
     * 返回按「父先子后 + id」排序的缺失行，供事务内插入。
     */
    fun missing(
        preset: List<PresetCategoryRow>,
        existingIds: Set<Long>
    ): List<PresetCategoryRow> = preset
        .filter { it.id <= PRESET_ID_CEILING && it.id !in existingIds }
        .sortedWith(
            compareBy<PresetCategoryRow> { if (it.parentId == null) 0 else 1 }
                .thenBy { it.id }
        )

    /**
     * 事务内二次校验：预览之后、写入之前若 id 被别处占用，
     * 一律跳过并提示，MUST NOT 改号、MUST NOT 覆盖、MUST NOT 整表替换。
     */
    fun partition(
        chosen: List<PresetCategoryRow>,
        occupiedIds: Set<Long>
    ): Pair<List<PresetCategoryRow>, List<PresetCategoryRow>> =
        chosen.partition { it.id !in occupiedIds }
}
