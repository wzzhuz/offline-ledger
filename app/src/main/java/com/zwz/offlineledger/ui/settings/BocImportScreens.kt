package com.zwz.offlineledger.ui.settings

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.backup.csv.BocInvestmentHints
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.ui.components.AccountSelectDialog
import com.zwz.offlineledger.ui.components.accountSecondaryLabel
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 189 批：中行流水导入第一级入口页。
 * 取代「点卡片直接选文件」：先选目标账户 / 看识别配置 / 开排查开关，再选文件。
 * 进入此页账本零改动。
 */
@Composable
fun BocImportEntryScreen(
    state: SettingsState,
    vm: SettingsViewModel,
    onPickFile: () -> Unit,
    onBack: () -> Unit
) {
    val accounts = state.accounts.filter { !it.isArchived }
    val invest = accounts.filter {
        it.type == com.zwz.offlineledger.data.model.AccountType.INVESTMENT
    }
    val chosen = accounts.firstOrNull {
        it.id == (state.bocTargetAccountId ?: accounts.firstOrNull()?.id)
    }
    // 第 191 批：目标账户 MUST 复用全 App 统一账户选择器；MUST NOT 自建 DropdownMenu。
    var showAccountPicker by remember { mutableStateOf(false) }
    // 第 206 批：起始目录偏好，选中文件后由 SettingsPages 的 launcher 记住。
    val context = LocalContext.current
    var dirTick by remember { mutableStateOf(0) }
    val dirLabel = com.zwz.offlineledger.core.prefs.DocumentDirPrefs.label(context)
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 返回") }
            Text("导入中行流水", style = MaterialTheme.typography.titleLarge)
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "本机转出的 UTF-8 文本 · 先核对识别配置，再选文件进入逐行预览",
                style = MaterialTheme.typography.bodySmall, color = LedgerColors.Neutral
            )
            Text("目标账户（导入的活期卡）", style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = { showAccountPicker = true }) {
                // 第 191 批：显示名走 accountBaseLabel（纯名 + (尾4)），同名卡不再分不清。
                Text(chosen?.let { accountBaseLabel(it) } ?: "请选择账户 ›",
                    style = MaterialTheme.typography.bodyLarge)
            }
            if (chosen != null) {
                Text(
                    text = accountSecondaryLabel(chosen),
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
            Text(
                "点账户名打开账户选择器；期初与起算日只改这个账户。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = state.bocOnlyTail4, onCheckedChange = { vm.setBocOnlyTail4(it) })
                Spacer(Modifier.height(0.dp))
                Text("本次仅按尾 4 识别（排查用，不改账户配置）",
                    style = MaterialTheme.typography.bodyMedium)
            }
            Text("投资账户识别配置", style = MaterialTheme.typography.labelSmall)
            if (invest.isEmpty()) {
                Text("· 尚无投资账户；请先到资产页新建「投资理财」账户",
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
            } else {
                invest.forEach { a ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(LedgerColors.CardSurface).padding(10.dp)
                    ) {
                        Text(accountBaseLabel(a), style = MaterialTheme.typography.bodyMedium)
                        Text("卡号后四位 " +
                            (a.cardLast4?.takeIf { it.isNotBlank() } ?: "未填") + "（仅显示用）",
                            style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
                        Text("中行流水对方卡号尾 4（识别用）" +
                            BocInvestmentHints.tails(a.settlementTail4)
                                .joinToString("/").ifBlank { " 未填" },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (BocInvestmentHints.tails(a.settlementTail4).isEmpty())
                                LedgerColors.ExpenseRed else LedgerColors.Neutral)
                        Text("识别词 " + BocInvestmentHints.words(a.investmentMatchWords)
                            .joinToString("/").ifBlank { "未填" },
                            style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
                        Text("到 资产页 → 该账户 → ⋮ 编辑账户 里维护",
                            style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
                    }
                }
            }
            Text(
                "识别条件：对方卡号末 4 位唯一绑定到某个投资账户，且命中该账户任一识别词。" +
                    "识别词在交易名称 / 对方账户名 / 对方卡号 / 对方开户行 / 附言里 OR 匹配。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
            )
            Text(
                "注意：识别用的是「中行流水对方卡号尾 4」，不是账户列表显示的「卡号后四位」，两者是不同字段；" +
                    "证券账户填券商结算卡尾 4，定期一本通填自己的虚拟卡号尾 4；一本通两栏填同一个数字是正常的。" +
                    "提示「未填」只指识别那一栏，请到 资产页 → 该账户 → ⋮ 编辑账户 里维护。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
            )
            // 第 192 批：解析 / 起点自检失败时 error 会写回本页，MUST 显示出来，
            // 否则「选完文件什么都没发生」。成功路径由 bocEntry=false 让位给预览页。
            if (state.error.isNotBlank()) {
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.ExpenseRed,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(LedgerColors.CardSurface).padding(10.dp)
                )
            }
            if (state.busy) {
                Text("正在解析中行流水…",
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
            }
            if (state.message.isNotBlank()) {
                Text("最近结果：" + state.message,
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
            }
        }
        if (dirLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "上次目录：" + dirLabel + "（" + dirTick.toString() + "）",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    com.zwz.offlineledger.core.prefs.DocumentDirPrefs.clear(context)
                    dirTick++
                }) { Text("清除") }
            }
        }
        Button(
            onClick = onPickFile,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) { Text(if (state.busy) "正在解析…" else "选择中行流水文件 → 逐行预览") }
    }
    // 第 191 批：与记一笔 / 筛选 / 默认账户设置共用同一份账户选择器。
    // 网格 tile 自带「尾号 xxxx · 卡种 · 币种」与「当前：xxx」，且支持全局 / 分组切换。
    if (showAccountPicker) {
        AccountSelectDialog(
            accounts = accounts,
            selectedId = chosen?.id,
            allowNone = false,
            title = "选择导入目标账户",
            onSelect = { id -> if (id != null) vm.setBocTargetAccount(id) },
            onDismiss = { showAccountPicker = false }
        )
    }
}

