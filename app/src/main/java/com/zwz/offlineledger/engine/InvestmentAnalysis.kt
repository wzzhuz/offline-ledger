package com.zwz.offlineledger.engine

/**
 * 第 199 批：投资分析层纯 JVM 单一出口（只读派生、零写库）。
 * 与 Room Entity 分离的数据类，便于单测；DAO 行由 UI 层映射进来。
 */
data class KnotPointRow(
    val id: Long, val accountId: Long, val knotAt: Long,
    val remainingCents: Long, val note: String = "", val createdAt: Long = 0L
)

data class SecurityRow(
    val id: Long, val accountId: Long, val name: String,
    val buyAt: Long, val sellAt: Long?, val buyAmountCents: Long,
    val clearAmountCents: Long?, val feeCents: Long = 0L,
    val markValueCents: Long?, val markAt: Long?,
    val note: String = "", val createdAt: Long = 0L
) {
    val closed: Boolean get() = sellAt != null && clearAmountCents != null
}

data class AnalysisConfig(
    /** 默认 100.00 元。 */
    val fixedThresholdCents: Long = 10000L,
    /** 默认 1%。 */
    val relativeThreshold: Double = 0.01
)

data class KnotDelta(
    val deltaRemainingCents: Long,
    val deltaGainCents: Long,
    val intervalNetInCents: Long,
    /** 本区间年化，分母固定 netIn(T1)；null = 不适用。 */
    val intervalAnnualRate: Double?,
    val denominatorLabel: String = "分母：上一个打结点净投入"
)

data class KnotAnalysis(
    val knot: KnotPointRow,
    val netInCents: Long,
    val gainCents: Long,
    val triple: AnnualizedTriple,
    val vsPrevious: KnotDelta?
)

data class CrossCheck(
    val stockGainTotalCents: Long,
    val knotGainCents: Long,
    val gainLineDiffCents: Long,
    val markValueTotalCents: Long,
    val impliedCashCents: Long,
    val balanceLineDiffCents: Long,
    val thresholdCents: Long,
    val exceeded: Boolean,
    /** 固定 7 项归因清单（只读诊断，不落库、不回写）。 */
    val reasons: List<String>
)

object InvestmentAnalysisEngine {
    const val MIN_BASIS_CENTS = 100L

    /** 清仓已实现收益；未清仓一律 0（浮动收益另算）。 */
    fun realizedGain(s: SecurityRow): Long =
        if (s.closed) s.clearAmountCents!! - s.buyAmountCents - s.feeCents else 0L

    /** 未清仓浮动收益；无市值一律 0，不猜值。 */
    fun floatingGain(s: SecurityRow): Long =
        if (!s.closed && s.markValueCents != null)
            s.markValueCents - s.buyAmountCents - s.feeCents
        else 0L

    fun stockGainTotal(rows: List<SecurityRow>): Long =
        rows.sumOf { realizedGain(it) + floatingGain(it) }

    fun markValueTotal(rows: List<SecurityRow>): Long =
        rows.filterNot { it.closed }.sumOf { it.markValueCents ?: 0L }

    /** 打结点假设全部取回的收益，可正可负，只派生。 */
    fun knotGain(netInCents: Long, remainingCents: Long): Long = remainingCents - netInCents

    /** 隐含现金反推，作诊断项，不强制手填。 */
    fun impliedCash(remainingCents: Long, rows: List<SecurityRow>): Long =
        remainingCents - markValueTotal(rows)

    /** 双条件阈值基准：max(|netIn|, 100 分)。 */
    fun thresholdBasis(netInCents: Long): Long =
        maxOf(kotlin.math.abs(netInCents), MIN_BASIS_CENTS)

    fun threshold(netInCents: Long, cfg: AnalysisConfig): Long =
        maxOf(cfg.fixedThresholdCents, (thresholdBasis(netInCents) * cfg.relativeThreshold).toLong())

    fun exceeds(diffCents: Long, netInCents: Long, cfg: AnalysisConfig): Boolean =
        kotlin.math.abs(diffCents) > threshold(netInCents, cfg)

