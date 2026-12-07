package com.zwz.offlineledger.ui.detail

import com.zwz.offlineledger.data.display.CategoryDisplay
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.ui.components.RecordRowCard
import com.zwz.offlineledger.ui.record.PrizeReturnScreen
import com.zwz.offlineledger.ui.record.GiftRebateScreen
import com.zwz.offlineledger.ui.components.AccountSelectDialog
import com.zwz.offlineledger.data.paging.DetailGranularity
import com.zwz.offlineledger.data.paging.DetailTimeMode
import com.zwz.offlineledger.data.paging.FilterField
import com.zwz.offlineledger.data.paging.RecordFilter
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.ui.components.YearMonthPickerDialog
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.ui.record.DateTimeRow
import com.zwz.offlineledger.ui.record.LedgerDatePicker
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.ZoneOffset
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    refreshTick: Int,
    vm: DetailViewModel,
    listState: LazyListState,
    onEdit: (Long) -> Unit,
    /**
     * 第 93 批引入；第 119 批改形态：不再是标题行独立图标按钮，
     * 而是平铺进右上角 ⋮ 菜单的一组菜单项（其他 Tab 仍不常驻）。
     */
    virtualBookEntry: @Composable () -> Unit = {}
) {
    val pagingItems = vm.pagingData.collectAsLazyPagingItems()
    val overview by vm.overview.collectAsState()
    val filter by vm.filter.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val categories by vm.categories.collectAsState()
    /** 第 11 批：筛选面板交易对方联想的全量候选。 */
    val counterparties by vm.counterparties.collectAsState()

    var showFilter by remember { mutableStateOf(false) }
    /** 第 41 批：月份条点开 YearMonthPicker，一次点到任意年月。 */
    var showMonthPicker by remember { mutableStateOf(false) }
    val monthCounts by vm.monthCounts.collectAsState()
    var actionRow by remember { mutableStateOf<RecordRow?>(null) }
    var pendingDelete by remember { mutableStateOf<RecordRow?>(null) }
    var settleRow by remember { mutableStateOf<RecordRow?>(null) }
    var settleAmount by remember { mutableStateOf("") }
    var settleError by remember { mutableStateOf<String?>(null) }
    /** 第 147 批：退款到账账户（null = 原支出账户，原路退回）。 */
    var settleToAccountId by remember { mutableStateOf<Long?>(null) }
    /** 模态壳不嵌套模态壳：选账户 / 日期 / 时间时先收起 AlertDialog，选完再重开。 */
    var showSettleAccountPicker by remember { mutableStateOf(false) }
    /** 第 157 批：退款流水时间（默认当前时刻，可改成银行独立流水的日期时间）。 */
    var settleTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var showSettleDatePicker by remember { mutableStateOf(false) }
    var showSettleTimePicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    /** 第 150 批：中奖返款独立全屏页，命中时整页让位（early return）。 */
    var prizeReturnRow by remember { mutableStateOf<RecordRow?>(null) }
    /** 第 163 批：返红包 / 赠送独立全屏页，与中奖返款并列第三个入口。 */
    var giftRebateRow by remember { mutableStateOf<RecordRow?>(null) }
    /** 第 163 批：关联记录整行点击的返回栈，系统返回先回上一个详情页。 */
    var relatedStack by remember { mutableStateOf(listOf<RecordRow>()) }
    /** 第 159 批：退款 / 返款保存后让详情页三个摘要重新查一次。 */
    var detailRevision by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    // 第 159 批真机修复：中奖返款全屏页既不是 NavHost 路由也不是 Dialog，
    // 没有内部 BackHandler 时系统手势返回会直接收掉 Activity 退出 App。
    // 放在 early return 之前注册，返回只关这一层，回到下面的详情页。
    BackHandler(enabled = prizeReturnRow != null) { prizeReturnRow = null }
    // 第 163 批：返红包页同样要消费系统返回，MUST NOT 退出 App。
    BackHandler(enabled = giftRebateRow != null) { giftRebateRow = null }

    val prizeTarget = prizeReturnRow
    if (prizeTarget != null) {
        PrizeReturnScreen(
            original = prizeTarget,
            onBack = { prizeReturnRow = null },
            onSaved = { prizeReturnRow = null; detailRevision++; vm.bumpRevision() }
        )
        return
    }
    val giftTarget = giftRebateRow
    if (giftTarget != null) {
        GiftRebateScreen(
            original = giftTarget,
            onBack = { giftRebateRow = null },
            onSaved = { giftRebateRow = null; detailRevision++; vm.bumpRevision() }
        )
        return
    }

    /** 第 24 批：官方 PullToRefreshBox，手势只在列表已到顶部时接管；
     *  刻意不加 TopAppBar 无障碍刷新按钮（使用者明确要求不多出业务按钮）。
     *  isRefreshing 与首次加载标志分离，避免两个转圈。 */
    var isRefreshing by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(refreshTick) {
        if (refreshTick > 0) vm.bumpRevision()
    }

    /**
     * 第 46 批：切月已由 vm.locateMonth 写回 _filter 触发 Pager 重查，
     * 锚点只在分页首屏 / 后续加载到达后滚到该月首条。
     * MUST NOT 再要求用户「继续下滑后再点一次」：目标月无记录时列表本身为空即是反馈，
     * 空月在 YearMonthPicker 里已灰显不可点。
     */
    val anchorMonth by vm.anchorMonth.collectAsState()
    LaunchedEffect(anchorMonth, pagingItems.itemCount, pagingItems.loadState.refresh) {
        anchorMonth?.let { ym ->
            if (pagingItems.loadState.refresh is LoadState.NotLoading) {
                val idx = (0 until pagingItems.itemCount).firstOrNull { i ->
                    pagingItems.peek(i)?.let { it.localDate / 100 == ym } == true
                }
                if (idx != null) {
                    listState.animateScrollToItem(idx)
                    vm.consumeAnchor()
                }
            }
        }
    }

    // 第 45 批：actionRow != null 时整页切到只读详情页，明细列表整体让位，
    // 不新增 NavHost 路由、不动 4 Tab 骨架。
    if (actionRow == null) {
    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                vm.bumpRevision()
                isRefreshing = true
                scope.launch {
                    delay(420)
                    isRefreshing = false
                    snackbarHostState.showSnackbar(
                        "已刷新 · " + pagingItems.itemCount + " 条记录"
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                MonthOverviewCard(
                    overview = overview,
                    activeFilterCount = filter.activeCount(),
                    timeSummary = filter.timeSummary(pagingItems.itemCount),
                    showOverview = filter.showMonthOverview(),
                    // 第 48 批：表头读单一派生周期，不再读 _overview 那份独立月份。
                    periodTitle = filter.displayPeriodLabel(),
                    granularity = filter.granularity,
                    allMonths = filter.allMonths,
                    timeMode = filter.timeMode(),
                    onTimeMode = { vm.setTimeMode(it) },
                    onClear = { vm.clearFilter() },
                    onPrev = { vm.switchMonth(-1) },
                    onNext = { vm.switchMonth(1) },
                    onPickMonth = { showMonthPicker = true },
                    onFilter = { showFilter = true },
                    virtualBookEntry = virtualBookEntry
                )
                // 第 76 批：撤回互斥三选一 drillLabel，所有生效条件统一出 chip，
                // 每枚独立 ✕ 只清自己；点文字区打开筛选面板。
                val chips = buildFilterChips(filter, accounts, categories)
                if (chips.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        chips.forEach { c ->
                            FilterConditionChip(
                                label = c.label,
                                onOpen = { showFilter = true },
                                onClear = { vm.clearFilterField(c.field) }
                            )
                        }
                    }
                }

                LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                    items(
                        count = pagingItems.itemCount,
                        key = pagingItems.itemKey { it.id }
                    ) { index ->
                        val row = pagingItems[index] ?: return@items
                        val previous = if (index > 0) pagingItems.peek(index - 1) else null
                        val ym = row.localDate / 100
                        // 第 42 批：跨月连续列表，月分组头只在 UI 层插入，
                        // 复用已有 monthCounts 角标，MUST NOT 另跑聚合查询。
                        if (previous == null || previous.localDate / 100 != ym) {
                            MonthGroupHeader(ym, monthCounts[ym])
                        }
                        if (previous == null || previous.localDate != row.localDate) {
                            // 第 47 批：跨范围态 overview 只按当前查看月聚合，
                            // 日头不显示错月 / 0 值合计，只显示日期；不新增聚合查询。
                            DayHeader(
                                row.localDate,
                                if (filter.showMonthOverview()) overview.dailyTotals[row.localDate]
                                else null
                            )
                        }
                        RecordRowCard(row = row, onClick = { actionRow = row })
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
    }

    // 第 45 批：点击记录直接进详情页；删除 / 报销仍复用下方既有二次确认。
    // 第 46 批：只读 / 编辑统一返回出口，并消费全面屏左滑返回，
    // 否则内部二级页没挂 BackHandler，系统 back 会直接收掉 Activity 退出 App。
    val closeDetail = { actionRow = null }
    actionRow?.let { target ->
        val canSettle = try {
            RecordType.valueOf(target.type) == RecordType.EXPENSE
        } catch (e: IllegalArgumentException) {
            false
        }
        // 第 147 批：打开原支出详情时一次查回逐笔退款；refreshTick 变化时重查，
        // 保证刚确认的退款立刻反映到「已退累计 / 剩余可报」。
        val settlementSummary by produceState<SettlementSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = if (canSettle) vm.settlementSummary(target.id) else null
        }
        // 第 150 批：中奖返款摘要，与退款摘要并列但独立；refreshTick 变化即重查，
        // 刚保存的返款会立刻把入口收起并显示摘要。
        val prizeReturnSummary by produceState<PrizeReturnSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = if (canSettle) vm.prizeReturnSummary(target.id) else null
        }
        // 第 158 批：权益钱包拆出的两条在详情页合成「一笔消费」；
        // 明细列表仍两条，MUST NOT 在列表里合并。
        val walletOffsetSummary by produceState<WalletOffsetSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = if (canSettle) vm.walletOffsetSummary(target.id) else null
        }
        // 第 163 批：四类关联统一反向展示；纯只读，与三种既有摘要并列独立。
        val relatedRecord by produceState<RelatedRecordSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = vm.relatedRecordSummary(target.id)
        }
        // 只消费事件，不接管返回动画、不拦 predictive back 预览；
        // 编辑表单是外部 Dialog，其自身 onDismiss 处理未保存改动，无需在此重复拦截。
        // 第 163 批：点「关联记录」跳到另一条流水后，系统返回 MUST 先回
        // 上一个详情页，MUST NOT 直接退回明细列表页。
        BackHandler(enabled = true) {
            if (relatedStack.isNotEmpty()) {
                actionRow = relatedStack.last()
                relatedStack = relatedStack.dropLast(1)
            } else {
                closeDetail()
            }
        }
        RecordDetailPage(
            row = target,
            onClose = closeDetail,
            onEdit = { id -> actionRow = null; onEdit(id) },
            onDelete = { actionRow = null; pendingDelete = target },
            settlementSummary = settlementSummary,
            prizeReturn = prizeReturnSummary,
            walletOffset = walletOffsetSummary,
            relatedRecords = relatedRecord,
            onGiftRebate = if (canSettle) {
                {
                    // 第 159 批口径：保留 actionRow，全屏页盖在详情页之上。
                    giftRebateRow = target
                }
            } else null,
            onOpenRelated = { relatedId ->
                scope.launch {
                    val current = actionRow
                    val next = vm.rowById(relatedId)
                    if (current != null && next != null) {
                        relatedStack = relatedStack + current
                        actionRow = next
                    }
                }
            },
            onPrizeReturn = if (canSettle && prizeReturnSummary == null) {
                {
                    // 第 159 批：保留 actionRow，详情页留在底层；
                    // 置 null 会让详情页让位回列表页，同时丢掉详情页的 BackHandler。
                    prizeReturnRow = target
                }
            } else null,
            onSettle = if (canSettle) {
                {
                    // 第 159 批：保留 actionRow，退款弹窗盖在详情页之上，
                    // MUST NOT 让详情页让位回列表页。
                    scope.launch {
                        settleAmount = Cents(vm.remainingSettlement(target.id)).toYuanString()
                        settleError = null
                        settleToAccountId = target.fromAccountId
                        settleTimestamp = System.currentTimeMillis()
                        showSettleAccountPicker = false
                        showSettleDatePicker = false
                        showSettleTimePicker = false
                        settleRow = target
                    }
                }
            } else null
        )
    }

    val settleTarget = settleRow
    /** 第 159 批：单一关闭出口（系统返回 / 取消 / 保存成功共用）。 */
    val closeSettle = {
        settleRow = null
        settleToAccountId = null
        settleError = null
        showSettleAccountPicker = false
        showSettleDatePicker = false
        showSettleTimePicker = false
    }
    // 第 159 批真机修复：picker 展开时 AlertDialog 已收起，系统手势返回 MUST
    // 由这一层消费（先关 picker，再关弹窗），MUST NOT 直接退出 App。
    // 注册在 actionRow 的 BackHandler 之后，优先级更高。
    BackHandler(enabled = settleTarget != null) {
        when {
            showSettleDatePicker -> showSettleDatePicker = false
            showSettleTimePicker -> showSettleTimePicker = false
            showSettleAccountPicker -> showSettleAccountPicker = false
            else -> closeSettle()
        }
    }
    // 第 147 批：到账账户可改、默认原路；第 157 批：日期 / 时间也可改。
    // 模态壳不嵌套：任一 picker 展开时先收起 AlertDialog，选完（state 在顶层）再重开。
    if (settleTarget != null && !showSettleAccountPicker &&
        !showSettleDatePicker && !showSettleTimePicker
    ) {
        val settleAccount = accounts.firstOrNull { it.id == settleToAccountId }
        val settleZoned = Instant.ofEpochMilli(settleTimestamp).atZone(LedgerClock.zoneId)
        val settleLocalDate = LedgerClock.fromEpochMilli(settleTimestamp).localDate
        val settleToday = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
        val settleTimeLabel = "%02d:%02d".format(settleZoned.hour, settleZoned.minute)
        AlertDialog(
            onDismissRequest = { closeSettle() },
            title = { Text("报销 / 退款") },
            text = {
                Column {
                    Text(
                        text = "原支出 " + formatCents(settleTarget.amountCents) +
                            " 元；输入框已填剩余可报金额。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = settleAmount,
                        onValueChange = { settleAmount = it },
                        label = { Text("金额（元）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "到账账户：" +
                                (settleAccount?.let { accountBaseLabel(it) } ?: "—"),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showSettleAccountPicker = true }) {
                            Text("更改")
                        }
                    }
                    DateTimeRow(
                        localDate = settleLocalDate,
                        timeLabel = settleTimeLabel,
                        isToday = settleLocalDate == settleToday,
                        onPick = { showSettleDatePicker = true },
                        onPickTime = { showSettleTimePicker = true },
                        onToday = { settleTimestamp = System.currentTimeMillis() }
                    )
                    settleError?.let {
                        Text(
                            text = it,
                            color = LedgerColors.ExpenseRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = try {
                        Cents.fromYuan(settleAmount).value
                    } catch (e: IllegalArgumentException) {
                        settleError = e.message ?: "金额格式非法"
                        return@TextButton
                    }
                    if (cents <= 0L) {
                        settleError = "金额必须大于 0"
                        return@TextButton
                    }
                    scope.launch {
                        val ok = vm.settle(
                            settleTarget.id, cents, settleToAccountId, settleTimestamp
                        )
                        if (ok) {
                            closeSettle()
                            detailRevision++
                        } else {
                            settleError =
                                "报销失败：累计已报可能超过原支出金额，或到账账户币种不一致"
                        }
                    }
                }) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { closeSettle() }) { Text("取消") }
            }
        )
    }

    if (settleTarget != null && showSettleAccountPicker) {
        // SETTLEMENT 仍复制原支出币种（主 spec 646 条）：只列同币种、未归档账户；
        // Repository 内再校验一次，防绕过 UI 直接传跨币种 id。
        val originalCurrency = accounts
            .firstOrNull { it.id == settleTarget.fromAccountId }?.currencyCode
        val candidates = accounts.filter { a ->
            !a.isArchived &&
                (originalCurrency == null || a.currencyCode == originalCurrency)
        }
        AccountSelectDialog(
            accounts = candidates,
            selectedId = settleToAccountId,
            allowNone = false,
            title = "退款到账账户",
            onSelect = { id ->
                if (id != null) settleToAccountId = id
                showSettleAccountPicker = false
            },
            onDismiss = { showSettleAccountPicker = false }
        )
    }

    // 第 157 批：日期 / 时间换算与 PrizeReturnScreen 同构（LedgerClock.zoneId），
    // MUST NOT 另写一套时区逻辑；选完 date 保留原时分，选完 time 保留原日期。
    if (settleTarget != null && showSettleDatePicker) {
        LedgerDatePicker(
            timestamp = settleTimestamp,
            onDismiss = { showSettleDatePicker = false },
            onConfirm = { millis ->
                val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                val z = Instant.ofEpochMilli(settleTimestamp).atZone(LedgerClock.zoneId)
                settleTimestamp = day.atTime(z.hour, z.minute)
                    .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
                showSettleDatePicker = false
            }
        )
    }
    if (settleTarget != null && showSettleTimePicker) {
        // 第 159 批真机修复：MUST NOT 在重组里立即把 showSettleTimePicker 置回
        // false —— 那样 AlertDialog 会立刻重新出现，盖住同步 show 的平台
        // TimePickerDialog，表现为「时间弹窗在下层、选不了」。
        // 改为 LaunchedEffect 只 show 一次，dismiss（确认 / 取消 / 系统返回）
        // 后才复位，此时 AlertDialog 才重新出现且金额与到账账户不丢。
        val timeBase = settleTimestamp
        LaunchedEffect(Unit) {
            val z = Instant.ofEpochMilli(timeBase).atZone(LedgerClock.zoneId)
            val dialog = android.app.TimePickerDialog(
                context,
                { _, hour, minute ->
                    val day = Instant.ofEpochMilli(settleTimestamp)
                        .atZone(LedgerClock.zoneId).toLocalDate()
                    settleTimestamp = day.atTime(hour, minute)
                        .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
                },
                z.hour, z.minute, true
            )
            dialog.setOnDismissListener { showSettleTimePicker = false }
            dialog.show()
        }
    }

    if (showFilter) {
        FilterSheet(
            initial = filter,
            accounts = accounts,
            categories = categories,
            counterparties = counterparties,
            onApply = { vm.applyFilter(it) },
            onClear = { vm.clearFilter() },
            onDismiss = { showFilter = false }
        )
    }

    if (showMonthPicker) {
        YearMonthPickerDialog(
            initial = filter.displayYearMonth(),
            monthCounts = monthCounts,
            onYearShown = { vm.loadMonthCounts(it) },
            onDismiss = { showMonthPicker = false },
            onConfirm = { vm.selectMonth(it); showMonthPicker = false },
            disableEmptyMonths = filter.granularity != DetailGranularity.YEAR,
            yearMode = filter.granularity == DetailGranularity.YEAR
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这笔流水？") },
            text = {
                val label = target.categoryName ?: "转账"
                Text(
                    "分类：$label，金额 " + formatCents(target.amountCents) +
                        " 元。删除后会移入回收站，可在设置页恢复，账户余额将同步回滚。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        vm.delete(target.id)
                        pendingDelete = null
                    }
                }) { Text("删除", color = LedgerColors.ExpenseRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

/**
 * 第 120 批：概览三数一等分一块，小标签 + titleSmall 金额。
 * 比原来散在两行更成组、更醒目，但只占一行高度，不把顶部撑大。
 * 金额统一走 formatCents，隐藏金额时三数同步遮蔽。
 */
@Composable
private fun OverviewAmount(
    label: String,
    cents: Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            maxLines = 1
        )
        Text(
            text = formatCents(cents),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MonthOverviewCard(
    overview: MonthOverview,
    activeFilterCount: Int,
    timeSummary: String,
    showOverview: Boolean,
    periodTitle: String,
    granularity: DetailGranularity,
    /** 第 119 批：时间模式三态由 ⋮ 单选，标题行不再常驻两套 chip。 */
    allMonths: Boolean,
    timeMode: DetailTimeMode?,
    onTimeMode: (DetailTimeMode) -> Unit,
    onClear: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPickMonth: () -> Unit,
    onFilter: () -> Unit,
    virtualBookEntry: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // 第 119 批：标题行收进 ⋮；第 120 批：标题改自适应宽度（不再
        // weight(1f) 撑满中间），腾出的右侧空间把筛选按钮从下方挪上来。
        // 旧「月 / 年」chip、第二行「按月 / 全部」chip、独立虚拟账本图标
        // 全部收进右上角 ⋮；360dp 下标题自适应不截字，筛选与 ⋮ 排右侧。
        var menuExpanded by remember { mutableStateOf(false) }
        val unit = if (granularity == DetailGranularity.YEAR) "年" else "月"
        val navPrefix = if (allMonths) "定位到上一" else "上一"
        val navSuffix = if (allMonths) "定位到下一" else "下一"
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev) {
                Icon(
                    Icons.Filled.KeyboardArrowLeft,
                    contentDescription = navPrefix + unit
                )
            }
            Text(
                text = periodTitle + " ▾",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 160.dp)
                    .clickable(onClick = onPickMonth)
            )
            IconButton(onClick = onNext) {
                Icon(
                    Icons.Filled.KeyboardArrowRight,
                    contentDescription = navSuffix + unit
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onFilter) {
                Text(
                    if (activeFilterCount > 0) "筛选 ($activeFilterCount)" else "筛选",
                    style = MaterialTheme.typography.labelMedium
                )
            }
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
                    Text(
                        "时间模式",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    listOf(
                        DetailTimeMode.MONTH to "按月",
                        DetailTimeMode.YEAR to "按年",
                        DetailTimeMode.ALL to "全部"
                    ).forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            leadingIcon = {
                                Text(
                                    if (timeMode == mode) "✓" else "",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            onClick = { menuExpanded = false; onTimeMode(mode) }
                        )
                    }
                    if (timeMode == null) {
                        Text(
                            "当前为自定义范围 · 选任一模式会清除起止日期",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LedgerColors.Neutral.copy(alpha = 0.12f))
                    )
                    Text(
                        "虚拟账本",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    // 第 119 批：不再是独立图标按钮，菜单项直接平铺在 ⋮ 里。
                    virtualBookEntry()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LedgerColors.Neutral.copy(alpha = 0.12f))
                    )
                    DropdownMenuItem(
                        text = { Text("清空筛选") },
                        enabled = activeFilterCount > 0,
                        onClick = { menuExpanded = false; onClear() }
                    )
                }
            }
        }
        // 第 47 批：顶部月概览只在「无筛选 · 月粒度 · 单月窄视图」显示。
        // 统计下钻 / 显式范围 / 全部时间 / 年粒度 / 任意筛选条件下，
        // overview 与列表不同口径，MUST NOT 显示错月数字。
        if (showOverview) {
            // 第 120 批：原来四行（支出收入 / 币种 / 时间 / 结余+筛选）压成一行三数。
            // 币种行是死分支：showMonthOverview() 要求 activeCount()==0，而
            // currencyCode 计入 activeCount，所以「当前币种」永远走不到，
            // 整行恒定显示「全部币种…」；时间行与顶部标题重复。两行都删。
            // 筛选按钮已上挪到标题行，两种态的标题行完全一致。
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverviewAmount(
                    label = "支出", cents = overview.expenseCents,
                    color = LedgerColors.ExpenseRed,
                    modifier = Modifier.weight(1f)
                )
                OverviewAmount(
                    label = "收入", cents = overview.incomeDisplayCents,
                    color = LedgerColors.IncomeGreen,
                    modifier = Modifier.weight(1f)
                )
                OverviewAmount(
                    label = "结余", cents = overview.balanceCents,
                    color = if (overview.balanceCents < 0) LedgerColors.ExpenseRed
                    else LedgerColors.IncomeGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            // 隐藏态：筛选按钮已上挪，这里只留一行范围说明。
            // 自定义范围 / 统计下钻 / 全部时间的「当前定位 · 共 N 条命中」
            // 仍由 timeSummary 单一出口承担，标题之外不重复造文案。
            Text(
                text = timeSummary,
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LedgerColors.Neutral.copy(alpha = 0.12f))
    )
}

/** 第 42 批：跨月分组头。不 sticky（Paging items 无法直接用 stickyHeader），
 *  不显示月合计（不新增聚合查询），只显示月份与已有角标命中数。 */
@Composable
private fun MonthGroupHeader(yearMonth: Int, count: Int?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = MonthRange.label(yearMonth),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = count?.let { "共 " + it + " 条" } ?: "",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
    }
}

