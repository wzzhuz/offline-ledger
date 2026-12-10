package com.zwz.offlineledger.backup

import com.zwz.offlineledger.backup.csv.BocTransferMatcher
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.model.AccountType
import com.zwz.offlineledger.data.model.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 修正 1 / 对齐 A：内部转账扫描配对，纯 JVM，零 Context / Room 实例。 */
class BocTransferMatcherTest {

    private fun acc(id: Long, name: String, last4: String?) = AccountEntity(
        id = id, name = name, type = AccountType.ASSET, cardLast4 = last4
    )

    private fun rec(
        id: Long,
        type: RecordType,
        amount: Long,
        date: Int,
        from: Long? = null,
        to: Long? = null,
        party: String = "",
        source: String? = "BOC"
    ) = RecordEntity(
        id = id,
        type = type,
        amountCents = amount,
        timestamp = 0L,
        localDate = date,
        yearMonth = date / 100,
        fromAccountId = from,
        toAccountId = to,
        counterparty = party,
        importSource = source,
        sourceId = "k$id"
    )

    private val accounts = listOf(acc(1L, "A卡", "6222"), acc(2L, "B卡", "1888"))

    @Test
    fun tail4_takes_longest_digit_run_and_masked_values_return_null() {
        assertEquals("1888", BocTransferMatcher.tail4("王某 · 6013820000001888 · 中国银行"))
        assertEquals("6222", BocTransferMatcher.tail4("某单位 · 6013820000006222 · 中国银行"))
        assertNull(BocTransferMatcher.tail4("---- · ** · ----"))
        assertNull(BocTransferMatcher.tail4("某单位"))
    }

    @Test
    fun two_accounts_imported_strong_match_goes_auto() {
        val records = listOf(
            rec(10, RecordType.EXPENSE, 50000, 20181230, from = 1L,
                party = "王某 · 6013820000001888 · 中国银行南京支行"),
            rec(20, RecordType.INCOME, 50000, 20181231, to = 2L,
                party = "李某 · 6013820000006222 · 中国银行南京支行")
        )
        val scan = BocTransferMatcher.scan(records, accounts)
        assertEquals(2, scan.scanned)
        assertEquals(1, scan.auto.size)
        assertTrue(scan.manual.isEmpty())
        assertEquals(0, scan.missingCounterpart)
        val p = scan.auto[0]
        assertEquals(10L, p.keepId)
        assertEquals(20L, p.removeId)
        assertEquals(1L, p.fromAccountId)
        assertEquals(2L, p.toAccountId)
        assertEquals("1888", p.cardTail4)
        assertTrue(p.strong)
    }

    @Test
    fun only_one_account_imported_reports_missing_counterpart_and_writes_nothing() {
        val records = listOf(
            rec(10, RecordType.EXPENSE, 50000, 20181230, from = 1L,
                party = "王某 · 6013820000001888 · 中国银行南京支行"),
            rec(11, RecordType.EXPENSE, 30000, 20181110, from = 1L,
                party = "王某 · 6013820000001888 · 中国银行南京支行"),
            rec(12, RecordType.EXPENSE, 20000, 20181010, from = 1L,
                party = "盒马网络科技有限公司 · ---- · ----")
        )
        val scan = BocTransferMatcher.scan(records, accounts)
        assertTrue(scan.auto.isEmpty())
        assertTrue(scan.manual.isEmpty())
        // 第三笔卡号脱敏，不算「缺对手流水」。
        assertEquals(2, scan.missingCounterpart)
    }

    @Test
    fun conflict_group_and_masked_card_are_manual_only() {
        val records = listOf(
            rec(10, RecordType.EXPENSE, 50000, 20181230, from = 1L,
                party = "王某 · 6013820000001888 · 中国银行"),
            rec(20, RecordType.INCOME, 50000, 20181230, to = 2L,
                party = "李某 · 6013820000006222 · 中国银行"),
            rec(21, RecordType.INCOME, 50000, 20181231, to = 2L,
                party = "李某 · 6013820000006222 · 中国银行"),
            rec(30, RecordType.EXPENSE, 9000, 20180901, from = 1L,
                party = "---- · ** · ----"),
            rec(31, RecordType.INCOME, 9000, 20180901, to = 2L,
                party = "---- · ** · ----")
        )
        val scan = BocTransferMatcher.scan(records, accounts)
        assertTrue(scan.auto.isEmpty())
        assertEquals(3, scan.manual.size)
    }

    @Test
    fun more_than_one_day_apart_is_not_a_candidate() {
        val records = listOf(
            rec(10, RecordType.EXPENSE, 50000, 20180101, from = 1L,
                party = "王某 · 6013820000001888 · 中国银行"),
            rec(20, RecordType.INCOME, 50000, 20180105, to = 2L,
                party = "李某 · 6013820000006222 · 中国银行")
        )
        val scan = BocTransferMatcher.scan(records, accounts)
        assertTrue(scan.auto.isEmpty())
        assertTrue(scan.manual.isEmpty())
        assertEquals(1, scan.missingCounterpart)
    }

    @Test
    fun rescan_after_pairing_is_idempotent() {
        val records = listOf(
            rec(10, RecordType.TRANSFER, 50000, 20181230, from = 1L, to = 2L,
                party = "王某 · 6013820000001888 · 中国银行"),
            rec(40, RecordType.EXPENSE, 12345, 20180701, from = 1L,
                party = "盒马 · ---- · ----", source = null)
        )
        val scan = BocTransferMatcher.scan(records, accounts)
        assertEquals(0, scan.scanned)
        assertTrue(scan.auto.isEmpty())
        assertTrue(scan.manual.isEmpty())
        assertEquals(0, scan.missingCounterpart)
    }

    @Test
    fun cross_year_files_are_matched_by_amount_not_by_batch() {
        val records = listOf(
            rec(10, RecordType.EXPENSE, 50000, 20241231, from = 1L,
                party = "王某 · 6013820000001888 · 中国银行"),
            rec(20, RecordType.INCOME, 50000, 20250101, to = 2L,
                party = "李某 · 6013820000006222 · 中国银行")
        )
        val scan = BocTransferMatcher.scan(records, accounts)
        assertEquals(1, scan.auto.size)
        assertEquals(20241231, scan.auto[0].expenseDate)
        assertEquals(20250101, scan.auto[0].incomeDate)
    }
}
