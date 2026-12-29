package com.zwz.offlineledger.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.components.ListDivider

/**
 * 第 176 批：设置页操作结果的**纯展示态**。
 * 只由 SettingsState.message / error 单向派生，不进 ViewModel、不落盘、不进备份。
 * 理由见 openspec/changes/polish-import-result-feedback/design.md。
 */
private data class SettingsResult(
    val ok: Boolean,
    val title: String,
    val summary: String,
    val details: List<String>
)

private fun settingsResultOf(message: String, error: String): SettingsResult? {
    val raw = if (error.isNotBlank()) error else message
    if (raw.isBlank()) return null
    val lines = raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    return SettingsResult(
        ok = error.isBlank(),
        title = if (error.isBlank()) "操作完成" else "账本未改动",
        summary = lines.firstOrNull() ?: raw.trim(),
        details = lines.drop(1)
    )
}

@Composable
private fun SettingsResultDialog(
    result: SettingsResult,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(result.title) },
        text = {
            Column {
                Text(result.summary, style = MaterialTheme.typography.bodySmall)
                if (result.details.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(result.details) { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (result.ok) LedgerColors.Neutral else LedgerColors.ExpenseRed,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } }
    )
}

@Composable
internal fun settingsVm(): SettingsViewModel {
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            SettingsViewModel(
                ep.ledgerRepository(), ep.categoryDao(), ep.accountDao(),
                ep.recordDao(), LedgerPrefs(context), ep.recordLinkDao()
            )
        }
    )
    return vm
}

/**
 * 第 12 批：可选 onAdd 让管理类二级页把「新增」固定在 TopBar，
 * 不随列表条目增多而下移。其余 6 个二级页不传该参数，零影响。
 */
@Composable
fun SettingsPageTopBar(
    title: String,
    onBack: () -> Unit,
    onAdd: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "返回")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        if (onAdd != null) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "新增")
            }
        }
    }
}

/**
 * 第 182 批：组内不再逐卡画等权横线（原来每张卡一条 1dp 线，组内组界同权重，
 * 「导出加密备份 + 从文件恢复」「导出全量 CSV 包 + 从全量 CSV 包重建」看不出成组）。
 * `boundary = true` 时由全站单一来源 `ListDivider(strong = true)` 画语义组界粗线；
 * 组内靠卡片自身 14dp 纵向 padding 维持节奏，MUST NOT 再加标题或三级菜单。
 */
