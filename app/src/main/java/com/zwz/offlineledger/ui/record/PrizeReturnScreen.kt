package com.zwz.offlineledger.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.splitTagNames
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.engine.CostNet
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.ui.components.AccountSelectDialog
import com.zwz.offlineledger.ui.components.CategorySelectDialog
import com.zwz.offlineledger.ui.settings.SettingsPageTopBar
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset

/**
 * 第 150 批：中奖返款独立全屏页。
 *
 * 由支出详情页并列入口进入，**只新增一条 INCOME**，成本支出是记一笔
 * 原页面已写好的普通流水，本页 MUST NOT 改动它、MUST NOT 再写一条支出。
 * 到账填**毛额**；对方 / 描述 / 备注 / 标签默认继承原支出且可改。
 *
 * 组件全部复用现成出口：AccountSelectDialog / CategorySelectDialog /
 * TagPickerDialog / DateTimeRow / LedgerDatePicker / Cents.fromYuan。
 * MUST NOT 用 DropdownMenu 自糊选择器，MUST NOT 用 AlertDialog 塞这些字段。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PrizeReturnScreen(
    original: RecordRow,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { LedgerDi.entryPoint(context).ledgerRepository() }
    val scope = rememberCoroutineScope()

    var accounts by remember { mutableStateOf(emptyList<AccountEntity>()) }
    var incomeCategories by remember { mutableStateOf(emptyList<CategoryEntity>()) }
    LaunchedEffect(Unit) {
        accounts = repo.accountsForPicker()
        incomeCategories = repo.categoriesForPicker(RecordType.INCOME)
    }

    var amountText by remember { mutableStateOf("") }
    /** 到账账户默认原支出付款账户（多数人原路到账），可用现成选择器改。 */
    var accountId by remember { mutableStateOf(original.fromAccountId) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var timestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    // 第 150 批：四个字段默认继承原支出，可改
    var counterparty by remember { mutableStateOf(original.counterparty) }
    var description by remember { mutableStateOf(original.description) }
    var note by remember { mutableStateOf(original.note) }
    var tags by remember { mutableStateOf(splitTagNames(original.tagNames.orEmpty())) }
    var error by remember { mutableStateOf("") }

    var showAccountPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showTagPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val zoned = Instant.ofEpochMilli(timestamp).atZone(LedgerClock.zoneId)
    val localDate = LedgerClock.fromEpochMilli(timestamp).localDate
    val todayLocalDate = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
    val timeLabel = "%02d:%02d".format(zoned.hour, zoned.minute)

    val accountName = accounts.firstOrNull { it.id == accountId }
        ?.let { accountBaseLabel(it) } ?: "请选择"
    val categoryName = incomeCategories.firstOrNull { it.id == categoryId }?.name ?: "请选择"
    val preview = runCatching {
        val gross = Cents.fromYuan(amountText).value
        val cost = original.amountCents
        "净收入 " + Cents(CostNet.netIncome(gross, cost)).toYuanString() +
            " 元 / 净支出 " + Cents(CostNet.netExpense(gross, cost)).toYuanString() + " 元"
    }.getOrDefault("填到账金额后显示净结果")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsPageTopBar("中奖返款", onBack)
        Text(
            text = "原支出 " + Cents(original.amountCents).toYuanString() +
                " 元。这里只填银行到账的那一笔，系统自动关联两条流水；" +
                "到账小于成本也能记。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("到账金额（元，填毛额）") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("到账账户：$accountName", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showAccountPicker = true }) { Text("选择") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("收入分类：$categoryName", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showCategoryPicker = true }) { Text("选择") }
        }
        DateTimeRow(
            localDate = localDate,
            timeLabel = timeLabel,
            isToday = localDate == todayLocalDate,
            onPick = { showDatePicker = true },
            onPickTime = { showTimePicker = true },
            onToday = { timestamp = System.currentTimeMillis() }
        )
        OutlinedTextField(
            value = counterparty, onValueChange = { counterparty = it },
            label = { Text("交易对方（默认继承）") }, modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = description, onValueChange = { description = it },
            label = { Text("描述（默认继承）") }, modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = note, onValueChange = { note = it },
            label = { Text("备注（默认继承）") }, modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (tags.isEmpty()) "标签：无" else "标签：" + tags.joinToString("、"),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = { showTagPicker = true }) { Text("标签") }
        }
        Text(preview, style = MaterialTheme.typography.bodySmall)
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                scope.launch {
                    val outcome = runCatching {
                        val cents = Cents.fromYuan(amountText).value
                        require(cents > 0L) { "到账金额必须大于 0" }
                        val aid = accountId ?: throw IllegalStateException("请选择到账账户")
                        repo.recordPrizeReturn(
                            originalId = original.id,
                            incomeCents = cents,
                            toAccountId = aid,
                            atEpochMilli = timestamp,
                            incomeCategoryId = categoryId,
                            counterparty = counterparty,
                            description = description,
                            note = note,
                            tagNames = tags
                        )
                    }
                    val id = outcome.getOrNull()
                    when {
                        outcome.isFailure -> error = "输入有误：" + outcome.exceptionOrNull()?.message
                        id == null -> error = "保存失败：原支出无效、已记录过返款，或账户币种不一致"
                        else -> { error = ""; onSaved() }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) { Text("保存（只新增一条到账流水）") }
    }

    if (showAccountPicker) {
        AccountSelectDialog(
            accounts = accounts,
            selectedId = accountId,
            allowNone = false,
            title = "中奖到账账户",
            onSelect = { id -> if (id != null) accountId = id; showAccountPicker = false },
            onDismiss = { showAccountPicker = false }
        )
    }
    if (showCategoryPicker) {
        CategorySelectDialog(
            categories = incomeCategories,
            type = RecordType.INCOME,
            selectedId = categoryId,
            allowAll = false,
            title = "收入分类",
            onSelect = { choice -> categoryId = choice.categoryId; showCategoryPicker = false },
            onDismiss = { showCategoryPicker = false }
        )
    }
    if (showTagPicker) {
        TagPickerDialog(
            selected = tags,
            onTagsChange = { tags = it },
            onDismiss = { showTagPicker = false }
        )
    }
    if (showDatePicker) {
        LedgerDatePicker(
            timestamp = timestamp,
            onDismiss = { showDatePicker = false },
            onConfirm = { millis ->
                val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                timestamp = day.atTime(zoned.hour, zoned.minute)
                    .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
                showDatePicker = false
            }
        )
    }
    if (showTimePicker) {
        showTimePicker = false
        android.app.TimePickerDialog(
            context,
            { _, hour, minute ->
                val day = Instant.ofEpochMilli(timestamp).atZone(LedgerClock.zoneId).toLocalDate()
                timestamp = day.atTime(hour, minute)
                    .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
            },
            zoned.hour, zoned.minute, true
        ).show()
    }
}
