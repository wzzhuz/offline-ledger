package com.zwz.offlineledger.ui.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zwz.offlineledger.core.installment.InstallmentCodec
import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.backup.csv.BocInvestmentHints
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.model.AccountType
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.engine.Reconciliation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 严格不混算。按币种分组列小计，不显示跨币种净资产总数。 */
data class CurrencyGroup(
    val currencyCode: String,
    val assetsCents: Long,
    val liabilitiesCents: Long
) {
    val netCents: Long get() = assetsCents - liabilitiesCents
}

data class AssetsUiState(
    val accounts: List<AccountEntity> = emptyList(),
    val groups: List<CurrencyGroup> = emptyList(),
    /** 第三批：归档账户不再消失，可一键显示 / 恢复。 */
    val showArchived: Boolean = false,
    /** 第 103 批：账户 id → 该账户未到期分期金额；只读显示用，不改余额。 */
    val unbilledByAccount: Map<Long, Long> = emptyMap(),
    /** 第 104 批：卡片上写清剩余期数 / 笔数，避免「3 期怎么只剩 1 期」的困惑。 */
    val installmentSummaryByAccount: Map<Long, InstallmentAccountSummary> = emptyMap()
)

/** 第 104 批：多笔分期的卡片级摘要，逐笔明细在账户详情看。 */
data class InstallmentAccountSummary(
    val unbilledCents: Long,
    val remainingPeriods: Int,
    val totalPeriods: Int,
    val planCount: Int
)

