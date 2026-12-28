package com.zwz.offlineledger.core.record

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 第 198 批：组卡内一条取回行的只读投影；第 201 批带业务日做可读按钮文案。 */
data class InvestmentLotExitRow(
    val recordId: Long,
    val localDate: Int,
    val amountCents: Long,
    /** true = 成本池判定的最终结算行（principal != amount）。 */
    val isSettlement: Boolean
)

/** 第 201 批：组卡内对应买入行的只读投影（关联了哪笔买入一眼可见）。 */
data class InvestmentLotBuyRow(
    val recordId: Long,
    val localDate: Int,
    val amountCents: Long
)

/** 第 198 批：INVESTMENT_LOT 组汇总卡（只读派生，不落库、不写余额）。 */
data class InvestmentLotSummary(
    val groupId: Long,
    val status: String,
    val investedCents: Long,
    val returnedCents: Long,
    val gainCents: Long,
    val holdDays: Int,
    /** 简化年化（首笔买入至末笔取回）；本金为 0 或天数为 0 时 null。 */
    val annualRate: Double?,
    /** 第 201 批：组内买入行明细（不再只给累计投入聚合数）。 */
    val buys: List<InvestmentLotBuyRow> = emptyList(),
    val exits: List<InvestmentLotExitRow>
)

data class LotRecordRow(
    val id: Long,
    val localDate: Int,
    val amountCents: Long,
    val principalCents: Long?,
    val timestamp: Long = 0L
)

/**
 * 第 198 批：INVESTMENT_LOT 组汇总的纯 JVM 单一出口（可单测）。
 *
 * 成本法：组内 Σprincipal = Σ投入；已实现收益 = 累计到账 − 累计投入，
 * **不把收益分摊到中间取回行**。简化年化 = 收益 / 累计投入 × 365 / 持有天数，
 * 标注「首笔买入至末笔取回」，不引入加权资金占用的假设。
 */
object InvestmentLotMath {
    fun ld(x: Int) = LocalDate.of(x / 10000, (x / 100) % 100, x % 100)

    fun summarize(
        groupId: Long, status: String,
        buys: List<LotRecordRow>, exits: List<LotRecordRow>
    ): InvestmentLotSummary {
        val invested = buys.sumOf { it.amountCents }
        val returned = exits.sumOf { it.amountCents }
        val gain = returned - invested
        val all = buys + exits
        val holdDays = if (buys.isEmpty() || exits.isEmpty()) 0 else {
            val first = all.minByOrNull { it.localDate }?.localDate
            val last = all.maxByOrNull { it.localDate }?.localDate
            if (first == null || last == null) 0
            else ChronoUnit.DAYS.between(ld(first), ld(last)).toInt().coerceAtLeast(1)
        }
        val rate = if (invested > 0L && holdDays > 0) gain.toDouble() / invested * 365.0 / holdDays
            else null
        return InvestmentLotSummary(
            groupId = groupId, status = status,
            investedCents = invested, returnedCents = returned, gainCents = gain,
            holdDays = holdDays, annualRate = rate,
            buys = buys.sortedWith(compareBy<LotRecordRow> { it.localDate }
                .thenBy { it.timestamp }.thenBy { it.id })
                .map { InvestmentLotBuyRow(it.id, it.localDate, it.amountCents) },
            exits = exits.sortedWith(compareBy<LotRecordRow> { it.localDate }
                .thenBy { it.timestamp }.thenBy { it.id })
                .map {
                    InvestmentLotExitRow(
                        it.id, it.localDate, it.amountCents,
                        it.principalCents != null && it.principalCents != it.amountCents
                    )
                }
        )
    }
}
