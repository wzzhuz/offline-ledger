package com.zwz.offlineledger.core.installment

import com.zwz.offlineledger.backup.dto.BackupInstallmentPlan
import java.time.YearMonth

/**
 * 第 103 批：信用卡分期对账计划；第 104 批补「首期出账月 + 每月账单日」。
 *
 * 口径：消费当天**一次性全额**记一笔 EXPENSE（净资产正确体现负债），
 * 银行账单只显示当期应还，故资产页另显示一行只读「本期对账」：
 *
 *   本期对账 = 账户余额 + Σ 未到期分期金额
 *
 * 未到期金额是**显示推算值**，MUST NOT 写流水、MUST NOT 进余额 / 收支统计。
 * 计划随加密备份往返（BackupPayload.installmentPlans），卸载重装恢复后无需重录。
 * 本文件刻意纯 JVM，不引用任何 Android / Room 类型，JVM 单测可直接跑。
 *
 * 第 104 批修正：v0.2.82 按「当前年月 − 首期月 + 1」推算已出期数，粒度是月，
 * 账单日与消费日错开时会整整差一期（11/14 消费、每月 5 日出账，11 月账单
 * 里本就没有这一期）。改为按**出账日 <= 今天**逐期比较。
 */
data class InstallmentPlan(
    val id: String,
    val recordId: Long,
    val accountId: Long,
    /** 本笔消费总额；即那一笔一次性 EXPENSE 的 amountCents。 */
    val amountCents: Long,
    /** 每期应扣（银行账单里的当期分期金额）。 */
    val perPeriodCents: Long,
    val totalPeriods: Int,
    /** 首期出账月 YYYYMM；可改。默认按消费日与账单日推断（消费日晚于账单日则次月）。 */
    val firstYearMonth: Int,
    val currencyCode: String,
    /** 3B：本笔金额与「每期 × 期数」的差额，作手续费 / 尾差显式留存，不参与对账计算。 */
    val feeOrTailCents: Long = 0L,
    /** 第 104 批：银行每月账单日，1~28（限制到 28 避免短月份 clamp 出歧义）。 */
    val billingDayOfMonth: Int = 1,
    val settled: Boolean = false,
    val createdAt: Long = 0L
)

object InstallmentCodec {

    private const val SEP = '\u0001'
    private const val LINE = '\u0002'

    fun decode(raw: String): List<InstallmentPlan> {
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<InstallmentPlan>()
        for (line in raw.split(LINE)) {
            if (line.isBlank()) continue
            val p = line.split(SEP)
            // 第 103 批是 11 段，第 104 批扩到 12 段；旧串缺账单日按 1 兼容。
            if (p.size < 11) continue
            val id = p[0].trim()
            if (id.isEmpty()) continue
            out += InstallmentPlan(
                id = id,
                recordId = p[1].toLongOrNull() ?: continue,
                accountId = p[2].toLongOrNull() ?: continue,
                amountCents = p[3].toLongOrNull() ?: continue,
                perPeriodCents = p[4].toLongOrNull() ?: continue,
                totalPeriods = p[5].toIntOrNull() ?: continue,
                firstYearMonth = p[6].toIntOrNull() ?: continue,
                currencyCode = p[7].trim().ifEmpty { "HKD" },
                feeOrTailCents = p[8].toLongOrNull() ?: 0L,
                settled = p[9].trim() == "1",
                createdAt = p.getOrNull(10)?.toLongOrNull() ?: 0L,
                billingDayOfMonth = p.getOrNull(11)?.toIntOrNull() ?: 1
            )
        }
        return normalize(out)
    }

    fun encode(list: List<InstallmentPlan>): String = normalize(list)
        .joinToString(LINE.toString()) { b ->
            listOf(
                b.id, b.recordId.toString(), b.accountId.toString(),
                b.amountCents.toString(), b.perPeriodCents.toString(),
                b.totalPeriods.toString(), b.firstYearMonth.toString(),
                b.currencyCode, b.feeOrTailCents.toString(),
                if (b.settled) "1" else "0", b.createdAt.toString(),
                b.billingDayOfMonth.toString()
            ).joinToString(SEP.toString())
        }

