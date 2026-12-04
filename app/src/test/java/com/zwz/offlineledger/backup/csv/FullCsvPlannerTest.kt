package com.zwz.offlineledger.backup.csv

import com.zwz.offlineledger.backup.dto.BackupSchema
import com.zwz.offlineledger.core.PresetCategorySync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 第 142 批：稳定名行 -> BackupFile 的连续 id 与引用映射。 */
class FullCsvPlannerTest {

    private fun row(vararg pairs: Pair<String, String>): Map<String, String> =
        mapOf(*pairs)

    private fun samplePackage(): FullCsvPackage {
        val tables = mapOf(
            FullCsvCodec.ACCOUNTS to listOf(
                row(
                    "key" to "中国银行|7375", "name" to "中国银行", "cardLast4" to "7375",
                    "type" to "ASSET", "initialBalanceCents" to "100000",
                    "currencyCode" to "HKD", "includeInTotal" to "1"
                ),
                row(
                    "key" to "现金|", "name" to "现金", "cardLast4" to "",
                    "type" to "CASH", "initialBalanceCents" to "0", "currencyCode" to "CNY"
                )
            ),
            FullCsvCodec.CATEGORIES to listOf(
                row(
                    "key" to "EXPENSE|餐饮", "presetId" to "1", "name" to "餐饮",
                    "parentKey" to "", "type" to "EXPENSE", "level" to "0",
                    "iconName" to "tools-kitchen", "enabled" to "1"
                ),
                row(
                    "key" to "EXPENSE|餐饮|正餐", "presetId" to "1001", "name" to "正餐",
                    "parentKey" to "EXPENSE|餐饮", "type" to "EXPENSE", "level" to "1",
                    "iconName" to "", "enabled" to "1"
                ),
                row(
                    "key" to "EXPENSE|自定义", "presetId" to "", "name" to "自定义",
                    "parentKey" to "", "type" to "EXPENSE", "level" to "0",
                    "iconName" to "", "enabled" to "1"
                )
            ),
            FullCsvCodec.TAGS to listOf(
                row("key" to "家用", "name" to "家用", "sortOrder" to "1", "createdAt" to "1")
            ),
            FullCsvCodec.RECORDS to listOf(
                row(
                    "rowKey" to "r1", "type" to "EXPENSE", "amountCents" to "1500",
                    "accountKey" to "中国银行|7375", "categoryKey" to "EXPENSE|餐饮|正餐",
                    "rootKey" to "EXPENSE|餐饮", "note" to "午餐",
                    "timestamp" to "1764750136000", "localDate" to "20261203",
                    "yearMonth" to "202612", "currencyCode" to "HKD",
                    "tagKeys" to "家用", "discountCents" to "500",
                    "importSource" to "wechat", "sourceId" to "TX-1"
                ),
                row(
                    "rowKey" to "r2", "type" to "TRANSFER", "amountCents" to "2000",
                    "accountKey" to "中国银行|7375", "toAccountKey" to "现金|",
                    "timestamp" to "1764750200000", "localDate" to "20261203",
                    "yearMonth" to "202612", "currencyCode" to "CNY",
                    "linkedRowKey" to "r1"
                )
            ),
            FullCsvCodec.BUDGETS to listOf(
                row(
                    "key" to "b1", "name" to "餐饮预算", "scope" to "CATEGORY",
                    "categoryKey" to "EXPENSE|餐饮|正餐", "limitCents" to "50000"
                )
            ),
            FullCsvCodec.TEMPLATES to listOf(
                row(
                    "key" to "t1", "name" to "午餐模板", "type" to "EXPENSE",
                    "amountCents" to "1500", "accountKey" to "中国银行|7375",
                    "rootKey" to "EXPENSE|餐饮", "categoryKey" to "EXPENSE|餐饮|正餐"
                )
            ),
            FullCsvCodec.RECURRING_RULES to listOf(
                row(
                    "key" to "rr1", "name" to "房租", "type" to "EXPENSE",
                    "amountCents" to "300000", "accountKey" to "中国银行|7375",
                    "rootKey" to "EXPENSE|自定义", "cadence" to "MONTHLY",
                    "anchorLocalDate" to "20261201"
                )
            ),
            FullCsvCodec.ALIASES to listOf(
                row("pattern" to "中移动金融科技有限公司", "shortName" to "移动")
            )
        )
        return FullCsvCodec.decode(FullCsvCodec.encode(tables, 1764750136000L))
    }

    @Test
    fun `ids are compact and references resolve by stable keys`() {
        val file = FullCsvPlanner.toBackupFile(samplePackage())
        val p = file.payload
        assertEquals(1L, p.accounts[0].id)
        assertEquals(2L, p.accounts[1].id)
        assertEquals(100000L, p.accounts[0].initialBalanceCents)
        assertEquals("HKD", p.accounts[0].currencyCode)

        // 预制分类沿用清单固定 id，手工分类从下限起连续
        assertEquals(1L, p.categories[0].id)
        assertEquals(1001L, p.categories[1].id)
        assertEquals(1L, p.categories[1].parentId!!)
        assertEquals(
            PresetCategorySync.MANUAL_CATEGORY_ID_FLOOR,
            p.categories[2].id
        )

        val r1 = p.records[0]
        assertEquals(1L, r1.id)
        assertEquals(1L, r1.fromAccountId!!)
        assertNull(r1.toAccountId)
        assertEquals(1001L, r1.categoryId!!)
        assertEquals(1L, r1.rootCategoryId!!)
        assertEquals(1764750136000L, r1.timestamp)
        assertEquals(500L, r1.discountCents!!)
        assertEquals(listOf("家用"), r1.tagNames)
        assertEquals("wechat", r1.importSource)

        // 转账双账户 + linkedRowKey 只作包内键，映射成新库 id
        val r2 = p.records[1]
        assertEquals("TRANSFER", r2.type)
        assertEquals(1L, r2.fromAccountId!!)
        assertEquals(2L, r2.toAccountId!!)
        assertEquals(1L, r2.linkedRecordId!!)
    }

    @Test
    fun `budgets templates recurring rules and aliases are carried`() {
        val file = FullCsvPlanner.toBackupFile(samplePackage())
        val p = file.payload
        assertEquals(1001L, p.budgets[0].categoryId!!)
        assertEquals(1L, p.templates[0].fromAccountId!!)
        assertEquals(1001L, p.templates[0].categoryId!!)
        assertEquals(
            PresetCategorySync.MANUAL_CATEGORY_ID_FLOOR,
            p.recurringRules[0].rootCategoryId
        )
        assertEquals("移动", p.counterpartyAliases[0].shortName)
        assertTrue("规则 MUST NOT 随包迁移", p.ruleGroups.isEmpty())
        assertTrue("回收站 MUST NOT 随包迁移", p.trash.isEmpty())
        assertTrue("余额调整 MUST NOT 随包迁移", p.balanceAdjustments.isEmpty())
        assertEquals(BackupSchema.CURRENT, file.envelope.schemaVersion)
        assertEquals(2, file.envelope.counts.accounts)
        assertEquals(2, file.envelope.counts.records)
    }
}