@Composable
private fun DayHeader(localDate: Int, totals: Pair<Long, Long>?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = MonthRange.dateLabel(localDate),
            style = MaterialTheme.typography.labelLarge
        )
        // 第 47 批：totals == null 表示跨范围态，只显示日期，
        // 不把 0 伪装成「本日无收支」，也不新增按范围的日聚合查询。
        if (totals != null) {
            Text(
                text = "支出 " + formatCents(totals.first) +
                    " · 收入 " + formatCents(totals.second),
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
    }
}

// 第 106 批：RecordRowCard 抽到 ui/components，明细页与账户详情共用单一出口。

/**
 * 第 76 批：筛选条件 chips 的单一派生出口。
 * 覆盖全部 activeCount() 条件 + 来自统计的只读周期名，MUST NOT 回到互斥 when。
 */
private data class FilterChipInfo(val field: FilterField, val label: String)

private fun buildFilterChips(
    filter: RecordFilter,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>
): List<FilterChipInfo> {
    val out = mutableListOf<FilterChipInfo>()
    filter.type?.let {
        out += FilterChipInfo(
            FilterField.TYPE,
            "类型：" + when (it) {
                "EXPENSE" -> "支出"
                "INCOME" -> "收入"
                "TRANSFER" -> "转账"
                else -> it
            }
        )
    }
    if (filter.rootCategoryId != null || filter.categoryId != null) {
        val name = filter.categoryDisplayName ?: run {
            val cid = filter.categoryId ?: filter.rootCategoryId
            val c = cid?.let { id -> categories.firstOrNull { it.id == id } }
            if (c == null) "分类" else {
                val parent = c.parentId?.let { pid ->
                    categories.firstOrNull { it.id == pid }?.name
                }
                CategoryDisplay.resolve(parent, c.name)
            }
        }
        out += FilterChipInfo(FilterField.CATEGORY, "分类：$name")
    }
    filter.accountId?.let { id ->
        val name = filter.accountDisplayName
            ?: accounts.firstOrNull { it.id == id }?.let { accountBaseLabel(it) }
            ?: "账户"
        out += FilterChipInfo(FilterField.ACCOUNT, "账户：$name")
    }
    if (filter.minAmountCents != null || filter.maxAmountCents != null) {
        val lo = filter.minAmountCents?.let { Cents(it).toYuanString() } ?: "不限"
        val hi = filter.maxAmountCents?.let { Cents(it).toYuanString() } ?: "不限"
        out += FilterChipInfo(FilterField.AMOUNT, "金额：$lo ~ $hi 元")
    }
    filter.currencyCode?.let { out += FilterChipInfo(FilterField.CURRENCY, "币种：$it") }
    filter.noteQuery?.let { out += FilterChipInfo(FilterField.NOTE, "备注含：$it") }
    filter.descriptionQuery?.let {
        out += FilterChipInfo(FilterField.DESCRIPTION, "描述含：$it")
    }
    filter.counterpartyQuery?.let {
        out += FilterChipInfo(
            FilterField.COUNTERPARTY,
            "对方含：" + (filter.counterpartyDisplayName ?: it)
        )
    }
    filter.tagName?.let { out += FilterChipInfo(FilterField.TAG, "标签：#$it") }
    if (filter.fromDate != null || filter.toDate != null) {
        val lo = filter.fromDate?.let { MonthRange.dateLabel(it) } ?: "不限"
        val hi = filter.toDate?.let { MonthRange.dateLabel(it) } ?: "不限"
        out += FilterChipInfo(FilterField.RANGE, "时间：$lo ~ $hi")
    }
    filter.periodDisplayName?.let {
        out += FilterChipInfo(FilterField.PERIOD, "时间：$it（来自统计）")
    }
    return out
}

/**
 * 自定义小圆角 chip：点文字区打开筛选面板，内层 ✕ 的 clickable 消费事件，
 * 只清自己。M3 FilterChip 的 trailingIcon 会冒泡到整枚 onClick，故不用。
 */
@Composable
private fun FilterConditionChip(
    label: String,
    onOpen: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.heightIn(min = 30.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(onClick = onOpen)
                .padding(start = 10.dp, end = 2.dp, top = 3.dp, bottom = 3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
            Box(
                modifier = Modifier.size(24.dp).clickable(onClick = onClear),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "清除该筛选条件",
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                )
            }
        }
    }
}
