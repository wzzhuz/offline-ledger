package com.zwz.offlineledger.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.engine.ChartData
import com.zwz.offlineledger.engine.StatsLegend
import com.zwz.offlineledger.ui.components.CategoryIcon
import com.zwz.offlineledger.engine.InsightData
import com.zwz.offlineledger.ui.charts.ChartFullscreenActivity
import com.zwz.offlineledger.ui.charts.DonutChart
import com.zwz.offlineledger.ui.charts.LineChart
import com.zwz.offlineledger.ui.charts.LineSeries
import com.zwz.offlineledger.ui.components.AmountMask
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.components.YearMonthPickerDialog
import com.zwz.offlineledger.ui.theme.LedgerColors
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.zwz.offlineledger.ui.components.CategoryHeaderBlue
import com.zwz.offlineledger.ui.theme.LedgerShapes
import com.zwz.offlineledger.ui.theme.LedgerType

/** 第 69 批：收款方 / 账户折叠卡的两个维度；分类已独占占比卡。 */
private enum class OtherDim { COUNTERPARTY, ACCOUNT }

/**
 * 第 69 批修订：撤回第 68 批的蓝底身份区 / 双 Tab / 三维度混卡 / 跨 Tab 跳转。
 * 顺序：白底「统计」+ 既有周期 / 币种切换 →（警告置顶）小结卡 → 趋势卡 →
 * **分类占比卡（只分类，左上角大类⇄小类）** → 收款方 / 账户默认折叠只读卡 →
 * （年度）资产卡 → 口径入口。
 *
 * 分类占比卡环与图例列表同时可见，允许纵向滚动，MUST NOT 回到互斥切换。
 * 点扇区 / 图例走**独立导航页** `stats-category-drill`（第 167 批），
 * MUST NOT 跳明细 Tab（Q6A 彻底解耦）。
 * 既有三级下钻、双折线、资产累计推算、横屏放大、点数值、
 * 合计一致性警告 MUST 全部保留；统计口径与 NetSlices 零改动。
 */
