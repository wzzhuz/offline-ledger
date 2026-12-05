package com.zwz.offlineledger.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.engine.CostNet
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.settings.SettingsPageTopBar
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 第 149 批：本金回收一笔式录入。
 *
 * 只填「付款账户 / 成本 / 成本时间」与「收款账户 / 到账 / 到账时间」，
 * 净结果由 CostNet 派生，MUST NOT 提供净额输入框。
 * 一次保存落恰好两条流水，与银行逐笔一致；到账 < 成本（中奖 5 / 成本 10）放行。
 */
private val TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun nowText(): String =
    LocalDateTime.now().format(TIME_FMT)

private fun yuanToCents(text: String): Long {
    val bd = BigDecimal(text.trim())
    require(bd > BigDecimal.ZERO) { "金额必须大于 0" }
    return bd.movePointRight(2).longValueExact()
}

private fun textToEpoch(text: String): Long =
    LocalDateTime.parse(text.trim(), TIME_FMT)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
private fun Picker(
    label: String,
    options: List<Pair<Long, String>>,
    selectedId: Long?,
    onSelect: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val name = options.firstOrNull { it.first == selectedId }?.second ?: "请选择"
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(name)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, n) ->
                DropdownMenuItem(
                    text = { Text(n) },
                    onClick = { onSelect(id); expanded = false }
                )
            }
        }
    }
}

@Composable
fun CostRecoveryScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { LedgerDi.entryPoint(context).ledgerRepository() }
    val scope = rememberCoroutineScope()

    var accounts by remember { mutableStateOf(emptyList<Pair<Long, String>>()) }
    var expenseCats by remember { mutableStateOf(emptyList<Pair<Long, String>>()) }
    var incomeCats by remember { mutableStateOf(emptyList<Pair<Long, String>>()) }
    LaunchedEffect(Unit) {
        accounts = repo.accountsForPicker().map { it.id to it.name }
        expenseCats = repo.categoriesForPicker(RecordType.EXPENSE).map { it.id to it.name }
        incomeCats = repo.categoriesForPicker(RecordType.INCOME).map { it.id to it.name }
    }

    var costAccountId by remember { mutableStateOf<Long?>(null) }
    var incomeAccountId by remember { mutableStateOf<Long?>(null) }
    var costCategoryId by remember { mutableStateOf<Long?>(null) }
    var incomeCategoryId by remember { mutableStateOf<Long?>(null) }
    var costAmount by remember { mutableStateOf("") }
    var incomeAmount by remember { mutableStateOf("") }
    var costTime by remember { mutableStateOf(nowText()) }
    var incomeTime by remember { mutableStateOf(nowText()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    val preview by remember(costAmount, incomeAmount) {
        mutableStateOf(runCatching {
            val c = yuanToCents(costAmount)
            val i = yuanToCents(incomeAmount)
            CostNet.netIncome(i, c) to CostNet.netExpense(i, c)
        }.getOrDefault(0L to 0L))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SettingsPageTopBar("本金回收", onBack)
        Text(
            "银行两笔流水各记一条：成本从付款账户扣、到账进收款账户。" +
                "明细仍是 2 条，统计只认净结果。到账小于成本也能记。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )

        Picker("付款账户（成本）", accounts, costAccountId) { costAccountId = it }
        OutlinedTextField(
            value = costAmount, onValueChange = { costAmount = it },
            label = { Text("成本金额（元）") }, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = costTime, onValueChange = { costTime = it },
            label = { Text("成本时间 yyyy-MM-dd HH:mm") }, modifier = Modifier.fillMaxWidth()
        )
        Picker("成本分类（支出侧）", expenseCats, costCategoryId) { costCategoryId = it }

        Picker("收款账户（到账）", accounts, incomeAccountId) { incomeAccountId = it }
        OutlinedTextField(
            value = incomeAmount, onValueChange = { incomeAmount = it },
            label = { Text("到账金额（元）") }, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = incomeTime, onValueChange = { incomeTime = it },
            label = { Text("到账时间 yyyy-MM-dd HH:mm") }, modifier = Modifier.fillMaxWidth()
        )
        Picker("收入分类", incomeCats, incomeCategoryId) { incomeCategoryId = it }
        OutlinedTextField(
            value = note, onValueChange = { note = it },
            label = { Text("备注（可选）") }, modifier = Modifier.fillMaxWidth()
        )

        Text(
            "统计预览：净收入 " + preview.first + " 分 / 净支出 " + preview.second + " 分",
            style = MaterialTheme.typography.bodySmall
        )
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                scope.launch {
                    val outcome = runCatching {
                        val c = yuanToCents(costAmount)
                        val i = yuanToCents(incomeAmount)
                        val ca = costAccountId ?: error("请选择付款账户")
                        val ia = incomeAccountId ?: error("请选择收款账户")
                        repo.insertNetIncomeWithCost(
                            costAccountId = ca,
                            costCents = c,
                            costAtEpochMilli = textToEpoch(costTime),
                            costCategoryId = costCategoryId,
                            incomeAccountId = ia,
                            incomeCents = i,
                            incomeAtEpochMilli = textToEpoch(incomeTime),
                            incomeCategoryId = incomeCategoryId,
                            note = note
                        )
                    }
                    val id = outcome.getOrNull()
                    when {
                        outcome.isFailure -> error = "输入有误：" + outcome.exceptionOrNull()?.message
                        id == null -> error = "保存失败：账户不存在或两账户币种不同"
                        else -> { error = ""; onSaved() }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) { Text("保存（生成两条银行对齐流水）") }
    }
}
