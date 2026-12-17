package com.zwz.offlineledger.core.billing

import com.zwz.offlineledger.core.installment.InstallmentPlan
import kotlin.math.abs

/**
 * 第 172 批：账单周期金额构成分解 + 银行应还额差额归因（纯 JVM）。
 *
 * 解决的场景：信用卡按账单周期查看的金额与银行「本期应还金额」对不上，
 * 逐笔比对却不缺流水。银行的数是账户结算量（含上期结转 / 还款 / 费用），
 * App 的 ¥X 是 `Σ amountCents + 分期摊入` 的本期消费合计，二者本来恒不必相等。
 * 本文件只把压扁的数字摊成可核对的分解行，并给只读候选成因，
 * MUST NOT 改金额口径、MUST NOT 写流水、MUST NOT 改余额、MUST NOT 动统计 SQL。
 *
 * 纯 JVM 边界：输入用自带值类 [BillingBreakdownRecord]，由 ui 层把
 * `RecordEntity` 映射进来；本文件不引用 Android / Room / JSON 库，
 * 与 `BillingCycle` / `BillingTimelineCodec` / `SettlementNet` 同构。
 */

/** 分解器输入：`recordsForBillingCycle` 粗筛结果的最小投影，恒正 Long 分。 */
data class BillingBreakdownRecord(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val localDate: Int,
    val timestamp: Long,
    val excludeFromStats: Boolean = false,
    val currencyCode: String = "CNY",
    val discountCents: Long? = null
)

/**
 * 一行分解。`amountCents` 对计入行是金额、对诊断行是「该行涉及金额」；
 * [countsInTotal] = false 的行只展示可核对，MUST NOT 进入 ¥X。
 */
data class BillingBreakdownLine(
    val key: String,
    val label: String,
    val amountCents: Long,
    val ids: List<Long>,
    val countsInTotal: Boolean
)

/** 恒等式由 [BillingAmountBreakdown.build] 唯一组装出口守住。 */
data class BillingBreakdown(
    val expenseCents: Long,
    val incomeCents: Long,
    val settlementCents: Long,
    val otherCents: Long,
    val installmentCents: Long,
    val transferCents: Long,
    val excludedIds: List<Long>,
    val shiftedIds: List<Long>,
    val statExcludedCount: Int,
    val currencyCounts: Map<String, Int>,
    val discountSumCents: Long,
    val lines: List<BillingBreakdownLine>,
    /** 第 173 批：按 id 补币种（RecordRow 投影不带此列），纯数据字段、不改任何金额语义。 */
    val currencyByRecordId: Map<Long, String> = emptyMap()
) {
    /** 必须恒等于 `BillingHistoryRow.amountCents`，单测与 UI 都拿它校验。 */
    val totalCents: Long
        get() = lines.filter { it.countsInTotal }.sumOf { it.amountCents }

    /**
     * 第 174 批：本期消费净额（含分期摊入），简化口径只读派生，
     * 不含上期应还 / 已还 / 利息年费手续费，MUST NOT 与银行「本期应还金额」混同。
     * = 支出实付 − (收入 + 退款) + 分期摊入
     * ≡ totalCents − 2×(收入+退款) − 其它
     * 展示用第三个只读量，MUST NOT 进统计 / 余额 / 备份 / CSV / 导出结构。
     */
    val netConsumptionCents: Long
        get() = expenseCents - incomeCents - settlementCents + installmentCents

    /** 与 `BillingHistoryRow.detailIds` 同集合（分期行无 id）。 */
    val detailIds: List<Long>
        get() = lines.filter { it.countsInTotal && it.key != BillingAmountBreakdown.KEY_INSTALLMENT }
            .flatMap { it.ids }

    fun line(key: String): BillingBreakdownLine? = lines.firstOrNull { it.key == key }
}

object BillingAmountBreakdown {
    const val KEY_EXPENSE = "expense"
    const val KEY_INCOME = "income"
    const val KEY_SETTLEMENT = "settlement"
    const val KEY_OTHER = "other"
    const val KEY_INSTALLMENT = "installment"
    const val KEY_EXCLUDED = "excluded"
    const val KEY_TRANSFER = "transfer"
    const val KEY_SHIFTED = "shifted"