@Composable
fun SettingGroupCard(
    title: String,
    summary: String,
    boundary: Boolean = false,
    onClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = LedgerColors.Neutral
            )
        }
        if (boundary) {
            ListDivider(strong = true)
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// --------------------------------------------------------------- 数据与备份
@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit,
    onOpenFirefly: () -> Unit = {},
    onOpenSnapshots: () -> Unit = {},
    // 第 96 批：回收站从旧「账本」页迁进「数据与备份」，语义是「管已删数据」。
    onOpenTrash: () -> Unit = {},
    // 第 97 批：导入后的对方名称清洗，同属数据域。
    onOpenCounterpartyCleanup: () -> Unit = {}
) {
    val context = LocalContext.current
    val vm = settingsVm()
    val state by vm.state.collectAsState()

    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var passwordMode by remember { mutableStateOf<PasswordMode?>(null) }
    var showCsvHelp by remember { mutableStateOf(false) }
    // 第 170 批：中行流水导入预览的分类下拉开关（0 关 / 1 支出 / 2 收入）。
    var bocCatMenu by remember { mutableStateOf(0) }
    // 第 176 批：结果态只在 composition 里，关闭 / 重开 MUST NOT 触发写库。
    // 第 177 批修正：message / error 是「一次性事件」而非粘性状态。
    //   ① 把 state.busy 纳入 key —— busy 落 false 时必重启，兜住「busy=true 期间
    //      结果已写入但被 !busy 守卫吃掉、之后 key 不再变」的死角；
    //   ② 消费后调 vm.consumeFeedback() 清空事件 —— 连续两份结果文案完全相同时
    //      也能各弹一次（上一版 key 相同就不重启，表现为「必须退出重进」）；
    //      退出页面重进也不会把上次的旧结果重放一遍。
    //   结果内容缓存在 result（composition 内），「最近结果」单行摘要照常回看。
    var result by remember { mutableStateOf<SettingsResult?>(null) }
    var showResult by remember { mutableStateOf(false) }
    LaunchedEffect(state.busy, state.message, state.error) {
        val next = settingsResultOf(state.message, state.error)
        if (next != null && !state.busy) {
            result = next
            showResult = true
            vm.consumeFeedback()
        }
    }

    // 第 143 批：导出 / 恢复回到单文件容器，CreateDocument / OpenDocument
    // 不再进系统目录树，逐层退摩擦与「目录里多份选哪份」一并消失。
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            // 第 206 批：导出目录作为下次「从文件恢复 / 导入中行流水」的起步位置。
            com.zwz.offlineledger.core.prefs.DocumentDirPrefs
                .remember(context, uri, true)
            pendingUri = uri
            passwordMode = PasswordMode.EXPORT
        }
    }
    // 第 206 批：恢复文件也落到上次目录，不再每次从系统选择器根起步。
    val importLauncher = rememberLauncherForActivityResult(
        OpenDocumentWithInitial()
    ) { uri ->
        if (uri != null) {
            com.zwz.offlineledger.core.prefs.DocumentDirPrefs
                .remember(context, uri, false)
            pendingUri = uri
            passwordMode = PasswordMode.IMPORT
        }
    }
    val csvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.readCsvPlan(context, uri) }
    // 第 170 批：只吃使用者本机离线转出的 UTF-8 文本，不读加密 PDF。
    val bocImportLauncher = rememberLauncherForActivityResult(
        OpenDocumentWithInitial()
    ) { uri -> if (uri != null) {
        com.zwz.offlineledger.core.prefs.DocumentDirPrefs
            .remember(context, uri, false)
        vm.readBocPlan(context, uri)
    } }
    // 第 142 批：全量 CSV 包也是单文件 ZIP，同样不进目录树。
    val fullCsvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> if (uri != null) vm.exportFullCsvTo(context, uri) }
    val fullCsvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.readFullCsvPlan(context, uri) }

    // 第 189 批：两级整页让位。进入任一层账本零改动，原 AlertDialog 汇总框不再出现。
    if (state.bocEntry) {
        BocImportEntryScreen(
            state = state, vm = vm,
            onPickFile = {
                bocImportLauncher.launch(
                    OpenDocSpec(
                        arrayOf("text/csv", "text/plain", "*/*"),
                        com.zwz.offlineledger.core.prefs.DocumentDirPrefs
                            .initialUri(context)
                    )
                )
            },
            onBack = { vm.closeBocEntry() }
        )
        return
    }
    val bocPlan = state.boc
    if (bocPlan != null) {
        BocImportPreviewScreen(vm, bocPlan, state)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        SettingsPageTopBar("数据与备份", onBack)
        Text(
            text = "数据只写在本机；选文件夹后可放加密备份与可选图标包。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
        // 第 137 批：全部行式卡片；不加组标题（第 96 批口径）。
        // 第 182 批：按语义归四段（备份与恢复 / CSV 包 / 明文与第三方导入 /
        // 已删数据与维护），段间由 ListDivider(strong = true) 画组界粗线，组内不再画线。
        // 行式顺带治两处老毛病：短文案居中留白、长文案 maxLines=1 被截。
        // 备份与恢复
        SettingGroupCard("导出加密备份", "选文件 → 设置口令 → 写入单个 .olbk") {
            if (!state.busy) exportLauncher.launch("offline-ledger-backup.olbk")
        }
        SettingGroupCard("从文件恢复", "点一份备份 → 覆盖前二次确认") {
            if (!state.busy) importLauncher.launch(
                OpenDocSpec(
                    arrayOf("application/octet-stream", "application/zip", "*/*"),
                    com.zwz.offlineledger.core.prefs.DocumentDirPrefs
                        .initialUri(context)
                )
            )
        }
        // 第 206 批：把「上次」摆到明处，可清除；权限失效自动回退到根起步。
        var dirTick by remember { mutableStateOf(0) }
        val dirLabel = com.zwz.offlineledger.core.prefs.DocumentDirPrefs
            .label(context)
        if (dirLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "上次：" + dirLabel + "（" + dirTick.toString() + "）",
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
        SettingGroupCard("自动快照与恢复", "每日 0 点自动快照 · 保留最近 7 份") {
            onOpenSnapshots()
        }
        // 第 143 批：一个开关管三类导出（加密备份 / 自动快照 / 全量 CSV 包）。
        SettingSwitchRow(
            label = "导出时包含自定义图标",
            checked = state.includeIcons,
            onChange = { vm.setIncludeIcons(it) }
        )
        // 第 182 批：段 1「备份与恢复（含图标开关）」结束，画组界粗线。
        ListDivider(strong = true)
        SettingGroupCard("导出全量 CSV 包", "单文件明文 ZIP · 账户 / 分类 / 流水 / 模板 / 预算") {
            if (!state.busy) fullCsvExportLauncher.launch(
                "offline-ledger-full" + ".ledgercsv.zip"
            )
        }
        SettingGroupCard("从全量 CSV 包重建", "按需新建体系 · 覆盖前二次确认 · 规则不迁移",
            boundary = true) {
            if (!state.busy) fullCsvImportLauncher.launch(arrayOf("application/zip", "*/*"))
        }
        // 明文与第三方导入
        SettingGroupCard("导入账单", "支付宝 / 微信 / 银行等第三方账单") {
            if (!state.busy) csvImportLauncher.launch(arrayOf("text/csv", "text/plain", "*/*"))
        }
        SettingGroupCard(
            "导入中行流水",
            "选目标账户 / 看识别配置 → 选文件 → 逐行预览后确认"
        ) {
            if (!state.busy) vm.openBocEntry()
        }
        SettingGroupCard(
            "识别内部转账",
            "两卡流水都导完后扫描 · 强命中自动配 · 配对不改期初与余额"
        ) {
            if (!state.busy) vm.scanBocTransfers()
        }
        // 第 195 批：账户级成本池重算（幂等）；早期批次写坏的本金靠它收敛。
        SettingGroupCard(
            "重算投资本金",
            "按全库成本池重新推导 INVESTMENT 行本金 · 覆盖旧错误本金 · 不动金额 · 可重复执行"
        ) {
            if (!state.busy) vm.recomputeInvestmentPrincipals()
        }
        SettingGroupCard("导入 Firefly III", "Firefly III 导出 CSV · 分类与账户映射",
            boundary = true) {
            onOpenFirefly()
        }
        // 已删数据与维护
        SettingGroupCard("回收站", "恢复或彻底删除已删除流水") { onOpenTrash() }
        SettingGroupCard(
            "对方名称补全",
            "把 Firefly 时期手输的片段一次性改成收款方全称"
        ) { onOpenCounterpartyCleanup() }
        SettingGroupCard("账本健康自检", "孤儿流水 / 分类一致性 / 调整记录") {
            if (!state.busy) vm.runHealthCheck()
        }
        if (state.healthText.isNotBlank()) {
            Text(
                text = state.healthText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // 第 137 批：原来 6 句连写 + 展开 300 字，压成短行，信息一条不删。
        Text(
            text = "· .olbk 单文件：数据密文 + 可选明文图标条目，图标可关或手工删\n" +
                "· 全量 CSV 包可清库重建：不带 id，新库主表 id 从 1 连续\n" +
                "· 全量包不含规则 / 回收站 / 分期计划 / 偏好\n" +
                "· 导入账单仅吃第三方账单；旧 16 列 CSV 不再提供回灌\n" +
                "· 中行流水：先在本机离线转成文本，App 不读加密 PDF、不收查看密码\n" +
                "· 三类导出都受上方图标开关控制，文件均不上传",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        TextButton(onClick = { showCsvHelp = !showCsvHelp }) {
            Text(if (showCsvHelp) "收起导入字段说明" else "查看导入字段说明与示例")
        }
        if (showCsvHelp) {
            Text(
                text = "首行表头，逗号或制表符分隔，列顺序固定：\n" +
                    "date 日期 YYYY-MM-DD（必填）· type EXPENSE/INCOME（必填）\n" +
                    "amount 元（必填）· account 账户名需完全一致（必填）\n" +
                    "categoryRoot 一级 · category 二级 · note 备注（可选）\n" +
                    "currencyCode CNY/HKD/USD · counterparty 对方（可选）\n" +
                    "importSource 来源 · sourceId 稳定流水号（可选）\n" +
                    "示例：2026-11-15,EXPENSE,38.50,中国银行7375,餐饮,正餐,午餐,CNY,超市,,\n" +
                    "导入前整体校验，任何一行不合法都不写入。\n" +
                    "手工记录与第三方账单按「金额 + 账户 + ±1 天」给疑似匹配，逐笔确认。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
        // 第 176 批：长结果改走统一对话框，页内只留一行回看入口，不撑高滚动列。
        result?.let { r ->
            Text(
                text = "最近结果：" + r.summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (r.ok) LedgerColors.Neutral else LedgerColors.ExpenseRed,
                maxLines = 1,
                modifier = Modifier
                    .clickable { showResult = true }
                    .padding(top = 8.dp)
            )
        }
    }

    if (showResult) {
        result?.let { r -> SettingsResultDialog(r, onDismiss = { showResult = false }) }
    }

    state.fullCsvPendingBytes?.let {
        AlertDialog(
            onDismissRequest = { vm.cancelFullCsvRebuild() },
            title = { Text("从全量 CSV 包重建") },
            text = {
                Column {
                    Text(state.fullCsvSummary)
                    Text(
                        text = "将全量替换现有全部数据，请确认已保留加密备份。" +
                            "重建后主表 id 从 1 连续（预制分类沿用清单固定 id）；" +
                            "规则、回收站、分期计划、偏好与自定义图标不在包内，需手工补。" +
                            "失败会整体回滚，账本不变。",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmFullCsvRebuild(context) }) { Text("确认重建") }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelFullCsvRebuild() }) { Text("取消") }
            }
        )
    }

    state.csvPlan?.let { plan ->
        val willWrite = plan.rows.size - plan.skipRowIndexes.size
        AlertDialog(
            onDismissRequest = { vm.cancelCsvImport() },
            title = { Text("导入账单") },
            text = {
                Column {
                    Text(
                        "共 " + plan.rows.size + " 条，确认写入 " + willWrite +
                            " 条；重复项自动跳过。"
                    )
                    if (plan.candidates.isNotEmpty()) {
                        Text(
                            text = "疑似匹配 " + plan.candidates.size +
                                " 项（金额 + 账户 + ±1 天）。默认勾选＝跳过该行，" +
                                "取消勾选＝仍导入；不会自动合并或删除已有流水。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                            items(plan.candidates) { c ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = c.rowIndex in plan.skipRowIndexes,
                                        onCheckedChange = {
                                            vm.toggleCsvCandidate(c.rowIndex)
                                        }
                                    )
                                    Text(
                                        text = "第 " + (c.rowIndex + 2) + " 行 → 已有 " +
                                            formatCents(c.amountCents) + " 元 · " +
                                            c.localDate + " · " + c.existingNote.take(14),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "确认后一次性写入；失败会整体回滚，账本不变。",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmCsvImport() }) { Text("确认写入") }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelCsvImport() }) { Text("取消") }
            }
        )
    }

    state.boc?.let { plan ->
        val willWrite = plan.rows.size - plan.skipRowIndexes.size
        AlertDialog(
            onDismissRequest = { vm.cancelBocImport() },
            title = { Text("导入中行流水") },
            text = {
                Column {
                    Text("共 " + plan.rows.size + " 行，确认写入 " + willWrite + " 行。")
                    Text(
                        text = "当前期初 " + formatCents(plan.currentInitialCents) +
                            " 元 · 起算日 " + (plan.currentInitialDate ?: "未指定") +
                            " · 净变动 Δ " + formatCents(plan.deltaCents) + " 元",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "新期初 B₀ " + formatCents(plan.b0Cents) +
                            " 元 · 新起算日 " + plan.d0,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "三道自检（任一失败整批拒绝）：",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    plan.checks.forEach { c ->
                        Text(
                            text = "· " + c,
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                    Text(
                        text = "· 起点：B₀ 与首行反推的交易前余额一致",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral
                    )
                    if (plan.hasAnchor) {
                        Text(
                            text = "⚠ 该账户有对账锚点：已对账余额将随起点前移变化，" +
                                "不自动生成校准记录。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.ExpenseRed,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Text(
                        text = "目标账户（点选后重算 B₀）：" + plan.accountLabel,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Column {
                        plan.accounts.forEach { a ->
                            TextButton(onClick = { vm.selectBocAccount(a.id) }) {
                                Text(
                                    text = (if (a.id == plan.accountId) "● " else "○ ") +
                                        a.name +
                                        (a.cardLast4?.takeIf { it.isNotBlank() }
                                            ?.let { "(" + it + ")" } ?: ""),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("分类：", style = MaterialTheme.typography.labelSmall)
                        Box {
                            TextButton(onClick = { bocCatMenu = 1 }) {
                                Text("支出→" + plan.expenseRoot, maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = bocCatMenu == 1,
                                onDismissRequest = { bocCatMenu = 0 }
                            ) {
                                plan.expenseRoots.forEach { n ->
                                    DropdownMenuItem(
                                        text = { Text(n) },
                                        onClick = {
                                            vm.setBocRoot(RecordType.EXPENSE, n)
                                            bocCatMenu = 0
                                        }
                                    )
                                }
                            }
                        }
                        Box {
                            TextButton(onClick = { bocCatMenu = 2 }) {
                                Text("收入→" + plan.incomeRoot, maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = bocCatMenu == 2,
                                onDismissRequest = { bocCatMenu = 0 }
                            ) {
                                plan.incomeRoots.forEach { n ->
                                    DropdownMenuItem(
                                        text = { Text(n) },
                                        onClick = {
                                            vm.setBocRoot(RecordType.INCOME, n)
                                            bocCatMenu = 0
                                        }
                                    )
                                }
                            }
                        }
                    }
                    // 第 185 批：只读分类命中汇总，不做逐行下拉；
                    // 切换默认根只影响未命中行，命中行保持银行关键词建议。
                    Text(
                        text = "分类命中汇总（按银行关键词）：",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    plan.categorySummary.forEach { c ->
                        Text(
                            text = "· " + c,
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                    // 第 186 批：投资行三列汇总 + 整体取消标记；确认前账本零改动。
                    if (plan.investmentSummary.isNotEmpty()) {
                        Text(
                            text = "投资行识别（银行金额 / 本金 / 派生损益）：",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        plan.investmentSummary.forEach { c ->
                            Text(
                                text = "· " + c,
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        if (plan.investmentEnabled && plan.investmentAccountIds.isNotEmpty()) {
                            TextButton(onClick = { vm.setBocInvestmentEnabled(false) }) {
                                Text("取消投资标记（按普通收支导入）")
                            }
                        }
                    }
                    // 第 188 批：定期互链候选只给建议，人工点确认才写库。
                    if (plan.investmentLinkSummary.isNotEmpty()) {
                        Text(
                            text = "定期一一关联：",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        plan.investmentLinkSummary.forEach { c ->
                            Text(
                                text = "· " + c,
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        if (plan.investmentLinkSuggestions.isNotEmpty()) {
                            TextButton(onClick = { vm.setBocInvestmentLinkAccepted(!plan.investmentLinkAccepted) }) {
                                Text(
                                    if (plan.investmentLinkAccepted) "取消关联（已接受建议）"
                                    else "接受关联建议（到期行关联对应买入行）"
                                )
                            }
                        }
                    }
                    if (plan.candidates.isNotEmpty()) {
                        Text(
                            text = "疑似匹配 " + plan.candidates.size +
                                " 项（金额 + 账户 + ±1 天）。默认勾选＝跳过该行，" +
                                "取消勾选＝仍导入；不会自动合并或删除已有流水。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
                            items(plan.candidates) { c ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = c.rowIndex in plan.skipRowIndexes,
                                        onCheckedChange = { vm.toggleBocCandidate(c.rowIndex) }
                                    )
                                    Text(
                                        text = "第 " + (c.rowIndex + 2) + " 行 → 已有 " +
                                            formatCents(c.amountCents) + " 元 · " +
                                            c.localDate + " · " + c.existingNote.take(14),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    if (plan.notices.isNotEmpty()) {
                        Text(
                            text = "已跳过 " + plan.notices.size + " 行非数据内容（页眉 / 重复表头 / END）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                    Text(
                        text = "确认后单事务写入：期初、起算日与流水同时提交，" +
                            "失败整体回滚；取消则账本零改动。",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmBocImport() }) { Text("确认导入") }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelBocImport() }) { Text("取消") }
            }
        )
    }

    state.bocTransfer?.let { plan ->
        val scan = plan.scan
        val all = scan.auto + scan.manual
        AlertDialog(
            onDismissRequest = { vm.cancelBocTransfers() },
            title = { Text("识别内部转账") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "自动 " + scan.auto.size + " 对 · 待确认 " + scan.manual.size +
                            " 对 · 缺对手流水 " + scan.missingCounterpart + " 笔"
                    )
                    Text(
                        text = "已扫描 BOC 普通收支 " + scan.scanned +
                            " 条（跨文件、跨年份、可重跑，不按导入批次）",
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (scan.missingCounterpart > 0 && scan.auto.isEmpty() && scan.manual.isEmpty()) {
                        Text(
                            text = "对手账户流水尚未导入：当前不配、不改写、不删。" +
                                "只导一个账户时把单侧改成转账会让对手账户余额多算一笔。" +
                                "导入对手卡流水后可重跑本入口。",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    Text(
                        text = "配对不改期初、不改余额、不动对账锚点，只把两笔收敛成一笔" +
                            "（另一笔进回收站，可恢复）。",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    all.forEach { pair ->
                        val key = "${pair.keepId}|${pair.removeId}"
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = key in plan.checked,
                                onCheckedChange = { vm.toggleBocTransfer(key) }
                            )
                            Text(
                                text = formatCents(pair.amountCents) + " 元 · " +
                                    (plan.accountNames[pair.fromAccountId] ?: "?") + " → " +
                                    (plan.accountNames[pair.toAccountId] ?: "?") +
                                    " · " + pair.expenseDate + "/" + pair.incomeDate +
                                    " · 卡尾4 " + (pair.cardTail4.ifBlank { "未命中" }) +
                                    " · " + (if (pair.strong) "自动" else "待确认"),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmBocTransfers() }) {
                    Text("确认配对(" + plan.checked.size + ")")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelBocTransfers() }) { Text("取消") }
            }
        )
    }

    passwordMode?.let { mode ->
        BackupPasswordDialog(
            mode = mode,
            initialPassphrase = com.zwz.offlineledger.backup.snapshot
                .SnapshotPrefs.loadPassphrase(context),
            onDismiss = {
                passwordMode = null; pendingUri = null
            },
            onConfirm = { pass, rememberOnDevice ->
                val uri = pendingUri
                if (uri != null) {
                    if (rememberOnDevice) {
                        com.zwz.offlineledger.backup.snapshot
                            .SnapshotPrefs.savePassphrase(context, pass)
                    }
                    if (mode == PasswordMode.EXPORT) vm.exportTo(context, uri, pass)
                    else vm.importFrom(context, uri, pass)
                }
                passwordMode = null
                pendingUri = null
            }
        )
    }
}

// --------------------------------------------------------------- 安全
@Composable
fun SecuritySettingsScreen(onBack: () -> Unit) {
    val vm = settingsVm()
    val state by vm.state.collectAsState()
    var pinInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        SettingsPageTopBar("安全", onBack)
        SettingSwitchRow("应用锁（冷启动与后台恢复）", state.appLockEnabled) {
            vm.setAppLock(it)
        }
        Text(
            text = "开启前必须先设置 PIN；生物识别不可用时用 PIN 解锁。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it.filter(Char::isDigit) },
                label = { Text(if (state.hasPin) "重设 PIN（4-12 位数字）" else "设置 PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = {
                if (pinInput.isNotBlank()) {
                    vm.setPin(pinInput)
                    pinInput = ""
                }
            }) { Text("保存") }
        }
        if (state.hasPin) {
            TextButton(onClick = { vm.clearPin() }) {
                Text("清除 PIN（同时关闭应用锁）", color = LedgerColors.ExpenseRed)
            }
        }
        SettingSwitchRow("最近任务防泄露（FLAG_SECURE）", state.flagSecure) {
            vm.setFlagSecure(it)
        }
        Text(
            text = "PIN 为加盐摘要，用于防瞥视与丢机随手翻，不是强认证；" +
                "数据库口令由 Android Keystore 独立保管。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
    }
}

// --------------------------------------------------------------- 偏好
@Composable
fun PreferenceSettingsScreen(onBack: () -> Unit) {
    val vm = settingsVm()
    val state by vm.state.collectAsState()
    var thresholdInput by remember { mutableStateOf(state.thresholdYuan) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var accountExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        SettingsPageTopBar("偏好", onBack)
        OutlinedTextField(
            value = thresholdInput,
            onValueChange = { thresholdInput = it; vm.setThresholdYuan(it) },
            placeholder = { Text("余额调整尾差阈值（元，默认 1.00）") },
            textStyle = MaterialTheme.typography.bodyMedium,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        SettingSwitchRow("支出 / 收入配色反转", state.reverseColors) {
            vm.setReverseColors(it)
        }
        SettingSwitchRow("隐藏金额（公共场合翻账，只遮显示）", state.hideAmounts) {
            vm.setHideAmounts(it)
        }
        Text(
            text = "开启后统计 / 明细 / 资产页的金额显示为 ****，数据本身不变，也不会写进备份。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        Text(
            text = "默认币种（只影响之后新建的账户）",
            style = MaterialTheme.typography.labelMedium
        )
        Box {
            TextButton(onClick = { currencyExpanded = true }) {
                Text(state.defaultCurrency, style = MaterialTheme.typography.titleMedium)
            }
            DropdownMenu(
                expanded = currencyExpanded,
                onDismissRequest = { currencyExpanded = false }
            ) {
                LedgerCurrency.SUPPORTED.forEach { code ->
                    DropdownMenuItem(
                        text = { Text(code) },
                        onClick = { vm.setDefaultCurrency(code); currencyExpanded = false }
                    )
                }
            }
        }
        Button(onClick = { vm.applyCurrencyToAll() }, modifier = Modifier.fillMaxWidth()) {
            Text("把现有账户与流水统一为 ${state.defaultCurrency}")
        }
        Text(
            text = "统一币种只改标签、不改金额；不会自动执行，需你点上面的按钮。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        Text(
            text = "默认账户（记一笔与模板未指定账户时使用）",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 12.dp)
        )
        val chosenAccount = state.accounts.firstOrNull { it.id == state.defaultAccountId }
        Box {
            TextButton(onClick = { accountExpanded = true }) {
                Text(
                    // 第 62 批：默认账户显示名带卡号。
                    chosenAccount?.let { accountBaseLabel(it) } ?: "未设置",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            DropdownMenu(
                expanded = accountExpanded,
                onDismissRequest = { accountExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("未设置（自动取第一个常用账户）") },
                    onClick = { vm.setDefaultAccountId(0L); accountExpanded = false }
                )
                state.accounts.filter { !it.isArchived }.forEach { a ->
                    DropdownMenuItem(
                        text = { Text(accountBaseLabel(a) + " · " + a.currencyCode) },
                        onClick = { vm.setDefaultAccountId(a.id); accountExpanded = false }
                    )
                }
            }
        }
        Text(
            text = "模板里的账户可以留空；记账时会用这里选的默认账户补上。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
    }
}

// --------------------------------------------------------------- 记账配置
/**
 * 第 96 批：旧「账本」是个筐，把分类 / 模板 / 预算 / 回收站 / 健康自检
 * 混在一起，而标签 / 规则却和它平级挂在设置一级菜单——同类东西两个层级。
 *
 * 现在这一页平铺「怎么记一笔」的五项元数据，不加小节标题：
 * 分类 / 标签 / 模板与周期 / 规则 / 预算。
 * 回收站与健康自检已迁进 BackupSettingsScreen（数据域）。
 * 第 111 批：末尾加第六项「账户图标」——低频调整的账户显示配置，
 * 按使用者意见收进本页；它与前五项不严格同类，张力见 design。
 * 第 121 批：在「分类管理」下方加第七项「补充预制分类」——
 * 它是分类元数据的补充动作，不是数据进出，MUST NOT 放进「数据与备份」。
 *
 * route 字符串 `ledger` 保持不变，避免动 NavHost；本页不再需要 settingsVm()。
 */
@Composable
fun RecordConfigSettingsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        SettingsPageTopBar("记账配置", onBack)
        Text(
            text = "这些都是「怎么记一笔」的配置，低频调整；" +
                "分类一笔一个，标签一笔多个，模板与周期规则决定预填内容。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
        SettingGroupCard("分类管理", "两级 · 新增 / 改名 / 排序 / 归档") {
            onOpen("categories")
        }
        SettingGroupCard(
            "补充预制分类",
            "按 id 检查缺失 · 逐条勾选后补入 · 不覆盖已有分类"
        ) { onOpen("preset-sync") }
        SettingGroupCard("标签管理", "多标签 / 改名 / 归档 · 分类一笔一个，标签一笔多个") {
            onOpen("tags")
        }
        SettingGroupCard("模板与周期记账", "模板 / 规则 · 新增 / 归档 / 启用") {
            onOpen("templates")
        }
        SettingGroupCard("规则列表", "保存的规则 / 编辑 / 应用到历史 / 一键撤销") {
            onOpen("bulk")
        }
        SettingGroupCard("预算管理", "总预算 / 一级 / 二级 · 新增 / 归档") {
            onOpen("budgets")
        }
        SettingGroupCard(
            "账户图标",
            "本机导入图标 · 查看引用 / 清理未使用 · 预制 26 个随 APK 内置"
        ) { onOpen("account-icons") }
    }
}
