package com.zwz.offlineledger.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.CategoryDao
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.data.local.dao.SettlementLinkRow
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.paging.RecordFilter
import com.zwz.offlineledger.data.paging.FilterField
import com.zwz.offlineledger.data.paging.DetailGranularity
import com.zwz.offlineledger.data.paging.DetailTimeMode
import com.zwz.offlineledger.data.paging.RecordPagingSource
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.engine.SettlementNet
import com.zwz.offlineledger.engine.CostNet
import com.zwz.offlineledger.core.record.InvestmentLotSummary
import com.zwz.offlineledger.ui.stats.StatsDrillRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

data class MonthOverview(
    val yearMonth: Int = MonthRange.currentYearMonth(),
    /** 第 148 批：毛支出（真相源），展示用支出由它派生。 */
    val grossExpenseCents: Long = 0L,
    val incomeCents: Long = 0L,
    /** 第 148 批：整月退款合计，结余用它还原现金流口径。 */
    val settlementCents: Long = 0L,
    /** 第 149 批：带成本 INCOME 的到账毛额与成本，净结果由 CostNet 派生。 */
    val costIncomeGrossCents: Long = 0L,
    val costCents: Long = 0L,
    /** localDate -> (净支出, 收入)，整月真实聚合值，不随分页加载跳变。 */
    val dailyTotals: Map<Int, Pair<Long, Long>> = emptyMap(),
    /** 6c-2：当前筛选币种；null = 全部币种。 */
    val currencyCode: String? = null
) {
    /** 第 150 批：展示用支出 = 退款净支出 − 中奖款抵扣掉的本金。 */
    val expenseCents: Long get() =
        CostNet.expenseDisplay(
            SettlementNet.netExpense(grossExpenseCents, settlementCents),
            costIncomeGrossCents, costCents
        )

    /** 收入展示值 = 总收入 − deduction；中奖 5 不显示负收入。 */
    val incomeDisplayCents: Long get() =
        CostNet.incomeDisplay(incomeCents, costIncomeGrossCents, costCents)

    /** 结余 = 收入 − 毛支出 + 退款；成本已在毛支出里，MUST NOT 再减一次。 */
    val balanceCents: Long get() =
        SettlementNet.balance(incomeCents, grossExpenseCents, settlementCents)
}

/**
 * 第 147 批：原支出详情页的关联退款摘要。
 * rows 逐笔、settledCents 累计、remainingCents 剩余可报，三者同源，
 * MUST NOT 由 UI 自行用「原支出 − 显示行数」推算。
 */
data class SettlementSummary(
    val rows: List<SettlementLinkRow> = emptyList(),
    val settledCents: Long = 0L,
    val remainingCents: Long = 0L
)

/** 第 150 批：原支出详情页的中奖返款摘要，与退款摘要独立。 */
data class PrizeReturnSummary(
    val amountCents: Long = 0L,
    val costCents: Long = 0L
)

/**
 * 第 158 批：同笔支付组合成摘要。
 * 明细列表仍显示两条（对齐账户流水），详情页把「一笔消费」还原成三段。
 * originalCents = walletCents + actualCents，MUST 恒等于原价。
 */
data class WalletOffsetSummary(
    val originalCents: Long = 0L,
    val walletCents: Long = 0L,
    val actualCents: Long = 0L
)

/**
 * 第 163 批：统一「关联记录」只读行。
 * 四类派生流水（SETTLEMENT / 中奖返款 / 返红包 / 同组两条）共用一套，
 * 纯数据类，MUST NOT 混进 SettlementSummary / PrizeReturnSummary /
 * WalletOffsetSummary，也不参与任何金额运算。
 */
data class RelatedLinkRow(
    val recordId: Long,
    val label: String,
    val amountCents: Long,
    val timestamp: Long,
    val accountLabel: String
)

data class RelatedRecordSummary(val rows: List<RelatedLinkRow> = emptyList())

