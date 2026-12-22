package com.zwz.offlineledger.backup.csv

import com.zwz.offlineledger.backup.dto.BackupAccount
import com.zwz.offlineledger.backup.dto.BackupAlias
import com.zwz.offlineledger.backup.dto.BackupBudget
import com.zwz.offlineledger.backup.dto.BackupCategory
import com.zwz.offlineledger.backup.dto.BackupCounts
import com.zwz.offlineledger.backup.dto.BackupEnvelope
import com.zwz.offlineledger.backup.dto.BackupFile
import com.zwz.offlineledger.backup.dto.BackupPayload
import com.zwz.offlineledger.backup.dto.BackupRecord
import com.zwz.offlineledger.backup.dto.BackupRecurringRule
import com.zwz.offlineledger.backup.dto.BackupSchema
import com.zwz.offlineledger.backup.dto.BackupTag
import com.zwz.offlineledger.backup.dto.BackupTemplate
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.PresetCategorySync

/**
 * 第 142 批：把「不带 id 的全量 CSV 包」翻译成现有加密备份 DTO。
 *
 * 这样重建可以整条复用 importBackup 久经考验的「单事务全量替换 +
 * defer_foreign_keys + parentId 拓扑 + foreign_key_check + 重算余额」，
 * 不新开第二套写库路径。分配规则：
 * - 账户 / 标签 / 流水 / 预算 / 模板 / 周期规则：各自从 1 连续；
 * - 分类：预制行沿用清单固定 presetId（保住 isPresetCategoryId 语义），
 *   手工行从 MANUAL_CATEGORY_ID_FLOOR 起连续；
 * - 所有跨表引用靠包内稳定键映射，rowKey 只活在包内，MUST NOT 写回数据库 id。
 */
object FullCsvPlanner {

    fun toBackupFile(pkg: FullCsvPackage): BackupFile {
        val t = pkg.tables
        val accounts = buildAccounts(t)
        val categories = buildCategories(t)
        val tags = buildTags(t)
        val records = buildRecords(t, accounts.ids, categories.ids, tags.names)
        val budgets = buildBudgets(t, categories.ids)
        val templates = buildTemplates(t, accounts.ids, categories.ids)
        val recurringRules = buildRecurringRules(t, accounts.ids, categories.ids)
        val aliases = (t[FullCsvCodec.ALIASES] ?: emptyList()).map { r ->
            BackupAlias(r["pattern"].orEmpty(), r["shortName"].orEmpty())
        }.filter { it.pattern.isNotBlank() }
        return BackupFile(
            envelope = BackupEnvelope(
                schemaVersion = BackupSchema.CURRENT,
                exportedAtEpochMilli = pkg.exportedAt,
                currencyCode = LedgerCurrency.DEFAULT,
                counts = BackupCounts(
                    accounts = accounts.rows.size,
                    categories = categories.rows.size,
                    records = records.size,
                    templates = templates.size,
                    recurringRules = recurringRules.size,
                    budgets = budgets.size
                )
            ),
            payload = BackupPayload(
                accounts = accounts.rows,
                categories = categories.rows,
                records = records,
                tags = tags.rows,
                budgets = budgets,
                templates = templates,
                recurringRules = recurringRules,
                counterpartyAliases = aliases
            )
        )
    }

    private data class AccountBuild(val rows: List<BackupAccount>, val ids: Map<String, Long>)
    private data class CategoryBuild(val rows: List<BackupCategory>, val ids: Map<String, Long>)
    private data class TagBuild(val rows: List<BackupTag>, val names: Map<String, String>)

