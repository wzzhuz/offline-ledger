package com.zwz.offlineledger.core.installment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 104 批：真机例子。
 * 分期 1000 元（5 × 200）+ 其他消费 380 → 一次性记账后信用卡余额 -1380 元。
 * 银行每月 5 日出账、11/14 消费 → 首期实际出现在 12/5 那期账单。
 * v0.2.82 按月份粗算会在 11 月就把首期算成已出，对账金额整整差一期。
 */
class InstallmentMathTest {

    /** 11/14 消费、每月 5 日出账 → 首期出账月自动推断为 202612。 */
    private fun plan(
        firstYm: Int = 202612,
        billingDay: Int = 5,
        id: String = "ip-test"
    ) = InstallmentPlan(
        id = id,
        recordId = 1L,
        accountId = 7L,
        amountCents = 138000L,
        perPeriodCents = 20000L,
        totalPeriods = 5,
        firstYearMonth = firstYm,
        currencyCode = "CNY",
        feeOrTailCents = 38000L,
        billingDayOfMonth = billingDay,
        createdAt = 1L
    )

    @Test
    fun firstPeriodNotYetDue_reconcileEqualsBankBill() {
        val p = plan()
        // 11/14：首期 12/5 未到，5 期全未到期 → 对账 -380（只有其他消费 380 上账单）
        assertEquals(20261205, InstallmentMath.periodBillingDate(p, 1))
        assertEquals(0, InstallmentMath.elapsedPeriods(p, 20261114))
        assertEquals(100000L, InstallmentMath.unbilledCents(p, 20261114))
        assertEquals(-38000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 20261114))
        // 12/5 首期出账 → 对账 -580，与银行账单一致
        assertEquals(1, InstallmentMath.elapsedPeriods(p, 20261205))
        assertEquals(-58000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 20261205))
    }

    @Test
    fun everyBillingDate_tracksBankBillAndRepayment() {
        val p = plan()
        // 每月 5 日出账、出账后还清当期：出账日对账 = 当期应还，还款后 = 0
        val dates = listOf(20261205, 20270105, 20270205, 20270305, 20270405)
        val balancesBeforeRepay = listOf(-138000L, -80000L, -60000L, -40000L, -20000L)
        dates.forEachIndexed { i, date ->
            assertEquals("第 ${i + 1} 期已出", i + 1, InstallmentMath.elapsedPeriods(p, date))
            assertEquals(
                "第 ${i + 1} 期出账日对账",
                if (i == 0) -58000L else -20000L,
                InstallmentMath.reconcileCents(balancesBeforeRepay[i], listOf(p), date)
            )
            val afterRepay = balancesBeforeRepay[i] + (if (i == 0) 58000L else 20000L)
            assertEquals(
                "第 ${i + 1} 期还款后对账归零",
                0L,
                InstallmentMath.reconcileCents(afterRepay, listOf(p), date)
            )
        }
        // 全部还清后未到期归零
        assertEquals(0L, InstallmentMath.unbilledCents(p, 20270405))
        assertEquals(0L, InstallmentMath.reconcileCents(0L, listOf(p), 20270405))
    }

    @Test
    fun inferFirstYearMonthAndShortMonths() {
        assertEquals(202612, InstallmentMath.inferFirstYearMonth(20261114, 5))
        assertEquals(202611, InstallmentMath.inferFirstYearMonth(20261103, 5))
        assertEquals(202701, InstallmentMath.inferFirstYearMonth(20261231, 5))
        assertEquals(12, InstallmentMath.monthsBetween(202601, 202701))
        assertEquals(202701, InstallmentMath.addMonths(202612, 1))
        assertEquals(202612, InstallmentMath.addMonths(202701, -1))
        // 账单日 28 在 2026 年 2 月 clamp 到 28，不产生非法日期
        val feb = plan(firstYm = 202602, billingDay = 28)
        assertEquals(20260228, InstallmentMath.periodBillingDate(feb, 1))
    }

    @Test
    fun settledPlanDropsUnbilled() {
        val settled = plan().copy(settled = true)
        assertEquals(0L, InstallmentMath.unbilledCents(settled, 20261205))
        assertEquals(5, InstallmentMath.elapsedPeriods(settled, 20261114))
        assertEquals(-138000L, InstallmentMath.reconcileCents(-138000L, listOf(settled), 20261205))
    }

    @Test
    fun multiplePlansSumUp() {
        val a = plan()
        val b = plan(id = "ip-test-2", firstYm = 202701).copy(
            perPeriodCents = 10000L, totalPeriods = 3, amountCents = 30000L,
            feeOrTailCents = 0L
        )
        // a 未到期 5×200 = 1000；b 首期 2027/1，11 月全未到期 3×100 = 300
        assertEquals(130000L, InstallmentMath.unbilledCents(a, 20261114) +
            InstallmentMath.unbilledCents(b, 20261114))
        assertEquals(-8000L, InstallmentMath.reconcileCents(-138000L, listOf(a, b), 20261114))
    }

    @Test
    fun feeOrTailIsKeptButNotUsedInReconcile() {
        val p = plan()
        assertEquals(38000L, p.amountCents - p.perPeriodCents * p.totalPeriods)
        assertEquals(38000L, p.feeOrTailCents)
        assertEquals(-38000L, InstallmentMath.reconcileCents(-138000L, listOf(p), 20261114))
    }

    /**
     * 第 105 批 2C：删除流水后计划 MUST NOT 留在 active（否则资产页对账金额虚高），
     * 也 MUST NOT 被物理删（回收站恢复后要原样回来）。
     */
    @Test
    fun installmentTrashMoveRestoreAndPurge() {
        val p = plan()
        val other = plan(id = "ip-other").copy(recordId = 2L)
        val today = 20261114

        // 删流水 1：active 只剩另一笔，未到期金额从 1000+1000 降到 1000 元
        val (active1, trashed1) = InstallmentTrash.moveToTrash(
            listOf(p, other), emptyList(), 1L
        )
        assertEquals(listOf(other.id), active1.map { it.id })
        assertEquals(listOf(p.id), trashed1.map { it.id })
        assertEquals(100000L, InstallmentMath.unbilledCents(other, today))
        assertEquals(0L, active1.filter { it.recordId == 1L }.sumOf {
            InstallmentMath.unbilledCents(it, today)
        })

        // 重复删同一笔 MUST NOT 把计划复制两份
        val (active1b, trashed1b) = InstallmentTrash.moveToTrash(active1, trashed1, 1L)
        assertEquals(active1.map { it.id }, active1b.map { it.id })
        assertEquals(1, trashed1b.size)

        // 从回收站恢复：计划原样回来，未到期金额恢复
        val (active2, trashed2) = InstallmentTrash.restoreFromTrash(active1, trashed1, 1L)
        assertEquals(setOf(p.id, other.id), active2.map { it.id }.toSet())
        assertTrue(trashed2.isEmpty())
        assertEquals(200000L, active2.sumOf { InstallmentMath.unbilledCents(it, today) })

        // 彻底清除单条回收站条目：配套计划一并丢弃，另一笔不受影响
        val (_, trashed3) = InstallmentTrash.moveToTrash(active2, emptyList(), 1L)
        val kept = InstallmentTrash.purge(trashed3, 1L)
        assertTrue(kept.isEmpty())

        // 账户被物理删除：两个列表里挂它的计划都清掉
        val (a4, t4) = InstallmentTrash.dropByAccount(
            listOf(p, other), listOf(p), 7L
        )
        assertTrue(a4.isEmpty())
        assertTrue(t4.isEmpty())
    }

    @Test
    fun codecRoundTripDirtyRowsAndLegacyElevenSegments() {
        val list = listOf(plan(), plan(id = "ip-test-2", firstYm = 202701))
        val back = InstallmentCodec.decode(InstallmentCodec.encode(list))
        assertEquals(2, back.size)
        assertEquals(list.map { it.id }, back.map { it.id })
        assertTrue(back.all { it.billingDayOfMonth == 5 && !it.settled })
        // 脏行（段数不足）一律剔除
        assertEquals(2, InstallmentCodec.decode("bad-line\u0002" + InstallmentCodec.encode(list)).size)
        // 非法账单日 / 期数被 normalize 剔除
        assertEquals(0, InstallmentCodec.decode(InstallmentCodec.encode(
            listOf(plan().copy(billingDayOfMonth = 31))
        )).size)
        assertEquals(0, InstallmentCodec.decode(InstallmentCodec.encode(
            listOf(plan().copy(totalPeriods = 1))
        )).size)
        // 第 103 批旧串只有 11 段（无账单日）→ 解码后按 1 日兼容
        val legacy = "ip-old\u00011\u00017\u0001138000\u000120000\u00015\u0001202612\u0001CNY" +
            "\u000138000\u00010\u00011"
        val decoded = InstallmentCodec.decode(legacy)
        assertEquals(1, decoded.size)
        assertEquals(1, decoded[0].billingDayOfMonth)
        assertEquals(20261201, InstallmentMath.periodBillingDate(decoded[0], 1))
    }

    // ---- 第 106 批：完成判定 = settled || remaining<=0 ----

    @Test
    fun isCompletedTreatsSettledAndRunOut() {
        val p = plan()
        // 未到期、未结清 → 进行中
        assertEquals(false, InstallmentMath.isCompleted(p, 20261114))
        // 自然走完最后一期但没点结清 → 仍 MUST 算完成
        assertEquals(false, p.settled)
        assertEquals(0, InstallmentMath.remainingPeriods(p, 20270405))
        assertEquals(true, InstallmentMath.isCompleted(p, 20270405))
        // 手工提前结清 → 立刻完成
        assertEquals(true, InstallmentMath.isCompleted(p.copy(settled = true), 20261206))
        assertEquals(0L, InstallmentMath.unbilledCents(p.copy(settled = true), 20261206))
    }

    @Test
    fun pruneCompletedKeepsActive() {
        val active = plan(id = "ip-active")
        val settled = plan(id = "ip-settled").copy(settled = true)
        val runOut = plan(id = "ip-runout", firstYm = 202501)
        val list = listOf(active, settled, runOut)
        // 20261205：active 还剩 4 期；settled / runOut 都已完成
        val kept = InstallmentCodec.pruneCompleted(list, 20261205)
        assertEquals(1, kept.size)
        assertEquals("ip-active", kept[0].id)
        // 清理 MUST NOT 改变对账金额（已完成计划未到期恒为 0）
        assertEquals(
            InstallmentMath.reconcileCents(-138000L, list, 20261205),
            InstallmentMath.reconcileCents(-138000L, kept, 20261205)
        )
        assertEquals(80000L, InstallmentMath.unbilledCents(kept[0], 20261205))
        // 编码往返后仍只剩活跃笔
        assertEquals(1, InstallmentCodec.decode(InstallmentCodec.encode(kept)).size)
    }
}
