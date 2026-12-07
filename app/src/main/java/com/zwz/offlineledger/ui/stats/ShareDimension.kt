package com.zwz.offlineledger.ui.stats

/**
 * 第 161 批：分类占比卡的收支维度。
 *
 * 纯 Kotlin 零 Android 依赖，便于 JVM 单测；`type` 直接作为
 * `RecordDao` 下钻 SQL 的单类型过滤值，MUST NOT 再写 `IN ('EXPENSE','INCOME')`。
 * 只在本次查看态里生效：默认 EXPENSE，冷启动回默认，不写 prefs / 备份 DTO。
 */
enum class ShareDimension(val type: String) {
    EXPENSE("EXPENSE"),
    INCOME("INCOME");

    val toggled: ShareDimension get() = if (this == EXPENSE) INCOME else EXPENSE
}