    private fun buildAccounts(t: Map<String, List<Map<String, String>>>): AccountBuild {
        val ids = LinkedHashMap<String, Long>()
        val rows = (t[FullCsvCodec.ACCOUNTS] ?: emptyList()).mapIndexed { i, r ->
            val id = (i + 1).toLong()
            val key = r["key"].orEmpty()
            require(key.isNotBlank() && key !in ids) { "accounts.csv 的 key 为空或重复：$key" }
            ids[key] = id
            BackupAccount(
                id = id,
                name = r["name"].orEmpty(),
                type = r["type"].orEmpty(),
                initialBalanceCents = r.long("initialBalanceCents"),
                // 派生列，importBackup 末尾 rebuildAllBalancesInternal() 会覆盖。
                balanceCents = r.long("initialBalanceCents"),
                currencyCode = r["currencyCode"].orEmpty().ifBlank { LedgerCurrency.DEFAULT },
                creditLimitCents = r.nullableLong("creditLimitCents"),
                includeInTotal = r.bool("includeInTotal", true),
                isArchived = r.bool("isArchived", false),
                sortOrder = r.int("sortOrder"),
                cardLast4 = r.blankAsNull("cardLast4"),
                quickOrder = r.int("quickOrder"),
                cardKind = r.blankAsNull("cardKind"),
                billingDay = r.nullableInt("billingDay"),
                repaymentMode = r.blankAsNull("repaymentMode"),
                repaymentValue = r.nullableInt("repaymentValue"),
                billingDayIncluded = r.bool("billingDayIncluded", true),
                billingCycleEnabled = r.bool("billingCycleEnabled", false),
                billingCutoffHour = r.nullableInt("billingCutoffHour"),
                billingCycleTimelineRaw = r.blankAsNull("billingCycleTimelineRaw"),
                iconRef = r.blankAsNull("iconRef"),
                initialBalanceDate = r.nullableInt("initialBalanceDate"),
                settlementTail4 = r.blankAsNull("settlementTail4"),
                investmentMatchWords = r.blankAsNull("investmentMatchWords")
            )
        }
        return AccountBuild(rows, ids)
    }

    private fun buildCategories(t: Map<String, List<Map<String, String>>>): CategoryBuild {
        val src = t[FullCsvCodec.CATEGORIES] ?: emptyList()
        val ids = LinkedHashMap<String, Long>()
        var manualSeq = PresetCategorySync.MANUAL_CATEGORY_ID_FLOOR
        src.forEach { r ->
            val key = r["key"].orEmpty()
            require(key.isNotBlank() && key !in ids) { "categories.csv 的 key 为空或重复：$key" }
            ids[key] = r.nullableLong("presetId") ?: manualSeq++
        }
        val rows = src.map { r ->
            val parentKey = r["parentKey"].orEmpty()
            val parentId = if (parentKey.isBlank()) null else {
                ids[parentKey] ?: throw IllegalArgumentException(
                    "categories.csv 的 parentKey 找不到父分类：$parentKey"
                )
            }
            BackupCategory(
                id = ids.getValue(r["key"].orEmpty()),
                name = r["name"].orEmpty(),
                type = r["type"].orEmpty(),
                parentId = parentId,
                level = r.int("level"),
                iconName = r["iconName"].orEmpty(),
                colorHex = r["colorHex"].orEmpty().ifBlank { "#888888" },
                sortOrder = r.int("sortOrder"),
                isArchived = r.bool("isArchived", false),
                enabled = r.bool("enabled", true)
            )
        }
        return CategoryBuild(rows, ids)
    }

    private fun buildTags(t: Map<String, List<Map<String, String>>>): TagBuild {
        val names = LinkedHashMap<String, String>()
        val rows = (t[FullCsvCodec.TAGS] ?: emptyList()).mapIndexed { i, r ->
            val key = r["key"].orEmpty()
            require(key.isNotBlank() && key !in names) { "tags.csv 的 key 为空或重复：$key" }
            names[key] = r["name"].orEmpty()
            BackupTag(
                id = (i + 1).toLong(),
                name = r["name"].orEmpty(),
                sortOrder = r.int("sortOrder"),
                isArchived = r.bool("isArchived", false),
                createdAt = r.long("createdAt")
            )
        }
        return TagBuild(rows, names)
    }

