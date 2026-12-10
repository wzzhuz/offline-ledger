package com.zwz.offlineledger.backup

import com.zwz.offlineledger.backup.csv.BocStatementCodec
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
        assertEquals("其他", st.rows[0].categoryRoot)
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

    @Test
    fun source_key_is_stable_and_contains_balance() {
        val res = BocStatementCodec.parse(bytes(meta + header + "\n" + row + "\n"))
        val key = res.statement!!.sourceKeys[0]
        assertTrue(key.startsWith("20160505080808|999999|88888|转账支出"))
    }
}
