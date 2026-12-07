package com.zwz.offlineledger.engine

/**
 * 第 163 批：返红包 / 赠送写路径的纯 JVM 护栏 + 统计恒等式。
 *
 * 与 WalletOffsetMath / ShareSlicePolicy 同构：Repository 只调用本对象做校验，
 * 逻辑可在纯 JVM 单测覆盖，MUST NOT 依赖 Android / Room。
 * 红包是新增购买力，故没有任何「累计 <= 原金额」上界，也没有净额抵扣。
 */
object GiftRebateRules {

    /** @return null 表示合法；否则返回可直接展示的中文原因。 */
    fun validate(
        giftCents: Long,
        originalType: String,
        originalCurrencyCode: String,
        targetCurrencyCode: String,
        targetArchived: Boolean
    ): String? {
        if (giftCents <= 0L) return "红包金额必须大于 0"
        if (originalType != "EXPENSE") return "原流水必须是支出"
        if (targetArchived) return "到账账户已归档"
        if (originalCurrencyCode != targetCurrencyCode) return "到账账户与原支出币种不一致"
        return null
    }

    /**
     * 统计恒等式（与 SettlementNet.balance 在「无 SETTLEMENT」时等价）：
     * 结余 = 收入 − 毛支出。红包场景卡花完时
     * 1020 / 20 → −1000，等于银行实掏的 1000。
     */
    fun balance(incomeCents: Long, grossExpenseCents: Long): Long =
        incomeCents - grossExpenseCents
}