    private fun buildRecords(
        t: Map<String, List<Map<String, String>>>,
        accountIds: Map<String, Long>,
        categoryIds: Map<String, Long>,
        tagNames: Map<String, String>
    ): List<BackupRecord> {
        val src = t[FullCsvCodec.RECORDS] ?: emptyList()
        val rowIds = LinkedHashMap<String, Long>()
        src.forEachIndexed { i, r ->
            val k = r["rowKey"].orEmpty()
            require(k.isNotBlank() && k !in rowIds) { "records.csv 的 rowKey 为空或重复：$k" }
            rowIds[k] = (i + 1).toLong()
        }
        fun idOf(map: Map<String, Long>, key: String?): Long? =
            key?.takeIf { it.isNotBlank() }?.let { map[it] }
        return src.mapIndexed { i, r ->
            val rootId = idOf(categoryIds, r["rootKey"])
            val childId = idOf(categoryIds, r["categoryKey"])
            val linked = r["linkedRowKey"].orEmpty()
            BackupRecord(
                id = (i + 1).toLong(),
                type = r["type"].orEmpty(),
                amountCents = r.long("amountCents"),
                categoryId = childId ?: rootId,
                rootCategoryId = rootId,
                fromAccountId = idOf(accountIds, r["accountKey"]),
                toAccountId = idOf(accountIds, r["toAccountKey"]),
                timestamp = r.long("timestamp"),
                localDate = r.int("localDate"),
                yearMonth = r.int("yearMonth"),
                note = r["note"].orEmpty(),
                excludeFromStats = r.bool("excludeFromStats", false),
                linkedRecordId = if (linked.isBlank()) null else rowIds[linked],
                currencyCode = r["currencyCode"].orEmpty().ifBlank { LedgerCurrency.DEFAULT },
                counterparty = r["counterparty"].orEmpty(),
                importSource = r.blankAsNull("importSource"),
                sourceId = r.blankAsNull("sourceId"),
                description = r["description"].orEmpty(),
                discountCents = r.nullableLong("discountCents"),
                feeCents = r.nullableLong("feeCents"),
                tagNames = r["tagKeys"].orEmpty().split('|')
                    .mapNotNull { tagNames[it] }
                    .filter { it.isNotBlank() }
                    .distinct(),
                costCents = r.nullableLong("costCents"),
                costRecordId = if (r["costRowKey"].isNullOrBlank()) null
                    else rowIds[r["costRowKey"]],
                costCategoryId = idOf(categoryIds, r["costCategoryKey"]),
                costRootCategoryId = idOf(categoryIds, r["costRootKey"]),
                paymentGroupId = r.blankAsNull("paymentGroupId"),
                giftRecordId = if (r["giftRowKey"].isNullOrBlank()) null
                    else rowIds[r["giftRowKey"]],
                principalCents = r.nullableLong("principalCents"),
                linkedInvestmentId = if (r["linkedInvestmentRowKey"].isNullOrBlank()) null
                    else rowIds[r["linkedInvestmentRowKey"]]
            )
        }
    }

    private fun buildBudgets(
        t: Map<String, List<Map<String, String>>>,
        categoryIds: Map<String, Long>
    ): List<BackupBudget> = (t[FullCsvCodec.BUDGETS] ?: emptyList()).mapIndexed { i, r ->
        BackupBudget(
            id = (i + 1).toLong(),
            name = r["name"].orEmpty(),
            scope = r["scope"].orEmpty(),
            categoryId = r["categoryKey"]?.takeIf { it.isNotBlank() }?.let { categoryIds[it] },
            limitCents = r.long("limitCents"),
            sortOrder = r.int("sortOrder"),
            isArchived = r.bool("isArchived", false),
            createdAt = r.long("createdAt")
        )
    }