    /** 固定 7 项归因，带可复现数值；超阈值时只读展示，不触发任何写入。 */
    fun attribution(
        knot: KnotPointRow, rows: List<SecurityRow>, impliedCashCents: Long,
        gainDiff: Long, netInCents: Long
    ): List<String> {
        val missingMark = rows.count { !it.closed && it.markValueCents == null }
        val markMismatch = rows.count {
            !it.closed && it.markAt != null && kotlin.math.abs(it.markAt!! - knot.knotAt) > 24L * 3600 * 1000
        }
        return listOf(
            "手续费口径：清仓 / 未清仓收益均已扣 feeCents（${rows.sumOf { it.feeCents }} 分）",
            "未登记股票：当前分析表 ${rows.size} 行，损益线差额 $gainDiff 分",
            "未填市值或估值日不一致：$missingMark 行未填市值，$markMismatch 行估值日与打结点相差超过 1 天",
            "账户内现金（隐含）：$impliedCashCents 分；净投入 $netInCents 分",
            "分红利息未登记：分析表当前不设分红 / 利息字段",
            "打结点时刻 ≠ 估值时刻：knotAt = ${knot.knotAt}",
            "部分取回 / 部分清仓未记录：仅按 closed 与 markValueCents 两态派生"
        )
    }

    /** 双线对账：损益线 + 余额线；结果纯会话派生、不建第三张表。 */
    fun crossCheck(
        knot: KnotPointRow, netInCents: Long, rows: List<SecurityRow>,
        cfg: AnalysisConfig = AnalysisConfig()
    ): CrossCheck {
        val knotGain = knotGain(netInCents, knot.remainingCents)
        val stockGain = stockGainTotal(rows)
        val gainDiff = stockGain - knotGain
        val marks = markValueTotal(rows)
        val cash = impliedCash(knot.remainingCents, rows)
        // 余额线：Σ市值 + 隐含现金 与 remaining 恒等（隐含现金是反推量），
        // 真正的差额落在「隐含现金是否与净投入量级相称」这一诊断上。
        val balanceDiff = (marks + cash) - knot.remainingCents
        val th = threshold(netInCents, cfg)
        // 隐含现金是反推量（cash = remaining − Σ市值），无未清仓股票时等于 remaining，
        // MUST NOT 因盈利留存现金而误报；只有负值（市值超过剩余金额）才是硬诊断信号。
        val exceeded = exceeds(gainDiff, netInCents, cfg) || cash < 0L
        return CrossCheck(
            stockGainTotalCents = stockGain,
            knotGainCents = knotGain,
            gainLineDiffCents = gainDiff,
            markValueTotalCents = marks,
            impliedCashCents = cash,
            balanceLineDiffCents = balanceDiff,
            thresholdCents = th,
            exceeded = exceeded,
            reasons = if (exceeded) attribution(knot, rows, cash, gainDiff, netInCents)
                else emptyList()
        )
    }

    /** 单只股票 / 单个打结点的三口径并列。 */
    fun tripleFor(gainCents: Long, investedCents: Long, fromAt: Long, toAt: Long,
                  flows: List<Pair<Long, Long>> = emptyList()): AnnualizedTriple {
        val days = InvestmentAnnualized.holdDays(fromAt, toAt)
        val simple = InvestmentAnnualized.simpleRate(gainCents, investedCents, days)
        val cagr = if (flows.size <= 2)
            InvestmentAnnualized.cagr(investedCents, investedCents + gainCents, days) else null
        val x = InvestmentAnnualized.xirr(flows)
        return AnnualizedTriple(simple, cagr, x, x == null && flows.size >= 2)
    }

    /**
     * 打结点时间线 + 与上一个打结点对比。
     * netInOf / flowsOf 由调用方（只读 DAO）注入，纯 JVM 不碰 Room。
     */
    fun knotTimeline(
        knots: List<KnotPointRow>,
        netInOf: (KnotPointRow) -> Long,
        flowsOf: (KnotPointRow) -> List<Pair<Long, Long>>
    ): List<KnotAnalysis> {
        var prev: KnotPointRow? = null
        var prevNetIn = 0L
        return knots.map { k ->
            val netIn = netInOf(k)
            val gain = knotGain(netIn, k.remainingCents)
            val first = flowsOf(k).firstOrNull()?.first ?: k.knotAt
            val triple = tripleFor(gain, netIn, first, k.knotAt, flowsOf(k) + listOf(k.knotAt to k.remainingCents))
            val delta = prev?.let { p ->
                val dGain = gain - knotGain(prevNetIn, p.remainingCents)
                KnotDelta(
                    deltaRemainingCents = k.remainingCents - p.remainingCents,
                    deltaGainCents = dGain,
                    intervalNetInCents = netIn - prevNetIn,
                    intervalAnnualRate = InvestmentAnnualized.simpleRate(
                        dGain, prevNetIn, InvestmentAnnualized.holdDays(p.knotAt, k.knotAt)
                    )
                )
            }
            prev = k; prevNetIn = netIn
            KnotAnalysis(k, netIn, gain, triple, delta)
        }
    }
}
