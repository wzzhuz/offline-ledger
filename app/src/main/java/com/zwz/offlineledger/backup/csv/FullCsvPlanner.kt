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
        val links = buildLinks(t, records)
        val knotPoints = buildKnotPoints(t, accounts.ids)
        val securities = buildSecurities(t, accounts.ids)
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
                counterpartyAliases = aliases,
                linkGroups = links.first,
                linkMembers = links.second,
                knotPoints = knotPoints,
                securities = securities
            )
        )
    }

    /** 第 199 批：打结点两段由稳定键翻成 BackupPayload（不带数据库 rowid）。 */
    private fun buildKnotPoints(
        t: Map<String, List<Map<String, String>>>,
        accountIds: Map<String, Long>
    ): List<com.zwz.offlineledger.backup.dto.BackupKnotPoint> =
        (t[FullCsvCodec.KNOT_POINTS] ?: emptyList()).mapIndexed { i, r ->
            com.zwz.offlineledger.backup.dto.BackupKnotPoint(
                id = (i + 1).toLong(),
                accountId = accountIds[r["accountKey"].orEmpty()]
                    ?: throw IllegalArgumentException("knot_points.csv 的 accountKey 找不到账户"),
                knotAt = r.long("knotAt"),
                remainingCents = r.long("remainingCents"),
                note = r["note"].orEmpty(),
                createdAt = r.long("createdAt")
            )
        }

    private fun buildSecurities(
        t: Map<String, List<Map<String, String>>>,
        accountIds: Map<String, Long>
    ): List<com.zwz.offlineledger.backup.dto.BackupSecurityAnalysis> =
        (t[FullCsvCodec.SECURITIES] ?: emptyList()).mapIndexed { i, r ->
            com.zwz.offlineledger.backup.dto.BackupSecurityAnalysis(
                id = (i + 1).toLong(),
                accountId = accountIds[r["accountKey"].orEmpty()]
                    ?: throw IllegalArgumentException("securities.csv 的 accountKey 找不到账户"),
                name = r["name"].orEmpty(),
                buyAt = r.long("buyAt"),
                sellAt = r.nullableLong("sellAt"),
                buyAmountCents = r.long("buyAmountCents"),
                clearAmountCents = r.nullableLong("clearAmountCents"),
                feeCents = r.long("feeCents"),
                markValueCents = r.nullableLong("markValueCents"),
                markAt = r.nullableLong("markAt"),
                note = r["note"].orEmpty(),
                createdAt = r.long("createdAt")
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
                investmentMatchWords = r.blankAsNull("investmentMatchWords"),
                investmentKind = r.blankAsNull("investmentKind")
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
                costCategoryId = idOf(categoryIds, r["costCategoryKey"]),
                costRootCategoryId = idOf(categoryIds, r["costRootKey"]),
                principalCents = r.nullableLong("principalCents")
            )
        }
    }

    /**
     * 第 198 批：旧 5 个关联列 → 统一关联组的**一处集中转换**。
     * 新格式（LINK_GROUPS / LINK_MEMBERS 两段）直读；旧格式按 records.csv 的
     * linkedRowKey / costRowKey / giftRowKey / paymentGroupId 生成组与成员。
     * 用户 MUST NOT 手工改 CSV；业务层从此只见关联表。
     */
    private fun buildLinks(
        t: Map<String, List<Map<String, String>>>,
        records: List<BackupRecord>
    ): Pair<List<com.zwz.offlineledger.backup.dto.BackupLinkGroup>,
           List<com.zwz.offlineledger.backup.dto.BackupLinkMember>> {
        val groups = mutableListOf<com.zwz.offlineledger.backup.dto.BackupLinkGroup>()
        val members = mutableListOf<com.zwz.offlineledger.backup.dto.BackupLinkMember>()
        fun addGroup(key: String, kind: String, status: String, createdAt: Long): Long {
            val id = (groups.size + 1).toLong()
            groups += com.zwz.offlineledger.backup.dto.BackupLinkGroup(
                id, key, kind, status, createdAt
            )
            return id
        }
        fun add(gid: Long, recordId: Long, role: String, order: Int) {
            members += com.zwz.offlineledger.backup.dto.BackupLinkMember(
                gid, recordId, role, order
            )
        }
        val newGroups = t[FullCsvCodec.LINK_GROUPS] ?: emptyList()
        if (newGroups.isNotEmpty()) {
            val keyToId = LinkedHashMap<String, Long>()
            newGroups.forEach { g ->
                val key = g["groupKey"].orEmpty()
                require(key.isNotBlank() && key !in keyToId) {
                    "link_groups.csv 的 groupKey 为空或重复：$key"
                }
                keyToId[key] = addGroup(
                    key, g["kind"].orEmpty(),
                    g["status"].orEmpty().ifBlank { "OPEN" }, g.long("createdAt")
                )
            }
            (t[FullCsvCodec.LINK_MEMBERS] ?: emptyList()).forEach { m ->
                val gid = keyToId[m["groupKey"].orEmpty()] ?: return@forEach
                val rid = m["rowKey"]?.toLongOrNull() ?: return@forEach
                add(gid, rid, m["role"].orEmpty(), m.int("sortOrder"))
            }
            return groups to members
        }
        // ---- 旧格式一次性转换 ----
        val src = t[FullCsvCodec.RECORDS] ?: emptyList()
        val rowIds = LinkedHashMap<String, Long>()
        src.forEachIndexed { i, r -> rowIds[r["rowKey"].orEmpty()] = (i + 1).toLong() }
        fun idOf(key: String?): Long? = key?.takeIf { it.isNotBlank() }?.let { rowIds[it] }
        val R = com.zwz.offlineledger.core.record.RecordLinkRegistry
        // 1) SETTLEMENT：按 linkedRowKey 分组，ORIGINAL 1 条 + SETTLEMENT N 条
        val byOriginal = LinkedHashMap<Long, MutableList<Long>>()
        // 2) 中奖返款：按 costRowKey 分组（1:1）
        val byCost = LinkedHashMap<Long, MutableList<Long>>()
        // 3) 返红包：按 giftRowKey 分组（1:N）
        val byGift = LinkedHashMap<Long, MutableList<Long>>()
        // 4) 同笔支付：按 paymentGroupId 分组（恰好 2 条）
        val bySplit = LinkedHashMap<String, MutableList<Long>>()
        src.forEachIndexed { i, r ->
            val id = (i + 1).toLong()
            idOf(r["linkedRowKey"])?.let { byOriginal.getOrPut(it) { mutableListOf() } += id }
            idOf(r["costRowKey"])?.let { byCost.getOrPut(it) { mutableListOf() } += id }
            idOf(r["giftRowKey"])?.let { byGift.getOrPut(it) { mutableListOf() } += id }
            r["paymentGroupId"]?.takeIf { it.isNotBlank() }?.let {
                bySplit.getOrPut(it) { mutableListOf() } += id
            }
        }
        fun buildOrig(entries: Map<Long, List<Long>>, kind: String, childRole: String) {
            entries.forEach { (orig, children) ->
                val gid = addGroup(java.util.UUID.randomUUID().toString(), kind, "OPEN", 0L)
                var order = 0
                add(gid, orig, R.ROLE_ORIGINAL, order++)
                children.forEach { add(gid, it, childRole, order++) }
            }
        }
        buildOrig(byOriginal, R.SETTLEMENT_ORIGINAL, R.ROLE_SETTLEMENT)
        buildOrig(byCost, R.PRIZE_RETURN, R.ROLE_PRIZE_INCOME)
        buildOrig(byGift, R.GIFT_REBATE, R.ROLE_GIFT_INCOME)
        bySplit.forEach { (key, ids) ->
            val gid = addGroup(key, R.PAYMENT_SPLIT, "OPEN", 0L)
            ids.sorted().forEachIndexed { i, id -> add(gid, id, R.ROLE_SPLIT_MEMBER, i) }
        }
        return groups to members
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
