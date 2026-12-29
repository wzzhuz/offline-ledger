package com.zwz.offlineledger.core.record

/**
 * 第 206 批：把一条已导入的 INCOME 行**原地认领**为某笔 EXPENSE 的退款。
 *
 * 纯 JVM 校验，与 recordSettlement 的三条口径同构（原支出为 EXPENSE、
 * 累计 + 本次 <= 原支出、到账账户与原支出同币种），另加「防重复认领」。
 * MUST NOT 参与金额运算：本金 / 余额 / 统计真相源由原表与既有 SQL 负责。
 *
 * 认领后 type 变 SETTLEMENT：StatRules 只认 EXPENSE / INCOME，
 * 3+3 条 SETTLEMENT 聚合按发生期冲减支出；aggregateAccountDeltas 不按
 * type 分支，INCOME 与 SETTLEMENT 的余额贡献完全同构。
 */
data class RefundClaimInput(
    val incomeType: String,
    val incomeAmountCents: Long,
    val incomeCurrency: String,
    val incomeToAccountId: Long?,
    val targetAccountCurrency: String?,
    val originalType: String,
    val originalAmountCents: Long,
    val originalCurrency: String,
    val alreadySettledCents: Long,
    val alreadyClaimed: Boolean
)

object RefundClaimRules {
    fun validate(i: RefundClaimInput): String? = when {
        i.incomeType != "INCOME" -> "只有收入行能认领为退款"
        i.originalType != "EXPENSE" -> "关联记录必须是支出"
        i.alreadyClaimed -> "该记录已认领为退款"
        i.incomeAmountCents <= 0L -> "金额必须大于 0"
        i.incomeToAccountId == null -> "收入行缺少到账账户"
        i.targetAccountCurrency == null -> "到账账户不存在"
        i.targetAccountCurrency != i.originalCurrency -> "到账账户币种与原支出不一致"
        i.incomeCurrency != i.originalCurrency -> "收入行币种与原支出不一致"
        i.alreadySettledCents + i.incomeAmountCents > i.originalAmountCents ->
            "累计退款超过原支出金额"
        else -> null
    }
}
