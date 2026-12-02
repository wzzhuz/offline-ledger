package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.BillingPeriodOverride
import com.zwz.offlineledger.core.billing.BillingSegment
import com.zwz.offlineledger.core.billing.BillingTimeline
import com.zwz.offlineledger.core.billing.BillingTimelineCodec
import com.zwz.offlineledger.core.billing.RepaymentMode
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.ui.record.BottomPickerSheet
import com.zwz.offlineledger.ui.components.ListDivider
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 第 117 批 3A：独立的「账单规则变更」管理页。
 *
 * 银行中途调整出账日 / 还款日后，历史账单 MUST 用当时的规则逐期对账，
 * 不能把当前一份 config 回推 24 期。本页显式维护：
 *   ① 历史规则段（生效账单月 + 完整规则）
 *   ② 当前 6 列规则的生效账单月
 *   ③ 逐期区间覆盖（银行过渡期拉长 / 缩短 / 合并一期的特例）
 *
 * **MUST NOT 自动封存**：保存时检测到配置变化就自动记一段，会把「我之前填错了」
 * 误当成银行调整。所有变更都在这里显式添加。
 *
 * `accounts` 现有 6 列仍是当前段唯一真相源，本页只写
 * `billingCycleTimelineRaw` 一列（独立 DAO 路径，不改编辑账户表单 11 参数签名）。
 */
data class BillingRuleHistoryState(
    val accountName: String = "",
    val current: BillingCycleConfig? = null,
    val timeline: BillingTimeline = BillingTimeline(),
    val loaded: Boolean = false,
    val savedTick: Int = 0
)

class BillingRuleHistoryViewModel(
    private val accountDao: AccountDao,
    private val repo: LedgerRepository
) : ViewModel() {

    private val _state = MutableStateFlow(BillingRuleHistoryState())
    val state: StateFlow<BillingRuleHistoryState> = _state.asStateFlow()
    private var accountId: Long = 0L

    fun load(id: Long) {
        accountId = id
        viewModelScope.launch {
            val acc = accountDao.byId(id)
                ?: run {
                    _state.value = BillingRuleHistoryState(loaded = true)
                    return@launch
                }
            val cfg = BillingCycleConfig.of(
                acc.billingDay, acc.repaymentMode, acc.repaymentValue,
                acc.billingDayIncluded, acc.billingCycleEnabled, acc.billingCutoffHour
            )
            val tl = BillingTimelineCodec.decode(acc.billingCycleTimelineRaw)
            _state.value = BillingRuleHistoryState(
                accountName = acc.name, current = cfg, timeline = tl, loaded = true
            )
        }
    }

    fun update(timeline: BillingTimeline) {
        _state.value = _state.value.copy(timeline = BillingTimelineCodec.normalize(timeline))
    }

    fun save() {
        viewModelScope.launch {
            repo.setBillingTimeline(accountId, _state.value.timeline)
            _state.value = _state.value.copy(savedTick = _state.value.savedTick + 1)
        }
    }
}

