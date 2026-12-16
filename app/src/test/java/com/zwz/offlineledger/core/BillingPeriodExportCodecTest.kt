package com.zwz.offlineledger.core

import com.zwz.offlineledger.backup.csv.CsvCodec
import com.zwz.offlineledger.core.billing.BillingAmountBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdownRecord
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.BillingExportInstallment
import com.zwz.offlineledger.core.billing.BillingExportModel
import com.zwz.offlineledger.core.billing.BillingExportRecord
import com.zwz.offlineledger.core.billing.BillingPeriodExportCodec
import com.zwz.offlineledger.core.billing.BillingRowKind
import com.zwz.offlineledger.core.installment.InstallmentPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 173 批：账单周期核对 CSV 纯 JVM 编码器。 */
class BillingPeriodExportCodecTest {

    private val accountId = 7L
    private val period = BillingCycle.periodFor(BillingCycleConfig(billingDay = 1), 202612)

    private fun coarse() = listOf(
        BillingBreakdownRecord(1L, "EXPENSE", 10000L, 20261115, 0L, false, "CNY", 500L),
        BillingBreakdownRecord(2L, "INCOME", 300L, 20261116, 0L, false, "CNY"),
        BillingBreakdownRecord(3L, "SETTLEMENT", 200L, 20261117, 0L, false, "CNY"),
        BillingBreakdownRecord(4L, "TRANSFER", 4000L, 20261118, 0L, false, "CNY"),
        BillingBreakdownRecord(99L, "EXPENSE", 6000L, 20261119, 0L, false, "CNY")
    )

    private fun plan() = InstallmentPlan(
        id = "p1", recordId = 99L, accountId = accountId,
        amountCents = 6000L, perPeriodCents = 2000L, totalPeriods = 3,
        firstYearMonth = 202612, currencyCode = "CNY", billingDayOfMonth = 1
    )

    private fun breakdown(): BillingBreakdown =
        BillingAmountBreakdown.build(coarse(), period, listOf(plan()), accountId)

    private fun records() = listOf(
        BillingExportRecord(1L, 20261115, 1000L, "EXPENSE", 10000L, "CNY",
            500L, 0L, "中行信用卡", "", "超市", "午饭", "普通备注", false,
            BillingRowKind.IN_PERIOD),
        BillingExportRecord(2L, 20261201, 2000L, "INCOME", 300L, "CNY",
            null, null, "", "中行信用卡", "返红包", "返现", "临界笔", false,
            BillingRowKind.SHIFTED_NEXT),
        BillingExportRecord(99L, 20261119, 3000L, "EXPENSE", 6000L, "CNY",
            null, null, "中行信用卡", "", "分期消费", "全额", "被剔除", false,
            BillingRowKind.EXCLUDED_INSTALLMENT),
        BillingExportRecord(4L, 20261118, 4000L, "TRANSFER", 4000L, "USD",
            null, null, "储蓄卡", "中行信用卡", "还款", "还款", "被排除", false,
            BillingRowKind.TRANSFER_EXCLUDED)
    )

    private fun installments() = listOf(
        BillingExportInstallment("p1", 99L, 1, 20261201, 2000L, false)
    )

    private fun model(
        bank: Long? = 12000L,
        recs: List<BillingExportRecord> = records()
    ): BillingExportModel {
        val b = breakdown()
        return BillingExportModel(
            accountId = accountId,
            accountName = "中行信用卡",
            period = period,
            breakdown = b,
            appAmountCents = b.totalCents,
            recordCount = recs.size,
            installmentCents = b.installmentCents,
            bankDueCents = bank,
            records = recs,
            installments = installments(),
            exportedAtEpochMilli = 1700000000000L
        )
    }

    private fun parseCsv(bytes: ByteArray): List<List<String>> =
        String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
            .split("\r\n").filter { it.isNotEmpty() }.map { parseLine(it) }