/**
 * 第 189 批：第二级逐行预览页。
 * 取代原来的 AlertDialog 汇总框；逐行能看命中原因、改类型、取消标记、指定关联买入。
 * 任何改动都经 ViewModel 整体重算 Δ_R / B₀ / 三道自检；确认前账本零改动。
 */
@Composable
fun BocImportPreviewScreen(vm: SettingsViewModel, plan: BocImportPlan, state: SettingsState) {
    val willWrite = plan.rows.size - plan.skipRowIndexes.size
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.cancelBocImport() }) { Text("← 返回") }
            Text("逐行预览", style = MaterialTheme.typography.titleLarge)
        }
        // 第 193 批：汇总与逐行 MUST 同一个 LazyColumn，MUST NOT 叠一个无 weight 的
        // verticalScroll 汇总区 —— 那会把 weight(1f) 的逐行列表挤成「很小的滑动框」，
        // 14 笔待确认一条都看不全（使用者实查）。
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            item(key = "boc-summary") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 第 191 批：预览页也直说目标账户是哪张卡（纯名 + 尾号）。
            val targetAcc = plan.accounts.firstOrNull { it.id == plan.accountId }
            Text(
                "目标账户：" + (targetAcc?.let { accountBaseLabel(it) } ?: plan.accountId.toString()),
                style = MaterialTheme.typography.bodyMedium
            )
            // 第 192 批：确认写库失败整体回滚但仍在预览页，error MUST 可见。
            if (state.error.isNotBlank()) {
                Text(state.error, style = MaterialTheme.typography.bodySmall,
                    color = LedgerColors.ExpenseRed)
            }
            Text("共 " + plan.rows.size + " 行，确认写入 " + willWrite + " 行。")
            Text(
                "当前期初 " + formatCents(plan.currentInitialCents) +
                    " 元 · 起算日 " + (plan.currentInitialDate ?: "未指定") +
                    " · 净变动 Δ " + formatCents(plan.deltaCents) + " 元",
                style = MaterialTheme.typography.labelSmall
            )
            Text("新期初 B₀ " + formatCents(plan.b0Cents) + " 元 · 新起算日 " + plan.d0,
                style = MaterialTheme.typography.bodySmall)
            Text("三道自检（任一失败整批拒绝）：", style = MaterialTheme.typography.labelSmall)
            plan.checks.forEach { c ->
                Text("· " + c, style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral)
            }
            // 第 189 批：保留原汇总框的「按收支类型套默认一级」能力，不因换页丢失。
            var catMenu by remember { mutableStateOf(0) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton(onClick = { catMenu = 1 }) { Text("支出→" + plan.expenseRoot) }
                    DropdownMenu(expanded = catMenu == 1, onDismissRequest = { catMenu = 0 }) {
                        plan.expenseRoots.forEach { n ->
                            DropdownMenuItem(text = { Text(n) }, onClick = {
                                vm.setBocRoot(com.zwz.offlineledger.data.model.RecordType.EXPENSE, n)
                                catMenu = 0
                            })
                        }
                    }
                }
                Box {
                    TextButton(onClick = { catMenu = 2 }) { Text("收入→" + plan.incomeRoot) }
                    DropdownMenu(expanded = catMenu == 2, onDismissRequest = { catMenu = 0 }) {
                        plan.incomeRoots.forEach { n ->
                            DropdownMenuItem(text = { Text(n) }, onClick = {
                                vm.setBocRoot(com.zwz.offlineledger.data.model.RecordType.INCOME, n)
                                catMenu = 0
                            })
                        }
                    }
                }
            }
            if (plan.categorySummary.isNotEmpty()) {
                plan.categorySummary.forEach { c ->
                    Text("· " + c, style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral)
                }
            }
            if (plan.investmentSummary.isNotEmpty()) {
                Text("投资行识别：", style = MaterialTheme.typography.labelSmall)
                plan.investmentSummary.forEach { c ->
                    Text("· " + c, style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral)
                }
            }
            if (plan.investmentLinkSummary.isNotEmpty()) {
                plan.investmentLinkSummary.forEach { c ->
                    Text("· " + c, style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral)
                }
                if (plan.investmentLinkSuggestions.isNotEmpty()) {
                    TextButton(onClick = {
                        vm.setBocInvestmentLinkAccepted(!plan.investmentLinkAccepted)
                    }) {
                        Text(if (plan.investmentLinkAccepted) "取消关联（已接受建议）"
                        else "接受关联建议（到期行关联对应买入行）")
                    }
                }
            }
            // 第 195 批：成本池推演卡（只读）。年份倒序中间态明确标暂定值。
            if (plan.poolSummary.isNotEmpty()) {
                Text("投资成本池", style = MaterialTheme.typography.labelSmall)
                plan.poolSummary.forEach { c ->
                    Text("· " + c, style = MaterialTheme.typography.labelSmall,
                        color = if (c.startsWith("⚠️")) LedgerColors.ExpenseRed
                                else LedgerColors.Neutral)
                }
            }
            if (plan.investmentEnabled && plan.investmentAccountIds.isNotEmpty()) {
                TextButton(onClick = { vm.setBocInvestmentEnabled(false) }) {
                    Text("取消全部投资标记（按普通收支导入）")
                }
            } else if (!plan.investmentEnabled) {
                TextButton(onClick = { vm.setBocInvestmentEnabled(true) }) {
                    Text("恢复投资标记识别")
                }
            }
            Text(
                "每行可改类型 / 取消标记 / 标最终结算；改动会重算期初与三道自检。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
            )
                }
                // 第 193 批：待人工确认的每一笔直接列出来，不再只给一句「见下方」。
                ManualConfirmList(plan)
            }
            items(plan.rows.indices.toList(), key = { it }) { i ->
                BocPreviewRow(vm, plan, i)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = { vm.cancelBocImport() }, modifier = Modifier.weight(1f)) {
                Text("取消")
            }
            Button(onClick = { vm.confirmBocImport() }, modifier = Modifier.weight(1f)) {
                Text("确认导入")
            }
        }
    }
}

