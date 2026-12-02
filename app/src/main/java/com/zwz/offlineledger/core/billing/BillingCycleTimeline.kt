package com.zwz.offlineledger.core.billing

/**
 * 第 117 批：账单规则时间线（纯 JVM，不引用 Android / Room / JSON 库）。
 *
 * 解决的场景：银行从某个账单月起调整了出账日 / 还款日。v0.2.95 及以前
 * `BillingCycle.history()` 把**当前一份 config 回推 24 期**——只要改过一次
 * （哪怕只是修正填错），全部历史期的区间与还款日都会跟着变，逐期对账系统性错位。
 *
 * 建模口径（1A / 2A / 3A）：
 *  - `accounts` 现有 6 列仍是**当前段**的唯一真相源，编辑账户表单零改动；
 *    本文件只存「历史段 + 当前段的生效月 + 逐期区间覆盖」，序列化成 1 列 JSON-free 文本。
 *  - `segments[i].effectiveFromYm` = 该段规则开始生效的**账单月 YYYYMM**
 *    （不是银行通知里的具体日期；通知日期落在哪个账单月由使用者判断后填）。
 *  - `currentFromYm` = 当前 6 列规则的生效账单月；`ym >= currentFromYm` 用当前规则。
 *  - 变更 MUST 显式添加，MUST NOT 在保存时自动封存：否则「我之前填错了」会被
 *    误当成银行调整，污染历史。
 *  - `overrides` 只兜底银行那种「过渡期拉长 / 缩短 / 合并一期」的特例，
 *    直接改该期起止日期，**MUST NOT 改金额**；金额仍来自流水。
 *
 * 刻意用控制字符分隔而非 org.json / kotlinx.serialization：与 VirtualBookCodec /
 * InstallmentCodec 同款，纯 JVM 单测可直接跑、零新增依赖。
 */
data class BillingSegment(
    /** 该段规则开始生效的账单月 YYYYMM。 */
    val effectiveFromYm: Int,
    val config: BillingCycleConfig
)

data class BillingPeriodOverride(
    val yearMonth: Int,
    val fromLocalDate: Int,
    val toLocalDate: Int
)

data class BillingTimeline(
    /** null = 无时间线（等价于 v0.2.95：全部 24 期用当前 6 列规则）。 */
    val currentFromYm: Int? = null,
    /** 历史段，按 effectiveFromYm 升序；不含当前段。 */
    val segments: List<BillingSegment> = emptyList(),
    val overrides: List<BillingPeriodOverride> = emptyList()
) {
    val isEmpty: Boolean
        get() = currentFromYm == null && segments.isEmpty() && overrides.isEmpty()
}

object BillingTimelineCodec {

    private const val SEP = '\u0001'
    private const val LINE = '\u0002'

    /** 行前缀：C=当前段生效月 / S=历史段 / O=逐期区间覆盖。 */
    private const val CURRENT = "C"
    private const val SEGMENT = "S"
    private const val OVERRIDE = "O"

    fun decode(raw: String?): BillingTimeline {
        if (raw.isNullOrBlank()) return BillingTimeline()
        var currentFromYm: Int? = null
        val segments = mutableListOf<BillingSegment>()
        val overrides = mutableListOf<BillingPeriodOverride>()
        for (line in raw.split(LINE)) {
            if (line.isBlank()) continue
            val p = line.split(SEP)
            when (p.getOrNull(0)) {
                CURRENT -> currentFromYm = p.getOrNull(1)?.trim()?.toIntOrNull()
                    ?.takeIf { isYearMonth(it) }
                SEGMENT -> {
                    val ym = p.getOrNull(1)?.trim()?.toIntOrNull() ?: continue
                    val cfg = decodeConfig(p.drop(2)) ?: continue
                    segments += BillingSegment(ym, cfg)
                }
                OVERRIDE -> {
                    val ym = p.getOrNull(1)?.trim()?.toIntOrNull() ?: continue
                    val from = p.getOrNull(2)?.trim()?.toIntOrNull() ?: continue
                    val to = p.getOrNull(3)?.trim()?.toIntOrNull() ?: continue
                    if (!isYearMonth(ym) || !isLocalDate(from) || !isLocalDate(to) ||
                        from > to
                    ) continue
                    overrides += BillingPeriodOverride(ym, from, to)
                }
            }
        }
        return normalize(BillingTimeline(currentFromYm, segments, overrides))
    }

