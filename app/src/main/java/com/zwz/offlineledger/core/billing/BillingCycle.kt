package com.zwz.offlineledger.core.billing

import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.installment.InstallmentPlan
import com.zwz.offlineledger.core.time.LedgerClock
import java.time.LocalDate
import java.time.YearMonth

/**
 * 第 113 批：信用账户账单周期（纯 JVM，不引用 Android / Room）。
 *
 * 目标是对上银行 App 的「历史账单」：每月一个账单周期，按周期统计金额，
 * 而不是按自然月。全局统计 / 预算 / 趋势仍走自然月 `yearMonth`，本文件
 * 只服务**只读账单视图**，MUST NOT 写流水、MUST NOT 改余额、MUST NOT 动统计 SQL。
 *
 * 周期口径（与一羽截图逐字对齐）：
 *   出账日 D、「出账日算在本期」= true →
 *     本期 = 上月出账日 + 1 天 .. 本月出账日
 *     D=1、账单月 2026-12 → 11/02–12/01（截图「12 月 11/02-12/01」）
 *     D=5、账单月 2026-02 → 01/06–02/05（截图灰字示例）
 *   = false → 出账日当天归下期，本期 = 上月出账日 .. 本月出账日 − 1 天。
 *
 * 分期互锁：银行账单每期只出「每期应扣 200」，但我们按第 103 批一次性记全额
 * EXPENSE 1380。所以账单聚合 MUST 把有分期计划的那笔全额 EXPENSE 剔除，
 * 改由 `installmentCentsInRange` 按 `periodBillingDate` 把每期摊入对应周期。
 * 于是 |本期账单| = |余额 + 未到期| = |reconcileCents|，恒等式由单测守住。
 *
 * 第 116 批：账单日日切时刻。银行未公布几点日切，账单日 22/23 点后的交易
 * 实际会落到下一期，而旧实现只按 `localDate` 整天切 → 本期多一笔、下期少一笔。
 * `cutoffHour: Int?` 默认 null（零回归）；启用后用**半开时间区间**
 * `[上期账单日 h:00, 本期账单日 h:00)` 精筛，粗筛仍走 `Index(localDate,id)`。
 * 24 期加总不变，只是临界笔在相邻两期之间挪位。
 */
enum class RepaymentMode { FIXED_DAY, AFTER_BILLING }

data class BillingCycleConfig(
    /** 每月出账日 1~28（限制到 28，短月份 clamp 不产生歧义）。 */
    val billingDay: Int = 1,
    val repaymentMode: RepaymentMode = RepaymentMode.AFTER_BILLING,
    /** 固定日期模式：1~28；账单日后 N 天模式：1~30。 */
    val repaymentValue: Int = 8,
    /** 出账日当天算本期还是下期。 */
    val billingDayIncluded: Boolean = true,
    /** 即一羽的「对账模式」开关：打开后详情页显示本期账单、⋮ 进历史账单。 */
    val enabled: Boolean = false,
    /**
     * 第 116 批：账单日日切小时 0~23，null = 不启用（沿用整天口径）。
     * `billingDayIncluded = false` 时整天下期，日切无意义，自动忽略。
     * 银行未公布具体几点，故默认 null、由使用者拿一笔晚间交易实测后回填。
     */
    val cutoffHour: Int? = null
) {
    fun isValid(): Boolean = billingDay in 1..28 &&
        repaymentValue in (if (repaymentMode == RepaymentMode.FIXED_DAY) 1..28 else 1..30) &&
        (cutoffHour == null || cutoffHour in 0..23)

    companion object {
        fun of(
            billingDay: Int?,
            repaymentMode: String?,
            repaymentValue: Int?,
            billingDayIncluded: Boolean,
            enabled: Boolean,
            cutoffHour: Int? = null
        ): BillingCycleConfig? {
            if (!enabled || billingDay == null || billingDay !in 1..28) return null
            val mode = runCatching {
                RepaymentMode.valueOf(repaymentMode ?: "AFTER_BILLING")
            }.getOrDefault(RepaymentMode.AFTER_BILLING)
            val value = repaymentValue ?: 8
            return BillingCycleConfig(
                billingDay, mode, value, billingDayIncluded, true, cutoffHour
            ).takeIf { it.isValid() }
        }
    }
}

