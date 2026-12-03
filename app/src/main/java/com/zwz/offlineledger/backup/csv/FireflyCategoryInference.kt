package com.zwz.offlineledger.backup.csv

/**
 * 第 123 批：FF3 导入预览的分类自动推断，纯 JVM、零 Room 依赖。
 *
 * 第 74 批只按 `root` 找一级；命中后写了 `targetCategoryId`，
 * `LedgerRepository.importFirefly` 的按 id 分支会 `return@forEach`，
 * 反而把旧路径里「按 child 名复用同名二级」短路掉。
 * 本出口把推断一次性做到二级，执行层按 id 精确映射的契约一字不动。
 */
data class FireflyCategoryRef(
    val id: Long,
    val name: String,
    val type: String,
    val parentId: Long?,
    val level: Int
)

object FireflyCategoryInference {

    /**
     * 四级优先级；**多命中一律不猜**，返回 null 让使用者在预览页手动选。
     * 调用方 MUST 先按 type 隔离并排除归档项。
     */
    fun pick(
        refs: List<FireflyCategoryRef>,
        type: String,
        root: String,
        child: String
    ): FireflyCategoryRef? {
        val inType = refs.filter { it.type == type }
        val roots = inType.filter { it.level == 0 && it.name == root }
        // 多命中一律不猜：MUST 在 P1 之前短路，
        // 否则「两个同名一级 + 其中一个恰有同名二级」会被 P1 抢答。
        if (roots.size > 1) return null

        // P1：同父级下二级同名，恰好一条才敢自动
        if (roots.isNotEmpty() && child.isNotBlank()) {
            val rootIds: Set<Long> = roots.map { it.id }.toSet()
            val hits = inType.filter { r ->
                val pid: Long? = r.parentId
                r.level == 1 && r.name == child &&
                    pid != null && rootIds.contains(pid)
            }
            if (hits.size == 1) return hits.single()
        }
        // P2：只一级命中（第 74 批行为，零回归）
        if (roots.size == 1) return roots.single()
        // P3：一级没命中，同 type 下二级名全局恰好一条
        if (child.isNotBlank()) {
            val byName = inType.filter { it.level == 1 && it.name == child }
            if (byName.size == 1) return byName.single()
        }
        // P4：保持「按原名自动新建」
        return null
    }
}