    private fun decodeConfig(p: List<String>): BillingCycleConfig? {
        val day = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val mode = runCatching {
            RepaymentMode.valueOf(p.getOrNull(1)?.trim().orEmpty())
        }.getOrDefault(RepaymentMode.AFTER_BILLING)
        val value = p.getOrNull(2)?.trim()?.toIntOrNull() ?: 8
        val included = p.getOrNull(3)?.trim() != "0"
        val cutoff = p.getOrNull(4)?.trim()?.toIntOrNull()
        return BillingCycleConfig(
            billingDay = day,
            repaymentMode = mode,
            repaymentValue = value,
            billingDayIncluded = included,
            enabled = true,
            cutoffHour = cutoff
        ).takeIf { it.isValid() }
    }

    fun encode(t: BillingTimeline): String {
        val n = normalize(t)
        val lines = mutableListOf<String>()
        n.currentFromYm?.let { lines += listOf(CURRENT, it.toString()).joinToString(SEP.toString()) }
        n.segments.forEach { s ->
            lines += (listOf(
                SEGMENT, s.effectiveFromYm.toString(),
                s.config.billingDay.toString(), s.config.repaymentMode.name,
                s.config.repaymentValue.toString(),
                if (s.config.billingDayIncluded) "1" else "0",
                s.config.cutoffHour?.toString().orEmpty()
            )).joinToString(SEP.toString())
        }
        n.overrides.forEach { o ->
            lines += listOf(
                OVERRIDE, o.yearMonth.toString(),
                o.fromLocalDate.toString(), o.toLocalDate.toString()
            ).joinToString(SEP.toString())
        }
        return lines.joinToString(LINE.toString())
    }

    /**
     * 唯一规范化出口：段按生效月升序、同月去重留最后、覆盖按账单月去重、
     * 非法 YYYYMM / YYYYMMDD / 非法 config 一律剔除，不让一条坏记录毁掉整条时间线。
     */
    fun normalize(t: BillingTimeline): BillingTimeline {
        val segs = t.segments
            .filter { isYearMonth(it.effectiveFromYm) && it.config.isValid() }
            .associateBy { it.effectiveFromYm }
            .values
            .sortedBy { it.effectiveFromYm }
        val ovs = t.overrides
            .filter {
                isYearMonth(it.yearMonth) && isLocalDate(it.fromLocalDate) &&
                    isLocalDate(it.toLocalDate) && it.fromLocalDate <= it.toLocalDate
            }
            .associateBy { it.yearMonth }
            .values
            .sortedBy { it.yearMonth }
        val cur = t.currentFromYm?.takeIf { isYearMonth(it) }
        return BillingTimeline(cur, segs, ovs)
    }

    /**
     * 年份下界 MUST 为 1900：项目既有口径用 `190001` 作「初始规则一直有效」的
     * 哨兵生效月（InstallmentPlan 190001..999912、明细筛选 19000101、
     * RecordEditorViewModel 同款）。首轮 CI 曾写成 1970..2200，导致
     * normalize() 把初始段整条剔除，两个编解码/规范化单测失败。
     * 999999 这类脏值仍被拒：月份 %100=99 不在 1..12。
     */
    fun isYearMonth(v: Int): Boolean = v / 100 in 1900..2200 && v % 100 in 1..12

    fun isLocalDate(v: Int): Boolean {
        val y = v / 10000
        val m = v / 100 % 100
        val d = v % 100
        if (y !in 1900..2200 || m !in 1..12 || d !in 1..31) return false
        return runCatching { java.time.LocalDate.of(y, m, d) }.isSuccess
    }

    fun newId(): String = "bt-" + System.currentTimeMillis().toString(36) +
        "-" + (1000..9999).random()
}
