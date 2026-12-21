package com.zwz.offlineledger.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zwz.offlineledger.core.CategoryRef
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.BudgetDao
import com.zwz.offlineledger.data.local.dao.CategoryDao
import com.zwz.offlineledger.data.local.dao.CategoryTotalRow
import com.zwz.offlineledger.data.local.dao.DrillRow
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.model.BudgetScope
import com.zwz.offlineledger.engine.BudgetEngine
import com.zwz.offlineledger.engine.BudgetProgress
import com.zwz.offlineledger.engine.ChartData
import com.zwz.offlineledger.engine.ChartData.ChartSlice
import com.zwz.offlineledger.data.display.CategoryDisplay
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.engine.InsightData
import com.zwz.offlineledger.engine.SettlementNet
import com.zwz.offlineledger.engine.CostNet
import com.zwz.offlineledger.engine.ShareSlicePolicy
import com.zwz.offlineledger.engine.InvestmentGain
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SliceLevel { ROOT, CHILD }

/** 阶段 8：月度趋势默认单线，避免收支量级差大时贴底看不清。 */
enum class TrendMetric { EXPENSE, INCOME, BOTH, NET }

/** 一条预算规则的当月进度，纯展示数据。 */
data class BudgetItem(
    val id: Long,
    val name: String,
    val limitCents: Long,
    val progress: BudgetProgress
)

data class StatsUiState(
    val yearMonth: Int = MonthRange.currentYearMonth(),
    val year: Int = MonthRange.currentYearMonth() / 100,
    val mode: StatsMode = StatsMode.MONTH,
    /** 第 146 批：多年视图年数，页面内 state（重启回 5），不进备份 DTO。 */
    val multiYearCount: Int = 5,
    val sliceLevel: SliceLevel = SliceLevel.ROOT,
    /** 第 161 批：分类占比卡收支维度，默认支出；不写 prefs / 备份 DTO，冷启动回默认。 */
    val shareDimension: ShareDimension = ShareDimension.EXPENSE,
    /** 阶段 6c-1：当前币种；默认必须选中一个具体币种，不提供「全部」混算选项。 */
    val currencyCode: String = LedgerCurrency.DEFAULT,
    val currencies: List<String> = listOf(LedgerCurrency.DEFAULT),
    val totalIncomeCents: Long = 0L,
    /** 第 148 批：净支出（毛 − 退款，钳制 >= 0），不再是毛支出。 */
    val totalExpenseCents: Long = 0L,
    /** 第 148 批：毛支出，脚注「毛支出 X」用，真相源保留。 */
    val grossExpenseCents: Long = 0L,
    val settlementCents: Long = 0L,
    val netExpenseCents: Long = 0L,
    /** 第 148 批：结余单一出口 = 收入 − 毛支出 + 退款。 */
    val balanceCents: Long = 0L,
    val budgetItems: List<BudgetItem> = emptyList(),
    val rootSlices: List<ChartSlice> = emptyList(),
    val childSlices: List<ChartSlice> = emptyList(),
    val totalsCheck: ChartData.TotalsCheck? = null,
    /** 第 161 批：收入侧两套切片与独立合计校验，MUST NOT 与支出切片混用。 */
    val incomeRootSlices: List<ChartSlice> = emptyList(),
    val incomeChildSlices: List<ChartSlice> = emptyList(),
    val incomeTotalsCheck: ChartData.TotalsCheck? = null,
    val daily: List<ChartData.DailyPoint> = emptyList(),
    val monthly: List<ChartData.MonthPoint> = emptyList(),
    /** 第 23 批逐年汇总；第 146 批起年数由 multiYearCount 决定。 */
    val yearly: List<ChartData.YearPoint> = emptyList(),
    /** 阶段 8：年度逐月末资产余额，按当前币种、不混算。 */
    val assetTrend: List<Long> = emptyList(),
    val trendMetric: TrendMetric = TrendMetric.EXPENSE,
    val drillRootId: Long? = null,
    val drillRootName: String = "",
    val drillChildren: List<ChartSlice> = emptyList(),
    /** 第 167 批：显式三态，MUST NOT 用 nullable id 同时表达「未打开」与「未分类」。 */
    val drillTarget: DrillTarget = DrillTarget.None,
    val drillCategoryName: String = "",
    /** 第 167 批真机修复：当前下钻是大类还是小类，供 reload 后重查选哪条 SQL。 */
    val drillIsRoot: Boolean = false,
    val drillRows: List<DrillRow> = emptyList(),
    /** 第 168 批：分类下钻分页。pageSize 固定 100，总数只供页脚显示。 */
    val drillPage: Int = 0,
    val drillTotalCount: Long = 0L,
    /** 第 186 批：含投资损益整屏切换；不跨启动记忆，冷启动回「不含」。 */
    val includeInvestmentGain: Boolean = false,
    /** 第 186 批：独立只读聚合给出的当期已实现损益（分），可正可负。 */
    val investmentGainCents: Long = 0L,
    /** 第 13 批：洞察总结卡与 Top5 排行。 */
    val recordCount: Int = 0,
    val averageCents: Long = 0L,
    val averageUnits: Int = 0,
    val averageLabel: String = "日均",
    val topCategories: List<InsightData.RankRow> = emptyList(),
    val topCounterparties: List<InsightData.RankRow> = emptyList(),
    val topAccounts: List<InsightData.RankRow> = emptyList(),
    /** 第 27 批：一级分类 -> 该级下二级排行，供排行卡内联展开，零新增 SQL。 */
    val rankChildren: Map<Long, List<InsightData.RankRow>> = emptyMap(),
    val loading: Boolean = false
) {
    /** 第 44 批：下钻周期单一出口，MUST NOT 在各下钻入口自己换算。 */
    val drillRange: StatsDrillRange
        get() = StatsDrillRange.of(mode, yearMonth, year, multiYearCount)
}

