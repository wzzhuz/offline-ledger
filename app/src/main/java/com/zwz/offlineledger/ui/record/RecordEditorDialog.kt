package com.zwz.offlineledger.ui.record

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.core.record.FreeTextLimits
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.core.time.YearMonthMath
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.intake.TextIntakeActivity
import com.zwz.offlineledger.ui.assets.AccountIconBox
import com.zwz.offlineledger.ui.components.AccountSelectDialog
import com.zwz.offlineledger.ui.components.accountSecondaryLabel
import com.zwz.offlineledger.ui.assets.AccountIconCatalog
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.components.CategoryIcon
import com.zwz.offlineledger.ui.components.CategorySelectDialog
import com.zwz.offlineledger.ui.components.YearMonthPickerDialog
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 第 122 批紧凑版记一笔：备注与收款方首屏可见、分类收进键盘上方 chip、
 * chips 固定两行、纯数字键盘、日历可选任意日期。「更多」折叠低频开关。
 */
@Composable
fun RecordEditorDialog(
    recordId: Long?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    templateQuickPick: Boolean = true,
    /** 第 91 批：仅虚拟台账录入使用；普通记一笔与自动记账 MUST 保持默认空值。 */
    presetType: RecordType? = null,
    presetTagNames: List<String> = emptyList(),
    presetExcludeFromStats: Boolean = false,
    /** 第 94 批：场景模板给出的默认分类，停用项也可（只校验存在 + type 一致）。 */
    presetCategoryId: Long? = null
) {
    val context = LocalContext.current
    val vm: RecordEditorViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            RecordEditorViewModel(
                ep.recordDao(), ep.accountDao(), ep.categoryDao(),
                ep.ledgerRepository(), LedgerPrefs(context)
            )
        }
    )

    // 第 92 批修订：预填 MUST 作为 load 的参数传进去，在同一个协程内合并。
    // 第 91 批「load() 启动协程 + 外部同步 applyPreset()」会被 load 后续的整体
    // 赋值覆盖，导致台账标签与不计入开关全部丢失。
    LaunchedEffect(recordId, presetTagNames, presetType, presetExcludeFromStats, presetCategoryId) {
        vm.load(recordId, presetType, presetTagNames, presetExcludeFromStats, presetCategoryId)
    }

    val state by vm.state.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val categories by vm.categories.collectAsState()
    val counterparties by vm.counterparties.collectAsState()
    val suggestions by vm.counterpartySuggestions.collectAsState()
    val hidden by vm.hiddenCounterparties.collectAsState()
    /** 第 175 批：长按候选项后待确认隐藏的名字；同一对话框兼作恢复入口。 */
    var hideTarget by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var activeSheet by remember { mutableStateOf<EntrySheet?>(null) }
    var accountTarget by remember { mutableStateOf(0) }
    var partyFocused by remember { mutableStateOf(false) }
    var showAllCategories by remember { mutableStateOf(false) }
    var showTagPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    /** 第 158 批：权益钱包优先抵扣独立全屏页，编辑态不进入。 */
    var showWalletOffset by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val localDate = LedgerClock.fromEpochMilli(state.timestamp).localDate
    val todayLocalDate = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
    val zonedTime = java.time.Instant.ofEpochMilli(state.timestamp)
        .atZone(LedgerClock.zoneId)
    val timeLabel = "%02d:%02d".format(zonedTime.hour, zonedTime.minute)

    // 第 158 批：权益抵扣按原价拆 1~2 条普通 EXPENSE，与「实付 + 优惠」
    // 语义相反，MUST NOT 混进 save() 的编辑态 / 分期 / 来源 / 附加金额校验。
    // 整页让位（同第 150 批中奖返款 early return 口径），不嵌套模态壳。
    if (showWalletOffset) {
        Dialog(
            onDismissRequest = { showWalletOffset = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                WalletOffsetScreen(
                    initialAmountYuan = state.amountExpr,
                    accounts = accounts,
                    categories = categories,
                    onBack = { showWalletOffset = false },
                    onSaved = { showWalletOffset = false; onSaved() }
                )
            }
        }
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            // 第 77 批：记一笔是独立 Dialog Window，edge-to-edge 下单独避让，
            // MUST NOT 让标题被状态栏盖住、保存按钮被手势条压住。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                    Text(
                        text = if (recordId == null) "记一笔" else "编辑流水",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    // 第 101 批：复制微信账单后从记一笔页一步进识别页，不用回桌面长按图标。
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(context, TextIntakeActivity::class.java).apply {
                                action = TextIntakeActivity.ACTION_CLIPBOARD_INTAKE
                            }
                        )
                    }) { Text("剪贴板记账") }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp)
                ) {
                    TypeTabs(state.type) { t ->
        vm.setType(t)
        // 第 104 批：分期只对支出开放，切到收入 / 转账时 MUST NOT 留着它的 sheet，
        // 否则切回支出会立刻弹出，且分期参数会在非支出类型上残留。
        if (t != RecordType.EXPENSE && activeSheet == EntrySheet.INSTALLMENT) {
            activeSheet = null
        }
        if (t != RecordType.INVESTMENT && activeSheet == EntrySheet.INVEST_SETTLE) {
            activeSheet = null
        }
    }

                    // 第 188 批：投资态首屏硬标注，只有这一个数字要填。
                    if (state.type == RecordType.INVESTMENT) {
                        Text(
                            text = "金额＝银行实际扣款 / 到账金额（照银行流水抄）",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                    Text(
                        text = if (state.amountExpr.isBlank()) "0.00" else state.amountExpr,
                        style = MaterialTheme.typography.displaySmall,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    // 第 190 批：结算开关 / 关联买入整块移到 chip 栏的「结算」sheet；
                    // 首屏只留只读的「本金 · 已实现损益」，chip 是入口不是展示位。
                    if (state.type == RecordType.INVESTMENT) {
                        val p = state.investmentPrincipalCents
                        val a = try {
                            Cents.fromYuan(state.amountExpr.trim()).value
                        } catch (e: IllegalArgumentException) { 0L }
                        if (p != null) {
                            val g = a - p
                            Text(
                                text = "本金 " + Cents(p).toYuanString() + " 元 · 已实现损益 " +
                                    (if (g >= 0) "+" else "-") +
                                    Cents(kotlin.math.abs(g)).toYuanString() + " 元",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LedgerColors.Neutral
                            )
                        } else {
                            // 第 204 批：未指定投资账户时不整行消失，给明确下一步。
                            Text(
                                text = "请先指定投资账户，本金与损益由账户方向自动推导",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LedgerColors.Neutral
                            )
                        }
                    }

                    // 日期时间本就是一行无标签小字，不算低频项，保留首屏（基线明文）。
                    DateTimeRow(
                        localDate = localDate,
                        timeLabel = timeLabel,
                        isToday = localDate == todayLocalDate,
                        onPick = { showDatePicker = true },
                        onPickTime = { showTimePicker = true },
                        onToday = { vm.setToday() }
                    )
                    FormDivider()

                    // 第 81 批：转账态转出 / 转入是必需主字段，不是低频项，
                    // 两张卡常驻首屏；支出 / 收入态账户仍在 chip（默认账户兜底）。
                    if (state.type == RecordType.TRANSFER ||
                        state.type == RecordType.INVESTMENT) {
                        TransferAccountCards(
                            accounts = accounts,
                            fromId = state.fromAccountId,
                            toId = state.toAccountId,
                            investment = state.type == RecordType.INVESTMENT,
                            onPick = { accountTarget = it; activeSheet = EntrySheet.ACCOUNT }
                        )
                    }

                    // 第 77 批（Q3A）：无边框内联，保留 placeholder / 清空图标 /
                    // heightIn(min=40) / bodyMedium；联想 chips 移进「更多」面板。
                    if (state.type != RecordType.TRANSFER &&
                        state.type != RecordType.INVESTMENT) {
                        val partyLabel = if (state.type == RecordType.INCOME)
                            "付款方 / 来源" else "收款方"
                        FormRow("对方") {
                            OutlinedTextField(
                                value = state.counterparty,
                                onValueChange = { vm.setCounterparty(it) },
                                placeholder = {
                                    Text(partyLabel, style = MaterialTheme.typography.bodyMedium)
                                },
                                textStyle = MaterialTheme.typography.bodyMedium,
                                singleLine = true,
                                colors = borderlessFieldColors(),
                                trailingIcon = {
                                    if (state.counterparty.isNotEmpty()) {
                                        ClearFieldIcon("清空收款方") { vm.setCounterparty("") }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                                    .onFocusChanged { partyFocused = it.isFocused }
                            )
                        }
                    }

                    // 第 80 批：联想与常用回到输入框正下方，只在聚焦 / 有内容时出现；
                    // 空输入给常用、有输入给模糊联想，仍共用一条互斥替换，ViewModel 零改动。
                    if (state.type != RecordType.TRANSFER &&
                        state.type != RecordType.INVESTMENT &&
                        (partyFocused || state.counterparty.isNotBlank())
                    ) {
                        val quick: List<String> = if (state.counterparty.isBlank())
                            counterparties.take(QUICK_COUNT)
                        else suggestions.take(QUICK_COUNT)
                        if (quick.isNotEmpty()) {
                            CounterpartySuggestionRow(
                                quick = quick,
                                onPick = { vm.setCounterparty(it) },
                                onLongPress = { hideTarget = it }
                            )
                        }
                    }

                    // 描述是明细主标题来源（COALESCE(description, counterparty)），
                    // MUST NOT 藏进面板；只去掉整圈描边降视觉重量。
                    FormRow("描述") {
                        OutlinedTextField(
                            value = state.description,
                            onValueChange = { vm.setDescription(it) },
                            placeholder = { Text("买了什么 / 这笔干嘛的（可选）") },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            // 第 200 批：描述改多行自动换行；四条紧凑护栏一字未动。
                            singleLine = false,
                            minLines = 1,
                            maxLines = 3,
                            colors = borderlessFieldColors(),
                            supportingText = { FreeTextCounterRow(
                                length = state.description.length,
                                max = FreeTextLimits.DESCRIPTION_MAX
                            ) },
                            trailingIcon = {
                                if (state.description.isNotEmpty()) {
                                    ClearFieldIcon("清空描述") { vm.setDescription("") }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                        )
                    }

                    errorText?.let {
                        Text(text = it, color = LedgerColors.ExpenseRed)
                    }

                    // 第 104 批 2A：分期整块搬进底部 sheet，主表单零占用、不挤压首屏。
                    // 入口与优惠 / 标签 / 模板同构，放在键盘上方的 chips 栏。
                }

                // 第 80 批：低频项由键盘上方单行 chips 直达，撤掉「更多」这一层。
                // 第 104 批：支出态补第 6 枚「分期」chip，收入 / 转账态枚数不变。
                // chips 与键盘同属固定底部区，不进滚动表单，不挤压首屏。
                EntryChipBar(
                    state = state,
                    accounts = accounts,
                    categories = categories,
                    onCategory = { showAllCategories = true },
                    onAccount = { accountTarget = 0; activeSheet = EntrySheet.ACCOUNT },
                    onTemplate = { activeSheet = EntrySheet.TEMPLATE },
                    onNote = { activeSheet = EntrySheet.NOTE },
                    onTag = { showTagPicker = true },
                    onExtra = { activeSheet = EntrySheet.EXTRA },
                    onInstallment = { activeSheet = EntrySheet.INSTALLMENT },
                    onSource = { activeSheet = EntrySheet.SOURCE },
                    onWallet = { showWalletOffset = true },
                    onInvestSettle = { activeSheet = EntrySheet.INVEST_SETTLE }
                )
                CalculatorKeypad { key -> vm.onKey(key) }

                Button(
                    onClick = {
                        scope.launch {
                            val err = vm.save()
                            if (err == null) onSaved() else errorText = err
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                ) { Text("保存") }
            }
        }
    }

    // 第 175 批：隐藏确认与「已隐藏名单恢复」同框，不新增设置页 / 路由。
    hideTarget?.let { name ->
        AlertDialog(
            onDismissRequest = { hideTarget = null },
            title = { Text("不再推荐「" + name + "」？") },
            text = {
                Column {
                    Text(
                        text = "只从记一笔的联想条里隐藏，不改任何历史流水；仍可手动输入。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (hidden.isEmpty()) {
                        Text(
                            text = "已隐藏：无",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    } else {
                        Text(
                            text = "已隐藏（点名字恢复）：",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        hidden.sorted().forEach { h ->
                            Text(
                                text = "· " + h,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.unhideCounterparty(h) }
                                    .padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.hideCounterparty(name)
                    hideTarget = null
                }) { Text("不再推荐") }
            },
            dismissButton = {
                TextButton(onClick = { hideTarget = null }) { Text("取消") }
            }
        )
    }

    if (showDatePicker) {
        LedgerDatePicker(
            timestamp = state.timestamp,
            onDismiss = { showDatePicker = false },
            onConfirm = { vm.setDate(it); showDatePicker = false }
        )
    }
    if (showTimePicker) {
        showTimePicker = false
        android.app.TimePickerDialog(
            context,
            { _, hour, minute -> vm.setTime(hour, minute) },
            zonedTime.hour, zonedTime.minute, true
        ).show()
    }
    // 第 80 批：每个 chip 直接开自己的底部 sheet，不再经过统一的 MorePanel。
    when (activeSheet) {
        EntrySheet.ACCOUNT -> AccountPickerSheet(
            type = state.type,
            accounts = accounts,
            fromId = state.fromAccountId,
            toId = state.toAccountId,
            initialTarget = accountTarget,
            // 第 204 批：投资态与转账态同款两张卡，MUST 锁定目标侧。
            lockTarget = state.type == RecordType.TRANSFER ||
                state.type == RecordType.INVESTMENT,
            onFrom = { vm.setFromAccount(it) },
            onTo = { vm.setToAccount(it) },
            onDismiss = { activeSheet = null }
        )
        EntrySheet.TEMPLATE -> if (recordId == null) {
            TemplatePickerSheet(
                onTemplate = { vm.applyTemplate(it); activeSheet = null },
                onDismiss = { activeSheet = null }
            )
        }
        EntrySheet.NOTE -> NoteSheet(
            state = state,
            onNote = { vm.setNote(it) },
            onExclude = { vm.setExclude(it) },
            onDismiss = { activeSheet = null }
        )
        EntrySheet.EXTRA -> BottomPickerSheet(
            title = if (state.type == RecordType.TRANSFER) "手续费 / 转账优惠" else "优惠金额",
            onDismiss = { activeSheet = null }
        ) {
            ExtraAmountSection(state = state, vm = vm, expandedInitial = true)
            // 第 104 批 3A：「点进来但不想设置」除了点空白关闭，也给显式清空。
            TextButton(onClick = { vm.setExtra(""); activeSheet = null }) {
                Text("不设置 / 清空")
            }
        }
        // 第 104 批 2A：编辑态也走这里（问题 1），与新建共用同一份表单。
        EntrySheet.INSTALLMENT -> if (state.type == RecordType.EXPENSE) {
            InstallmentSheet(
                state = state,
                vm = vm,
                onDismiss = { activeSheet = null }
            )
        }
        // 第 190 批：投资结算整块进底部 sheet，与「分期」chip 同款形态。
        EntrySheet.INVEST_SETTLE -> if (state.type == RecordType.INVESTMENT) {
            InvestmentSettleSheet(state = state, vm = vm, onDismiss = { activeSheet = null })
        }
        EntrySheet.SOURCE -> SourceSheet(
            state = state,
            onSource = vm::setImportSource,
            onId = vm::setSourceId,
            onDismiss = { activeSheet = null }
        )
        null -> Unit
    }

    if (showTagPicker) {
        // 第 105 批 1A：标签改底部 sheet + 即时写 state，关闭 MUST NOT 回滚已选标签。
        TagPickerDialog(
            selected = state.tagNames,
            onTagsChange = { vm.setTags(it) },
            onDismiss = { showTagPicker = false }
        )
    }

    if (showAllCategories) {
        AllCategoriesDialog(
            categories = categories,
            type = state.type,
            selectedId = state.categoryId,
            onSelect = { id, root -> vm.selectCategory(id, root) },
            onDismiss = { showAllCategories = false }
        )
    }
}

/** 第 187 批：投资表单实时派生「金额 − 本金」，只做展示、不写库。 */
private fun gainLabel(amountExpr: String, principalExpr: String): String {
    fun yuan(s: String) = try {
        java.math.BigDecimal(s)
    } catch (e: Exception) {
        java.math.BigDecimal.ZERO
    }
    val g = yuan(amountExpr).subtract(yuan(principalExpr))
        .setScale(2, java.math.RoundingMode.HALF_UP)
    val plain = g.toPlainString()
    return when {
        g.signum() > 0 -> "+" + plain + " 元（盈利）"
        g.signum() < 0 -> plain + " 元（亏损）"
        else -> "0.00 元"
    }
}

/**
 * 第 190 批：投资结算底部 sheet。
 * 开关 / 关联买入 / 0 元归零说明都从首屏搬到这里；字段即时写 VM state，
 * 关闭 MUST NOT 回滚。本金仍由方向 + 结算开关系统推导，MUST NOT 在这里手填。
 */
@Composable
private fun InvestmentSettleSheet(
    state: EditorState,
    vm: RecordEditorViewModel,
    onDismiss: () -> Unit
) {
    BottomPickerSheet(title = "到期 / 清仓结算", onDismiss = onDismiss) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Switch(
                checked = state.settleInvestment,
                onCheckedChange = { vm.setSettleInvestment(it) }
            )
            Spacer(Modifier.width(8.dp))
            Text("结算该投资账户（本金取当前投入）", style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = "不勾 = 部分转回，本金等于金额、不确认损益；勾了才把本金设为账户当前投入并结清。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral
        )
        if (state.settleInvestment) {
                    // 第 198 批：关联仅供查看这笔定期，本金由成本池重算，
            // 关联不影响余额与统计；关联入口在详情页。
            Text(
                text = "关联仅供查看这笔定期，本金由成本池重算，关联不影响余额与统计",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            val a = try {
                Cents.fromYuan(state.amountExpr.trim()).value
            } catch (e: IllegalArgumentException) { 0L }
            if (a == 0L) {
                Text(
                    text = "0 元归零结算：亏光且无银行流水时使用，仅结清账户",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
        }
        TextButton(onClick = onDismiss) { Text("完成") }
    }
}

/** 第 5 批：三个凸起 Button 换成平铺 TabRow，少一层视觉重量。 */
@Composable
private fun TypeTabs(current: RecordType, onSelect: (RecordType) -> Unit) {
    val items = listOf(
        "支出" to RecordType.EXPENSE,
        "收入" to RecordType.INCOME,
        "转账" to RecordType.TRANSFER,
        "投资" to RecordType.INVESTMENT
    )
    TabRow(selectedTabIndex = items.indexOfFirst { it.second == current }.coerceAtLeast(0)) {
        items.forEach { (label, type) ->
            Tab(
                selected = current == type,
                onClick = { onSelect(type) },
                text = { Text(label) }
            )
        }
    }
}

/**
 * 第 56 批：「分类 ›」全量选择器改用**共享只读** CategorySelectDialog。
 *
 * 与筛选「分类」复用同一份版式（顶部搜索 + 左侧一级分组导航 + 右侧 5 列
 * 彩色图标格），无名称输入框、无「继续添加」/ 保存按钮、无写库路径。
 * 选中后立即回填并关闭；快捷栏中性圆 + 首字口径不变。
 */
@Composable
private fun AllCategoriesDialog(
    categories: List<CategoryEntity>,
    type: RecordType,
    selectedId: Long?,
    onSelect: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    CategorySelectDialog(
        categories = categories,
        type = type,
        selectedId = selectedId,
        allowAll = false,
        title = "全部分类",
        onSelect = { choice ->
            val id = choice.categoryId
            if (id != null) onSelect(id, choice.rootId ?: id)
        },
        onDismiss = onDismiss
    )
}

/**
 * 第 8 批：账户行整块可点，「账户 ›」标签即可打开全量选择，
 * 删掉原先占位置的「更多 ▾」chip。选中态由 FilterChip 底色表达，
 * 不再用文字圆点前缀表选中。全量弹层与搜索状态提升到本层，
 * 转账时「转出 ›」「转入 ›」各自打开对应选择。
 */
/**
 * 第 7 批：无标签副行，日期与时间本身自解释。去掉 ‹ › 两个箭头，
 * 「今天」只在当前不是今天时出现，常态下这一行只有「11月16日 14:30」。
 */
@Composable
internal fun DateTimeRow(
    localDate: Int,
    timeLabel: String,
    isToday: Boolean,
    onPick: () -> Unit,
    onPickTime: () -> Unit,
    onToday: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onPick) {
            Text(MonthRange.dateLabel(localDate), style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(onClick = onPickTime) {
            Text(timeLabel, style = MaterialTheme.typography.bodyMedium)
        }
        if (!isToday) {
            TextButton(onClick = onToday) {
                Text(
                    "今天",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
        }
    }
}

/**
 * 日历回传 UTC 午夜毫秒，ViewModel 再换算回本地时区，避免差一天。
 * 第 41 批：保留官方 DatePicker 日视图，只补「跳转年月」入口；
 * 选完年月同时写 displayedMonthMillis 与 selectedDateMillis，
 * 1/31 跳到 2 月按 min(day, 月天数) 收敛，不静默丢日期、不崩。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerDatePicker(
    timestamp: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val localDate = Instant.ofEpochMilli(timestamp)
        .atZone(LedgerClock.zoneId).toLocalDate()
    val utcMillis = localDate.atStartOfDay(ZoneOffset.UTC)
        .toInstant().toEpochMilli()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = utcMillis)
    var jump by remember { mutableStateOf(false) }
    if (jump) {
        YearMonthPickerDialog(
            initial = localDate.year * 100 + localDate.monthValue,
            monthCounts = emptyMap(),
            onYearShown = {},
            onDismiss = { jump = false },
            onConfirm = { ym ->
                val day = YearMonthMath.clampDay(ym, localDate.dayOfMonth)
                val target = LocalDate.of(ym / 100, ym % 100, day)
                pickerState.selectedDateMillis = target
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                pickerState.displayedMonthMillis = YearMonthMath.firstDayUtcMillis(ym)
                jump = false
            }
        )
    } else {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                Row {
                    TextButton(onClick = { jump = true }) { Text("跳转年月") }
                    TextButton(onClick = { pickerState.selectedDateMillis?.let(onConfirm) }) {
                        Text("确定")
                    }
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
        ) { DatePicker(state = pickerState) }
    }
}

/** 阶段 7：纯数字键盘，无加减乘除与括号。空字符串占位只做 Spacer。 */
@Composable
private fun CalculatorKeypad(onKey: (String) -> Unit) {
    val keys = listOf(
        "7", "8", "9", "⌫",
        "4", "5", "6", "C",
        "1", "2", "3", ".",
        "", "0", "", ""
    )
    Column(modifier = Modifier.padding(horizontal = 8.dp)) {
        keys.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { key ->
                    if (key.isEmpty()) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        TextButton(
                            onClick = { onKey(key) },
                            modifier = Modifier.weight(1f)
                        ) { Text(text = key, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }
}


/**
 * 第 6 批：统一表单网格。固定 52dp 标签列 + 一条细分割线，
 * 左侧边界完全一致；同区域只用 OutlinedTextField 一种输入容器，
 * 不再混用带框输入框 / 无边界 TextButton / AssistChip 直接铺在根 Column。
 */
private const val QUICK_COUNT = 4

@Composable
fun FormRow(
    label: String,
    onRowClick: (() -> Unit)? = null,
    centerLabel: Boolean = false,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(onRowClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            .padding(vertical = 1.dp),
        verticalAlignment = if (centerLabel) Alignment.CenterVertically else Alignment.Top
    ) {
        Row(
            modifier = Modifier.width(52.dp)
                .then(if (centerLabel) Modifier else Modifier.padding(top = 12.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral
            )
            if (onRowClick != null) {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) { content() }
    }
    FormDivider()
}

@Composable
fun FormDivider() {
    Box(
        modifier = Modifier.fillMaxWidth().height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    )
}

/**
 * 第 67 批：优惠 / 手续费入口。
 *
 * 金额真相源仍是 `state.amountExpr`（实付）；这里只收「附加金额」本身，
 * 原价 / 实际扣款全部由整数分推导，MUST NOT 引入第二个金额列。
 * 支出 / 收入只显示优惠；转账只显示手续费，并用 extraAsDiscount 切换
 「转账优惠」（落库为负 feeCents，与一羽 CSV 手册口径一致）。
 */
@Composable
private fun ExtraAmountSection(
    state: EditorState,
    vm: RecordEditorViewModel,
    expandedInitial: Boolean = false
) {
    var expanded by remember { mutableStateOf(expandedInitial) }
    LaunchedEffect(state.extraExpr) {
        if (state.extraExpr.isNotBlank()) expanded = true
    }
    val isTransfer = state.type == RecordType.TRANSFER
    val label = if (isTransfer) {
        if (state.extraAsDiscount) "转账优惠" else "手续费"
    } else "优惠"
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(
                text = if (expanded) "▾ $label / 附加金额" else "▸ 添加$label",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (expanded) {
            if (isTransfer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("记为：", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.setExtraAsDiscount(false) }) {
                        Text(
                            "手续费",
                            color = if (!state.extraAsDiscount) MaterialTheme.colorScheme.primary
                            else LedgerColors.Neutral
                        )
                    }
                    TextButton(onClick = { vm.setExtraAsDiscount(true) }) {
                        Text(
                            "转账优惠",
                            color = if (state.extraAsDiscount) MaterialTheme.colorScheme.primary
                            else LedgerColors.Neutral
                        )
                    }
                }
            }
            OutlinedTextField(
                value = state.extraExpr,
                onValueChange = { vm.setExtra(it) },
                label = { Text("$label（元）") },
                placeholder = { Text("0.00") },
                singleLine = true,
                // 第 129 批：优惠 / 手续费是金额，MUST 调起数字键盘。
                // 与同文件「每期金额」、详情页「金额（元）」同一写法，零新增依赖。
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            ExtraAmountSummary(state = state, label = label)
        }
    }
    FormDivider()
}

/** 三行金额只读预览；输入未成型时不渲染，避免展示一个错误的「约等于」。 */
@Composable
private fun ExtraAmountSummary(state: EditorState, label: String) {
    if (state.amountExpr.isBlank() || state.extraExpr.isBlank()) return
    val amount = try {
        Cents.fromYuan(state.amountExpr.trim()).value
    } catch (e: IllegalArgumentException) {
        return
    }
    val extra = try {
        Cents.fromYuan(state.extraExpr.trim()).value
    } catch (e: IllegalArgumentException) {
        return
    }
    val isTransfer = state.type == RecordType.TRANSFER
    val signedFee = if (isTransfer && state.extraAsDiscount) -extra else extra
    val lines: List<Pair<String, String>> = if (isTransfer) {
        listOf(
            "转出金额" to Cents(amount).toYuanString(),
            label to (if (signedFee < 0) "-" else "") + Cents(kotlin.math.abs(signedFee)).toYuanString(),
            "实际扣款" to Cents(amount + signedFee).toYuanString()
        )
    } else {
        // 第 129 批：术语与使用者口径对齐 —— 上方大字是「实付」，
        // 真正 15 元的是「账单金额（原价）」。不新增任何说明长句。
        listOf(
            "账单金额（原价）" to Cents(amount + extra).toYuanString(),
            "优惠" to Cents(extra).toYuanString(),
            "实付（上方金额）" to Cents(amount).toYuanString()
        )
    }
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        lines.forEach { (k, v) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    k,
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    modifier = Modifier.weight(1f)
                )
                Text(v, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (isTransfer) {
            Text(
                "手续费不计入收支，仅影响账户余额",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
    }
}

/** 第 77 批：只去整圈描边，不动 placeholder / 清空图标 / 行高。 */
@Composable
private fun borderlessFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color.Transparent,
    unfocusedBorderColor = Color.Transparent,
    disabledBorderColor = Color.Transparent,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent
)

/**
 * 第 80 批：键盘上方 chip 的目标；标签直接复用既有 TagPickerDialog，不进枚举。
 * 第 104 批 2A：补 INSTALLMENT，与优惠 / 备注 / 模板共用 BottomPickerSheet 壳。
 */
private enum class EntrySheet { ACCOUNT, TEMPLATE, NOTE, EXTRA, INSTALLMENT, SOURCE, INVEST_SETTLE }

/**
 * 一羽式底部 sheet：沿用项目既有 `Dialog` + `Alignment.BottomCenter` + `Surface`，
 * MUST NOT 引入 ExperimentalMaterial3Api 的 ModalBottomSheet（T12 惯例）。
 * 同包 TemplateQuickPick.kt 复用此壳，故不加 private。
 */
/**
 * 第 128 批：来源名 + 交易编号的手动编辑弹层。
 *
 * 复用既有 `importSource` / `sourceId` 两列，**不新增表字段、不存原文**。
 * 快捷填入刻意用自动记账落库的 `alipay` / `wechat` 原值（不是中文），
 * 否则同一订单号会因来源名不同而绕过复合唯一索引，造成重复记账。
 * 自定义来源（京东 / 云闪付 / 现金票号…）直接手输来源名即可。
 */
@Composable
private fun SourceSheet(
    state: EditorState,
    onSource: (String) -> Unit,
    onId: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BottomPickerSheet(title = "来源与交易编号", onDismiss = onDismiss) {
        Text(
            "自动记账 / 导入的记录自带来源名与编号；手工记账也可自己填。两项须同时填写或同时留空。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
        OutlinedTextField(
            value = state.importSource,
            onValueChange = onSource,
            label = { Text("来源名（如 alipay / wechat / 京东）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { onSource("alipay") }) { Text("支付宝") }
            TextButton(onClick = { onSource("wechat") }) { Text("微信") }
        }
        OutlinedTextField(
            value = state.sourceId,
            onValueChange = onId,
            label = { Text("交易编号 / 订单号") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
        )
        TextButton(onClick = { onSource(""); onId(""); onDismiss() }) {
            Text("清空来源")
        }
    }
}

@Composable
fun BottomPickerSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // 第 104 批 3A：点上部空白关闭 sheet，不必按系统返回手势。
        // MUST 用 Column 分区：scrim 与 Surface 是兄弟节点、不重叠；
        // 若给全屏 Box 垫一层 clickable，Surface 不带 pointerInput，
        // 点击会穿透到下层导致「点 sheet 内容也关掉」。
        // 所有 sheet 字段都是即时写 VM state，关闭 MUST NOT 回滚输入。
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = LedgerColors.CardSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 32.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(LedgerColors.SurfaceVariant)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    content()
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) { Text("完成") }
                }
            }
        }
    }
}

/**
 * 第 82 批：chips 改**非等宽**，按信息量分配宽度，窄项收尾。
 *
 * 使用者真机反馈：5 枚 `weight(1f)` 等分时每枚约 64dp，
 * 「备注·xxx·不计入」被截成只剩「备注」、账户名也只剩前面部分。
 * 根因是第 80 批把编辑态摘要塞进了 chip 的 label —— chip 是入口，不是展示位。
 * 本批：模板固定「模板」（选中后 MUST NOT 跟着改名）、标签只显示「标签 / #N」、
 * 备注固定「备注」、优惠固定「优惠 / 手续费」，有值一律用**右上角小圆点**提示，
 * 完整值进各自 sheet 查看修改；账户给最大宽度显示完整名称。
 *
 * 第 104 批 2A：支出态补第 6 枚「分期」chip（收入 / 转账态枚数不变）。
 * 360dp 窄屏空间账：左右 padding 24dp + 6 枚间隔 5×4=20dp → 可用约 316dp，
 * 总权重仍压在 **7.0**，每权重约 45dp，最窄 0.9 ≈ 40.1dp 刚好守住点击区；
 * 账户从 2.2 降到 1.8 让出宽度，其余按比例缩，MUST NOT 让窄项跌破 40dp。
 *
 * 顺序：支出 6 枚 账户 → 备注 → 优惠 → 分期 → 标签 → 模板；
 * 收入 5 枚 账户 → 备注 → 优惠 → 标签 → 模板（2.2 / 1.7 / 1.3 / 0.9 / 0.9）；
 * 转账 4 枚 备注 → 手续费 → 标签 → 模板（账户已常驻首屏两卡）。
 * 左宽右窄、由主到次、最窄的收在右端，避免窄项夹在中间把一排切碎。
 * 每枚仍 ≥40dp 点击区、`labelMedium`、`RoundedCornerShape(12.dp)`。
 */
private data class EntryChip(
    val label: String,
    val weight: Float,
    val hasValue: Boolean = false,
    val onClick: () -> Unit,
    /** 第 122 批：仅分类 chip 用中性圆 + 中文首字，MUST NOT 用彩色 Tabler。 */
    val glyphName: String? = null,
    val glyphColorHex: String = "#888888"
)

/**
 * 第 122 批：chips 由单行 7 枚挤 316dp 改为**固定两行**。
 * 第 1 行 主字段（账户 / 分类 / 备注），第 2 行 低频项（优惠 / 分期 / 标签 / 模板）。
 * 分类由自动记账与 CategoryInference.pick() 预填，已是低频操作，
 * 首屏分类表单行与横向分类快捷栏一并删除；
 * 点分类 chip 直接开 AllCategoriesDialog，选中即回填关闭。
 * 两行各自按权重分配，360dp 下每枚仍远超 40dp 点击区。
 */
@Composable
private fun EntryChipBar(
    state: EditorState,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    onCategory: () -> Unit,
    onAccount: () -> Unit,
    onTemplate: () -> Unit,
    onNote: () -> Unit,
    onTag: () -> Unit,
    onExtra: () -> Unit,
    onInstallment: () -> Unit,
    onSource: () -> Unit,
    /** 第 158 批：仅支出新建态显示「立减金」chip。 */
    onWallet: () -> Unit = {},
    /** 第 190 批：投资态「结算」chip 打开底部 sheet。 */
    onInvestSettle: () -> Unit = {}
) {
    val isTransfer = state.type == RecordType.TRANSFER
    val chosenId = if (state.type == RecordType.EXPENSE)
        state.fromAccountId else state.toAccountId
    val accountLabel = accounts.firstOrNull { it.id == chosenId }?.name ?: "无账户"
    val tagLabel = if (state.tagNames.isEmpty()) "标签" else "#" + state.tagNames.size
    val extraLabel = if (isTransfer) "手续费" else "优惠"
    val noteMarked = state.note.isNotBlank() || state.excludeFromStats
    // 第 105 批：编辑态模板是死入口，MUST NOT 渲染。
    val templateChips = if (state.isEditing) emptyList()
    else listOf(EntryChip("模板", 0.9f, false, onTemplate))

    val picked = categories.firstOrNull { it.id == state.categoryId }
    val categoryChip = EntryChip(
        picked?.name ?: "分类",
        if (state.type == RecordType.EXPENSE) 1.4f else 1.6f,
        state.categoryId != null,
        onCategory,
        glyphName = picked?.name,
        glyphColorHex = picked?.colorHex ?: "#888888"
    )
    val accountChip = if (state.type == RecordType.EXPENSE)
        EntryChip(accountLabel, 1.8f, false, onAccount)
    else
        EntryChip(accountLabel, 2.2f, false, onAccount)
    val noteChip = EntryChip("备注",
        if (isTransfer) 2.0f else if (state.type == RecordType.EXPENSE) 1.4f else 1.7f,
        noteMarked, onNote)
    val extraChip = EntryChip(extraLabel,
        if (isTransfer) 1.6f else if (state.type == RecordType.EXPENSE) 1.1f else 1.3f,
        state.extraExpr.isNotBlank(), onExtra)
    val tagChip = EntryChip(tagLabel, 0.9f, state.tagNames.isNotEmpty(), onTag)
    // 第 128 批：来源放第二排，与优惠 / 分期 / 标签 / 模板同族；
    // 有值时右上角小圆点。支出新建态第二排 5 枚，权重合计 4.7，
    // 360dp 可用约 304dp → 每权重 64dp，最窄 0.9 仍有约 58dp，远超 40dp 点击区。
    val sourceChip = EntryChip(
        "来源", 0.9f,
        state.importSource.isNotBlank() || state.sourceId.isNotBlank(),
        onSource
    )

    val row1: List<EntryChip>
    val row2: List<EntryChip>
    when {
        isTransfer -> {
            row1 = listOf(noteChip, extraChip)
            row2 = listOf(tagChip, sourceChip) + templateChips
        }
        // 第 188 批：投资态不带分类 / 优惠，账户由两张卡常驻，chip 不再重复。
        // 第 190 批：结算开关从首屏搬进 chip 栏，选中态由底色表达（同「分期」）。
        state.type == RecordType.INVESTMENT -> {
            row1 = listOf(noteChip,
                EntryChip("结算", 0.9f, state.settleInvestment, onInvestSettle))
            row2 = listOf(tagChip, sourceChip) + templateChips
        }
        state.type == RecordType.EXPENSE -> {
            row1 = listOf(accountChip, categoryChip, noteChip)
            row2 = listOf(
                extraChip,
                EntryChip("分期", 0.9f, state.installmentEnabled, onInstallment),
                tagChip,
                sourceChip
            ) + (if (state.isEditing) emptyList()
                 else listOf(EntryChip("立减金", 0.9f, false, onWallet))
            ) + templateChips
        }
        else -> {
            row1 = listOf(accountChip, categoryChip, noteChip)
            row2 = listOf(extraChip, tagChip, sourceChip) + templateChips
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        EntryChipRow(row1)
        Spacer(Modifier.height(4.dp))
        EntryChipRow(row2)
    }
}

@Composable
private fun EntryChipRow(chips: List<EntryChip>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        chips.forEach { chip ->
            Box(
                modifier = Modifier
                    .weight(chip.weight)
                    .heightIn(min = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LedgerColors.SurfaceVariant)
                        .clickable(onClick = chip.onClick)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val glyph = chip.glyphName
                    if (glyph != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryIcon(
                                glyph, chip.glyphColorHex, size = 18
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = chip.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = LedgerColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = LedgerColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (chip.hasValue) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 5.dp)
                            .size(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(LedgerColors.Primary)
                    )
                }
            }
        }
    }
}

/**
 * 第 83 批：账户 sheet 改为**通用 `AccountSelectDialog` 的薄封装**。
 * 本文件只保留「回填哪一侧」的职责（转出 / 转入 / 支出 / 收入）与标题，
 * 版式、双布局切换、搜索、图标、可清空全部下沉到 `ui/components`。
 * 与分类选择器对称，全仓 MUST NOT 再有第二份账户网格。
 *
 * 转账态由首屏两卡点开时 `lockTarget = true`，标题固定「选择转出/转入账户」；
 * 第 81 批起 sheet 内 MUST NOT 再出现转出/转入分段（卡片已指明目标），
 * 原 `!lockTarget` 分段分支是死代码，本批移除。
 */
@Composable
private fun AccountPickerSheet(
    type: RecordType,
    accounts: List<AccountEntity>,
    fromId: Long?,
    toId: Long?,
    initialTarget: Int,
    lockTarget: Boolean = false,
    onFrom: (Long) -> Unit,
    onTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    // 第 204 批：投资态与转账态都是「转出 / 转入」两张卡常驻，MUST 按 target 分流。
    // 旧写法只枚举 TRANSFER / EXPENSE，投资态落到 else -> onTo：点转出卡却写了转入侧，
    // 取回行（需改 from 侧为投资账户）表现为「账户选了没反应」，且方向反了会静默造错账。
    val targetSide = type == RecordType.TRANSFER || type == RecordType.INVESTMENT
    val target = initialTarget
    val selectedId = when {
        targetSide -> if (target == 0) fromId else toId
        type == RecordType.EXPENSE -> fromId
        else -> toId
    }
    val sheetTitle = when {
        targetSide && lockTarget && target == 0 -> "选择转出账户"
        targetSide && lockTarget -> "选择转入账户"
        else -> "选择账户"
    }
    AccountSelectDialog(
        accounts = accounts,
        selectedId = selectedId,
        allowNone = false,
        title = sheetTitle,
        onSelect = { id ->
            if (id == null) return@AccountSelectDialog
            when {
                targetSide && target == 0 -> onFrom(id)
                targetSide -> onTo(id)
                type == RecordType.EXPENSE -> onFrom(id)
                else -> onTo(id)
            }
            onDismiss()
        },
        onDismiss = onDismiss
    )
}

/**
 * 第 104 批 2A：分期从主表单搬进底部 sheet，与优惠 / 备注 / 模板同构。
 *
 * 所有字段都经 `vm.setXxx` **即时写 state**（3A 的前提）：点上部空白关闭
 * MUST NOT 回滚已输入内容，也 MUST NOT 弹二次确认。
 * 编辑态也走这里，`recordId` 回填后原地修改未结束的分期（问题 1）。
 */
@Composable
private fun InstallmentSheet(
    state: EditorState,
    vm: RecordEditorViewModel,
    onDismiss: () -> Unit
) {
    BottomPickerSheet(title = "分期设置", onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "启用分期（一次性记全额，另显示对账金额）",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = state.installmentEnabled,
                onCheckedChange = { vm.setInstallmentEnabled(it) }
            )
        }
        if (state.installmentEnabled) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.installmentPerYuan,
                    onValueChange = { vm.setInstallmentPerYuan(it) },
                    label = { Text("每期金额") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = state.installmentPeriods,
                    onValueChange = { vm.setInstallmentPeriods(it) },
                    label = { Text("总期数") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.installmentFirstYm,
                    onValueChange = { vm.setInstallmentFirstYm(it) },
                    label = { Text("首期出账月 YYYYMM") },
                    placeholder = { Text("留空自动推算") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = state.installmentBillingDay,
                    onValueChange = { vm.setInstallmentBillingDay(it) },
                    label = { Text("每月账单日") },
                    placeholder = { Text("1~28，留空按 1 日") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                )
            }
            Text(
                text = "首期出账日 = 首期出账月的账单日；消费日晚于账单日则首期自动落到次月。" +
                    "每期×期数与本笔金额的差额记为手续费 / 尾差，统计口径不变。",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            if (state.isEditing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "标记结清（未到期金额归零）",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.installmentSettled,
                        onCheckedChange = { vm.setInstallmentSettled(it) }
                    )
                }
            }
        }
        // 3A：「点进来但不想设置」除了点空白关闭，也给显式一键关掉。
        TextButton(onClick = {
            vm.setInstallmentEnabled(false)
            onDismiss()
        }) { Text("不设置 / 清空") }
    }
}

/** 备注 + 不计入收支：开关本就与备注同一行，一并搬进 chip 的 sheet。 */
@Composable
private fun NoteSheet(
    state: EditorState,
    onNote: (String) -> Unit,
    onExclude: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    BottomPickerSheet(title = "备注与不计入", onDismiss = onDismiss) {
        OutlinedTextField(
            value = state.note,
            onValueChange = onNote,
            placeholder = { Text("可选", style = MaterialTheme.typography.bodyMedium) },
            textStyle = MaterialTheme.typography.bodyMedium,
            // 第 200 批：备注改多行自动换行、可输入换行；四条紧凑护栏一字未动。
            singleLine = false,
            minLines = 1,
            maxLines = 6,
            supportingText = { FreeTextCounterRow(
                length = state.note.length,
                max = FreeTextLimits.NOTE_MAX
            ) },
            trailingIcon = {
                if (state.note.isNotEmpty()) {
                    ClearFieldIcon("清空备注") { onNote("") }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
        )
        FormDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "不计入收支",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = state.excludeFromStats, onCheckedChange = onExclude)
        }
    }
}

/**
 * 收款方联想 / 常用：紧贴输入框下方一条 40dp 内联条，点一下填入。
 * MUST NOT 常驻首屏占空间，MUST NOT 塞进 chip 弹层（脱离输入上下文）。
 */
@Composable
private fun CounterpartySuggestionRow(
    quick: List<String>,
    onPick: (String) -> Unit,
    onLongPress: (String) -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        quick.forEach { name ->
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    // 第 175 批：点击填入、长按弹「不再推荐」，两者互不误触。
                    .combinedClickable(
                        onClick = { onPick(name) },
                        onLongClick = { onLongPress(name) }
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    color = LedgerColors.Neutral
                )
            }
        }
    }
}

/**
 * 第 81 批：四处输入框共用的一键清空出口。
 * 36dp 容器 + 18dp Icon，MUST NOT 把 heightIn(min=40.dp) 的输入行撑到 48dp。
 * 空内容时由调用方不渲染，MUST NOT 常驻一个空叉号。
 */
@Composable
private fun ClearFieldIcon(contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Close,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * 第 200 批：备注 / 描述 multi-line 输入框共用的 M3 supportingText 计数行。
 * 第 200 批真机修正：使用者明确「左侧那句小字说明没必要、占空间」，故只留
 * 右对齐常显 `n/上限`，MUST NOT 再加左侧说明文案。
 * 口径与截断、警示色一律读 FreeTextLimits 单一真相，
 * 到上限（含历史超长文本）时计数转 ExpenseRed 警示色，不弹 toast、不阻塞输入。
 */
@Composable
private fun FreeTextCounterRow(length: Int, max: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = FreeTextLimits.counter(length, max),
            style = MaterialTheme.typography.labelSmall,
            color = if (FreeTextLimits.atLimit(length, max))
                LedgerColors.ExpenseRed else LedgerColors.Neutral
        )
    }
}

/**
 * 第 81 批：转账态转出 / 转入账户常驻首屏两张中性卡片。
 * 借一羽的「两张大白卡」观感，MUST NOT 用阴影 / 描边 / 卡片堆叠（§7.41）。
 * 不做 ⇅ 互换（新增手势，使用者明确否决）；点哪张卡就把 sheet 锁到哪个 target，
 * 故 sheet 内 MUST NOT 再出现转出 / 转入分段（避免双入口）。
 * 图标容器用 40dp 圆角矩形 + 主色 12% 底，零新增图标依赖。
 */
@Composable
private fun TransferAccountCards(
    accounts: List<AccountEntity>,
    fromId: Long?,
    toId: Long?,
    investment: Boolean = false,
    onPick: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (investment) {
            Text(
                text = "资金账户 ↔ 投资账户；方向决定本金与损益",
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
        }
        TransferAccountCard("转出账户", accounts, fromId) { onPick(0) }
        TransferAccountCard("转入账户", accounts, toId) { onPick(1) }
    }
    FormDivider()
}

@Composable
private fun TransferAccountCard(
    tag: String,
    accounts: List<AccountEntity>,
    selectedId: Long?,
    onClick: () -> Unit
) {
    val a = accounts.firstOrNull { it.id == selectedId }
    val label = when {
        a != null -> accountBaseLabel(a)
        selectedId != null -> "原账户已删除，请重新指定"
        else -> "选择账户"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(LedgerColors.CardSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AccountIconBox(
            name = a?.name ?: tag,
            cardKind = a?.cardKind,
            iconKey = a?.let { AccountIconCatalog.iconKeyFor(it.name) },
            iconRef = a?.iconRef,
            size = 44
        )
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                tag,
                style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.Neutral
            )
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            a?.let {
                Text(
                    accountSecondaryLabel(it),
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgerColors.Neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text("›", style = MaterialTheme.typography.labelMedium, color = LedgerColors.Neutral)
    }
}