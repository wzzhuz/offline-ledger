package com.zwz.offlineledger.backup

import com.zwz.offlineledger.backup.csv.BocStatementCodec
import com.zwz.offlineledger.backup.csv.BocCategoryHints
import com.zwz.offlineledger.core.time.LedgerClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 170 批：中行流水解析 + 三道自检，纯 JVM，零 Context / Room。 */
class BocStatementCodecTest {

    private val header =
        "记账日期,记账时间,币别,金额,余额,交易名称,渠道,网点名称,附言,对方账户名,对方卡号/账号,对方开户行"

    private val meta =
        "交易区间： 2016-05-05至2016-06-05 客户姓名： ** 打印时间： 2016/06/05 08:08:08 页数： 1/1 行数： 1\n" +
            "借记卡号： 6225000000000000000 账号： 000000000000 按收支筛选： 全部 按币种筛选： 全部\n" +
            "借方发生数： 9,999.99 贷方发生数： 0.00\n"

    /** 金额列带千分位逗号 MUST 用引号包裹，否则会被 CSV 状态机拆列。 */
    private val row =
        "2016-05-05,08:08:08,人民币,\"9,999.99\",888.88,转账支出,手机银行,----,----,**,----,----"

    private fun bytes(text: String) = text.toByteArray(Charsets.UTF_8)

    @Test
    fun sample_one_transaction_recomputes_opening() {
        val res = BocStatementCodec.parse(bytes("\uFEFF" + meta + header + "\n" + row + "\nEND\n"))
        assertTrue(res.errors.isEmpty())
        val st = res.statement!!
        assertEquals(1, st.rows.size)
        assertEquals(-999999L, st.deltaCents)
        assertEquals(1088887L, st.openingBeforeFirstCents)
        assertEquals(20160505, st.earliestLocalDate)
        assertEquals(999999L, st.expenseTotalCents)
        assertEquals(0L, st.incomeTotalCents)
        assertEquals(999999L, st.debitTotalCents!!)
        assertEquals(0L, st.creditTotalCents!!)
        assertEquals(1, st.declaredRows!!)
        assertEquals("EXPENSE", st.rows[0].type)
        assertEquals("9999.99", st.rows[0].amountYuan)
        // 第 185 批：codec 不再硬编码「其他」；未命中留空，由预览层填默认根。
        assertTrue(st.rows[0].categoryRoot.isEmpty())
        assertEquals("BOC", st.rows[0].importSource)
        assertEquals("转账支出", st.rows[0].description)
        assertEquals("手机银行", st.rows[0].note)
        assertTrue(st.checks.any { it.contains("余额链") })
        assertTrue(st.checks.any { it.contains("借方发生数校验通过") })
    }

    @Test
    fun tampered_balance_chain_rejects_whole_batch() {
        val second =
            "2016-05-06,09:00:00,人民币,100.00,777.77,转账支出,手机银行,----,----,**,----,----"
        val res = BocStatementCodec.parse(bytes(header + "\n" + row + "\n" + second + "\n"))
        assertFalse(res.errors.isEmpty())
        assertTrue(res.statement == null)
        assertTrue(res.errors.any { it.contains("余额链不自洽") })
    }

    @Test
    fun tsv_with_bom_and_repeated_header() {
        val h = header.replace(",", "\t")
        // 干净 TSV：金额不带千分位，避免与分隔符歧义。
        val r2 = listOf(
            "2016-05-05", "08:08:08", "人民币", "9999.99", "888.88",
            "转账支出", "手机银行", "----", "----", "**", "----", "----"
        ).joinToString("\t")
        val text = "\uFEFF" + meta + h + "\n" + r2 + "\n" + h + "\nEND\n"
        val res = BocStatementCodec.parse(bytes(text))
        assertTrue(res.errors.isEmpty())
        assertEquals(1, res.statement!!.rows.size)
        assertTrue(res.notices.any { it.contains("重复表头") })
        assertTrue(res.notices.any { it.contains("END") })
    }

    @Test
    fun non_cny_rejects_whole_batch() {
        val r = row.replace("人民币", "美元")
        val res = BocStatementCodec.parse(bytes(header + "\n" + r + "\n"))
        assertTrue(res.statement == null)
        assertTrue(res.errors.any { it.contains("币别非人民币") })
    }

    @Test
    fun empty_file_is_rejected() {
        val res = BocStatementCodec.parse(ByteArray(0))
        assertTrue(res.statement == null)
        assertTrue(res.errors.any { it.contains("文件为空") })
    }

