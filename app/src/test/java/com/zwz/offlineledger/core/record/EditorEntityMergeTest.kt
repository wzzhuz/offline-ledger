package com.zwz.offlineledger.core.record

import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.model.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 第 164 批：编辑派生流水 MUST 原样保留 8 列关联。
 * 纯 JVM 直接构造 RecordEntity，不依赖 Room / Context。
 */
class EditorEntityMergeTest {

    /** 一条「什么关联都有」的返红包 INCOME，覆盖 8 列全非空。 */
    private fun fullyLinked(): RecordEntity = RecordEntity(
        id = 77L,
        type = RecordType.INCOME,
        amountCents = 2000L,
        categoryId = 12L,
        rootCategoryId = 10L,
        fromAccountId = null,
        toAccountId = 3L,
        timestamp = 1_700_000_000_000L,
        localDate = 20261206,
        yearMonth = 202612,
        note = "原备注",
        excludeFromStats = false,
        counterparty = "中石化",
        description = "加油红包",
        discountCents = null,
        feeCents = null,
        importSource = "TEXT_SHARE",
        sourceId = "abc-1",
        // 8 列关联：编辑后逐列 MUST 原样保留。
        linkedRecordId = 9L,
        currencyCode = "HKD",
        costCents = 1000L,
        costRecordId = 42L,
        costCategoryId = 13L,
        costRootCategoryId = 11L,
        paymentGroupId = "group-uuid-1",
        giftRecordId = 55L
    )

    private fun patch() = EditablePatch(
        id = 77L,
        type = RecordType.INCOME,
        amountCents = 2500L,
        categoryId = 99L,
        rootCategoryId = 90L,
        fromAccountId = null,
        toAccountId = 4L,
        timestamp = 1_700_086_400_000L,
        localDate = 20261207,
        yearMonth = 202612,
        note = "改了备注",
        excludeFromStats = true,
        counterparty = "改了对方",
        description = "改了描述",
        discountCents = 300L,
        feeCents = null,
        // 第 128 批来源两列仍可编辑
        importSource = "CSV",
        sourceId = "xyz-2"
    )

    @Test
    fun `01 编辑只改 18 列，8 列关联逐列不变`() {
        val before = fullyLinked()
        val after = EditorEntityMerge.applyEditable(before, patch())

        // —— 8 列关联 MUST 原样保留 ——
        assertEquals(before.linkedRecordId, after.linkedRecordId)
        assertEquals(before.currencyCode, after.currencyCode)
        assertEquals(before.costCents, after.costCents)
        assertEquals(before.costRecordId, after.costRecordId)
        assertEquals(before.costCategoryId, after.costCategoryId)
        assertEquals(before.costRootCategoryId, after.costRootCategoryId)
        assertEquals(before.paymentGroupId, after.paymentGroupId)
        assertEquals(before.giftRecordId, after.giftRecordId)

        // —— 18 个可编辑字段按 patch 更新 ——
        val p = patch()
        assertEquals(p.id, after.id)
        assertEquals(p.type, after.type)
        assertEquals(p.amountCents, after.amountCents)
        assertEquals(p.categoryId, after.categoryId)
        assertEquals(p.rootCategoryId, after.rootCategoryId)
        assertEquals(p.fromAccountId, after.fromAccountId)
        assertEquals(p.toAccountId, after.toAccountId)
        assertEquals(p.timestamp, after.timestamp)
        assertEquals(p.localDate, after.localDate)
        assertEquals(p.yearMonth, after.yearMonth)
        assertEquals(p.note, after.note)
        assertEquals(p.excludeFromStats, after.excludeFromStats)
        assertEquals(p.counterparty, after.counterparty)
        assertEquals(p.description, after.description)
        assertEquals(p.discountCents, after.discountCents)
        assertEquals(p.feeCents, after.feeCents)
        assertEquals(p.importSource, after.importSource)
        assertEquals(p.sourceId, after.sourceId)
    }

    @Test
    fun `02 退款 SETTLEMENT 的 linkedRecordId 与币种不变`() {
        val before = fullyLinked().copy(
            type = RecordType.SETTLEMENT,
            costCents = null, costRecordId = null,
            costCategoryId = null, costRootCategoryId = null,
            paymentGroupId = null, giftRecordId = null
        )
        val after = EditorEntityMerge.applyEditable(before, patch().copy(type = RecordType.SETTLEMENT))
        assertEquals(9L, after.linkedRecordId!!)
        assertEquals("HKD", after.currencyCode)
    }

    @Test
    fun `03 中奖返款成本四列不被抹成 null`() {
        val before = fullyLinked().copy(
            linkedRecordId = null, paymentGroupId = null, giftRecordId = null
        )
        val after = EditorEntityMerge.applyEditable(before, patch())
        assertEquals(1000L, after.costCents!!)
        assertEquals(42L, after.costRecordId!!)
        assertEquals(13L, after.costCategoryId!!)
        assertEquals(11L, after.costRootCategoryId!!)
    }

    @Test
    fun `04 权益抵扣 paymentGroupId 与返红包 giftRecordId 不散`() {
        val a = EditorEntityMerge.applyEditable(fullyLinked(), patch())
        assertEquals("group-uuid-1", a.paymentGroupId!!)
        assertEquals(55L, a.giftRecordId!!)
        val b = EditorEntityMerge.applyEditable(
            fullyLinked().copy(paymentGroupId = null, giftRecordId = null), patch()
        )
        assertNull(b.paymentGroupId)
        assertNull(b.giftRecordId)
    }

    @Test
    fun `05 新建态 fromNew 关联列本就为 null`() {
        val fresh = EditorEntityMerge.fromNew(patch().copy(id = 0L))
        assertEquals(0L, fresh.id)
        assertEquals(2500L, fresh.amountCents)
        assertEquals("CSV", fresh.importSource!!)
        assertNull(fresh.linkedRecordId)
        assertNull(fresh.costCents)
        assertNull(fresh.costRecordId)
        assertNull(fresh.paymentGroupId)
        assertNull(fresh.giftRecordId)
        // 新建不传 currencyCode → 用默认 CNY
        assertEquals("CNY", fresh.currencyCode)
    }

    @Test
    fun `06 EditablePatch 不含 8 列关联字段名`() {
        val names = EditablePatch::class.java.declaredFields.map { it.name }.toSet()
        val forbidden = listOf(
            "linkedRecordId", "currencyCode", "costCents", "costRecordId",
            "costCategoryId", "costRootCategoryId", "paymentGroupId", "giftRecordId"
        )
        forbidden.forEach { assertEquals(false, names.contains(it)) }
    }
}
