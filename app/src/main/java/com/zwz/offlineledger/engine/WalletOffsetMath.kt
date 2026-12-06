package com.zwz.offlineledger.engine

/**
 * 第 158 批：权益钱包优先抵扣的**纯 JVM 拆分真相**。
 *
 * 立减金充足时 100% 优先使用，只有最后一笔余额不够时才混合：
 * walletUsed = min(权益账户当前余额, 原价)，权益账户 MUST NOT 透支。
 * 两条金额之和恒等于原价（统计支出 = 原价，不是实付）。
 */
object WalletOffsetMath {

    data class Split(
        val walletCents: Long,
        val actualCents: Long,
        /** true = 需拆两条 EXPENSE 并共享 paymentGroupId。 */
        val needsTwoRecords: Boolean
    )

    /** @return null 表示非法（原价非正 / 权益余额不可用），账本 MUST 不变。 */
    fun split(walletBalanceCents: Long, originalCents: Long): Split? {
        if (originalCents <= 0L) return null
        val wallet = minOf(walletBalanceCents.coerceAtLeast(0L), originalCents)
        if (wallet <= 0L) return null
        val actual = originalCents - wallet
        return Split(wallet, actual, actual > 0L)
    }
}
