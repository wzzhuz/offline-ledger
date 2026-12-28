package com.zwz.offlineledger.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.zwz.offlineledger.data.local.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun all(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun byId(id: Long): AccountEntity?

    @Insert suspend fun insert(a: AccountEntity): Long
    @Update suspend fun update(a: AccountEntity)

    @Query("UPDATE accounts SET balanceCents = :balanceCents WHERE id = :id")
    suspend fun updateBalance(id: Long, balanceCents: Long)

    /** 净资产 = SUM(balanceCents WHERE includeInTotal = 1)，不走「总资产 − 总负债」。 */
    @Query("SELECT COALESCE(SUM(balanceCents), 0) FROM accounts WHERE includeInTotal = 1")
    fun observeNetWorth(): Flow<Long>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Query("DELETE FROM accounts")
    suspend fun clear()

    /** 阶段 3：资产页观察账户列表（账户数最多几十个，不是万级）。 */
    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT COALESCE(SUM(balanceCents), 0) FROM accounts WHERE includeInTotal = 1 AND type = 'ASSET'")
    suspend fun totalAssets(): Long

    /** 原始负值（欠款为负）；展示取绝对值，MUST NOT 参与净资产计算。 */
    @Query("SELECT COALESCE(SUM(balanceCents), 0) FROM accounts WHERE includeInTotal = 1 AND type = 'LIABILITY'")
    suspend fun totalLiabilitiesRaw(): Long

    @Query("UPDATE accounts SET lastReconciledAt = :at, lastReconciledBalanceCents = :balance WHERE id = :id")
    suspend fun updateReconciliationAnchor(id: Long, at: Long, balance: Long)

    /** 第 132 批：撤销调整时把锚点写回校准前；两列可空，null 表示「本来没核对过」。 */
    @Query("UPDATE accounts SET lastReconciledAt = :at, lastReconciledBalanceCents = :balance WHERE id = :id")
    suspend fun restoreAnchor(id: Long, at: Long?, balance: Long?)

    /** 阶段 7：账户编辑支持期初余额与币种；调用方 MUST 在事务末尾重算。
     *  第 60 批：补 cardLast4 / cardKind，修掉「编辑账户改不了卡号信息」。 */
    @Query("UPDATE accounts SET name = :name, includeInTotal = :includeInTotal, creditLimitCents = :creditLimitCents, sortOrder = :sortOrder, initialBalanceCents = :initialBalanceCents, initialBalanceDate = :initialBalanceDate, currencyCode = :currencyCode, cardLast4 = :cardLast4, cardKind = :cardKind, iconRef = :iconRef, billingDay = :billingDay, repaymentMode = :repaymentMode, repaymentValue = :repaymentValue, billingDayIncluded = :billingDayIncluded, billingCycleEnabled = :billingCycleEnabled, billingCutoffHour = :billingCutoffHour, settlementTail4 = :settlementTail4, investmentMatchWords = :investmentMatchWords, investmentKind = :investmentKind WHERE id = :id")
    suspend fun updateAccountMeta(
        id: Long, name: String, includeInTotal: Boolean,
        creditLimitCents: Long?, sortOrder: Int,
        initialBalanceCents: Long, currencyCode: String,
        cardLast4: String?, cardKind: String?, iconRef: String?,
        billingDay: Int?, repaymentMode: String?, repaymentValue: Int?,
        billingDayIncluded: Boolean, billingCycleEnabled: Boolean,
        billingCutoffHour: Int?, initialBalanceDate: Int?,
        settlementTail4: String?,
        investmentMatchWords: String?,
        investmentKind: String?
    )

    /**
     * 第 117 批：账单规则时间线独立保存路径。
     * MUST NOT 并进 `updateAccountMeta`——否则编辑账户表单（11 参数签名）会被迫加参数，
     * 且每次改账户名都会把时间线冲掉。编辑表单零改动、时间线只由管理页写。
     */
    @Query("UPDATE accounts SET billingCycleTimelineRaw = :raw WHERE id = :id")
    suspend fun updateBillingTimeline(id: Long, raw: String?)

    /**
     * 第 170 批：中行流水导入前移起点专用写路径，只动两列真相源。
     * 调用方 MUST 与流水写入同处一个 db.withTransaction，末尾统一重算。
     * MUST NOT 写 balanceCents（那是可重建缓存）。
     */
    @Query("UPDATE accounts SET initialBalanceCents = :initialBalanceCents, initialBalanceDate = :initialBalanceDate WHERE id = :id")
    suspend fun updateInitialBalance(
        id: Long,
        initialBalanceCents: Long,
        initialBalanceDate: Int?
    )

    /** 显式批量统一币种：只改标签，不改金额。 */
    @Query("UPDATE accounts SET currencyCode = :code")
    suspend fun updateAllCurrency(code: String)

    /** 第 134 批：可选图标包缺失时清掉悬空 custom 引用（MUST NOT 动 preset）。 */
    @Query("UPDATE accounts SET iconRef = NULL WHERE iconRef = :ref")
    suspend fun clearIconRef(ref: String)

    /** 只归档不物理删：有流水的账户 MUST NOT 删除。 */
    @Query("UPDATE accounts SET isArchived = 1 WHERE id = :id")
    suspend fun archiveAccount(id: Long)

    @Query("SELECT COUNT(*) FROM records WHERE fromAccountId = :id OR toAccountId = :id")
    suspend fun linkedRecordCount(id: Long): Int

    /** 第三批：账户类型可改、可归档/恢复、无流水可删、可自定义排序。 */
    @Query("UPDATE accounts SET type = :type WHERE id = :id")
    suspend fun updateType(id: Long, type: com.zwz.offlineledger.data.model.AccountType)

    @Query("UPDATE accounts SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE accounts SET sortOrder = :order WHERE id = :id")
    suspend fun updateSortOrder(id: Long, order: Int)

    /** 第 60 批：记一笔优先顺序，与分组内 sortOrder 完全隔离。 */
    @Query("SELECT * FROM accounts ORDER BY quickOrder, id")
    suspend fun allByQuickOrder(): List<AccountEntity>

    @Query("UPDATE accounts SET quickOrder = :order WHERE id = :id")
    suspend fun updateQuickOrder(id: Long, order: Int)

    @Query("SELECT COALESCE(MAX(quickOrder), -1) FROM accounts")
    suspend fun maxQuickOrder(): Int

    /** 阶段 8：年度资产趋势的当前余额基准，按币种、不混算。 */
    @Query("SELECT COALESCE(SUM(balanceCents), 0) FROM accounts WHERE includeInTotal = 1 AND currencyCode = :cc")
    suspend fun totalBalanceForCurrency(cc: String): Long
}
