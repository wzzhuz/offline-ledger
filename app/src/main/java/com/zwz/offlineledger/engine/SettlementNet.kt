package com.zwz.offlineledger.engine

/**
 * 第 148 批：退款 / 报销（SETTLEMENT）在**所有展示出口**的净额口径单一真相。
 *
 * 背景：阶段 6b 只在「分类占比 / 预算」里做了 `毛支出 − SETTLEMENT`，
 * 明细页三数、统计页顶部大数字 / 结余 / 趋势 / 日均 / 进度条 / 排行分母
 * 仍是毛值，于是同一屏出现「总支出 500、净支出 30、结余 −500」，
 * 而账户实际只少 30。本对象把减法收敛到一处，纯 JVM 可单测。
 *
 * ⚠️ 既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、
 * `StatRules.SQL_STAT_RELEVANT` 一行不动；本对象只做展示层派生。
 */
object SettlementNet {

    /**
     * 展示用的「支出」= 毛支出 − 退款，钳制到 >= 0。
     * 钳制是必要的：分类切片 / 环形图 / 预算进度不允许负支出，
     * 且 spec 明写「净额 <= 0 的分类不绘制扇区」。
     */
    fun netExpense(grossExpenseCents: Long, settlementCents: Long): Long =
        (grossExpenseCents - settlementCents).coerceAtLeast(0L)

    /**
     * 结余 = 收入 − 毛支出 + 退款。
     * MUST NOT 写成 `收入 − netExpense()`：跨月纯退款月
     * （本月无支出、只有 470 退款）netExpense 钳制为 0，
     * 那样结余会算成 0，而现金流实际是 +470。
     */
    fun balance(incomeCents: Long, grossExpenseCents: Long, settlementCents: Long): Long =
        incomeCents - grossExpenseCents + settlementCents

    /**
     * 趋势图点位用的净支出，**不钳制**（允许负，表示净退回）。
     * `ChartData.normalize` 本来就把负值画成 0；
     * 而净结余线 = 收入 − 本值，跨月纯退款月才能显示 +470。
     */
    fun netPoint(grossExpenseCents: Long, settlementCents: Long): Long =
        grossExpenseCents - settlementCents
}