    @Test
    fun declared_row_count_mismatch_rejects() {
        val badMeta = meta.replace("行数： 1", "行数： 2")
        val res = BocStatementCodec.parse(bytes(badMeta + header + "\n" + row + "\n"))
        assertTrue(res.statement == null)
        assertTrue(res.errors.any { it.contains("行数") && it.contains("不符") })
    }

    @Test
    fun new_initial_balance_keeps_final_balance_unchanged() {
        val b = 88888L
        val delta = -999999L
        val otherRecords = 12345L
        val b0 = BocStatementCodec.newInitialBalanceCents(b, delta)
        assertEquals(1088887L, b0)
        // 导入后：B₀ + Δ + 原有流水 == 导入前：B + 原有流水
        assertEquals(b + otherRecords, b0 + delta + otherRecords)
    }

    /**
     * 第 178 批：同日 / 同额 / 同渠道的「消费 + POS退货」两行 MUST 都保留。
     * 真实缺陷：2023-01-05 唯品会 181.00 支出与 181.00 退款四元组完全相同，
     * 写入时叠判四元组把退款静默跳过，B₀ 仍按整份 Δ 前移 → 账本少 181 元。
     */
    @Test
    fun same_day_same_amount_same_channel_expense_and_refund_keep_distinct_keys() {
        val h = "记账日期,记账时间,币别,金额,余额,交易名称,渠道,网点名称,附言,对方账户名,对方卡号/账号,对方开户行"
        val m = "交易区间: 2023-01-05 至 2023-01-05,页数: 1/1,行数: 2,借方发生数: 181.00,贷方发生数: 181.00"
        val r1 = "2023-01-05,01:11:35,人民币,181.00,47312.37,网上支付,网上银行,,,广州唯品会电子商务有限公*,,"
        val r2 = "2023-01-05,19:08:52,人民币,181.00,47493.37,POS退货,网上银行,,,广州唯品会电子商务有限公*,,"
        val res = BocStatementCodec.parse(bytes(m + "\n" + h + "\n" + r1 + "\n" + r2 + "\nEND\n"))
        // JUnit4 签名是 assertTrue(String message, boolean condition)，别写反。
        assertTrue(res.errors.joinToString("\n"), res.ok)
        val s = res.statement!!
        assertEquals(2, s.rows.size)
        assertEquals(listOf("EXPENSE", "INCOME"), s.rows.map { it.type })
        // 每行备注（渠道）完全相同，四元组去重无法区分；只有 BOC 流水号能区分。
        assertEquals(s.rows[0].note, s.rows[1].note)
        assertEquals(2, s.sourceKeys.toSet().size)
        assertEquals(0L, s.deltaCents)                 // 一进一出净变动为 0
        // 47,312.37 元 = 4,731,237 分；首行为支出 18,100 分，
        // 交易前余额 = balance − (−18,100) = 4,749,337 分（47,493.37 元）。
        assertEquals(4749337L, s.openingBeforeFirstCents)
        assertEquals(18100L, s.expenseTotalCents)
        assertEquals(18100L, s.incomeTotalCents)
    }

    /**
     * 第 181 批：CSV 的具体时间 MUST 变成 timestamp，不能全写 12:00。
     * 真实故障：写入用 RecurringSchedule.toEpochMilli(ld)，同日多笔次序退化成 id 兜底。
     */
    @Test
    fun same_day_two_times_are_restored_from_csv() {
        val h = "记账日期,记账时间,币别,金额,余额,交易名称,渠道,网点名称,附言,对方账户名,对方卡号/账号,对方开户行"
        val m = "交易区间: 2023-01-05 至 2023-01-05,页数: 1/1,行数: 2,借方发生数: 181.00,贷方发生数: 181.00"
        val r1 = "2023-01-05,01:11:35,人民币,181.00,47312.37,网上支付,网上银行,,,广州唯品会电子商务有限公*,,"
        val r2 = "2023-01-05,19:08:52,人民币,181.00,47493.37,POS退货,网上银行,,,广州唯品会电子商务有限公*,,"
        val res = BocStatementCodec.parse(bytes(m + "\n" + h + "\n" + r1 + "\n" + r2 + "\nEND\n"))
        assertTrue(res.errors.joinToString("\n"), res.ok)
        val s = res.statement!!
        assertEquals(2, s.timestamps.size)
        val t1 = java.time.Instant.ofEpochMilli(s.timestamps[0]).atZone(LedgerClock.zoneId)
        val t2 = java.time.Instant.ofEpochMilli(s.timestamps[1]).atZone(LedgerClock.zoneId)
        assertEquals(java.time.LocalTime.of(1, 11, 35), t1.toLocalTime())
        assertEquals(java.time.LocalTime.of(19, 8, 52), t2.toLocalTime())
        assertEquals(20230105, t1.year * 10000 + t1.monthValue * 100 + t1.dayOfMonth)
        assertTrue(s.timestamps[0] != s.timestamps[1])
        assertTrue(s.checks.any { it.contains("2 行已带具体时间") })
    }

