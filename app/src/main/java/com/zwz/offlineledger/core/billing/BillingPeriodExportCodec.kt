package com.zwz.offlineledger.core.billing

import kotlin.math.abs

/**
 * 第 173 批：按账单周期查看「导出本期核对 CSV」唯一编码出口（纯 JVM）。
 *
 * 背景：资产页全额余额与信用卡欠款对得上、逐笔流水也与银行对得上，
 * 只有「按账单周期查看」与银行对不上；银行的这个视图给的是实际对应期应还。
 * 本文件只把 App 侧判定依据（区间 / 日切 / 规则 / 归期 / 摊入 / 分解）倒成一份
 * 可给沙盒侧对照银行账单复算的 CSV，MUST NOT 改金额口径、MUST NOT 写账本。
 *
 * 纯 JVM 边界：自带输入值类，不引用 Android / Room / JSON 库，
 * 与 `BillingAmountBreakdown` / `BillingTimelineCodec` 同构。
 */

/** `rowKind` 四集合，由第 172 批既有集合按 id 打标，MUST NOT 另写区间判定。 */
object BillingRowKind {
    const val IN_PERIOD = "IN_PERIOD"
    const val SHIFTED_NEXT = "SHIFTED_NEXT"
    const val EXCLUDED_INSTALLMENT = "EXCLUDED_INSTALLMENT"
    const val TRANSFER_EXCLUDED = "TRANSFER_EXCLUDED"
}

/** 一条逐笔流水（含归期标记），避开 Room 的 `RecordRow` 投影。 */
data class BillingExportRecord(
    val id: Long,
    val localDate: Int,
    val timestamp: Long,
    val type: String,
    val amountCents: Long,
    val currencyCode: String,
    val discountCents: Long?,
    val feeCents: Long?,
    val fromAccount: String,
    val toAccount: String,
    val counterparty: String,
    val description: String,
    val note: String,
    val excludeFromStats: Boolean,
    val rowKind: String
)

/** 一条分期摊入逐期行；与 `BillingCycle.installmentCentsInRange` 同口径。 */
data class BillingExportInstallment(
    val planId: String,
    val recordId: Long,
    val periodIndex: Int,
    val billingDate: Int,
    val perPeriodCents: Long,
    val settled: Boolean
)

data class BillingExportModel(
    val accountId: Long,
    val accountName: String,
    val period: BillingPeriod,
    val breakdown: BillingBreakdown,
    val appAmountCents: Long,
    val recordCount: Int,
    val installmentCents: Long,
    val bankDueCents: Long?,
    val records: List<BillingExportRecord>,
    val installments: List<BillingExportInstallment>,
    val exportedAtEpochMilli: Long
)

object BillingPeriodExportCodec {

    /** 固定表头：本期元信息每行重复，任何一行都能独立看出区间与日切。 */
    val HEADER: List<String> = listOf(
        "section", "yearMonth", "fromDate", "toDate", "queryFromDate", "cutoffHour",
        "ruleLabel", "dueDate", "overridden", "appAmountYuan", "recordCount",
        "installmentYuan", "bankDueYuan", "deltaYuan", "key", "value", "id",
        "localDate", "timestamp", "type", "amountYuan", "discountYuan", "feeYuan",
        "currencyCode", "fromAccount", "toAccount", "counterparty", "description",
        "note", "excludeFromStats", "rowKind", "ids", "label", "planId", "recordId",
        "periodIndex", "billingDate", "settled", "countsInTotal"
    )

    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    /** 整数分 → 元两位小数，纯字符串拼接、不依赖 Locale。 */
    private fun yuan(cents: Long): String {
        val neg = cents < 0L
        val v = abs(cents)
        return (if (neg) "-" else "") + (v / 100L).toString() + "." +
            (v % 100L).toString().padStart(2, '0')
    }

    /** CSV 转义：逗号 / 双引号 / 换行 / 回车一律双引号包裹，内部引号翻倍。 */
    private fun escape(s: String): String {
        if (s.isEmpty()) return ""
        // 用 ASCII 码而非字符字面量，避免静态检查把引号误判成未闭合字符串。
        val qq = 0x22.toChar().toString()
        val needs = s.any { it == ',' || it.code == 0x22 || it == '\n' || it == '\r' }
        if (!needs) return s
        return qq + s.replace(qq, qq + qq) + qq
    }

