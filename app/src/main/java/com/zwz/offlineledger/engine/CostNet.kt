package com.zwz.offlineledger.engine

/**
 * 第 149 批：本金回收（带成本 INCOME）在所有展示出口的净结果单一真相。
 *
 * 场景：银行只有两条流水（B 支出成本、A 入账到账），账本也 MUST 只有两条；
 * 统计只认净结果：到账 > 成本显示净收入、相等显示零收入、小于显示净支出。
 * 账户余额真相源仍是 SUM(amountCents)，净结果只在展示层派生。
 *
 * ⚠️ 既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、
 * `StatRules.SQL_STAT_RELEVANT` 与 `SettlementNet` 一行不动；本对象只做组合。
 */
object CostNet {

    /** 带成本 INCOME 的净收入（到账毛额 > 成本）。 */
    fun netIncome(costIncomeGrossCents: Long, costCents: Long): Long =
        (costIncomeGrossCents - costCents).coerceAtLeast(0L)

    /** 带成本 INCOME 的净支出（成本 > 到账毛额）；中奖 5 / 成本 10 → 5。 */
    fun netExpense(costIncomeGrossCents: Long, costCents: Long): Long =
        (costCents - costIncomeGrossCents).coerceAtLeast(0L)

    /**
     * 收入展示值 = 普通收入 + 带成本部分净收入。
     * MUST NOT 写成 (totalIncome - costCents).coerceAtLeast(0)：
     * 普通收入 100 + 中奖 5 / 成本 10 会被错算成 95，正确是 100 / 支出 5。
     */
    fun incomeDisplay(
        totalIncomeCents: Long, costIncomeGrossCents: Long, costCents: Long
    ): Long = totalIncomeCents - costIncomeGrossCents +
            netIncome(costIncomeGrossCents, costCents)

    /** 支出展示值 = 退款净支出 + 本金回收派生净支出。 */
    fun expenseDisplay(
        netExpenseBaseCents: Long, costIncomeGrossCents: Long, costCents: Long
    ): Long = netExpenseBaseCents + netExpense(costIncomeGrossCents, costCents)

    /**
     * 结余 = 第 148 批结余 − 成本。成本支出 excludeFromStats=true 不在毛支出里，
     * 到账已在 income 里，故减掉成本后恰好等于「到账 − 成本」。
     */
    fun balance(baseBalanceCents: Long, costCents: Long): Long =
        baseBalanceCents - costCents
}