    /**
     * 唯一组装出口：复用 `BillingCycle` 的剔除 / 摊入 / `period.contains` 精筛，
     * MUST NOT 另写区间判定、MUST NOT 全表加载、MUST NOT 按 yearMonth 重算。
     */
    fun build(
        coarse: List<BillingBreakdownRecord>,
        period: BillingPeriod,
        plans: List<InstallmentPlan>,
        accountId: Long
    ): BillingBreakdown {
        val excluded = BillingCycle.excludedRecordIds(plans, accountId)
        val inPeriod = { r: BillingBreakdownRecord -> period.contains(r.localDate, r.timestamp) }
        val records = coarse.filter {
            it.type != "TRANSFER" && it.id !in excluded && inPeriod(it)
        }
        val shifted = coarse.filter {
            it.type != "TRANSFER" && it.id !in excluded &&
                period.isShiftedToNext(it.localDate, it.timestamp)
        }
        val transfers = coarse.filter { it.type == "TRANSFER" && inPeriod(it) }
        val excludedRows = coarse.filter { it.id in excluded && inPeriod(it) }
        val installment = BillingCycle.installmentCentsInRange(
            plans, accountId, period.fromLocalDate, period.toLocalDate
        )
        val expense = records.filter { it.type == "EXPENSE" }
        val income = records.filter { it.type == "INCOME" }
        val settlement = records.filter { it.type == "SETTLEMENT" }
        val other = records.filter {
            it.type != "EXPENSE" && it.type != "INCOME" && it.type != "SETTLEMENT"
        }
        val settledExcluded = plans.any { p ->
            p.settled && p.accountId == accountId && p.recordId in excluded
        }
        val lines = listOf(
            BillingBreakdownLine(KEY_EXPENSE, "支出实付",
                expense.sumOf { it.amountCents }, expense.map { it.id }, true),
            BillingBreakdownLine(KEY_INCOME, "收入（返红包等）",
                income.sumOf { it.amountCents }, income.map { it.id }, true),
            BillingBreakdownLine(KEY_SETTLEMENT, "退款 SETTLEMENT",
                settlement.sumOf { it.amountCents }, settlement.map { it.id }, true),
            BillingBreakdownLine(KEY_OTHER, "其它非转账类型",
                other.sumOf { it.amountCents }, other.map { it.id }, true),
            BillingBreakdownLine(KEY_INSTALLMENT, "分期摊入",
                installment, emptyList(), true),
            BillingBreakdownLine(KEY_EXCLUDED,
                if (settledExcluded) "被剔除的分期全额（已结清，不摊入）"
                else "被剔除的分期全额",
                excludedRows.sumOf { it.amountCents }, excludedRows.map { it.id }, false),
            BillingBreakdownLine(KEY_TRANSFER, "被排除的还款转账（仅诊断）",
                transfers.sumOf { it.amountCents }, transfers.map { it.id }, false),
            BillingBreakdownLine(KEY_SHIFTED, "日切临界笔（已计入下期）",
                shifted.sumOf { it.amountCents }, shifted.map { it.id }, false)
        )
        return BillingBreakdown(
            expenseCents = expense.sumOf { it.amountCents },
            incomeCents = income.sumOf { it.amountCents },
            settlementCents = settlement.sumOf { it.amountCents },
            otherCents = other.sumOf { it.amountCents },
            installmentCents = installment,
            transferCents = transfers.sumOf { it.amountCents },
            excludedIds = excludedRows.map { it.id },
            shiftedIds = shifted.map { it.id },
            statExcludedCount = records.count { it.excludeFromStats },
            currencyCounts = records.groupingBy { it.currencyCode }.eachCount(),
            discountSumCents = records.sumOf { it.discountCents ?: 0L },
            lines = lines,
            currencyByRecordId = coarse.associate { it.id to it.currencyCode }
        )
    }
}

/** 一条只读候选成因：措辞 MUST 用「可能」，MUST NOT 自动改账。 */
data class GapCandidate(
    val reason: String,
    val lineKey: String?,
    val magnitudeCents: Long,
    val matched: Boolean
)

object BillingGapAttributor {
    /** 形态匹配容差：1 元，避免分位尾差把候选全吞掉。 */
    private const val TOLERANCE_CENTS = 100L

    private fun near(a: Long, b: Long): Boolean = abs(a - b) <= TOLERANCE_CENTS

    /**
     * Δ = 银行本期应还额 − App 账单周期金额。只做算术与形态匹配，
     * MUST NOT 声称两者应相等、MUST NOT 触发任何写路径。
     */
    fun attribute(
        b: BillingBreakdown,
        appCents: Long,
        bankDueCents: Long?
    ): List<GapCandidate> {
        if (bankDueCents == null) return emptyList()
        val delta = bankDueCents - appCents
        val absDelta = abs(delta)
        val out = mutableListOf<GapCandidate>()
        fun add(reason: String, key: String?, magnitude: Long, matched: Boolean) {
            out += GapCandidate("可能：" + reason, key, magnitude, matched)
        }
        val refundDouble = 2L * (b.incomeCents + b.settlementCents)
        if (refundDouble > 0 && (near(absDelta, refundDouble) || near(delta, -refundDouble))) {
            add("退款方向：App 正加、银行冲减，差额约为退款合计的 2 倍",
                BillingAmountBreakdown.KEY_SETTLEMENT, refundDouble, true)
        }
        if (b.installmentCents > 0 && near(absDelta, b.installmentCents)) {
            add("分期摊入口径或已结清剔除，差额约为当期分期金额",
                BillingAmountBreakdown.KEY_INSTALLMENT, b.installmentCents, true)
        }
        if (b.discountSumCents > 0 && near(absDelta, b.discountSumCents)) {
            add("实付 vs 原价：App 用 amountCents 实付列，不含优惠",
                BillingAmountBreakdown.KEY_EXPENSE, b.discountSumCents, true)
        }
        val shiftedCents = b.line(BillingAmountBreakdown.KEY_SHIFTED)?.amountCents ?: 0L
        if (shiftedCents > 0 && near(absDelta, shiftedCents)) {
            add("日切归期：账单日日切时刻后的临界笔落在下一期",
                BillingAmountBreakdown.KEY_SHIFTED, shiftedCents, true)
        }
        if (b.transferCents > 0 && near(absDelta, b.transferCents)) {
            add("还款与上期结转：银行结算量含还款，App 排除 TRANSFER",
                BillingAmountBreakdown.KEY_TRANSFER, b.transferCents, true)
        }
        if (b.currencyCounts.size > 1) {
            add("存在多币种标签混算（币种仅标签、不参与金额运算）", null, 0L, false)
        }
        // 兜底恒给：两个量本来恒不必相等，银行侧费用与上期应还结转 App 没有对应流水。
        add("银行侧利息 / 年费 / 手续费 / 上期应还结转，或规则时间线段填错",
            null, absDelta, false)
        return out.sortedByDescending { it.matched }
    }
}