@Composable
fun StatsScreen(
    /** 第 167 批：提升到 Activity 作用域，与 `stats-category-drill` 共享同一实例。 */
    vm: StatsViewModel,
    refreshTick: Int = 0,
    /** 第 167 批：点扇区 / 图例后导航到分类流水独立页。 */
    onOpenDrill: () -> Unit = {}
) {
    // 第 69 批 Q6A：三个跨 Tab 回调全部删除，统计页不再向明细 VM 注入状态。
    // MUST NOT 在这里再创建 ViewModel：否则独立页拿不到同一份 drillRows。
    val state by vm.state.collectAsState()
    // 第 23 批：导入 / 恢复后由 LedgerApp 转发的 refreshTick 触发立即重查。
    LaunchedEffect(refreshTick) { if (refreshTick > 0) vm.reload() }
    var pointIndex by remember { mutableStateOf<Int?>(null) }
    var pointMode by remember { mutableStateOf(StatsMode.MONTH) }
    var showAverage by remember { mutableStateOf(false) }
    var showScopeInfo by remember { mutableStateOf(false) }
    // 第 145 批：时间标题点开公共年月浮层（◀ / ▶ 仍保留）。
    var showPeriodPicker by remember { mutableStateOf(false) }
    // 第 69 批：收款方 / 账户折叠卡的维度；分类不再与它们共用一张卡。
    var otherDim by remember { mutableStateOf(OtherDim.COUNTERPARTY) }

    // 组合期间读可观察状态：隐藏金额开关一变，竖轴刻度也跟着重组。
    val hidden = AmountMask.hidden
    fun yLabels(max: Long): List<String> =
        if (hidden) List(5) { "****" } else ChartData.yAxisLabels(max)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 第 125 批：参考明细页第 119/120 批，顶部从 4 行压成 1 行。
        // 「月度 / 年度 / 多年」chips、币种 chips、底部 ⓘ 口径入口
        // 全收进右上角 ⋮；PeriodSwitcher / CurrencySwitcher 函数名保持不变，
        // 只把实现从「常驻一整行 chips」改成菜单内容。
        var menuExpanded by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "统计", style = MaterialTheme.typography.titleLarge)
            if (state.includeInvestmentGain) {
                Text(
                    text = "含投资损益",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { vm.shift(-1) }) { Text("◀") }
            // 第 145 批：接回第 41 批的公共年月浮层，跨年不再靠连点箭头。
            // 保持 Text 形态而非 TextButton：后者自带内边距与最小触摸区，
            // 会把第 126 批压平的标题行重新撑高。
            Text(
                text = (when (state.mode) {
                    StatsMode.MONTH -> MonthRange.label(state.yearMonth)
                    StatsMode.YEAR -> state.year.toString() + " 年"
                    StatsMode.MULTI_YEAR ->
                        "近 " + state.multiYearCount + " 年 · 至 " + state.year
                }) + " ▾",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 160.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showPeriodPicker = true }
                    .semantics { contentDescription = "选择统计周期" }
            )
            IconButton(onClick = { vm.shift(1) }) { Text("▶") }
            Spacer(Modifier.weight(1f))
            // 第 125 批 Q1：删掉「当前币种：X · 不跨币种汇总」整行后，
            // 标题行留一枚极小灰字，保证不打开菜单也知道当前在哪个币种。
            Text(
                text = state.currencyCode,
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "更多操作",
                        tint = LedgerColors.OnSurface
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    PeriodSwitcher(state, vm)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LedgerColors.Neutral.copy(alpha = 0.12f))
                    )
                    CurrencySwitcher(state, vm)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LedgerColors.Neutral.copy(alpha = 0.12f))
                    )
                    DropdownMenuItem(
                        text = { Text(
                            if (state.includeInvestmentGain) "投资损益：已并入（点击关闭）"
                            else "投资损益：不含（点击并入）"
                        ) },
                        onClick = {
                            menuExpanded = false
                            vm.setIncludeInvestmentGain(!state.includeInvestmentGain)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("统计口径与资产推算说明") },
                        onClick = { menuExpanded = false; showScopeInfo = true }
                    )
                }
            }
        }

        // 第 186 批：独立「投资损益」卡，来自与整屏切换同一聚合出口。
        if (state.investmentGainCents != 0L) {
            Text(
                text = "投资损益（已实现）：" +
                    (if (state.investmentGainCents > 0L) "+" else "-") +
                    formatCents(kotlin.math.abs(state.investmentGainCents)) + " 元",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }

        // 第 145 批：复用 YearMonthPickerDialog（明细页 / 记一笔 / 筛选面板同款）。
        // 统计页没有按月计数数据流，故 monthCounts 为空且 MUST NOT 灰显空月；
        // yearMode 让年度 / 多年视图直接落在年份网格，点年即确认。
        if (showPeriodPicker) {
            YearMonthPickerDialog(
                initial = if (state.mode == StatsMode.MONTH) state.yearMonth
                else state.year * 100 + 1,
                monthCounts = emptyMap(),
                onYearShown = {},
                onDismiss = { showPeriodPicker = false },
                onConfirm = { vm.selectPeriod(it); showPeriodPicker = false },
                disableEmptyMonths = false,
                yearMode = state.mode != StatsMode.MONTH
            )
        }

        // 第 161 批：合计校验按当前维度取对应那份，MUST NOT 用支出 check 报收入漂移。
        val check = if (state.shareDimension == ShareDimension.INCOME)
            state.incomeTotalsCheck else state.totalsCheck
        if (check != null && !check.consistent) {
            StatsCard {
                Text(
                    text = "⚠ 合计不一致：一级 " + formatCents(check.rootCents) +
                        " / 二级 " + formatCents(check.childCents) +
                        " / 总" + (if (state.shareDimension == ShareDimension.INCOME) "净收入" else "净支出") +
                        " " + formatCents(check.totalCents) +
                        "，差额 " + check.driftCents + " 分",
                    color = LedgerColors.ExpenseRed,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        val empty = state.recordCount == 0 &&
            state.totalExpenseCents == 0L && state.totalIncomeCents == 0L
        if (empty) {
            EmptyInsight(state, vm)
        } else {
            InsightSummaryCard(state, onAverage = { showAverage = true })
            TrendCard(
                state = state,
                vm = vm,
                pointIndex = pointIndex,
                pointMode = pointMode,
                onPoint = { idx, mode ->
                    pointIndex = if (idx < 0) null else idx
                    pointMode = mode
                },
                yLabels = { max -> yLabels(max) }
            )
            CategoryShareCard(state = state, vm = vm, onOpenDrill = onOpenDrill)
            OtherRankCard(state = state, dim = otherDim, onDim = { otherDim = it })
            TagRankCard(state = state, refreshTick = refreshTick)
            if (state.mode == StatsMode.YEAR) {
                AssetCard(
                    state = state,
                    pointIndex = pointIndex,
                    pointMode = pointMode,
                    onPoint = { idx -> pointIndex = idx; pointMode = StatsMode.YEAR },
                    yLabels = { max -> yLabels(max) }
                )
            }
        }

        // 第 125 批：ⓘ 口径说明已移入右上角 ⋮ 菜单，不再常驻页面底部。
        // showScopeInfo 的 AlertDialog 原样保留，口径内容一字未删。
    }

    if (showAverage) {
        AlertDialog(
            onDismissRequest = { showAverage = false },
            title = { Text(state.averageLabel + "怎么算") },
            text = {
                Column {
                    Text(
                        formatCents(state.totalExpenseCents) + " 元 ÷ " +
                            state.averageUnits + averageUnitLabel(state.mode) +
                            " = " + formatCents(state.averageCents) + " 元"
                    )
                    Text(
                        "分母是" + averageDenominatorText(state.mode, state.multiYearCount) +
                            "，不按有流水的天数折算；仅统计当前币种。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAverage = false }) { Text("知道了") }
            }
        )
    }

    if (showScopeInfo) {
        AlertDialog(
            onDismissRequest = { showScopeInfo = false },
            title = { Text("统计口径") },
            text = {
                Column {
                    Text("仅 EXPENSE / INCOME 且 excludeFromStats = 0；校准记录与转账不进任何图。")
                    Text(
                        "资产线按当前币种累计推算，不跨币种混算；点击任意图可查看具体金额。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showScopeInfo = false }) { Text("关闭") }
            }
        )
    }

    // 第 167 批：分类流水落点改为 NavHost 路由 `stats-category-drill` 的独立页，
    // MUST NOT 再在统计页内挂任何模态弹层。
    // 点扇区后由 onOpenDrill() 导航，drillRows 由 Activity 作用域 VM 保留。
}

/* ------------------------------------------------------------------ */
/* ① 总结卡：大数字 + 笔数 + 可解释均值 + 预算进度                        */
/* ------------------------------------------------------------------ */
/**
 * 第 125 批：支出 / 收入带符号，贴合「- 花出去、+ 收进来」的阅读习惯。
 * 金额遮蔽态 MUST 原样返回 "****"，不能因拼符号泄密；
 * 结余是净额（Cents.toYuanString 自带负号），不加前缀。
 */
private fun signedTotalText(cents: Long, sign: String): String =
    if (AmountMask.hidden) formatCents(cents) else sign + formatCents(cents)

@Composable
private fun InsightSummaryCard(state: StatsUiState, onAverage: () -> Unit) {
    StatsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            // 第 125 批：删掉「period · CNY」小字行（与顶部时间选择器 / 币种标签重复），
            // 全卡字号只剩 3 级：AmountDisplay(32) / AmountRow(16) / bodySmall。
            // 小标题 → 大数字 → 两格等宽 → 进度条 → 细线 → 脚注区（全部统一灰小字）。
            Text(
                text = "总支出",
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral
            )
            Text(
                text = signedTotalText(state.totalExpenseCents, "-") + " 元",
                style = LedgerType.AmountDisplay,
                color = LedgerColors.ExpenseRed
            )
            Text(
                text = "共 " + state.recordCount + " 笔",
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(top = 2.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "收入",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral
                    )
                    Text(
                        text = signedTotalText(state.totalIncomeCents, "+"),
                        color = LedgerColors.IncomeGreen,
                        style = LedgerType.AmountRow
                    )
                }
                // 第 148 批：结余读单一出口（收入 − 毛支出 + 退款），
                // MUST NOT 用钳制后的净支出反推，跨月纯退款月会抹平 +470。
                val balance = state.balanceCents
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "结余",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral
                    )
                    Text(
                        text = formatCents(balance),
                        color = if (balance < 0) LedgerColors.ExpenseRed else LedgerColors.IncomeGreen,
                        style = LedgerType.AmountRow
                    )
                }
            }
            // 第 68 批：一羽式支出红进度条，纯显示换算，MUST NOT 回写金额。
            val barDenom = maxOf(state.totalIncomeCents, state.totalExpenseCents, 1L)
            val barRatio = (state.totalExpenseCents.toFloat() / barDenom.toFloat())
                .coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(LedgerColors.Neutral.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barRatio)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(LedgerColors.ExpenseRed)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.averageLabel + " " + formatCents(state.averageCents) + " 元",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral
                )
                TextButton(onClick = onAverage) {
                    Text("怎么算？", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                text = "毛支出 " + formatCents(state.grossExpenseCents) +
                    " · 已退 " + formatCents(state.settlementCents) +
                    " · 净支出 " + formatCents(state.netExpenseCents),
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral
            )
            if (state.budgetItems.isNotEmpty()) {
                Text(
                    text = "本月预算（按净支出）",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral,
                    modifier = Modifier.padding(top = 8.dp)
                )
                state.budgetItems.take(2).forEach { item ->
                    val p = item.progress
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.name, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = if (p.isOver)
                                "超支 " + formatCents(p.overCents)
                            else "剩余 " + formatCents(p.remainingCents),
                            color = if (p.isOver) LedgerColors.ExpenseRed else LedgerColors.IncomeGreen,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    MiniBar(p.usedRatio, p.isOver)
                }
            }
        }
    }
}

@Composable
private fun MiniBar(ratio: Float, isOver: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(LedgerColors.Neutral.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(ratio.coerceIn(0f, 1f))
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(
                    if (isOver) LedgerColors.ExpenseRed else LedgerColors.IncomeGreen
                )
        )
    }
}