data class BillingPeriod(
    /** 账单月 YYYYMM。 */
    val yearMonth: Int,
    /** 显示用日期区间（与银行副标题同形，不受日切影响）。 */
    val fromLocalDate: Int,
    val toLocalDate: Int,
    val dueLocalDate: Int?,
    val label: String,
    /** DAO 粗筛起点：启用日切时往前多取账单日当天，仍走 Index(localDate,id)。 */
    val queryFromLocalDate: Int = fromLocalDate,
    /** 半开区间起点（含）；null = 未启用日切，走纯日期口径。 */
    val fromEpochMilli: Long? = null,
    /** 半开区间终点（不含）；null = 未启用日切。 */
    val toEpochMilli: Long? = null,
    val cutoffHour: Int? = null
) {
    /**
     * 第 116 批：一笔流水是否属于本期。
     * 未启用日切 MUST 与旧版逐字等价（只比 localDate），零回归；
     * 启用后按 timestamp 半开区间精筛，localDate 范围作第二层防御。
     */
    fun contains(localDate: Int, timestamp: Long): Boolean =
        if (fromEpochMilli == null || toEpochMilli == null)
            localDate in fromLocalDate..toLocalDate
        else
            timestamp >= fromEpochMilli && timestamp < toEpochMilli &&
                localDate in queryFromLocalDate..toLocalDate

    /**
     * 3A 边界可见性：账单日当天、到达日切时刻之后的笔，按日期口径会算本期，
     * 实际已计入下期。用于历史账单页「N 笔已计入下期」提示。
     */
    fun isShiftedToNext(localDate: Int, timestamp: Long): Boolean =
        toEpochMilli != null && localDate == toLocalDate && timestamp >= toEpochMilli
    /** "11/02–12/01"，与银行账单副标题同形。 */
    val rangeLabel: String
        get() = "%02d/%02d–%02d/%02d".format(
            fromLocalDate / 100 % 100, fromLocalDate % 100,
            toLocalDate / 100 % 100, toLocalDate % 100
        )
    val dueLabel: String?
        get() = dueLocalDate?.let { "%02d/%02d".format(it / 100 % 100, it % 100) }
}

object BillingCycle {

    /** 账单月 + 日 → LocalDate，短月按该月最后一天 clamp。 */
    fun billingDate(yearMonth: Int, day: Int): LocalDate {
        val ym = YearMonth.of(yearMonth / 100, yearMonth % 100)
        return ym.atDay(day.coerceIn(1, ym.lengthOfMonth()))
    }

    fun periodFor(config: BillingCycleConfig, yearMonth: Int): BillingPeriod {
        require(config.isValid()) { "账单周期配置非法" }
        val current = billingDate(yearMonth, config.billingDay)
        val previous = billingDate(InstallmentMath.addMonths(yearMonth, -1), config.billingDay)
        val from = if (config.billingDayIncluded) previous.plusDays(1) else previous
        val to = if (config.billingDayIncluded) current else current.minusDays(1)
        val due = when (config.repaymentMode) {
            RepaymentMode.AFTER_BILLING -> current.plusDays(config.repaymentValue.toLong())
            RepaymentMode.FIXED_DAY -> {
                val sameMonth = billingDate(yearMonth, config.repaymentValue)
                if (sameMonth.isBefore(current))
                    billingDate(InstallmentMath.addMonths(yearMonth, 1), config.repaymentValue)
                else sameMonth
            }
        }
        // 第 116 批：日切仅当「出账日算在本期」时生效；否则整天下期，无需再切。
        val cutoff = config.cutoffHour?.takeIf { config.billingDayIncluded }
        val fromMillis = cutoff?.let { epochMillis(previous.toYyyymmdd(), it) }
        val toMillis = cutoff?.let { epochMillis(current.toYyyymmdd(), it) }
        return BillingPeriod(
            yearMonth = yearMonth,
            fromLocalDate = from.toYyyymmdd(),
            toLocalDate = to.toYyyymmdd(),
            dueLocalDate = due.toYyyymmdd(),
            label = "${yearMonth % 100}月账单",
            queryFromLocalDate = if (cutoff != null) previous.toYyyymmdd()
                else from.toYyyymmdd(),
            fromEpochMilli = fromMillis,
            toEpochMilli = toMillis,
            cutoffHour = cutoff
        )
    }

    /**
     * 纯 JVM 时刻换算，固定 Asia/Shanghai（与 LedgerClock 单一真相源一致）。
     * public 供 JVM 单测与 UI 构造临界样本，避免各自手写时区。
     */
    fun epochMillis(localDate: Int, hour: Int, minute: Int = 0): Long {
        val y = localDate / 10000
        val m = localDate / 100 % 100
        val d = localDate % 100
        return LocalDate.of(y, m, d).atTime(hour, minute)
            .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
    }

    /** 从当前账单月往前推 count 期， newest first。 */
    fun history(config: BillingCycleConfig, currentYearMonth: Int, count: Int = 24): List<BillingPeriod> =
        (0 until count).map { periodFor(config, InstallmentMath.addMonths(currentYearMonth, -it)) }

    /**
     * 分期按出账日摊入本周期：只看计划自己的 `billingDayOfMonth`，
     * 已结清的计划不再摊。历史账单是只读回顾，期数走完仍按期回看。
     */
    fun installmentCentsInRange(
        plans: List<InstallmentPlan>,
        accountId: Long,
        fromLocalDate: Int,
        toLocalDate: Int
    ): Long = plans.filter { it.accountId == accountId && !it.settled }
        .sumOf { plan ->
            (1..plan.totalPeriods).sumOf { k ->
                val d = InstallmentMath.periodBillingDate(plan, k)
                if (d in fromLocalDate..toLocalDate) plan.perPeriodCents else 0L
            }
        }

    /** 有分期计划的全额 EXPENSE MUST 从账单聚合剔除，避免一期冒出全额。 */
    fun excludedRecordIds(plans: List<InstallmentPlan>, accountId: Long): Set<Long> =
        plans.filter { it.accountId == accountId }.map { it.recordId }.toSet()

    private fun LocalDate.toYyyymmdd(): Int = year * 10000 + monthValue * 100 + dayOfMonth
}
