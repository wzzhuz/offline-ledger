package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.data.local.entity.SecurityAnalysisEntity
import com.zwz.offlineledger.engine.AnnualizedTriple
import com.zwz.offlineledger.engine.InvestmentAnalysisEngine
import com.zwz.offlineledger.engine.InvestmentAnnualized
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.ledgerFactory
import java.time.LocalDate
import java.time.ZoneId

/** yyyyMMdd 文本 → 当日 0 点 epoch milli（Asia/Shanghai，与项目默认时区一致）。 */
private fun epochOfDay(text: String, fallback: Long): Long {
    val d = text.trim()
    if (d.length != 8) return fallback
    return try {
        val ld = LocalDate.of(d.substring(0, 4).toInt(), d.substring(4, 6).toInt(), d.substring(6, 8).toInt())
        ld.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
    } catch (e: Exception) {
        fallback
    }
}

private fun stamp(at: Long): String =
    java.time.Instant.ofEpochMilli(at).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().toString()

private fun yuan(cents: Long): String = formatCents(cents) + " 元"

private fun pct(rate: Double?): String =
    if (rate == null) InvestmentAnnualized.NOT_APPLICABLE
    else String.format("%.2f%%", rate * 100.0)

/**
 * 第 199 批：投资账户详情下三个只读分析区块。
 * 两张独立表承载，不入流水、不参与统计；交叉验证结果只提示、零写主账本。
 * 4 Tab 骨架、主导航、默认记账路径一律不动。
 */