/**
 * 第 193 批：把 `manualReasons` 真正列出来（行号 / 日期 / 金额 / 交易名称 / 原因），
 * 默认展开可收起；只作只读说明，MUST NOT 在这里写任何识别状态或类型覆盖。
 */
@Composable
private fun ManualConfirmList(plan: BocImportPlan) {
    val entries = plan.manualReasons.entries.sortedBy { it.key }
    if (entries.isEmpty()) return
    var expanded by remember { mutableStateOf(true) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(LedgerColors.CardSurface).padding(10.dp)
    ) {
        TextButton(onClick = { expanded = !expanded }) {
            Text("待人工确认 " + entries.size + " 笔（不自动判、不整批拒）" +
                if (expanded) " ▴" else " ▾")
        }
        if (expanded) {
            entries.forEach { (i, why) ->
                val r = plan.rows.getOrNull(i) ?: return@forEach
                Text(
                    "#" + (i + 2) + " · " + r.date + " · " + r.amountYuan + " 元 · " +
                        r.description.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "原因：" + why,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                "上表是「未自动标记」的行；逐行列表里每笔状态也单独标出，可点「改类型 / 标记」人工指定。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
            )
        }
    }
}

@Composable
private fun BocPreviewRow(vm: SettingsViewModel, plan: BocImportPlan, i: Int) {
    val r = plan.rows[i]
    val accId = plan.investmentAccountIds[i]
    val accName = plan.accounts.firstOrNull { it.id == accId }
        ?.let { accountBaseLabel(it) } ?: accId?.toString()
    val reason = plan.manualReasons[i]
    val ov = plan.rowOverrides[i]
    val amount = BocInvestmentHints.centsOf(r.amountYuan)
    var typeMenu by remember { mutableStateOf(false) }
    // 第 193 批：每笔当前识别状态 MUST 一眼可见，且「改类型 / 标记」入口显示当前态。
    val statusLabel = when {
        i in plan.skipRowIndexes -> "已设跳过（候选重复）"
        accId != null && ov?.type == "INVESTMENT" -> "✓ 已人工标记为投资 → " + accName
        accId != null -> "✓ 已自动识别为投资 → " + accName
        reason != null -> "⚠ 待人工确认"
        ov?.type != null -> "已改类型：" + ov.type
        else -> "普通收支行"
    }
    val shortStatus = when {
        accId != null && ov?.type == "INVESTMENT" -> "人工标记投资"
        accId != null -> "自动识别投资"
        reason != null -> "待人工确认"
        ov?.type != null -> "已改 " + ov.type
        else -> "普通收支"
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(LedgerColors.CardSurface).padding(10.dp)
    ) {
        Text(
            "#" + (i + 2) + " " + r.date + " · " + r.amountYuan + " 元 · " +
                (if (r.type == "EXPENSE") "支出方向" else "收入方向"),
            style = MaterialTheme.typography.bodyMedium
        )
        Text("交易名称：" + r.description.ifBlank { "—" },
            style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
        Text("对方：" + r.counterparty.ifBlank { "—" },
            style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.bodySmall,
            color = if (accId != null) MaterialTheme.colorScheme.primary
                    else if (reason != null) LedgerColors.ExpenseRed else LedgerColors.Neutral
        )
        // 第 195 批：展示的是成本池推演值（只读），不是写入值；写入值恒为安全默认。
        if (accId != null) {
            val pp = plan.poolRowPrincipals[i]
            val settle = i in plan.poolRowSettlements
            if (pp != null) {
                val g = amount - pp
                Text("推演：" + (if (settle) "最终结算" else "部分取回") +
                    " · 本金 " + Cents(pp).toYuanString() + " 元 · 损益 " +
                    (if (g >= 0) "+" else "-") + Cents(kotlin.math.abs(g)).toYuanString() + " 元" +
                    "（导入后由重算确定）",
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
            }
        }
        if (reason != null) {
            Text("原因：" + reason,
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box {
                TextButton(onClick = { typeMenu = true }) {
                    Text("改类型 / 标记（当前：" + shortStatus + "）")
                }
                DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                    DropdownMenuItem(text = { Text("当前状态：" + statusLabel) },
                        onClick = {}, enabled = false)
                    DropdownMenuItem(text = { Text("沿用自动识别") },
                        onClick = { vm.setBocRowOverride(i, null); typeMenu = false })
                    plan.accounts.filter {
                        !it.isArchived &&
                            it.type == com.zwz.offlineledger.data.model.AccountType.INVESTMENT
                    }.forEach { a ->
                        DropdownMenuItem(text = { Text("标记为投资 → " + accountBaseLabel(a)) },
                            onClick = {
                                vm.setBocRowOverride(i, BocRowOverride("INVESTMENT", a.id))
                                typeMenu = false
                            })
                    }
                    listOf("EXPENSE", "INCOME").forEach { t ->
                        DropdownMenuItem(text = { Text("取消投资标记（" + t + "）") },
                            onClick = {
                                vm.setBocRowOverride(i, BocRowOverride(t))
                                typeMenu = false
                            })
                    }
                }
            }
            // 第 195 批：互链不再参与本金推算；逐行给「部分取回 / 最终结算」显式覆盖。
            if (accId != null) {
                val cur = ov?.finalSettlement
                val auto = i in plan.poolRowSettlements
                TextButton(onClick = {
                    val next = !(cur ?: auto)
                    vm.setBocRowOverride(i,
                        (plan.rowOverrides[i] ?: BocRowOverride()).copy(finalSettlement = next))
                }) {
                    Text(when {
                        cur == true -> "最终结算（人工）· 点改回自动"
                        cur == false -> "部分取回（人工）· 点改回自动"
                        else -> "结算判定：自动（" + (if (auto) "最终结算" else "部分取回") + "）· 点覆盖"
                    })
                }
                if (cur != null) {
                    TextButton(onClick = {
                        vm.setBocRowOverride(i,
                            (plan.rowOverrides[i] ?: BocRowOverride()).copy(finalSettlement = null))
                    }) { Text("恢复自动判定") }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