    /** 唯一编码出口：UTF-8 BOM 单文件、\r\n、金额元两位小数、带 currencyCode 列。 */
    fun encode(m: BillingExportModel): ByteArray {
        val sb = StringBuilder()
        sb.append(HEADER.joinToString(",")).append("\r\n")

        fun emit(cells: List<String>) {
            sb.append(cells.joinToString(",") { escape(it) }).append("\r\n")
        }

        fun base(section: String): MutableList<String> {
            val c = MutableList(HEADER.size) { "" }
            c[0] = section
            c[1] = m.period.yearMonth.toString()
            c[2] = m.period.fromLocalDate.toString()
            c[3] = m.period.toLocalDate.toString()
            c[4] = m.period.queryFromLocalDate.toString()
            c[5] = m.period.cutoffHour?.toString() ?: ""
            c[6] = m.period.ruleLabel
            c[7] = m.period.dueLocalDate?.toString() ?: ""
            c[8] = m.period.overridden.toString()
            c[9] = yuan(m.appAmountCents)
            c[10] = m.recordCount.toString()
            c[11] = yuan(m.installmentCents)
            c[12] = m.bankDueCents?.let { yuan(it) } ?: ""
            c[13] = m.bankDueCents?.let { yuan(it - m.appAmountCents) } ?: ""
            return c
        }

        fun meta(key: String, value: String) {
            val c = base("META")
            c[14] = key
            c[15] = value
            emit(c)
        }

        val breakdownSum = m.breakdown.totalCents
        val installmentLineSum = m.installments.sumOf { it.perPeriodCents }
        val identityOk = breakdownSum == m.appAmountCents && installmentLineSum == m.installmentCents

        meta("accountId", m.accountId.toString())
        meta("accountName", m.accountName)
        meta("exportedAt", m.exportedAtEpochMilli.toString())
        meta("appAmountYuan", yuan(m.appAmountCents))
        meta("recordCount", m.recordCount.toString())
        meta("installmentYuan", yuan(m.installmentCents))
        meta("installmentLinesYuan", yuan(installmentLineSum))
        meta("bankDueYuan", m.bankDueCents?.let { yuan(it) } ?: "")
        meta("deltaYuan", m.bankDueCents?.let { yuan(it - m.appAmountCents) } ?: "")
        meta("breakdownSumYuan", yuan(breakdownSum))
        meta("identityOk", identityOk.toString())
        meta("currencyMix", m.breakdown.currencyCounts.entries.joinToString("|") {
            it.key + "x" + it.value
        })
        meta("ruleLabel", m.period.ruleLabel)
        meta("cutoffHour", m.period.cutoffHour?.toString() ?: "")
        meta("overridden", m.period.overridden.toString())
        meta("dueDate", m.period.dueLocalDate?.toString() ?: "")
        meta("queryFromDate", m.period.queryFromLocalDate.toString())
        meta("rangeLabel", m.period.rangeLabel)

        m.records.forEach { r ->
            val c = base("RECORD")
            c[16] = r.id.toString()
            c[17] = r.localDate.toString()
            c[18] = r.timestamp.toString()
            c[19] = r.type
            c[20] = yuan(r.amountCents)
            c[21] = r.discountCents?.let { yuan(it) } ?: ""
            c[22] = r.feeCents?.let { yuan(it) } ?: ""
            c[23] = r.currencyCode
            c[24] = r.fromAccount
            c[25] = r.toAccount
            c[26] = r.counterparty
            c[27] = r.description
            c[28] = r.note
            c[29] = r.excludeFromStats.toString()
            c[30] = r.rowKind
            emit(c)
        }

        m.installments.forEach { x ->
            val c = base("INSTALLMENT")
            c[32] = "分期第 " + x.periodIndex + " 期"
            c[33] = x.planId
            c[34] = x.recordId.toString()
            c[35] = x.periodIndex.toString()
            c[36] = x.billingDate.toString()
            c[20] = yuan(x.perPeriodCents)
            c[37] = x.settled.toString()
            emit(c)
        }

        m.breakdown.lines.forEach { line ->
            val c = base("BREAKDOWN")
            c[14] = line.key
            c[15] = yuan(line.amountCents)
            c[20] = yuan(line.amountCents)
            c[31] = line.ids.joinToString("|")
            c[32] = line.label
            c[38] = line.countsInTotal.toString()
            emit(c)
        }

        return BOM + sb.toString().toByteArray(Charsets.UTF_8)
    }
}
