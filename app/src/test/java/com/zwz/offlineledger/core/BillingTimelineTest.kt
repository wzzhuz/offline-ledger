package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.BillingPeriodOverride
import com.zwz.offlineledger.core.billing.BillingSegment
import com.zwz.offlineledger.core.billing.BillingTimeline
import com.zwz.offlineledger.core.billing.BillingTimelineCodec
import com.zwz.offlineledger.core.billing.RepaymentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第 117 批：账单规则时间线，纯 JVM。
 * 使用者场景：银行从某个账单月起调整出账日 / 还款日，历史期必须用当时的规则。
 */
class BillingTimelineTest {

    private val old = BillingCycleConfig(billingDay = 1)
    private val now = BillingCycleConfig(billingDay = 12)

    /** 原 1 日；自 2026-09 账单起改为 12 日。 */
    private fun changed(): BillingTimeline = BillingTimeline(
        currentFromYm = 202609,
        segments = listOf(BillingSegment(190001, old))
    )

    @Test
    fun config_for_selects_segment_by_billing_month() {
        val t = changed()
        assertEquals(old, BillingCycle.configFor(t, now, 202608))
        assertNotEquals(old, BillingCycle.configFor(t, now, 202609))
        assertEquals(now, BillingCycle.configFor(t, now, 202609))
        assertEquals(now, BillingCycle.configFor(t, now, 202701))
        // 早于所有段 → 用第一段（初始规则一直有效）
        assertEquals(old, BillingCycle.configFor(t, now, 199901))
    }

    @Test
    fun empty_timeline_is_exactly_v0_2_95_history() {
        val empty = BillingTimeline()
        assertTrue(empty.isEmpty)
        assertEquals(
            BillingCycle.history(now, 202612, 24),
            BillingCycle.periodsFromTimeline(now, empty, 202612, 24)
        )
        assertEquals(
            BillingCycle.history(old, 202612, 24),
            BillingCycle.periodsFromTimeline(old, empty, 202612, 24)
        )
    }

    /** 核心场景：8 月仍旧规则 7/02–8/01；9 月跨段自动拉长成过渡期 8/02–9/12。 */
    @Test
    fun change_day_from_sept_keeps_august_and_creates_continuous_transition() {
        val periods = BillingCycle.periodsFromTimeline(now, changed(), 202612, 8)
        val byYm = periods.associateBy { it.yearMonth }
        assertEquals(20260702, byYm[202608]!!.fromLocalDate)
        assertEquals(20260801, byYm[202608]!!.toLocalDate)
        assertEquals("旧规则 · 1 日", byYm[202608]!!.ruleLabel)
        assertEquals(20260802, byYm[202609]!!.fromLocalDate)
        assertEquals(20260912, byYm[202609]!!.toLocalDate)
        assertEquals("当前规则 · 12 日", byYm[202609]!!.ruleLabel)
        assertEquals(20260913, byYm[202610]!!.fromLocalDate)
        assertEquals(20261012, byYm[202610]!!.toLocalDate)
    }

    /** 跨段 MUST 首尾相接：任意相邻两期 上期 to + 1 == 本期 from，不漏不重。 */
    @Test
    fun periods_are_continuous_across_the_change() {
        val periods = BillingCycle.periodsFromTimeline(now, changed(), 202612, 24)
        val oldestFirst = periods.asReversed()
        for (i in 0 until oldestFirst.size - 1) {
            assertEquals(
                "期 ${oldestFirst[i + 1].yearMonth} 起点断裂",
                BillingCycle.plusDays(oldestFirst[i].toLocalDate, 1),
                oldestFirst[i + 1].fromLocalDate
            )
            assertTrue(BillingCycle.isContinuous(oldestFirst[i], oldestFirst[i + 1]))
        }
    }

    /** 一笔交易在 24 期内恰好落一期（跨段不漏不重）。 */
    @Test
    fun each_timestamp_falls_into_exactly_one_period() {
        val periods = BillingCycle.periodsFromTimeline(now, changed(), 202612, 24)
        val stamps = listOf(20260801, 20260802, 20260912, 20260913, 20261012)
            .map { BillingCycle.epochMillis(it, 12, 0) }
        stamps.forEach { ts ->
            val ld = java.time.Instant.ofEpochMilli(ts)
                .atZone(com.zwz.offlineledger.core.time.LedgerClock.zoneId)
                .let { it.year * 10000 + it.monthValue * 100 + it.dayOfMonth }
            assertEquals(1, periods.count { it.contains(ld, ts) })
        }
    }

