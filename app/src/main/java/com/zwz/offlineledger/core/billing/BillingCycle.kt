package com.zwz.offlineledger.core.billing

import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.installment.InstallmentPlan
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
    val enabled: Boolean = false
) {
    fun isValid(): Boolean = billingDay in 1..28 &&
        repaymentValue in (if (repaymentMode == RepaymentMode.FIXED_DAY) 1..28 else 1..30)

    companion object {
        fun of(
            billingDay: Int?,
            repaymentMode: String?,
            repaymentValue: Int?,
            billingDayIncluded: Boolean,
            enabled: Boolean
        ): BillingCycleConfig? {
            if (!enabled || billingDay == null || billingDay !in 1..28) return null
            val mode = runCatching {
                RepaymentMode.valueOf(repaymentMode ?: "AFTER_BILLING")
            }.getOrDefault(RepaymentMode.AFTER_BILLING)
            val value = repaymentValue ?: 8
            return BillingCycleConfig(billingDay, mode, value, billingDayIncluded, true)
                .takeIf { it.isValid() }
        }
    }
}

data class BillingPeriod(
    /** 账单月 YYYYMM。 */
    val yearMonth: Int,
    val fromLocalDate: Int,
    val toLocalDate: Int,
    val dueLocalDate: Int?,
    val label: String
) {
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
        return BillingPeriod(
            yearMonth = yearMonth,
            fromLocalDate = from.toYyyymmdd(),
            toLocalDate = to.toYyyymmdd(),
            dueLocalDate = due.toYyyymmdd(),
            label = "${yearMonth % 100}月账单"
        )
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