    private fun buildTemplates(
        t: Map<String, List<Map<String, String>>>,
        accountIds: Map<String, Long>,
        categoryIds: Map<String, Long>
    ): List<BackupTemplate> = (t[FullCsvCodec.TEMPLATES] ?: emptyList()).mapIndexed { i, r ->
        val rootId = r["rootKey"]?.takeIf { it.isNotBlank() }?.let { categoryIds[it] }
        val childId = r["categoryKey"]?.takeIf { it.isNotBlank() }?.let { categoryIds[it] }
        BackupTemplate(
            id = (i + 1).toLong(),
            name = r["name"].orEmpty(),
            type = r["type"].orEmpty(),
            amountCents = r.long("amountCents"),
            categoryId = childId ?: rootId,
            rootCategoryId = rootId,
            fromAccountId = r["accountKey"]?.takeIf { it.isNotBlank() }?.let { accountIds[it] },
            toAccountId = r["toAccountKey"]?.takeIf { it.isNotBlank() }?.let { accountIds[it] },
            note = r["note"].orEmpty(),
            excludeFromStats = r.bool("excludeFromStats", false),
            sortOrder = r.int("sortOrder"),
            isArchived = r.bool("isArchived", false),
            createdAt = r.long("createdAt"),
            counterparty = r["counterparty"].orEmpty()
        )
    }

    private fun buildRecurringRules(
        t: Map<String, List<Map<String, String>>>,
        accountIds: Map<String, Long>,
        categoryIds: Map<String, Long>
    ): List<BackupRecurringRule> =
        (t[FullCsvCodec.RECURRING_RULES] ?: emptyList()).mapIndexed { i, r ->
            val rootId = r["rootKey"]?.takeIf { it.isNotBlank() }?.let { categoryIds[it] }
            val childId = r["categoryKey"]?.takeIf { it.isNotBlank() }?.let { categoryIds[it] }
            BackupRecurringRule(
                id = (i + 1).toLong(),
                name = r["name"].orEmpty(),
                type = r["type"].orEmpty(),
                amountCents = r.long("amountCents"),
                categoryId = childId ?: rootId,
                rootCategoryId = rootId,
                fromAccountId = r["accountKey"]?.takeIf { it.isNotBlank() }?.let { accountIds[it] },
                toAccountId = r["toAccountKey"]?.takeIf { it.isNotBlank() }?.let { accountIds[it] },
                note = r["note"].orEmpty(),
                excludeFromStats = r.bool("excludeFromStats", false),
                cadence = r["cadence"].orEmpty().ifBlank { "MONTHLY" },
                dayOfMonth = r.int("dayOfMonth").takeIf { it != 0 } ?: 1,
                dayOfWeek = r.int("dayOfWeek").takeIf { it != 0 } ?: 1,
                anchorLocalDate = r.int("anchorLocalDate"),
                lastGeneratedLocalDate = r.nullableInt("lastGeneratedLocalDate"),
                isEnabled = r.bool("isEnabled", true),
                createdAt = r.long("createdAt"),
                counterparty = r["counterparty"].orEmpty()
            )
        }

    private fun Map<String, String>.long(k: String): Long = get(k)?.toLongOrNull() ?: 0L
    private fun Map<String, String>.nullableLong(k: String): Long? =
        get(k)?.takeIf { it.isNotBlank() }?.toLongOrNull()
    private fun Map<String, String>.int(k: String): Int = get(k)?.toIntOrNull() ?: 0
    private fun Map<String, String>.nullableInt(k: String): Int? =
        get(k)?.takeIf { it.isNotBlank() }?.toIntOrNull()
    private fun Map<String, String>.bool(k: String, d: Boolean): Boolean =
        get(k)?.takeIf { it.isNotBlank() }?.let { it == "1" || it.equals("true", true) } ?: d
    private fun Map<String, String>.blankAsNull(k: String): String? =
        get(k)?.takeIf { it.isNotBlank() }
}