class AssetsViewModel(
    private val accountDao: AccountDao,
    private val repository: LedgerRepository,
    private val prefs: LedgerPrefs
) : ViewModel() {

    private val _state = MutableStateFlow(AssetsUiState())
    val state: StateFlow<AssetsUiState> = _state.asStateFlow()

    fun reload() {
        viewModelScope.launch {
            val accounts = accountDao.all()
            val active = accounts.filter { !it.isArchived }
            val groups = active.groupBy { it.currencyCode }
                .toSortedMap()
                .map { (cc, list) ->
                    val totals = Reconciliation.displayTotals(list.map {
                        Reconciliation.AccountTotalsInput(
                            balanceCents = it.balanceCents,
                            isLiability = it.type == AccountType.LIABILITY,
                            includeInTotal = it.includeInTotal
                        )
                    })
                    CurrencyGroup(cc, totals.totalAssetsCents, totals.totalLiabilitiesCents)
                }
            // 第 103 批：只读推算，MUST NOT 写流水 / 改余额；按账户币种严格不混算，
            // 计划自带 currencyCode，账户侧筛选在 UI 用 accountId 对齐。
            // 第 104 批：按「出账日 <= 今天」比较，MUST NOT 再按月份粗算
            // （账单日与消费日错开时会差整整一期）。
            val currentLocalDate = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
            val grouped = InstallmentCodec.decode(prefs.installmentPlansRaw)
                .groupBy { it.accountId }
            val unbilledByAccount = grouped.mapValues { (_, plans) ->
                plans.sumOf { InstallmentMath.unbilledCents(it, currentLocalDate) }
            }.filterValues { it > 0L }
            val summaryByAccount = grouped.mapValues { (_, plans) ->
                InstallmentAccountSummary(
                    unbilledCents = plans.sumOf {
                        InstallmentMath.unbilledCents(it, currentLocalDate)
                    },
                    remainingPeriods = plans.sumOf {
                        InstallmentMath.remainingPeriods(it, currentLocalDate)
                    },
                    totalPeriods = plans.sumOf { it.totalPeriods },
                    planCount = plans.size
                )
            }.filterValues { it.unbilledCents > 0L }
            _state.value = _state.value.copy(
                accounts = accounts,
                groups = groups,
                unbilledByAccount = unbilledByAccount,
                installmentSummaryByAccount = summaryByAccount
            )
        }
    }

    fun toggleShowArchived() {
        _state.value = _state.value.copy(showArchived = !_state.value.showArchived)
    }

    /** 返回 null 表示成功，否则是可展示的错误文案。 */
    suspend fun addAccount(
        name: String,
        type: AccountType,
        initialYuan: String,
        creditLimitYuan: String,
        cardLast4: String = "",
        cardKind: String? = null,
        billing: com.zwz.offlineledger.core.billing.BillingCycleConfig? = null,
        initialBalanceDate: Int? = null,
        investmentKind: String? = null
    ): String? {
        if (name.isBlank()) return "账户名不能为空"
        val initialCents = try {
            Cents.fromYuan(if (initialYuan.isBlank()) "0" else initialYuan).value
        } catch (e: IllegalArgumentException) {
            return e.message ?: "期初余额格式非法"
        }
        val limitCents = if (creditLimitYuan.isBlank()) null else try {
            Cents.fromYuan(creditLimitYuan).value
        } catch (e: IllegalArgumentException) {
            return e.message ?: "信用额度格式非法"
        }
        return try {
            repository.createAccount(
                // 第 60 批 Q3A：name 只存纯名，MUST NOT 再拼 " (1122)"；
                // cardLast4 是单一真相源，展示层组合一次。
                AccountEntity(
                    name = name.trim(),
                    cardLast4 = cardLast4.takeIf {
                        it.length == 4 && it.all { ch -> ch.isDigit() }
                    },
                    cardKind = cardKind,
                    type = type,
                    initialBalanceCents = initialCents,
                    balanceCents = initialCents,
                    initialBalanceDate = initialBalanceDate,
                    creditLimitCents = limitCents,
                    sortOrder = accountDao.count(),
                    // 新建账户追加到记一笔优先序列末尾，不挤掉已排好的常用账户。
                    quickOrder = accountDao.maxQuickOrder() + 1,
                    currencyCode = prefs.defaultCurrency,
                    billingDay = billing?.billingDay,
                    repaymentMode = billing?.repaymentMode?.name,
                    repaymentValue = billing?.repaymentValue,
                    billingDayIncluded = billing?.billingDayIncluded ?: true,
                    billingCycleEnabled = billing != null,
                    billingCutoffHour = billing?.cutoffHour,
                    // 第 189 批：新建投资账户预填全局默认识别词，之后可在编辑页改。
                    investmentMatchWords = if (type == AccountType.INVESTMENT)
                        BocInvestmentHints.DEFAULT_WORDS else null,
                    investmentKind = if (type == AccountType.INVESTMENT)
                        investmentKind else null
                )
            )
            reload()
            null
        } catch (e: Exception) {
            e.message ?: "新增账户失败"
        }
    }

    /** 第三批：完整账户编辑，含类型修正、期初余额与币种。改真相源后由 Repository 重算。 */
    suspend fun editAccount(
        account: AccountEntity,
        name: String,
        type: AccountType,
        initialYuan: String,
        limitYuan: String,
        currencyCode: String,
        includeInTotal: Boolean,
        cardLast4: String,
        cardKind: String?,
        iconRef: String? = null,
        billing: com.zwz.offlineledger.core.billing.BillingCycleConfig? = null,
        initialBalanceDate: Int? = null,
        settlementTail4: String? = null,
        investmentMatchWords: String? = null,
        investmentKind: String? = null
    ): String? {
        if (name.isBlank()) return "账户名不能为空"
        val initialCents = try {
            Cents.fromYuan(if (initialYuan.isBlank()) "0" else initialYuan).value
        } catch (e: IllegalArgumentException) {
            return e.message ?: "期初余额格式非法"
        }
        val limitCents = if (limitYuan.isBlank()) null else try {
            Cents.fromYuan(limitYuan).value
        } catch (e: IllegalArgumentException) {
            return e.message ?: "信用额度格式非法"
        }
        return try {
            repository.updateAccountMeta(
                id = account.id,
                name = name.trim(),
                includeInTotal = includeInTotal,
                creditLimitCents = limitCents,
                sortOrder = account.sortOrder,
                initialBalanceCents = initialCents,
                currencyCode = currencyCode,
                // 第 60 批 Q3A：编辑页改卡号在此写回，修掉「改不了卡号信息」。
                cardLast4 = cardLast4.takeIf {
                    it.length == 4 && it.all { ch -> ch.isDigit() }
                },
                cardKind = cardKind,
                iconRef = iconRef,
                billing = billing,
                initialBalanceDate = initialBalanceDate,
                settlementTail4 = settlementTail4?.trim()?.ifBlank { null },
                investmentMatchWords = investmentMatchWords?.trim()?.ifBlank { null },
                investmentKind = investmentKind
            )
            if (type != account.type) repository.updateAccountType(account.id, type)
            reload()
            null
        } catch (e: Exception) {
            e.message ?: "编辑账户失败"
        }
    }

    /**
     * 第 15 批：排序作用域改为「账户类型」，与资产页 4 组分组一致。
     * 原实现把全部未归档账户当一个数组，跨组交换后 UI 看起来「点了没反应」，
     * 与分类管理是同一个全局数组 bug。
     */
    suspend fun moveAccount(id: Long, delta: Int): String? {
        val all = _state.value.accounts
        val cur = all.firstOrNull { it.id == id } ?: return null
        if (cur.isArchived) return null
        val group = all.filter { !it.isArchived && it.type == cur.type }
            .sortedBy { it.sortOrder }
        val idx = group.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx < 0 || target !in group.indices) return null
        val swapped = group.toMutableList().apply {
            val a = this[idx]; this[idx] = this[target]; this[target] = a
        }
        val active = all.filter { !it.isArchived }.sortedBy { it.sortOrder }
        val rebuilt = mutableListOf<Long>()
        val seen = mutableSetOf<AccountType>()
        active.forEach { a ->
            if (a.type !in seen) {
                seen += a.type
                rebuilt.addAll(
                    if (a.type == cur.type) swapped.map { it.id }
                    else active.filter { it.type == a.type }.map { it.id }
                )
            }
        }
        return try {
            repository.reorderAccounts(rebuilt + all.filter { it.isArchived }.map { it.id })
            reload()
            null
        } catch (e: Exception) {
            e.message ?: "排序失败"
        }
    }

    /** 第 16 批：组内拖拽落库。只替换该 AccountType 组，其余组相对次序不变。 */
    fun commitAccountOrder(type: AccountType, orderedIds: List<Long>) {
        viewModelScope.launch {
            val all = _state.value.accounts
            val byId = all.associateBy { it.id }
            val valid = orderedIds.mapNotNull { byId[it] }
                .filter { !it.isArchived && it.type == type }
                .map { it.id }
            val active = all.filter { !it.isArchived }.sortedBy { it.sortOrder }
            val rebuilt = mutableListOf<Long>()
            val seen = mutableSetOf<AccountType>()
            active.forEach { a ->
                if (a.type !in seen) {
                    seen += a.type
                    if (a.type == type) {
                        rebuilt.addAll(valid)
                        rebuilt.addAll(active.filter { it.type == type && it.id !in valid }
                            .map { it.id })
                    } else {
                        rebuilt.addAll(active.filter { it.type == a.type }.map { it.id })
                    }
                }
            }
            repository.reorderAccounts(rebuilt + all.filter { it.isArchived }.map { it.id })
            reload()
        }
    }

    /**
     * 第 20 批：库拖动后的全局顺序落库。
     * onMove 在内存里交换全局 ids（各 AccountType 组的分段结构由 UI 分组渲染保证），
     * 松手一次性写回；未在列表中的（新增/归档）账户按 sortOrder 追加，避免丢项。
     */
    fun commitAccountOrderAll(orderedActiveIds: List<Long>) {
        viewModelScope.launch {
            val all = _state.value.accounts
            val byId = all.associateBy { it.id }
            val valid = orderedActiveIds.mapNotNull { byId[it] }
                .filter { !it.isArchived }
                .map { it.id }
            val rest = all.filter { !it.isArchived && it.id !in valid }
                .sortedBy { it.sortOrder }.map { it.id }
            val archived = all.filter { it.isArchived }.map { it.id }
            repository.reorderAccounts(valid + rest + archived)
            reload()
        }
    }

    /**
     * 第 60 批 Q4A：记一笔优先顺序，一次性写入，只碰 quickOrder。
     * MUST NOT 调用 reorderAccounts（那是资产页分组内 sortOrder）。
     */
    fun commitQuickOrderAll(orderedIds: List<Long>) {
        viewModelScope.launch {
            val all = _state.value.accounts
            val byId = all.associateBy { it.id }
            val valid = orderedIds.mapNotNull { byId[it] }.map { it.id }
            val rest = all.filter { it.id !in valid }
                .sortedBy { it.quickOrder }.map { it.id }
            repository.reorderQuickAccounts(valid + rest)
            reload()
        }
    }

    /** 第三批：无流水可物理删除（重建）；有流水 MUST 归档。 */
    suspend fun deleteAccount(id: Long): String? {
        if (accountDao.linkedRecordCount(id) > 0) {
            return "该账户已有流水，不能删除；请用「归档」隐藏，或先清空流水"
        }
        return try {
            repository.deleteAccountIfUnused(id)
            reload()
            null
        } catch (e: Exception) {
            e.message ?: "删除账户失败"
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean): String? = try {
        repository.setAccountArchived(id, archived)
        reload()
        null
    } catch (e: Exception) {
        e.message ?: "归档状态修改失败"
    }
}
