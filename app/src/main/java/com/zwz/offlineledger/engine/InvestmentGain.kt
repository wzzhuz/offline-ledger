package com.zwz.offlineledger.engine

import com.zwz.offlineledger.data.model.LedgerRecord
import com.zwz.offlineledger.data.model.RecordType

/**
 * 第 186 批：投资损益在展示层的单一真相（纯 JVM）。
 *
 * 只派生不落库：gain = amountCents - principalCents，可正可负；
 * 沿用 SettlementNet.netPoint / CostNet.netIncome 允许负值的先例，
 * MUST NOT 为 gain 新增金额列（金额恒正铁律），MUST NOT 新增第二套收支统计 SQL。
 */
object InvestmentGain {

    /** 单条 INVESTMENT 流水的已实现损益；非 INVESTMENT / 排除统计一律 0。 */
    fun of(r: LedgerRecord): Long = when {
        r.type != RecordType.INVESTMENT -> 0L
        r.excludeFromStats -> 0L
        else -> r.amountCents - (r.principalCents ?: r.amountCents)
    }

    fun of(amountCents: Long, principalCents: Long?, type: RecordType, excluded: Boolean): Long =
        if (type != RecordType.INVESTMENT || excluded) 0L
        else amountCents - (principalCents ?: amountCents)

    /** 一组流水的净已实现损益。 */
    fun total(records: List<LedgerRecord>): Long = records.sumOf { of(it) }

    /** 含投资损益视图的收入展示值：gain > 0 并入收入。 */
    fun incomeDisplay(totalIncomeCents: Long, gainCents: Long): Long =
        totalIncomeCents + gainCents.coerceAtLeast(0L)

    /** 含投资损益视图的支出展示值：gain < 0 按绝对值并入支出。 */
    fun expenseDisplay(totalExpenseCents: Long, gainCents: Long): Long =
        totalExpenseCents + (-gainCents).coerceAtLeast(0L)
}