    /** 唯一规范化出口：脏行 / 非法期数 / 非法账单日 / 重复 id 一律剔除。 */
    fun normalize(list: List<InstallmentPlan>): List<InstallmentPlan> {
        val seen = HashSet<String>()
        return list.filter {
            it.id.isNotBlank() && seen.add(it.id) &&
                it.amountCents > 0L && it.perPeriodCents > 0L &&
                it.totalPeriods in 2..60 &&
                it.firstYearMonth in 190001..999912 &&
                it.firstYearMonth % 100 in 1..12 &&
                it.billingDayOfMonth in 1..28 &&
                it.currencyCode.isNotBlank()
        }.map {
            it.copy(
                id = it.id.trim().replace(SEP.toString(), "").replace(LINE.toString(), ""),
                currencyCode = it.currencyCode.trim()
            )
        }
    }

    fun newId(): String = "ip-" + System.currentTimeMillis().toString(36) +
        "-" + (1000..9999).random().toString()

    /**
     * 第 106 批：一键清理已完成计划。纯 JVM，只过滤 active 列表，
     * MUST NOT 动流水、MUST NOT 动回收站配套列表。
     * 已完成计划 unbilledCents 恒为 0，清理后资产页对账金额 MUST 不变。
     * 恢复旧加密备份会把旧 payload 里的已完成计划带回来，这是备份语义，不是 bug。
     */
    fun pruneCompleted(
        list: List<InstallmentPlan>,
        currentLocalDate: Int
    ): List<InstallmentPlan> = normalize(
        list.filterNot { InstallmentMath.isCompleted(it, currentLocalDate) }
    )
}

/** 纯 JVM 对账算法，唯一真相入口。第 104 批起全部按 **YYYYMMDD 日期** 比较。 */
object InstallmentMath {

    fun monthsBetween(fromYm: Int, toYm: Int): Int =
        (toYm / 100 - fromYm / 100) * 12 + (toYm % 100 - fromYm % 100)

    /** YYYYMM 加月份，跨年自动进位。 */
    fun addMonths(yearMonth: Int, delta: Int): Int {
        val total = (yearMonth / 100) * 12 + (yearMonth % 100 - 1) + delta
        return (total / 12) * 100 + (total % 12 + 1)
    }

    /** 1~28 的账单日在短月份仍 clamp 到该月最后一天（与 YearMonthMath.clampDay 同口径）。 */
    fun clampDay(yearMonth: Int, day: Int): Int =
        day.coerceIn(1, YearMonth.of(yearMonth / 100, yearMonth % 100).lengthOfMonth())

    /**
     * 创建时推断首期出账月：消费日晚于账单日则首期落在次月，否则当月。
     * 消费日恰为账单日时按当月计；用户可在记一笔里手动改首期出账月。
     */
    fun inferFirstYearMonth(consumeLocalDate: Int, billingDayOfMonth: Int): Int {
        val ym = consumeLocalDate / 100
        val day = consumeLocalDate % 100
        return if (day > billingDayOfMonth) addMonths(ym, 1) else ym
    }

    /** 第 k 期（1-based）的出账日 YYYYMMDD。 */
    fun periodBillingDate(plan: InstallmentPlan, k: Int): Int {
        val ym = addMonths(plan.firstYearMonth, k - 1)
        return ym * 100 + clampDay(ym, plan.billingDayOfMonth)
    }

    /** 已出期数 = 出账日 <= 今天 的期数；结清视为全部已出。 */
    fun elapsedPeriods(plan: InstallmentPlan, currentLocalDate: Int): Int {
        if (plan.settled) return plan.totalPeriods
        var e = 0
        for (k in 1..plan.totalPeriods) {
            if (periodBillingDate(plan, k) <= currentLocalDate) e++ else break
        }
        return e.coerceIn(0, plan.totalPeriods)
    }

    fun remainingPeriods(plan: InstallmentPlan, currentLocalDate: Int): Int =
        (plan.totalPeriods - elapsedPeriods(plan, currentLocalDate)).coerceAtLeast(0)

