package com.zwz.offlineledger.engine

/**
 * 第 161 批：分类占比卡「收入维度」的净额切片口径，纯 JVM、零 Android / Room 依赖。
 *
 * 与支出侧的关键差别：中奖返款 INCOME 行同时带
 *  - 自身收入分类（categoryId / rootCategoryId，使用者在返款页选）；
 *  - 成本支出的分类快照（costCategoryId / costRootCategoryId）。
 * 收入维度 MUST 按【INCOME 自身分类】分组抵扣，MUST NOT 复用支出侧的
 * costRoot / costChild（那条按成本分类分组，减到收入侧会挂错分类）。
 *
 * SETTLEMENT 抵扣 MUST NOT 进收入侧：退款只冲减支出。
 */
object ShareSlicePolicy {

    /** 只读聚合行，与 Room 的 IncomeCostCategoryRow 字段一一对应，但不带注解。 */
    data class IncomeCostRow(
        val categoryId: Long?,
        val rootCategoryId: Long?,
        val grossCents: Long,
        val costCents: Long
    )

    /**
     * 按大类（byRoot=true，key = rootCategoryId ?: categoryId）或小类
     * （byRoot=false，key = categoryId）分组的抵扣额。
     * 每行先算 `min(到账毛额, 成本)`，再按 key 求和；空 key 保持 `null`「未分类」。
     * 第 167 批：MUST NOT 把 null 折成 0L 哨兵，抵扣表键与 `ChartSlice.id`
     * 同为 `Long?`，由 `ChartData.netSlices` 直接按 `settlements[s.id]` 查。
     */
    fun incomeDeductions(rows: List<IncomeCostRow>, byRoot: Boolean): Map<Long?, Long> =
        rows.filter { CostNet.deduction(it.grossCents, it.costCents) > 0L }
            .groupBy { row ->
                if (byRoot) row.rootCategoryId ?: row.categoryId else row.categoryId
            }
            .mapValues { (_, v) -> v.sumOf { CostNet.deduction(it.grossCents, it.costCents) } }

    /** 收入维度环中心：沿用既有单一真相，MUST NOT 另写一套净收入算法。 */
    fun incomeTotal(totalIncomeCents: Long, costIncomeGrossCents: Long, costCents: Long): Long =
        CostNet.incomeDisplay(totalIncomeCents, costIncomeGrossCents, costCents)
}
