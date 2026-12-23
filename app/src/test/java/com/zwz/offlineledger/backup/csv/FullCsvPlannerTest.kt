package com.zwz.offlineledger.backup.csv

import com.zwz.offlineledger.backup.dto.BackupSchema
import com.zwz.offlineledger.core.PresetCategorySync
import com.zwz.offlineledger.engine.CostNet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 第 142 批：稳定名行 -> BackupFile 的连续 id 与引用映射。 */
class FullCsvPlannerTest {

    private fun row(vararg pairs: Pair<String, String>): Map<String, String> =
        mapOf(*pairs)

    /**
     * 第 198 批：构造 VERSION=1 旧包（records 表头含旧 5 个关联列、无关联网段），
     * 让 FullCsvPlanner.buildLinks 走「旧格式一次性转换」分支，真测迁移通道。
     */
    private fun legacyEncode(
        tables: Map<String, List<Map<String, String>>>, exportedAt: Long
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val mf = buildString {
                append("format=").append(FullCsvCodec.FORMAT).append('\n')
                append("version=1\n")
                append("exportedAt=").append(exportedAt).append('\n')
                FullCsvCodec.SCHEMAS.keys.forEach { t ->
                    if (t != FullCsvCodec.LINK_GROUPS && t != FullCsvCodec.LINK_MEMBERS)
                        append(t).append('=').append(tables[t]?.size ?: 0).append('\n')
                }
                append("icons=0\n")
                append("notIncluded=").append(FullCsvCodec.NOT_INCLUDED).append('\n')
            }
            zip.putNextEntry(ZipEntry(FullCsvCodec.MANIFEST))
            zip.write(mf.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            FullCsvCodec.SCHEMAS.forEach { (name, header) ->
                if (name == FullCsvCodec.LINK_GROUPS ||
                    name == FullCsvCodec.LINK_MEMBERS) return@forEach
                val h = if (name == FullCsvCodec.RECORDS) header + listOf(
                    "linkedRowKey", "costRowKey", "paymentGroupId",
                    "giftRowKey", "linkedInvestmentRowKey"
                ) else header
                zip.putNextEntry(ZipEntry(name))
                zip.write(FullCsvCodec.encodeTable(h, tables[name] ?: emptyList()))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun legacyPackage(
        tables: Map<String, List<Map<String, String>>>
    ): FullCsvPackage = FullCsvCodec.decode(legacyEncode(tables, 1764750136000L))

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
        return legacyPackage(tables)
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
        // 第 198 批：旧 linkedRowKey 转成统一关联组，主表零关联列。
        assertTrue(p.linkGroups.any { it.kind == "SETTLEMENT_ORIGINAL" })
        assertTrue(p.linkMembers.any { it.role == "SETTLEMENT" })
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

    /** 第 150 批：返款四列经全量 CSV 往返不丢，净结果仍按快照派生。 */
    @Test
    fun `prize return four columns survive full CSV rebuild`() {
        val tables = mapOf(
            FullCsvCodec.ACCOUNTS to listOf(
                row("key" to "A", "name" to "A", "type" to "ASSET",
                    "initialBalanceCents" to "0", "currencyCode" to "CNY")
            ),
            FullCsvCodec.CATEGORIES to listOf(
                row("key" to "EXPENSE|彩票", "presetId" to "1", "name" to "彩票",
                    "type" to "EXPENSE", "level" to "0", "enabled" to "1")
            ),
            FullCsvCodec.RECORDS to listOf(
                row(
                    "rowKey" to "r1", "type" to "EXPENSE", "amountCents" to "1000",
                    "accountKey" to "A", "rootKey" to "EXPENSE|彩票",
                    "timestamp" to "1", "localDate" to "20261201", "yearMonth" to "202612"
                ),
                row(
                    "rowKey" to "r2", "type" to "INCOME", "amountCents" to "500",
                    "toAccountKey" to "A", "timestamp" to "2",
                    "localDate" to "20261205", "yearMonth" to "202612",
                    "costCents" to "1000", "costRowKey" to "r1",
                    "costCategoryKey" to "EXPENSE|彩票", "costRootKey" to "EXPENSE|彩票"
                )
            )
        )
        val file = FullCsvPlanner.toBackupFile(legacyPackage(tables))
        val prize = file.payload.records.first { it.type == "INCOME" }
        assertEquals(1000L, prize.costCents)
        assertEquals(1L, prize.costCategoryId)
        assertEquals(1L, prize.costRootCategoryId)
        // 第 198 批：旧 costRowKey 转成 PRIZE_RETURN 关联组。
        assertTrue(file.payload.linkGroups.any { it.kind == "PRIZE_RETURN" })
        assertTrue(file.payload.linkMembers.any { it.role == "PRIZE_INCOME" && it.recordId == 2L })
        // 中奖 5 / 成本 10：收入不显示负数，净支出 5
        assertEquals(0L, CostNet.incomeDisplay(prize.amountCents, prize.amountCents, 1000L))
        assertEquals(500L, CostNet.netExpense(prize.amountCents, 1000L))
    }

}
