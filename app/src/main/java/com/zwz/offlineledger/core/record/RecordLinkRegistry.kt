package com.zwz.offlineledger.core.record

/**
 * 第 198 批：关联类型注册表（纯 JVM 单一出口）。
 *
 * kind → 允许的 role 集合 + 各 role 基数 + 详情展示模板 + 是否参与余额/统计。
 * 以后新增第 6 种关联 = 这里加一项 + 一个展示模板 + 契约登记，
 * **主表零改动**，正是「通用关联能力」的落点。
 *
 * 基数规则后续可调整：放宽 / 新增 kind 只改本表一处常量 + 单测 + 契约，
 * 不改表、不卸载重装；收紧基数要另定「存量数据豁免 / 只读告警」策略。
 * 边界：基数规则属关联层内部演进；**一旦牵扯余额或统计真相源
 * （如 SETTLEMENT 累计限额可超），就不再是关联层调整**，属统计口径变更。
 *
 * 本表 MUST NOT 参与金额运算：关联层是只读分组维度，
 * 不参与本金推算、余额规则、StatRules 唯一口径、Δ_R / B₀ / 三道自检。
 */
object RecordLinkRegistry {

    const val SETTLEMENT_ORIGINAL = "SETTLEMENT_ORIGINAL"
    const val PRIZE_RETURN = "PRIZE_RETURN"
    const val GIFT_REBATE = "GIFT_REBATE"
    const val PAYMENT_SPLIT = "PAYMENT_SPLIT"
    const val INVESTMENT_LOT = "INVESTMENT_LOT"

    const val ROLE_ORIGINAL = "ORIGINAL"
    const val ROLE_SETTLEMENT = "SETTLEMENT"
    const val ROLE_PRIZE_INCOME = "PRIZE_INCOME"
    const val ROLE_GIFT_INCOME = "GIFT_INCOME"
    const val ROLE_SPLIT_MEMBER = "SPLIT_MEMBER"
    const val ROLE_BUY = "BUY"
    const val ROLE_EXIT = "EXIT"

    const val STATUS_OPEN = "OPEN"
    const val STATUS_CLOSED = "CLOSED"

    /** 详情展示模板标识；UI 按它分流，非投资 kind 沿用既有文案。 */
    const val TEMPLATE_LEGACY = "LEGACY"
    const val TEMPLATE_INVESTMENT_LOT = "INVESTMENT_LOT"

    data class Rule(
        val kind: String,
        /** role → 允许条数上限；Int.MAX_VALUE 表示 1:N 无硬上限。 */
        val maxByRole: Map<String, Int>,
        val template: String,
        /** 是否参与余额 / 统计；当前所有 kind 均为 false（只读分组维度）。 */
        val affectsBalanceOrStats: Boolean = false
    )

    /**
     * 基数按现状固化（使用者确认）：
     * SETTLEMENT 原支出 1 : N 条冲减；PRIZE_RETURN 1 : 1；
     * GIFT_REBATE 1 : N；PAYMENT_SPLIT 恰好 2 条；
     * INVESTMENT_LOT BUY 1 : EXIT N。
     */
    val RULES: List<Rule> = listOf(
        Rule(SETTLEMENT_ORIGINAL, mapOf(ROLE_ORIGINAL to 1, ROLE_SETTLEMENT to Int.MAX_VALUE), TEMPLATE_LEGACY),
        Rule(PRIZE_RETURN, mapOf(ROLE_ORIGINAL to 1, ROLE_PRIZE_INCOME to 1), TEMPLATE_LEGACY),
        Rule(GIFT_REBATE, mapOf(ROLE_ORIGINAL to 1, ROLE_GIFT_INCOME to Int.MAX_VALUE), TEMPLATE_LEGACY),
        Rule(PAYMENT_SPLIT, mapOf(ROLE_SPLIT_MEMBER to 2), TEMPLATE_LEGACY),
        Rule(INVESTMENT_LOT, mapOf(ROLE_BUY to 1, ROLE_EXIT to Int.MAX_VALUE), TEMPLATE_INVESTMENT_LOT)
    )

    val kinds: Set<String> get() = RULES.map { it.kind }.toSet()

    fun ruleOf(kind: String): Rule? = RULES.firstOrNull { it.kind == kind }

    fun templateOf(kind: String): String = ruleOf(kind)?.template ?: TEMPLATE_LEGACY

    /**
     * 纯 JVM 基数校验；写入关联成员前 MUST 调用。
     * 返回 null 表示通过，否则给出可读原因。
     */
    fun validate(kind: String, roleCounts: Map<String, Int>): String? {
        val rule = ruleOf(kind) ?: return "未登记的关联类型：$kind"
        roleCounts.forEach { (role, n) ->
            val max = rule.maxByRole[role]
                ?: return "关联类型 $kind 不允许角色 $role"
            if (n > max) return "关联类型 $kind 的角色 $role 超过基数上限 $max"
        }
        return null
    }
}
