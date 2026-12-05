package com.zwz.offlineledger.engine

/**
 * 第 150 批：中奖返款在所有展示出口的净结果单一真相。
 *
 * 与第 149 批的关键差别：成本支出**回归普通支出**，已正常计入
 * `totalExpense` 与分类聚合。因此结余直接用 `SettlementNet.balance`
 * 就对，MUST NOT 再减一次成本；展示层只把「中奖款先冲抵掉的那部分
 * 本金」从收入侧与支出侧各减一次，收敛成 `deduction` 一个量。
 *
 * ⚠️ `SettlementNet`、既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、
 * `StatRules.SQL_STAT_RELEVANT` 一行不动；本对象只做展示层派生。
 */
object CostNet {

    /** 中奖款先冲抵掉的本金 = min(到账毛额, 成本)，恒非负。 */
    fun deduction(costIncomeGrossCents: Long, costCents: Long): Long =
        minOf(costIncomeGrossCents, costCents).coerceAtLeast(0L)

    /** 净收入（到账 > 成本）；用于收入详情页的「其中本金 / 净收入」说明。 */
    fun netIncome(costIncomeGrossCents: Long, costCents: Long): Long =
        (costIncomeGrossCents - costCents).coerceAtLeast(0L)

    /** 净亏损（成本 > 到账）；中奖 5 / 成本 10 → 5，仅用于文案与摘要。 */
    fun netExpense(costIncomeGrossCents: Long, costCents: Long): Long =
        (costCents - costIncomeGrossCents).coerceAtLeast(0L)

    /**
     * 收入展示值 = 总收入 − deduction。
     * MUST NOT 写成 `(totalIncome − costCents).coerceAtLeast(0)`：
     * 普通收入 100 + 中奖 5 / 成本 10 会被错算成 95，正确是 100 / 支出 5。
     */
    fun incomeDisplay(
        totalIncomeCents: Long, costIncomeGrossCents: Long, costCents: Long
    ): Long = totalIncomeCents - deduction(costIncomeGrossCents, costCents)

    /**
     * 趋势点位用的支出，**不钳制**（沿用第 148 批 `SettlementNet.netPoint` 口径）。
     * 跨月时成本在 t1 月、返款在 t2 月，t2 的支出点位是负值表示「净退回」，
     * 累计才恒等于「到账 − 成本」，净结余线也才能显示 +到账。
     * `ChartData.normalize` 本来就把负值画成 0。
     */
    fun expensePoint(
        netExpenseBaseCents: Long, costIncomeGrossCents: Long, costCents: Long
    ): Long = netExpenseBaseCents - deduction(costIncomeGrossCents, costCents)

    /**
     * 支出展示值 = 趋势点位钳制到 >= 0（顶部大数字 / 日头 / 分类切片不允许负数）。
     */
    fun expenseDisplay(
        netExpenseBaseCents: Long, costIncomeGrossCents: Long, costCents: Long
    ): Long = expensePoint(netExpenseBaseCents, costIncomeGrossCents, costCents)
        .coerceAtLeast(0L)
}