    /** 第 181 批：缺时间列给明确提示并按 00:00 处理，MUST NOT 谎报已带具体时间。 */
    @Test
    fun missing_time_column_gives_notice_and_uses_midnight() {
        val h = "记账日期,币别,金额,余额,交易名称,渠道,网点名称,附言,对方账户名,对方卡号/账号,对方开户行"
        val m = "交易区间: 2016-05-05至2016-06-05,页数: 1/1,行数: 1,借方发生数: 9999.99,贷方发生数: 0.00"
        val r1 = "2016-05-05,人民币,9999.99,888.88,转账支出,手机银行,----,----,**,----,----"
        val res = BocStatementCodec.parse(bytes(m + "\n" + h + "\n" + r1 + "\nEND\n"))
        assertTrue(res.errors.joinToString("\n"), res.ok)
        val s = res.statement!!
        assertEquals(java.time.LocalTime.of(0, 0, 0),
            java.time.Instant.ofEpochMilli(s.timestamps[0])
                .atZone(LedgerClock.zoneId).toLocalTime())
        assertTrue(res.notices.any { it.contains("未找到「记账时间」列") })
        assertFalse(s.checks.any { it.contains("行已带具体时间") })
        assertTrue(s.checks.any { it.contains("按 00:00 处理") })
    }

    /** 第 181 批：非法时间 MUST 整批拒，MUST NOT 静默回落 12:00。 */
    @Test
    fun invalid_time_rejects_whole_batch() {
        val h = "记账日期,记账时间,币别,金额,余额,交易名称,渠道,网点名称,附言,对方账户名,对方卡号/账号,对方开户行"
        val m = "交易区间: 2016-05-05至2016-06-05,页数: 1/1,行数: 1,借方发生数: 9999.99,贷方发生数: 0.00"
        val r1 = "2016-05-05,25:61,人民币,9999.99,888.88,转账支出,手机银行,----,----,**,----,----"
        val res = BocStatementCodec.parse(bytes(m + "\n" + h + "\n" + r1 + "\nEND\n"))
        assertFalse(res.ok)
        assertTrue(res.errors.any { it.contains("记账时间格式非法") || it.contains("记账时间越界") })
    }

    @Test
    fun source_key_is_stable_and_contains_balance() {
        val res = BocStatementCodec.parse(bytes(meta + header + "\n" + row + "\n"))
        val key = res.statement!!.sourceKeys[0]
        assertTrue(key.startsWith("20160505080808|999999|88888|转账支出"))
    }
    /** 修正 1：按真实中行形态生成两页倒序文本，页眉是「本页」汇总。 */
    private data class Gen(val date: String, val time: String, val name: String, val cents: Long)

    private fun y(c: Long): String = java.math.BigDecimal.valueOf(c)
        .movePointLeft(2).setScale(2).toPlainString()

    private fun twoPageDescending(firstName: String = "转账收入"): String {
        val gen = listOf(
            Gen("2018-08-09", "21:17:16", firstName, 100L),
            Gen("2018-08-15", "18:29:28", "工资", 800000L),
            Gen("2018-08-17", "16:05:39", "报销", 10000L),
            Gen("2018-08-17", "16:05:39", "报销", 10000L),
            Gen("2018-09-14", "15:54:41", "工资", 5000L),
            Gen("2018-09-14", "15:54:58", "工资", 5000L),
            Gen("2018-09-14", "17:04:26", "转账支出", -10000L),
            Gen("2018-09-20", "22:43:05", "结息", 100L),
            Gen("2018-10-15", "14:18:55", "工资", 5000L),
            Gen("2018-10-30", "17:24:39", "工资", 5000L),
            Gen("2018-11-10", "16:53:41", "转账支出", -10000L),
            Gen("2018-11-15", "15:04:53", "工资", 5000L),
            Gen("2018-12-09", "12:44:22", "转账支出", -10000L),
            Gen("2018-12-14", "14:16:08", "工资", 5000L),
            Gen("2018-12-20", "22:47:16", "结息", 100L),
            Gen("2018-12-30", "17:20:00", "转账支出", -10000L)
        )
        var bal = 1000000L
        val asc = gen.map { g ->
            bal += g.cents
            val amount = if (g.cents < 0) -g.cents else g.cents
            "${g.date},${g.time},人民币,${y(amount)},${y(bal)},${g.name}," +
                "手机银行,----,----,**,----,----"
        }
        val desc = asc.reversed()
        val p1 = desc.take(15)
        val p2 = desc.drop(15)
        val head1 = "交易区间： 2018-01-01至2018-12-31 页数： 1/2 行数： 15 " +
            "借方发生数： 400.00 贷方发生数： 8502.00"
        val head2 = "交易区间： 2018-01-01至2018-12-31 页数： 2/2 行数： 1 " +
            "借方发生数： 0.00 贷方发生数： 1.00"
        return head1 + "\n" + header + "\n" + p1.joinToString("\n") + "\nEND\n" +
            head2 + "\n" + header + "\n" + p2.joinToString("\n") + "\nEND\n"
    }

