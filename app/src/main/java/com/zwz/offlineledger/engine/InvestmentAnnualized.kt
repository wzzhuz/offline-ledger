package com.zwz.offlineledger.engine

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.pow

/**
 * 第 199 批：投资分析层三口径年化（纯 JVM，一次输入同源派生、并列展示）。
 * 比率计算允许 Double，但 MUST NOT 参与任何金额运算 / 余额 / 统计 / 落库。
 * 简化口径与第 198 批 InvestmentLotMath.summarize 同名同公式同标注。
 */
object InvestmentAnnualized {

    /** 与组卡文案逐字一致，避免同屏两个数（第 148 批事故）。 */
    const val SIMPLE_LABEL = "简化年化（首笔买入至末笔取回）"
    const val CAGR_LABEL = "CAGR 复合年化"
    const val XIRR_LABEL = "XIRR 现金流年化"
    const val NOT_APPLICABLE = "不适用"
    private val ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 简化单利年化：收益 / 投入 × 365 / 持有天数。与 InvestmentLotMath.summarize 同公式。 */
    fun simpleRate(gainCents: Long, investedCents: Long, holdDays: Int): Double? =
        if (investedCents > 0L && holdDays > 0)
            gainCents.toDouble() / investedCents * 365.0 / holdDays
        else null

    /** CAGR：一次性投入、末端全部取回；多笔中途进出时由调用方标注「不适用」。 */
    fun cagr(initialCents: Long, finalCents: Long, holdDays: Int): Double? =
        if (initialCents > 0L && finalCents > 0L && holdDays > 0)
            (finalCents.toDouble() / initialCents).pow(365.0 / holdDays) - 1.0
        else null

    /** 现金流折现和：Σ cf / (1+r)^(天数/365)。 */
    private fun npv(rate: Double, flows: List<Pair<Long, Long>>): Double {
        if (flows.isEmpty()) return 0.0
        val t0 = flows.first().first
        val base = 1.0 + rate
        if (base <= 0.0) return Double.POSITIVE_INFINITY
        return flows.sumOf { (at, cf) ->
            val years = (at - t0).toDouble() / (365.0 * 24 * 3600 * 1000)
            cf.toDouble() / base.pow(years)
        }
    }

    /**
     * XIRR：二分 + 牛顿兜底，迭代上限固定。
     * 无解 / 多解 / 不收敛一律 null（调用方标「不适用」并降级前两种），不猜值、不抛异常。
     */
    fun xirr(flows: List<Pair<Long, Long>>): Double? {
        if (flows.size < 2) return null
        if (flows.none { it.second > 0 } || flows.none { it.second < 0 }) return null
        var lo = -0.9999
        var hi = 10.0
        var flo = npv(lo, flows)
        var fhi = npv(hi, flows)
        if (!flo.isFinite() || !fhi.isFinite() || flo * fhi > 0.0) return null
        var r = 0.0
        repeat(120) {
            r = (lo + hi) / 2.0
            val f = npv(r, flows)
            if (!f.isFinite()) return null
            if (abs(f) < 0.5) return r
            if (flo * f <= 0.0) { hi = r; fhi = f } else { lo = r; flo = f }
        }
        // 牛顿兜底；仍不收敛视为多解 / 不适用。
        repeat(30) {
            val f = npv(r, flows)
            if (!f.isFinite()) return null
            val h = 1e-6
            val d = (npv(r + h, flows) - npv(r - h, flows)) / (2 * h)
            if (d == 0.0 || !d.isFinite()) return null
            val next = r - f / d
            if (!next.isFinite() || next <= -1.0) return null
            r = next
            if (abs(f) < 0.5) return r
        }
        return null
    }

    /** 持有天数（业务日口径，Asia/Shanghai，至少 1 天；倒序返回 0）。 */
    fun holdDays(fromEpochMilli: Long, toEpochMilli: Long): Int {
        if (toEpochMilli <= fromEpochMilli) return 0
        val a = Instant.ofEpochMilli(fromEpochMilli).atZone(ZONE).toLocalDate()
        val b = Instant.ofEpochMilli(toEpochMilli).atZone(ZONE).toLocalDate()
        return java.time.temporal.ChronoUnit.DAYS.between(a, b).toInt().coerceAtLeast(1)
    }
}

/** 三口径并列结果；null = 该口径「不适用」。 */
data class AnnualizedTriple(
    val simple: Double?,
    val cagr: Double?,
    val xirr: Double?,
    /** XIRR 是否因无解 / 多解 / 不收敛降级。 */
    val xirrDegraded: Boolean = false
)
