package com.zwz.offlineledger.data.repository

import com.zwz.offlineledger.data.local.CounterpartyNormalizer
import androidx.room.withTransaction
import com.zwz.offlineledger.backup.csv.FullCsvCodec
import com.zwz.offlineledger.backup.icons.IconPackCodec
import com.zwz.offlineledger.backup.csv.FullCsvKeys
import com.zwz.offlineledger.backup.csv.FullCsvPlanner
import com.zwz.offlineledger.backup.csv.FullCsvRebuildOutcome
import com.zwz.offlineledger.backup.dto.BackupFile
import com.zwz.offlineledger.backup.dto.BackupTag
import com.zwz.offlineledger.backup.dto.BackupExtras
import com.zwz.offlineledger.backup.dto.BackupRestoreOutcome
import com.zwz.offlineledger.backup.dto.LedgerSnapshot
import com.zwz.offlineledger.data.local.AppDatabase
import com.zwz.offlineledger.data.local.SeedData
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.BalanceAdjustmentDao
import com.zwz.offlineledger.data.local.dao.BudgetDao
import com.zwz.offlineledger.data.local.dao.CategoryDao
import com.zwz.offlineledger.data.local.dao.CounterpartyAliasDao
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.local.dao.InvestmentAnalysisDao
import com.zwz.offlineledger.data.local.dao.RecurringRuleDao
import com.zwz.offlineledger.data.local.dao.TemplateDao
import com.zwz.offlineledger.data.local.dao.TrashDao
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.BalanceAdjustmentEntity
import com.zwz.offlineledger.data.local.entity.BudgetEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.local.entity.RecordTagCrossRef
import com.zwz.offlineledger.data.local.entity.TagEntity
import com.zwz.offlineledger.data.local.entity.RecordTemplateEntity
import com.zwz.offlineledger.data.local.entity.RecurringRuleEntity
import com.zwz.offlineledger.data.local.toDto
import com.zwz.offlineledger.data.local.toRecordEntity
import com.zwz.offlineledger.data.local.toEntity
import com.zwz.offlineledger.data.local.toRecord
import com.zwz.offlineledger.data.local.toTrash
import com.zwz.offlineledger.data.model.AccountType
import com.zwz.offlineledger.data.model.BudgetScope
import com.zwz.offlineledger.data.model.LedgerAdjustment
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.engine.CategoryDeletionPolicy
import com.zwz.offlineledger.engine.WalletOffsetMath
import com.zwz.offlineledger.data.model.LedgerCategory
import com.zwz.offlineledger.backup.csv.CsvImportOutcome
import com.zwz.offlineledger.backup.csv.ImportCandidate
import com.zwz.offlineledger.backup.csv.AccountMatch
import com.zwz.offlineledger.backup.csv.AccountRef
import com.zwz.offlineledger.backup.csv.parseAccountCell
import com.zwz.offlineledger.backup.csv.resolveAccount
import com.zwz.offlineledger.backup.csv.CsvRow
import com.zwz.offlineledger.backup.csv.BocTransferPair
import com.zwz.offlineledger.backup.csv.FireflyKind
import com.zwz.offlineledger.backup.csv.FireflyAccountName
import com.zwz.offlineledger.backup.csv.FireflyMapping
import com.zwz.offlineledger.backup.csv.FireflyOpeningPolicy
import com.zwz.offlineledger.backup.csv.FireflyPlan
import com.zwz.offlineledger.backup.csv.FireflyImportOutcome
import com.zwz.offlineledger.core.accountLabel
import com.zwz.offlineledger.core.record.RecordLinkRegistry
import com.zwz.offlineledger.core.record.RefundClaimInput
import com.zwz.offlineledger.core.record.RefundClaimRules
import com.zwz.offlineledger.data.local.entity.RecordLinkGroupEntity
import com.zwz.offlineledger.data.local.entity.RecordLinkMemberEntity
import com.zwz.offlineledger.core.InvestmentPool
import com.zwz.offlineledger.core.InvestmentPoolRow
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.PresetCategoryRow
import com.zwz.offlineledger.core.ExistingCategoryRow
import com.zwz.offlineledger.core.PresetSyncDiff
import com.zwz.offlineledger.core.PresetCategorySync
import com.zwz.offlineledger.core.PresetSyncOutcome
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.joinTagNames
import com.zwz.offlineledger.core.splitTagNames
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.engine.CategoryTree
import com.zwz.offlineledger.engine.LedgerEngine
import com.zwz.offlineledger.engine.Reconciliation
import com.zwz.offlineledger.engine.AnchorRollback
import com.zwz.offlineledger.engine.RecurringSchedule
import com.zwz.offlineledger.backup.csv.ParsedAccount
import com.zwz.offlineledger.core.intake.CategoryInference
import com.zwz.offlineledger.core.intake.TextIntakeCommitDraft
import com.zwz.offlineledger.core.intake.TextIntakeCommitOutcome
import com.zwz.offlineledger.core.installment.InstallmentCodec
import com.zwz.offlineledger.core.installment.InstallmentTrash
import com.zwz.offlineledger.core.installment.toDto
import com.zwz.offlineledger.core.installment.toPlan
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.engine.ExtraAmountRules
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

data class LedgerHealth(val checkedAccounts: Int, val repairedAccounts: Int, val driftCents: Long)

data class ReconcileResult(
    val deltaCents: Long,
    val bookCents: Long,
    val actualCents: Long,
    val reconciledAt: Long
)

/**
 * 账本唯一写入口。
 *
 * 所有写操作统一 db.withTransaction { 写入 -> rebuildAllBalancesInternal() }。
 * Room 的 @Transaction 只在 DAO 方法上生成事务代码，
 * 标在 Repository 普通方法上完全不生效，所以这里用 room-ktx 的 withTransaction。
 */
