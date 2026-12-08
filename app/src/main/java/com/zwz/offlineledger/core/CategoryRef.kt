package com.zwz.offlineledger.core

/**
 * 第 167 批：DAO 聚合行 → 领域层「分类引用」的**边界归一化**，纯 JVM。
 *
 * `records.categoryId` / `rootCategoryId` 是 nullable（无分类流水存 NULL），
 * 但 `CategoryTotalRow.categoryId` 声明为非空 `Long`，Room 读
 * `GROUP BY categoryId` 的结果时经 `Cursor.getLong()` 把 NULL 兜成 0。
 * 0 不是合法分类 id（`CategoryEntity.id` 自增从 1 起），
 * 它只是框架隐式行为产生的投影产物，MUST NOT 继续当作分类 id 往下传。
 *
 * 本函数是该隐式行为的**唯一消解点**：在 DAO → ViewModel 边界把投影行
 * 还原成领域真相 `null`。方向是「消除哨兵」，不是「固化哨兵」：
 * 下游 `ChartSlice.id` / `DrillTarget` / 下钻 SQL 全部按 `Long?` 贯通，
 * MUST NOT 在别处再写 `?: 0L` 或「未分类 = 0」常量。
 */
object CategoryRef {
    fun fromRowId(id: Long): Long? = id.takeIf { it != 0L }
}