    /**
     * 第 106 批：完成判定唯一出口。
     * 完成 = 手工结清 或 期数自然走完（remaining<=0）；
     * MUST NOT 只看 settled，否则自然走完但没点结清的计划会永久占列表。
     */
    fun isCompleted(plan: InstallmentPlan, currentLocalDate: Int): Boolean =
        plan.settled || remainingPeriods(plan, currentLocalDate) <= 0

    /** 未到期金额 = 剩余期数 × 每期；已结清或期数走完归零。 */
    fun unbilledCents(plan: InstallmentPlan, currentLocalDate: Int): Long =
        if (plan.settled) 0L
        else remainingPeriods(plan, currentLocalDate).toLong() * plan.perPeriodCents

    /** 银行账单口径：余额（负数）+ 未到期金额。MUST 只读展示，不改任何流水。 */
    fun reconcileCents(
        balanceCents: Long,
        plans: List<InstallmentPlan>,
        currentLocalDate: Int
    ): Long = balanceCents + plans.sumOf { unbilledCents(it, currentLocalDate) }
}

fun InstallmentPlan.toDto(): BackupInstallmentPlan = BackupInstallmentPlan(
    id = id, recordId = recordId, accountId = accountId,
    amountCents = amountCents, perPeriodCents = perPeriodCents,
    totalPeriods = totalPeriods, firstYearMonth = firstYearMonth,
    currencyCode = currencyCode, feeOrTailCents = feeOrTailCents,
    billingDayOfMonth = billingDayOfMonth,
    settled = settled, createdAt = createdAt
)

fun BackupInstallmentPlan.toPlan(): InstallmentPlan = InstallmentPlan(
    id = id, recordId = recordId, accountId = accountId,
    amountCents = amountCents, perPeriodCents = perPeriodCents,
    totalPeriods = totalPeriods, firstYearMonth = firstYearMonth,
    currencyCode = currencyCode, feeOrTailCents = feeOrTailCents,
    billingDayOfMonth = billingDayOfMonth,
    settled = settled, createdAt = createdAt
)

/**
 * 第 105 批 2C：分期计划随回收站生命周期搬移的纯 JVM 出口。
 *
 * 删除流水 MUST NOT 物理删计划（回收站恢复后要原样回来），也 MUST NOT
 * 把计划留在 active 列表里（否则资产页对账金额会凭空多出未到期金额）。
 * 三个动作全部在这里成对返回，Repository 只负责把两串写回 LedgerPrefs。
 */
object InstallmentTrash {

    /** 删除流水：active 去掉该 recordId，命中的计划并入 trashed（按 id 去重）。 */
    fun moveToTrash(
        active: List<InstallmentPlan>,
        trashed: List<InstallmentPlan>,
        recordId: Long
    ): Pair<List<InstallmentPlan>, List<InstallmentPlan>> {
        val moved = active.filter { it.recordId == recordId }
        if (moved.isEmpty()) return active to trashed
        val kept = active.filterNot { it.recordId == recordId }
        val nextTrash = (trashed + moved).distinctBy { it.id }
        return kept to nextTrash
    }

    /** 从回收站恢复流水：trashed 去掉该 recordId，命中的计划搬回 active。 */
    fun restoreFromTrash(
        active: List<InstallmentPlan>,
        trashed: List<InstallmentPlan>,
        recordId: Long
    ): Pair<List<InstallmentPlan>, List<InstallmentPlan>> {
        val moved = trashed.filter { it.recordId == recordId }
        if (moved.isEmpty()) return active to trashed
        val keptTrash = trashed.filterNot { it.recordId == recordId }
        val nextActive = (active + moved).distinctBy { it.id }
        return nextActive to keptTrash
    }

    /** 彻底清除单条回收站条目：配套计划一并丢弃。 */
    fun purge(
        trashed: List<InstallmentPlan>,
        recordId: Long
    ): List<InstallmentPlan> = trashed.filterNot { it.recordId == recordId }

    /** 账户被物理删除：两个列表里挂在该账户上的计划都 MUST NOT 残留。 */
    fun dropByAccount(
        active: List<InstallmentPlan>,
        trashed: List<InstallmentPlan>,
        accountId: Long
    ): Pair<List<InstallmentPlan>, List<InstallmentPlan>> =
        active.filterNot { it.accountId == accountId } to
            trashed.filterNot { it.accountId == accountId }
}
