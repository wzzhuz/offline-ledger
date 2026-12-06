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
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.CategoryEntity
import com.zwz.offlineledger.data.model.AccountType
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.engine.WalletOffsetMath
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
 * 第 158 批：用立减金抵扣（权益钱包优先）独立全屏页。
 *
 * 由记一笔 EXPENSE 的 chips 栏进入，**不复用 RecordEditorViewModel.save()**：
 * 权益抵扣要按原价拆 1~2 条普通 EXPENSE，与既有「实付 + 优惠」语义相反，
 * 混进 save() 会污染编辑态 / 分期 / 来源 / 附加金额校验。
 *
 * 组件全部复用现成出口：AccountSelectDialog / CategorySelectDialog /
 * TagPickerDialog / DateTimeRow / LedgerDatePicker / Cents.fromYuan。
 * MUST NOT 用 DropdownMenu 自糊选择器，MUST NOT 静默拆两条。
 */
@Composable
fun WalletOffsetScreen(
    initialAmountYuan: String,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { LedgerDi.entryPoint(context).ledgerRepository() }
    val scope = rememberCoroutineScope()

    var amountText by remember { mutableStateOf(initialAmountYuan) }
    var walletAccountId by remember { mutableStateOf<Long?>(null) }
    var actualAccountId by remember { mutableStateOf<Long?>(null) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var timestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var counterparty by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(emptyList<String>()) }
    var error by remember { mutableStateOf("") }

    var showWalletPicker by remember { mutableStateOf(false) }
    var showActualPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showTagPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val wallet = accounts.firstOrNull { it.id == walletAccountId }
    val actual = accounts.firstOrNull { it.id == actualAccountId }
    val walletCandidates = accounts.filter { a ->
        !a.isArchived && a.type == AccountType.PREPAID &&
            (actual == null || a.currencyCode == actual.currencyCode)
    }
    val actualCandidates = accounts.filter { a ->
        !a.isArchived && a.id != walletAccountId &&
            (wallet == null || a.currencyCode == wallet.currencyCode)
    }
    val expenseCategories = categories.filter { it.type == RecordType.EXPENSE && !it.isArchived }

    val zoned = Instant.ofEpochMilli(timestamp).atZone(LedgerClock.zoneId)
    val localDate = LedgerClock.fromEpochMilli(timestamp).localDate
    val todayLocalDate = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
    val timeLabel = "%02d:%02d".format(zoned.hour, zoned.minute)

    // 预览用账户余额缓存；写库时 Repository 以 expectedBalances() 为真相源重算。
    val preview = runCatching {
        val gross = Cents.fromYuan(amountText).value
        val s = WalletOffsetMath.split(wallet?.balanceCents ?: 0L, gross)
        if (s == null) "立减金余额不足或金额非法，请检查"
        else "原价 " + Cents(gross).toYuanString() + " 元 / 立减金 " +
            Cents(s.walletCents).toYuanString() + " 元 / 实付 " +
            Cents(s.actualCents).toYuanString() + " 元"
    }.getOrDefault("填原价并选好立减金账户后显示抵扣预览")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsPageTopBar("用立减金抵扣", onBack)
        Text(
            text = "立减金充足时 100% 优先使用，余额不够才同时从实际账户扣。" +
                "银行流水按账户分别对账，统计按原价记支出。",
            style = MaterialTheme.typography.bodySmall,
            color = LedgerColors.Neutral
        )
        OutlinedTextField(
            value = amountText, onValueChange = { amountText = it },
            label = { Text("账单原价（元）") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("立减金账户：${wallet?.let { accountBaseLabel(it) } ?: "请选择"}",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showWalletPicker = true }) { Text("选择") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("实付账户：${actual?.let { accountBaseLabel(it) } ?: "请选择"}",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { showActualPicker = true }) { Text("选择") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            val name = expenseCategories.firstOrNull { it.id == categoryId }?.name ?: "请选择"
            Text("支出分类：$name", modifier = Modifier.weight(1f),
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
            label = { Text("交易对方") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description, onValueChange = { description = it },
            label = { Text("描述") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = note, onValueChange = { note = it },
            label = { Text("备注") }, modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(if (tags.isEmpty()) "标签：无" else "标签：" + tags.joinToString("、"),
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { showTagPicker = true }) { Text("标签") }
        }
        Text(preview, style = MaterialTheme.typography.bodyLarge)
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                scope.launch {
                    val outcome = runCatching {
                        val cents = Cents.fromYuan(amountText).value
                        require(cents > 0L) { "账单原价必须大于 0" }
                        val wid = walletAccountId ?: throw IllegalStateException("请选择立减金账户")
                        val aid = actualAccountId ?: throw IllegalStateException("请选择实付账户")
                        val id = repo.recordWalletOffset(
                            originalCents = cents,
                            walletAccountId = wid,
                            actualAccountId = aid,
                            atEpochMilli = timestamp,
                            categoryId = categoryId,
                            rootCategoryId = null,
                            counterparty = counterparty.trim(),
                            description = description.trim(),
                            note = note.trim(),
                            tagNames = tags
                        )
                        require(id != null) {
                            "保存失败：权益余额不足、账户币种不一致或账户已归档"
                        }
                        id
                    }
                    when {
                        outcome.isFailure -> error =
                            "输入有误：" + outcome.exceptionOrNull()?.message
                        else -> { error = ""; onSaved() }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) { Text("保存（按预览抵扣，只新增 1~2 条支出）") }
    }

    if (showWalletPicker) {
        AccountSelectDialog(
            accounts = walletCandidates, selectedId = walletAccountId,
            allowNone = false, title = "立减金账户",
            onSelect = { id -> if (id != null) walletAccountId = id; showWalletPicker = false },
            onDismiss = { showWalletPicker = false }
        )
    }
    if (showActualPicker) {
        AccountSelectDialog(
            accounts = actualCandidates, selectedId = actualAccountId,
            allowNone = false, title = "实付账户",
            onSelect = { id -> if (id != null) actualAccountId = id; showActualPicker = false },
            onDismiss = { showActualPicker = false }
        )
    }
    if (showCategoryPicker) {
        CategorySelectDialog(
            categories = expenseCategories, type = RecordType.EXPENSE,
            selectedId = categoryId, allowAll = false, title = "支出分类",
            onSelect = { choice -> categoryId = choice.categoryId; showCategoryPicker = false },
            onDismiss = { showCategoryPicker = false }
        )
    }
    if (showTagPicker) {
        TagPickerDialog(selected = tags, onTagsChange = { tags = it },
            onDismiss = { showTagPicker = false })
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
                val day = Instant.ofEpochMilli(timestamp)
                    .atZone(LedgerClock.zoneId).toLocalDate()
                timestamp = day.atTime(hour, minute)
                    .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
            },
            zoned.hour, zoned.minute, true
        ).show()
    }
}
