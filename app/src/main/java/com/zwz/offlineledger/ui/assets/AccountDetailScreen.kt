package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.installment.InstallmentCodec
import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.ui.components.CategoryIcon
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.reconcile.ReconcileDialog
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch

/**
 * 第 105 批 3A：账户详情从居中弹窗改成**独立页**。
 *
 * - 资产页短按整张卡直达，系统返回键 / 左上角返回回资产页（复用 goBack）。
 * - 右上角 ⋮ 收口 5 项：对账 / 编辑 / 删除 / 归档或恢复 / 查看全部流水。
 *   **上移下移已砍** —— 资产页整格长按拖动排序已经覆盖，菜单里再放是冗余。
 * - 4A：页内保留「最近 200 条」内嵌流水（零成本、一眼看最近），
 *   另给「查看全部流水」跳明细页按账户筛选，解开 200 条上限、可分页可点开改。
 * - 汇总 / 分期逐笔 / 余额调整 / 专属流水全部从旧 `AccountDetailDialog` 平移，
 *   外层统一用**一个 LazyColumn**（每块 item），MUST NOT 在 Column 里嵌套
 *   LazyColumn，避免无限高度与内嵌滚动打架。
 */
@Composable
fun AccountDetailScreen(
    accountId: Long,
    onBack: () -> Unit,
    /** 逐笔分期「编辑」跳到那笔流水，复用记一笔编辑态的分期设置。 */
    onEditRecord: (Long) -> Unit = {},
    /** 查看全部流水：id / 显示名 / 币种 → LedgerApp 调 detailVm.filterByAccount。 */
    onViewAllRecords: (Long, String, String) -> Unit = { _, _, _ -> },
    /** 任何写操作后通知资产页刷新（refreshTick +1）。 */
    onChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val vm: AccountDetailViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            AccountDetailViewModel(
                ep.accountDao(), ep.recordDao(),
                ep.balanceAdjustmentDao(), ep.ledgerRepository()
            )
        }
    )
    val assetsVm: AssetsViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            AssetsViewModel(ep.accountDao(), ep.ledgerRepository(), LedgerPrefs(context))
        }
    )
    LaunchedEffect(accountId) { vm.load(accountId) }
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()

    val prefs = remember { LedgerPrefs(context) }
    var planVersion by remember { mutableStateOf(0) }
    val plans = remember(planVersion, accountId) {
        InstallmentCodec.decode(prefs.installmentPlansRaw)
            .filter { it.accountId == accountId }
    }
    val currentLocalDate = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate

    var menu by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var showReconcile by remember { mutableStateOf(false) }
    var showAdjustments by remember { mutableStateOf(false) }

    val acc = state.account
    val title = acc?.let { accountBaseLabel(it) } ?: "账户详情"
    /** 主行是全额欠款（进净资产），这一行是银行账单口径的只读对账金额。 */
    val unbilled = plans.sumOf { InstallmentMath.unbilledCents(it, currentLocalDate) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LedgerColors.Background)
    ) {
        // 项目独立页统一手绘顶栏，MUST NOT 引入 ExperimentalMaterial3Api 的 TopAppBar。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LedgerColors.CardSurface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Filled.KeyboardArrowLeft,
                    contentDescription = "返回",
                    tint = LedgerColors.OnSurface
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = LedgerColors.OnSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("对账") },
                        onClick = { menu = false; showReconcile = true })
                    DropdownMenuItem(text = { Text("编辑账户") },
                        onClick = { menu = false; editError = null; showEdit = true })
                    DropdownMenuItem(text = { Text("删除账户", color = LedgerColors.ExpenseRed) },
                        onClick = { menu = false; deleteError = null; showDelete = true })
                    DropdownMenuItem(
                        text = { Text(if (acc?.isArchived == true) "恢复账户" else "归档账户") },
                        onClick = {
                            menu = false
                            if (acc != null) scope.launch {
                                assetsVm.setArchived(accountId, !acc.isArchived)
                                vm.load(accountId)
                                onChanged()
                            }
                        }
                    )
                    DropdownMenuItem(text = { Text("查看全部流水") },
                        onClick = {
                            menu = false
                            if (acc != null) onViewAllRecords(
                                accountId, title, acc.currencyCode
                            )
                        })
                }
            }
        }

        if (acc == null) {
            Text(
                text = "账户不存在或已归档",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp)
            )
        } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "当前余额 " + formatCents(acc.balanceCents) + " 元",
                    style = MaterialTheme.typography.titleMedium,
                    color = LedgerColors.OnSurface
                )
                // 第 103 批：formatCents 是隐藏金额唯一出口，两行 MUST 同步遮蔽。
                if (unbilled > 0L) {
                    Text(
                        text = "本期对账 " + formatCents(acc.balanceCents + unbilled) +
                            " 元 · 不含未到期分期（主行仍为全额欠款）",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral
                    )
                }
                acc.lastReconciledAt?.let {
                    Text(
                        text = "上次对账：" + MonthRange.dateLabel(
                            LedgerClock.fromEpochMilli(it).localDate
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral
                    )
                }
                Text(
                    text = "关联 ${state.linkedRecordCount} 笔流水 · " + acc.currencyCode +
                        if (acc.isArchived) " · 已归档" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.Neutral
                )
                Spacer(Modifier.height(8.dp))
                // 4A：内嵌最近列表保留，另给全量入口解 200 条上限。
                TextButton(onClick = {
                    onViewAllRecords(accountId, title, acc.currencyCode)
                }) { Text("查看全部流水 ›") }
            }

            if (plans.isNotEmpty()) {
                item {
                    Text(
                        text = "分期计划（${plans.size} 笔）",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(plans, key = { it.id }) { p ->
                    val elapsed = InstallmentMath.elapsedPeriods(p, currentLocalDate)
                    val remaining = InstallmentMath.remainingPeriods(p, currentLocalDate)
                    val firstDate = InstallmentMath.periodBillingDate(p, 1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "每期 " + formatCents(p.perPeriodCents) + " 元 × " +
                                    p.totalPeriods + " 期 · 已出 " + elapsed +
                                    " 期 / 剩余 " + remaining + " 期" +
                                    if (p.settled) " · 已结清" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "首期出账 " + MonthRange.dateLabel(firstDate) +
                                    " · 每月 " + p.billingDayOfMonth + " 日 · 未到期 " +
                                    formatCents(
                                        InstallmentMath.unbilledCents(p, currentLocalDate)
                                    ) + " 元",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                            Text(
                                text = "本笔 " + formatCents(p.amountCents) +
                                    " 元 · 差额 " + formatCents(p.feeOrTailCents) + " 元",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        TextButton(onClick = { onEditRecord(p.recordId) }) { Text("编辑") }
                        if (!p.settled) {
                            TextButton(onClick = {
                                val updated = InstallmentCodec.decode(prefs.installmentPlansRaw)
                                    .map { if (it.id == p.id) it.copy(settled = true) else it }
                                prefs.installmentPlansRaw = InstallmentCodec.encode(updated)
                                planVersion++
                                onChanged()
                            }) { Text("标记结清") }
                        }
                    }
                }
            }

            item {
                TextButton(onClick = { showAdjustments = !showAdjustments }) {
                    Text(
                        (if (showAdjustments) "收起" else "展开") +
                            "余额调整记录（${state.adjustments.size}）"
                    )
                }
            }
            if (showAdjustments) {
                if (state.adjustments.isEmpty()) {
                    item {
                        Text(text = "暂无校准记录", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    items(state.adjustments, key = { it.id }) { a ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = (if (a.deltaCents >= 0) "+" else "") +
                                        formatCents(a.deltaCents) + " 元 · " + a.source,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = listOfNotNull(
                                        a.memo.takeIf { it.isNotBlank() },
                                        if (a.isRevoked) "已撤销" else null
                                    ).joinToString(" · ").ifEmpty { "无备注" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                            }
                            if (!a.isRevoked) {
                                TextButton(onClick = {
                                    vm.revoke(a.id, accountId)
                                    onChanged()
                                }) { Text("撤销", color = LedgerColors.ExpenseRed) }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "账户专属流水（最近 200 条）",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            if (state.records.isEmpty()) {
                item { Text(text = "暂无流水", style = MaterialTheme.typography.bodySmall) }
            } else {
                items(state.records, key = { it.id }) { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIcon(r.categoryName, r.categoryColorHex, size = 32)
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(
                                text = r.categoryName ?: "转账",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = MonthRange.dateLabel(r.localDate) +
                                    (r.note.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        Text(
                            text = formatCents(r.amountCents),
                            color = if (r.type == "EXPENSE") LedgerColors.ExpenseRed
                            else LedgerColors.IncomeGreen
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        }
    }

    // ---- ⋮ 触发的三个弹窗，与资产页原实现同构 ----
    if (showEdit && acc != null) {
        EditAccountDialog(
            account = acc,
            onDismiss = { showEdit = false },
            onConfirm = { name, type, initial, limit, cc, include, last4, cardKind, iconRef ->
                scope.launch {
                    val err = assetsVm.editAccount(
                        acc, name, type, initial, limit, cc, include, last4, cardKind, iconRef
                    )
                    if (err == null) {
                        showEdit = false
                        editError = null
                        vm.load(accountId)
                        onChanged()
                    } else editError = err
                }
            },
            errorText = editError
        )
    }

    if (showDelete && acc != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除账户") },
            text = {
                Column {
                    Text("账户：" + accountBaseLabel(acc), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "当前余额：" + formatCents(acc.balanceCents),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "⚠ 有流水的账户不能删除，只能归档；此操作不可撤销。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.ExpenseRed
                    )
                    deleteError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = LedgerColors.ExpenseRed)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val err = assetsVm.deleteAccount(accountId)
                        if (err == null) {
                            showDelete = false
                            onChanged()
                            onBack()
                        } else deleteError = err
                    }
                }) { Text("确认删除", color = LedgerColors.ExpenseRed) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } }
        )
    }

    if (showReconcile) {
        ReconcileDialog(
            accountId = accountId,
            onDismiss = { showReconcile = false },
            onDone = {
                vm.load(accountId)
                onChanged()
            }
        )
    }
}