    @Test
    fun two_pages_descending_with_per_page_totals_parses() {
        val res = BocStatementCodec.parse(bytes(twoPageDescending()))
        assertTrue("errors=" + res.errors, res.errors.isEmpty())
        val st = res.statement!!
        assertEquals(16, st.rows.size)
        assertEquals(16, st.declaredRows!!)
        assertEquals(40000L, st.debitTotalCents!!)
        assertEquals(850300L, st.creditTotalCents!!)
        assertEquals(810300L, st.deltaCents)
        assertEquals(1000000L, st.openingBeforeFirstCents)
        assertEquals(20180809, st.earliestLocalDate)
        assertEquals("INCOME", st.rows[0].type)
        assertEquals("2018-08-09", st.rows[0].date)
        // 同日同秒两笔 MUST 保留 PDF 原行序，且稳定 key 各不相同。
        assertEquals("20180817160539|10000|1810100|报销", st.rows[2].sourceId)
        assertEquals("20180817160539|10000|1820100|报销", st.rows[3].sourceId)
        assertTrue(res.notices.any { it.contains("稳定反转") })
        assertTrue(st.checks.any { it.contains("逐页求和") })
    }

    @Test
    fun first_row_jiexi_without_page_totals_uses_word_fallback() {
        // 无页眉汇总时首行方向由词表兜底；「结息」在旧词表里会整批拒。
        val text = header + "\n" +
            "2018-09-20,22:43:05,人民币,1.00,10001.00,结息,手机银行,----,----,**,----,----\n" +
            "2018-09-21,10:00:00,人民币,2.00,10003.00,工资,手机银行,----,----,**,----,----\n"
        val res = BocStatementCodec.parse(bytes(text))
        assertTrue("errors=" + res.errors, res.errors.isEmpty())
        assertEquals("INCOME", res.statement!!.rows[0].type)
        assertEquals(1000000L, res.statement!!.openingBeforeFirstCents)
    }

    /** 第 185 批：单行收入文件的页眉汇总（方向靠借贷汇总反推）。 */
    private fun metaOf(debit: String, credit: String, rows: Int) =
        "交易区间： 2023-01-05至2023-01-05 页数： 1/1 行数： " + rows + "\n" +
            "借记卡号： 6225000000000000000 账号： 000000000000 按收支筛选： 全部 按币种筛选： 全部\n" +
            "借方发生数： " + debit + " 贷方发生数： " + credit + "\n"

    private fun one(meta: String, vararg dataRows: String) =
        BocStatementCodec.parse(
            bytes(meta + header + "\n" + dataRows.joinToString("\n") + "\nEND\n")
        )

    @Test
    fun jiexi_trade_name_hints_wealth_interest() {
        val r = "2023-01-05,01:11:35,人民币,100.00,47493.37,结息,手机银行,----,----,**,----,----"
        val res = one(metaOf("0.00", "100.00", 1), r)
        assertTrue("errors=" + res.errors, res.ok)
        val st = res.statement!!
        assertEquals("INCOME", st.rows[0].type)
        assertEquals("理财收益", st.rows[0].categoryRoot)
        assertEquals("利息", st.rows[0].category)
        assertEquals("交易名称", st.hints[0]?.source)
        assertTrue(st.checks.any { it.contains("分类建议") })
    }

    @Test
    fun memo_salary_hints_wage_root() {
        val r = "2023-01-05,09:00:00,人民币,5000.00,5000.00,转账收入,手机银行,----,工资,**,----,----"
        val res = one(metaOf("0.00", "5000.00", 1), r)
        assertTrue("errors=" + res.errors, res.ok)
        val st = res.statement!!
        assertEquals("工资", st.rows[0].categoryRoot)
        assertTrue(st.rows[0].category.isEmpty())
        assertEquals("附言", st.hints[0]?.source)
        assertEquals("工资", st.memos[0])
    }

