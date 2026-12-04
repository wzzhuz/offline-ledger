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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.backup.folder.BackupFolderPrefs
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors
import com.zwz.offlineledger.ui.components.formatCents

@Composable
internal fun settingsVm(): SettingsViewModel {
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            SettingsViewModel(
                ep.ledgerRepository(), ep.categoryDao(), ep.accountDao(),
                ep.recordDao(), LedgerPrefs(context)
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

@Composable
fun SettingGroupCard(title: String, summary: String, onClick: () -> Unit) {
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LedgerColors.Neutral.copy(alpha = 0.12f))
        )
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
    // 第 138 批：记住上次目录，下次直接落到那一层 / 完全跳过系统选择器。
    var lastFolder by remember { mutableStateOf(BackupFolderPrefs.current(context)) }
    val folderStale = BackupFolderPrefs.stale(context)

    // 第 134 批 P2-B：改「选目录」。主备份仍是单文件，但同目录要能放可选的
    // 明文图标伴随包；单文件 Uri 拿不到兄弟文件枚举权限，无法自动扫描。
    // 第 138 批：launch 传 initialUri（EXTRA_INITIAL_URI），直接落到上次那层；
    // 选完调用 save() 持久化读写权限。系统 DocumentsUI 里返回键逐层退是
    // 原生行为，App 改不了，只能减少「进系统选择器」的次数。
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            BackupFolderPrefs.save(context, uri)
            lastFolder = BackupFolderPrefs.current(context)
            pendingUri = uri
            passwordMode = PasswordMode.EXPORT
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            BackupFolderPrefs.save(context, uri)
            lastFolder = BackupFolderPrefs.current(context)
            pendingUri = uri
            // 第 135 批：先列目录里的备份，不再静默挑一份。
            vm.scanBackups(context, uri)
        }
    }
    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) vm.exportCsvTo(context, uri) }
    val csvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.readCsvPlan(context, uri) }
    val csvRebuildLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.readCsvPlan(context, uri, rebuild = true) }
    // 第 142 批：全量 CSV 包是单文件 ZIP，走 CreateDocument / OpenDocument，
    // 不进目录树，避开系统 DocumentsUI 逐层退的摩擦。
    val fullCsvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> if (uri != null) vm.exportFullCsvTo(context, uri) }
    val fullCsvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.readFullCsvPlan(context, uri) }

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
        // 第 137 批：按语义归三段，全部行式卡片；不加组标题（第 96 批口径）。
        // 行式顺带治两处老毛病：短文案居中留白、长文案 maxLines=1 被截。
        // 备份与恢复
        if (folderStale) {
            Text(
                text = "上次目录授权已失效，请点下方入口重新选择文件夹。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
        SettingGroupCard("导出加密备份", "选文件夹 → 设置口令 → 写入 .olbk") {
            if (!state.busy) exportLauncher.launch(BackupFolderPrefs.initialUri(context))
        }
        BackupFolderShortcut(lastFolder, label = "直接用此目录导出",
            onUse = { f -> pendingUri = f.uri; passwordMode = PasswordMode.EXPORT },
            onChange = { f -> exportLauncher.launch(f.uri) })
        SettingGroupCard("从文件夹恢复", "列出目录里的备份供选择 · 覆盖前二次确认") {
            if (!state.busy) importLauncher.launch(BackupFolderPrefs.initialUri(context))
        }
        BackupFolderShortcut(lastFolder, label = "直接用此目录恢复",
            onUse = { f -> pendingUri = f.uri; vm.scanBackups(context, f.uri) },
            onChange = { f -> importLauncher.launch(f.uri) })
        SettingGroupCard("自动快照与恢复", "每日 0 点自动快照 · 保留最近 7 份") {
            onOpenSnapshots()
        }
        // 第 142 批：全量 CSV 包归在「备份与恢复」语义里，与旧 16 列 CSV 明确分开。
        SettingGroupCard("导出全量 CSV 包", "单文件明文 ZIP · 账户 / 分类 / 流水 / 模板 / 预算") {
            if (!state.busy) fullCsvExportLauncher.launch(
                "offline-ledger-full" + ".ledgercsv.zip"
            )
        }
        SettingGroupCard("从全量 CSV 包重建", "按需新建体系 · 覆盖前二次确认 · 规则不迁移") {
            if (!state.busy) fullCsvImportLauncher.launch(arrayOf("application/zip", "*/*"))
        }
        // 明文与第三方导入
        SettingGroupCard("导出 CSV", "明文 11 列 · 供 Excel 核对或回灌") {
            if (!state.busy) csvExportLauncher.launch("offline-ledger.csv")
        }
        SettingGroupCard("导入账单", "支付宝 / 微信 / 银行等第三方账单") {
            if (!state.busy) csvImportLauncher.launch(arrayOf("text/csv", "text/plain", "*/*"))
        }
        SettingGroupCard("从 CSV 重建", "回灌本 App 导出的文件 · 仅支出 / 收入") {
            if (!state.busy) csvRebuildLauncher.launch(arrayOf("text/csv", "text/plain", "*/*"))
        }
        SettingGroupCard("导入 Firefly III", "Firefly III 导出 CSV · 分类与账户映射") {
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
            text = "· .olbk 口令加密；图标包为可选明文，仅含账户图标\n" +
                "· CSV 为明文文件，由你自行保管；应用不会上传任何数据\n" +
                "· 导入账单吃第三方账单；旧 CSV 重建仍需已有同名账户与分类\n" +
                "· 全量 CSV 包可清库重建：不带 id，新库主表 id 从 1 连续\n" +
                "· 全量包不含规则 / 回收站 / 分期计划 / 偏好 / 自定义图标\n" +
                "· 完整换机仍以加密备份或自动快照为准",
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
                    "importSource 来源 · sourceId 稳定流水号（导出必带）\n" +
                    "示例：2026-11-15,EXPENSE,38.50,中国银行7375,餐饮,正餐,午餐,CNY,超市,,\n" +
                    "导入前整体校验，任何一行不合法都不写入；二次重建按唯一键幂等。\n" +
                    "手工记录与第三方账单按「金额 + 账户 + ±1 天」给疑似匹配，逐笔确认。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
        if (state.message.isNotBlank()) {
            Text(text = state.message, style = MaterialTheme.typography.bodySmall)
        }
        if (state.error.isNotBlank()) {
            Text(
                text = state.error,
                color = LedgerColors.ExpenseRed,
                style = MaterialTheme.typography.bodySmall
            )
        }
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
                TextButton(onClick = { vm.confirmFullCsvRebuild() }) { Text("确认重建") }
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
            title = { Text(if (plan.rebuild) "从 CSV 重建" else "导入账单") },
            text = {
                Column {
                    Text(
                        "共 " + plan.rows.size + " 条，确认写入 " + willWrite +
                            " 条；重复项自动跳过。"
                    )
                    if (plan.rebuild) {
                        Text(
                            text = "自有导出文件回灌：需当前库已有同名账户与分类；" +
                                "缺账户 / 分类的行会跳过并在结果里列出，不会整批失败。" +
                                "清库 / 换机请改用「从加密备份恢复」或「自动快照与恢复」。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 6.dp)
                        )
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

    // ---------------------------------------------------------- 第 135 批：备份选择
    state.backupScan?.let { scan ->
        when {
            scan.isEmpty() -> {
                // Q3：0 份时说清「这里只认 .olbk」，并给出去自动快照页的出口。
                AlertDialog(
                    onDismissRequest = { vm.cancelBackupChoice(); pendingUri = null },
                    title = { Text("此文件夹没有备份") },
                    text = {
                        Text(
                            "没有找到 .olbk 备份文件。自动快照是 .ledgerbak，" +
                                "请到「自动快照」页选择恢复。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            vm.cancelBackupChoice(); pendingUri = null; onOpenSnapshots()
                        }) { Text("去自动快照") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            vm.cancelBackupChoice(); pendingUri = null
                        }) { Text("取消") }
                    }
                )
            }
            scan.size >= 2 -> {
                BackupChoiceDialog(
                    candidates = scan,
                    onPick = { name ->
                        vm.pickBackup(name)
                        passwordMode = PasswordMode.IMPORT
                    },
                    onCancel = { vm.cancelBackupChoice(); pendingUri = null }
                )
            }
            else -> {
                // 唯一一份：零打扰直接进密码弹窗，名字已由 scanBackups 确定。
                LaunchedEffect(scan) {
                    vm.clearBackupScan()
                    passwordMode = PasswordMode.IMPORT
                }
            }
        }
    }

    passwordMode?.let { mode ->
        BackupPasswordDialog(
            mode = mode,
            targetName = if (mode == PasswordMode.IMPORT) state.selectedBackupName else null,
            folderLabel = lastFolder?.label,
            initialPassphrase = com.zwz.offlineledger.backup.snapshot
                .SnapshotPrefs.loadPassphrase(context),
            onDismiss = {
                passwordMode = null; pendingUri = null; vm.cancelBackupChoice()
            },
            onConfirm = { pass, rememberOnDevice ->
                val uri = pendingUri
                if (uri != null) {
                    if (rememberOnDevice) {
                        com.zwz.offlineledger.backup.snapshot
                            .SnapshotPrefs.savePassphrase(context, pass)
                    }
                    if (mode == PasswordMode.EXPORT) vm.exportTo(context, uri, pass)
                    else {
                        val name = vm.currentSelectedBackupName()
                        if (name != null) vm.importFrom(context, uri, name, pass)
                    }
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


/**
 * 第 138 批：两张卡下的「上次目录」快捷行。
 *
 * 「直接用」完全不进系统 DocumentsUI：导出直接进口令框，恢复直接扫描 →
 * 清单 / 口令框，全程在 App 内，按一次返回就退出。恢复原本的
 * 「我明白将全量替换」二次确认勾选仍在 BackupPasswordDialog 里，不跳过。
 * 「更换」仍走系统选择器，但以已保存的 Uri 作为 EXTRA_INITIAL_URI，
 * 一打开就在目标目录那一层，放弃最多退 1~2 层。
 */
@Composable
private fun BackupFolderShortcut(
    folder: BackupFolderPrefs.Folder?,
    label: String,
    onUse: (BackupFolderPrefs.Folder) -> Unit,
    onChange: (BackupFolderPrefs.Folder) -> Unit
) {
    if (folder == null) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 2.dp)
    ) {
        Text(
            text = "上次目录：" + folder.label,
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { onUse(folder) }) {
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = { onChange(folder) }) {
            Text("更换", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * 第 135 批：目录里 ≥2 份 .olbk 时的选择清单。
 * 按修改时间倒序（BackupFolderIo 已排好），每行带大小 / 时间 / 是否带图标包；
 * 点选后才进密码弹窗，取消 MUST NOT 触发任何写操作。
 */
@Composable
private fun BackupChoiceDialog(
    candidates: List<com.zwz.offlineledger.backup.folder.BackupFolderIo.BackupCandidate>,
    onPick: (String) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("选择要恢复的备份") },
        text = {
            LazyColumn {
                items(candidates) { c ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(c.name) }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(c.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(
                            com.zwz.offlineledger.backup.folder.BackupFolderIo
                                .describeCandidate(c),
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("取消") } }
    )
}
