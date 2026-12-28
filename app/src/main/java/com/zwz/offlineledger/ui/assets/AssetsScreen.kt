package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.RepaymentMode
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.backup.csv.BocInvestmentHints
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.AccountTemplates
import com.zwz.offlineledger.data.model.AccountType
import com.zwz.offlineledger.data.model.displayName
import com.zwz.offlineledger.engine.Reconciliation
import com.zwz.offlineledger.ui.components.CategoryHeaderBlue
import com.zwz.offlineledger.ui.components.CategoryIcon
import com.zwz.offlineledger.ui.components.ListDivider
import com.zwz.offlineledger.ui.record.BottomPickerSheet
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.components.AmountMask
import com.zwz.offlineledger.ui.components.rememberKeyedReorder
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** 模板清单数量随 Q5A 扩容自动跟随，MUST NOT 再硬编码 12。 */
private val AccountTemplatesCount: Int get() = AccountTemplates.ALL.size

/**
 * 第 59 批：资产账户页借鉴一羽记账的布局与密度。
 *
 * 借的是：蓝底顶部身份区、分组小竖条、图标 + 名称 + 金额右对齐的紧凑行、
 * 信用负债「无欠款 / 可用」副文案、底部拇指区主操作、聚焦的模板选择 sheet。
 * 不借的是：跨币种单一净资产总数、分组白卡 / 阴影、在线 IconFont 图标、
 * 备注 / 隐藏 / 默认使用等业务字段（见 design.md 七条基线兼容表）。
 *
 * 第 60 批拆两套排序（`sortOrder` / `quickOrder`）、模板正规化、`version = 6`；
 * 第 61 批补卡种编辑与记一笔卡号显示。头部注释随批同步，
 * MUST NOT 继续写「数据侧零改动 / version = 5 / 可覆盖安装」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetsScreen(
    refreshTick: Int = 0,
    onOpenQuickSort: () -> Unit = {},
    /** 第 105 批 3A：短按整张账户卡直接进独立详情页，不再点右侧 ⋮。 */
    onOpenDetail: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val vm: AssetsViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            AssetsViewModel(ep.accountDao(), ep.ledgerRepository(), LedgerPrefs(context))
        }
    )
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()

    /** 第 25 批：资产页专用刷新标志，与明细页 / 首屏加载三分离，避免双转圈。 */
    var isRefreshing by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    var showAdd by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    // 第 105 批 3A：对账 / 编辑 / 删除 / 归档 / 详情 / 上移下移全部收敛到
    // 独立「账户详情」页右上角的 ⋮；资产页不再持有这些弹窗状态。

    // 第 20 批：资产页 LazyColumn + reorderable 3.1.0，本批原样保留。
    val listState = rememberLazyListState()
    val visible = state.accounts.filter { state.showArchived || !it.isArchived }
    val activeIds = visible.filter { !it.isArchived }.map { it.id }
    val accountOrder = rememberKeyedReorder(
        ids = activeIds,
        prefix = "acc",
        onCommit = { ids -> vm.commitAccountOrderAll(ids) }
    )
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        accountOrder.move(from.key, to.key)
    }

    LaunchedEffect(refreshTick) { vm.reload() }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                vm.reload()
                scope.launch {
                    delay(420)
                    isRefreshing = false
                    snackbarHostState.showSnackbar("已刷新资产 · 账户与余额已重算")
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                item(key = "assets-header") {
                    AssetHeader(
                        state = state,
                        onToggleArchived = { vm.toggleShowArchived() },
                        onOpenQuickSort = onOpenQuickSort,
                        onAddAccount = { addError = null; showAdd = true }
                    )
                }
                AccountType.entries.forEach { type ->
                    val group = visible.filter { it.type == type }
                    item(key = "section-" + type.name) {
                        Column {
                            AssetSectionHeader(type.displayName(), group.size)
                            if (group.isEmpty()) {
                                EmptyHint("还没有" + type.displayName() + "账户")
                            }
                        }
                    }
                    items(
                        accountOrder.ids.mapNotNull { id ->
                            group.firstOrNull { it.id == id && !it.isArchived }
                        },
                        key = { accountOrder.keyOf(it.id) }
                    ) { account ->
                        ReorderableItem(reorderState, key = accountOrder.keyOf(account.id)) { _ ->
                            // 第 59 批：拖柄挂整格，MUST NOT 再画三道横线「≡」小手柄。
                            val dragHandle = with(this) {
                                Modifier.longPressDraggableHandle(
                                    onDragStopped = { accountOrder.commit() }
                                )
                            }
                            AccountCard(
                                account = account,
                                dragModifier = dragHandle,
                                unbilledCents = state.unbilledByAccount[account.id] ?: 0L,
                                installmentSummary = state.installmentSummaryByAccount[account.id],
                                onClick = { onOpenDetail(account.id) }
                            )
                        }
                    }
                    // 已归档账户不参与拖拽，仍按列表展示。
                    group.filter { it.isArchived }.forEach { account ->
                        item(key = "archived-account-" + account.id) {
                            AccountCard(
                                account = account,
                                unbilledCents = state.unbilledByAccount[account.id] ?: 0L,
                                installmentSummary = state.installmentSummaryByAccount[account.id],
                                onClick = { onOpenDetail(account.id) }
                            )
                        }
                    }
                }
                item(key = "assets-footer") {
                    Text(
                        text = "总负债仅作展示；各币种小计 = SUM(计入统计账户余额)。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        // 第 200 批：右下 FAB 会挡住账户列表末行，且新建账户属低频操作；
        // 入口收进右上角 ⋮ 首项，页面只剩底栏中央「记一笔」一枚 FAB。
    }

    if (showAdd) {
        AddAccountDialog(
            onDismiss = { showAdd = false },
            onConfirm = { name, type, initial, limit, last4, cardKind, billing, initialBalanceDate, investmentKind ->
                scope.launch {
                    val err = vm.addAccount(
                        name, type, initial, limit, last4, cardKind, billing, initialBalanceDate,
                        investmentKind
                    )
                    if (err == null) { showAdd = false; addError = null } else addError = err
                }
            },
            errorText = addError
        )
    }

}

/**
 * 第 110 批（1A / 2A）：资产页顶部信息层级重排。
 *
 * 旧身份区把标题、含已归档、+ 新增、逐币种小计、排序入口全挤在一张卡里，
 * 净资产用 titleMedium，和操作按钮同一视觉层级，扫一眼抓不住主数字。
 *
 * 参考一羽记账的**信息层级**：左侧大号净资产，右侧上下两行总资产 / 总负债，
 * 下面才是一行账户总结。不借它的整块高饱和蓝底（主 spec 第 1958 行明确
 * 禁止），也不借它的跨币种单一总数（基线「按币种分组且移除单一净资产总数」）：
 * `state.groups` 仍逐币种渲染，每组自成一副左/右结构，MUST NOT 合并。
 *
 * 低频操作（新增账户 / 含已归档 / 记一笔优先排序 / 隐藏金额）全部收进右上角 ⋮；
 * 第 200 批撤掉右下 FAB（挡列表末行），新增账户改菜单首项，能力零损失。
 * 大号与辅助金额一律走 formatCents，隐藏金额开关同步遮蔽全部数字。
 */
@Composable
private fun AssetHeader(
    state: AssetsUiState,
    onToggleArchived: () -> Unit,
    onOpenQuickSort: () -> Unit,
    onAddAccount: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { LedgerPrefs(context) }
    var menuExpanded by remember { mutableStateOf(false) }
    // 直接读 AmountMask.hidden（mutableStateOf）：设置页改开关后这里自动跟随，
    // 不再维护第二份会漂的本地布尔。
    val amountsHidden = AmountMask.hidden

    val activeCount = state.accounts.count { !it.isArchived }
    val archivedCount = state.accounts.count { it.isArchived }
    val unbilledTotal = state.unbilledByAccount.values.sum()
    val planCount = state.installmentSummaryByAccount.values.sumOf { it.planCount }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // ── 身份行：只留标题 + 账户数 + 一个 ⋮ ──
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("资产账户", style = MaterialTheme.typography.titleLarge, color = LedgerColors.OnSurface)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "（" + activeCount + "）",
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.OnSurface.copy(alpha = 0.72f)
            )
            Spacer(Modifier.weight(1f))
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
                    // 第 200 批：新增账户是低频操作，从右下 FAB 收进 ⋮ 首项。
                    DropdownMenuItem(
                        text = { Text("新增账户") },
                        onClick = { menuExpanded = false; onAddAccount() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (state.showArchived) "隐藏已归档" else "含已归档") },
                        onClick = { menuExpanded = false; onToggleArchived() }
                    )
                    DropdownMenuItem(
                        text = { Text("记一笔优先排序 ›") },
                        onClick = { menuExpanded = false; onOpenQuickSort() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (amountsHidden) "显示金额" else "隐藏金额") },
                        onClick = {
                            menuExpanded = false
                            val v = !amountsHidden
                            prefs.hideAmounts = v
                            AmountMask.hidden = v
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (state.groups.isEmpty()) {
            Text(
                text = "还没有账户",
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.OnSurface.copy(alpha = 0.72f)
            )
        } else {
            // 逐币种一组，每组都是「左净资产 / 右总资产·总负债」，MUST NOT 合并。
            state.groups.forEach { g ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = g.currencyCode + " · 净资产",
                            style = MaterialTheme.typography.labelMedium,
                            color = LedgerColors.OnSurface.copy(alpha = 0.72f)
                        )
                        Text(
                            text = formatCents(g.netCents),
                            style = MaterialTheme.typography.headlineMedium,
                            color = LedgerColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "总资产  " + formatCents(g.assetsCents),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LedgerColors.OnSurface.copy(alpha = 0.82f)
                        )
                        Spacer(Modifier.height(4.dp))
                        // liabilitiesCents 是正绝对值，负号纯展示、不参与运算。
                        Text(
                            text = "总负债  -" + formatCents(g.liabilitiesCents),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LedgerColors.ExpenseRed
                        )
                    }
                }
            }
        }

        // ── 总结行：金额区下面，零值不啰嗦；全用现成字段，零新增 DAO ──
        Spacer(Modifier.height(8.dp))
        ListDivider()
        Spacer(Modifier.height(6.dp))
        val summary = buildString {
            append(activeCount).append(" 个账户")
            if (archivedCount > 0) append(" · ").append(archivedCount).append(" 个已归档")
            if (unbilledTotal > 0L) {
                append(" · 未到期分期 ")
                append(formatCents(unbilledTotal))
                append("（").append(planCount).append(" 笔）")
            }
        }
        Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
    }
}