/** 筛选面板的取值，与 Room 查询参数一一对应。 */
data class FilterValues(
    val fromDate: Int? = null,
    val toDate: Int? = null,
    val accountId: Long? = null,
    val type: String? = null,
    val rootCategoryId: Long? = null,
    val categoryId: Long? = null,
    val minAmountCents: Long? = null,
    val maxAmountCents: Long? = null,
    val noteQuery: String? = null,
    val currencyCode: String? = null,
    /** 第 11 批：交易对方模糊匹配，与 pagedFiltered 参数一一对应。 */
    val counterpartyQuery: String? = null,
    /** 第 43 批：描述模糊匹配，与 pagedFiltered 参数一一对应。 */
    val descriptionQuery: String? = null,
    /** 第 75 批：按标签名精确筛选。 */
    val tagName: String? = null,
    /** 第 183 批：跨字段关键词，与 pagedFiltered 参数一一对应。 */
    val keywordQuery: String? = null,
    /** 第 28 批：三条只读展示名按维度独立，不进 SQL、不进 activeCount()。 */
    val categoryDisplayName: String? = null,
    val counterpartyDisplayName: String? = null,
    val accountDisplayName: String? = null,
    /** 第 118 批：时间模式显式三态之一；false=按月、true=全部、有起止=范围。 */
    val allMonths: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModel(
    private val recordDao: RecordDao,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao,
    private val repository: LedgerRepository,
    private val recordLinkDao: com.zwz.offlineledger.data.local.dao.RecordLinkDao
) : ViewModel() {

    private val _filter = MutableStateFlow(RecordFilter.currentMonth())
    val filter: StateFlow<RecordFilter> = _filter.asStateFlow()

    /**
     * PagingData 必须是独立的 Flow，绝不能包进 UiState：
     * 否则任何状态变化都会重建 UiState 并把列表弹回顶部。
     */
    val pagingData: Flow<PagingData<RecordRow>> = _filter
        .flatMapLatest { f ->
            Pager(
                config = PagingConfig(
                    pageSize = 60,
                    initialLoadSize = 60,
                    prefetchDistance = 20,
                    enablePlaceholders = false
                ),
                pagingSourceFactory = { RecordPagingSource(recordDao, f) }
            ).flow
        }
        .cachedIn(viewModelScope)

    private val _overview = MutableStateFlow(MonthOverview())
    val overview: StateFlow<MonthOverview> = _overview.asStateFlow()

    private val _accounts = MutableStateFlow<List<AccountEntity>>(emptyList())
    val accounts: StateFlow<List<AccountEntity>> = _accounts.asStateFlow()

    private val _categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
    val categories: StateFlow<List<CategoryEntity>> = _categories.asStateFlow()

    /** 第 11 批：筛选面板交易对方联想的全量候选，纯本地 DISTINCT。 */
    private val _counterparties = MutableStateFlow<List<String>>(emptyList())
    val counterparties: StateFlow<List<String>> = _counterparties.asStateFlow()

    /** 第 41 批：YearMonthPicker 的 12 格命中数角标，一条 GROUP BY 取回。 */
    private val _monthCounts = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val monthCounts: StateFlow<Map<Int, Int>> = _monthCounts.asStateFlow()

    /**
     * 第 42 批：月份条 / Picker 只作「滚到哪个月」的锚点，不参与过滤。
     * 单独一个 Flow，MUST NOT 写回 _filter，否则 flatMapLatest 会重建 Pager
     * 把列表弹回顶部，定位就失去意义。
     */
    private val _anchorMonth = MutableStateFlow<Int?>(null)
    val anchorMonth: StateFlow<Int?> = _anchorMonth.asStateFlow()

    init {
        viewModelScope.launch { refreshMonthCounts(MonthRange.currentYearMonth() / 100) }
        // 第 118 批：三份候选改持续 Flow。旧实现只在 init 查一次，恢复加密备份 /
        // 新建账户 / 导入流水后明细筛选永远停留在空快照，记一笔却能选到。
        viewModelScope.launch { accountDao.observeAccounts().collect { _accounts.value = it } }
        viewModelScope.launch { categoryDao.observeAll().collect { _categories.value = it } }
        viewModelScope.launch {
            recordDao.observeAllCounterparties().collect { _counterparties.value = it }
        }
        viewModelScope.launch { _filter.collect { f -> reload(f) } }
    }

    /**
     * 第 48 批：概览 / 角标统一按 filter 派生的单一周期刷新。
     * 下钻只替换 _filter 时，_overview.yearMonth 不再停在旧月，
     * 表头与年月选择器即使读 overview 也不会与列表打架。
     */
    private suspend fun reload(f: RecordFilter) {
        val ym = f.displayYearMonth()
        refreshOverview(ym, f.currencyCode)
        refreshMonthCounts(ym / 100)
    }

    private suspend fun refreshOverview(yearMonth: Int, currencyCode: String?) {
        val cc = currencyCode
        val gross = if (cc == null) recordDao.totalExpense(yearMonth)
        else recordDao.totalExpenseForCurrency(yearMonth, cc)
        val income = if (cc == null) recordDao.totalIncome(yearMonth)
        else recordDao.totalIncomeForCurrency(yearMonth, cc)
        // 第 148 批：月退款复用既有 SETTLEMENT 合计；按日退款用于日头冲减。
        // 两条聚合都带 excludeFromStats = 0，与「原支出被排除」自动自洽。
        val settle = if (cc == null) recordDao.settlementTotalInRange(yearMonth, yearMonth)
        else recordDao.settlementTotalForCurrency(yearMonth, yearMonth, cc)
        val settleByDay = (
            if (cc == null) recordDao.dailySettlements(yearMonth, null)
            else recordDao.dailySettlementsForCurrency(yearMonth, cc)
            ).associate { it.localDate to it.cents }
        val costTotals = if (cc == null) recordDao.costTotalsInRange(yearMonth, yearMonth)
        else recordDao.costTotalsForCurrency(yearMonth, yearMonth, cc)
        val costByDay = (
            if (cc == null) recordDao.dailyCostsInRange(yearMonth, yearMonth)
            else recordDao.dailyCostsForCurrency(yearMonth, cc)
            ).associate { it.localDate to (it.grossCents to it.costCents) }
        val daily = recordDao.dailyTotals(yearMonth, cc).associate {
            val (costGross, costValue) = costByDay[it.localDate] ?: (0L to 0L)
            val net = CostNet.expenseDisplay(
                SettlementNet.netExpense(
                    it.expenseCents, settleByDay[it.localDate] ?: 0L
                ), costGross, costValue
            )
            val inc = CostNet.incomeDisplay(it.incomeCents, costGross, costValue)
            it.localDate to (net to inc)
        }.toMutableMap()
        // 只有退款、没有 EXPENSE/INCOME 的日子也要有日头数字，
        // 否则列表出现 SETTLEMENT 行时该日合计为空。展示支出钳制为 0，
        // 现金净流入由概览「结余」承担。
        settleByDay.keys.forEach { d ->
            if (!daily.containsKey(d)) daily[d] = 0L to 0L
        }
        _overview.value = MonthOverview(
            yearMonth = yearMonth,
            grossExpenseCents = gross,
            incomeCents = income,
            settlementCents = settle,
            costIncomeGrossCents = costTotals.grossCents,
            costCents = costTotals.costCents,
            dailyTotals = daily,
            currencyCode = cc
        )
    }

    private suspend fun refreshMonthCounts(year: Int) {
        val cc = _filter.value.currencyCode
        _monthCounts.value = recordDao
            .monthCounts(year * 100 + 1, year * 100 + 12, cc)
            .associate { it.ym to it.cnt }
    }

    /** Picker 切年时按年重查角标，不为 12 个月各跑一次全表。 */
    fun loadMonthCounts(year: Int) {
        viewModelScope.launch { refreshMonthCounts(year) }
    }

    /**
     * 第 119 批：左右箭头按当前粒度步进。年粒度 MUST 一次换一年，
     * 旧实现恒 shift(±1) 在同一年内挪月，标题与列表纹丝不动。
     * 统计下钻态仍以单一周期源为基准，不会从旧月跳。
     */
    fun switchMonth(delta: Int) {
        val f = _filter.value
        locateMonth(MonthRange.shift(f.displayYearMonth(), delta * f.switchStep()))
    }

    /** YearMonthPicker 一步跳到任意年月，只定位不清条件。 */
    fun selectMonth(yearMonth: Int) = locateMonth(yearMonth)

    /**
     * 第 46 批：切月 MUST 默认刷新列表。
     *
     * 第 42 批把月份降成锚点后只改 _anchorMonth / _overview，没有写回
     * _filter.yearMonth：无筛选（allMonths=false）时 periodBounds() 永远按初始月
     * 算，标题变了列表却不动，还弹出「继续下滑后再点一次」。
     *
     * 现在同步写回 yearMonth + revision：
     * - 无筛选 → flatMapLatest 重建 Pager，periodBounds() 按新月重算，列表与标题同步；
     * - 有筛选无范围（allMonths=true）→ effective* 仍为 null，全部记录重新加载，
     *   锚点在分页数据到达后滚到该月首条；
     * - 显式时间段 / 统计下钻 → 范围不受月份影响，仅重查 + 定位。
     *
     * 只改 yearMonth 与 revision，MUST NOT 清空其它筛选条件。
     * overview 先同步更新，避免 _filter.collect 的 reload() 读到旧月份把概览拉回去。
     */
    fun locateMonth(yearMonth: Int) {
        // 第 48 批：切月语义交给 RecordFilter.relocateToMonth 单一纯函数裁决；
        // 下钻 / 显式范围态换范围并保留其余筛选，无范围态仍只定位不过滤。
        _anchorMonth.value = yearMonth
        _overview.value = _overview.value.copy(yearMonth = yearMonth)
        _filter.value = _filter.value.relocateToMonth(yearMonth)
        viewModelScope.launch {
            refreshOverview(yearMonth, _filter.value.currencyCode)
            refreshMonthCounts(yearMonth / 100)
        }
    }

    fun consumeAnchor() {
        _anchorMonth.value = null
    }

    fun applyFilter(v: FilterValues) {
        val next = _filter.value.copy(
            fromDate = v.fromDate,
            toDate = v.toDate,
            accountId = v.accountId,
            type = v.type,
            rootCategoryId = v.rootCategoryId,
            categoryId = v.categoryId,
            minAmountCents = v.minAmountCents,
            maxAmountCents = v.maxAmountCents,
            noteQuery = v.noteQuery,
            currencyCode = v.currencyCode,
            counterpartyQuery = v.counterpartyQuery,
            descriptionQuery = v.descriptionQuery,
            tagName = v.tagName,
            keywordQuery = v.keywordQuery,
            categoryDisplayName = v.categoryDisplayName,
            counterpartyDisplayName = v.counterpartyDisplayName,
            accountDisplayName = v.accountDisplayName,
            periodDisplayName = null,
            allMonths = v.allMonths,
            revision = _filter.value.revision + 1
        )
        // 第 118 批：直接尊重面板选择，MUST NOT 再被 activeCount() 隐式翻转。
        _filter.value = next
    }

    /**
     * 第 119 批：⋮ 里「按月 / 按年 / 全部」三态单选。
     * 逻辑下沉到 RecordFilter.withTimeMode 纯函数，可单测；
     * MUST NOT 再把按年强制归回 MONTH。
     */
    fun setTimeMode(mode: DetailTimeMode) {
        _filter.value = _filter.value.withTimeMode(mode)
    }

    /** 第 45 批：顶部「月 / 年」切换；只改粒度，不丢其它筛选条件。 */
    fun setGranularity(g: DetailGranularity) {
        _filter.value = _filter.value.copy(
            granularity = g, revision = _filter.value.revision + 1
        )
    }

    /** 第 26/27 批：统计页点分类带筛选跳明细；清掉其它条件，仅留分类与币种。
     *  第 27 批补齐两处：二级分类同时带上父级 rootCategoryId（否则筛选面板
     *  「二级」显示「先选一级」、看不到已选条件），并带只读展示名。 */
    fun filterByCategory(
        categoryId: Long,
        isRoot: Boolean,
        range: StatsDrillRange,
        currencyCode: String?,
        displayName: String? = null
    ) {
        val parentId = if (isRoot) null
        else _categories.value.firstOrNull { it.id == categoryId }?.parentId
        _filter.value = RecordFilter.forCategory(
            yearMonth = range.yearMonth,
            revision = _filter.value.revision + 1,
            rootCategoryId = if (isRoot) categoryId else parentId,
            categoryId = if (isRoot) null else categoryId,
            currencyCode = currencyCode,
            categoryDisplayName = displayName,
            fromDate = range.fromDate,
            toDate = range.toDate,
            periodDisplayName = range.label
        )
    }

    /** 第 27 批：排行「收款方」跳明细，交易对方是自由文本，用包含匹配。 */
    fun filterByCounterparty(name: String, range: StatsDrillRange, currencyCode: String?) {
        _filter.value = RecordFilter.forCounterparty(
            yearMonth = range.yearMonth,
            revision = _filter.value.revision + 1,
            counterpartyQuery = name,
            currencyCode = currencyCode,
            counterpartyDisplayName = name,
            fromDate = range.fromDate,
            toDate = range.toDate,
            periodDisplayName = range.label
        )
    }

    /** 第 27 批：排行「账户」跳明细，带账户 id 与只读展示名。 */
    fun filterByAccount(accountId: Long, name: String, range: StatsDrillRange, currencyCode: String?) {
        _filter.value = RecordFilter.forAccount(
            yearMonth = range.yearMonth,
            revision = _filter.value.revision + 1,
            accountId = accountId,
            currencyCode = currencyCode,
            accountDisplayName = name,
            fromDate = range.fromDate,
            toDate = range.toDate,
            periodDisplayName = range.label
        )
    }

    /** 第 48 批：清空筛选 MUST 回默认当前月并触发重查，不能留下下钻的 10 月。 */
    /** 第 76 批：chip 的独立 ✕ 只清自己，联动逻辑全在 RecordFilter.clearField()。 */
    fun clearFilterField(field: FilterField) {
        _filter.value = _filter.value.clearField(field)
    }

    fun clearFilter() {
        _filter.value = _filter.value.cleared()
        _anchorMonth.value = null
    }

    /** 写操作成功后由外部调用，递增 revision 触发 flatMapLatest 重建 Pager。 */
    fun bumpRevision() {
        _filter.value = _filter.value.bumped()
        // 新记一笔可能带来新的交易对方，刷新筛选面板的联想候选。
        viewModelScope.launch { _counterparties.value = recordDao.allCounterparties() }
    }

    /**
     * 第 208 批：写操作后**只重算概览**（明细页日头 / 月度数字）。
     *
     * 修复「标记不计入收支后日头仍统计进去」：reload 只由 _filter.collect 触发，
     * 而第 180 批禁止 refreshTick 走 bumpRevision（会重建 Pager 回顶），
     * 导致概览缓存不刷新。本方法读当前 filter 调既有 reload，MUST NOT 写回
     * _filter、MUST NOT 动 Pager 与滚动位置；与 pagingItems.refresh() 并列调用。
     */
    fun refreshOverviewOnly() {
        viewModelScope.launch { reload(_filter.value) }
    }

    /**
     * 第 180 批：只刷新筛选面板的交易对方联想候选（只读）。
     * 明细页收到写操作事件时 MUST 与官方 pagingItems.refresh() 搭配，
     * MUST NOT 再调 bumpRevision()：后者写回 _filter 会让 flatMapLatest
     * 重建 Pager、itemCount 归 0、LazyListState 被 clamp 回顶部。
     */
    fun refreshCounterparties() {
        viewModelScope.launch { _counterparties.value = recordDao.allCounterparties() }
    }

    /**
     * 第 198 批：INVESTMENT_LOT 组汇总卡。组内一行也能看整笔定期的
     * 累计投入 / 到账 / 已实现收益 / 持有天数 / 简化年化；只读，不写库。
     */
    suspend fun investmentLotSummary(id: Long): InvestmentLotSummary? {
        val R = com.zwz.offlineledger.core.record.RecordLinkRegistry
        val group = recordLinkDao.groupsOfRecord(id)
            .firstOrNull { it.kind == R.INVESTMENT_LOT } ?: return null
        val members = recordLinkDao.groupsOfRecord(id)
            .filter { it.groupId == group.groupId }
        suspend fun rows(role: String) = members.filter { it.role == role }
            .mapNotNull { m ->
                recordDao.byId(m.recordId)?.let {
                    com.zwz.offlineledger.core.record.LotRecordRow(
                        it.id, it.localDate, it.amountCents, it.principalCents, it.timestamp
                    )
                }
            }
        return com.zwz.offlineledger.core.record.InvestmentLotMath.summarize(
            group.groupId, group.status, rows(R.ROLE_BUY), rows(R.ROLE_EXIT)
        )
    }

    /** 第 198 批：关联候选；时间严格更早、同投资账户、组未 CLOSED、不自动挑。 */
    suspend fun linkBuyCandidates(
        id: Long
    ): List<com.zwz.offlineledger.data.local.dao.LinkBuyCandidateRow> {
        val r = recordDao.byId(id) ?: return emptyList()
        val R = com.zwz.offlineledger.core.record.RecordLinkRegistry
        // 投资账户 = 取回行的 fromAccountId（资金来自投资账户）。
        val acc = r.fromAccountId ?: return emptyList()
        val already = recordLinkDao.groupsOfRecord(id).any { it.kind == R.INVESTMENT_LOT }
        if (already) return emptyList()
        return recordLinkDao.linkBuyCandidates(acc, r.localDate, r.timestamp, id)
    }

    /** 第 198 批：人工关联；由 Repository 单事务写组与成员。 */
    suspend fun attachInvestmentLot(exitId: Long, buyId: Long): Boolean =
        repository.attachInvestmentLot(exitId, buyId) != null

    /** 第 198 批：「标记完全取回」→ 组 status = CLOSED，买入行从候选消失。 */
    suspend fun setInvestmentLotClosed(groupId: Long, closed: Boolean) {
        repository.setInvestmentLotClosed(groupId, closed)
        bumpRevision()
    }

    /** 第 150 批：同一原支出最多一条返款；无则 null，供详情页决定入口是否可见。 */
    suspend fun prizeReturnSummary(id: Long): PrizeReturnSummary? {
        val r = recordDao.prizeReturnFor(id) ?: return null
        return PrizeReturnSummary(r.amountCents, r.costCents ?: 0L)
    }

    suspend fun delete(id: Long) {
        repository.deleteRecord(id)
        bumpRevision()
    }

    /** 剩余可报金额 = 原支出 − 累计已报销；非支出返回 0。 */
    suspend fun remainingSettlement(id: Long): Long {
        val original = recordDao.byId(id) ?: return 0L
        if (original.type != RecordType.EXPENSE) return 0L
        return (original.amountCents - recordDao.settlementTotalFor(id)).coerceAtLeast(0L)
    }

    /** 第 147 批：原支出详情页逐笔退款 + 累计 + 剩余，一次查询组装。 */
    suspend fun settlementSummary(id: Long): SettlementSummary {
        val original = recordDao.byId(id) ?: return SettlementSummary()
        if (original.type != RecordType.EXPENSE) return SettlementSummary()
        val rows = recordDao.settlementLinksFor(id)
        val settled = rows.sumOf { it.amountCents }
        return SettlementSummary(
            rows = rows,
            settledCents = settled,
            remainingCents = (original.amountCents - settled).coerceAtLeast(0L)
        )
    }

    /** 第 198 批：按统一关联表找 PAYMENT_SPLIT 组的两条并合成；非同组返回 null。 */
    suspend fun walletOffsetSummary(id: Long): WalletOffsetSummary? {
        val group = recordLinkDao.groupsOfRecord(id).firstOrNull {
            it.kind == com.zwz.offlineledger.core.record.RecordLinkRegistry.PAYMENT_SPLIT
        } ?: return null
        val ids = recordLinkDao.membersOfGroup(
            group.groupId,
            com.zwz.offlineledger.core.record.RecordLinkRegistry.ROLE_SPLIT_MEMBER
        )
        if (ids.size < 2) return null
        val wallet = recordDao.byId(ids.first()) ?: return null
        val actual = recordDao.byId(ids.last()) ?: return null
        return WalletOffsetSummary(
            originalCents = wallet.amountCents + actual.amountCents,
            walletCents = wallet.amountCents,
            actualCents = actual.amountCents
        )
    }

    /**
     * 第 198 批：关联记录统一反向展示（纯只读）。
     * 按 kind 分流：四类沿用迁移前逐字等价的标签；INVESTMENT_LOT 由组卡单独展示。
     */
    suspend fun relatedRecordSummary(id: Long): RelatedRecordSummary? {
        val entity = recordDao.byId(id) ?: return null
        val R = com.zwz.offlineledger.core.record.RecordLinkRegistry
        val rows = mutableListOf<RelatedLinkRow>()
        suspend fun link(targetId: Long, label: String) {
            val t = recordDao.byId(targetId) ?: return
            val accId = t.toAccountId ?: t.fromAccountId
            val acc = accId?.let { accountDao.byId(it) }
            val accName = acc?.let {
                it.name + (it.cardLast4?.takeIf { x -> x.isNotBlank() }?.let { x -> "($x)" } ?: "")
            } ?: "—"
            rows += RelatedLinkRow(t.id, label, t.amountCents, t.timestamp, accName)
        }
        val flat = recordLinkDao.groupsOfRecord(id)
        flat.groupBy { it.groupId }.values.forEach { members ->
            val self = members.firstOrNull { it.recordId == id } ?: return@forEach
            when (self.kind) {
                R.SETTLEMENT_ORIGINAL -> {
                    if (self.role == R.ROLE_SETTLEMENT)
                        members.filter { it.role == R.ROLE_ORIGINAL }
                            .forEach { link(it.recordId, "被冲减的原支出") }
                }
                R.PRIZE_RETURN -> {
                    if (self.role == R.ROLE_PRIZE_INCOME)
                        members.filter { it.role == R.ROLE_ORIGINAL }
                            .forEach { link(it.recordId, "中奖返款的成本支出") }
                }
                R.GIFT_REBATE -> {
                    if (self.role == R.ROLE_GIFT_INCOME)
                        members.filter { it.role == R.ROLE_ORIGINAL }
                            .forEach { link(it.recordId, "产生红包的原支出") }
                    if (self.role == R.ROLE_ORIGINAL && entity.type == RecordType.EXPENSE)
                        members.filter { it.role == R.ROLE_GIFT_INCOME }
                            .forEach { link(it.recordId, "返红包") }
                }
                R.PAYMENT_SPLIT ->
                    members.filter { it.role == R.ROLE_SPLIT_MEMBER && it.recordId != id }
                        .forEach { link(it.recordId, "同组流水") }
                else -> Unit
            }
        }
        return if (rows.isEmpty()) null else RelatedRecordSummary(rows)
    }

    /** 第 163 批：关联记录整行点击时按 id 取回完整明细行，供换 actionRow。 */
    suspend fun rowById(id: Long): RecordRow? = recordDao.recordRowById(id)

    /**
     * 返回是否真的写入；超额、原记录非法或到账账户跨币种时 Repository 返回 null。
     * toAccountId = null 表示原路退回（默认）。
     * 第 157 批：atEpochMilli 由退款对话框传入，MUST 能对齐银行独立流水时间；
     * 默认当前时刻仅保留既有调用兼容，UI MUST 显式传选中的时间。
     */
    /**
     * 第 206 批：INCOME 行认领为退款的候选原支出。
     * 候选由 DAO 粗筛（同币种 / 金额不小于 / 账户未归档），
     * 这里再按累计已退过滤剩余可报；MUST NOT firstOrNull 自动挑。
     */
    suspend fun refundCandidates(incomeId: Long):
        List<com.zwz.offlineledger.data.local.dao.RefundCandidateRow> {
        val income = recordDao.byId(incomeId) ?: return emptyList()
        if (income.type != RecordType.INCOME) return emptyList()
        return recordDao.refundCandidateRows(
            income.currencyCode, income.amountCents,
            income.localDate, income.timestamp
        )
            .filter {
                it.amountCents - recordDao.settlementTotalFor(it.recordId) >=
                    income.amountCents
            }
    }

    /**
     * 第 207 批：是否显示「撤销认领为收入」。
     * 判据与 Repository.undoRefundClaim 同源：SETTLEMENT + 导入来源 +
     * SETTLEMENT_ORIGINAL 组里的 ROLE_SETTLEMENT 成员。
     */
    suspend fun canUndoRefundClaim(recordId: Long): Boolean {
        val row = recordDao.byId(recordId) ?: return false
        if (row.type != RecordType.SETTLEMENT) return false
        if (row.importSource.isNullOrBlank()) return false
        return recordLinkDao.groupsOfRecord(recordId).any {
            it.kind == com.zwz.offlineledger.core.record.RecordLinkRegistry.SETTLEMENT_ORIGINAL &&
                it.recordId == recordId &&
                it.role == com.zwz.offlineledger.core.record.RecordLinkRegistry.ROLE_SETTLEMENT
        }
    }

    /** 第 207 批：撤销认领；成功即刷新列表与详情页摘要。 */
    suspend fun undoRefundClaim(recordId: Long): Boolean {
        val ok = repository.undoRefundClaim(recordId)
        if (ok) bumpRevision()
        return ok
    }

    /** 第 208 批：原地认领；返回具体失败原因（null = 成功），成功即刷新摘要。 */
    suspend fun claimRefund(incomeId: Long, originalId: Long): String? {
        val err = repository.claimRefundForIncome(incomeId, originalId)
        if (err == null) bumpRevision()
        return err
    }

    /**
     * 第 208 批：按记录编号查支出预览（只读，不做校验裁决）。
     * 编号 = 当前库内 RecordEntity.id，详情页「记录编号」一行展示；
     * 全量 CSV / 加密备份重建后 id 会重排，MUST NOT 跨备份抄号或写进关联组。
     */
    suspend fun refundPreviewById(originalId: Long): String? {
        val r = recordDao.byId(originalId) ?: return null
        if (r.type != RecordType.EXPENSE) return null
        val desc = r.description.ifBlank { r.counterparty }
        return "#" + originalId + " · " + r.localDate + " · " +
            com.zwz.offlineledger.core.money.Cents(r.amountCents).toYuanString() +
            " 元" + if (desc.isNotBlank()) " · " + desc else ""
    }

    suspend fun settle(
        id: Long,
        amountCents: Long,
        toAccountId: Long? = null,
        atEpochMilli: Long = System.currentTimeMillis()
    ): Boolean {
        val newId = repository.recordSettlement(
            id, amountCents, atEpochMilli, toAccountId
        )
        if (newId != null) bumpRevision()
        return newId != null
    }
}