    @Test
    fun unmatched_and_excluded_rows_keep_no_hint() {
        val unmatched = "2023-01-05,09:00:00,人民币,50.00,950.00,网上支付,手机银行,----,----,**,----,----"
        val res1 = one(metaOf("50.00", "0.00", 1), unmatched)
        assertTrue("errors=" + res1.errors, res1.ok)
        assertTrue(res1.statement!!.hints[0] === null)
        assertTrue(res1.statement!!.rows[0].categoryRoot.isEmpty())

        val refund = "2023-01-05,19:08:52,人民币,181.00,47493.37,POS退货,网上银行,----,退款,**,----,----"
        val res2 = one(metaOf("0.00", "181.00", 1), refund)
        assertTrue("errors=" + res2.errors, res2.ok)
        assertTrue(res2.statement!!.hints[0] === null)
        assertTrue(BocCategoryHints.EXCLUDED_WORDS.contains("退款"))
        assertEquals(null, BocCategoryHints.hint("POS退货", "退款"))
    }

    @Test
    fun hint_table_priority_name_before_memo_and_first_rule_wins() {
        // 交易名称命中「结息」优先于附言「工资」；表内首条规则不被后续覆盖。
        val h = BocCategoryHints.hint("结息", "工资")!!
        assertEquals("理财收益", h.root)
        assertEquals("利息", h.child)
        assertEquals("交易名称", h.source)
        assertEquals("工资", BocCategoryHints.hint("转账收入", "代发薪资")!!.root)
        assertEquals("其他收入", BocCategoryHints.hint("转账收入", "报销")!!.root)
        assertEquals("报销回款", BocCategoryHints.hint("转账收入", "报销")!!.child)
        assertEquals("奖金", BocCategoryHints.hint("转账收入", "绩效奖金")!!.root)
        assertEquals("兼职", BocCategoryHints.hint("转账收入", "劳务报酬")!!.root)
    }

    @Test
    fun memos_are_same_order_as_rows() {
        val r1 = "2023-01-05,08:00:00,人民币,100.00,900.00,网上支付,手机银行,----,早,**,----,----"
        val r2 = "2023-01-05,09:00:00,人民币,200.00,1100.00,转账收入,手机银行,----,工资,**,----,----"
        val r3 = "2023-01-05,10:00:00,人民币,300.00,1400.00,转账收入,手机银行,----,晚,**,----,----"
        val res = one(metaOf("100.00", "500.00", 3), r1, r2, r3)
        assertTrue("errors=" + res.errors, res.ok)
        val st = res.statement!!
        assertEquals(listOf("早", "工资", "晚"), st.memos)
        assertEquals(3, st.hints.size)
        assertEquals(3, st.timestamps.size)
        assertEquals(null, st.hints[0])
        assertEquals("工资", st.hints[1]?.root)
        assertEquals(null, st.hints[2])
        assertEquals("工资", st.rows[1].categoryRoot)
        assertTrue(st.rows[0].categoryRoot.isEmpty())
        assertTrue(st.rows[2].categoryRoot.isEmpty())
    }

    @Test
    fun hinted_rows_are_distinguishable_for_default_root_switch() {
        // 3A 的纯 JVM 侧：上层靠「hint != null」区分命中行，切默认根只改未命中行。
        // ViewModel 的 hitRowIndexes 行为由 check_boc_import.py 静态断言守护。
        val r = "2023-01-05,01:11:35,人民币,100.00,47493.37,结息,手机银行,----,----,**,----,----"
        val res = one(metaOf("0.00", "100.00", 1), r)
        assertTrue("errors=" + res.errors, res.ok)
        val idx = res.statement!!.hints.indices.filter { res.statement!!.hints[it] != null }
        assertEquals(listOf(0), idx)
        assertEquals("理财收益", res.statement!!.rows[idx[0]].categoryRoot)
    }

    @Test
    fun overlap_with_initial_date_is_pure_jvm_and_must_be_rejected() {
        assertTrue(BocStatementCodec.overlapsInitialDate(20251231, 20250801))
        assertFalse(BocStatementCodec.overlapsInitialDate(20250731, 20250801))
        assertFalse(BocStatementCodec.overlapsInitialDate(20251231, null))
        // 重叠时 B₀ 与 opening 必不相等：这是预览整批拒的依据。
        val b = 1000000L
        val deltaUntilStart = 50000L
        val deltaWholeYear = 80000L
        val b0 = BocStatementCodec.newInitialBalanceCents(b, deltaWholeYear)
        val opening = BocStatementCodec.newInitialBalanceCents(b, deltaUntilStart)
        assertTrue(b0 != opening)
    }

}
