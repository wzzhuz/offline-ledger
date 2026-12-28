package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.installment.InstallmentCodec
import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.installment.InstallmentPlan
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.core.time.RecordTimeText
import com.zwz.offlineledger.data.local.dao.RecordBriefRow
import com.zwz.offlineledger.ui.components.RecordListRowCard
import com.zwz.offlineledger.ui.components.toListRow
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.reconcile.ReconcileDialog
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch

/**
 * 第 106 批：从「弹窗平移」升级为**账户概括页**。
 *
 * - 3A：顶部汇总大卡（大号全额余额 / 本期对账 / 现成 4 指标），四模块各自独立
 *   卡片 + 小节标题，MUST NOT 再用一条 LazyColumn 把文本堆在一起。
 * - 1A：分期活跃笔用卡片（进度条 + 交易名 + 主信息），次级字段展开才显示；
 *   已完成笔用紧凑表格式一行、默认折叠，给「清理已完成」一键入口。
 * - 2A：分期卡片按 recordId 单独反查交易摘要，MUST NOT 依赖内嵌流水 LIMIT；
 *   内嵌流水缩到最近 10 条并复用共用 `RecordListRowCard`，「查看全部」置顶。
 * - 4A：只用现成的 linkedRecordCount / adjustments / lastReconciledAt / 分期推算值，
 *   MUST NOT 新增按账户月度聚合 SQL。
 */
