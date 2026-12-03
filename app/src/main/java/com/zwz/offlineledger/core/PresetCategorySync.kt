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

/** 库中已存在行的只读投影：只带参与比对的三列 + id。 */
data class ExistingCategoryRow(
    val id: Long,
    val name: String,
    val iconName: String,
    val enabled: Boolean
)

/** 第 122 批 Q2=B：按 id 比对后的两组候选。 */
data class PresetSyncDiff(
    val missing: List<PresetCategoryRow>,
    val outdated: List<PresetCategoryRow>
)

data class PresetSyncOutcome(
    val inserted: Int,
    val updated: Int,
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

    /**
     * 第 122 批 Q2=B：只比较三个「清单定义字段」。
     * isArchived / sortOrder / type / parentId / level / colorHex 一律不参与比较，
     * 更不参与写入 —— 保住使用者主动归档、停用、改排序的成果。
     */
    fun changed(preset: PresetCategoryRow, existing: ExistingCategoryRow): Boolean =
        preset.name != existing.name ||
            preset.iconName != existing.iconName ||
            preset.enabled != existing.enabled

    /** 按 id 分「缺失」与「字段不一致」两组；父先子后只在缺失组内排。 */
    fun diff(
        preset: List<PresetCategoryRow>,
        existing: List<ExistingCategoryRow>
    ): PresetSyncDiff {
        val byId = existing.associateBy { it.id }
        val missing = mutableListOf<PresetCategoryRow>()
        val outdated = mutableListOf<PresetCategoryRow>()
        preset.forEach { r ->
            if (r.id > PRESET_ID_CEILING) return@forEach
            val e = byId[r.id]
            when {
                e == null -> missing += r
                changed(r, e) -> outdated += r
            }
        }
        return PresetSyncDiff(missing(preset, byId.keys), outdated.sortedBy { it.id })
    }
}