@Composable
fun InvestmentAnalysisSection(
    accountId: Long,
    onChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val vm: InvestmentAnalysisViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            InvestmentAnalysisViewModel(ep.investmentAnalysisDao(), ep.ledgerRepository())
        }
    )
    val state by vm.state.collectAsState()
    LaunchedEffect(accountId) { vm.load(accountId) }

    var showKnot by remember { mutableStateOf(false) }
    var editKnotId by remember { mutableStateOf(0L) }
    var knotDate by remember { mutableStateOf("") }
    var knotRemaining by remember { mutableStateOf("") }
    var knotNote by remember { mutableStateOf("") }
    var showSecurity by remember { mutableStateOf(false) }
    var editSecurityId by remember { mutableStateOf(0L) }
    var secName by remember { mutableStateOf("") }
    var secBuyDate by remember { mutableStateOf("") }
    var secSellDate by remember { mutableStateOf("") }
    var secBuyAmount by remember { mutableStateOf("") }
    var secClearAmount by remember { mutableStateOf("") }
    var secFee by remember { mutableStateOf("") }
    var secMark by remember { mutableStateOf("") }
    var secMarkDate by remember { mutableStateOf("") }
    var markTarget by remember { mutableStateOf<Long?>(null) }
    var markInput by remember { mutableStateOf("") }
    var markDateInput by remember { mutableStateOf("") }
    var showConfig by remember { mutableStateOf(false) }
    var fixedInput by remember { mutableStateOf("100.00") }
    var relInput by remember { mutableStateOf("1") }
    var error by remember { mutableStateOf<String?>(null) }

    fun cents(text: String, blankZero: Boolean = false): Long {
        if (text.isBlank() && blankZero) return 0L
        return Cents.fromYuan(text).value
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ===== 区块 1：打结点 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("打结点", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        editKnotId = 0L; knotDate = ""; knotRemaining = ""; knotNote = ""
                        showKnot = true
                    }) { Text("新增 ›") }
                }
                Text("独立表 / 不入流水 / 不参与统计",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.timeline.isEmpty()) {
                    Text("暂无打结点", style = MaterialTheme.typography.bodySmall)
                }
                state.timeline.forEach { a ->
                    Spacer(Modifier.height(8.dp))
                    Text(stamp(a.knot.knotAt) + " · 剩余 " + yuan(a.knot.remainingCents),
                        style = MaterialTheme.typography.bodyMedium)
                    Text("净投入 " + yuan(a.netInCents) + " · 假设全部取回收益 " + yuan(a.gainCents),
                        style = MaterialTheme.typography.bodySmall)
                    AnnualizedRow(a.triple)
                    a.vsPrevious?.let { d ->
                        Text("与上一个：Δ剩余 " + yuan(d.deltaRemainingCents) +
                            " / Δ收益 " + yuan(d.deltaGainCents) +
                            " / 区间净投入 " + yuan(d.intervalNetInCents) +
                            " / 本区间年化 " + pct(d.intervalAnnualRate),
                            style = MaterialTheme.typography.labelSmall)
                        Text(d.denominatorLabel, style = MaterialTheme.typography.labelSmall)
                    }
                    Row {
                        TextButton(onClick = {
                            editKnotId = a.knot.id
                            knotDate = stamp(a.knot.knotAt).replace("-", "")
                            knotRemaining = formatCents(a.knot.remainingCents)
                            knotNote = a.knot.note
                            showKnot = true
                        }) { Text("编辑") }
                        TextButton(onClick = { vm.deleteKnot(accountId, a.knot.id); onChanged() }) {
                            Text("删除")
                        }
                    }
                }
            }
        }

        // ===== 区块 2：股票分析 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("股票分析", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        editSecurityId = 0L
                        secName = ""; secBuyDate = ""; secSellDate = ""
                        secBuyAmount = ""; secClearAmount = ""; secFee = ""
                        secMark = ""; secMarkDate = ""
                        showSecurity = true
                    }) { Text("新增 ›") }
                }
                Text("独立表 / 清仓已实现 + 未清仓浮动（手填市值与估值日）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.securities.isEmpty()) {
                    Text("暂无股票分析行", style = MaterialTheme.typography.bodySmall)
                }
                state.securities.forEach { s ->
                    Spacer(Modifier.height(8.dp))
                    val gain = InvestmentAnalysisEngine.realizedGain(s) +
                        InvestmentAnalysisEngine.floatingGain(s)
                    Text(s.name + if (s.closed) " · 已清仓" else " · 未清仓",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("买入 " + yuan(s.buyAmountCents) + " · 手续费 " + yuan(s.feeCents) +
                        " · 收益 " + yuan(gain), style = MaterialTheme.typography.bodySmall)
                    if (!s.closed) {
                        Text("当前市值 " + (s.markValueCents?.let { yuan(it) } ?: "未填写") +
                            " · 估值日 " + (s.markAt?.let { stamp(it) } ?: "未填写"),
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Row {
                        if (!s.closed) {
                            TextButton(onClick = {
                                markTarget = s.id
                                markInput = s.markValueCents?.let { formatCents(it) } ?: ""
                                markDateInput = s.markAt?.let { stamp(it).replace("-", "") } ?: ""
                            }) { Text("填市值") }
                        }
                        TextButton(onClick = {
                            vm.deleteSecurity(accountId, s.id); onChanged()
                        }) { Text("删除") }
                    }
                }
            }
        }

        // ===== 区块 3：交叉验证 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("交叉验证", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        fixedInput = formatCents(state.config.fixedThresholdCents)
                        relInput = String.format("%.2f", state.config.relativeThreshold * 100.0)
                        showConfig = true
                    }) { Text("阈值设置 ›") }
                }
                val c = state.check
                if (c == null) {
                    Text("先新增一个打结点即可验证", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("损益线：Σ股票累计盈亏 " + yuan(c.stockGainTotalCents) +
                        " vs 打结点收益 " + yuan(c.knotGainCents) +
                        " → 差额 " + yuan(c.gainLineDiffCents),
                        style = MaterialTheme.typography.bodySmall)
                    Text("余额线：Σ市值 " + yuan(c.markValueTotalCents) +
                        " + 隐含现金 " + yuan(c.impliedCashCents) +
                        " vs 剩余 " + yuan(state.knots.last().remainingCents) +
                        " → 差额 " + yuan(c.balanceLineDiffCents),
                        style = MaterialTheme.typography.bodySmall)
                    Text("阈值 " + yuan(c.thresholdCents) + " · " +
                        if (c.exceeded) "不一致（仅提示，不入库）" else "一致",
                        style = MaterialTheme.typography.bodyMedium)
                    if (c.exceeded) {
                        c.reasons.forEach { r ->
                            Text("· " + r, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    // ---- 打结点表单 ----
    if (showKnot) {
        AlertDialog(
            onDismissRequest = { showKnot = false },
            title = { Text(if (editKnotId == 0L) "新增打结点" else "编辑打结点") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = knotDate, onValueChange = { knotDate = it },
                        label = { Text("时刻 yyyyMMdd") }, singleLine = true)
                    OutlinedTextField(value = knotRemaining, onValueChange = { knotRemaining = it },
                        label = { Text("当前剩余金额（元）") }, singleLine = true)
                    OutlinedTextField(value = knotNote, onValueChange = { knotNote = it },
                        label = { Text("备注") }, singleLine = true)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val r = runCatching {
                        val at = if (knotDate.isBlank()) System.currentTimeMillis()
                            else epochOfDay(knotDate, System.currentTimeMillis())
                        vm.saveKnot(accountId, editKnotId, at, cents(knotRemaining), knotNote)
                        showKnot = false; error = null; onChanged()
                    }
                    error = r.exceptionOrNull()?.message ?: if (r.isSuccess) null else "输入非法"
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showKnot = false }) { Text("取消") } }
        )
    }

    // ---- 股票分析表单 ----
    if (showSecurity) {
        AlertDialog(
            onDismissRequest = { showSecurity = false },
            title = { Text("新增股票分析") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = secName, onValueChange = { secName = it },
                        label = { Text("名称 / 代码") }, singleLine = true)
                    OutlinedTextField(value = secBuyDate, onValueChange = { secBuyDate = it },
                        label = { Text("买入日期 yyyyMMdd") }, singleLine = true)
                    OutlinedTextField(value = secSellDate, onValueChange = { secSellDate = it },
                        label = { Text("卖出日期 yyyyMMdd（可空）") }, singleLine = true)
                    OutlinedTextField(value = secBuyAmount, onValueChange = { secBuyAmount = it },
                        label = { Text("买入金额（元）") }, singleLine = true)
                    OutlinedTextField(value = secClearAmount, onValueChange = { secClearAmount = it },
                        label = { Text("最终清仓金额（元，可空）") }, singleLine = true)
                    OutlinedTextField(value = secFee, onValueChange = { secFee = it },
                        label = { Text("手续费（元）") }, singleLine = true)
                    OutlinedTextField(value = secMark, onValueChange = { secMark = it },
                        label = { Text("当前市值（元，未清仓填）") }, singleLine = true)
                    OutlinedTextField(value = secMarkDate, onValueChange = { secMarkDate = it },
                        label = { Text("估值日 yyyyMMdd（可空）") }, singleLine = true)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val r = runCatching {
                        val buyAt = epochOfDay(secBuyDate, System.currentTimeMillis())
                        val sellAt = secSellDate.takeIf { it.isNotBlank() }
                            ?.let { epochOfDay(it, buyAt) }
                        val markAt = secMarkDate.takeIf { it.isNotBlank() }
                            ?.let { epochOfDay(it, System.currentTimeMillis()) }
                        val e = SecurityAnalysisEntity(
                            id = editSecurityId, accountId = accountId, name = secName,
                            buyAt = buyAt, sellAt = sellAt,
                            buyAmountCents = cents(secBuyAmount),
                            clearAmountCents = secClearAmount.takeIf { it.isNotBlank() }
                                ?.let { cents(it) },
                            feeCents = cents(secFee, blankZero = true),
                            markValueCents = secMark.takeIf { it.isNotBlank() }
                                ?.let { cents(it) },
                            markAt = markAt, createdAt = System.currentTimeMillis()
                        )
                        vm.saveSecurity(accountId, e)
                        showSecurity = false; error = null; onChanged()
                    }
                    error = r.exceptionOrNull()?.message ?: if (r.isSuccess) null else "输入非法"
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showSecurity = false }) { Text("取消") } }
        )
    }

    // ---- 未清仓市值填写（带估值日） ----
    val target = markTarget?.let { id -> state.securities.firstOrNull { it.id == id } }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { markTarget = null },
            title = { Text("填写当前市值 · " + target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = markInput, onValueChange = { markInput = it },
                        label = { Text("当前市值（元）") }, singleLine = true)
                    OutlinedTextField(value = markDateInput, onValueChange = { markDateInput = it },
                        label = { Text("估值日 yyyyMMdd") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val r = runCatching {
                        vm.markValue(
                            accountId, target, cents(markInput),
                            if (markDateInput.isBlank()) System.currentTimeMillis()
                            else epochOfDay(markDateInput, System.currentTimeMillis())
                        )
                        markTarget = null; error = null; onChanged()
                    }
                    error = r.exceptionOrNull()?.message ?: if (r.isSuccess) null else "输入非法"
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { markTarget = null }) { Text("取消") } }
        )
    }

    // ---- 阈值设置 ----
    if (showConfig) {
        AlertDialog(
            onDismissRequest = { showConfig = false },
            title = { Text("交叉验证阈值") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("|差额| > max(固定阈值, 相对阈值 × max(|净投入|, 1元))",
                        style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(value = fixedInput, onValueChange = { fixedInput = it },
                        label = { Text("固定阈值（元）") }, singleLine = true)
                    OutlinedTextField(value = relInput, onValueChange = { relInput = it },
                        label = { Text("相对阈值（%）") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setConfig(accountId, fixedInput, relInput)
                    showConfig = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showConfig = false }) { Text("取消") } }
        )
    }
}

/** 三口径并列展示；各自标注适用条件，不提供「最优口径」单选。 */
@Composable
private fun AnnualizedRow(t: AnnualizedTriple) {
    Column {
        Text(InvestmentAnnualized.SIMPLE_LABEL + " " + pct(t.simple),
            style = MaterialTheme.typography.labelSmall)
        Text(InvestmentAnnualized.CAGR_LABEL + " " + pct(t.cagr) +
            "（一次性投入、末端全部取回）", style = MaterialTheme.typography.labelSmall)
        Text(InvestmentAnnualized.XIRR_LABEL + " " +
            (if (t.xirrDegraded) InvestmentAnnualized.NOT_APPLICABLE + "（降级展示前两种）"
            else pct(t.xirr)) + "（分批进出）", style = MaterialTheme.typography.labelSmall)
    }
}