/**
 * 第 167 批：DAO 聚合行 → 领域层的**唯一**边界归一化出口。
 * `CategoryTotalRow.categoryId` 是非空 Long，Room 把 NULL 兜成 0；
 * MUST 在这里一次性还原成 `null`，MUST NOT 让 0 流进切片 / 抵扣表 / 下钻。
 */
private fun List<CategoryTotalRow>.toCategorySums(): List<Pair<Long?, Long>> =
    map { CategoryRef.fromRowId(it.categoryId) to it.totalCents }

private fun List<CategoryTotalRow>.toCategorySumMap(): Map<Long?, Long> =
    associate { CategoryRef.fromRowId(it.categoryId) to it.totalCents }

/** 只读 ViewModel：6c-1 不新增任何写方法与事务，所有聚合只统计当前币种。 */
class StatsViewModel(
    private val recordDao: RecordDao,
    private val categoryDao: CategoryDao,
    private val budgetDao: BudgetDao,
    private val accountDao: AccountDao
) : ViewModel() {

    private val _state = MutableStateFlow(StatsUiState())
    val state: StateFlow<StatsUiState> = _state.asStateFlow()

    init { reload() }

    /** 第 186 批：整屏同源切换，MUST 触发 reload 让所有展示出口一起重算。 */
    fun setIncludeInvestmentGain(enabled: Boolean) {
        if (_state.value.includeInvestmentGain == enabled) return
        _state.value = _state.value.copy(includeInvestmentGain = enabled)
        reload()
    }

    fun setMode(mode: StatsMode) {
        _state.value = _state.value.copy(mode = mode, drillRootId = null)
        reload()
    }

    /** 第 23 批：多年视图点某年数据点，下钻回该年的年度视图。 */
    fun openYear(year: Int) {
        _state.value = _state.value.copy(
            year = year, mode = StatsMode.YEAR, drillRootId = null
        )
        reload()
    }

    /**
     * 第 145 批：统计页点时间标题一次跳到任意年月。
     * MONTH 改 yearMonth + year；YEAR / MULTI_YEAR 只改 year（不动 yearMonth，
     * 否则下钻明细页的默认月份会被悄悄改成 y*100+1）。
     * MUST NOT 复用 openYear()：它会把 mode 强制改成 YEAR。
     */
    fun selectPeriod(yearMonth: Int) {
        val s = _state.value
        _state.value = if (s.mode == StatsMode.MONTH) {
            s.copy(yearMonth = yearMonth, year = yearMonth / 100, drillRootId = null)
        } else {
            s.copy(year = yearMonth / 100, drillRootId = null)
        }
        reload()
    }

    fun setTrendMetric(metric: TrendMetric) {
        _state.value = _state.value.copy(trendMetric = metric)
    }

    /**
     * 第 146 批：调整多年视图跨度（2–15 年）。
     * 单一出口 coerce，UI 侧另做范围校验不让非法值静默变形。
     * 不写 SharedPreferences / 备份 DTO：这是查看态，不是用户配置。
     */
    fun setMultiYearCount(years: Int) {
        val n = years.coerceIn(2, 15)
        if (n == _state.value.multiYearCount) return
        _state.value = _state.value.copy(multiYearCount = n, drillRootId = null)
        reload()
    }

    fun setSliceLevel(level: SliceLevel) {
        _state.value = _state.value.copy(sliceLevel = level, drillRootId = null)
    }

    /**
     * 第 161 批：只切收支维度。MUST NOT 重置周期 / 币种 / 大类小类 / 趋势指标；
     * 两套切片在 reload 时已一并算好，切换无需重查；关掉旧维度残留的下钻 sheet。
     */
    fun setShareDimension(dimension: ShareDimension) {
        if (dimension == _state.value.shareDimension) return
        _state.value = _state.value.copy(
            shareDimension = dimension,
            drillRootId = null, drillChildren = emptyList(),
            drillTarget = DrillTarget.None, drillIsRoot = false, drillRows = emptyList()
        )
    }

    fun setCurrency(code: String) {
        if (code == _state.value.currencyCode) return
        _state.value = _state.value.copy(currencyCode = code, drillRootId = null)
        reload()
    }

    fun shiftMonth(delta: Int) {
        val ym = MonthRange.shift(_state.value.yearMonth, delta)
        _state.value = _state.value.copy(yearMonth = ym, year = ym / 100, drillRootId = null)
        reload()
    }

    fun shiftYear(delta: Int) {
        val y = _state.value.year + delta
        _state.value = _state.value.copy(year = y, drillRootId = null)
        reload()
    }

    fun openRoot(rootId: Long) {
        val s = _state.value
        val (from, to) = range(s)
        val cc = s.currencyCode
        viewModelScope.launch {
            val name = categoryName(rootId)
            val gross = recordDao.subcategoryTotalsUnderRootForCurrency(from, to, rootId, cc)
                .toCategorySums()
            val refund = recordDao.settlementByCategoryForCurrency(from, to, cc)
                .toCategorySumMap()
            val children = ChartData.netSlices(
                gross.map { (id, cents) -> ChartSlice(id, categoryName(id), null, cents) },
                refund
            )
            _state.value = _state.value.copy(
                drillRootId = rootId, drillRootName = name, drillChildren = children,
                drillTarget = DrillTarget.None, drillRows = emptyList()
            )
        }
    }

    fun openCategory(categoryId: Long?) {
        val s = _state.value
        val (from, to) = range(s)
        viewModelScope.launch {
            val name = categoryName(categoryId)
            val rows = recordDao.drillDownRowsForCurrency(
                from, to, categoryId, 100, 0, s.currencyCode, s.shareDimension.type
            )
            val total = recordDao.drillDownCountForCurrency(
                from, to, categoryId, s.currencyCode, s.shareDimension.type
            )
            _state.value = _state.value.copy(
                drillTarget = if (categoryId == null) DrillTarget.Uncategorized
                else DrillTarget.Category(categoryId),
                drillCategoryName = name, drillIsRoot = false, drillRows = rows,
                drillPage = 0, drillTotalCount = total
            )
        }
    }

    /**
     * 第 69 批（Q4B + Q6A）：分类占比卡点扇区 / 图例的**唯一**页内下钻。
     * 按大类走 rootCategoryId 查该大类全部流水，按小类走 categoryId；
     * 两条 SQL 都带 LIMIT 100 与唯一口径，MUST NOT 跳明细 Tab、
     * MUST NOT 向 DetailViewModel 注入状态、MUST NOT 全量加载。
     */
    fun openSliceRows(categoryId: Long?, isRoot: Boolean, displayName: String) {
        val s = _state.value
        val (from, to) = range(s)
        // 第 167 批：null 是「未分类」这一合法目标，MUST NOT 被当成「没点中」而 return。
        val target: DrillTarget = if (categoryId == null) DrillTarget.Uncategorized
        else DrillTarget.Category(categoryId)
        viewModelScope.launch {
            val rows = if (isRoot) {
                recordDao.drillDownRowsForRootCurrency(
                    from, to, categoryId, 100, 0, s.currencyCode, s.shareDimension.type
                )
            } else {
                recordDao.drillDownRowsForCurrency(
                    from, to, categoryId, 100, 0, s.currencyCode, s.shareDimension.type
                )
            }
            val total = if (isRoot) {
                recordDao.drillDownCountForRootCurrency(
                    from, to, categoryId, s.currencyCode, s.shareDimension.type
                )
            } else {
                recordDao.drillDownCountForCurrency(
                    from, to, categoryId, s.currencyCode, s.shareDimension.type
                )
            }
            _state.value = _state.value.copy(
                drillRootId = null, drillChildren = emptyList(),
                drillTarget = target, drillCategoryName = displayName,
                drillIsRoot = isRoot, drillRows = rows,
                drillPage = 0, drillTotalCount = total
            )
        }
    }

    fun backToChildren() {
        _state.value = _state.value.copy(
            drillTarget = DrillTarget.None, drillIsRoot = false, drillRows = emptyList(),
            drillPage = 0, drillTotalCount = 0L
        )
    }

    fun closeDrill() {
        _state.value = _state.value.copy(
            drillRootId = null, drillTarget = DrillTarget.None, drillIsRoot = false,
            drillChildren = emptyList(), drillRows = emptyList(),
            drillPage = 0, drillTotalCount = 0L
        )
    }

    /** 第 168 批：翻页只重查当前页，MUST NOT 动环图 / 中心合计 / 两套 checkTotals。 */
    fun drillNextPage() = drillGoPage(1)
    fun drillPrevPage() = drillGoPage(-1)

    private fun drillGoPage(delta: Int) {
        val s = _state.value
        if (s.drillTarget is DrillTarget.None) return
        val maxPage = if (s.drillTotalCount <= 0L) 0
        else ((s.drillTotalCount - 1) / 100).toInt()
        val next = (s.drillPage + delta).coerceIn(0, maxPage)
        if (next == s.drillPage) return
        viewModelScope.launch {
            val (from, to) = range(s)
            val cid: Long? = when (val target = s.drillTarget) {
                is DrillTarget.Category -> target.id
                DrillTarget.Uncategorized -> null
                DrillTarget.None -> return@launch
            }
            val rows = if (s.drillIsRoot) {
                recordDao.drillDownRowsForRootCurrency(
                    from, to, cid, 100, next * 100, s.currencyCode, s.shareDimension.type
                )
            } else {
                recordDao.drillDownRowsForCurrency(
                    from, to, cid, 100, next * 100, s.currencyCode, s.shareDimension.type
                )
            }
            if (_state.value.drillTarget != s.drillTarget) return@launch
            _state.value = _state.value.copy(drillRows = rows, drillPage = next)
        }
    }

    fun reload() {
        viewModelScope.launch {
            // 第 168 批：写操作后刷新 MUST 回第 1 页，否则停在旧页看到过期数据。
            _state.value = _state.value.copy(loading = true, drillPage = 0)

            // 活跃账户的币种去重；若当前选中币种已不存在则回落到第一个。
            val currencies = accountDao.all().filter { !it.isArchived }
                .map { it.currencyCode }.distinct().sorted()
                .ifEmpty { listOf(LedgerCurrency.DEFAULT) }
            val cc = if (currencies.contains(_state.value.currencyCode))
                _state.value.currencyCode else currencies.first()
            val s = _state.value.copy(currencyCode = cc, currencies = currencies)
            val (from, to) = range(s)

            val categories = categoryDao.all().associateBy { it.id }
            // 第 167 批：null 显式表示「未分类」，不再靠「查 0 查不到」的巧合。
            val nameOf: (Long?) -> String = { id ->
                id?.let { categories[it]?.name } ?: "未分类"
            }
            val colorOf: (Long?) -> String? = { id ->
                id?.let { categories[it]?.colorHex }
            }
            // 第 29 批：二级切片显示名 MUST 带父级，否则不同一级下的同名
            // 「其他」在图例 / 下钻 chip 里完全无法分辨。统一走 CategoryDisplay，
            // 与筛选面板、明细 chip 同一出口，MUST NOT 各自拼 " / "。
            val nameOfChild: (Long?) -> String = { id ->
                val c = id?.let { categories[it] }
                val parentName = c?.parentId?.let { pid -> categories[pid]?.name }
                CategoryDisplay.resolve(parentName, c?.name ?: "未分类")
            }

            var totalExpense: Long
            var totalIncome: Long
            val rootRows: List<Pair<Long?, Long>>
            val childRows: List<Pair<Long?, Long>>
            val yearTrend: List<com.zwz.offlineledger.data.local.dao.MonthTotalRow>
            if (s.mode == StatsMode.MONTH) {
                totalExpense = recordDao.totalExpenseForCurrency(s.yearMonth, cc)
                totalIncome = recordDao.totalIncomeForCurrency(s.yearMonth, cc)
                rootRows = recordDao.expenseByRootForCurrency(s.yearMonth, cc)
                    .toCategorySums()
                childRows = recordDao.expenseByCategoryForCurrency(s.yearMonth, cc)
                    .toCategorySums()
                yearTrend = emptyList()
            } else {
                yearTrend = recordDao.monthlyTrendForCurrency(from, to, cc)
                totalExpense = yearTrend.filter { it.type == "EXPENSE" }.sumOf { it.totalCents }
                totalIncome = yearTrend.filter { it.type == "INCOME" }.sumOf { it.totalCents }
                rootRows = recordDao.rootTotalsForCurrency(from, to, cc)
                    .toCategorySums()
                childRows = recordDao.categoryTotalsForCurrency(from, to, cc)
                    .toCategorySums()
            }

            // 第 186 批：独立只读聚合 → 展示层单一真相。整屏同源的关键：
            // 只在这里把 gain 并入 totalIncome / totalExpense 两个真相量，
            // 后续趋势 / 结余 / 日均 / 排行分母 / 导出全部自动跟随，
            // MUST NOT 新增第二套收支统计 SQL，净资产与账户余额不受影响。
            val gainCents = recordDao.investmentGainByMonth(from, to)
                .filter { it.currencyCode == cc }.sumOf { it.gainCents }
            if (s.includeInvestmentGain && gainCents != 0L) {
                totalIncome = InvestmentGain.incomeDisplay(totalIncome, gainCents)
                totalExpense = InvestmentGain.expenseDisplay(totalExpense, gainCents)
            }

            // ───── 第 161 批：收入侧分类切片（与支出侧同构，但分类来自 INCOME 自身）─────
            val incomeRootRows: List<Pair<Long?, Long>>
            val incomeChildRows: List<Pair<Long?, Long>>
            if (s.mode == StatsMode.MONTH) {
                incomeRootRows = recordDao.incomeByRootForCurrency(s.yearMonth, cc)
                    .toCategorySums()
                incomeChildRows = recordDao.incomeByCategoryForCurrency(s.yearMonth, cc)
                    .toCategorySums()
            } else {
                incomeRootRows = recordDao.incomeRootTotalsForCurrency(from, to, cc)
                    .toCategorySums()
                incomeChildRows = recordDao.incomeCategoryTotalsForCurrency(from, to, cc)
                    .toCategorySums()
            }

            val settleRoot = recordDao.settlementByRootForCurrency(from, to, cc)
                .toCategorySumMap()
            val settleChild = recordDao.settlementByCategoryForCurrency(from, to, cc)
                .toCategorySumMap()
            val settleTotal = recordDao.settlementTotalForCurrency(from, to, cc)
            // 第 150 批：成本支出是普通支出，已在 totalExpense 与分类聚合里。
            // deduction = min(到账毛额, 成本) 是「中奖款冲抵掉的本金」，
            // 收入侧与支出侧各减一次；分类维度作为额外抵扣并入 SETTLEMENT 抵扣表，
            // MUST NOT 把成本再算一遍（第 149 批 design 的 + netExpense 是笔误）。
            val costTotals = recordDao.costTotalsForCurrency(from, to, cc)
            val costRows = recordDao.costByCategoryForCurrency(from, to, cc)
            fun merge(a: Map<Long?, Long>, b: Map<Long?, Long>): Map<Long?, Long> =
                (a.toList() + b.toList()).groupBy { it.first }
                    .mapValues { (_, v) -> v.sumOf { it.second } }
            fun deductions(rows: List<com.zwz.offlineledger.data.local.dao.CostCategoryRow>,
                           key: (com.zwz.offlineledger.data.local.dao.CostCategoryRow) -> Long?): Map<Long?, Long> =
                rows.filter { CostNet.deduction(it.grossCents, it.costCents) > 0L }
                    .groupBy { key(it) }
                    .mapValues { (_, v) -> v.sumOf { CostNet.deduction(it.grossCents, it.costCents) } }
            val costRoot = deductions(costRows) { it.rootCategoryId ?: it.categoryId }
            val costChild = deductions(costRows) { it.categoryId }
            val incomeDisplay = CostNet.incomeDisplay(
                totalIncome, costTotals.grossCents, costTotals.costCents
            )
            // 第 148 批：所有展示出口统一走 SettlementNet 单一真相。
            // 分类切片 / 预算仍是 ChartData.netSlices 局部钳制，一行不动。
            val netTotal = CostNet.expenseDisplay(
                SettlementNet.netExpense(totalExpense, settleTotal),
                costTotals.grossCents, costTotals.costCents
            )
            val monthSettle = recordDao
                .monthlySettlementsForCurrency(from, to, cc)
                .associate { it.yearMonth to it.cents }

            // 成本抵扣与退款抵扣合并成一张表，netSlices 直接从毛支出里扣；
            // 成本支出本身不再单独加项，避免重复计一次。
            val rootDeductions = merge(settleRoot, costRoot)
            val childDeductions = merge(settleChild, costChild)
            val roots = ChartData.netSlices(toSlices(rootRows, nameOf, colorOf), rootDeductions)
            val children = ChartData.netSlices(toSlices(childRows, nameOfChild, colorOf), childDeductions)
            val check = ChartData.checkTotals(roots, children, netTotal)

            // ───── 第 161 批：收入侧净额切片 ─────
            // 带成本 INCOME 行的「本金覆盖额」按【INCOME 自身分类】分组，
            // MUST NOT 复用支出侧 costRoot / costChild（那条按 costCategoryId 分组，
            // 是成本支出的分类树，减到收入侧会把抵扣挂到错误分类）。
            // SETTLEMENT 抵扣 MUST NOT 进收入侧：退款只冲减支出。
            val incomeCostRows = recordDao.incomeCostByCategoryForCurrency(from, to, cc)
                .map { r ->
                    ShareSlicePolicy.IncomeCostRow(
                        r.categoryId, r.rootCategoryId, r.grossCents, r.costCents
                    )
                }
            // 抵扣规则收口在纯 JVM ShareSlicePolicy，MUST NOT 在 ViewModel 里各写一份。
            val incomeDeductRoot = ShareSlicePolicy.incomeDeductions(incomeCostRows, byRoot = true)
            val incomeDeductChild = ShareSlicePolicy.incomeDeductions(incomeCostRows, byRoot = false)
            val incomeCheckTotal = ShareSlicePolicy.incomeTotal(
                totalIncome, costTotals.grossCents, costTotals.costCents
            )
            val incomeRoots = ChartData.netSlices(
                toSlices(incomeRootRows, nameOf, colorOf), incomeDeductRoot
            )
            val incomeChildren = ChartData.netSlices(
                toSlices(incomeChildRows, nameOfChild, colorOf), incomeDeductChild
            )
            val incomeCheck = ChartData.checkTotals(incomeRoots, incomeChildren, incomeCheckTotal)

            // 第 27 批：排行卡「点一级展开二级」复用已有 childSlices 聚合，
            // 按 CategoryEntity.parentId 归组；不新增 DAO 查询、不改统计口径。
            val childrenByRoot = children.mapNotNull { sl ->
                val cid = sl.id ?: return@mapNotNull null
                val parent = categories[cid]?.parentId ?: return@mapNotNull null
                parent to InsightData.RankRow(
                    // 排行已在父级下展开，保留裸二级名避免重复父名；
                    // 占比图例与下钻 chip 仍用 sl.name（带父级）。
                    categories[cid]?.name ?: sl.name, sl.cents, 0,
                    InsightData.ratio(sl.cents, netTotal), cid
                )
            }.groupBy({ it.first }, { it.second })
                .mapValues { (_, v) -> v.sortedByDescending { it.cents } }

            // 预算消耗固定按「当前选中月 + 当前币种」单月聚合，不跨月、不跨币种累加。
            val ym = s.yearMonth
            val mSettleRoot = recordDao.settlementByRootForCurrency(ym, ym, cc)
                .toCategorySumMap()
            val mSettleChild = recordDao.settlementByCategoryForCurrency(ym, ym, cc)
                .toCategorySumMap()
            val mGrossRoot = recordDao.expenseByRootForCurrency(ym, cc)
                .toCategorySumMap()
            val mGrossChild = recordDao.expenseByCategoryForCurrency(ym, cc)
                .toCategorySumMap()
            val mCostTotals = recordDao.costTotalsForCurrency(ym, ym, cc)
            val mCostRows = recordDao.costByCategoryForCurrency(ym, ym, cc)
            val mCostRoot = mCostRows.filter { CostNet.deduction(it.grossCents, it.costCents) > 0L }
                .groupBy { it.rootCategoryId ?: it.categoryId }
                .mapValues { (_, v) -> v.sumOf { CostNet.deduction(it.grossCents, it.costCents) } }
            val mCostChild = mCostRows.filter { CostNet.deduction(it.grossCents, it.costCents) > 0L }
                .groupBy { it.categoryId }
                .mapValues { (_, v) -> v.sumOf { CostNet.deduction(it.grossCents, it.costCents) } }
            val mNetTotal = CostNet.expenseDisplay(
                (recordDao.totalExpenseForCurrency(ym, cc)
                    - recordDao.settlementTotalForCurrency(ym, ym, cc)).coerceAtLeast(0L),
                mCostTotals.grossCents, mCostTotals.costCents
            )
            val budgetItems = budgetDao.active().map { b ->
                val spent = when (b.scope) {
                    BudgetScope.TOTAL -> mNetTotal
                    BudgetScope.ROOT ->
                        ((mGrossRoot[b.categoryId] ?: 0L)
                            - (mSettleRoot[b.categoryId] ?: 0L)
                            - (mCostRoot[b.categoryId] ?: 0L)).coerceAtLeast(0L)
                    BudgetScope.CATEGORY ->
                        ((mGrossChild[b.categoryId] ?: 0L)
                            - (mSettleChild[b.categoryId] ?: 0L)
                            - (mCostChild[b.categoryId] ?: 0L)).coerceAtLeast(0L)
                }
                BudgetItem(b.id, b.name, b.limitCents, BudgetEngine.progress(b.limitCents, spent))
            }

            val daily = if (s.mode == StatsMode.MONTH) {
                val daySettle = recordDao
                    .dailySettlementsForCurrency(s.yearMonth, cc)
                    .associate { (it.localDate % 100) to it.cents }
                val dayCost = recordDao.dailyCostsForCurrency(s.yearMonth, cc)
                    .associate { (it.localDate % 100) to (it.grossCents to it.costCents) }
                val byDay = recordDao.dailyTotalsForCurrency(s.yearMonth, cc)
                    .associate {
                        val day = it.localDate % 100
                        val (cg, cv) = dayCost[day] ?: (0L to 0L)
                        day to (CostNet.expensePoint(
                            SettlementNet.netPoint(
                                it.expenseCents, daySettle[day] ?: 0L
                            ), cg, cv
                        ) to CostNet.incomeDisplay(it.incomeCents, cg, cv))
                    }.toMutableMap()
                // 纯退款日也补点：支出线画成 0、净结余线显示 +退款。
                daySettle.keys.forEach { d ->
                    if (!byDay.containsKey(d)) byDay[d] = (-daySettle.getValue(d)) to 0L
                }
                ChartData.fillDailySeries(
                    s.yearMonth,
                    byDay.map { (d, p) -> ChartData.DailyPoint(d, p.first, p.second) }
                )
            } else emptyList()

            // 第 148 批：趋势点位按退款发生期冲减，用 netPoint（不钳制），
            // 让净结余线在纯退款月显示正流入；支出线由 ChartData.normalize 画成 0。
            val settleByYear = monthSettle.entries.groupBy { it.key / 100 }
                .mapValues { (_, v) -> v.sumOf { it.value } }
            val costByMonth = recordDao.monthlyCostsForCurrency(from, to, cc)
                .associate { it.yearMonth to (it.grossCents to it.costCents) }

            // 第 23 批：多年视图复用同一条 monthlyTrendForCurrency 只读聚合，
            // 在纯 JVM 层按年归并，不新增 SQL、不跨币种混算。
            val yearly = if (s.mode == StatsMode.MULTI_YEAR) {
                val rows = ((s.year - s.multiYearCount + 1)..s.year).map { y ->
                    val inc = yearTrend.filter {
                        it.yearMonth / 100 == y && it.type == "INCOME"
                    }.sumOf { it.totalCents }
                    val grossExp = yearTrend.filter {
                        it.yearMonth / 100 == y && it.type == "EXPENSE"
                    }.sumOf { it.totalCents }
                    val yearCostRows = costByMonth.filter { it.key / 100 == y }.values
                    val yearCostGross = yearCostRows.sumOf { it.first }
                    val yearCostValue = yearCostRows.sumOf { it.second }
                    ChartData.YearPoint(
                        y,
                        CostNet.incomeDisplay(inc, yearCostGross, yearCostValue),
                        CostNet.expensePoint(
                            SettlementNet.netPoint(grossExp, settleByYear[y] ?: 0L),
                            yearCostGross, yearCostValue
                        )
                    )
                }
                ChartData.fillYearlySeries(s.year, s.multiYearCount, rows)
            } else emptyList()

            val monthly = if (s.mode == StatsMode.YEAR) {
                ChartData.fillYearSeries(
                    s.year,
                    (1..12).map { m ->
                        val ymi = s.year * 100 + m
                        val inc = yearTrend.filter { it.yearMonth == ymi && it.type == "INCOME" }
                            .sumOf { it.totalCents }
                        val grossExp = yearTrend.filter { it.yearMonth == ymi && it.type == "EXPENSE" }
                            .sumOf { it.totalCents }
                        val (cg, cv) = costByMonth[ymi] ?: (0L to 0L)
                        ChartData.MonthPoint(
                            m,
                            CostNet.incomeDisplay(inc, cg, cv),
                            CostNet.expensePoint(
                                SettlementNet.netPoint(grossExp, monthSettle[ymi] ?: 0L),
                                cg, cv
                            )
                        )
                    }
                )
            } else emptyList()

            // 阶段 8：年度资产线 = 当前余额倒推年初基准 + 逐月净变动累计。
            // 校准记录不进资产线（量级极小且无币种归属），见 design.md。
            val assetTrend = if (s.mode == StatsMode.YEAR) {
                val current = accountDao.totalBalanceForCurrency(cc)
                val deltas = recordDao.monthlyBalanceDeltaForCurrency(from, to, cc)
                    .associate { (it.yearMonth % 100) to it.totalCents }
                ChartData.assetSeries(current - deltas.values.sum(), deltas)
            } else emptyList()

            // 第 13 批：洞察聚合，全部走只读 SQL，按当前币种，不加载流水实体。
            val count = recordDao.insightRecordCount(from, to, cc).toInt()
            val cpItems = recordDao.insightTopCounterparties(from, to, cc, 5)
                .map { InsightData.RankItem(it.name, it.totalCents, it.cnt) }
            val accNames = accountDao.all().associateBy { it.id }
            // 第 62 批：统计页「账户」排行带卡号。RankItem.name 同时也是
            // 下钻 filterByAccount 的只读展示名，所以这一处改动会连带修好
            // 「从统计跳明细后的筛选 chip」，MUST NOT 在 UI 侧再拼一次。
            val accItems = recordDao.insightTopAccounts(from, to, cc, 5)
                .map { accRank ->
                    val label = accNames[accRank.id]?.let { accountBaseLabel(it) }
                        ?: ("账户 " + accRank.id)
                    InsightData.RankItem(
                        label, accRank.totalCents, accRank.cnt, accRank.id
                    )
                }
            val catItems = roots.map { InsightData.RankItem(it.name, it.cents, 0, it.id) }
            val units = when (s.mode) {
                StatsMode.MONTH ->
                    (MonthRange.of(s.yearMonth).second % 100).coerceAtLeast(1)
                StatsMode.YEAR -> 12
                StatsMode.MULTI_YEAR -> s.multiYearCount
            }
            val avgLabel = when (s.mode) {
                StatsMode.MONTH -> "日均"
                StatsMode.YEAR -> "月均"
                StatsMode.MULTI_YEAR -> "年均"
            }

            _state.value = s.copy(
                recordCount = count,
                // 第 148 批：日均 / 排行分母 / 顶部大数字全部改用净额，
                // 不再与「净支出」脚注两套真相。
                averageCents = InsightData.averageCents(netTotal, units),
                averageUnits = units,
                averageLabel = avgLabel,
                topCategories = InsightData.topRows(catItems, netTotal, 5),
                topCounterparties = InsightData.topRows(cpItems, netTotal, 5),
                topAccounts = InsightData.topRows(accItems, netTotal, 5),
                rankChildren = childrenByRoot,
                totalIncomeCents = incomeDisplay,
                totalExpenseCents = netTotal,
                grossExpenseCents = totalExpense,
                settlementCents = settleTotal,
                netExpenseCents = netTotal,
                balanceCents = SettlementNet.balance(totalIncome, totalExpense, settleTotal),
                budgetItems = budgetItems,
                rootSlices = roots,
                childSlices = children,
                totalsCheck = check,
                incomeRootSlices = incomeRoots,
                incomeChildSlices = incomeChildren,
                incomeTotalsCheck = incomeCheck,
                daily = daily,
                monthly = monthly,
                yearly = yearly,
                assetTrend = assetTrend,
                loading = false,
                investmentGainCents = gainCents
            )
            // 第 167 批真机修复：drillRows 原是 openSliceRows 的一次性快照，
            // 编辑 / 退款 / 返红包 / 删除后 refreshTick 变化，reload() 只算聚合，
            // 独立页还是旧列表，必须退回统计卡片重新点扇区才更新。
            // MUST 在本 launch 内串行调用：reload() 用 s.copy(...) 写回，
            // 若另起 viewModelScope，新 drillRows 会被 s 里的旧值覆盖（竞态）。
            reloadDrillRows()
        }
    }

    /**
     * 第 167 批：重查当前分类流水。MUST 与 reload() 同一 coroutine 串行，
     * MUST NOT 改两条 LIMIT 100 SQL / DrillRow 投影 / 第 161 批收支维度。
     * 查询期间若已 closeDrill()，MUST NOT 把已关闭的列表复活。
     */
    private suspend fun reloadDrillRows() {
        val s = _state.value
        val target = s.drillTarget
        // 第 167 批：when 穷尽三态，None 直接返回，Uncategorized 传 null 给 SQL。
        // 编译器替我们找漏，MUST NOT 用「nullable id」偷偷兼任「未打开」。
        val cid: Long? = when (target) {
            is DrillTarget.Category -> target.id
            DrillTarget.Uncategorized -> null
            DrillTarget.None -> return
        }
        val (from, to) = range(s)
        val rows = if (s.drillIsRoot) {
            recordDao.drillDownRowsForRootCurrency(
                from, to, cid, 100, 0, s.currencyCode, s.shareDimension.type
            )
        } else {
            recordDao.drillDownRowsForCurrency(
                from, to, cid, 100, 0, s.currencyCode, s.shareDimension.type
            )
        }
        val total = if (s.drillIsRoot) {
            recordDao.drillDownCountForRootCurrency(
                from, to, cid, s.currencyCode, s.shareDimension.type
            )
        } else {
            recordDao.drillDownCountForCurrency(
                from, to, cid, s.currencyCode, s.shareDimension.type
            )
        }
        if (_state.value.drillTarget != target) return
        _state.value = _state.value.copy(
            drillRows = rows, drillPage = 0, drillTotalCount = total
        )
    }

    /** 第 44 批：复用 StatsDrillRange 的单一出口，换算回 YYYYMM 区间。 */
    private fun range(s: StatsUiState): Pair<Int, Int> {
        val r = s.drillRange
        return (r.fromDate / 100) to (r.toDate / 100)
    }

    private suspend fun categoryName(id: Long?): String =
        id?.let { categoryDao.byId(it)?.name } ?: "未分类"

    private fun toSlices(
        rows: List<Pair<Long?, Long>>,
        nameOf: (Long?) -> String = { "分类 $it" },
        colorOf: (Long?) -> String? = { null }
    ): List<ChartSlice> = rows.map { (id, cents) ->
        ChartSlice(id, nameOf(id), colorOf(id), cents)
    }
}