/* ------------------------------------------------------------------ */
/* ② 第 69 批：分类占比卡（只分类 / 左上角大类⇄小类 / 图例灰条担 TopN）    */
/* ------------------------------------------------------------------ */
@Composable
private fun CategoryShareCard(
    state: StatsUiState,
    vm: StatsViewModel,
    /** 第 167 批：点扇区 / 图例后导航到分类流水独立页。 */
    onOpenDrill: () -> Unit = {}
) {
    // 第 161 批：按收支维度取对应那份切片，MUST NOT 在同一张环里混两份数据。
    val isIncome = state.shareDimension == ShareDimension.INCOME
    val slices = if (state.sliceLevel == SliceLevel.ROOT)
        (if (isIncome) state.incomeRootSlices else state.rootSlices)
    else (if (isIncome) state.incomeChildSlices else state.childSlices)
    val isRoot = state.sliceLevel == SliceLevel.ROOT
    val sectors = ChartData.sectors(slices)
    val categoryIds: List<Long?> = slices.map { it.id }

    // 点扇区 / 图例都走独立页：按大类查 rootCategoryId、按小类查 categoryId。
    fun openAt(i: Int) {
        val sl = slices.getOrNull(i) ?: return
        // 第 167 批：sl.id == null 是合法的「未分类」目标，MUST NOT 被 return 掉。
        vm.openSliceRows(sl.id, isRoot, sl.name)
        onOpenDrill()
    }

    StatsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 第 70 批：一羽式「蓝色竖条 + 纯文本口径 + 独立切换图标」。
                // 文本只写「大类 / 小类」，切换交给旁边单独的图标按钮，
                // MUST NOT 把 ⇄ 拼进 chip 文本。
                // 第 161 批：使用者显式提出右上收支切换，右上角改单枚 chip；
                // 这与左上角「大类 / 小类」是两个独立维度，互不重置。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 3.dp, height = 16.dp)
                            .background(
                                CategoryHeaderBlue,
                                RoundedCornerShape(2.dp)
                            )
                    )
                    Text(
                        text = if (isRoot) "大类" else "小类",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                    IconButton(
                        onClick = {
                            vm.setSliceLevel(
                                if (isRoot) SliceLevel.CHILD else SliceLevel.ROOT
                            )
                        },
                        // 第 72 批：收紧按钮包围盒，让小箭头紧贴「大类 / 小类」，
                        // 不再像上一版那样隔着一大块空白、显得突兀。
                        modifier = Modifier.size(24.dp)
                    ) {
                        SwitchLevelIcon()
                    }
                }
                // 第 161 批：单枚「支出 ⇌ / 收入 ⇌」切换 chip（使用者 2026-12-07 定）。
                // 分类管理功能收归设置页一级卡，MUST NOT 在此留第二个入口。
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isIncome) LedgerColors.IncomeGreen.copy(alpha = 0.14f)
                            else LedgerColors.ExpenseRed.copy(alpha = 0.14f)
                        )
                        .clickable { vm.setShareDimension(state.shareDimension.toggled) }
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isIncome) "收入 ⇌" else "支出 ⇌",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isIncome) LedgerColors.IncomeGreen else LedgerColors.ExpenseRed
                    )
                }
            }
            DonutChart(
                sectors = sectors,
                totalCents = if (isIncome) state.totalIncomeCents else state.netExpenseCents,
                centerLabel = if (isIncome) "净收入" else "净支出",
                onSectorClick = { i -> openAt(i) },
                categoryIds = categoryIds,
                amountColor = if (isIncome) LedgerColors.IncomeGreen else LedgerColors.ExpenseRed
            )
            Text(
                text = "点扇区或图例看该分类流水（独立页，不跳明细页）",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* ③ 第 69 批：收款方 / 账户默认折叠只读卡（独立于分类占比）               */
/* ------------------------------------------------------------------ */
@Composable
private fun OtherRankCard(
    state: StatsUiState,
    dim: OtherDim,
    onDim: (OtherDim) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rows = when (dim) {
        OtherDim.COUNTERPARTY -> state.topCounterparties
        OtherDim.ACCOUNT -> state.topAccounts
    }
    StatsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Q3A：左上角单个切换标签，减少按钮数量。
                FilterChip(
                    selected = false,
                    onClick = {
                        onDim(
                            if (dim == OtherDim.COUNTERPARTY)
                                OtherDim.ACCOUNT else OtherDim.COUNTERPARTY
                        )
                    },
                    label = {
                        Text(if (dim == OtherDim.COUNTERPARTY) "收款方 ⇄" else "账户 ⇄")
                    }
                )
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起 ⌃" else "展开 ⌄")
                }
            }
            if (expanded) {
                if (rows.isEmpty()) {
                    Text(
                        "本周期暂无该维度数据",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    val total = rows.sumOf { it.cents }.coerceAtLeast(1L)
                    rows.forEach { row ->
                        OtherRankRow(row, StatsLegend.percent(row.cents, total))
                    }
                }
                Text(
                    text = "只读展示，按当前币种统计，不跨币种混算",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun OtherRankRow(row: InsightData.RankRow, ratio: Float) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryIcon(name = row.name, colorHex = null, size = 30)
            Text(
                text = row.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
            )
            Text(
                text = "¥" + formatCents(row.cents),
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.ExpenseRed
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 40.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(LedgerColors.SurfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CategoryHeaderBlue.copy(alpha = 0.75f))
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* ④ 趋势卡：原有折线 / 单线切换 / 点数值 / 横屏放大，一字不改地保留      */
/* ------------------------------------------------------------------ */
@Composable
private fun TrendCard(
    state: StatsUiState,
    vm: StatsViewModel,
    pointIndex: Int?,
    pointMode: StatsMode,
    onPoint: (Int, StatsMode) -> Unit,
    yLabels: (Long) -> List<String>
) {
    StatsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            // 第 125 批：卡片标题行移到数据计算之后，因为 ⛶ 横屏放大要用
            // shownValues / labels / signed；前面全是纯 JVM 派生，不渲染。
            // 第 126 批：标题行与 chips 行合并，UI 顺序为
            //「标题行（趋势 + 4 chip + ⛶）→ 图 → 气泡 → 摘要」。

            val points: List<TrendPoint> = when (state.mode) {
                StatsMode.MONTH -> state.daily.map {
                    TrendPoint(it.day.toString() + "日", it.expenseCents, it.incomeCents)
                }
                StatsMode.YEAR -> state.monthly.map {
                    TrendPoint(it.month.toString() + "月", it.expenseCents, it.incomeCents)
                }
                StatsMode.MULTI_YEAR -> state.yearly.map {
                    TrendPoint(it.year.toString() + "年", it.expenseCents, it.incomeCents)
                }
            }
            val labels = points.map { it.label }
            val expenseValues = points.map { it.expenseCents }
            val incomeValues = points.map { it.incomeCents }
            val netValues = points.map { it.incomeCents - it.expenseCents }
            val metric = state.trendMetric
            val signed = metric == TrendMetric.NET
            val shownValues: List<Long> = when (metric) {
                TrendMetric.EXPENSE -> expenseValues
                TrendMetric.INCOME -> incomeValues
                TrendMetric.BOTH -> expenseValues
                TrendMetric.NET -> netValues
            }
            val max = if (signed) ChartData.seriesMaxAbsSigned(netValues)
                else ChartData.seriesMaxSingle(
                    if (metric == TrendMetric.BOTH) expenseValues + incomeValues
                    else shownValues
                )
            val axis = if (signed) ChartData.yAxisLabelsSigned(max) else yLabels(max)
            val series: List<LineSeries> = when (metric) {
                TrendMetric.EXPENSE -> listOf(
                    LineSeries(
                        "支出", LedgerColors.ExpenseRed,
                        ChartData.normalize(expenseValues, max)
                    )
                )
                TrendMetric.INCOME -> listOf(
                    LineSeries(
                        "收入", LedgerColors.IncomeGreen,
                        ChartData.normalize(incomeValues, max)
                    )
                )
                TrendMetric.BOTH -> listOf(
                    LineSeries(
                        "支出", LedgerColors.ExpenseRed,
                        ChartData.normalize(expenseValues, max)
                    ),
                    LineSeries(
                        "收入", LedgerColors.IncomeGreen,
                        ChartData.normalize(incomeValues, max)
                    )
                )
                TrendMetric.NET -> listOf(
                    LineSeries(
                        "收入 − 支出", MaterialTheme.colorScheme.primary,
                        ChartData.normalizeSigned(netValues, max)
                    )
                )
            }
            // 第 127 批：4 枚指标改用轻量文字 tab（无边框 / 无状态层 / 无大内边距），
            // 与「趋势」纯文本标题、⛶ 纯图标同族。M3 FilterChip 自带 1dp outline、
            // 16dp 水平内边距与选中状态层，真机上像四块带框豆腐，既抢风格又占宽度。
            // 去掉 weight(1f) 均分：按内容宽度 + 8dp 紧凑 padding，整组靠右，
            // 标题与 tab 组之间用一个 Spacer 撑开，一行从「撑满」变「疏朗」。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "趋势",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                TrendMetric.values().forEach { m ->
                    TrendMetricTab(
                        text = metricLabel(m),
                        selected = state.trendMetric == m,
                        onClick = { vm.setTrendMetric(m) }
                    )
                }
                ChartZoomButton(
                    title = when (state.mode) {
                        StatsMode.MONTH -> "每日" + metricLabel(metric) + "趋势"
                        StatsMode.YEAR -> "年度收支趋势（" + state.year + "）"
                        StatsMode.MULTI_YEAR ->
                            "近 " + state.multiYearCount + " 年" + metricLabel(metric) + "趋势"
                    },
                    values = shownValues.toLongArray(),
                    labels = ArrayList(labels),
                    colorName = if (metric == TrendMetric.INCOME) "INCOME" else "EXPENSE",
                    signed = signed,
                    iconOnly = true
                )
            }
            // 口径说明只在「净结余」态留一句不可省略的计算定义；
            // 「仅当前币种 / 不跨币种 / 笔数含收入」两行整行删（顶部与 ⋮ 已承担）。
            if (signed) {
                Text(
                    text = "净结余＝收入 − 支出，可为负",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            LineChart(
                series = series,
                xLabels = labels,
                yLabels = axis,
                valueLabels = shownValues.map { compactCents(it) },
                selectedIndex = if (pointMode == state.mode) pointIndex else null,
                staggerLabels = state.mode != StatsMode.MONTH,
                guideIndex = if (pointMode == state.mode) pointIndex else null,
                zeroLine = signed,
                onPointTap = { idx -> onPoint(idx, state.mode) }
            )
            if (pointIndex != null && pointMode == state.mode) {
                val i = pointIndex ?: 0
                val inc = incomeValues.getOrElse(i) { 0L }
                val exp = expenseValues.getOrElse(i) { 0L }
                // 第 68 批：一羽式蓝色圆角气泡，随选更新，
                // MUST NOT 用 AlertDialog 遮挡图表。
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LedgerColors.Primary.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "已选 " + labels.getOrElse(i) { "" } +
                            " · 收入 " + formatCents(inc) +
                            " · 支出 " + signedTotalText(exp, "-") +
                            " · 净结余 " + formatCents(inc - exp) + " 元",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.OnSurface
                    )
                }
                Row {
                    if (state.mode == StatsMode.MULTI_YEAR) {
                        TextButton(onClick = {
                            state.yearly.getOrNull(i)?.let { vm.openYear(it.year) }
                            onPoint(-1, state.mode)
                        }) { Text("查看该年") }
                    }
                    TextButton(onClick = { onPoint(-1, state.mode) }) {
                        Text("清除选中")
                    }
                }
            }
            if (state.mode == StatsMode.MULTI_YEAR) {
                Text(
                    text = "点某年的数据点可回到该年的年度视图",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
            // 第 68 批：四项摘要全部由既有 StatsUiState 派生，零新增 DAO。
            val peakIdx = expenseValues.indices.maxByOrNull { expenseValues[it] } ?: -1
            val peakValue = expenseValues.getOrElse(peakIdx) { 0L }
            val peakLabel = labels.getOrElse(peakIdx) { "—" }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "本周期流水笔数 " + state.recordCount,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
                Text(
                    text = state.averageLabel + " " + formatCents(state.averageCents) + " 元",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "单日最高 " + formatCents(peakValue) + " 元",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
                Text(
                    text = "峰值 " + peakLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
            // 第 125 批：⛶ 已上移到标题行；「笔数含收入 / 不跨币种」说明整行删。
        }
    }
}

/* ------------------------------------------------------------------ */
/* ⑤ 年度资产卡                                                         */
/* ------------------------------------------------------------------ */
@Composable
private fun AssetCard(
    state: StatsUiState,
    pointIndex: Int?,
    pointMode: StatsMode,
    onPoint: (Int) -> Unit,
    yLabels: (Long) -> List<String>
) {
    StatsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "资产余额趋势（" + state.currencyCode + "）",
                style = MaterialTheme.typography.titleSmall
            )
            val assetMax = ChartData.seriesMax(
                listOf(state.assetTrend.map { kotlin.math.abs(it) })
            )
            LineChart(
                series = listOf(
                    LineSeries(
                        "资产余额", LedgerColors.IncomeGreen,
                        ChartData.normalize(
                            state.assetTrend.map { it.coerceAtLeast(0L) }, assetMax
                        )
                    )
                ),
                xLabels = state.monthly.map { it.month.toString() + "月" },
                yLabels = yLabels(assetMax),
                valueLabels = state.assetTrend.map { formatCents(it.coerceAtLeast(0L)) },
                selectedIndex = if (pointMode == StatsMode.YEAR) pointIndex else null,
                onPointTap = onPoint
            )
            ChartZoomButton(
                title = "资产余额趋势（" + state.currencyCode + " · " + state.year + "）",
                values = state.assetTrend.map { it.coerceAtLeast(0L) }.toLongArray(),
                labels = ArrayList(state.monthly.map { it.month.toString() + "月" }),
                colorName = "ASSET"
            )
            Text(
                text = "按当前币种累计推算，不跨币种混算；点击任意图可查看具体金额。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* 空状态与顶部切换                                                     */
/* ------------------------------------------------------------------ */
@Composable
private fun EmptyInsight(state: StatsUiState, vm: StatsViewModel) {
    StatsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("本周期还没有流水", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "当前币种 " + state.currencyCode + "，换个月份或切到年度看看。",
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(top = 6.dp)
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = { vm.shift(-1) }) { Text("上个月") }
                TextButton(onClick = { vm.setMode(StatsMode.YEAR) }) { Text("看年度") }
            }
            Text(
                text = "引导只改周期，不会清空已选币种与视图。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
    }
}

/**
 * 第 125 批：从「常驻一整行 chips + 一行说明」改成 ⋮ 菜单内的一组菜单项。
 * 函数名与调用形态 MUST 保持不变（静态断言锁定单一真相）；
 * 菜单点完不自动收起，✓ 会随重组即时更新，方便连着切周期再切币种。
 * 旧副标题「当前币种：X · 不跨币种汇总」整行删除：
 * 标题行已有 CNY 灰字标签，菜单 ✓ 是第二重保障，口径说明归 ⋮ 里的 ⓘ。
 */
@Composable
private fun CurrencySwitcher(state: StatsUiState, vm: StatsViewModel) {
    Text(
        text = "币种",
        style = MaterialTheme.typography.labelSmall,
        color = LedgerColors.Neutral,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
    state.currencies.forEach { cc ->
        DropdownMenuItem(
            text = { Text(cc) },
            leadingIcon = {
                Text(
                    if (cc == state.currencyCode) "✓" else "",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            onClick = { vm.setCurrency(cc) }
        )
    }
}

@Composable
private fun PeriodSwitcher(state: StatsUiState, vm: StatsViewModel) {
    // 第 146 批：自定义年数用独立 AlertDialog，不把 TextField 嵌进菜单
    //（菜单内输入框焦点不稳，且会把 ⋮ 撑成一长条）。
    var showCustomYears by remember { mutableStateOf(false) }
    var customYearsText by remember { mutableStateOf("") }
    Text(
        text = "周期",
        style = MaterialTheme.typography.labelSmall,
        color = LedgerColors.Neutral,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
    listOf(
        StatsMode.MONTH to "月度",
        StatsMode.YEAR to "年度",
        StatsMode.MULTI_YEAR to "多年"
    ).forEach { (mode, label) ->
        DropdownMenuItem(
            text = { Text(label) },
            leadingIcon = {
                Text(
                    if (state.mode == mode) "✓" else "",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            onClick = { vm.setMode(mode) }
        )
    }
    // 第 146 批：跨度只在多年视图出现，预设 3 / 5 / 10 / 15 + 自由输入。
    if (state.mode == StatsMode.MULTI_YEAR) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LedgerColors.Neutral.copy(alpha = 0.12f))
        )
        Text(
            text = "跨度",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
        listOf(3, 5, 10, 15).forEach { n ->
            DropdownMenuItem(
                text = { Text(n.toString() + " 年") },
                leadingIcon = {
                    Text(
                        if (state.multiYearCount == n) "✓" else "",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                onClick = { vm.setMultiYearCount(n) }
            )
        }
        DropdownMenuItem(
            text = { Text("自定义…") },
            leadingIcon = {
                Text(
                    if (state.multiYearCount !in listOf(3, 5, 10, 15)) "✓" else "",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            onClick = {
                customYearsText = state.multiYearCount.toString()
                showCustomYears = true
            }
        )
    }
    if (showCustomYears) {
        val parsed = customYearsText.toIntOrNull()
        val valid = parsed != null && parsed in 2..15
        AlertDialog(
            onDismissRequest = { showCustomYears = false },
            title = { Text("自定义年数") },
            text = {
                OutlinedTextField(
                    value = customYearsText,
                    onValueChange = {
                        customYearsText = it.filter { c -> c.isDigit() }.take(2)
                    },
                    label = { Text("年数（2–15）") },
                    singleLine = true,
                    isError = customYearsText.isNotEmpty() && !valid,
                    supportingText = {
                        if (!valid) Text("请输入 2–15 之间的整数")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        parsed?.let { vm.setMultiYearCount(it) }
                        showCustomYears = false
                    }
                ) { Text("应用") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomYears = false }) { Text("取消") }
            }
        )
    }
    // ◀ / 时间标题 / ▶ 已上移到标题行，由 StatsScreen 直接调 vm.shift。
}

private fun StatsViewModel.shift(delta: Int) {
    when (state.value.mode) {
        StatsMode.MONTH -> shiftMonth(delta)
        StatsMode.YEAR, StatsMode.MULTI_YEAR -> shiftYear(delta)
    }
}

private fun metricLabel(m: TrendMetric): String = when (m) {
    TrendMetric.EXPENSE -> "支出"
    TrendMetric.INCOME -> "收入"
    TrendMetric.BOTH -> "两者"
    TrendMetric.NET -> "净结余"
}

private fun averageUnitLabel(mode: StatsMode): String = when (mode) {
    StatsMode.MONTH -> " 天"
    StatsMode.YEAR -> " 个月"
    StatsMode.MULTI_YEAR -> " 年"
}

private fun averageDenominatorText(mode: StatsMode, multiYearCount: Int): String = when (mode) {
    StatsMode.MONTH -> "自然月天数"
    StatsMode.YEAR -> "年 12 个月"
    StatsMode.MULTI_YEAR -> "近 " + multiYearCount + " 个自然年"
}

/** 趋势卡的统一点位模型，避免月度 / 年度 / 多年写三套分支。 */
private data class TrendPoint(
    val label: String, val expenseCents: Long, val incomeCents: Long
)

/** 第 26 批：竖屏常驻标签用简化值，避免 12 点 27dp 间距下重叠。 */
private fun compactCents(c: Long): String {
    val abs = kotlin.math.abs(c)
    val sign = if (c < 0L) "-" else ""
    val yuan = abs / 100.0
    return when {
        yuan >= 10000.0 -> sign + (kotlin.math.round(yuan / 1000.0) / 10.0).toString() + "万"
        yuan >= 1000.0 -> sign + (kotlin.math.round(yuan / 100.0) / 10.0).toString() + "k"
        else -> sign + kotlin.math.round(yuan).toLong().toString()
    }
}

/**
 * 第 127 批：趋势卡指标切换的轻量文字 tab。
 *
 * 复用项目既有 `SelectNavItem` 的视觉语言（纯文字 + 极浅主色圆角底 + 无边框），
 * 但压得更紧：28dp 高、8×4dp 内边距、labelSmall。
 * 选中态靠「主色 + SemiBold + Primary@10% 浅底」三重区分，
 * 未选中态是中性灰文字 + 透明底，MUST NOT 加 outline / border / 状态层。
 * 与同一行里的「趋势」纯文本标题、⛶ 纯图标同族，零新增依赖。
 */
@Composable
private fun TrendMetricTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) LedgerColors.Primary.copy(alpha = 0.10f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) LedgerColors.Primary else LedgerColors.Neutral,
            maxLines = 1
        )
    }
}

/**
 * 第 126 批：趋势卡标题行要同时容纳 4 枚 chip，⛶ 必须收成 36dp 纯图标。
 * `iconOnly` 默认 false —— 资产卡仍用原来的「⛶ 横屏放大」文字按钮，零回归。
 * 两种形态共用同一段 launch 逻辑与 `ChartFullscreenActivity.intentFor`，
 * 横屏全屏页的完整标题一字不动；纯图标用 semantics 保留无障碍标签。
 */
@Composable
private fun ChartZoomButton(
    title: String,
    values: LongArray,
    labels: ArrayList<String>,
    colorName: String,
    signed: Boolean = false,
    iconOnly: Boolean = false
) {
    val context = LocalContext.current
    val launch = {
        context.startActivity(
            ChartFullscreenActivity.intentFor(
                context, title, values, labels, colorName, signed
            )
        )
    }
    if (iconOnly) {
        // 用 Box + clickable 而非 IconButton：后者带 48dp minimumInteractiveComponentSize /
        // 固定 stateLayer size，会把 36dp 撑大，挤掉 weight 均分出来的 chip 宽度。
        // 项目已有 24dp 图标按钮先例（SwitchLevelIcon），36dp 触摸区可接受。
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = { launch() })
                .semantics { contentDescription = "横屏放大" },
            contentAlignment = Alignment.Center
        ) {
            Text("⛶", style = MaterialTheme.typography.titleMedium)
        }
    } else {
        TextButton(onClick = { launch() }) {
            Text("⛶ 横屏放大", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/* ------------------------------------------------------------------ */

/* ------------------------------------------------------------------ */
/* ⑦ 第 70 批：纯白卡片 + 独立口径切换图标                              */
/* ------------------------------------------------------------------ */

/**
 * 第 70 批：统计页卡片统一出口。
 *
 * M3 `Card` 默认带 1.dp tonalElevation，会把纯白容器染成淡蓝灰，
 * 这正是「灰不拉几、边界糊」的根因。显式容器色（第 78 批改读
 * `LedgerColors.CardSurface`，浅色纯白 / 深色 #1E2025）+ `defaultElevation = 0.dp`
 * 后，卡片与页面底形成清晰边界；
 * 不新增阴影 / 描边（基线禁用卡片堆叠与阴影）。
 */
@Composable
private fun StatsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = LedgerShapes.Card,
        colors = CardDefaults.cardColors(containerColor = LedgerColors.CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}

/**
 * 第 72 批：一羽式**半箭头**切换图标（形如 `⇌`），按真机反馈收小、收细、收淡。
 *
 * 形状沿用第 71 批（上箭头只有上半个尖、下箭头只有下半个尖的鱼叉形），
 * 但上一版 20dp / 2f 线宽 / 饱和蓝 / 32dp 按钮包围盒太"抢"，
 * 和粗体「大类 / 小类」并排显得大而突兀。一羽那个是**浅灰蓝细线小图标**，
 * 几乎与口径文字同等视觉重量、紧贴文字右侧。
 * 本批：14dp、1.2f 线宽、CategoryHeaderBlue 55% 透明、24dp 按钮盒。
 * 零新增依赖 / 零资源 / 零实验性 API，只用 Canvas.drawLine。
 */
@Composable
private fun SwitchLevelIcon() {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val c = CategoryHeaderBlue.copy(alpha = 0.55f)
        val sw = 1.2f
        val x1 = 1.dp.toPx()
        val x2 = w - 1.dp.toPx()
        val tip = 4.5.dp.toPx()
        val yu = h * 0.34f
        val yd = h * 0.66f
        // 上 →：只画上半个箭头尖
        drawLine(c, Offset(x1, yu), Offset(x2, yu), sw)
        drawLine(c, Offset(x2 - tip, yu - tip), Offset(x2, yu), sw)
        // 下 ←：只画下半个箭头尖
        drawLine(c, Offset(x2, yd), Offset(x1, yd), sw)
        drawLine(c, Offset(x1 + tip, yd + tip), Offset(x1, yd), sw)
    }
}

/**
 * 第 75 批：标签统计维度。多标签是交叉关系，合计会超过总支出，
 * 所以这里 MUST NOT 算百分比，只给命中金额 / 笔数 / 相对条形。
 * 与分类占比卡彼此独立，切换标签 MUST NOT 影响扇区数字。
 */
@Composable
private fun TagRankCard(state: StatsUiState, refreshTick: Int) {
    val context = LocalContext.current
    val dao = remember {
        com.zwz.offlineledger.ui.LedgerDi.entryPoint(context).tagDao()
    }
    val (fromYm, toYm) = when (state.mode) {
        StatsMode.MONTH -> state.yearMonth to state.yearMonth
        StatsMode.YEAR -> state.year * 100 + 1 to state.year * 100 + 12
        StatsMode.MULTI_YEAR -> 0 to 999999
    }
    val rows by produceState(
        initialValue = emptyList<com.zwz.offlineledger.data.local.dao.TagStatRow>(),
        dao, fromYm, toYm, state.currencyCode, refreshTick
    ) {
        value = runCatching { dao.tagStats(fromYm, toYm, state.currencyCode) }
            .getOrDefault(emptyList())
    }
    if (rows.isEmpty()) return
    val maxCents = rows.maxOf { it.hitCents ?: 0L }.coerceAtLeast(1L)
    StatsCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = "标签", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "一笔可含多个标签，合计可能大于总支出；这里只给命中金额与笔数，不算百分比。",
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral
            )
            rows.forEach { r ->
                Text(
                    text = "#" + r.name + "  " + formatCents(r.hitCents ?: 0L) +
                        "  ·  " + (r.hitCount ?: 0) + " 笔",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(((r.hitCents ?: 0L).toFloat() / maxCents.toFloat()).coerceIn(0.02f, 1f))
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(CategoryHeaderBlue)
                    )
                }
            }
        }
    }
}
