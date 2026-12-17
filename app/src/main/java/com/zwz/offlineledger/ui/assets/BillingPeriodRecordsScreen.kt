package com.zwz.offlineledger.ui.assets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.billing.BillingAmountBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdown
import com.zwz.offlineledger.core.billing.BillingExportInstallment
import com.zwz.offlineledger.core.billing.BillingExportModel
import com.zwz.offlineledger.core.billing.BillingExportRecord
import com.zwz.offlineledger.core.billing.BillingGapAttributor
import com.zwz.offlineledger.core.billing.BillingPeriod
import com.zwz.offlineledger.core.billing.BillingPeriodExportCodec
import com.zwz.offlineledger.core.billing.BillingRowKind
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.core.installment.InstallmentMath
import com.zwz.offlineledger.core.installment.InstallmentPlan
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.components.RecordListRowCard
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.components.toListRow
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 168 批：账单周期**某期逐笔明细**独立页 `billing-period-records/{accountId}/{yearMonth}`。
 *
 * 逐笔集合直接来自 `BillingHistoryViewModel.load()` 里已经按
 * `period.contains(localDate, timestamp)` 精筛过的 `detailIds`，
 * MUST NOT 按自然月区间重算，MUST NOT 丢掉 `billingCutoffHour` 日切。
 * 分期摊入单独一行显示，不混进逐笔流水。
 *
 * 第 172 批：顶部加「金额构成」只读诊断卡（分解行可点开看对应 id），
 * 以及「填入银行本期应还额」临时输入与 Δ 成因候选。
 * 输入只存在页面内 `remember` 状态，MUST NOT 落盘、MUST NOT 写账本。
 *
 * 第 173 批：诊断卡内加「导出本期核对 CSV」——看着哪一期就导哪一期，
 * 把区间 / 日切 / 规则 / 归期标记 / 分期摊入 / 分解一次带全，交给会话侧用真实
 * 银行账单复算。SAF 写使用者自选位置，导出只读，MUST NOT 写账本。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingPeriodRecordsScreen(
    vm: BillingHistoryViewModel,
    yearMonth: Int,
    onBack: () -> Unit,
    onOpenRecord: (Long) -> Unit = {}
) {
    val state by vm.state.collectAsState()
    val row = state.rows.find { it.period.yearMonth == yearMonth }
    val context = LocalContext.current
    val dao = remember { LedgerDi.entryPoint(context).recordDao() }
    val ids = row?.detailIds ?: emptyList()
    val details by produceState(initialValue = emptyList<RecordRow>(), yearMonth, ids) {
        value = if (ids.isEmpty()) emptyList() else dao.recordRowsByIds(ids)
    }
    var expanded by remember { mutableStateOf(false) }
    var bankText by remember { mutableStateOf("") }
    var focusKey by remember { mutableStateOf<String?>(null) }
    val breakdown = row?.breakdown
    val appCents = row?.amountCents ?: 0L
    val bankCents = remember(bankText) { parseYuanToCents(bankText) }
    val candidates = remember(breakdown, bankCents, appCents) {
        if (breakdown == null || bankCents == null) emptyList()
        else BillingGapAttributor.attribute(breakdown, appCents, bankCents)
    }
    val focusIds = remember(focusKey, breakdown) {
        breakdown?.lines?.firstOrNull { it.key == focusKey }?.ids ?: emptyList()
    }
    val focusDetails by produceState(initialValue = emptyList<RecordRow>(), focusKey, focusIds) {
        value = if (focusIds.isEmpty()) emptyList() else dao.recordRowsByIds(focusIds)
    }
    val shown = if (focusKey == null) details else focusDetails

    // 第 173 批：四集合按 id 取行，不重算区间、不全表加载。
    val exportIds = remember(ids, breakdown) {
        (ids + (breakdown?.shiftedIds ?: emptyList()) +
            (breakdown?.excludedIds ?: emptyList()) +
            (breakdown?.line(BillingAmountBreakdown.KEY_TRANSFER)?.ids ?: emptyList()))
            .distinct()
    }
    val exportRows by produceState(initialValue = emptyList<RecordRow>(), yearMonth, exportIds) {
        value = if (exportIds.isEmpty()) emptyList() else dao.recordRowsByIds(exportIds)
    }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val bytes = pendingBytes
        pendingBytes = null
        when {
            uri == null -> exportMessage = "已取消导出"
            bytes == null -> exportMessage = "导出失败：待导出内容已失效，请重试"
            else -> try {
                context.contentResolver.openOutputStream(uri!!)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("无法打开所选位置的输出流")
                exportMessage = "已导出本期核对 CSV（" + bytes.size + " 字节）"
            } catch (e: Exception) {
                exportMessage = "导出失败：" + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text((row?.period?.label ?: "账单周期") + " · 逐笔", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 16.dp)
        ) {
            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    Text(
                        text = "本期合计 ¥" + formatCents(row?.amountCents ?: 0L) +
                            " · " + details.size + " 笔" +
                            (if ((row?.installmentCents ?: 0L) > 0L)
                                " · 含分期 ¥" + formatCents(row!!.installmentCents) else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                item {
                    Text(
                        text = if (expanded) "▾ 金额构成（收起）" else "▸ 金额构成（点开核对）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(vertical = 6.dp)
                    )
                }
                if (expanded && breakdown != null) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            Text(
                                text = "本页只读，不改账本；银行本期应还额与账单周期消费合计不是同一个量。",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                            val equal = breakdown.totalCents == appCents
                            Text(
                                text = (if (equal) "✓ 分解恒等式成立：" else "⚠ 分解与卡片不一致：") +
                                    "分解合计 ¥" + formatCents(breakdown.totalCents) +
                                    " / 卡片 ¥" + formatCents(appCents),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (equal) LedgerColors.Neutral else LedgerColors.ExpenseRed
                            )
                            // 第 174 批：简化口径只读派生，命名 MUST 避开银行「本期应还金额」。
                            Text(
                                text = "本期消费净额（含分期摊入） ¥" +
                                    formatCents(breakdown.netConsumptionCents),
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgerColors.OnSurface,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            Text(
                                text = "不含上期应还 / 已还 / 利息年费手续费；" +
                                    "与银行「本期应还金额」不是同一个量",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                            // 第 174 批：分解行由一大坨连续文本改为自绘 4 列表格（零新增依赖）。
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("项目", style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral, modifier = Modifier.weight(0.42f))
                                Text("金额", style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral, modifier = Modifier.weight(0.26f))
                                Text("笔数", style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral, modifier = Modifier.weight(0.14f))
                                Text("计入", style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral, modifier = Modifier.weight(0.18f))
                            }
                            HorizontalDivider()
                            breakdown.lines.forEach { line ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = line.ids.isNotEmpty()) {
                                            focusKey = line.key
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = line.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (line.countsInTotal)
                                            LedgerColors.OnSurface else LedgerColors.Neutral,
                                        maxLines = 2,
                                        modifier = Modifier.weight(0.42f)
                                    )
                                    Text(
                                        text = "¥" + formatCents(line.amountCents),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (line.countsInTotal)
                                            LedgerColors.OnSurface else LedgerColors.Neutral,
                                        modifier = Modifier.weight(0.26f)
                                    )
                                    Text(
                                        text = line.ids.size.toString() + " 笔",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (line.countsInTotal)
                                            LedgerColors.OnSurface else LedgerColors.Neutral,
                                        modifier = Modifier.weight(0.14f)
                                    )
                                    Text(
                                        text = if (line.countsInTotal) "计入" else "仅诊断",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (line.countsInTotal)
                                            LedgerColors.OnSurface else LedgerColors.Neutral,
                                        modifier = Modifier.weight(0.18f)
                                    )
                                }
                            }
                            Text(
                                text = "台账标记 " + breakdown.statExcludedCount + " 笔 · 币种构成 " +
                                    breakdown.currencyCounts.entries.joinToString { it.key + "×" + it.value },
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                            OutlinedTextField(
                                value = bankText,
                                onValueChange = { bankText = it },
                                label = { Text("填入银行本期应还额（元）") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                            )
                            if (bankCents != null) {
                                val delta = bankCents - appCents
                                Text(
                                    text = "Δ 银行 − App = " + (if (delta < 0) "−" else "") +
                                        formatCents(Math.abs(delta)) + " 元（只读，不改账本）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LedgerColors.OnSurface
                                )
                                candidates.forEach { c ->
                                    Text(
                                        text = c.reason +
                                            (if (c.magnitudeCents > 0L)
                                                "（约 ¥" + formatCents(c.magnitudeCents) + "）" else ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LedgerColors.Neutral,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                            // 第 173 批：导出当前查看的这一期，SAF 由使用者自选位置。
                            Text(
                                text = "▸ 导出本期核对 CSV（供会话侧复算）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = row != null && breakdown != null) {
                                        val r = row ?: return@clickable
                                        val b = breakdown ?: return@clickable
                                        val bytes = BillingPeriodExportCodec.encode(
                                            buildExportModel(
                                                accountId = state.accountId,
                                                accountName = state.accountName,
                                                period = r.period,
                                                breakdown = b,
                                                appAmountCents = appCents,
                                                recordCount = details.size,
                                                installmentCents = r.installmentCents,
                                                bankDueCents = bankCents,
                                                exportRows = exportRows,
                                                inPeriodIds = ids,
                                                plans = state.installmentPlans
                                            )
                                        )
                                        pendingBytes = bytes
                                        exportLauncher.launch(
                                            "offline-ledger-billing-" + r.period.yearMonth + ".csv"
                                        )
                                    }
                                    .padding(vertical = 6.dp)
                            )
                            exportMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                            }
                        }
                    }
                }
                if (focusKey != null) {
                    item {
                        Text(
                            text = "← 返回全部逐笔（当前只看该构成行）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { focusKey = null }
                                .padding(vertical = 6.dp)
                        )
                    }
                }
                items(shown, key = { it.id }) { r ->
                    RecordListRowCard(
                        row = r.toListRow(),
                        showDate = true,
                        onClick = { onOpenRecord(r.id) }
                    )
                }
            }
            if (details.isEmpty()) {
                Text(
                    text = "该期没有逐笔流水",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
    }
}

/** 第 173 批：把当前一屏的内存数据组装成导出模型，MUST NOT 重算区间或写库。 */
private fun buildExportModel(
    accountId: Long,
    accountName: String,
    period: BillingPeriod,
    breakdown: BillingBreakdown,
    appAmountCents: Long,
    recordCount: Int,
    installmentCents: Long,
    bankDueCents: Long?,
    exportRows: List<RecordRow>,
    inPeriodIds: List<Long>,
    plans: List<InstallmentPlan>
): BillingExportModel {
    val inPeriod = inPeriodIds.toSet()
    val shifted = breakdown.shiftedIds.toSet()
    val excluded = breakdown.excludedIds.toSet()
    val records = exportRows.map { r ->
        val kind = if (r.id in inPeriod) BillingRowKind.IN_PERIOD
        else if (r.id in shifted) BillingRowKind.SHIFTED_NEXT
        else if (r.id in excluded) BillingRowKind.EXCLUDED_INSTALLMENT
        else BillingRowKind.TRANSFER_EXCLUDED
        BillingExportRecord(
            id = r.id,
            localDate = r.localDate,
            timestamp = r.timestamp,
            type = r.type,
            amountCents = r.amountCents,
            currencyCode = breakdown.currencyByRecordId[r.id] ?: LedgerCurrency.DEFAULT,
            discountCents = r.discountCents,
            feeCents = r.feeCents,
            fromAccount = r.fromAccountName ?: "",
            toAccount = r.toAccountName ?: "",
            counterparty = r.counterparty,
            description = r.description,
            note = r.note,
            excludeFromStats = r.excludeFromStats,
            rowKind = kind
        )
    }
    // 与 BillingCycle.installmentCentsInRange 同口径：!settled + 出账日落在区间内。
    val installments = plans.filter { !it.settled }.flatMap { plan ->
        (1..plan.totalPeriods).mapNotNull { k ->
            val d = InstallmentMath.periodBillingDate(plan, k)
            if (d in period.fromLocalDate..period.toLocalDate)
                BillingExportInstallment(
                    plan.id, plan.recordId, k, d, plan.perPeriodCents, plan.settled
                )
            else null
        }
    }
    return BillingExportModel(
        accountId = accountId,
        accountName = accountName,
        period = period,
        breakdown = breakdown,
        appAmountCents = appAmountCents,
        recordCount = recordCount,
        installmentCents = installmentCents,
        bankDueCents = bankDueCents,
        records = records,
        installments = installments,
        exportedAtEpochMilli = System.currentTimeMillis()
    )
}

/** 元 → 分，页面内纯解析；MUST NOT 落盘、MUST NOT 参与余额与统计。 */
private fun parseYuanToCents(text: String): Long? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val parts = t.split(".")
    if (parts.size > 2) return null
    val yuan = parts[0].toLongOrNull() ?: return null
    if (parts[0].any { !it.isDigit() }) return null
    val frac = if (parts.size == 2) parts[1] else ""
    if (frac.length > 2 || frac.any { !it.isDigit() }) return null
    return yuan * 100L + (frac.padEnd(2, '0').toLongOrNull() ?: 0L)
}
