package com.zwz.offlineledger.core.record

import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.model.RecordType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 第 164 批：编辑派生流水 MUST 原样保留非编辑列。
 * 第 198 批：5 个关联列收编进统一关联表，主表零关联列；
 * 这里只锁 existing.copy 未列出的其余列（成本快照 / 币种）不丢。
 */
class EditorEntityMergeTest {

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
        currencyCode = "HKD",
        costCents = 1000L,
        costCategoryId = 13L,
        costRootCategoryId = 11L,
        principalCents = null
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
        importSource = "CSV",
        sourceId = "xyz-2"
    )

    @Test
    fun `01 编辑只改可编辑列 其余列逐列不变`() {
        val before = fullyLinked()
        val after = EditorEntityMerge.applyEditable(before, patch())
        assertEquals(before.currencyCode, after.currencyCode)
        assertEquals(before.costCents, after.costCents)
        assertEquals(before.costCategoryId, after.costCategoryId)
        assertEquals(before.costRootCategoryId, after.costRootCategoryId)
        val p = patch()
        assertEquals(p.id, after.id)
        assertEquals(p.type, after.type)
        assertEquals(p.amountCents, after.amountCents)
        assertEquals(p.categoryId, after.categoryId)
        assertEquals(p.rootCategoryId, after.rootCategoryId)
        assertEquals(p.timestamp, after.timestamp)
        assertEquals(p.localDate, after.localDate)
        assertEquals(p.note, after.note)
        assertEquals(p.excludeFromStats, after.excludeFromStats)
        assertEquals(p.counterparty, after.counterparty)
        assertEquals(p.description, after.description)
        assertEquals(p.discountCents, after.discountCents)
        assertEquals(p.importSource, after.importSource)
        assertEquals(p.sourceId, after.sourceId)
    }

    @Test
    fun `02 SETTLEMENT 币种不变`() {
        val before = fullyLinked().copy(type = RecordType.SETTLEMENT)
        val after = EditorEntityMerge.applyEditable(before, patch().copy(type = RecordType.SETTLEMENT))
        assertEquals("HKD", after.currencyCode)
    }

    @Test
    fun `03 中奖返款成本快照三列不被抹成 null`() {
        val after = EditorEntityMerge.applyEditable(fullyLinked(), patch())
        assertEquals(1000L, after.costCents!!)
        assertEquals(13L, after.costCategoryId!!)
        assertEquals(11L, after.costRootCategoryId!!)
    }

    @Test
    fun `04 新建态 fromNew 非编辑列为默认`() {
        val fresh = EditorEntityMerge.fromNew(patch().copy(id = 0L))
        assertEquals(0L, fresh.id)
        assertEquals(2500L, fresh.amountCents)
        assertEquals("CSV", fresh.importSource!!)
        assertEquals("CNY", fresh.currencyCode)
    }

    @Test
    fun `05 EditablePatch 不含 5 个旧关联字段名`() {
        val names = EditablePatch::class.java.declaredFields.map { it.name }.toSet()
        listOf("linkedRecordId", "costRecordId", "paymentGroupId",
               "giftRecordId", "linkedInvestmentId").forEach {
            assertEquals(false, names.contains(it))
        }
    }
}
