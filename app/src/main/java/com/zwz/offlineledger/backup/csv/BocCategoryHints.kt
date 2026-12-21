package com.zwz.offlineledger.backup.csv

/**
 * 第 185 批：中行流水「交易名称 / 附言」→ 分类建议的纯 JVM 常量表。
 *
 * 只产出「一级 > 二级」的显示名建议，是否真的落库由预览层与本机分类表比对：
 * 分类体系是使用者可改的，命中目标被删 / 改名 / 归档 MUST 回退默认根并提示，
 * MUST NOT 整批拒绝。不引 Room / Context / 批量规则引擎。
 */
data class BocCategoryHint(
    val root: String,
    val child: String?,
    /** 命中来源，仅用于预览汇总计数。 */
    val source: String
)

object BocCategoryHints {

    /** 与 §10 配对候选、第 178 批「同日同额同渠道一进一出」判重场景相邻，明确排除。 */
    val EXCLUDED_WORDS = listOf("退款", "退货", "冲正", "返款")

    private data class Rule(val keywords: List<String>, val root: String, val child: String?)

    /**
     * 表内顺序即优先级：同类型多命中取首条。
     * 「利息」是「理财收益 > 利息」二级，「工资 / 奖金 / 兼职」是一级，
     * 所以精确到二级 = 需要时能落 child，不是每行都塞子分类。
     */
    private val RULES = listOf(
        Rule(listOf("结息", "利息"), "理财收益", "利息"),
        Rule(listOf("工资", "薪资", "代发薪资", "代发工资"), "工资", null),
        Rule(listOf("报销"), "其他收入", "报销回款"),
        Rule(listOf("奖金", "绩效"), "奖金", null),
        Rule(listOf("兼职", "劳务"), "兼职", null)
    )

    private const val FROM_NAME = "交易名称"
    private const val FROM_MEMO = "附言"

    /**
     * 交易名称优先、附言兜底；命中排除词 MUST 返回 null（留默认根由使用者后续处理）。
     * 同类型多命中取 RULES 首条，MUST NOT 让后面的规则覆盖前面的。
     */
    fun hint(tradeName: String, memo: String): BocCategoryHint? {
        if (EXCLUDED_WORDS.any { tradeName.contains(it) || memo.contains(it) }) return null
        return match(tradeName, FROM_NAME) ?: match(memo, FROM_MEMO)
    }

    private fun match(text: String, source: String): BocCategoryHint? {
        if (text.isBlank()) return null
        for (rule in RULES) {
            if (rule.keywords.any { text.contains(it, ignoreCase = true) }) {
                return BocCategoryHint(rule.root, rule.child, source)
            }
        }
        return null
    }
}
