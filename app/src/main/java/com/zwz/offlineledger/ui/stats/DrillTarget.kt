package com.zwz.offlineledger.ui.stats

/**
 * 第 167 批：分类下钻目标的**显式三态**，纯 JVM（零 Android / Room 依赖）。
 *
 * 旧口径用 `drillCategoryId: Long?` 同时表达「没打开下钻」(null) 与
 * 「打开了未分类」(DAO 兜底的 0)，是一字段两义（第 150 批同型问题）。
 * 本类型把三者拆成编译期可穷尽的分支：
 * - [None]：未打开下钻，`drillRows` 为空
 * - [Category]：具体分类 id
 * - [Uncategorized]：无分类流水（`categoryId IS NULL`）
 *
 * MUST NOT 用 null 同时表示两件事，MUST NOT 引入 0 哨兵。
 * 下钻 SQL 参数统一由调用方 `when` 穷尽映射，编译器替我们找漏。
 */
sealed interface DrillTarget {
    data object None : DrillTarget
    data class Category(val id: Long) : DrillTarget
    data object Uncategorized : DrillTarget

    val isOpen: Boolean
        get() = this !== None
}
