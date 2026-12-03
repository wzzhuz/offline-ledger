package com.zwz.offlineledger.ui.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.BalanceAdjustmentDao
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.data.local.dao.RecordBriefRow
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.BalanceAdjustmentEntity
import com.zwz.offlineledger.data.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccountDetailState(
    val account: AccountEntity? = null,
    /** 第 106 批 2A：内嵌流水缩到最近 10 条，全量交给「查看全部流水」。 */
    val records: List<RecordRow> = emptyList(),
    val adjustments: List<BalanceAdjustmentEntity> = emptyList(),
    /** 第 106 批 2A：按分期计划 recordId 单独反查，不受 10 条 LIMIT 影响。 */
    val planBriefs: List<RecordBriefRow> = emptyList(),
    val linkedRecordCount: Int = 0,
    val loaded: Boolean = false
)

class AccountDetailViewModel(
    private val accountDao: AccountDao,
    private val recordDao: RecordDao,
    private val adjustmentDao: BalanceAdjustmentDao,
    private val repository: LedgerRepository
) : ViewModel() {

    private val _state = MutableStateFlow(AccountDetailState())
    val state: StateFlow<AccountDetailState> = _state.asStateFlow()

    fun load(accountId: Long) {
        viewModelScope.launch { reload(accountId) }
    }

    /**
     * 第 106 批 2A：分期卡片要标出「这是哪笔消费」。
     * 计划 ids 由页面从 LedgerPrefs 读出后传进来，DAO 一次 IN 查询返回，
     * MUST NOT 复用内嵌流水的 LIMIT（老分期消费会被截断成「未知交易」）。
     */
    fun loadPlanBriefs(ids: List<Long>) {
        viewModelScope.launch {
            val briefs = if (ids.isEmpty()) emptyList()
            else recordDao.recordBriefsByIds(ids.distinct())
            _state.value = _state.value.copy(planBriefs = briefs)
        }
    }

    private suspend fun reload(accountId: Long) {
        _state.value = AccountDetailState(
            account = accountDao.byId(accountId),
            records = recordDao.accountRecords(accountId, 10),
            adjustments = adjustmentDao.byAccountId(accountId),
            linkedRecordCount = accountDao.linkedRecordCount(accountId),
            planBriefs = _state.value.planBriefs,
            loaded = true
        )
    }

    fun updateMeta(
        accountId: Long, name: String, includeInTotal: Boolean,
        creditLimitCents: Long?, sortOrder: Int
    ) {
        viewModelScope.launch {
            // 本入口只改元数据；期初余额与币种保持原值，
            // 完整编辑（含这两项）走资产页的 EditAccountDialog。
            val cur = accountDao.byId(accountId)
            repository.updateAccountMeta(
                accountId, name, includeInTotal, creditLimitCents, sortOrder,
                cur?.initialBalanceCents ?: 0L,
                cur?.currencyCode ?: LedgerCurrency.DEFAULT,
                // 第 60 批：账户详情只改元数据，卡号与卡种保持原值。
                cur?.cardLast4,
                cur?.cardKind
            )
            reload(accountId)
        }
    }

    fun archive(accountId: Long) {
        viewModelScope.launch {
            repository.archiveAccount(accountId)
            reload(accountId)
        }
    }

    /** 撤销走 Repository 事务：标记撤销 + 重算余额。 */
    fun revoke(adjustmentId: Long, accountId: Long) {
        viewModelScope.launch {
            repository.revokeAdjustment(adjustmentId)
            reload(accountId)
        }
    }

    /** 第 131 批：彻底删除已撤销记录，走 Repository 事务 + 重算余额。 */
    fun deleteAdjustment(adjustmentId: Long, accountId: Long) {
        viewModelScope.launch {
            repository.deleteRevokedAdjustment(adjustmentId)
            reload(accountId)
        }
    }
}