    /** 逐字符解析，双引号用 ASCII 0x22 判定，避免与静态检查的字符引号冲突。 */
    private fun parseLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (quoted) {
                if (ch.code == 0x22) {
                    if (i + 1 < line.length && line[i + 1].code == 0x22) {
                        sb.append(0x22.toChar()); i += 2; continue
                    }
                    quoted = false; i++; continue
                }
                sb.append(ch); i++
            } else {
                when {
                    ch.code == 0x22 -> { quoted = true; i++ }
                    ch == ',' -> { out.add(sb.toString()); sb.setLength(0); i++ }
                    else -> { sb.append(ch); i++ }
                }
            }
        }
        out.add(sb.toString())
        return out
    }

    private fun rows(bytes: ByteArray, section: String): List<Map<String, String>> {
        val all = parseCsv(bytes)
        val header = all.first()
        return all.drop(1).filter { it[0] == section }
            .map { header.zip(it).toMap() }
    }

    private fun meta(bytes: ByteArray, key: String): String =
        rows(bytes, "META").first { it["key"] == key }["value"] ?: ""

    @Test
    fun bom_and_fixed_header_with_currency_column() {
        val bytes = BillingPeriodExportCodec.encode(model())
        assertEquals(0xEF.toByte().toInt() and 0xFF, bytes[0].toInt() and 0xFF)
        assertEquals(0xBB.toByte().toInt() and 0xFF, bytes[1].toInt() and 0xFF)
        assertEquals(0xBF.toByte().toInt() and 0xFF, bytes[2].toInt() and 0xFF)
        val header = parseCsv(bytes).first()
        assertEquals(BillingPeriodExportCodec.HEADER, header)
        assertTrue(header.contains("currencyCode"))
        assertEquals(39, header.size)
    }

    @Test
    fun amount_is_yuan_with_two_decimals() {
        val bytes = BillingPeriodExportCodec.encode(model())
        val app = meta(bytes, "appAmountYuan")
        assertTrue(app.matches(Regex("-?\\d+\\.\\d{2}")))
        assertEquals("125.00", app)
        assertEquals("20.00", meta(bytes, "installmentYuan"))
        val expense = rows(bytes, "RECORD").first { it["id"] == "1" }
        assertEquals("100.00", expense["amountYuan"])
        assertEquals("5.00", expense["discountYuan"])
    }

    @Test
    fun four_sections_present() {
        val bytes = BillingPeriodExportCodec.encode(model())
        val all = parseCsv(bytes).drop(1)
        val sections = all.map { it[0] }.toSet()
        assertEquals(setOf("META", "RECORD", "INSTALLMENT", "BREAKDOWN"), sections)
        assertTrue(rows(bytes, "RECORD").size == 4)
        assertTrue(rows(bytes, "INSTALLMENT").size == 1)
    }

    @Test
    fun identity_ok_and_bank_due_delta() {
        val bytes = BillingPeriodExportCodec.encode(model())
        assertEquals("true", meta(bytes, "identityOk"))
        assertEquals("125.00", meta(bytes, "breakdownSumYuan"))
        assertEquals("20.00", meta(bytes, "installmentLinesYuan"))
        assertEquals("120.00", meta(bytes, "bankDueYuan"))
        assertTrue(meta(bytes, "deltaYuan").isNotEmpty())
        assertEquals("中行信用卡", meta(bytes, "accountName"))
        assertEquals("202612", rows(bytes, "META").first()["yearMonth"])
    }

    @Test
    fun bank_due_is_optional() {
        val bytes = BillingPeriodExportCodec.encode(model(bank = null))
        assertEquals("", meta(bytes, "bankDueYuan"))
        assertEquals("", meta(bytes, "deltaYuan"))
        assertTrue(rows(bytes, "RECORD").all { it["bankDueYuan"].isNullOrEmpty() })
    }

    @Test
    fun meta_repeats_period_info_on_every_row() {
        val bytes = BillingPeriodExportCodec.encode(model())
        val all = parseCsv(bytes).drop(1)
        assertTrue(all.all { it[1] == "202612" })
        assertTrue(all.all { it[2] == period.fromLocalDate.toString() })
        assertTrue(all.all { it[3] == period.toLocalDate.toString() })
        assertTrue(all.all { it[4] == period.queryFromLocalDate.toString() })
        assertEquals(period.ruleLabel, rows(bytes, "RECORD").first()["ruleLabel"])
    }

    @Test
    fun rowkind_four_sets_are_disjoint_and_currency_non_empty() {
        val bytes = BillingPeriodExportCodec.encode(model())
        val recs = rows(bytes, "RECORD")
        assertEquals(recs.size, recs.map { it["id"] }.distinct().size)
        assertEquals(
            setOf(BillingRowKind.IN_PERIOD, BillingRowKind.SHIFTED_NEXT,
                BillingRowKind.EXCLUDED_INSTALLMENT, BillingRowKind.TRANSFER_EXCLUDED),
            recs.map { it["rowKind"] }.toSet()
        )
        assertTrue(recs.all { !it["currencyCode"].isNullOrEmpty() })
        assertTrue(recs.any { it["currencyCode"] == "USD" })
    }

    @Test
    fun escape_comma_quote_and_newline() {
        val tricky = "含,逗号" + 0x22.toChar() + "引号" + 0x22.toChar() + "与\n换行"
        val recs = records().map { if (it.id == 1L) it.copy(note = tricky) else it }
        val bytes = BillingPeriodExportCodec.encode(model(recs = recs))
        val parsed = rows(bytes, "RECORD").first { it["id"] == "1" }
        assertEquals(tricky, parsed["note"])
        assertEquals("超市", parsed["counterparty"])
        assertEquals("100.00", parsed["amountYuan"])
        assertTrue(parseCsv(bytes).all { it.size == BillingPeriodExportCodec.HEADER.size })
    }

    @Test
    fun installment_and_breakdown_sums_match_card_amount() {
        val bytes = BillingPeriodExportCodec.encode(model())
        val inst = rows(bytes, "INSTALLMENT").sumOf {
            val s = it["amountYuan"] ?: "0.00"
            java.math.BigDecimal(s).movePointRight(2).longValueExact()
        }
        assertEquals(2000L, inst)
        val counted = rows(bytes, "BREAKDOWN").filter { it["countsInTotal"] == "true" }.sumOf {
            java.math.BigDecimal(it["amountYuan"] ?: "0.00").movePointRight(2).longValueExact()
        }
        assertEquals(breakdown().totalCents, counted)
    }

    @Test
    fun empty_state_still_emits_header_and_meta() {
        val bytes = BillingPeriodExportCodec.encode(
            model(bank = null, recs = emptyList()).copy(
                records = emptyList(), installments = emptyList(),
                appAmountCents = 0L, installmentCents = 0L,
                breakdown = BillingAmountBreakdown.build(
                    emptyList(), period, emptyList(), accountId
                )
            )
        )
        val all = parseCsv(bytes)
        assertEquals(BillingPeriodExportCodec.HEADER, all.first())
        // 空 breakdown 仍会输出 8 条零金额分解行，这是第 172 批既有结构。
        assertTrue(all.drop(1).none { it[0] == "RECORD" || it[0] == "INSTALLMENT" })
        assertTrue(rows(bytes, "BREAKDOWN").all { it["amountYuan"] == "0.00" })
        assertEquals("true", meta(bytes, "identityOk"))
    }

    @Test
    fun legacy_csv_header_untouched() {
        assertEquals(16, CsvCodec.HEADER.size)
        assertFalse(CsvCodec.HEADER.contains("section"))
        assertFalse(CsvCodec.HEADER.contains("rowKind"))
    }
}