@Singleton
class LedgerRepository @Inject constructor(
    private val db: AppDatabase,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao,
    private val recordDao: RecordDao,
    private val recordLinkDao: com.zwz.offlineledger.data.local.dao.RecordLinkDao,
    /** 第 199 批：投资分析层唯一 DAO。 */
    private val investmentAnalysisDao: InvestmentAnalysisDao,
    private val adjustmentDao: BalanceAdjustmentDao,
    private val trashDao: TrashDao,
    private val templateDao: TemplateDao,
    private val ruleDao: RecurringRuleDao,
    private val budgetDao: BudgetDao,
    private val aliasDao: CounterpartyAliasDao,
    private val prefs: LedgerPrefs
) {
    fun observeNetWorth(): Flow<Long> = accountDao.observeNetWorth()

    /**
     * 第 75 批：标签绑定的唯一实现。记一笔 / CSV / Firefly / 备份 / 回收站
     * MUST 全部走这里：按名复用或新建标签，再整体替换关联。
     * 本方法不带事务，供已处在 withTransaction 内的调用点复用。
     */
    private suspend fun bindTags(recordId: Long, names: List<String>) {
        val dao = db.tagDao()
        dao.clearForRecord(recordId)
        val cleaned = names.map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains(',') }
            .distinct().take(8)
        val ids = cleaned.map { n ->
            dao.idByName(n) ?: dao.insertTag(TagEntity(name = n))
        }
        if (ids.isNotEmpty()) {
            dao.insertRefs(ids.map { RecordTagCrossRef(recordId, it) })
        }
    }

    /** 供记一笔保存后调用（独立事务）。 */
    suspend fun setRecordTags(recordId: Long, names: List<String>) =
        db.withTransaction { bindTags(recordId, names) }

    /** 供编辑态回填（只读）。 */
    suspend fun tagNames(recordId: Long): List<String> =
        db.tagDao().namesForRecord(recordId)

    suspend fun insertRecord(record: RecordEntity): Long = db.withTransaction {
        val id = recordDao.insert(withResolvedRoot(record))
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 第 87 批：文本自动记账唯一写入口。
     *
     * 仍走本 Repository 的 db.withTransaction + withResolvedRoot +
     * rebuildAllBalancesInternal，与 insertRecord / importRecords 同一套余额联动；
     * MUST NOT 新开一条写余额分支。去重按既有 importSource + sourceId 唯一口径。
     * 原文绝不传到这里，失败一律返回 Rejected 让 UI 降级草稿。
     */
    suspend fun commitTextIntake(draft: TextIntakeCommitDraft): TextIntakeCommitOutcome =
        db.withTransaction {
            if (draft.amountCents <= 0L || draft.localDate <= 0 || draft.timestamp <= 0L) {
                return@withTransaction TextIntakeCommitOutcome.Rejected("金额或时间缺失")
            }
            if (draft.sourceId.isBlank() || draft.importSource.isBlank()) {
                return@withTransaction TextIntakeCommitOutcome.Rejected("缺少稳定来源号")
            }
            val amountError = ExtraAmountRules.validate(
                RecordType.EXPENSE,
                draft.amountCents,
                draft.discountCents,
                null
            )
            if (amountError != null) {
                return@withTransaction TextIntakeCommitOutcome.Rejected(amountError)
            }
            if (recordDao.countByImportSource(draft.importSource, draft.sourceId) > 0) {
                return@withTransaction TextIntakeCommitOutcome.Duplicate("同一来源号已存在，未重复记账")
            }
            // 第 101 批：草稿页账户选择器给了明确 id 就直接用。
            // 「零钱通」这类不带尾号的支付方式靠它落库，不再被「账户信息缺失」拦死；
            // 没选账户时才回落到名称 + 尾号复合匹配，MUST NOT 猜账户。
            val resolvedAccountId: Long = if (draft.accountId != null) {
                draft.accountId
            } else {
                if (draft.accountName.isBlank() || draft.cardLast4.isBlank()) {
                    return@withTransaction TextIntakeCommitOutcome.Rejected("账户信息缺失")
                }
                val refs = toAccountRefs(accountDao.all().filter { !it.isArchived })
                val parsedAccount = ParsedAccount(draft.accountName, draft.cardLast4)
                when (val m = resolveAccount(refs, parsedAccount)) {
                    is AccountMatch.Unique -> m.ref.id
                    is AccountMatch.Missing -> return@withTransaction TextIntakeCommitOutcome.Rejected(m.reason)
                    is AccountMatch.Ambiguous -> return@withTransaction TextIntakeCommitOutcome.Rejected(m.reason)
                }
            }
            // 第 102 批：分类优先级 =
            // 用户手选(categoryTouched) > 文本特征规则 > 历史推断 > 账单分类映射 > 留空。
            // 文本特征（如「停车」「车牌号」）是本次内容强信号，优先于对方历史习惯；
            // 默认规则集里若无命中，行为与第 97 批完全一致，零回归。
            // 分类 MUST NOT 进自动落库门槛，取不到仍照常落库。
            val textCategory = resolveCategoryByPath(draft.textCategoryLabel)
            val aliases = aliasDao.all()
            val normalizedCounterparty = CounterpartyNormalizer.normalize(draft.counterparty, aliases)
            val inferred = inferCategoryId(normalizedCounterparty, RecordType.EXPENSE)
            val rootName = draft.categoryRoot?.trim().orEmpty()
            var categoryId: Long? = null
            var rootCategoryId: Long? = null
            when {
                // 第 101 批：用户操作过草稿页选择器 → 以选择器为准，清空即留空，
                // MUST NOT 再跑历史推断把清掉的分类填回来。
                draft.categoryTouched -> {
                    categoryId = draft.categoryId
                }
                textCategory != null -> {
                    categoryId = textCategory.first
                    rootCategoryId = textCategory.second
                }
                inferred != null -> {
                    categoryId = inferred.first
                    rootCategoryId = inferred.second
                }
                rootName.isNotBlank() -> {
                    val root = categoryDao.all().firstOrNull {
                        it.level == 0 && !it.isArchived && it.name == rootName
                    }
                    if (root == null) {
                        return@withTransaction TextIntakeCommitOutcome.Rejected("一级分类不存在：$rootName")
                    }
                    categoryId = root.id
                    rootCategoryId = root.id
                }
            }
            val entity = RecordEntity(
                type = RecordType.EXPENSE,
                amountCents = draft.amountCents,
                categoryId = categoryId,
                rootCategoryId = rootCategoryId,
                fromAccountId = resolvedAccountId,
                toAccountId = null,
                timestamp = draft.timestamp,
                localDate = draft.localDate,
                yearMonth = draft.localDate / 100,
                note = draft.note,
                description = draft.description,
                excludeFromStats = false,
                counterparty = normalizedCounterparty,
                importSource = draft.importSource,
                sourceId = draft.sourceId,
                discountCents = draft.discountCents,
                feeCents = null
            )
            val id = recordDao.insert(withResolvedRoot(entity))
            rebuildAllBalancesInternal()
            TextIntakeCommitOutcome.Inserted(
                id,
                "已记账 " + formatTextIntakeYuan(draft.amountCents) + " 元 · " + draft.importSource
            )
        }

    /**
     * 第 97 批：自动记账与记一笔共用的「按对方查最近分类」推断器。
     * 零映射表、零改表；片段通过运行时归一并列进 keys，不刷历史。
     * 返回 (categoryId, rootCategoryId)，查不到返回 null。
     */
    suspend fun inferCategoryId(rawCounterparty: String, type: RecordType): Pair<Long, Long>? {
        if (rawCounterparty.isBlank()) return null
        val standards = recordDao.autoIntakeCounterparties()
        val keys = CategoryInference.resolveKeys(rawCounterparty, standards)
        if (keys.isEmpty()) return null
        val rows = recordDao.recentCategoryRows(type.name, keys, 8)
        val cats = categoryDao.all().map {
            CategoryInference.CategoryRef(
                id = it.id, parentId = it.parentId, level = it.level,
                type = it.type.name, archived = it.isArchived
            )
        }
        return CategoryInference.pick(
            rows.map { CategoryInference.HistoryRow(it.categoryId, it.rootCategoryId, it.counterparty) },
            type.name, cats
        )?.let { it.categoryId to it.rootCategoryId }
    }

    /**
     * 第 102 批：把「一级」或「一级 > 二级」解析成 (categoryId, rootCategoryId)。
     * 找不到 / 已归档 / 类型不符一律返回 null，MUST NOT 猜一个相近分类。
     */
    suspend fun resolveCategoryByPath(label: String?): Pair<Long, Long>? {
        if (label.isNullOrBlank()) return null
        val parts = label.split(">", "＞").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val all = categoryDao.all().filter { !it.isArchived && it.type == RecordType.EXPENSE }
        val root = all.firstOrNull { it.level == 0 && it.name == parts[0] } ?: return null
        val child = if (parts.size > 1) all.firstOrNull {
            it.level == 1 && it.parentId == root.id && it.name == parts[1]
        } else null
        return (child?.id ?: root.id) to root.id
    }

    /** 第 101 批：草稿页选择器只读数据源，复用既有 DAO，不新建查询表。 */
    suspend fun categoriesForPicker(type: RecordType): List<CategoryEntity> =
        categoryDao.all().filter { !it.isArchived && it.type == type }

    suspend fun accountsForPicker(): List<AccountEntity> =
        accountDao.all().filter { !it.isArchived }

    /** 草稿预选账户：带尾号且唯一命中才给 id；零钱通等无尾号返回 null，由用户选。 */
    suspend fun matchAccountId(name: String, last4: String): Long? {
        if (name.isBlank() || last4.isBlank()) return null
        val refs = toAccountRefs(accountDao.all().filter { !it.isArchived })
        return when (val m = resolveAccount(refs, ParsedAccount(name, last4))) {
            is AccountMatch.Unique -> m.ref.id
            else -> null
        }
    }

    /** 结果页「改分类」用：只列该收支类型下启用/未归档的一级。 */
    suspend fun rootCategoriesForType(type: RecordType): List<Pair<Long, String>> =
        categoryDao.all().filter {
            it.level == 0 && !it.isArchived && it.type == type
        }.map { it.id to it.name }

    /** 结果页「改分类」：复用既有 update，不新开写余额分支。 */
    suspend fun updateRecordCategory(recordId: Long, categoryId: Long): Boolean {
        val r = recordDao.byId(recordId) ?: return false
        recordDao.update(r.copy(categoryId = categoryId, rootCategoryId = categoryId))
        return true
    }

    /** 结果页「补全这个对方」：唯一命中才给快捷入口。 */
    suspend fun completionTargetFor(rawCounterparty: String): String? =
        CategoryInference.completionTarget(rawCounterparty, recordDao.autoIntakeCounterparties())

    /** 一次性把片段刷成标准全称；不写别名表，表可以一直是空的。 */
    suspend fun completeCounterparty(fragment: String, standard: String): Int =
        db.withTransaction { recordDao.replaceCounterparty(fragment, standard) }

    private fun formatTextIntakeYuan(cents: Long): String {
        val v = kotlin.math.abs(cents)
        return (v / 100L).toString() + "." + (v % 100L).toString().padStart(2, '0')
    }

    suspend fun updateRecord(record: RecordEntity) = db.withTransaction {
        recordDao.update(withResolvedRoot(record))
        rebuildAllBalancesInternal()
    }

    /**
     * 第 31 批阶段二：批量规整的单事务写入口。
     * 只改对方 / 备注 / 分类 / 不计入标记，金额与账户一分不动；
     * 分类改动仍经 withResolvedRoot 同步冗余的一级分类，末尾只重算一次。
     */
    suspend fun applyBulkTargets(
        targets: List<com.zwz.offlineledger.bulk.BulkTarget>
    ) = db.withTransaction {
        val byId = recordDao.all().associateBy { it.id }
        for (t in targets) {
            val entity = byId[t.id] ?: continue
            recordDao.update(withResolvedRoot(entity.copy(
                counterparty = t.counterparty,
                description = t.description,
                note = t.note,
                categoryId = t.categoryId,
                excludeFromStats = t.excludedFromTotals
            )))
        }
        rebuildAllBalancesInternal()
    }

    /** 删除 = 从 records 移入 trash，然后重算。 */
    suspend fun deleteRecord(id: Long) = db.withTransaction {
        val record = recordDao.byId(id) ?: return@withTransaction
        // 级联删除会清掉 record_tags，所以先把标签名快照写进 trash。
        val snapshot = joinTagNames(db.tagDao().namesForRecord(id))
        trashDao.insert(record.toTrash(System.currentTimeMillis(), snapshot))
        recordDao.deleteById(id)
        // 第 105 批 2C：分期计划随回收站搬移，MUST NOT 物理删、MUST NOT 留在 active。
        moveInstallmentToTrash(id)
        rebuildAllBalancesInternal()
    }

    /** 恢复 = 插回 records + 重算，与 insert 走同一条联动路径。 */
    suspend fun restoreRecord(originalId: Long) = db.withTransaction {
        val trash = trashDao.byOriginalId(originalId) ?: return@withTransaction
        recordDao.insert(trash.toRecord())
        bindTags(originalId, splitTagNames(trash.tagNames))
        trashDao.deleteByOriginalId(originalId)
        // 第 105 批 2C：从回收站恢复后分期计划原样回来，MUST NOT 要求重录。
        restoreInstallmentFromTrash(originalId)
        rebuildAllBalancesInternal()
    }

    /** 第 105 批 2C：回收站单条彻底清除，配套分期计划一并丢弃。 */
    suspend fun purgeTrashRecord(originalId: Long) = db.withTransaction {
        trashDao.deleteByOriginalId(originalId)
        val kept = InstallmentTrash.purge(
            InstallmentCodec.decode(prefs.installmentTrashRaw), originalId
        )
        prefs.installmentTrashRaw = InstallmentCodec.encode(kept)
    }

    private fun moveInstallmentToTrash(recordId: Long) {
        val activeBefore = InstallmentCodec.decode(prefs.installmentPlansRaw)
        val (active, trashed) = InstallmentTrash.moveToTrash(
            activeBefore,
            InstallmentCodec.decode(prefs.installmentTrashRaw),
            recordId
        )
        if (active.size == activeBefore.size) return
        prefs.installmentPlansRaw = InstallmentCodec.encode(active)
        prefs.installmentTrashRaw = InstallmentCodec.encode(trashed)
    }

    private fun restoreInstallmentFromTrash(recordId: Long) {
        val (active, trashed) = InstallmentTrash.restoreFromTrash(
            InstallmentCodec.decode(prefs.installmentPlansRaw),
            InstallmentCodec.decode(prefs.installmentTrashRaw),
            recordId
        )
        prefs.installmentPlansRaw = InstallmentCodec.encode(active)
        prefs.installmentTrashRaw = InstallmentCodec.encode(trashed)
    }

    suspend fun addAdjustment(a: BalanceAdjustmentEntity): Long = db.withTransaction {
        val id = adjustmentDao.insert(a)
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 第 132 批 D：撤销 = 标记撤销 + **精确回退锚点** + 重算余额，三者同一事务。
     * 老数据（hasAnchorSnapshot=false，含导入的 v11 及更早备份）MUST NOT 动锚点。
     */
    suspend fun revokeAdjustment(id: Long) = db.withTransaction {
        val a = adjustmentDao.byId(id)
            ?: throw IllegalArgumentException("调整记录不存在：$id")
        adjustmentDao.revoke(id)
        val rollback = AnchorRollback.onRevoke(
            AnchorRollback.Snapshot(
                a.hasAnchorSnapshot, a.anchorBeforeAt, a.anchorBeforeBalanceCents
            )
        )
        if (rollback.shouldRestore) {
            accountDao.restoreAnchor(a.accountId, rollback.at, rollback.balanceCents)
        }
        rebuildAllBalancesInternal()
    }

    /**
     * 第 131 批：彻底删除已撤销的调整记录。
     * 已撤销行不参与余额计算，重算只是走唯一余额写入路径保持真相源一致。
     * 第 132 批：锚点已在**撤销**时精确回退，删除 MUST NOT 再改（避免二次回退）。
     * 未撤销行 MUST NOT 从这里删。
     */
    suspend fun deleteRevokedAdjustment(id: Long) = db.withTransaction {
        val a = adjustmentDao.byId(id)
            ?: throw IllegalArgumentException("调整记录不存在：$id")
        require(a.isRevoked) { "只能删除已撤销的调整记录" }
        adjustmentDao.deleteRevoked(id)
        rebuildAllBalancesInternal()
    }

    /** 事务外也可显式调用；冷启动与导入后必跑。 */
    suspend fun rebuildAllBalances() = db.withTransaction {
        rebuildAllBalancesInternal()
    }

    /** 账内不一致属于缺陷，自动修复并写审计日志（阶段 5 落库）。 */
    suspend fun checkAndRepair(): LedgerHealth = db.withTransaction {
        val accounts = accountDao.all()
        val expected = expectedBalances()
        val drift = accounts.filter {
            it.balanceCents != (expected[it.id] ?: it.initialBalanceCents)
        }
        val driftCents = drift.sumOf {
            (expected[it.id] ?: it.initialBalanceCents) - it.balanceCents
        }
        if (drift.isNotEmpty()) {
            android.util.Log.w(
                "LedgerHealth",
                "检测到 ${drift.size} 个账户余额偏差，合计 $driftCents 分，已自动重算修复"
            )
            rebuildAllBalancesInternal()
        }
        LedgerHealth(accounts.size, drift.size, driftCents)
    }

    /**
     * 第 134 批：extras 由有 Context 的调用方采集（偏好白名单 + 虚拟账本定义）。
     * 默认参数让 SnapshotWriter / 单测等旧调用零回归。
     */
    suspend fun exportSnapshot(extras: BackupExtras = BackupExtras()): LedgerSnapshot = LedgerSnapshot(
        accounts = accountDao.all().map { it.toDto() },
        categories = categoryDao.all().map { it.toDto() },
        records = recordDao.all().map {
            it.toDto().copy(tagNames = db.tagDao().namesForRecord(it.id))
        },
        balanceAdjustments = adjustmentDao.all().map { it.toDto() },
        templates = templateDao.all().map { it.toDto() },
        recurringRules = ruleDao.all().map { it.toDto() },
        budgets = budgetDao.all().map { it.toDto() },
        counterpartyAliases = aliasDao.all().map {
            com.zwz.offlineledger.backup.dto.BackupAlias(
                pattern = it.pattern, shortName = it.shortName
            )
        },
        tags = db.tagDao().all().map { t ->
                BackupTag(t.id, t.name, t.sortOrder, t.isArchived, t.createdAt)
            },
        ruleGroups = db.ruleDao().groups().map { g ->
            com.zwz.offlineledger.backup.dto.BackupRuleGroup(
                id = g.id, name = g.name, enabled = g.enabled, sortOrder = g.sortOrder,
                definitions = db.ruleDao().definitions()
                    .filter { it.groupId == g.id }
                    .map { d -> com.zwz.offlineledger.backup.dto.BackupRule(
                        id = d.id, groupId = d.groupId, sortOrder = d.sortOrder,
                        definitionJson = d.definitionJson
                    ) }
            )
        },
        trash = trashDao.all().map {
            com.zwz.offlineledger.backup.dto.BackupRecord(
                id = it.originalId, type = it.type.name, amountCents = it.amountCents,
                categoryId = it.categoryId, rootCategoryId = it.rootCategoryId,
                fromAccountId = it.fromAccountId, toAccountId = it.toAccountId,
                timestamp = it.timestamp, localDate = it.localDate,
                yearMonth = it.yearMonth, note = it.note,
                excludeFromStats = it.excludeFromStats,
                currencyCode = it.currencyCode,
                discountCents = it.discountCents, feeCents = it.feeCents,
                counterparty = it.counterparty,
                importSource = it.importSource,
                sourceId = it.sourceId,
                tagNames = splitTagNames(it.tagNames),
                description = it.description,
                costCents = it.costCents,
                costCategoryId = it.costCategoryId,
                costRootCategoryId = it.costRootCategoryId,
                deletedAt = it.deletedAt
            )
        },
        installmentPlans = InstallmentCodec.decode(prefs.installmentPlansRaw)
            .map { it.toDto() },
        installmentTrashPlans = InstallmentCodec.decode(prefs.installmentTrashRaw)
            .map { it.toDto() },
        exportedAtEpochMilli = System.currentTimeMillis(),
        currencyCode = LedgerCurrency.DEFAULT,
        preferences = extras.preferences,
        virtualBooks = extras.virtualBooks,
        linkGroups = recordLinkDao.allGroups().map {
            com.zwz.offlineledger.backup.dto.BackupLinkGroup(
                it.id, it.groupKey, it.kind, it.status, it.createdAt
            )
        },
        linkMembers = recordLinkDao.allMembers().map {
            com.zwz.offlineledger.backup.dto.BackupLinkMember(
                it.groupId, it.recordId, it.role, it.sortOrder
            )
        },
        // 第 199 批：两张分析表随加密备份往返。
        knotPoints = investmentAnalysisDao.allKnots().map {
            com.zwz.offlineledger.backup.dto.BackupKnotPoint(
                it.id, it.accountId, it.knotAt, it.remainingCents, it.note, it.createdAt
            )
        },
        securities = investmentAnalysisDao.allSecurities().map {
            com.zwz.offlineledger.backup.dto.BackupSecurityAnalysis(
                it.id, it.accountId, it.name, it.buyAt, it.sellAt,
                it.buyAmountCents, it.clearAmountCents, it.feeCents,
                it.markValueCents, it.markAt, it.note, it.createdAt
            )
        }
    )

    /**
     * 第 198 批：把新关联记录挂到 (kind, originalId) 所在组；组不存在则创建。
     * 单事务内调用，MUST NOT 自己开 withTransaction。
     * 写入前按注册表校验基数，超限抛异常让整个事务回滚。
     */
    private suspend fun attachToLinkGroup(
        kind: String, originalId: Long, originalRole: String,
        newId: Long, newRole: String
    ) {
        val existing = recordLinkDao.groupsOfRecord(originalId).firstOrNull { it.kind == kind }
        val gid = existing?.groupId ?: recordLinkDao.insertGroup(
            RecordLinkGroupEntity(
                groupKey = java.util.UUID.randomUUID().toString(),
                kind = kind, status = RecordLinkRegistry.STATUS_OPEN,
                createdAt = System.currentTimeMillis()
            )
        )
        if (existing == null) {
            recordLinkDao.insertMembers(
                listOf(RecordLinkMemberEntity(gid, originalId, originalRole, 0))
            )
        }
        val counts = recordLinkDao.allMembers().filter { it.groupId == gid }
            .groupingBy { it.role }.eachCount().toMutableMap()
        counts[newRole] = (counts[newRole] ?: 0) + 1
        RecordLinkRegistry.validate(kind, counts)?.let { throw IllegalStateException(it) }
        val next = recordLinkDao.allMembers().count { it.groupId == gid }
        recordLinkDao.insertMembers(
            listOf(RecordLinkMemberEntity(gid, newId, newRole, next))
        )
    }

    /**
     * 第 198 批：人工把一条取回行关联到一条买入行（INVESTMENT_LOT）。
     * 买入行已有组则复用（支持一对多）；没有则新建并把买入行置为 BUY。
     * 单事务、基数按注册表校验；MUST NOT 参与本金推算或余额重算。
     */
    suspend fun attachInvestmentLot(exitRecordId: Long, buyRecordId: Long): Long? = db.withTransaction {
        val R = RecordLinkRegistry
        val exit = recordDao.byId(exitRecordId) ?: return@withTransaction null
        val buy = recordDao.byId(buyRecordId) ?: return@withTransaction null
        val investIds = accountDao.all().filter { it.type == AccountType.INVESTMENT }.map { it.id }.toSet()
        // 买入行 MUST 是资金→投资账户；取回行 MUST 是投资账户→资金，且同账户。
        if (buy.toAccountId == null || buy.toAccountId !in investIds) return@withTransaction null
        if (exit.fromAccountId != buy.toAccountId) return@withTransaction null
        if (buy.localDate > exit.localDate ||
            (buy.localDate == exit.localDate && buy.timestamp >= exit.timestamp))
            return@withTransaction null
        val existing = recordLinkDao.groupsOfRecord(buyRecordId)
            .firstOrNull { it.kind == R.INVESTMENT_LOT }
        val gid = existing?.groupId ?: recordLinkDao.insertGroup(
            RecordLinkGroupEntity(
                groupKey = java.util.UUID.randomUUID().toString(), kind = R.INVESTMENT_LOT,
                status = R.STATUS_OPEN, createdAt = System.currentTimeMillis()
            )
        )
        if (existing == null) {
            recordLinkDao.insertMembers(
                listOf(RecordLinkMemberEntity(gid, buyRecordId, R.ROLE_BUY, 0))
            )
        }
        val counts = recordLinkDao.allMembers().filter { it.groupId == gid }
            .groupingBy { it.role }.eachCount().toMutableMap()
        counts[R.ROLE_EXIT] = (counts[R.ROLE_EXIT] ?: 0) + 1
        R.validate(R.INVESTMENT_LOT, counts)?.let { throw IllegalStateException(it) }
        val next = recordLinkDao.allMembers().count { it.groupId == gid }
        recordLinkDao.insertMembers(
            listOf(RecordLinkMemberEntity(gid, exitRecordId, R.ROLE_EXIT, next))
        )
        gid
    }

    /** 第 198 批：标记 / 取消「完全取回」，只改组 status，不动任何流水。 */
    suspend fun setInvestmentLotClosed(groupId: Long, closed: Boolean) = db.withTransaction {
        recordLinkDao.setStatus(
            groupId, if (closed) RecordLinkRegistry.STATUS_CLOSED else RecordLinkRegistry.STATUS_OPEN
        )
    }

    /** 第 198 批：同笔支付两条一起建组（恰好 2 条 SPLIT_MEMBER）。 */
    private suspend fun createPaymentSplitGroup(firstId: Long, secondId: Long) {
        val gid = recordLinkDao.insertGroup(
            RecordLinkGroupEntity(
                groupKey = java.util.UUID.randomUUID().toString(),
                kind = RecordLinkRegistry.PAYMENT_SPLIT,
                status = RecordLinkRegistry.STATUS_OPEN,
                createdAt = System.currentTimeMillis()
            )
        )
        RecordLinkRegistry.validate(
            RecordLinkRegistry.PAYMENT_SPLIT,
            mapOf(RecordLinkRegistry.ROLE_SPLIT_MEMBER to 2)
        )?.let { throw IllegalStateException(it) }
        recordLinkDao.insertMembers(
            listOf(
                RecordLinkMemberEntity(gid, firstId, RecordLinkRegistry.ROLE_SPLIT_MEMBER, 0),
                RecordLinkMemberEntity(gid, secondId, RecordLinkRegistry.ROLE_SPLIT_MEMBER, 1)
            )
        )
    }

    /**
     * 全量替换的覆盖导入。
     *
     * 第 34 批修复 FOREIGN KEY constraint failed (code 1811)：
     * categories 自引用且 onDelete=RESTRICT，DELETE FROM categories 逐行删时
     * 先删父行会让子行 parentId 悬空；备份数组也不保证父级排在子级之前。
     * 事务内 PRAGMA defer_foreign_keys=ON 把约束检查推迟到提交；清空前
     * 先把 parentId 置空断开自引用；插入按父先子后的拓扑序；提交前
     * PRAGMA foreign_key_check 兜底。任一步抛错整个事务回滚，不留半截库。
     * 事务内写 PRAGMA foreign_keys=OFF 是 no-op，这里刻意不用。
     */
    /**
     * 第 134 批：返回值把「需要 Context 才能写回」的虚拟账本定义交给调用方；
     * 用户配置类偏好在事务尾部直接用已有 prefs 写回（与第 103 批分期计划同款）。
     * 自定义图标的降级在事务**之后**由 BackupFolderIo 调 retainCustomIcons 完成：
     * PNG 写 filesDir 不在 Room 事务里，必须先确保 DB 提交成功，避免留下孤儿文件。
     */
    suspend fun importBackup(file: BackupFile): BackupRestoreOutcome = db.withTransaction {
        val handle = db.openHelper.writableDatabase
        handle.execSQL("PRAGMA defer_foreign_keys = ON")
        handle.execSQL("UPDATE categories SET parentId = NULL")

        recordDao.clear()
        recordLinkDao.clearMembers()
        recordLinkDao.clearGroups()
        // 第 199 批：全量替换语义，两张独立分析表随备份还原（旧备份缺键为空列表）。
        investmentAnalysisDao.clearKnots()
        investmentAnalysisDao.clearSecurities()
        trashDao.clear()
        adjustmentDao.clear()
        templateDao.clear()
        ruleDao.clear()
        budgetDao.clear()
        aliasDao.clear()
        handle.execSQL("DELETE FROM record_tags")
        handle.execSQL("DELETE FROM tags")
        db.ruleDao().clearDefinitions()
        db.ruleDao().clearGroups()
        categoryDao.clear()
        accountDao.clear()

        file.payload.tags.forEach { t ->
            db.tagDao().insertTag(
                TagEntity(t.id, t.name, t.sortOrder, t.isArchived, t.createdAt)
            )
        }
        file.payload.accounts.forEach { accountDao.insert(it.toEntity()) }
        val orderedCategories = file.payload.categories
            .map { it.toEntity() }
            .sortedBy { if (it.parentId == null) 0 else 1 }
        orderedCategories.forEach { categoryDao.insert(it) }
        file.payload.records.forEach { r ->
            val entity = r.toEntity()
            recordDao.insert(entity)
            bindTags(entity.id, r.tagNames)
        }
        file.payload.balanceAdjustments.forEach { adjustmentDao.insert(it.toEntity()) }
        // v1 备份缺这两个键时已被解析成空列表，覆盖导入会清空现有模板 / 规则，
        // 与「全量替换」语义一致（见 backup-restore delta）。
        file.payload.templates.forEach { templateDao.insert(it.toEntity()) }
        file.payload.recurringRules.forEach { ruleDao.insert(it.toEntity()) }
        file.payload.budgets.forEach { budgetDao.insert(it.toEntity()) }
        file.payload.counterpartyAliases.forEach {
            aliasDao.insert(
                com.zwz.offlineledger.data.local.entity.CounterpartyAliasEntity(
                    pattern = it.pattern, shortName = it.shortName
                )
            )
        }
        file.payload.ruleGroups.forEach { g ->
            db.ruleDao().insertGroup(
                com.zwz.offlineledger.data.local.entity.RuleGroupEntity(
                    id = g.id, name = g.name, enabled = g.enabled, sortOrder = g.sortOrder
                )
            )
            g.definitions.forEach { d ->
                db.ruleDao().insertDefinition(
                    com.zwz.offlineledger.data.local.entity.RuleEntity(
                        id = d.id, groupId = d.groupId, sortOrder = d.sortOrder,
                        definitionJson = d.definitionJson
                    )
                )
            }
        }
        // 第 198 批：统一关联层随备份还原；旧备份缺键为空列表，
        // 旧 5 列由 FullCsvPlanner / 加密备份转换器补齐成组与成员。
        file.payload.linkGroups.forEach { g ->
            recordLinkDao.insertGroup(
                RecordLinkGroupEntity(g.id, g.groupKey, g.kind, g.status, g.createdAt)
            )
        }
        file.payload.linkMembers.forEach { m ->
            recordLinkDao.insertMembers(
                listOf(RecordLinkMemberEntity(m.groupId, m.recordId, m.role, m.sortOrder))
            )
        }
        // 第 199 批：只写两张分析表，MUST NOT 参与余额 / 统计 / 流水重算。
        file.payload.knotPoints.forEach { k ->
            investmentAnalysisDao.insertKnots(
                listOf(
                    com.zwz.offlineledger.data.local.entity.InvestmentKnotPointEntity(
                        k.id, k.accountId, k.knotAt, k.remainingCents, k.note, k.createdAt
                    )
                )
            )
        }
        file.payload.securities.forEach { x ->
            investmentAnalysisDao.insertSecurities(
                listOf(
                    com.zwz.offlineledger.data.local.entity.SecurityAnalysisEntity(
                        x.id, x.accountId, x.name, x.buyAt, x.sellAt,
                        x.buyAmountCents, x.clearAmountCents, x.feeCents,
                        x.markValueCents, x.markAt, x.note, x.createdAt
                    )
                )
            )
        }
        file.payload.trash.forEach {
            trashDao.insert(
                it.toEntity().toTrash(
                    // 第 134 批 Q5：保留原删除时间；v12 及更早备份缺键按恢复时刻兼容。
                    it.deletedAt ?: System.currentTimeMillis(),
                    joinTagNames(it.tagNames)
                )
            )
        }

        val fkCursor = handle.query("PRAGMA foreign_key_check")
        try {
            if (fkCursor.count > 0) {
                throw IllegalStateException("恢复数据存在悬空外键，已整体回滚")
            }
        } finally {
            fkCursor.close()
        }
        rebuildAllBalancesInternal()
        // 第 103 批：所有 DB 校验通过后，把备份里的分期计划写回 SharedPreferences。
        // 卸载重装 → 恢复加密备份即无需重新录入分期信息；旧备份缺键解析为空列表。
        prefs.installmentPlansRaw = InstallmentCodec.encode(
            InstallmentCodec.normalize(file.payload.installmentPlans.map { it.toPlan() })
        )
        // 第 105 批 2C：回收站配套计划与 payload.trash 一起恢复；
        // v7 及更早备份缺键解析为空列表，回收站流水仍可恢复（只是没有配套分期）。
        prefs.installmentTrashRaw = InstallmentCodec.encode(
            InstallmentCodec.normalize(file.payload.installmentTrashPlans.map { it.toPlan() })
        )
        // 第 134 批 P0：用户配置类偏好白名单写回。安全类（PIN / 应用锁 /
        // 防截屏 / 诊断日志 / 快照口令）刻意不在 BackupPreferences 里，MUST NOT 被覆盖。
        file.payload.preferences?.let { p ->
            prefs.reconcileThresholdCents = p.reconcileThresholdCents
            prefs.reverseColors = p.reverseColors
            prefs.defaultCurrency = p.defaultCurrency
            prefs.hideAmounts = p.hideAmounts
            prefs.textIntakeRulePatch = p.textIntakeRulePatch
            prefs.textIntakeTextCategoryRules = p.textIntakeTextCategoryRules
            prefs.textIntakeAutoCommitEnabled = p.textIntakeAutoCommitEnabled
            prefs.accountPickerLayout = p.accountPickerLayout
            // 默认账户 id MUST 校验存在性，指向已删账户时归零。
            prefs.defaultAccountId = if (
                p.defaultAccountId != 0L && accountDao.byId(p.defaultAccountId) != null
            ) p.defaultAccountId else 0L
        }
        BackupRestoreOutcome(
            BackupExtras(
                preferences = file.payload.preferences,
                virtualBooks = file.payload.virtualBooks
            )
        )
    }

    /**
     * 第 134 批 Q2：恢复后把指向「本机无文件」的 custom 图标引用降级为 null。
     * validIds = 本机已有 uuid ∪ 可选图标包成功落盘的 uuid。
     * preset:<key> 与 auto 一律不动（预制图标随 APK 内置，不需要文件）。
     */
    suspend fun retainCustomIcons(validIds: Set<String>): Int = db.withTransaction {
        var dropped = 0
        accountDao.all().forEach { a ->
            val ref = a.iconRef ?: return@forEach
            if (ref.startsWith("custom:") &&
                ref.removePrefix("custom:") !in validIds
            ) {
                accountDao.clearIconRef(ref)
                dropped++
            }
        }
        dropped
    }


    // ---------------------------------------------------------------
    // 阶段 3：资产与对账的写操作。与阶段 1 的 9 个方法一样，
    // 全部包在 db.withTransaction 内；check_transaction_annotations.py 已同步扩清单。

    /**
     * 对账：生成独立校准 → 重算余额 → 推进锚点，三者同一事务。
     * 差额为 0 时不生成调整记录，但仍推进锚点（账实相符也是一次成功对账）。
     * 锚点只用于缩小核对范围，MUST NOT 参与余额计算。
     */
    suspend fun reconcile(
        accountId: Long,
        actualBalanceCents: Long,
        memo: String,
        source: String = "TAIL_DIFFERENCE",
        thresholdCents: Long = Reconciliation.TAIL_DIFFERENCE_THRESHOLD_CENTS
    ): ReconcileResult = db.withTransaction {
        val acc = accountDao.byId(accountId)
            ?: throw IllegalArgumentException("账户不存在：$accountId")
        require(memo.isNotBlank() || Reconciliation.isTailDifference(
            Reconciliation.difference(acc.balanceCents, actualBalanceCents),
            thresholdCents
        )) { "非尾差校准必须填写备注" }
        val delta = Reconciliation.difference(acc.balanceCents, actualBalanceCents)
        val now = System.currentTimeMillis()
        if (delta != 0L) {
            adjustmentDao.insert(
                BalanceAdjustmentEntity(
                    accountId = accountId,
                    deltaCents = delta,
                    memo = memo,
                    source = source,
                    createdAt = now,
                    // 第 132 批 D：推进锚点前先把「校准前锚点」存进本行，
                    // 撤销时才能精确回退；acc 是事务开头读出的旧值。
                    anchorBeforeAt = acc.lastReconciledAt,
                    anchorBeforeBalanceCents = acc.lastReconciledBalanceCents,
                    hasAnchorSnapshot = true
                )
            )
            rebuildAllBalancesInternal()
        }
        accountDao.updateReconciliationAnchor(accountId, now, actualBalanceCents)
        ReconcileResult(delta, acc.balanceCents, actualBalanceCents, now)
    }

    /** 新增账户后统一重算兜底，保证 balanceCents 与真相源一致。 */
    suspend fun createAccount(a: AccountEntity): Long = db.withTransaction {
        val id = accountDao.insert(a)
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 阶段 7：账户编辑。期初余额是真相源之一，改完 MUST 重算余额缓存；
     * 币种只是标签，不改金额。
     */
    suspend fun updateAccountMeta(
        id: Long,
        name: String,
        includeInTotal: Boolean,
        creditLimitCents: Long?,
        sortOrder: Int,
        initialBalanceCents: Long,
        currencyCode: String,
        cardLast4: String?,
        cardKind: String?,
        iconRef: String? = null,
        /** 第 113 批：null = 关闭账单周期（5 列写回默认）。 */
        billing: com.zwz.offlineledger.core.billing.BillingCycleConfig? = null,
        /** 第 169 批：期初余额起算业务日，null = 未指定。 */
        initialBalanceDate: Int? = null,
        /** 第 186 批：中行流水对方卡号尾 4（多值逗号分隔），null = 清空。 */
        settlementTail4: String? = null,
        /** 第 189 批：投资行识别词（逗号分隔，OR 匹配），null = 清空。 */
        investmentMatchWords: String? = null,
        /** 第 201 批：投资账户品种 DEPOSIT / SECURITY；null = 未指定。 */
        investmentKind: String? = null
    ) = db.withTransaction {
        require(name.isNotBlank()) { "账户名不能为空" }
        accountDao.updateAccountMeta(
            id, name, includeInTotal, creditLimitCents, sortOrder,
            initialBalanceCents, currencyCode, cardLast4, cardKind, iconRef,
            billing?.billingDay, billing?.repaymentMode?.name, billing?.repaymentValue,
            billing?.billingDayIncluded ?: true, billing != null,
            billing?.cutoffHour, initialBalanceDate, settlementTail4,
            investmentMatchWords, investmentKind
        )
        rebuildAllBalancesInternal()
    }

    /** 第 117 批：账单规则时间线（只读账单视图元数据），MUST NOT 触发余额重算。 */
    suspend fun setBillingTimeline(id: Long, timeline: com.zwz.offlineledger.core.billing.BillingTimeline) {
        accountDao.updateBillingTimeline(
            id,
            com.zwz.offlineledger.core.billing.BillingTimelineCodec.encode(timeline)
                .takeIf { it.isNotBlank() }
        )
    }

    /** 阶段 7：显式批量统一币种。只改冗余标签，金额一分不动，事务末尾重算。 */
    suspend fun applyCurrencyToAll(code: String) = db.withTransaction {
        require(code in LedgerCurrency.SUPPORTED) { "不支持的币种：$code" }
        accountDao.updateAllCurrency(code)
        recordDao.updateAllCurrency(code)
        trashDao.updateAllCurrency(code)
        rebuildAllBalancesInternal()
    }

    /** 只归档不物理删；有流水的账户历史明细仍可查。 */
    suspend fun archiveAccount(id: Long) = db.withTransaction {
        accountDao.archiveAccount(id)
    }

    /** 第三批：账户类型选错可改；改完统一重算，净资产归类随新类型生效。 */
    suspend fun updateAccountType(id: Long, type: com.zwz.offlineledger.data.model.AccountType) =
        db.withTransaction {
            accountDao.updateType(id, type)
            rebuildAllBalancesInternal()
        }

    /** 第三批：归档 / 恢复同一个入口，恢复后资产页可重新看到。 */
    suspend fun setAccountArchived(id: Long, archived: Boolean) = db.withTransaction {
        accountDao.setArchived(id, archived)
        rebuildAllBalancesInternal()
    }

    /** 第三批：无流水的账户允许物理删除（重建）；有流水 MUST 走归档。 */
    suspend fun deleteAccountIfUnused(id: Long) = db.withTransaction {
        require(accountDao.linkedRecordCount(id) == 0) { "该账户已有流水，请改用归档" }
        accountDao.deleteById(id)
        // 第 105 批 2C：账户没了，两个列表里挂它的计划 MUST NOT 残留成孤儿。
        val (active, trashed) = InstallmentTrash.dropByAccount(
            InstallmentCodec.decode(prefs.installmentPlansRaw),
            InstallmentCodec.decode(prefs.installmentTrashRaw),
            id
        )
        prefs.installmentPlansRaw = InstallmentCodec.encode(active)
        prefs.installmentTrashRaw = InstallmentCodec.encode(trashed)
        rebuildAllBalancesInternal()
    }

    /** 第三批：账户自定义排序（分组内 sortOrder）。
     *  第 60 批：这句注释里的「同步到记一笔」已作废——记一笔改读 quickOrder。 */
    suspend fun reorderAccounts(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> accountDao.updateSortOrder(id, index) }
        rebuildAllBalancesInternal()
    }

    /** 第 60 批：记一笔优先顺序，一次性写入，MUST NOT 碰 sortOrder。 */
    suspend fun reorderQuickAccounts(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> accountDao.updateQuickOrder(id, index) }
    }

    // ---------------------------------------------------------------
    // 阶段 5：分类管理。复用阶段 1 预留的 isArchived / sortOrder，
    // 零表结构变更、零 Migration。全部包在 withTransaction 内。

    /**
     * 第 121 批：手工 / 外部导入新建分类统一从 MANUAL_CATEGORY_ID_FLOOR 起分配，
     * 给预制段 1..99999 留白。老库已有的小 id 行一个不动，AUTOINCREMENT 空洞仍不回填。
     */
    private suspend fun insertManualCategory(c: CategoryEntity): Long {
        val id = PresetCategorySync.nextManualId(categoryDao.maxId())
        return categoryDao.insert(c.copy(id = id))
    }

    /** 新增分类：最多两级，二级必须有父级且类型从父级继承。 */
    suspend fun createCategory(c: CategoryEntity): Long = db.withTransaction {
        validateCategory(c)
        insertManualCategory(c)
    }

    /** 第 122 批 Q2=B：按 id 分「缺失」与「字段不一致」两组，只读。 */
    suspend fun presetSyncDiff(rows: List<PresetCategoryRow>): PresetSyncDiff {
        val existing = categoryDao.all().map {
            ExistingCategoryRow(it.id, it.name, it.iconName, it.enabled)
        }
        return PresetCategorySync.diff(rows, existing)
    }

    /** 兼容第 121 批调用点：只取缺失组。 */
    suspend fun missingPresetCategories(
        rows: List<PresetCategoryRow>
    ): List<PresetCategoryRow> = presetSyncDiff(rows).missing

    /**
     * 显式补种 + 可选字段同步（第 122 批 Q2=B）。
     *
     * 单事务内：
     *  - missing 二次校验 id 占用，占用则跳过并提示，父先子后插入；
     *  - outdated 二次查行，只写 name / iconName / enabled 三列，
     *    MUST NOT 改 id / type / parentId / level / isArchived / sortOrder / colorHex；
     *  - 行已被物理删除则跳过并提示，MUST NOT 改号、MUST NOT 覆盖、MUST NOT 清空表。
     */
    suspend fun importPresetCategories(
        missing: List<PresetCategoryRow>,
        outdated: List<PresetCategoryRow>
    ): PresetSyncOutcome = db.withTransaction {
        val all = categoryDao.all()
        val byId = all.associateBy { it.id }
        val occupied = all.map { it.id }.toSet()
        val (insertable, skippedInsert) =
            PresetCategorySync.partition(missing, occupied)
        insertable.sortedWith(
            compareBy<PresetCategoryRow> { if (it.parentId == null) 0 else 1 }
                .thenBy { it.id }
        ).forEach { r ->
            categoryDao.insert(
                CategoryEntity(
                    id = r.id,
                    name = r.name,
                    type = RecordType.valueOf(r.type),
                    parentId = r.parentId,
                    level = r.level,
                    iconName = r.iconName,
                    sortOrder = r.sortOrder,
                    enabled = r.enabled
                )
            )
        }
        val skipped = skippedInsert.map { it.id }.toMutableList()
        var updated = 0
        outdated.sortedBy { it.id }.forEach { r ->
            val current = byId[r.id]
            if (current == null) {
                skipped += r.id
            } else {
                // 只写三列：其余字段由 current.copy 原样带走
                categoryDao.update(
                    current.copy(
                        name = r.name,
                        iconName = r.iconName,
                        enabled = r.enabled
                    )
                )
                updated++
            }
        }
        PresetSyncOutcome(insertable.size, updated, skipped)
    }

    suspend fun renameCategory(id: Long, name: String) = db.withTransaction {
        require(name.isNotBlank()) { "分类名不能为空" }
        val current = categoryDao.byId(id) ?: return@withTransaction
        categoryDao.update(current.copy(name = name.trim()))
    }

    /** 只归档不物理删；历史流水的 rootCategoryId 一个字不动。 */
    suspend fun archiveCategory(id: Long) = db.withTransaction {
        categoryDao.archive(id)
    }

    /**
     * 第 51 批：删除分类。
     * 有流水 MUST NOT 物理删（历史 rootCategoryId 会悬空）；
     * 预制分类即使无流水也 MUST NOT 物理删——onCreate 只种一次、无「恢复默认」入口，
     * 删掉后 restoreCategory 影响 0 行，等于不可逆。两类统一转归档。
     * AUTOINCREMENT 留下的 ID 空洞 MUST NOT 回填（见 CategoryDeletionPolicy）。
     */
    suspend fun deleteCategory(id: Long) = db.withTransaction {
        val archive = CategoryDeletionPolicy.shouldArchive(
            linkedRecordCount = categoryDao.linkedRecordCount(id),
            isPreset = SeedData.isPresetCategoryId(id)
        )
        if (archive) {
            categoryDao.archive(id)
        } else {
            categoryDao.deleteById(id)
        }
        rebuildAllBalancesInternal()
    }

    /** 第三批：恢复已归档分类，重新出现在分类管理与记账分类网格。 */
    suspend fun restoreCategory(id: Long) = db.withTransaction {
        categoryDao.setArchived(id, false)
        rebuildAllBalancesInternal()
    }

    /** 批量排序，事务末尾重算兜底（排序不改账，但保持统一写路径）。 */
    suspend fun reorderCategories(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> categoryDao.updateSortOrder(id, index) }
        rebuildAllBalancesInternal()
    }


    // ---------------------------------------------------------------
    // 阶段 6a：模板 / 周期规则。共 9 个写方法，全部包在 db.withTransaction 内，
    // 已同步扩到 scripts/check_transaction_annotations.py 的 WRITE_METHODS。
    // 模板本身不改账，但统一走事务 + 末尾重算，保持「唯一写路径」的一致性；
    // 真正生成流水的两个方法与 insertRecord 完全同构。
    // ---------------------------------------------------------------

    suspend fun createTemplate(t: RecordTemplateEntity): Long = db.withTransaction {
        require(t.name.isNotBlank()) { "模板名不能为空" }
        require(t.amountCents >= 0L) { "模板金额不能为负（可留空，记一笔时再填）" }
        templateDao.insert(t)
    }

    suspend fun updateTemplate(t: RecordTemplateEntity) = db.withTransaction {
        require(t.name.isNotBlank()) { "模板名不能为空" }
        require(t.amountCents >= 0L) { "模板金额不能为负（可留空，记一笔时再填）" }
        templateDao.update(t)
    }

    /** 只归档不物理删；已由它生成的历史流水不受影响。 */
    suspend fun archiveTemplate(id: Long) = db.withTransaction {
        templateDao.archive(id)
    }

    /** 第三批：模板可删除。模板只是预填草稿，不关联历史流水，直接物理删。 */
    suspend fun deleteTemplate(id: Long) = db.withTransaction {
        templateDao.deleteById(id)
    }

    suspend fun reorderTemplates(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> templateDao.updateSortOrder(id, index) }
        rebuildAllBalancesInternal()
    }

    suspend fun createRecurringRule(r: RecurringRuleEntity): Long = db.withTransaction {
        require(r.name.isNotBlank()) { "规则名不能为空" }
        require(r.amountCents > 0L) { "规则金额必须大于 0" }
        ruleDao.insert(r)
    }

    suspend fun updateRecurringRule(r: RecurringRuleEntity) = db.withTransaction {
        require(r.name.isNotBlank()) { "规则名不能为空" }
        require(r.amountCents > 0L) { "规则金额必须大于 0" }
        ruleDao.update(r)
    }

    suspend fun setRuleEnabled(id: Long, enabled: Boolean) = db.withTransaction {
        ruleDao.setEnabled(id, enabled)
    }

    /** 从模板记一笔：与 insertRecord 同一事务、同一 root 解析、同一重算。 */
    suspend fun recordFromTemplate(templateId: Long, atEpochMilli: Long): Long? = db.withTransaction {
        val t = templateDao.byId(templateId) ?: return@withTransaction null
        if (t.isArchived) return@withTransaction null
        // 模板是预填草稿，金额可留空；未填金额的模板 MUST NOT 直接生成流水。
        if (t.amountCents <= 0L) return@withTransaction null
        val id = recordDao.insert(withResolvedRoot(t.toRecordEntity(atEpochMilli)))
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 冷启动按日补记到期规则。
     * 单事务批量插入 + 末尾一次重算；lastGeneratedLocalDate 只在确实生成时推进，
     * 保证幂等且不因「未来 anchor」让规则永久失效。60 天 catch-up 上限见引擎。
     */
    suspend fun applyDueRules(todayLocalDate: Int): Int = db.withTransaction {
        var inserted = 0
        ruleDao.enabled().forEach { rule ->
            val dues = RecurringSchedule.dueDates(
                cadence = rule.cadence,
                dayOfMonth = rule.dayOfMonth,
                dayOfWeek = rule.dayOfWeek,
                anchorLocalDate = rule.anchorLocalDate,
                lastGeneratedLocalDate = rule.lastGeneratedLocalDate,
                todayLocalDate = todayLocalDate
            )
            dues.forEach { due ->
                val ts = RecurringSchedule.toEpochMilli(due)
                recordDao.insert(withResolvedRoot(rule.toRecordEntity(ts, due)))
                inserted++
            }
            if (dues.isNotEmpty()) {
                ruleDao.update(rule.copy(lastGeneratedLocalDate = todayLocalDate))
            }
        }
        if (inserted > 0) rebuildAllBalancesInternal()
        inserted
    }


    // ---------------------------------------------------------------
    // 阶段 6b：预算规则与退款/报销成对模型。
    // 4 个写方法全部包在 db.withTransaction 内；
    // scripts/check_transaction_annotations.py 的 WRITE_METHODS 已扩到 30。
    // ---------------------------------------------------------------

    suspend fun createBudget(b: BudgetEntity): Long = db.withTransaction {
        validateBudget(b)
        budgetDao.insert(b)
    }

    suspend fun updateBudget(b: BudgetEntity) = db.withTransaction {
        validateBudget(b)
        budgetDao.update(b)
    }

    /** 只归档不物理删；历史统计与备份不受影响。 */
    suspend fun archiveBudget(id: Long) = db.withTransaction {
        budgetDao.archive(id)
    }

    /**
     * 对一笔 EXPENSE 发起退款 / 报销，生成一条 SETTLEMENT 流水。
     * 与 insertRecord / recordFromTemplate 完全同构：
     * withResolvedRoot -> recordDao.insert -> rebuildAllBalancesInternal。
     * fromAccountId 留空、toAccountId 为退款到账账户，
     * 于是既有余额聚合 SQL 会把钱加回该账户，一行都不用改。
     *
     * 第 147 批：到账账户可由调用方指定（默认原支出账户＝原路退回）。
     * SETTLEMENT 仍复制原支出 currencyCode（主 spec 646 条），故到账账户
     * MUST 与原支出同币种，否则拒绝写入、账本不变。
     */
    suspend fun recordSettlement(
        originalId: Long,
        amountCents: Long,
        atEpochMilli: Long,
        /** null = 原支出账户（原路退回）。 */
        toAccountId: Long? = null
    ): Long? = db.withTransaction {
        if (amountCents <= 0L) return@withTransaction null
        val original = recordDao.byId(originalId) ?: return@withTransaction null
        if (original.type != RecordType.EXPENSE) return@withTransaction null
        val already = recordDao.settlementTotalFor(originalId)
        if (already + amountCents > original.amountCents) return@withTransaction null
        val targetAccountId = toAccountId ?: original.fromAccountId
            ?: return@withTransaction null
        val targetAccount = accountDao.byId(targetAccountId)
            ?: return@withTransaction null
        if (targetAccount.currencyCode != original.currencyCode) {
            return@withTransaction null
        }
        val ld = LedgerClock.fromEpochMilli(atEpochMilli)
        val entity = RecordEntity(
            type = RecordType.SETTLEMENT,
            amountCents = amountCents,
            categoryId = original.categoryId,
            rootCategoryId = original.rootCategoryId,
            fromAccountId = null,
            toAccountId = targetAccountId,
            timestamp = atEpochMilli,
            localDate = ld.localDate,
            yearMonth = ld.yearMonth,
            note = if (original.note.isBlank()) "报销 / 退款" else "报销 / 退款：" + original.note,
            // 第 148 批 Q5：继承原支出口径。若原支出被排除而退款被计入，
            // 展示层扣退款会让结余凭空增加（既有 SETTLEMENT 聚合 SQL 自带
            // excludeFromStats = 0，继承后自动过滤，账本自洽）。
            excludeFromStats = original.excludeFromStats,
            currencyCode = original.currencyCode,
            counterparty = original.counterparty
        )
        val id = recordDao.insert(withResolvedRoot(entity))
        attachToLinkGroup(
            RecordLinkRegistry.SETTLEMENT_ORIGINAL, originalId,
            RecordLinkRegistry.ROLE_ORIGINAL, id, RecordLinkRegistry.ROLE_SETTLEMENT
        )
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 第 206 批：把一条已导入的 INCOME 行认领为某笔 EXPENSE 的退款。
     *
     * 原地 UPDATE 补齐 SETTLEMENT 必需字段 + 挂 SETTLEMENT_ORIGINAL 关联组，
     * MUST NOT 插入新行、MUST NOT 把原记录送进回收站：
     * 行数 / 金额 / 时间 / 到账账户 / importSource / sourceId 全不变，
     * 银行两笔 = 账本两笔的逐笔对账与导入幂等口径都保持。
     *
     * 统计变化正是本方法目的：type 改 SETTLEMENT 后不再进收入概览，
     * 由既有 3+3 条 SETTLEMENT 聚合按发生期冲减支出；
     * aggregateAccountDeltas 不按 type 分支，账户余额与净资产零影响。
     */
    suspend fun claimRefundForIncome(incomeId: Long, originalId: Long): String? =
        db.withTransaction {
            val income = recordDao.byId(incomeId) ?: return@withTransaction "收入记录不存在"
            val original = recordDao.byId(originalId) ?: return@withTransaction "关联记录不存在"
            val targetAccount = income.toAccountId
                ?.let { accountDao.byId(it) }
            val claimed = recordLinkDao.groupsOfRecord(incomeId).any {
                it.kind == RecordLinkRegistry.SETTLEMENT_ORIGINAL
            }
            val err = RefundClaimRules.validate(
                RefundClaimInput(
                    incomeType = income.type.name,
                    incomeAmountCents = income.amountCents,
                    incomeCurrency = income.currencyCode,
                    incomeToAccountId = income.toAccountId,
                    targetAccountCurrency = targetAccount?.currencyCode,
                    originalType = original.type.name,
                    originalAmountCents = original.amountCents,
                    originalCurrency = original.currencyCode,
                    alreadySettledCents = recordDao.settlementTotalFor(originalId),
                    alreadyClaimed = claimed
                )
            )
            if (err != null) return@withTransaction err
            val entity = income.copy(
                type = RecordType.SETTLEMENT,
                categoryId = original.categoryId,
                rootCategoryId = original.rootCategoryId,
                fromAccountId = null,
                // 第 148 批口径：原支出被排除时退款也排除，净结余不凭空增加。
                excludeFromStats = original.excludeFromStats,
                currencyCode = original.currencyCode,
                counterparty = original.counterparty,
                note = if (original.note.isBlank()) "报销 / 退款"
                    else "报销 / 退款：" + original.note,
                discountCents = null,
                feeCents = null,
                costCents = null,
                costCategoryId = null,
                costRootCategoryId = null,
                principalCents = null
            )
            recordDao.update(withResolvedRoot(withCurrency(entity)))
            attachToLinkGroup(
                RecordLinkRegistry.SETTLEMENT_ORIGINAL, originalId,
                RecordLinkRegistry.ROLE_ORIGINAL, incomeId,
                RecordLinkRegistry.ROLE_SETTLEMENT
            )
            rebuildAllBalancesInternal()
            null
        }

    /**
     * 第 207 批：撤销「认领为退款」，把 SETTLEMENT 行原地改回 INCOME。
     *
     * 与 claimRefundForIncome 严格对称：不删除行、不新增行、不进回收站，
     * 金额 / 时间 / 到账账户 / importSource / sourceId 全不变，
     * 银行逐笔对账与导入去重幂等口径继续保持，可再次认领到正确的支出。
     *
     * 只撤销「导入流水认领来的」退款：importSource 必须非空，且该行在
     * SETTLEMENT_ORIGINAL 组里是 ROLE_SETTLEMENT。由原支出详情页
     * recordSettlement 新插入的退款行不适用（它本来就能直接删除）。
     *
     * 描述字段限制（零改表、无快照列）：认领时分类 / 对方 / 备注 /
     * excludeFromStats 被覆盖成原支出的值，本方法 MUST NOT 假装能逐字段还原；
     * 保留当前值并恢复统计身份：type=INCOME、excludeFromStats=false、
     * 币种由 withCurrency 按入账账户重算、rootCategoryId 由 withResolvedRoot 重算。
     * 撤销后分类 / 对方 / 备注可在编辑态手工校正。
     *
     * 空组（只剩 ORIGINAL）刻意不删：settlementTotalFor / settlementLinksFor /
     * relatedRecordSummary 都只取 ROLE_SETTLEMENT，空组天然无影响；
     * 留着还能让下次认领同一笔支出复用 attachToLinkGroup 的 existing 分支。
     */
    suspend fun undoRefundClaim(recordId: Long): Boolean = db.withTransaction {
        val row = recordDao.byId(recordId) ?: return@withTransaction false
        if (row.type != RecordType.SETTLEMENT) return@withTransaction false
        if (row.importSource.isNullOrBlank()) return@withTransaction false
        val isClaimedSettlement = recordLinkDao.groupsOfRecord(recordId).any {
            it.kind == RecordLinkRegistry.SETTLEMENT_ORIGINAL &&
                it.recordId == recordId &&
                it.role == RecordLinkRegistry.ROLE_SETTLEMENT
        }
        if (!isClaimedSettlement) return@withTransaction false
        recordDao.update(withResolvedRoot(withCurrency(row.copy(
            type = RecordType.INCOME,
            fromAccountId = null,
            excludeFromStats = false
        ))))
        recordLinkDao.removeRole(recordId, RecordLinkRegistry.ROLE_SETTLEMENT)
        rebuildAllBalancesInternal()
        true
    }

    /**
     * 第 150 批：中奖返款 —— 由支出详情页发起，**只新增一条** INCOME。
     *
     * 成本支出是记一笔原页面写出的普通 EXPENSE，本方法 MUST NOT 改动它、
     * MUST NOT 硬编码任何排除标记。银行两笔流水因此与账本两笔逐笔一致，
     * 且没中奖时用户零后续操作（统计里那笔支出正常可见）。
     *
     * 四列由原支出自动带出为历史快照，顶层与分类维度的净结果都能单表
     * SUM 派生；到账填**毛额**，无上界（可远大于成本），到账小于成本放行。
     * 单事务内插恰好一条流水，末尾重算余额；任一校验失败整体回滚。
     */
    suspend fun recordPrizeReturn(
        originalId: Long,
        incomeCents: Long,
        toAccountId: Long,
        atEpochMilli: Long,
        incomeCategoryId: Long?,
        counterparty: String,
        description: String,
        note: String,
        tagNames: List<String>
    ): Long? = db.withTransaction {
        if (incomeCents <= 0L) return@withTransaction null
        val original = recordDao.byId(originalId) ?: return@withTransaction null
        if (original.type != RecordType.EXPENSE) return@withTransaction null
        if (recordDao.prizeReturnFor(originalId) != null) return@withTransaction null
        val account = accountDao.byId(toAccountId) ?: return@withTransaction null
        if (account.currencyCode != original.currencyCode) return@withTransaction null
        val ld = LedgerClock.fromEpochMilli(atEpochMilli)
        val entity = RecordEntity(
            type = RecordType.INCOME,
            amountCents = incomeCents,
            categoryId = incomeCategoryId,
            toAccountId = toAccountId,
            timestamp = atEpochMilli,
            localDate = ld.localDate,
            yearMonth = ld.yearMonth,
            note = note,
            counterparty = counterparty,
            description = description,
            currencyCode = original.currencyCode,
            costCents = original.amountCents,
            costCategoryId = original.categoryId,
            costRootCategoryId = original.rootCategoryId
        )
        val id = recordDao.insert(withResolvedRoot(entity))
        bindTags(id, tagNames)
        attachToLinkGroup(
            RecordLinkRegistry.PRIZE_RETURN, originalId,
            RecordLinkRegistry.ROLE_ORIGINAL, id, RecordLinkRegistry.ROLE_PRIZE_INCOME
        )
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 第 163 批：返红包 / 赠送 —— 由支出详情页发起，**只新增一条** INCOME。
     *
     * 储值卡返红包是商家额外送的购买力（净资产 +20），不是「这笔消费少花了」。
     * 与 recordSettlement（SETTLEMENT 冲减支出）和 recordPrizeReturn
     * （带 costCents 快照、同笔只允许一条）语义都不同：
     * 本方法 MUST NOT 生成 SETTLEMENT、MUST NOT 写 costCents 四列、
     * MUST NOT 改动原支出、MUST NOT 设「累计 ≤ 原金额」上界。
     *
     * 只写统一关联表的一条 GIFT_REBATE 成员（返红包 INCOME → 原成本支出），
     * costCents 恒 null 使 costTotalsForCurrency 的 IS NOT NULL 过滤自动跳过，
     * 因此原支出金额一分不减，统计支出 = 原价之和。
     * 单事务内插恰好一条流水，末尾重算余额；任一校验失败整体回滚。
     */
    suspend fun recordGiftRebate(
        originalId: Long,
        giftCents: Long,
        toAccountId: Long,
        atEpochMilli: Long,
        incomeCategoryId: Long?,
        counterparty: String,
        description: String,
        note: String,
        tagNames: List<String>
    ): Long? = db.withTransaction {
        if (giftCents <= 0L) return@withTransaction null
        val original = recordDao.byId(originalId) ?: return@withTransaction null
        val account = accountDao.byId(toAccountId) ?: return@withTransaction null
        // 第 163 批：校验收敛到纯 JVM 护栏，方便单测覆盖全部分支。
        val invalid = com.zwz.offlineledger.engine.GiftRebateRules.validate(
            giftCents = giftCents,
            originalType = original.type.name,
            originalCurrencyCode = original.currencyCode,
            targetCurrencyCode = account.currencyCode,
            targetArchived = account.isArchived
        )
        if (invalid != null) return@withTransaction null
        val ld = LedgerClock.fromEpochMilli(atEpochMilli)
        val entity = RecordEntity(
            type = RecordType.INCOME,
            amountCents = giftCents,
            categoryId = incomeCategoryId,
            toAccountId = toAccountId,
            timestamp = atEpochMilli,
            localDate = ld.localDate,
            yearMonth = ld.yearMonth,
            note = note,
            counterparty = counterparty,
            description = description,
            currencyCode = original.currencyCode
        )
        val id = recordDao.insert(withResolvedRoot(entity))
        bindTags(id, tagNames)
        attachToLinkGroup(
            RecordLinkRegistry.GIFT_REBATE, originalId,
            RecordLinkRegistry.ROLE_ORIGINAL, id, RecordLinkRegistry.ROLE_GIFT_INCOME
        )
        rebuildAllBalancesInternal()
        id
    }

    /**
     * 第 158 批：权益钱包优先抵扣 —— 由记一笔「用立减金抵扣」入口发起。
     *
     * 权益账户（PREPAID）是我们的钱换了个口袋：优先 100% 抵扣，
     * 余额不足时才同时从权益账户与实付账户扣。两条都是普通 EXPENSE，
     * 金额之和 = 原价，故统计 / 余额 / 分类占比零改动即自洽。
     *
     * 单事务：walletUsed = min(当前余额, 原价)（WalletOffsetMath 纯 JVM 护栏），
     * 100% 时只插 1 条，混合时插 2 条并建 PAYMENT_SPLIT 关联组；
     * 任一校验失败整体回滚，末尾重算余额。
     */
    suspend fun recordWalletOffset(
        originalCents: Long,
        walletAccountId: Long,
        actualAccountId: Long,
        atEpochMilli: Long,
        categoryId: Long?,
        rootCategoryId: Long?,
        counterparty: String,
        description: String,
        note: String,
        tagNames: List<String>
    ): Long? = db.withTransaction {
        val split = WalletOffsetMath.split(
            expectedBalances()[walletAccountId] ?: 0L, originalCents
        ) ?: return@withTransaction null
        val wallet = accountDao.byId(walletAccountId) ?: return@withTransaction null
        val actual = accountDao.byId(actualAccountId) ?: return@withTransaction null
        if (wallet.isArchived || actual.isArchived) return@withTransaction null
        if (wallet.type != AccountType.PREPAID) return@withTransaction null
        if (wallet.currencyCode != actual.currencyCode) return@withTransaction null
        val ld = LedgerClock.fromEpochMilli(atEpochMilli)
        fun base(amountCents: Long, fromAccountId: Long) = RecordEntity(
            type = RecordType.EXPENSE,
            amountCents = amountCents,
            categoryId = categoryId,
            rootCategoryId = rootCategoryId,
            fromAccountId = fromAccountId,
            timestamp = atEpochMilli,
            localDate = ld.localDate,
            yearMonth = ld.yearMonth,
            note = note,
            counterparty = counterparty,
            description = description,
            currencyCode = actual.currencyCode
        )
        val walletId = recordDao.insert(
            withResolvedRoot(base(split.walletCents, walletAccountId))
        )
        bindTags(walletId, tagNames)
        if (split.needsTwoRecords) {
            val actualId = recordDao.insert(
                withResolvedRoot(base(split.actualCents, actualAccountId))
            )
            bindTags(actualId, tagNames)
            createPaymentSplitGroup(walletId, actualId)
        }
        rebuildAllBalancesInternal()
        walletId
    }

    private fun validateBudget(b: BudgetEntity) {
        require(b.name.isNotBlank()) { "预算名不能为空" }
        require(b.limitCents > 0L) { "预算限额必须大于 0" }
        when (b.scope) {
            BudgetScope.TOTAL -> require(b.categoryId == null) { "总预算不应指定分类" }
            BudgetScope.ROOT, BudgetScope.CATEGORY ->
                require(b.categoryId != null) { "分类预算必须指定分类" }
        }
    }

    private suspend fun validateCategory(c: CategoryEntity) {
        require(c.name.isNotBlank()) { "分类名不能为空" }
        require(c.level in 0..1) { "最多两级分类" }
        if (c.level == 0) {
            require(c.parentId == null) { "一级分类不能有父级" }
        } else {
            val parent = c.parentId?.let { categoryDao.byId(it) }
                ?: throw IllegalArgumentException("二级分类必须指定一级父分类")
            require(parent.level == 0) { "父级必须是一级分类" }
            require(parent.type == c.type) { "二级分类的收支类型须与父级一致" }
        }
    }

    // ---------------------------------------------------------------
    private suspend fun expectedBalances(): Map<Long, Long> {
        val deltas = recordDao.aggregateAccountDeltas()
            .associate { it.accountId to it.deltaCents }
        val adjustments = adjustmentDao.allActive().map {
            LedgerAdjustment(it.accountId, it.deltaCents, !it.isRevoked)
        }
        return LedgerEngine.apply(
            accountDao.all().associate { it.id to it.initialBalanceCents },
            deltas,
            adjustments
        )
    }

    /** 唯一余额写入路径；调用方必须已处在 withTransaction 内。 */
    private suspend fun rebuildAllBalancesInternal() {
        val balances = expectedBalances()
        accountDao.all().forEach {
            accountDao.updateBalance(it.id, balances[it.id] ?: it.initialBalanceCents)
        }
    }

    /**
     * 第 23 批：跨来源对账的「疑似匹配」预览。只读、不写库、不自动合并。
     * 口径：金额分完全相同 + 同一账户 + localDate ±1 天 + **同收支方向**（第 178 批）；
     * 刻意不比较备注文本（商户全称与手工简写永远不相等）。
     * 返回候选由使用者逐笔决定「跳过 / 仍导入」，MUST NOT 静默丢弃。
     *
     * 第 178 批：不看方向时，补导 / 重导会把「已有支出」误报给「同额退款行」的候选，
     * 预览默认勾选跳过 → 又静默少一笔。方向一致是疑似匹配的必要前提。
     */
    suspend fun findImportCandidates(rows: List<CsvRow>): List<ImportCandidate> {
        val accounts = accountDao.all().filter { !it.isArchived }
        val refs = toAccountRefs(accounts)
        val out = mutableListOf<ImportCandidate>()
        rows.forEachIndexed { index, row ->
            // 第 63 批：预览路径也按复合匹配；歧义时宁可不报候选，
            // MUST NOT 静默挂到第一张同名卡上。
            val accId = (resolveAccount(refs, parseAccountCell(row.accountName, row.cardLast4))
                as? AccountMatch.Unique)?.ref?.id ?: return@forEachIndexed
            val cents = try {
                Cents.fromYuan(row.amountYuan).value
            } catch (e: IllegalArgumentException) {
                return@forEachIndexed
            }
            val ld = row.date.replace("-", "").toIntOrNull()
                ?: return@forEachIndexed
            val hits = recordDao.importCandidates(
                accId, cents, shiftLocalDate(ld, -1), shiftLocalDate(ld, 1), row.type
            )
            hits.forEach { h ->
                out += ImportCandidate(
                    rowIndex = index, existingId = h.id,
                    existingNote = h.note, localDate = h.localDate,
                    amountCents = h.amountCents
                )
            }
        }
        return out
    }

    /** 第 63 批：Entity → 纯 JVM 账户引用，供 CSV / Firefly 复合匹配复用。 */
    private fun toAccountRefs(
        accounts: List<com.zwz.offlineledger.data.local.entity.AccountEntity>
    ): List<AccountRef> = accounts.map { AccountRef(it.id, it.name, it.cardLast4) }

    /** Int 型 YYYYMMDD 的跨月安全日期平移；纯 JVM，不碰设备时区。 */
    private fun shiftLocalDate(ld: Int, days: Long): Int {
        val s = ld.toString().padStart(8, '0')
        val d = java.time.LocalDate.of(
            s.substring(0, 4).toInt(), s.substring(4, 6).toInt(),
            s.substring(6, 8).toInt()
        ).plusDays(days)
        return d.year * 10000 + d.monthValue * 100 + d.dayOfMonth
    }

    /**
     * 阶段 6c-2：账单导入。单事务批量写入 + 末尾一次重算，
     * 任一行解析失败整体回滚。
     * 第 23 批：去重优先按 records(importSource, sourceId) 复合唯一键，
     * 旧 CSV 没带来源列时用「账户 + 金额 + 日期 + 备注」派生 sourceId，
     * 再叠加原有四元组判重；每条都经过 withResolvedRoot，不新开写余额分支。
     */
    suspend fun importRecords(rows: List<CsvRow>): CsvImportOutcome = db.withTransaction {
        val accounts = accountDao.all().filter { !it.isArchived }
        val refs = toAccountRefs(accounts)
        val categories = categoryDao.all()
        val aliases = aliasDao.all()
        var written = 0
        var skipped = 0
        rows.forEach { row ->
            // 第 63 批：按 (name, cardLast4) 复合匹配；同名且没带卡号时
            // MUST 报错让使用者补列，MUST NOT 静默归到第一张卡。
            val accountId = when (
                val m = resolveAccount(refs, parseAccountCell(row.accountName, row.cardLast4))
            ) {
                is AccountMatch.Unique -> m.ref.id
                is AccountMatch.Missing -> throw IllegalArgumentException(m.reason)
                is AccountMatch.Ambiguous -> throw IllegalArgumentException(m.reason)
            }
            val root = categories.firstOrNull {
                it.level == 0 && !it.isArchived && it.name == row.categoryRoot
            } ?: throw IllegalArgumentException("一级分类不存在：" + row.categoryRoot)
            val child = if (row.category.isBlank()) null else
                categories.firstOrNull {
                    it.level == 1 && !it.isArchived && it.parentId == root.id &&
                        it.name == row.category
                } ?: throw IllegalArgumentException(
                    "二级分类不存在于「" + row.categoryRoot + "」下：" + row.category
                )
            val ld = row.date.replace("-", "").toIntOrNull()
                ?: throw IllegalArgumentException("日期非法：" + row.date)
            val amountCents = Cents.fromYuan(row.amountYuan).value
            val type = RecordType.valueOf(row.type)
            val sourceId = row.sourceId.ifBlank { row.duplicateKey() }
            val importSource = row.importSource.ifBlank { "CSV" }
            val already = recordDao.countByImportSource(importSource, sourceId) > 0 ||
                recordDao.countDuplicate(accountId, amountCents, ld, row.note) > 0
            if (already) {
                skipped++
                return@forEach
            }
            val entity = RecordEntity(
                type = type,
                amountCents = amountCents,
                categoryId = child?.id ?: root.id,
                rootCategoryId = root.id,
                fromAccountId = if (type == RecordType.EXPENSE) accountId else null,
                toAccountId = if (type == RecordType.INCOME) accountId else null,
                timestamp = RecurringSchedule.toEpochMilli(ld),
                localDate = ld,
                yearMonth = ld / 100,
                note = row.note,
                description = row.description,
                excludeFromStats = false,
                counterparty = CounterpartyNormalizer.normalize(row.counterparty, aliases),
                importSource = importSource,
                sourceId = sourceId,
                discountCents = row.discountYuan.takeIf { it.isNotBlank() }
                    ?.let { Cents.fromYuan(it).value },
                feeCents = row.feeYuan.takeIf { it.isNotBlank() }
                    ?.let { Cents.fromYuan(it).value }
            )
            val newId = recordDao.insert(withResolvedRoot(entity))
            bindTags(newId, splitTagNames(row.tags))
            written++
        }
        rebuildAllBalancesInternal()
        CsvImportOutcome(written, skipped)
    }

    /**
     * 第 170 批：中行流水导入前的只读重复检测。
     * 全部命中说明同一份文件已导入过，预览 MUST NOT 再次改写期初。
     */
    suspend fun bocDuplicateCount(cardLast4: String, sourceKeys: List<String>): Int =
        sourceKeys.count {
            recordDao.countByImportSourceAnywhere("BOC", "BOC|$cardLast4|$it") > 0
        }

    /**
     * 第 170 批：中行流水导入 + 期初余额/起算日自动前移。
     *
     * 单事务顺序：更新 accounts.initialBalanceCents / initialBalanceDate
     * → 逐行写流水 → 末尾一次 rebuildAllBalancesInternal()。
     * MUST NOT 拆事务、MUST NOT 直接写 balanceCents、MUST NOT 生成 BalanceAdjustment。
     * 任一行非法 / 账户无效 / 写入异常 → 整体回滚，账本零改动。
     */
    suspend fun importBocStatement(
        accountId: Long,
        rows: List<CsvRow>,
        timestamps: List<Long>,
        newInitialBalanceCents: Long,
        newInitialBalanceDate: Int?,
        cardLast4: String,
        /** 第 186 批：行下标 → 本金快照（分）；仅 INVESTMENT 行使用。 */
        investmentPrincipals: Map<Int, Long> = emptyMap(),
        /** 第 186 批：行下标 → 投资账户 id；仅 INVESTMENT 行使用。 */
        investmentAccountIds: Map<Int, Long> = emptyMap(),
        /** 第 186 批：购买方向（活期→投资账户）的行下标；其余为到期 / 清仓方向。 */
        investmentBuyIndexes: Set<Int> = emptySet(),
        /** 第 188 批：到期行下标 → 买入行下标；导入预览人工确认后才传，MUST NOT 自动挑。 */
        /** 第 195 批：预览里人工标「最终结算」的行下标；重算时强制判为结算行。 */
        investmentFinalSettlementIndexes: Set<Int> = emptySet()
    ): CsvImportOutcome = db.withTransaction {
        // 第 181 批：时间列表 MUST 与行列表严格同序等长，错位会让整批时间串到别的记录上。
        if (timestamps.size != rows.size) {
            throw IllegalArgumentException("中行导入时间列与数据行数不一致，整批未导入")
        }
        if (rows.isEmpty()) return@withTransaction CsvImportOutcome(0, 0)
        val account = accountDao.byId(accountId)
            ?: throw IllegalArgumentException("目标账户不存在")
        if (account.isArchived) throw IllegalArgumentException("目标账户已归档")
        val categories = categoryDao.all()
        val aliases = aliasDao.all()
        var written = 0
        var skipped = 0
        // 第 195 批：导入当下 MUST NOT 推算本金。年份倒序 + 跨年时买入行尚未入库，
        // 任何「关联买入 / 取账户当前余额」都会算出假收益或打穿投资账户。
        // 安全默认：所有 INVESTMENT 行 principal = amount（gain=0），
        // 真正的本金由末尾 recomputeInvestmentPrincipalsInternal() 按全库成本池重算。
        val principalByIndex = rows.indices.associateWith { index ->
            Cents.fromYuan(rows[index].amountYuan).value
        }

        // 真相源前移：与流水写入同事务，中途失败会一起回滚。
        accountDao.updateInitialBalance(
            accountId, newInitialBalanceCents, newInitialBalanceDate
        )

        // 第 188 批：行下标 → 新记录 id；循环结束后才能回写互链（买入行可能排在后面）。
        val newIds = HashMap<Int, Long>()
        rows.forEachIndexed { index, row ->
            val type = RecordType.valueOf(row.type)
            if (type != RecordType.EXPENSE && type != RecordType.INCOME &&
                type != RecordType.INVESTMENT) {
                throw IllegalArgumentException("中行导入只支持 EXPENSE / INCOME / INVESTMENT")
            }
            // 第 186 批：INVESTMENT 行不带分类，MUST NOT 走一级分类校验。
            val root = if (type == RecordType.INVESTMENT) null else {
                categories.firstOrNull {
                    it.level == 0 && !it.isArchived && it.name == row.categoryRoot &&
                        it.type == type
                } ?: throw IllegalArgumentException("一级分类不存在：" + row.categoryRoot)
            }
            // 第 185 批：关键词建议精确到二级时找子类；
            // 本机没有该子类就回退一级 root.id，MUST NOT 抛异常破坏单事务。
            val child = if (root == null || row.category.isBlank()) null else {
                categories.firstOrNull {
                    it.level == 1 && it.parentId == root.id &&
                        !it.isArchived && it.name == row.category
                }
            }
            val ld = row.date.replace("-", "").toIntOrNull()
                ?: throw IllegalArgumentException("日期非法：" + row.date)
            val amountCents = Cents.fromYuan(row.amountYuan).value
            val sourceId = "BOC|$cardLast4|" + row.sourceId
            // 第 178 批：BOC 每行自带稳定流水号（日期时间|金额|余额|交易名称），
            // 只以它判幂等。MUST NOT 再叠「账户+金额+日期+备注」四元组：
            // 同日同额同渠道的「消费 / POS退货」两行四元组完全相同、方向相反，
            // 叠判会在同一事务内把后写的退款静默跳过，B₀ 却仍按整份 Δ 前移 →
            // 账本少一笔钱且三道自检全过、无任何报错（2023 年 1/5 唯品会 181 元实例）。
            val already = recordDao.countByImportSourceAnywhere("BOC", sourceId) > 0
            if (already) {
                skipped++
                return@forEachIndexed
            }
            // 第 186 批：INVESTMENT 的双账户由余额链方向 + 投资账户决定。
            // 银行 EXPENSE 方向（购买）= 活期→投资账户；INCOME 方向（到期/清仓）= 反向。
            val investAccountId = investmentAccountIds[index]
            val buyDirection = index in investmentBuyIndexes
            val principalCents = if (type == RecordType.INVESTMENT)
                principalByIndex[index] else null
            if (type == RecordType.INVESTMENT && investAccountId == null) {
                throw IllegalArgumentException("投资行缺投资账户：" + row.sourceId)
            }
            val entity = RecordEntity(
                type = type,
                amountCents = amountCents,
                categoryId = if (type == RecordType.INVESTMENT) null else child?.id ?: root!!.id,
                rootCategoryId = if (type == RecordType.INVESTMENT) null else root!!.id,
                fromAccountId = when (type) {
                    RecordType.EXPENSE -> accountId
                    RecordType.INVESTMENT -> if (buyDirection) accountId else investAccountId
                    else -> null
                },
                toAccountId = when (type) {
                    RecordType.INCOME -> accountId
                    RecordType.INVESTMENT -> if (buyDirection) investAccountId else accountId
                    else -> null
                },
                // 第 181 批：写 CSV 的真实交易时间，MUST NOT 固定 12:00
                // （RecurringSchedule.toEpochMilli 仍供周期补记 / 模板作 12:00 兜底）。
                timestamp = timestamps[index],
                localDate = ld,
                yearMonth = ld / 100,
                note = row.note,
                description = row.description,
                excludeFromStats = false,
                counterparty = CounterpartyNormalizer.normalize(row.counterparty, aliases),
                importSource = "BOC",
                sourceId = sourceId,
                principalCents = principalCents
            )
            newIds[index] = recordDao.insert(withResolvedRoot(entity))
            written++
        }
        // 第 195 批：每次导入末尾自动重算该账户成本池（幂等）。早期批次因买入行
        // 还没导入仍是「暂定无损益」，等更旧年份文件导完自动收敛，无需人工干预。
        val forced = investmentFinalSettlementIndexes.mapNotNull { newIds[it] }.toSet()
        recomputeInvestmentPrincipalsInternal(forced)
        rebuildAllBalancesInternal()
        CsvImportOutcome(written, skipped)
    }

    /**
     * 第 195 批：账户级成本池重算的公开入口（设置页手动触发）。
     * 单事务：只读全库 INVESTMENT 行 → 纯 JVM 重算 → 单列回写 principalCents
     * → rebuildAllBalancesInternal()。不动金额 / 账户 / 时间 / sourceId / 分类 / 口径列。
     */
    /**
     * 第 199 批：分析层写路径。事务内只写两张独立分析表，
     * MUST NOT 触碰 records / trash / accounts / balance_adjustments / 余额重算。
     * 交叉验证结果一律纯会话派生，不入库。
     */
    suspend fun saveKnotPoint(k: com.zwz.offlineledger.data.local.entity.InvestmentKnotPointEntity): Long =
        db.withTransaction { investmentAnalysisDao.insertKnot(k) }

    suspend fun deleteKnotPoint(id: Long) = db.withTransaction {
        investmentAnalysisDao.deleteKnot(id)
    }

    suspend fun saveSecurityAnalysis(s: com.zwz.offlineledger.data.local.entity.SecurityAnalysisEntity): Long =
        db.withTransaction { investmentAnalysisDao.insertSecurity(s) }

    suspend fun deleteSecurityAnalysis(id: Long) = db.withTransaction {
        investmentAnalysisDao.deleteSecurity(id)
    }

    /**
     * 第 205 批：编辑保存路径复用同一重算器。
     * forcedSettlementIds 只承载「本次保存时人工勾了最终结算」的语义，
     * 与导入预览传来的 forced 完全同构；MUST NOT 从旧 principal 列反推。
     */
    suspend fun rebuildInvestmentPrincipals(
        forcedSettlementIds: Set<Long> = emptySet()
    ): Int = db.withTransaction {
        val changed = recomputeInvestmentPrincipalsInternal(forcedSettlementIds)
        rebuildAllBalancesInternal()
        changed
    }

    /** 事务内共用的重算实现；MUST NOT 自己开 withTransaction。 */
    private suspend fun recomputeInvestmentPrincipalsInternal(forcedSettlementIds: Set<Long>): Int {
        val investIds = accountDao.all()
            .filter { it.type == com.zwz.offlineledger.data.model.AccountType.INVESTMENT }
            .map { it.id }.toSet()
        if (investIds.isEmpty()) return 0
        val all = recordDao.investmentRowsForPool()
        // 投资账户 = 买入行的 toAccountId / 取回行的 fromAccountId。
        // 第 196 批：principalCents 是纯派生列，重算 MUST NOT 读旧值做判定。
        // 原「principal != amount ⇒ 人工结算」会把第 194 批写坏的旧本金（账户余额）
        // 误当成人工确认，导致负收益复活；已删除，仅保留导入预览传来的 forced 集合。
        val byAccount = all.groupBy { e ->
            if (e.toAccountId != null && e.toAccountId in investIds) e.toAccountId
            else e.fromAccountId
        }
        var changed = 0
        byAccount.forEach { (accId, list) ->
            if (accId == null || accId !in investIds) return@forEach
            val rows = list.map { e ->
                val isBuy = e.toAccountId != null && e.toAccountId in investIds
                InvestmentPoolRow(
                    key = e.id,
                    localDate = e.localDate,
                    timestamp = e.timestamp,
                    amountCents = e.amountCents,
                    isBuy = isBuy,
                    finalSettlement = e.id in forcedSettlementIds
                )
            }
            val result = InvestmentPool.recompute(rows)
            result.principals.forEach { (id, p) ->
                if (recordDao.principalOf(id) != p) {
                    recordDao.updatePrincipalCents(id, p)
                    changed++
                }
            }
        }
        return changed
    }

    /**
     * 修正 1 / 对齐 A：内部转账配对收敛。
     *
     * 单事务：保留侧以 existing.copy 改 TRANSFER → 另一侧 toTrash + deleteById
     * → 末尾一次 rebuildAllBalancesInternal()。
     * MUST NOT 触碰 initialBalanceCents / initialBalanceDate / lastReconciledBalanceCents，
     * MUST NOT 生成校准记录；EXPENSE(A,-X)+INCOME(B,+X) 与 TRANSFER(A→B,X) 净变动等价。
     * used 集合防止人工确认时同一 id 被两对复用。
     */
    suspend fun pairBocTransfers(pairs: List<BocTransferPair>): Int = db.withTransaction {
        val used = mutableSetOf<Long>()
        var done = 0
        pairs.forEach { p ->
            if (p.keepId in used || p.removeId in used) return@forEach
            val keep = recordDao.byId(p.keepId) ?: return@forEach
            val remove = recordDao.byId(p.removeId) ?: return@forEach
            if (keep.type != RecordType.EXPENSE && keep.type != RecordType.INCOME) return@forEach
            if (remove.type != RecordType.EXPENSE && remove.type != RecordType.INCOME) return@forEach
            if (keep.importSource != "BOC" || remove.importSource != "BOC") return@forEach
            if (keep.amountCents != remove.amountCents) return@forEach

            val updated = keep.copy(
                type = RecordType.TRANSFER,
                fromAccountId = p.fromAccountId,
                toAccountId = p.toAccountId,
                categoryId = null,
                rootCategoryId = null,
                discountCents = null,
                feeCents = null
            )
            val snapshot = joinTagNames(db.tagDao().namesForRecord(remove.id))
            trashDao.insert(remove.toTrash(System.currentTimeMillis(), snapshot))
            recordDao.deleteById(remove.id)
            recordDao.update(withResolvedRoot(updated))
            used += keep.id
            used += remove.id
            done++
        }
        rebuildAllBalancesInternal()
        done
    }

    /**
     * 第 22 批：Firefly III 6.6.x transactions.csv 迁移。
     * 单事务：按需新建账户 / 两级分类 -> 批量写流水 -> 末尾重算余额。
     * 第 23 批：幂等改由 records(importSource, sourceId) 复合唯一索引保证，
     * 不再依赖备注前缀；备注里的 ff3:<journal_id> 仅作人类可读线索。
     * 第 74 批：映射到已有账户时期初改为三态策略（保持 / 覆盖 / 差额调整），
     * 并修掉「改名映射静默不覆盖」的 `targetName == name` 暗条件。
     */
    suspend fun importFirefly(
        plan: FireflyPlan,
        mapping: FireflyMapping
    ): FireflyImportOutcome = db.withTransaction {
        val existingAccounts = accountDao.all()
        val existingCategories = categoryDao.all()
        val aliases = aliasDao.all()
        val accountIds = HashMap<String, Long>()
        var newAccounts = 0
        var openingsApplied = 0
        var openingsSkipped = 0

        val openingBySource = HashMap<String, Long>()
        plan.entries.filter { it.kind == FireflyKind.OPENING }.forEach { e ->
            val cents = Cents.fromYuan(e.amountYuan).value
            openingBySource[e.accountName] = (openingBySource[e.accountName] ?: 0L) + cents
        }

        plan.accountNames.forEach { name ->
            val choice = mapping.accounts[name]
            val targetName = choice?.targetName.orEmpty()
            if (targetName.isNotBlank()) {
                // 第 63 批：映射目标按 (name, cardLast4) 复合匹配，
                // 同名两卡靠 choice.targetCardLast4 精确落位。
                val hit = existingAccounts.firstOrNull {
                    it.name == targetName &&
                        (choice?.targetCardLast4 == null ||
                            it.cardLast4 == choice?.targetCardLast4)
                } ?: throw IllegalArgumentException("账户映射目标不存在：" + targetName)
                accountIds[name] = hit.id
                val opening = openingBySource[name]
                if (opening != null) {
                    when (mapping.openingPolicy) {
                        FireflyOpeningPolicy.KEEP -> openingsSkipped++
                        FireflyOpeningPolicy.OVERWRITE -> {
                            // Q3A：不再要求 targetName == name，改名映射同样生效。
                            // 注意这会重写余额真相源，已有流水的账户全部历史余额平移。
                            accountDao.update(hit.copy(initialBalanceCents = opening))
                            openingsApplied++
                        }
                        FireflyOpeningPolicy.ADJUST -> {
                            // Q2A「差额调整」：不动 initialBalanceCents（历史起点保持），
                            // 走既有调整机制把「FF3 期初 - 当前期初」补进去。
                            // 末尾 rebuildAllBalancesInternal() 会把 adjustments 计入。
                            // 幂等：同一账户已有 FIREFLY_OPENING 调整时不再插第二条，
                            // 否则第二次导入同一份文件会把差额重复累加。
                            val already = adjustmentDao.allActive().any {
                                it.accountId == hit.id && it.source == "FIREFLY_OPENING"
                            }
                            val delta = opening - hit.initialBalanceCents
                            if (!already && delta != 0L) {
                                adjustmentDao.insert(
                                    BalanceAdjustmentEntity(
                                        accountId = hit.id,
                                        deltaCents = delta,
                                        memo = "Firefly III 期初差额调整",
                                        source = "FIREFLY_OPENING",
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                            }
                            openingsApplied++
                        }
                    }
                }
            } else {
                val type = try {
                    AccountType.valueOf(choice?.type ?: "ASSET")
                } catch (e: IllegalArgumentException) {
                    AccountType.ASSET
                }
                val opening = openingBySource[name] ?: 0L
                // 第 123 批：FF3 原始名拆成纯名 + 卡号后四位。
                // plan.accountNames / openingBySource / inferAccountType 仍吃原始 name，
                // 这里只改落库的两个字段，MUST NOT 动其它账户属性。
                // 注意：局部变量声明 MUST 在 accountDao.insert( 之外，
                //  Kotlin 不允许把 val 声明塞进函数实参位置。
                val parsed = FireflyAccountName.parse(name)
                val id = accountDao.insert(
                    // 第 61 批：导入建账户原先没写 cardKind / quickOrder，
                    // 导致导入来的账户在记一笔里没有「储 / 信」小标志。
                    // 保守默认：LIABILITY 归信用卡（信用负债即信用卡类），
                    // ASSET 不猜（微信零钱 / 支付宝 / 储蓄卡混在一起，猜了会误标）。
                    // 使用者可在编辑页随时改成「不设 / 储蓄卡 / 信用卡」。
                    AccountEntity(
                        name = parsed.pureName,
                        cardLast4 = parsed.cardLast4,
                        type = type,
                        initialBalanceCents = opening,
                        currencyCode = "CNY",
                        includeInTotal = true,
                        sortOrder = existingAccounts.size + newAccounts,
                        quickOrder = existingAccounts.size + newAccounts,
                        cardKind = if (type == AccountType.LIABILITY) "CREDIT" else null
                    )
                )
                accountIds[name] = id
                newAccounts++
                if (openingBySource.containsKey(name)) openingsApplied++
            }
        }

        val categoryIds = HashMap<String, Pair<Long, Long?>>()
        val createdRoots = HashMap<String, CategoryEntity>()
        val createdChildren = HashMap<String, Long>()
        var newCategories = 0
        plan.categoryKeys.forEach { ck ->
            val choice = mapping.categories[ck.key()]
            if (choice != null && choice.skip) return@forEach
            val type = RecordType.valueOf(ck.type)
            // 第 74 批（Q1A）：使用者通过全量分类选择器按 id 精确映射到
            // 已有/预制分类（可一级可二级）。命中后直接用该 id，
            // MUST NOT 再按名字新建/复用，也 MUST NOT 把 FF3 的二级名挂成新子类。
            val selectedId = choice?.targetCategoryId
            if (selectedId != null) {
                val hit = existingCategories.firstOrNull {
                    it.id == selectedId && !it.isArchived
                } ?: throw IllegalArgumentException(
                    "分类映射目标不存在：" + (choice?.targetDisplayName ?: selectedId)
                )
                require(hit.type == type) {
                    "分类映射类型不一致：「" + hit.name + "」不是 " + type
                }
                val rootId = if (hit.level == 0) hit.id else (hit.parentId ?: hit.id)
                // second 为 null 表示「只选一级」，与既有写流水
                // `pair?.second ?: pair?.first` 的语义完全兼容。
                categoryIds[ck.key()] = Pair(
                    rootId,
                    if (hit.level == 1) hit.id else null
                )
                return@forEach
            }
            // 未选已有分类 → 保留「按原名自动新建 / 同名一级自动复用」旧路径。
            val rootName = choice?.targetRoot?.takeIf { it.isNotBlank() } ?: ck.root
            val rootKey = ck.type + "|" + rootName
            val resolvedRoot: CategoryEntity =
                existingCategories.firstOrNull {
                    it.level == 0 && !it.isArchived && it.type == type && it.name == rootName
                } ?: createdRoots[rootKey] ?: run {
                    val id = insertManualCategory(
                        CategoryEntity(
                            name = rootName, type = type, level = 0, parentId = null,
                            sortOrder = existingCategories.size + newCategories
                        )
                    )
                    val created = CategoryEntity(
                        id = id, name = rootName, type = type, level = 0
                    )
                    createdRoots[rootKey] = created
                    newCategories++
                    created
                }
            var childId: Long? = null
            if (ck.child.isNotBlank()) {
                val childKey = rootKey + "|" + ck.child
                val hit = existingCategories.firstOrNull {
                    it.level == 1 && !it.isArchived && it.type == type &&
                        it.parentId == resolvedRoot.id && it.name == ck.child
                }
                childId = hit?.id ?: createdChildren[childKey] ?: run {
                    val id = insertManualCategory(
                        CategoryEntity(
                            name = ck.child, type = type, level = 1,
                            parentId = resolvedRoot.id,
                            sortOrder = existingCategories.size + newCategories
                        )
                    )
                    createdChildren[childKey] = id
                    newCategories++
                    id
                }
            }
            categoryIds[ck.key()] = Pair(resolvedRoot.id, childId)
        }

        var written = 0
        var skipped = 0
        plan.entries.forEach { e ->
            if (e.kind == FireflyKind.OPENING || e.kind == FireflyKind.SKIPPED) {
                return@forEach
            }
            val accId = accountIds[e.accountName]
                ?: throw IllegalArgumentException("账户未映射：" + e.accountName)
            val toId = e.toAccountName?.let { accountIds[it] }
            if (e.kind == FireflyKind.TRANSFER && toId == null) {
                throw IllegalArgumentException("转账转入账户未映射：" + (e.toAccountName ?: ""))
            }
            val amountCents = Cents.fromYuan(e.amountYuan).value
            if (amountCents <= 0L) {
                throw IllegalArgumentException("第 " + e.lineNo + " 行金额必须大于 0")
            }
            if (recordDao.countByImportSource("FIREFLY_III", e.journalId) > 0) {
                skipped++
                return@forEach
            }
            val pair = categoryIds[e.categoryKey]
            val type = when (e.kind) {
                FireflyKind.EXPENSE -> RecordType.EXPENSE
                FireflyKind.INCOME -> RecordType.INCOME
                FireflyKind.TRANSFER -> RecordType.TRANSFER
                else -> throw IllegalArgumentException("不支持的迁移类型")
            }
            val entity = RecordEntity(
                type = type,
                amountCents = amountCents,
                categoryId = pair?.second ?: pair?.first,
                rootCategoryId = pair?.first,
                fromAccountId = if (type == RecordType.EXPENSE || type == RecordType.TRANSFER) {
                    accId
                } else null,
                toAccountId = if (type == RecordType.INCOME) accId else toId,
                timestamp = e.epochMilli,
                localDate = e.localDate,
                yearMonth = e.yearMonth,
                note = e.note,
                description = e.description,
                excludeFromStats = false,
                counterparty = CounterpartyNormalizer.normalize(e.counterparty, aliases),
                importSource = "FIREFLY_III",
                sourceId = e.journalId
            )
            val newId = recordDao.insert(withResolvedRoot(entity))
            bindTags(newId, splitTagNames(e.tags))
            written++
        }
        rebuildAllBalancesInternal()
        FireflyImportOutcome(
            written, skipped, newAccounts, newCategories,
            openingsApplied, openingsSkipped
        )
    }

    private suspend fun withResolvedRoot(record: RecordEntity): RecordEntity {
        val withRoot = if (record.categoryId == null) record else {
            val map: Map<Long, LedgerCategory> = categoryDao.all().associate {
                it.id to LedgerCategory(it.id, it.name, it.type, it.parentId, it.level)
            }
            val rootId = CategoryTree.resolveRootId(record.categoryId, map)
            record.copy(rootCategoryId = rootId)
        }
        return withCurrency(withRoot)
    }

    /**
     * 流水币种 = 关联账户币种，只是标签，不参与金额运算。
     * aggregateAccountDeltas() 与余额重算 MUST NOT 按币种过滤。
     */
    private suspend fun withCurrency(record: RecordEntity): RecordEntity {
        val from = record.fromAccountId?.let { accountDao.byId(it) }
        val to = record.toAccountId?.let { accountDao.byId(it) }
        if (record.type == RecordType.TRANSFER && from != null && to != null) {
            require(from.currencyCode == to.currencyCode) {
                "转账双方币种必须一致（" + from.currencyCode + " → " + to.currencyCode + "）"
            }
        }
        val cc = when (record.type) {
            RecordType.EXPENSE -> from?.currencyCode
            RecordType.INCOME, RecordType.SETTLEMENT, RecordType.TRANSFER,
            RecordType.INVESTMENT -> to?.currencyCode
        } ?: LedgerCurrency.DEFAULT
        return record.copy(currencyCode = cc)
    }

    // ---------------------------------------------------------------
    // 第 142 批：全量 CSV 包（单文件明文 ZIP）。
    // 导出只做「实体 -> 稳定名行」投影，不带任何 rowid；重建复用 importBackup
    // 的单事务全量替换，不新开第二套写库路径。
    // ---------------------------------------------------------------
    suspend fun exportFullCsvPackage(
        icons: List<IconPackCodec.IconEntry> = emptyList()
    ): ByteArray {
        val accounts = accountDao.all()
        val categories = categoryDao.all()
        val records = recordDao.all()
        val tags = db.tagDao().all()
        val budgets = budgetDao.all()
        val templates = templateDao.all()
        val recurringRules = ruleDao.all()
        val aliases = aliasDao.all()
        val accountById = accounts.associateBy { it.id }
        val categoryById = categories.associateBy { it.id }
        val recordKeys = records.map { it.id.toString() }.toSet()
        fun b(v: Boolean): String = if (v) "1" else "0"
        fun n(v: Long?): String = v?.toString() ?: ""
        fun s(v: String?): String = v ?: ""
        fun accountKey(id: Long?): String = id?.let { accountById[it] }
            ?.let { FullCsvKeys.account(it.name, it.cardLast4) }.orEmpty()
        fun categoryKey(id: Long?): String = id?.let { categoryById[it] }?.let { c ->
            val parent = c.parentId?.let { categoryById[it] }?.name
            FullCsvKeys.category(c.type.name, parent, c.name)
        }.orEmpty()
        fun rootKeyOf(r: RecordEntity): String =
            categoryKey(r.rootCategoryId ?: r.categoryId)

        val accountRows = accounts.map { a ->
            mapOf(
                "key" to FullCsvKeys.account(a.name, a.cardLast4),
                "name" to a.name,
                "cardLast4" to s(a.cardLast4),
                "type" to a.type.name,
                "initialBalanceCents" to a.initialBalanceCents.toString(),
                "currencyCode" to a.currencyCode,
                "creditLimitCents" to n(a.creditLimitCents),
                "includeInTotal" to b(a.includeInTotal),
                "isArchived" to b(a.isArchived),
                "sortOrder" to a.sortOrder.toString(),
                "quickOrder" to a.quickOrder.toString(),
                "cardKind" to s(a.cardKind),
                "billingDay" to n(a.billingDay?.toLong()),
                "repaymentMode" to s(a.repaymentMode),
                "repaymentValue" to n(a.repaymentValue?.toLong()),
                "billingDayIncluded" to b(a.billingDayIncluded),
                "billingCycleEnabled" to b(a.billingCycleEnabled),
                "billingCutoffHour" to n(a.billingCutoffHour?.toLong()),
                "billingCycleTimelineRaw" to s(a.billingCycleTimelineRaw),
                "iconRef" to s(a.iconRef),
                "initialBalanceDate" to n(a.initialBalanceDate?.toLong()),
                "settlementTail4" to s(a.settlementTail4),
                "investmentMatchWords" to s(a.investmentMatchWords),
                "investmentKind" to s(a.investmentKind)
            )
        }
        val categoryRows = categories.map { c ->
            val parentName = c.parentId?.let { categoryById[it] }?.name
            mapOf(
                "key" to FullCsvKeys.category(c.type.name, parentName, c.name),
                "presetId" to (if (SeedData.isPresetCategoryId(c.id)) c.id.toString() else ""),
                "name" to c.name,
                "parentKey" to (parentName?.let {
                    FullCsvKeys.category(c.type.name, null, it)
                } ?: ""),
                "type" to c.type.name,
                "level" to c.level.toString(),
                "iconName" to c.iconName,
                "colorHex" to c.colorHex,
                "sortOrder" to c.sortOrder.toString(),
                "isArchived" to b(c.isArchived),
                "enabled" to b(c.enabled)
            )
        }
        val tagRows = tags.map { g ->
            mapOf(
                "key" to FullCsvKeys.tag(g.name),
                "name" to g.name,
                "sortOrder" to g.sortOrder.toString(),
                "isArchived" to b(g.isArchived),
                "createdAt" to g.createdAt.toString()
            )
        }
        val recordRows = records.map { r ->
            val childKey = if (r.categoryId != null && r.categoryId != r.rootCategoryId) {
                categoryKey(r.categoryId)
            } else ""
            val tagsForRecord = db.tagDao().namesForRecord(r.id)
                .map { FullCsvKeys.tag(it) }.joinToString("|")
            mapOf(
                "rowKey" to r.id.toString(),
                "type" to r.type.name,
                "amountCents" to r.amountCents.toString(),
                "accountKey" to accountKey(r.fromAccountId),
                "toAccountKey" to accountKey(r.toAccountId),
                "categoryKey" to childKey,
                "rootKey" to rootKeyOf(r),
                "note" to r.note,
                "description" to r.description,
                "counterparty" to r.counterparty,
                "importSource" to s(r.importSource),
                "sourceId" to s(r.sourceId),
                "timestamp" to r.timestamp.toString(),
                "localDate" to r.localDate.toString(),
                "yearMonth" to r.yearMonth.toString(),
                "excludeFromStats" to b(r.excludeFromStats),
                "discountCents" to n(r.discountCents),
                "feeCents" to n(r.feeCents),
                "currencyCode" to r.currencyCode,
                "tagKeys" to tagsForRecord,
                "costCents" to n(r.costCents),
                "costCategoryKey" to categoryKey(r.costCategoryId),
                "costRootKey" to categoryKey(r.costRootCategoryId ?: r.costCategoryId),
                "principalCents" to n(r.principalCents)
            )
        }
        val budgetRows = budgets.map { x ->
            mapOf(
                "key" to x.id.toString(), "name" to x.name, "scope" to x.scope.name,
                "categoryKey" to categoryKey(x.categoryId), "limitCents" to x.limitCents.toString(),
                "sortOrder" to x.sortOrder.toString(), "isArchived" to b(x.isArchived),
                "createdAt" to x.createdAt.toString()
            )
        }
        val templateRows = templates.map { x ->
            mapOf(
                "key" to x.id.toString(), "name" to x.name, "type" to x.type.name,
                "amountCents" to x.amountCents.toString(), "categoryKey" to categoryKey(x.categoryId),
                "rootKey" to categoryKey(x.rootCategoryId ?: x.categoryId),
                "accountKey" to accountKey(x.fromAccountId), "toAccountKey" to accountKey(x.toAccountId),
                "note" to x.note, "excludeFromStats" to b(x.excludeFromStats),
                "sortOrder" to x.sortOrder.toString(), "isArchived" to b(x.isArchived),
                "createdAt" to x.createdAt.toString(), "counterparty" to x.counterparty
            )
        }
        val recurringRows = recurringRules.map { x ->
            mapOf(
                "key" to x.id.toString(), "name" to x.name, "type" to x.type.name,
                "amountCents" to x.amountCents.toString(), "categoryKey" to categoryKey(x.categoryId),
                "rootKey" to categoryKey(x.rootCategoryId ?: x.categoryId),
                "accountKey" to accountKey(x.fromAccountId), "toAccountKey" to accountKey(x.toAccountId),
                "note" to x.note, "excludeFromStats" to b(x.excludeFromStats),
                "cadence" to x.cadence.name, "dayOfMonth" to x.dayOfMonth.toString(),
                "dayOfWeek" to x.dayOfWeek.toString(), "anchorLocalDate" to x.anchorLocalDate.toString(),
                "lastGeneratedLocalDate" to (x.lastGeneratedLocalDate?.toString() ?: ""),
                "isEnabled" to b(x.isEnabled), "createdAt" to x.createdAt.toString(),
                "counterparty" to x.counterparty
            )
        }
        val aliasRows = aliases.map { a ->
            mapOf("pattern" to a.pattern, "shortName" to a.shortName)
        }
        // 第 199 批：两段分析表走稳定键，不带数据库 rowid，与全量 CSV 包口径一致。
        val knotRows = investmentAnalysisDao.allKnots().map { k ->
            val ak = accountKey(k.accountId)
            mapOf(
                "key" to FullCsvKeys.knot(ak, k.knotAt),
                "accountKey" to ak,
                "knotAt" to k.knotAt.toString(),
                "remainingCents" to k.remainingCents.toString(),
                "note" to k.note,
                "createdAt" to k.createdAt.toString()
            )
        }
        val securityRows = investmentAnalysisDao.allSecurities().map { x ->
            val ak = accountKey(x.accountId)
            mapOf(
                "key" to FullCsvKeys.security(ak, x.name, x.buyAt),
                "accountKey" to ak,
                "name" to x.name,
                "buyAt" to x.buyAt.toString(),
                "sellAt" to n(x.sellAt),
                "buyAmountCents" to x.buyAmountCents.toString(),
                "clearAmountCents" to n(x.clearAmountCents),
                "feeCents" to x.feeCents.toString(),
                "markValueCents" to n(x.markValueCents),
                "markAt" to n(x.markAt),
                "note" to x.note,
                "createdAt" to x.createdAt.toString()
            )
        }
        val tables = mapOf(
            FullCsvCodec.ACCOUNTS to accountRows,
            FullCsvCodec.CATEGORIES to categoryRows,
            FullCsvCodec.TAGS to tagRows,
            FullCsvCodec.RECORDS to recordRows,
            FullCsvCodec.BUDGETS to budgetRows,
            FullCsvCodec.TEMPLATES to templateRows,
            FullCsvCodec.RECURRING_RULES to recurringRows,
            FullCsvCodec.ALIASES to aliasRows,
            FullCsvCodec.KNOT_POINTS to knotRows,
            FullCsvCodec.SECURITIES to securityRows
        )
        return FullCsvCodec.encode(tables, System.currentTimeMillis(), icons)
    }

    /**
     * 从全量 CSV 包重建：先纯 JVM 全量校验，再把稳定名行翻成 BackupFile，
     * 整条复用 importBackup 的事务 / 外键 / 重算，不新开写库路径。
     * 清 sqlite_sequence 让新库 id 从 1 连续（预制分类仍沿用清单固定 id）。
     */
    suspend fun rebuildFromFullCsvPackage(bytes: ByteArray): FullCsvRebuildOutcome = db.withTransaction {
        val pkg = FullCsvCodec.decode(bytes)
        val file = FullCsvPlanner.toBackupFile(pkg)
        db.openHelper.writableDatabase.execSQL("DELETE FROM sqlite_sequence")
        importBackup(file)
        // 偏好里的默认账户 id 不属于本包，MUST NOT 指向重建后的新账户。
        prefs.defaultAccountId = 0L
        FullCsvRebuildOutcome(
            accounts = file.payload.accounts.size,
            categories = file.payload.categories.size,
            records = file.payload.records.size,
            tags = file.payload.tags.size,
            budgets = file.payload.budgets.size,
            templates = file.payload.templates.size,
            recurringRules = file.payload.recurringRules.size,
            aliases = file.payload.counterpartyAliases.size
        )
    }

}