@Composable
fun BillingRuleHistoryScreen(accountId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: BillingRuleHistoryViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            BillingRuleHistoryViewModel(ep.accountDao(), ep.ledgerRepository())
        }
    )
    LaunchedEffect(accountId) { vm.load(accountId) }
    val st by vm.state.collectAsState()

    var editSeg by remember { mutableStateOf<Pair<Int, BillingSegment>?>(null) }
    var editOv by remember { mutableStateOf<BillingPeriodOverride?>(null) }
    var editCurrentFrom by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LedgerColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LedgerColors.CardSurface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "返回",
                    tint = LedgerColors.OnSurface)
            }
            Text(
                "账单规则变更" + if (st.accountName.isNotBlank()) " · " + st.accountName else "",
                style = MaterialTheme.typography.titleLarge,
                color = LedgerColors.OnSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }

        val ready = st.loaded && st.current != null
        if (!st.loaded) {
            Text("读取中…", style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral, modifier = Modifier.padding(16.dp))
        } else if (st.current == null) {
            Text(
                "该账户未开启账单周期。请先到 ⋮ → 编辑账户，在「账单信息」里设置出账日与还款日。",
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral, modifier = Modifier.padding(16.dp)
            )
        }
        if (ready) {

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card {
                Text("为什么需要", style = MaterialTheme.typography.titleSmall,
                    color = LedgerColors.OnSurface)
                Spacer(Modifier.height(4.dp))
                Text(
                    "银行从某个账单月起调整了出账日 / 还款日时，历史期要用当时的规则，" +
                        "否则逐期金额和银行账单对不上。按「生效账单月」分段，不是按通知里的具体日期——" +
                        "通知日期落在哪个账单月由你判断后填。",
                    style = MaterialTheme.typography.bodySmall, color = LedgerColors.Neutral
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "变更必须在这里显式添加，不会在编辑账户时自动封存（避免把「填错了」误当成银行调整）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // 当前段：6 列只读 + 生效月可配
            Card {
                Text("当前规则（来自账户设置）", style = MaterialTheme.typography.titleSmall,
                    color = LedgerColors.OnSurface)
                val c = st.current!!
                Text(
                    "出账日 每月 ${c.billingDay} 日 · 还款日 " +
                        (if (c.repaymentMode == RepaymentMode.FIXED_DAY)
                            "每月 ${c.repaymentValue} 日" else "账单日后 ${c.repaymentValue} 天") +
                        " · " + (if (c.billingDayIncluded) "出账日算本期" else "出账日算下期") +
                        (c.cutoffHour?.let { " · 日切 %02d:00".format(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = LedgerColors.Neutral,
                    modifier = Modifier.padding(top = 4.dp)
                )
                ListDivider()
                RuleValueRow(
                    label = "当前规则生效账单月",
                    value = st.timeline.currentFromYm?.let { ymLabel(it) } ?: "未设置（全部历史期用当前规则）",
                    onClick = { editCurrentFrom = true }
                )
                Text(
                    "填银行新规则开始生效的那个月账单（YYYYMM）。留空 = 无时间线，等价于 v0.2.95。",
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
                )
            }

            // 历史段
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("历史规则段（${st.timeline.segments.size}）",
                        style = MaterialTheme.typography.titleSmall,
                        color = LedgerColors.OnSurface, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        editSeg = -1 to BillingSegment(
                            st.timeline.currentFromYm ?: 202601, st.current!!
                        )
                    }) { Text("+ 添加") }
                }
                Text(
                    "每段表示「从该账单月起，到下一段生效月之前」使用的规则。默认带出当前规则，改生效月和出账日即可。",
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
                )
                if (st.timeline.segments.isEmpty()) {
                    Text("暂无历史段", style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral, modifier = Modifier.padding(top = 6.dp))
                } else {
                    st.timeline.segments.forEachIndexed { idx, seg ->
                        ListDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ymLabel(seg.effectiveFromYm) + " 起",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LedgerColors.OnSurface)
                                Text(
                                    "出账 ${seg.config.billingDay} 日 · " +
                                        (if (seg.config.repaymentMode == RepaymentMode.FIXED_DAY)
                                            "还款每月 ${seg.config.repaymentValue} 日"
                                        else "还款账单日后 ${seg.config.repaymentValue} 天") +
                                        (seg.config.cutoffHour?.let { " · 日切 %02d:00".format(it) } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                            }
                            TextButton(onClick = { editSeg = idx to seg }) { Text("改") }
                            TextButton(onClick = {
                                vm.update(st.timeline.copy(
                                    segments = st.timeline.segments.filterIndexed { i, _ -> i != idx }
                                ))
                            }) { Text("删除", color = LedgerColors.ExpenseRed) }
                        }
                    }
                }
            }

            // 逐期区间覆盖
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("逐期区间覆盖（${st.timeline.overrides.size}）",
                        style = MaterialTheme.typography.titleSmall,
                        color = LedgerColors.OnSurface, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        editOv = BillingPeriodOverride(0, 0, 0)
                    }) { Text("+ 添加") }
                }
                Text(
                    "只兜底银行「过渡期拉长 / 缩短 / 合并一期」的特例：直接填那一期银行 App 显示的起止日期。" +
                        "只改区间，金额仍来自流水；覆盖期不套用日切。",
                    style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral
                )
                st.timeline.overrides.forEach { ov ->
                    ListDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ymLabel(ov.yearMonth),
                                style = MaterialTheme.typography.bodyMedium,
                                color = LedgerColors.OnSurface)
                            Text(
                                dateLabel(ov.fromLocalDate) + " – " + dateLabel(ov.toLocalDate),
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        TextButton(onClick = {
                            vm.update(st.timeline.copy(
                                overrides = st.timeline.overrides.filter { it.yearMonth != ov.yearMonth }
                            ))
                        }) { Text("删除", color = LedgerColors.ExpenseRed) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Button(
            onClick = { vm.save(); onBack() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .heightIn(min = 52.dp)
        ) { Text("保存规则时间线") }
        }
    }

    // ---- 当前段生效月 ----
    if (editCurrentFrom) {
        YmSheet(
            title = "当前规则生效账单月",
            initial = st.timeline.currentFromYm,
            onDismiss = { editCurrentFrom = false },
            onConfirm = { ym ->
                vm.update(st.timeline.copy(currentFromYm = ym))
                editCurrentFrom = false
            }
        )
    }

    // ---- 历史段编辑 ----
    editSeg?.let { (idx, seg) ->
        SegmentEditSheet(
            initial = seg,
            onDismiss = { editSeg = null },
            onConfirm = { newSeg ->
                val list = st.timeline.segments.toMutableList()
                if (idx < 0) list += newSeg else list[idx] = newSeg
                vm.update(st.timeline.copy(segments = list))
                editSeg = null
            }
        )
    }

    // ---- 逐期区间覆盖编辑 ----
    editOv?.let { ov ->
        OverrideEditSheet(
            initial = ov,
            onDismiss = { editOv = null },
            onConfirm = { newOv ->
                vm.update(st.timeline.copy(
                    overrides = st.timeline.overrides.filter { it.yearMonth != newOv.yearMonth } + newOv
                ))
                editOv = null
            }
        )
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
            .padding(14.dp),
        content = content
    )
}