/** 分组头：蓝色小竖条 + 分组名 + 账户数；不显示跨币种聚合金额。 */
@Composable
private fun AssetSectionHeader(text: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(CategoryHeaderBlue, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.width(6.dp))
        Text(
            text = count.toString() + " 个账户",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = LedgerColors.Neutral,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

/**
 * 第 59 批：紧凑账户行。
 * - 仍是纯行 + `ListDivider()`，MUST NOT 用 Card / 阴影（基线）。
 * - 第 105 批 3A：卡片右侧 ⋮ 与 7 项菜单整体撤掉，操作收进独立详情页右上角 ⋮。
 * - 整卡短按进详情页；长按仍由 dragModifier 拖动排序，上移 / 下移菜单项已砍。
 * - 图标复用 `CategoryIcon`（中性圆 + 首字），零新增资源、零在线下载。
 * - 拖柄挂整格，MUST NOT 再显示「≡」。
 */
@Composable
private fun AccountCard(
    account: AccountEntity,
    /** 第 105 批 3A：整卡短按进独立详情页；长按仍由 dragModifier 拖动排序。 */
    onClick: () -> Unit,
    dragModifier: Modifier? = null,
    /** 第 103 批：该账户未到期分期金额；0 表示不显示第二行。 */
    unbilledCents: Long = 0L,
    /** 第 104 批：剩余期数 / 总期数 / 笔数，写进对账行，多笔不逐条铺在卡片上。 */
    installmentSummary: InstallmentAccountSummary? = null
) {
    // 第 60 批 Q3A：cardLast4 是单一真相源；旧库 name 已含 " (1122)" 时
    // 不再追加，MUST NOT 出现「中行储蓄卡(1122)(1122)」。
    // 第 61 批：与记一笔 / 独立排序页共用同一组合点，旧库后缀去重逻辑只留一份。
    val shownName = accountBaseLabel(account) +
        " · " + account.currencyCode +
        if (account.isArchived) "（已归档）" else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(dragModifier ?: Modifier)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccountIconBox(
                name = account.name,
                cardKind = account.cardKind,
                iconKey = AccountIconCatalog.iconKeyFor(account.name),
                iconRef = account.iconRef,
                size = 36
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shownName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val credit = Reconciliation.availableCredit(
                    account.creditLimitCents, account.balanceCents
                )
                val extra = buildList {
                    if (account.type == AccountType.LIABILITY) {
                        if (account.balanceCents == 0L) add("无欠款")
                        credit?.let { add("可用 " + formatCents(it)) }
                    } else if (account.type != AccountType.ASSET) {
                        add(account.type.displayName())
                    }
                    if (!account.includeInTotal) add("不计入净资产")
                }.joinToString(" · ")
                if (extra.isNotBlank()) {
                    Text(
                        text = extra,
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // 第 103 批：主行是全额欠款（进净资产），第二行是银行账单口径的只读对账金额。
                // formatCents 是隐藏金额唯一出口，两行 MUST 同步遮蔽。
                if (unbilledCents > 0L) {
                    val s = installmentSummary
                    // 第 104 批：3 期首期出账后扣的是剩余 2 期，写清楚，别像「凭空消失」。
                    val tail = if (s == null) "不含未到期分期"
                    else "已扣未到期 " + s.remainingPeriods + " 期（共 " + s.totalPeriods +
                        " 期" + (if (s.planCount > 1) " / " + s.planCount + " 笔" else "") + "）"
                    Text(
                        text = "本期对账 " + formatCents(account.balanceCents + unbilledCents) +
                            " 元 · " + tail,
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = formatCents(account.balanceCents),
                style = MaterialTheme.typography.titleSmall,
                color = if (account.balanceCents < 0) LedgerColors.ExpenseRed
                else LedgerColors.IncomeGreen
            )
        }
        ListDivider(Modifier.padding(horizontal = 16.dp))
    }
}

/** 第 59 批：新建账户页分组标题（蓝色小竖条 + 文本）。 */
@Composable
private fun AssetFormSectionTitle(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(CategoryHeaderBlue, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * 第 115 批：新建页与编辑页的三个共用字段组件。
 *
 * 第 109 批只统一了「壳」（近全屏 Dialog / 分组标题 / 两处保存），
 * 内部字段仍是两份手写代码，于是出现：
 *   - 账户类型 / 卡种：新建页 chip 无 weight → 右侧空白一大片；
 *     编辑页 weight 撑满 → 框被拉得又大又空，且都是 2 行。
 *   - 余额与额度：新建页两个 OutlinedTextField 裸铺、无卡片无间距 → 挤在一起；
 *     编辑页包在 CardSurface + spacedBy(8.dp) 里 → 不挤。
 * 本批把这三处抽成同一份组件，两页 MUST 调用同一处，杜绝再次漂移。
 *
 * 账户类型改一行 4 个：360dp 下每个约 72dp，全称「充值 / 储值卡」必截断，
 * 故表单内用 2 字短名；资产页分组头、记一笔账户选择器仍用 displayName() 全称。
 */
private fun AccountType.formLabel(): String = when (this) {
    AccountType.ASSET -> "资产"
    AccountType.LIABILITY -> "信用"
    AccountType.PREPAID -> "储值"
    AccountType.INVESTMENT -> "理财"
}

@Composable
private fun AccountTypeChips(
    selected: AccountType,
    onSelect: (AccountType) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AccountType.entries.forEach { t ->
            FilterChip(
                selected = selected == t,
                onClick = { onSelect(t) },
                label = { Text(t.formLabel(), maxLines = 1) },
                modifier = Modifier.weight(1f)
            )
        }
    }
    Text(
        "资产账户 / 信用负债 / 充值·储值卡 / 投资理财（投资账户余额＝当前投入本金）",
        style = MaterialTheme.typography.labelSmall,
        color = LedgerColors.Neutral,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun CardKindChips(
    selected: String?,
    onSelect: (String?) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(null to "不设", "DEBIT" to "储蓄卡", "CREDIT" to "信用卡")
            .forEach { (k, label) ->
                FilterChip(
                    selected = selected == k,
                    onClick = { onSelect(k) },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.weight(1f)
                )
            }
    }
}

/** 期初余额 + 信用额度。调用方 MUST 用 CardSurface + spacedBy(8.dp) 包住，
 *  否则两个输入框又会贴在一起（第 115 批新建页的缺陷）。 */
@Composable
private fun AccountBalanceFields(
    initial: String,
    onInitialChange: (String) -> Unit,
    limit: String,
    onLimitChange: (String) -> Unit,
    showLimit: Boolean
) {
    OutlinedTextField(
        value = initial,
        onValueChange = onInitialChange,
        placeholder = {
            Text("期初余额（元，默认 0）", style = MaterialTheme.typography.bodyMedium)
        },
        textStyle = MaterialTheme.typography.bodyMedium,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
    )
    if (showLimit) {
        OutlinedTextField(
            value = limit,
            onValueChange = onLimitChange,
            placeholder = {
                Text("信用额度（元，可空）", style = MaterialTheme.typography.bodyMedium)
            },
            textStyle = MaterialTheme.typography.bodyMedium,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
        )
    }
}

/**
 * 第 113 批：信用账户「账单信息」组，新建页与编辑页共用同一份。
 *
 * 第 114 批修订：出账日 / 还款日从两个**带默认值的文本输入框**改成
 * 「常驻标签 + 当前值 + ›」行 + `BottomPickerSheet` 离散选择器。
 * 三个真机缺陷同源：
 *   ① `value` 恒为数字，placeholder（也就是唯一的标题）永远不显示 → 两个光秃秃大框；
 *   ② 空串 `toIntOrNull()` 为 null 就不更新 state → 默认 8 删不掉；
 *   ③ 删不掉 8 再按 9 会拼成 "89" 被 `coerceIn` 钳到 30 → 输不了 9。
 * 而且账单日是「每月第几日」的**重复规则**，不是某年某月某日的一次性日期，
 * 日历式日期选择器带年月反而误导；离散选 1~28 / 1~30 才是正解。
 *
 * 还款日两种模式：固定日期（每月 1~28 日，早于出账日自动顺延次月）
 * / 账单日后 N 天（1~30）。**数字比出账日小是合法的**，不会被拒绝。
 * 仅展示，不做后台提醒：App 无 INTERNET / 后台 / 通知权限。
 */
@Composable
private fun BillingCycleSection(
    config: BillingCycleConfig,
    onChange: (BillingCycleConfig) -> Unit
) {
    var showBillingDay by remember { mutableStateOf(false) }
    var showRepayment by remember { mutableStateOf(false) }
    var showCutoff by remember { mutableStateOf(false) }
    val currentYm = remember {
        LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate / 100
    }
    val preview = if (config.enabled && config.isValid()) {
        BillingCycle.periodFor(config, currentYm)
    } else null

    AssetFormSectionTitle("账单信息（信用账户）")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "按账单周期查看",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            androidx.compose.material3.Switch(
                checked = config.enabled,
                onCheckedChange = { onChange(config.copy(enabled = it)) }
            )
        }
        Text(
            "按银行账单周期统计，方便和月度账单逐期对账；只影响本只读视图，" +
                "全局统计与预算仍按自然月。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        if (config.enabled) {
            BillingValueRow(
                label = "出账日",
                value = "每月 ${config.billingDay} 日",
                hint = "每月几号出账单（1~28，短月份按月末）",
                onClick = { showBillingDay = true }
            )
            ListDivider()
            BillingValueRow(
                label = "还款日",
                value = if (config.repaymentMode == RepaymentMode.FIXED_DAY)
                    "每月 ${config.repaymentValue} 日"
                else "账单日后 ${config.repaymentValue} 天",
                hint = if (config.repaymentMode == RepaymentMode.FIXED_DAY)
                    "固定日期；早于出账日自动顺延次月"
                else "出账日之后第 N 天（1~30），自动跨月",
                onClick = { showRepayment = true }
            )
            ListDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "出账日算在本期",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                androidx.compose.material3.Switch(
                    checked = config.billingDayIncluded,
                    onCheckedChange = { onChange(config.copy(billingDayIncluded = it)) }
                )
            }
            // 第 116 批：账单日日切时刻。整天下期时日切无意义，故只在
            // billingDayIncluded=true 时显示；默认「不启用」零回归。
            if (config.billingDayIncluded) {
                ListDivider()
                BillingValueRow(
                    label = "账单日日切时刻",
                    value = config.cutoffHour?.let {
                        "每月出账日 %02d:00 后计入下期".format(it)
                    } ?: "不启用（整天口径）",
                    hint = "银行未公布具体几点日切；用一笔账单日晚间交易实测它落在哪期，" +
                        "再回填小时（0~23）。显示区间不变，只调整临界笔归属。",
                    onClick = { showCutoff = true }
                )
            }
            preview?.let {
                Text(
                    "本期 " + it.rangeLabel +
                        (it.dueLabel?.let { d -> " · 还款日 " + d } ?: "") +
                        "。示例：出账日每月 5 日 →「01/06–02/05」为一个账单周期。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                "还款日仅展示，不做后台提醒。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            Text(
                "若银行中途调整过账单日 / 还款日：到账户详情 ⋮ → 账单规则变更里" +
                    "按生效账单月添加历史规则，历史账单才会按当时的规则逐期对账。" +
                    "改这里只是修正当前规则，不会自动封存为一次银行调整。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    // 两个 sheet 与全屏表单并列（独立 Dialog，返回键先关 sheet）。
    // 选中即时写 state，点上部空白关闭 MUST NOT 回滚。
    if (showBillingDay) {
        BottomPickerSheet(title = "选择出账日 · 每月几号", onDismiss = { showBillingDay = false }) {
            Text(
                "短月份按该月最后一天出账，故限定 1~28。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
            (1..28).toList().chunked(7).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { d ->
                        FilterChip(
                            selected = config.billingDay == d,
                            onClick = {
                                onChange(config.copy(billingDay = d))
                                showBillingDay = false
                            },
                            label = { Text("$d") },
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        )
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    // 第 116 批：日切小时离散选择器。不猜银行具体几点，默认「不启用」。
    if (showCutoff) {
        BottomPickerSheet(title = "账单日日切时刻", onDismiss = { showCutoff = false }) {
            Text(
                "部分银行在账单日晚间日切，之后的交易计入下一期。银行未公布具体几点，" +
                    "请用一笔实测：先看银行把它放进哪期，再在这里选对应小时。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = config.cutoffHour == null,
                    onClick = {
                        onChange(config.copy(cutoffHour = null))
                        showCutoff = false
                    },
                    label = { Text("不启用（整天口径）") },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
            }
            (0..23).toList().chunked(6).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { h ->
                        FilterChip(
                            selected = config.cutoffHour == h,
                            onClick = {
                                onChange(config.copy(cutoffHour = h))
                                showCutoff = false
                            },
                            label = { Text("%02d:00".format(h)) },
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        )
                    }
                    repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(
                "选 h:00 后：出账日 h:00 之前算本期、h:00 起算下期；" +
                    "半开时间区间按 timestamp 精筛，24 期加总不变。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }

    if (showRepayment) {
        BottomPickerSheet(title = "选择还款日", onDismiss = { showRepayment = false }) {
            Row(modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = config.repaymentMode == RepaymentMode.FIXED_DAY,
                    onClick = {
                        onChange(config.copy(
                            repaymentMode = RepaymentMode.FIXED_DAY,
                            repaymentValue = config.repaymentValue.coerceIn(1, 28)
                        ))
                    },
                    label = { Text("固定日期") },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                FilterChip(
                    selected = config.repaymentMode == RepaymentMode.AFTER_BILLING,
                    onClick = {
                        onChange(config.copy(repaymentMode = RepaymentMode.AFTER_BILLING))
                    },
                    label = { Text("账单日后 N 天") },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
            }
            Text(
                if (config.repaymentMode == RepaymentMode.FIXED_DAY)
                    "每月几号还款（1~28）。数字比出账日小是正常的：" +
                        "例如出账 20 日、还款 9 日，会自动顺延到次月 9 日，不会被拒绝。"
                else "出账日之后第 N 天还款（1~30），自动跨月。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            val max = if (config.repaymentMode == RepaymentMode.FIXED_DAY) 28 else 30
            (1..max).toList().chunked(7).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { d ->
                        FilterChip(
                            selected = config.repaymentValue == d,
                            onClick = {
                                onChange(config.copy(repaymentValue = d))
                                showRepayment = false
                            },
                            label = { Text("$d") },
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        )
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 常驻标签 + 当前值 + ›，替代原来两个没有标题的大输入框。 */
@Composable
private fun BillingValueRow(
    label: String,
    value: String,
    hint: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = LedgerColors.Neutral
            )
        }
        Text(
            hint,
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
    }
}

/**
 * 第 59 批：新建账户从 AlertDialog 小弹窗改近全屏 Dialog。
 * 字段与顺序不变（名称 / 卡号后四位 / 类型 / 期初余额 / 信用额度），
 * `onConfirm` 签名与 `AssetsViewModel.addAccount` 零改动。
 * 不新增备注 / 隐藏 / 默认使用 / 图标字段，不升表、不加路由。
 */
@Composable
private fun AddAccountDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, AccountType, String, String, String, String?, BillingCycleConfig?, Int?, String?) -> Unit,
    errorText: String?
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.ASSET) }
    var initial by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("") }
    var last4 by remember { mutableStateOf("") }
    var cardKind by remember { mutableStateOf<String?>(null) }
    var showTemplateSheet by remember { mutableStateOf(false) }
    // 第 113 批：新建信用账户（含花呗 / 抖音月付等网络信用）也能直接配账单周期。
    var billing by remember { mutableStateOf(BillingCycleConfig()) }
    // 第 169 批：期初余额起算日，可空。
    var initialBalanceDate by remember { mutableStateOf<Int?>(null) }
    /** 第 201 批：新建投资账户时直接选品种。 */
    var investmentKind by remember { mutableStateOf<String?>(null) }

    val save = {
        onConfirm(
            name, type, initial, limit, last4, cardKind,
            billing.takeIf { type == AccountType.LIABILITY && it.enabled && it.isValid() },
            initialBalanceDate,
            investmentKind.takeIf { type == AccountType.INVESTMENT }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = LedgerColors.Background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LedgerColors.CardSurface)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Filled.KeyboardArrowLeft,
                                contentDescription = "返回",
                                tint = LedgerColors.OnSurface
                            )
                        }
                        Text(
                            text = "添加资产账户",
                            style = MaterialTheme.typography.titleLarge,
                            color = LedgerColors.OnSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = save) { Text("保存", color = LedgerColors.OnSurface) }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        AssetFormSectionTitle("账户信息")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIcon(
                                name = name.ifBlank { "账" },
                                colorHex = null,
                                size = 44
                            )
                            Spacer(Modifier.width(12.dp))
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = {
                                    Text("账户名称", style = MaterialTheme.typography.bodyMedium)
                                },
                                textStyle = MaterialTheme.typography.bodyMedium,
                                singleLine = true,
                                modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                            )
                        }
                        Text(
                            text = "点下方「从模板选择」可快速填入名称与类型",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        OutlinedTextField(
                            value = last4,
                            onValueChange = { last4 = it.filter { ch -> ch.isDigit() }.take(4) },
                            placeholder = {
                                Text("卡号后四位（可选）", style = MaterialTheme.typography.bodyMedium)
                            },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                        )
                        // 第 194 批：新建页没有识别栏，MUST 指明建完去哪里补，
                        // 否则使用者只填「卡号后四位」就以为配置完了。
                        if (type == AccountType.INVESTMENT) {
                            Text(
                                text = "建好后请到 资产页 → 该账户 → ⋮ 编辑账户，补填" +
                                    "「中行流水对方卡号尾 4（识别用）」；只填上面这栏不会被自动识别。",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }

                        AssetFormSectionTitle("账户类型")
                        AccountTypeChips(type) { type = it }

                        // 第 61 批：自定义名称 / 导入来的账户也能设卡种。
                        // 第 203 批：与编辑页共用 AccountFormSpec，投资理财 / 储值卡不再出现卡种。
                        if (com.zwz.offlineledger.core.account.AccountFormSpec
                                .of(type, investmentKind).showCardKind) {
                            AssetFormSectionTitle("卡种（可选）")
                            CardKindChips(cardKind) { cardKind = it }
                        }

                        AssetFormSectionTitle("余额")
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccountBalanceFields(
                                initial, { initial = it },
                                limit, { limit = it },
                                type == AccountType.LIABILITY
                            )
                            InitialBalanceDateField(initialBalanceDate) { initialBalanceDate = it }
                        }

                        if (type == AccountType.LIABILITY) {
                            BillingCycleSection(billing) { billing = it }
                        }
                        AssetFormSectionTitle("快捷模板")
                        Button(
                            onClick = { showTemplateSheet = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("从模板选择（" + AccountTemplatesCount + " 个）")
                        }

                        errorText?.let {
                            Text(
                                text = it,
                                color = LedgerColors.ExpenseRed,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    // 底部拇指区主操作：不随表单滚动，键盘弹起仍在可见区。
                    Button(
                        onClick = save,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .heightIn(min = 52.dp)
                    ) {
                        Text("保存")
                    }
                }

                if (showTemplateSheet) {
                    AccountTemplateSheet(
                        onDismiss = { showTemplateSheet = false },
                        onPick = { t ->
                            name = t.name
                            type = t.type
                            cardKind = t.cardKind
                            showTemplateSheet = false
                        }
                    )
                }
            }
        }
    }
}

/**
 * 第 109 批（1A / 2A / 3A）：编辑账户从 AlertDialog 小弹窗改成与「添加资产账户」
 * 同构的近全屏分组表单。
 *
 * 旧实现把 13 个控件全塞进一个**没有滚动**的 Column（名称 / 卡号 / 类型 chip /
 * 卡种 chip / 期初 / 信用额度 / 币种 DropdownMenu / Switch / Divider / 图标预览 +
 * 三个按钮 / 180dp 预置网格 / 两行说明），键盘弹起与网格展开会把下半段挤没，
 * 且和同文件第 59 批的新建页是两套壳。
 *
 * 本批：复用 AssetFormSectionTitle（蓝色竖条）+ LedgerColors.CardSurface 圆角卡，
 * 五组（账户信息 / 账户类型 / 卡种 / 余额与币种 / 账户图标），全页 verticalScroll，
 * 底部固定 52dp 保存（与新建页逐字一致），TopBar 也留一处保存。
 * 币种改 BottomPickerSheet（点上部空白可关）、预置图标网格默认收起、
 * 数字键盘、chip 按 weight 均分。
 *
 * 第 111 批：onConfirm 扩为 10 参数，末尾带「待删本机图标引用」。
 * 换图标 / 点自动 / 点移除都只收集，**点保存且落库成功才删文件**：
 * 取消或保存失败 MUST NOT 留下「文件没了但 iconRef 还指向 custom」的悬空引用。
 * AssetsViewModel.editAccount 零改动；零改表（version 仍 9）。
 */
@Composable
fun EditAccountDialog(
    account: AccountEntity,
    onDismiss: () -> Unit,
    onConfirm: (String, AccountType, String, String, String, Boolean, String, String?, String?, List<String>, BillingCycleConfig?, Int?, String?, String?, String?) -> Unit,
    errorText: String?
) {
    // 第 60 批 Q3A：旧库 name 可能已含 " (1122)"，初始化时剥掉，
    // 否则编辑一次会把历史后缀写回 name，与展示层组合成双后缀。
    var name by remember {
        mutableStateOf(stripLegacyCardSuffix(account.name, account.cardLast4))
    }
    // 第 61 批 Q3：编辑页补「卡种」状态，MUST 由 state 传给 onConfirm 落库。
    var cardKind by remember { mutableStateOf(account.cardKind) }
    var last4 by remember { mutableStateOf(account.cardLast4 ?: "") }
    var type by remember { mutableStateOf(account.type) }
    var initial by remember { mutableStateOf(Cents(account.initialBalanceCents).toYuanString()) }
    var limit by remember { mutableStateOf(
        account.creditLimitCents?.let { Cents(it).toYuanString() } ?: ""
    ) }
    var currency by remember { mutableStateOf(account.currencyCode) }
    var include by remember { mutableStateOf(account.includeInTotal) }
    // 第 82 批：账户图标关联（预制 / 本机导入 / 自动），随「保存」一次落库。
    var iconRef by remember { mutableStateOf(account.iconRef) }
    // 第 169 批：期初余额起算日回填，可清空。
    var initialBalanceDate by remember { mutableStateOf(account.initialBalanceDate) }
    /** 第 186 批：中行流水对方卡号尾 4（识别用，多值逗号分隔），仅 INVESTMENT 账户可见可维护。
     *  第 189 批：文案通用化，券商结算卡 / 定期一本通共用同一列。 */
    var settlementTail4 by remember { mutableStateOf(account.settlementTail4 ?: "") }
    /** 第 189 批：投资行识别词（逗号分隔，OR 包含匹配），仅 INVESTMENT 账户可见。 */
    var investmentMatchWords by remember {
        mutableStateOf(account.investmentMatchWords ?: "")
    }
    /** 第 201 批：投资账户品种；第 203 批 null = 未指定（不显示任何专项区块）。 */
    var investmentKind by remember { mutableStateOf(account.investmentKind) }
    // 第 203 批：可见性唯一规格；品种专属选项不再平铺在表单里。
    val formSpec = com.zwz.offlineledger.core.account.AccountFormSpec.of(type, investmentKind)
    // 「专项设置」默认收起，展开后才出现输入框与说明小字。
    var showSpecial by remember { mutableStateOf(false) }
    var customKindText by remember { mutableStateOf("") }
    var showCustomKind by remember { mutableStateOf(false) }
    // 第 111 批 3A：待删的本机图标文件。只在保存成功时由调用方真正 delete。
    var pendingDeleteRefs by remember { mutableStateOf(emptyList<String>()) }
    // 第 113 批：账单周期配置回填；非信用账户保存时传 null（关闭）。
    var billing by remember {
        mutableStateOf(
            if (account.billingCycleEnabled && account.billingDay != null) BillingCycleConfig(
                billingDay = account.billingDay!!,
                repaymentMode = runCatching {
                    RepaymentMode.valueOf(account.repaymentMode ?: "AFTER_BILLING")
                }.getOrDefault(RepaymentMode.AFTER_BILLING),
                repaymentValue = account.repaymentValue ?: 8,
                billingDayIncluded = account.billingDayIncluded,
                enabled = true,
                cutoffHour = account.billingCutoffHour
            ) else BillingCycleConfig()
        )
    }
    fun collectOldCustom(ref: String?) {
        if (ref != null && ref.startsWith("custom:") && ref !in pendingDeleteRefs) {
            pendingDeleteRefs = pendingDeleteRefs + ref
        }
    }
    var showPreset by remember { mutableStateOf(false) }
    // 第 153 批：已导入的本机图标网格，与预置网格互斥。
    var showLocal by remember { mutableStateOf(false) }
    var localRefs by remember { mutableStateOf(emptyList<String>()) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        localRefs = withContext(Dispatchers.IO) { AccountCustomIcons.listRefs(context) }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        AccountCustomIcons.import(context, uri)
            .onSuccess {
                collectOldCustom(iconRef)
                iconRef = it
                // 第 153 批：新 ref 立刻进「本机」网格，不用重开对话框。
                localRefs = localRefs + it
                importError = null; showPreset = false; showLocal = false
            }
            .onFailure {
                val msg = it.message ?: "导入失败，请换透明底 PNG / WebP，或纯色背景图片"
                importError = msg
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
    }

    val save = {
        onConfirm(
            name, type, initial, limit, currency, include, last4,
            // 第 203 批：隐藏卡种时清空，避免切类型后隐形状态复活。
            cardKind.takeIf { formSpec.showCardKind },
            iconRef, pendingDeleteRefs,
            billing.takeIf { type == AccountType.LIABILITY && it.enabled && it.isValid() },
            initialBalanceDate,
            // 第 189 批：只保留「恰好 4 位数字」的分段，与 BocInvestmentHints.tails 同口径；
            // 填完整卡号会被静默忽略，这里显式规范化，避免识别不了又查不出原因。
            // 第 203 批：识别配置只在银行侧品种下有效，其余品种保存时不留残值。
            if (formSpec.showBankRecognition)
                BocInvestmentHints.tails(settlementTail4).joinToString(",").ifBlank { null }
            else null,
            if (formSpec.showBankRecognition) investmentMatchWords.trim().ifBlank { null } else null,
            investmentKind.takeIf { type == AccountType.INVESTMENT }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = LedgerColors.Background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // TopBar 与「添加资产账户」逐字一致（仅标题换「编辑账户」）。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LedgerColors.CardSurface)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Filled.KeyboardArrowLeft,
                            contentDescription = "返回",
                            tint = LedgerColors.OnSurface
                        )
                    }
                    Text(
                        text = "编辑账户",
                        style = MaterialTheme.typography.titleLarge,
                        color = LedgerColors.OnSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = save) { Text("保存", color = LedgerColors.OnSurface) }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // ── 组 1：账户信息 ──
                    AssetFormSectionTitle("账户信息")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccountIconBox(
                                name = name,
                                cardKind = cardKind,
                                iconKey = AccountIconCatalog.iconKeyFor(name),
                                iconRef = iconRef,
                                size = 44
                            )
                            Spacer(Modifier.width(12.dp))
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = {
                                    Text("账户名称", style = MaterialTheme.typography.bodyMedium)
                                },
                                textStyle = MaterialTheme.typography.bodyMedium,
                                singleLine = true,
                                modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                            )
                        }
                        OutlinedTextField(
                            value = last4,
                            onValueChange = { last4 = it.filter { ch -> ch.isDigit() }.take(4) },
                            placeholder = {
                                Text("卡号后四位（可选）", style = MaterialTheme.typography.bodyMedium)
                            },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                        )
                    }

                    // ── 组 2：账户类型（与新建页共用组件，一行 4 个均分）──
                    AssetFormSectionTitle("账户类型")
                    AccountTypeChips(type) { type = it }

                    // 第 201 批：投资账户品种；第 202 批：只在这一处。
                    // 第 203 批：改走注册表驱动，品种增加不改本表单；
                    // null = 未指定 → 不显示任何专项区块（不再是「按证券兜底」）。
                    if (formSpec.showInvestmentKind) {
                        AssetFormSectionTitle("投资账户品种")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.zwz.offlineledger.core.account.InvestmentKindRegistry
                                    .options(investmentKind).chunked(3).forEach { group ->
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            group.forEach { (v, label) ->
                                                androidx.compose.material3.FilterChip(
                                                    selected = investmentKind == v,
                                                    onClick = { investmentKind = v },
                                                    label = { Text(label, maxLines = 1) },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                            }
                            TextButton(onClick = { showCustomKind = !showCustomKind }) {
                                Text("+ 自定义品种")
                            }
                            if (showCustomKind) {
                                OutlinedTextField(
                                    value = customKindText,
                                    onValueChange = { customKindText = it.take(20) },
                                    placeholder = { Text("品种名称，如「国债逆回购」") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                TextButton(onClick = {
                                    if (customKindText.isNotBlank()) {
                                        investmentKind = com.zwz.offlineledger.core.account
                                            .InvestmentKindRegistry.encodeCustom(customKindText)
                                    }
                                    showCustomKind = false
                                }) { Text("确定") }
                            }
                            Text(
                                text = "证券显示打结点 / 股票分析；定期一本通显示定期关联组；" +
                                    "零钱通 / 余额宝等第三方现金管理与自定义品种不显示专项区块。" +
                                    "未指定按「不显示专项」处理，旧账户零回归。",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                    }

                    // ── 第 203 批：专项设置折叠区（默认收起，标题行给状态摘要）──
                    // 只对银行侧品种出现；第三方现金管理 / 自定义品种不再显示中行识别字段。
                    if (formSpec.showBankRecognition) {
                        AssetFormSectionTitle("专项设置")
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val tails = BocInvestmentHints.tails(settlementTail4)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSpecial = !showSpecial }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "中行流水识别",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (tails.isEmpty()) "未配置（不会被自动识别）"
                                    else "尾4 " + tails.joinToString(",") +
                                        if (investmentMatchWords.isBlank()) " · 无识别词" else " · 已配识别词",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                                Icon(
                                    Icons.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = LedgerColors.Neutral
                                )
                            }
                            if (showSpecial) {
                                // 第 194 批：cardLast4 只作显示；识别 MUST 用下面这一栏。
                                Text(
                                    text = "上面「卡号后四位」只用于资产页显示「账户名 (尾4)」区分同名账户，" +
                                        "中行流水识别不读它。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                                OutlinedTextField(
                                    value = settlementTail4,
                                    onValueChange = {
                                        settlementTail4 = it
                                            .filter { ch -> ch.isDigit() || ch == ',' || ch == '，' }
                                            .take(64)
                                    },
                                    placeholder = {
                                        Text("中行流水对方卡号尾 4（识别用，多个逗号分隔）",
                                            style = MaterialTheme.typography.bodyMedium)
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number
                                    ),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                                )
                                Text(
                                    text = "识别的唯一依据：中行流水「对方卡号/账号」最长数字串末 4 位，" +
                                        "须唯一等于这里某一段，且命中下方识别词；留空则此账户不会被自动识别。\n" +
                                        "证券账户填券商结算卡尾 4；定期一本通填自己的虚拟卡号尾 4（活期卡视角看，对方就是它）。\n" +
                                        "一本通只有一个虚拟卡号时，上下两栏填同一个数字（如 1228）是正常的：" +
                                        "同一个卡号，一栏只管显示、一栏管识别。\n" +
                                        "每段必须恰好 4 位数字（如 1228,5678），填完整卡号不会命中。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                                OutlinedTextField(
                                    value = investmentMatchWords,
                                    onValueChange = { investmentMatchWords = it.take(200) },
                                    placeholder = {
                                        Text("投资行识别词（逗号分隔，任一命中即可）",
                                            style = MaterialTheme.typography.bodyMedium)
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                                )
                                Text(
                                    text = "在交易名称 / 对方账户名 / 对方卡号 / 对方开户行 / 附言里找，OR 匹配。可填「清户转入,转账收入,中国银行南京方山支行」；留空则只按尾 4。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                            }
                        }
                    }

                    // ── 组 3：卡种（仅实体卡类型；投资理财 / 储值卡隐藏并清空）──
                    if (formSpec.showCardKind) {
                        AssetFormSectionTitle("卡种（可选）")
                        CardKindChips(cardKind) { cardKind = it }
                    }

                    // ── 组 4：余额与币种 ──
                    AssetFormSectionTitle("余额与币种")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccountBalanceFields(
                            initial, { initial = it },
                            limit, { limit = it },
                            type == AccountType.LIABILITY
                        )
                        InitialBalanceDateField(initialBalanceDate) { initialBalanceDate = it }
                        // 第 109 批：10 项 DropdownMenu 改成「当前值 + ›」的行，
                        // 点开复用记一笔的 BottomPickerSheet（点上部空白关闭，
                        // 选完即时写 state，关闭 MUST NOT 回滚）。
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCurrencySheet = true }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "币种",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                currency,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LedgerColors.Neutral
                            )
                            Icon(
                                Icons.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = LedgerColors.Neutral
                            )
                        }
                        ListDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "计入净资产",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            androidx.compose.material3.Switch(
                                checked = include,
                                onCheckedChange = { include = it }
                            )
                        }
                    }

                    // ── 组 6：账单信息（由 AccountFormSpec 决定，仅信用账户）──
                    if (formSpec.showBilling) {
                        BillingCycleSection(billing) { billing = it }
                    }

                    // ── 组 5：账户图标（预置网格默认收起，不再一进页面就吃 180dp）──
                    AssetFormSectionTitle("账户图标")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccountIconBox(
                                name = name,
                                cardKind = cardKind,
                                iconKey = AccountIconCatalog.iconKeyFor(name),
                                iconRef = iconRef,
                                size = 40
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "预置 / 本机图标 / 自动",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            TextButton(
                                onClick = {
                                    showLocal = false
                                    showPreset = !showPreset
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (showPreset) "收起预置" else "预置") }
                            TextButton(
                                onClick = {
                                    showPreset = false
                                    showLocal = !showLocal
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (showLocal) "收起本机" else "本机") }
                            TextButton(
                                onClick = { importLauncher.launch(arrayOf("image/png", "image/jpeg", "image/webp")) },
                                modifier = Modifier.weight(1f)
                            ) { Text("导入图片") }
                            TextButton(
                                onClick = {
                                    collectOldCustom(iconRef)
                                    iconRef = null
                                    showPreset = false; showLocal = false
                                    importError = null
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("自动") }
                        }
                        if (showPreset) {
                            val keys = remember {
                                AccountTemplates.ALL.mapNotNull { it.iconKey }.distinct()
                            }
                            // 不设内层 verticalScroll：外层全页滚动已能带到，
                            // 避免嵌套同向滚动抢手势（第 59 批新建页同款口径）。
                            keys.chunked(5).forEach { row ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { k ->
                                        val res = AccountIconCatalog.drawableFor(k)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (iconRef == "preset:$k")
                                                        LedgerColors.Primary.copy(alpha = 0.12f)
                                                    else Color.Transparent
                                                )
                                                .clickable {
                                                    collectOldCustom(iconRef)
                                                    iconRef = "preset:$k"
                                                    showPreset = false
                                                    importError = null
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (res != null) {
                                                Icon(
                                                    painter = painterResource(res),
                                                    contentDescription = null,
                                                    tint = Color.Unspecified,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }
                                    }
                                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        // 第 153 批：已导入图标网格。与预置同构，点选直接复用 ref，
                        // MUST NOT 生成新文件；不套内层滚动（外层全页滚动已能带到）。
                        if (showLocal) {
                            if (localRefs.isEmpty()) {
                                Text(
                                    "还没有本机图标，先点「导入图片」添加。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LedgerColors.Neutral
                                )
                            } else {
                                localRefs.chunked(5).forEach { row ->
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        row.forEach { ref ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (iconRef == ref)
                                                            LedgerColors.Primary.copy(alpha = 0.12f)
                                                        else Color.Transparent
                                                    )
                                                    .clickable {
                                                        collectOldCustom(iconRef)
                                                        iconRef = ref
                                                        showLocal = false
                                                        importError = null
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AccountIconBox(
                                                    name = "",
                                                    cardKind = null,
                                                    iconKey = null,
                                                    iconRef = ref,
                                                    size = 30
                                                )
                                            }
                                        }
                                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        // 第 111 批 3A：删除入口。只对 custom 显示，回退自动识别；
                        // 文件不在这里删，随保存成功才删（取消 MUST NOT 留悬空引用）。
                        if (iconRef?.startsWith("custom:") == true) {
                            TextButton(
                                onClick = {
                                    collectOldCustom(iconRef)
                                    iconRef = null
                                    showLocal = false
                                    importError = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "移除本机图标（回退自动识别）",
                                    color = LedgerColors.ExpenseRed,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        importError?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelMedium,
                                color = LedgerColors.ExpenseRed
                            )
                        }
                        Text(
                            "导入的图标保留原色、放大到与预制一致的 104px，仅存本机、不进备份；" +
                                "透明底 PNG / WebP 直接可用，纯色底 JPG 自动抠成透明；" +
                                "复杂背景会被拒绝，只抠纯色背景、别自带白圆底。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }

                    Text(
                        "改期初余额或类型会按流水重新计算余额；改币种只改标签。",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    errorText?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgerColors.ExpenseRed,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                // 底部拇指区主操作：与「添加资产账户」逐字一致，不随表单滚动。
                Button(
                    onClick = save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .heightIn(min = 52.dp)
                ) { Text("保存") }
            }
        }
    }

    // 币种 sheet 与全屏表单并列（两个独立 Dialog 窗口，返回键先关 sheet）。
    // 字段即时写 state，点上部空白关闭 MUST NOT 回滚已选值。
    if (showCurrencySheet) {
        BottomPickerSheet(
            title = "选择币种",
            onDismiss = { showCurrencySheet = false }
        ) {
            LedgerCurrency.SUPPORTED.forEach { code ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { currency = code; showCurrencySheet = false }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        code,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (code == currency) {
                        Text(
                            "当前",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Primary
                        )
                    }
                }
            }
        }
    }
}


/**
 * 第 169 批：期初余额起算业务日（yyyyMMdd / null=未指定）。
 * 复用记一笔的 `LedgerDatePicker`，只选日期、MUST NOT 挂 TimePickerDialog；
 * 可一键清空，MUST NOT 伪造默认值。
 */
@Composable
private fun InitialBalanceDateField(
    initialDate: Int?,
    onChange: (Int?) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    val label = initialDate?.let { d ->
        "%04d-%02d-%02d".format(d / 10000, (d / 100) % 100, d % 100)
    } ?: "未指定"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "期初起算日：$label",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { showPicker = true }) { Text("选择") }
        if (initialDate != null) {
            TextButton(onClick = { onChange(null) }) { Text("清空") }
        }
    }
    if (showPicker) {
        val ts = initialDate?.let { d ->
            java.time.LocalDate.of(d / 10000, (d / 100) % 100, d % 100)
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        } ?: System.currentTimeMillis()
        com.zwz.offlineledger.ui.record.LedgerDatePicker(
            timestamp = ts,
            onDismiss = { showPicker = false },
            onConfirm = { millis ->
                val day = java.time.Instant.ofEpochMilli(millis)
                    .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                onChange(day.year * 10000 + day.monthValue * 100 + day.dayOfMonth)
                showPicker = false
            }
        )
    }
}