    /** 还款日变更只改 dueLabel，不改区间（金额口径不受影响）。 */
    @Test
    fun repayment_change_does_not_move_the_range() {
        val oldRepay = BillingCycleConfig(
            billingDay = 1, repaymentMode = RepaymentMode.AFTER_BILLING, repaymentValue = 8
        )
        val newRepay = BillingCycleConfig(
            billingDay = 1, repaymentMode = RepaymentMode.FIXED_DAY, repaymentValue = 9
        )
        val t = BillingTimeline(
            currentFromYm = 202609,
            segments = listOf(BillingSegment(190001, oldRepay))
        )
        val p = BillingCycle.periodsFromTimeline(newRepay, t, 202612, 6)
            .associateBy { it.yearMonth }
        assertEquals(20260801, p[202608]!!.toLocalDate)
        assertEquals(20260901, p[202609]!!.toLocalDate)
        // 8 月仍旧规则「账单日后 8 天」→ 8/09；9 月起新规则「每月 9 日」→ 9/09。
        assertEquals(20260809, p[202608]!!.dueLocalDate)
        assertEquals(20260909, p[202609]!!.dueLocalDate)
    }

    /** 逐期区间覆盖只改起止，MUST 标 overridden、MUST 忽略日切、MUST NOT 改金额。 */
    @Test
    fun override_changes_only_dates_and_disables_cutoff() {
        val withCutoff = now.copy(cutoffHour = 23)
        val t = BillingTimeline(
            currentFromYm = 202609,
            segments = listOf(BillingSegment(190001, old)),
            overrides = listOf(BillingPeriodOverride(202609, 20260802, 20260910))
        )
        val p = BillingCycle.periodsFromTimeline(withCutoff, t, 202612, 6)
            .first { it.yearMonth == 202609 }
        assertEquals(20260802, p.fromLocalDate)
        assertEquals(20260910, p.toLocalDate)
        assertTrue(p.overridden)
        assertNull(p.cutoffHour)
        assertNull(p.toEpochMilli)
        assertEquals("过渡期 · 区间手动覆盖", p.ruleLabel)
        // 覆盖后下一期起点跟着覆盖后的 to 走，仍然连续
        val next = BillingCycle.periodsFromTimeline(withCutoff, t, 202612, 6)
            .first { it.yearMonth == 202610 }
        assertEquals(20260911, next.fromLocalDate)
    }

    /** 日切 + 时间线可叠加：跨段仍按上期实际 to 的 h:00 作半开起点。 */
    @Test
    fun cutoff_still_works_with_timeline() {
        val t = changed()
        val p = BillingCycle.periodsFromTimeline(
            now.copy(cutoffHour = 23), t, 202612, 6
        ).first { it.yearMonth == 202610 }
        assertEquals(23, p.cutoffHour)
        assertEquals(20260912, p.queryFromLocalDate)
        assertTrue(p.contains(20261012, BillingCycle.epochMillis(20261012, 22, 0)))
        assertFalse(p.contains(20261012, BillingCycle.epochMillis(20261012, 23, 30)))
    }

    @Test
    fun codec_round_trips_and_drops_dirty_rows() {
        val t = BillingTimeline(
            currentFromYm = 202609,
            segments = listOf(
                BillingSegment(190001, old),
                BillingSegment(202601, old.copy(cutoffHour = 23))
            ),
            overrides = listOf(BillingPeriodOverride(202609, 20260802, 20260912))
        )
        val back = BillingTimelineCodec.decode(BillingTimelineCodec.encode(t))
        assertEquals(t.currentFromYm, back.currentFromYm)
        assertEquals(2, back.segments.size)
        assertEquals(23, back.segments[1].config.cutoffHour)
        assertEquals(1, back.overrides.size)
        assertEquals(20260802, back.overrides[0].fromLocalDate)
        // 非法年月 / 非法日期 / from>to 一律剔除
        val dirty = BillingTimeline(
            currentFromYm = 999999,
            segments = listOf(BillingSegment(202613, old)),
            overrides = listOf(BillingPeriodOverride(202609, 20260920, 20260901))
        )
        val cleaned = BillingTimelineCodec.normalize(dirty)
        assertNull(cleaned.currentFromYm)
        assertTrue(cleaned.segments.isEmpty())
        assertTrue(cleaned.overrides.isEmpty())
        assertEquals(BillingTimeline(), BillingTimelineCodec.decode(null))
        assertEquals(BillingTimeline(), BillingTimelineCodec.decode(""))
    }

    @Test
    fun segments_are_sorted_and_deduplicated_by_effective_month() {
        val t = BillingTimeline(
            currentFromYm = 202609,
            segments = listOf(
                BillingSegment(202601, now.copy(billingDay = 5)),
                BillingSegment(190001, old),
                BillingSegment(202601, now.copy(billingDay = 7))
            )
        )
        val n = BillingTimelineCodec.normalize(t)
        assertEquals(listOf(190001, 202601), n.segments.map { it.effectiveFromYm })
        assertEquals(7, n.segments[1].config.billingDay)
    }
}