/** 与 BillingCycleSection 的 BillingValueRow 同款：常驻标签 + 当前值 + ›。 */
@Composable
private fun RuleValueRow(label: String, value: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null,
                tint = LedgerColors.Neutral)
        }
    }
}

private fun ymLabel(ym: Int): String = "${ym / 100} 年 ${ym % 100} 月账单"
private fun dateLabel(d: Int): String =
    "%02d/%02d".format(d / 100 % 100, d % 100)

/** 年月输入：OutlinedTextField 带常驻 label + 数字键盘，不重蹈「光秃秃大框」覆辙。 */
@Composable
private fun YmField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 6 && it.all { ch -> ch.isDigit() }) onChange(it) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
private fun YmSheet(
    title: String,
    initial: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int?) -> Unit
) {
    var text by remember { mutableStateOf(initial?.toString().orEmpty()) }
    var error by remember { mutableStateOf("") }
    BottomPickerSheet(title = title, onDismiss = onDismiss) {
        Text(
            "填账单月 YYYYMM，例如 202609 表示「2026 年 9 月账单起用新规则」。",
            style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.Neutral,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
        YmField("生效账单月（YYYYMM，留空 = 不限）", text) { text = it; error = "" }
        if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.labelSmall,
            color = LedgerColors.ExpenseRed, modifier = Modifier.padding(horizontal = 8.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            TextButton(onClick = { text = ""; error = "" }) { Text("清空（不限）") }
            Spacer(Modifier.weight(1f))
            Button(onClick = {
                if (text.isBlank()) { onConfirm(null); return@Button }
                val ym = text.toIntOrNull()
                if (ym == null || !BillingTimelineCodec.isYearMonth(ym)) {
                    error = "请输入合法的 YYYYMM，例如 202609"; return@Button
                }
                onConfirm(ym)
            }) { Text("确定") }
        }
    }
}

@Composable
private fun SegmentEditSheet(
    initial: BillingSegment,
    onDismiss: () -> Unit,
    onConfirm: (BillingSegment) -> Unit
) {
    var ymText by remember { mutableStateOf(initial.effectiveFromYm.toString()) }
    var cfg by remember { mutableStateOf(initial.config) }
    var error by remember { mutableStateOf("") }
    var showDay by remember { mutableStateOf(false) }
    var showRepay by remember { mutableStateOf(false) }
    var showCutoff by remember { mutableStateOf(false) }

    BottomPickerSheet(title = "历史规则段", onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text("从哪个月账单起使用这条规则；该段到下一段生效月之前一直有效。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
            YmField("生效账单月（YYYYMM）", ymText) { ymText = it; error = "" }
            ListDivider()
            RuleValueRow("出账日", "每月 ${cfg.billingDay} 日") { showDay = true }
            ListDivider()
            RuleValueRow(
                "还款日",
                if (cfg.repaymentMode == RepaymentMode.FIXED_DAY)
                    "每月 ${cfg.repaymentValue} 日" else "账单日后 ${cfg.repaymentValue} 天"
            ) { showRepay = true }
            ListDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("出账日算在本期", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f))
                Switch(checked = cfg.billingDayIncluded,
                    onCheckedChange = { cfg = cfg.copy(billingDayIncluded = it) })
            }
            ListDivider()
            RuleValueRow("账单日日切时刻",
                cfg.cutoffHour?.let { "%02d:00 后计入下期".format(it) } ?: "不启用（整天口径）"
            ) { showCutoff = true }
            if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.ExpenseRed)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    val ym = ymText.toIntOrNull()
                    if (ym == null || !BillingTimelineCodec.isYearMonth(ym)) {
                        error = "请输入合法的生效账单月 YYYYMM"; return@Button
                    }
                    onConfirm(BillingSegment(ym, cfg.copy(enabled = true)))
                }) { Text("确定") }
            }
        }
    }

    if (showDay) {
        BottomPickerSheet(title = "选择出账日 · 每月几号", onDismiss = { showDay = false }) {
            (1..28).toList().chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { d ->
                        FilterChip(selected = cfg.billingDay == d,
                            onClick = { cfg = cfg.copy(billingDay = d); showDay = false },
                            label = { Text("$d") },
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp))
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (showRepay) {
        BottomPickerSheet(title = "选择还款日", onDismiss = { showRepay = false }) {
            Row(Modifier.fillMaxWidth()) {
                FilterChip(selected = cfg.repaymentMode == RepaymentMode.FIXED_DAY,
                    onClick = { cfg = cfg.copy(repaymentMode = RepaymentMode.FIXED_DAY,
                        repaymentValue = cfg.repaymentValue.coerceIn(1, 28)) },
                    label = { Text("固定日期") },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                FilterChip(selected = cfg.repaymentMode == RepaymentMode.AFTER_BILLING,
                    onClick = { cfg = cfg.copy(repaymentMode = RepaymentMode.AFTER_BILLING,
                        repaymentValue = cfg.repaymentValue.coerceIn(1, 30)) },
                    label = { Text("账单日后 N 天") },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
            }
            val max = if (cfg.repaymentMode == RepaymentMode.FIXED_DAY) 28 else 30
            (1..max).toList().chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { d ->
                        FilterChip(selected = cfg.repaymentValue == d,
                            onClick = { cfg = cfg.copy(repaymentValue = d); showRepay = false },
                            label = { Text("$d") },
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp))
                    }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text("固定还款日数字比出账日小是正常的，自动顺延次月。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral,
                modifier = Modifier.padding(8.dp))
        }
    }
    if (showCutoff) {
        BottomPickerSheet(title = "账单日日切时刻", onDismiss = { showCutoff = false }) {
            Row(Modifier.fillMaxWidth()) {
                FilterChip(selected = cfg.cutoffHour == null,
                    onClick = { cfg = cfg.copy(cutoffHour = null); showCutoff = false },
                    label = { Text("不启用（整天口径）") },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
            }
            (0..23).toList().chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { h ->
                        FilterChip(selected = cfg.cutoffHour == h,
                            onClick = { cfg = cfg.copy(cutoffHour = h); showCutoff = false },
                            label = { Text("%02d:00".format(h)) },
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp))
                    }
                    repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun OverrideEditSheet(
    initial: BillingPeriodOverride,
    onDismiss: () -> Unit,
    onConfirm: (BillingPeriodOverride) -> Unit
) {
    var ym by remember { mutableStateOf(if (initial.yearMonth > 0) initial.yearMonth.toString() else "") }
    var from by remember { mutableStateOf(if (initial.fromLocalDate > 0) initial.fromLocalDate.toString() else "") }
    var to by remember { mutableStateOf(if (initial.toLocalDate > 0) initial.toLocalDate.toString() else "") }
    var error by remember { mutableStateOf("") }
    BottomPickerSheet(title = "逐期区间覆盖", onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text("只改这一期银行 App 显示的起止日期，金额仍由流水算出。",
                style = MaterialTheme.typography.labelSmall, color = LedgerColors.Neutral)
            YmField("账单月（YYYYMM）", ym) { ym = it; error = "" }
            DateField("起始日期（YYYYMMDD，含）", from) { from = it; error = "" }
            DateField("结束日期（YYYYMMDD，含）", to) { to = it; error = "" }
            if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.labelSmall,
                color = LedgerColors.ExpenseRed)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    val y = ym.toIntOrNull(); val f = from.toIntOrNull(); val t = to.toIntOrNull()
                    if (y == null || !BillingTimelineCodec.isYearMonth(y) ||
                        f == null || !BillingTimelineCodec.isLocalDate(f) ||
                        t == null || !BillingTimelineCodec.isLocalDate(t) || f > t
                    ) {
                        error = "请填合法 YYYYMM / YYYYMMDD，且起始不晚于结束"; return@Button
                    }
                    onConfirm(BillingPeriodOverride(y, f, t))
                }) { Text("确定") }
            }
        }
    }
}

@Composable
private fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 8 && it.all { ch -> ch.isDigit() }) onChange(it) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}