@Composable
fun AccountDetailScreen(
    accountId: Long,
    onBack: () -> Unit,
    /** 逐笔分期「编辑」跳到那笔流水，复用记一笔编辑态的分期设置。 */
    onOpenRecord: (Long) -> Unit = {},
    /** 第 168 批：查看全部流水 → 独立页 `account-records/{id}`，与明细 Tab 解耦。 */
    onOpenAllRecords: (Long) -> Unit = {},
    /** 任何写操作后通知资产页刷新（refreshTick +1）。 */
    onChanged: () -> Unit = {},
    /** 第 113 批 4A：命名不撞「对账」（余额校准），独立历史账单页入口。 */
    onOpenBillingHistory: (Long) -> Unit = {},
    /** 第 117 批 3A：账单规则时间线（银行中途调整账单日/还款日）。 */
    onOpenBillingRules: (Long) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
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
    val state by vm.state.collectAsState()
    val scope = rememberCoroutineScope()
    // 第 153 批：删除自定义图标文件 MUST 经引用计数出口；共享后不能裸删。
    val dao = remember { LedgerDi.entryPoint(context).accountDao() }

    val prefs = remember { LedgerPrefs(context) }
    var planVersion by remember { mutableStateOf(0) }
    val plans = remember(planVersion, accountId) {
        InstallmentCodec.decode(prefs.installmentPlansRaw)
            .filter { it.accountId == accountId }
    }
    val currentLocalDate = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
    val activePlans = plans.filterNot { InstallmentMath.isCompleted(it, currentLocalDate) }
    val donePlans = plans.filter { InstallmentMath.isCompleted(it, currentLocalDate) }

    LaunchedEffect(accountId, planVersion) {
        vm.load(accountId)
        vm.loadPlanBriefs(plans.map { it.recordId })
    }

    var menu by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var showReconcile by remember { mutableStateOf(false) }
    var showAdjustments by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }
    var showPrune by remember { mutableStateOf(false) }
    /** 第 131 批：撤销 / 彻底删除都先二次确认，不在行内直接写库。 */
    var revokeTarget by remember { mutableStateOf<Long?>(null) }
    var deleteAdjustmentTarget by remember { mutableStateOf<Long?>(null) }
    var expandedPlanId by remember { mutableStateOf<String?>(null) }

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
                    DropdownMenuItem(text = { Text("余额调整") },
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
                    DropdownMenuItem(text = { Text("历史账单") },
                        onClick = { menu = false; onOpenBillingHistory(accountId) })
                    DropdownMenuItem(text = { Text("账单规则变更") },
                        onClick = { menu = false; onOpenBillingRules(accountId) })
                    DropdownMenuItem(text = { Text("查看全部流水") },
                        onClick = {
                            menu = false
                            if (acc != null) onOpenAllRecords(accountId)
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
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ===== 模块 1：汇总大卡 =====
                item {
                    SectionCard {
                        Text(
                            text = title + " · " + acc.currencyCode +
                                if (acc.isArchived) " · 已归档" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = LedgerColors.Neutral
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "全额余额（进净资产）",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                        Text(
                            text = formatCents(acc.balanceCents) + " 元",
                            style = MaterialTheme.typography.headlineMedium,
                            color = LedgerColors.OnSurface
                        )
                        // 第 169 批：期初余额起算日，null 显示「未指定」，MUST NOT 显示伪日期。
                        Text(
                            text = "期初 ¥" + formatCents(acc.initialBalanceCents) +
                                " · 起算日 " + (acc.initialBalanceDate?.let { d ->
                                    "%04d-%02d-%02d".format(d / 10000, (d / 100) % 100, d % 100)
                                } ?: "未指定"),
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                        if (unbilled > 0L) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "本期对账 " + formatCents(acc.balanceCents + unbilled) +
                                    " 元 · 不含未到期分期（主行仍为全额欠款）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(LedgerColors.Neutral.copy(alpha = 0.10f))
                        )
                        Spacer(Modifier.height(10.dp))
                        // 4A：只用现成 4 个指标，零新增聚合 SQL。
                        Row(Modifier.fillMaxWidth()) {
                            MetricCell("关联流水", "${state.linkedRecordCount} 笔", Modifier.weight(1f))
                            MetricCell("活跃分期", "${activePlans.size} 笔", Modifier.weight(1f))
                            MetricCell("余额调整", "${state.adjustments.size} 笔", Modifier.weight(1f))
                            MetricCell("未到期", formatCents(unbilled) + " 元", Modifier.weight(1f))
                        }
                        // 第 113 批：账单周期只读摘要，金额在独立「历史账单」页算。
                        BillingCycleConfig.of(
                            acc.billingDay, acc.repaymentMode, acc.repaymentValue,
                            acc.billingDayIncluded, acc.billingCycleEnabled,
                            acc.billingCutoffHour
                        )?.let { cfg ->
                            val p = BillingCycle.periodFor(
                                cfg, currentLocalDate / 100
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "账单周期 " + p.label + " · " + p.rangeLabel +
                                    (p.dueLabel?.let { " · 还款日 " + it } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = { onOpenBillingHistory(accountId) }) {
                                Text("按账单周期查看 ›")
                            }
                        }
                        acc.lastReconciledAt?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "上次核对：" + MonthRange.dateLabel(
                                    LedgerClock.fromEpochMilli(it).localDate
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        // 2A：查看全量置顶，解开内嵌 10 条上限。
                        TextButton(onClick = {
                            onOpenAllRecords(accountId)
                        }) { Text("查看全部流水 ›") }
                    }
                }

                // ===== 模块 2：分期计划 =====
                if (plans.isNotEmpty()) {
                    item {
                        SectionCard {
                            SectionTitle("分期计划", "进行中 ${activePlans.size} 笔")
                            if (activePlans.isEmpty()) {
                                Text(
                                    text = "没有进行中的分期",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LedgerColors.Neutral
                                )
                            } else {
                                activePlans.forEach { p ->
                                    ActivePlanCard(
                                        plan = p,
                                        brief = state.planBriefs.firstOrNull { it.id == p.recordId },
                                        currentLocalDate = currentLocalDate,
                                        expanded = expandedPlanId == p.id,
                                        onToggle = {
                                            expandedPlanId = if (expandedPlanId == p.id) null else p.id
                                        },
                                        onEdit = { onOpenRecord(p.recordId) },
                                        onSettle = {
                                            val updated = InstallmentCodec.decode(
                                                prefs.installmentPlansRaw
                                            ).map { if (it.id == p.id) it.copy(settled = true) else it }
                                            prefs.installmentPlansRaw =
                                                InstallmentCodec.encode(updated)
                                            planVersion++
                                            onChanged()
                                        }
                                    )
                                }
                            }
                            if (donePlans.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showDone = !showDone },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (showDone) "▾" else "▸") +
                                            " 已完成（${donePlans.size}）",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LedgerColors.Neutral,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { showPrune = true }) {
                                        Text("清理已完成")
                                    }
                                }
                                if (showDone) {
                                    // 1A：已完成用紧凑表格式一行，三列对齐，无操作按钮。
                                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Text("交易", style = MaterialTheme.typography.labelSmall,
                                            color = LedgerColors.Neutral, modifier = Modifier.weight(1.4f))
                                        Text("总额", style = MaterialTheme.typography.labelSmall,
                                            color = LedgerColors.Neutral, modifier = Modifier.weight(1f))
                                        Text("完成于", style = MaterialTheme.typography.labelSmall,
                                            color = LedgerColors.Neutral, modifier = Modifier.weight(1f))
                                    }
                                    donePlans.forEach { p ->
                                        DonePlanRow(
                                            plan = p,
                                            brief = state.planBriefs.firstOrNull { it.id == p.recordId }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ===== 模块 3：余额调整记录 =====
                item {
                    SectionCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdjustments = !showAdjustments },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionTitle(
                                "余额调整记录", "${state.adjustments.size} 笔",
                                Modifier.weight(1f)
                            )
                            Text(
                                text = if (showAdjustments) "▾" else "▸",
                                style = MaterialTheme.typography.labelMedium,
                                color = LedgerColors.Neutral
                            )
                        }
                        if (showAdjustments) {
                            if (state.adjustments.isEmpty()) {
                                Text("暂无校准记录", style = MaterialTheme.typography.bodySmall)
                            } else {
                                state.adjustments.forEach { a ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                                                    // 第 131 批：spec 第 331 行本就要求「时间」，此前 UI 漏渲染。
                                                    if (a.createdAt > 0L)
                                                        RecordTimeText.detail(a.createdAt, false)
                                                    else "时间未记录",
                                                    a.memo.takeIf { it.isNotBlank() },
                                                    if (a.isRevoked) "已撤销" else null
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LedgerColors.Neutral
                                            )
                                        }
                                        if (!a.isRevoked) {
                                            TextButton(onClick = { revokeTarget = a.id }) {
                                                Text("撤销", color = LedgerColors.ExpenseRed)
                                            }
                                        } else {
                                            // 第 131 批：已撤销行不再是「不能编辑 / 不能删」的僵尸行。
                                            TextButton(onClick = { deleteAdjustmentTarget = a.id }) {
                                                Text("彻底删除", color = LedgerColors.ExpenseRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ===== 第 201 批：按投资账户品种分流 =====
                // 第 203 批：改走注册表，null 兜底为「不显示任何专项区块」；
                // 零钱通 / 余额宝 / 自定义品种不再被误挂打结点与股票分析。
                val isInvestment = acc.type == com.zwz.offlineledger.data.model.AccountType.INVESTMENT
                val kindSpec = com.zwz.offlineledger.core.account.InvestmentKindRegistry
                    .specOf(acc.investmentKind)
                val isDeposit = isInvestment && kindSpec?.showsDepositLots == true
                if (isInvestment && kindSpec?.showsSecurityAnalysis == true) {
                    item {
                        InvestmentAnalysisSection(accountId = accountId, onChanged = onChanged)
                    }
                }
                if (isDeposit) {
                    item {
                        SectionCard {
                            SectionTitle("定期关联组", "逐笔收益见流水详情页")
                            Text(
                                "此账户是定期一本通：不显示打结点 / 股票分析（第 203 批按品种注册表分流）。" +
                                    "在「投资·收回」流水详情页用「关联买入」把取回与买入归到一组，" +
                                    "组卡会给出累计投入、累计到账、已实现收益、持有天数与简化年化。",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgerColors.Neutral
                            )
                        }
                    }
                }

                // ===== 模块 4：最近流水 =====
                item {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("账户专属流水", "最近 ${state.records.size} 条", Modifier.weight(1f))
                            TextButton(onClick = {
                                onOpenAllRecords(accountId)
                            }) { Text("查看全部 ›") }
                        }
                        if (state.records.isEmpty()) {
                            Text("暂无流水", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (state.records.isNotEmpty()) {
                    items(state.records, key = { it.id }) { r ->
                        SectionCard(contentPadding = 0.dp) {
                            // 第 168 批：公共单一渲染出口，showDate=true 补上日期便于对账。
                            RecordListRowCard(
                                row = r.toListRow(),
                                showDate = true,
                                onClick = { onOpenRecord(r.id) }
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    // ---- 第 131 批：余额调整撤销 / 彻底删除，均二次确认 ----
    if (revokeTarget != null) {
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text("撤销这笔余额调整？") },
            text = {
                Text(
                    "余额与「上次核对」时间都会回到本次校准前，记录保留为「已撤销」。" +
                        "已撤销的记录可在列表里彻底删除；不会改动任何交易流水。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.revoke(revokeTarget!!, accountId)
                    revokeTarget = null
                    onChanged()
                }) { Text("确认撤销", color = LedgerColors.ExpenseRed) }
            },
            dismissButton = {
                TextButton(onClick = { revokeTarget = null }) { Text("取消") }
            }
        )
    }
    if (deleteAdjustmentTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteAdjustmentTarget = null },
            title = { Text("彻底删除这条记录？") },
            text = {
                Text(
                    "将永久删除这条已撤销的余额调整记录，此操作不可撤销。" +
                        "核对时间已在撤销时回退，删除后账户余额不变。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteAdjustment(deleteAdjustmentTarget!!, accountId)
                    deleteAdjustmentTarget = null
                    onChanged()
                }) { Text("确认删除", color = LedgerColors.ExpenseRed) }
            },
            dismissButton = {
                TextButton(onClick = { deleteAdjustmentTarget = null }) { Text("取消") }
            }
        )
    }

    // ---- 清理已完成：二次确认，只删计划不删流水 ----
    if (showPrune) {
        AlertDialog(
            onDismissRequest = { showPrune = false },
            title = { Text("清理已完成分期") },
            text = {
                Text(
                    "将移除 ${donePlans.size} 笔已完成分期的对账计划，只清理辅助信息，" +
                        "不会删除任何交易流水、不影响账户余额与收支统计。" +
                        "恢复旧加密备份时这些计划可能重新出现。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val kept = InstallmentCodec.pruneCompleted(
                        InstallmentCodec.decode(prefs.installmentPlansRaw),
                        currentLocalDate
                    )
                    prefs.installmentPlansRaw = InstallmentCodec.encode(kept)
                    showPrune = false
                    showDone = false
                    planVersion++
                    onChanged()
                }) { Text("确认清理") }
            },
            dismissButton = { TextButton(onClick = { showPrune = false }) { Text("取消") } }
        )
    }

    // ---- ⋮ 触发的三个弹窗，与资产页原实现同构 ----
    if (showEdit && acc != null) {
        EditAccountDialog(
            account = acc,
            onDismiss = { showEdit = false },
            onConfirm = { name, type, initial, limit, cc, include, last4, cardKind, iconRef, deletedIconRefs, billing, initialBalanceDate, settlementTail4, investmentMatchWords, investmentKind ->
                scope.launch {
                    val err = assetsVm.editAccount(
                        acc, name, type, initial, limit, cc, include, last4, cardKind, iconRef,
                        billing, initialBalanceDate, settlementTail4, investmentMatchWords,
                        investmentKind
                    )
                    if (err == null) {
                        // 第 153 批：落库成功才尝试删；共享时引用计数会拦下。
                        // 取消 / 失败 MUST NOT 悬空（第 111 批 3A 保持）。
                        deletedIconRefs.forEach { AccountCustomIcons.deleteIfUnused(context, it, dao) }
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
                            // 第 153 批：账户没了才算少一个引用；若仍被别的账户共用则不删。
                            acc.iconRef?.let { AccountCustomIcons.deleteIfUnused(context, it, dao) }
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

/** 3A：四模块统一卡片容器，圆角 + CardSurface，MUST NOT 各画各的边框。 */
@Composable
private fun SectionCard(
    contentPadding: androidx.compose.ui.unit.Dp = 14.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LedgerColors.CardSurface)
            .padding(contentPadding),
        content = content
    )
}

@Composable
private fun SectionTitle(
    title: String,
    trailing: String = "",
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = LedgerColors.OnSurface
        )
        if (trailing.isNotEmpty()) {
            Text(
                text = "  " + trailing,
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = LedgerColors.OnSurface,
            maxLines = 1
        )
    }
}

/** 1A：活跃分期卡片——交易名 + 进度条 + 主信息，次级字段展开才显示。 */
@Composable
private fun ActivePlanCard(
    plan: InstallmentPlan,
    brief: RecordBriefRow?,
    currentLocalDate: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onSettle: () -> Unit
) {
    val elapsed = InstallmentMath.elapsedPeriods(plan, currentLocalDate)
    val remaining = InstallmentMath.remainingPeriods(plan, currentLocalDate)
    val firstDate = InstallmentMath.periodBillingDate(plan, 1)
    val unbilled = InstallmentMath.unbilledCents(plan, currentLocalDate)
    val txnName = briefTitle(brief, plan.recordId)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(LedgerColors.SurfaceVariant.copy(alpha = 0.35f))
            .clickable(onClick = onToggle)
            .padding(12.dp)
    ) {
        // 2A：交易名 · 日期 · 总额，让「知道是哪笔」才能判断是否结清。
        Text(
            text = txnName + " · " +
                (brief?.let { MonthRange.dateLabel(it.localDate) } ?: "—") + " · " +
                formatCents(brief?.amountCents ?: plan.amountCents) + " 元",
            style = MaterialTheme.typography.bodyMedium,
            color = LedgerColors.OnSurface,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "每期 " + formatCents(plan.perPeriodCents) + " 元 × " +
                plan.totalPeriods + " 期 · 已出 " + elapsed +
                " 期 / 剩余 " + remaining + " 期",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(6.dp))
        PlanProgressBar(elapsed, plan.totalPeriods)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "本期应还 " + formatCents(plan.perPeriodCents) + " 元 · 未到期 " +
                formatCents(unbilled) + " 元",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "首期出账 " + MonthRange.dateLabel(firstDate) +
                    " · 每月 " + plan.billingDayOfMonth + " 日",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            Text(
                text = "本笔 " + formatCents(plan.amountCents) +
                    " 元 · 差额 " + formatCents(plan.feeOrTailCents) + " 元",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onEdit) { Text("编辑") }
                TextButton(onClick = onSettle) { Text("标记结清") }
            }
        } else {
            Text(
                text = "▸ 展开详情 / 编辑 / 结清",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
    }
}

/** 1A：已完成紧凑表格式一行，三列对齐，无操作按钮。 */
@Composable
private fun DonePlanRow(plan: InstallmentPlan, brief: RecordBriefRow?) {
    val lastYm = InstallmentMath.addMonths(
        plan.firstYearMonth, plan.totalPeriods - 1
    )
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            text = briefTitle(brief, plan.recordId) + if (plan.settled) " · 已结清" else "",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            maxLines = 1,
            modifier = Modifier.weight(1.4f)
        )
        Text(
            text = formatCents(brief?.amountCents ?: plan.amountCents),
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = (lastYm / 100).toString() + "/" + (lastYm % 100),
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
    }
}

/** 交易名优先描述 → 对方 → 分类；记录已删时退化成流水号，MUST NOT 显示「未知」。 */
private fun briefTitle(brief: RecordBriefRow?, recordId: Long): String = when {
    brief == null -> "流水 #" + recordId
    brief.description.isNotBlank() -> brief.description
    brief.counterparty.isNotBlank() -> brief.counterparty
    !brief.categoryName.isNullOrBlank() -> brief.categoryName!!
    brief.note.isNotBlank() -> brief.note
    else -> "流水 #" + recordId
}

@Composable
private fun PlanProgressBar(elapsed: Int, total: Int) {
    val done = elapsed.coerceIn(0, total).toFloat().coerceAtLeast(0.001f)
    val rest = (total - elapsed).coerceAtLeast(0).toFloat().coerceAtLeast(0.001f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(LedgerColors.Neutral.copy(alpha = 0.12f))
    ) {
        Box(
            modifier = Modifier
                .weight(done)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.weight(rest))
    }
}
