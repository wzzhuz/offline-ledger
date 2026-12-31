package com.zwz.offlineledger.ui.detail

import com.zwz.offlineledger.ui.assets.accountBaseLabel
import com.zwz.offlineledger.ui.record.PrizeReturnScreen
import com.zwz.offlineledger.ui.record.GiftRebateScreen
import com.zwz.offlineledger.ui.components.AccountSelectDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.record.InvestmentLotSummary
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.ui.record.DateTimeRow
import com.zwz.offlineledger.ui.record.LedgerDatePicker
import java.time.Instant
import java.time.ZoneOffset
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.launch

/**
 * 第 166 批：顶层复用的「交易详情」宿主。
 *
 * 原第 45 批起这段状态一直绑在 DetailScreen 的 actionRow 上，
 * 导致统计页 / 账户详情页 / 虚拟账本页点行只能直接开编辑器。
 * 本批把它抽到 LedgerApp 顶层（与 RecordEditorDialog 同级），
 * 四处入口共用同一份详情页；编辑降级为锁图标的显式动作。
 *
 * MUST NOT 新增 NavHost 路由、MUST NOT 切 Tab、
 * MUST NOT 注入 DetailViewModel 筛选状态。
 */
@Composable
fun RecordDetailHost(
    recordId: Long,
    vm: DetailViewModel,
    refreshTick: Int,
    onClose: () -> Unit,
    onEdit: (Long) -> Unit,
    onChanged: () -> Unit
) {
    val accounts by vm.accounts.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** 当前展示的流水 id；关联跳转换 id 让摘要统一重查，数据永远最新。 */
    var currentId by remember(recordId) { mutableStateOf(recordId) }
    /** 第 163 批：关联记录整行点击的返回栈，系统返回先回上一个详情页。 */
    var relatedStack by remember { mutableStateOf(listOf<RecordRow>()) }
    /** 第 159 批：退款 / 返款保存后让详情页四个摘要重新查一次。 */
    var detailRevision by remember { mutableStateOf(0) }
    var pendingDelete by remember { mutableStateOf<RecordRow?>(null) }
    /** 第 150 批：中奖返款独立全屏页，命中时整页让位（early return）。 */
    var prizeReturnRow by remember { mutableStateOf<RecordRow?>(null) }
    /** 第 163 批：返红包 / 赠送独立全屏页，与中奖返款并列第三个入口。 */
    var giftRebateRow by remember { mutableStateOf<RecordRow?>(null) }
    var settleRow by remember { mutableStateOf<RecordRow?>(null) }
    var settleAmount by remember { mutableStateOf("") }
    var settleError by remember { mutableStateOf<String?>(null) }
    /** 第 147 批：退款到账账户（null = 原支出账户，原路退回）。 */
    var settleToAccountId by remember { mutableStateOf<Long?>(null) }
    /** 模态壳不嵌套模态壳：选账户 / 日期 / 时间时先收起 AlertDialog，选完再重开。 */
    var showSettleAccountPicker by remember { mutableStateOf(false) }
    /** 第 157 批：退款流水时间（默认当前时刻，可改成银行独立流水的日期时间）。 */
    var settleTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    /** 第 207 批：撤销认领的弹窗与错误提示提升到宿主顶层，供块外弹窗使用。 */
    var showUndoClaim by remember { mutableStateOf(false) }
    var refundError by remember { mutableStateOf<String?>(null) }
    var showSettleDatePicker by remember { mutableStateOf(false) }
    var showSettleTimePicker by remember { mutableStateOf(false) }

    /** 第 163 批现成方法，MUST NOT 逐行查库 / 改 DrillRow 投影。 */
    val target by produceState<RecordRow?>(null, currentId, refreshTick, detailRevision) {
        value = vm.rowById(currentId)
    }

    // 第 159 批真机修复：中奖返款全屏页既不是 NavHost 路由也不是 Dialog，
    // 没有内部 BackHandler 时系统手势返回会直接收掉 Activity 退出 App。
    // 放在 early return 之前注册，返回只关这一层，回到下面的详情页。
    BackHandler(enabled = prizeReturnRow != null) { prizeReturnRow = null }
    // 第 163 批：返红包页同样要消费系统返回，MUST NOT 退出 App。
    BackHandler(enabled = giftRebateRow != null) { giftRebateRow = null }

    val prizeTarget = prizeReturnRow
    if (prizeTarget != null) {
        PrizeReturnScreen(
            original = prizeTarget,
            onBack = { prizeReturnRow = null },
            onSaved = {
                prizeReturnRow = null
                detailRevision++
                vm.bumpRevision()
                onChanged()
            }
        )
        return
    }
    val giftTarget = giftRebateRow
    if (giftTarget != null) {
        GiftRebateScreen(
            original = giftTarget,
            onBack = { giftRebateRow = null },
            onSaved = {
                giftRebateRow = null
                detailRevision++
                vm.bumpRevision()
                onChanged()
            }
        )
        return
    }

    target?.let { target ->
        val canSettle = try {
            RecordType.valueOf(target.type) == RecordType.EXPENSE
        } catch (e: IllegalArgumentException) {
            false
        }
        // 第 147 批：打开原支出详情时一次查回逐笔退款；refreshTick 变化时重查，
        // 保证刚确认的退款立刻反映到「已退累计 / 剩余可报」。
        val settlementSummary by produceState<SettlementSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = if (canSettle) vm.settlementSummary(target.id) else null
        }
        // 第 150 批：中奖返款摘要，与退款摘要并列但独立；refreshTick 变化即重查，
        // 刚保存的返款会立刻把入口收起并显示摘要。
        val prizeReturnSummary by produceState<PrizeReturnSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = if (canSettle) vm.prizeReturnSummary(target.id) else null
        }
        // 第 158 批：权益钱包拆出的两条在详情页合成「一笔消费」；
        // 明细列表仍两条，MUST NOT 在列表里合并。
        val walletOffsetSummary by produceState<WalletOffsetSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = if (canSettle) vm.walletOffsetSummary(target.id) else null
        }
        // 第 198 批：INVESTMENT_LOT 组汇总卡（累计投入 / 到账 / 收益 / 简化年化）。
        val investmentLot by produceState<InvestmentLotSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = vm.investmentLotSummary(target.id)
        }
        val linkCandidates by produceState<List<com.zwz.offlineledger.data.local.dao.LinkBuyCandidateRow>>(
            emptyList(), target.id, refreshTick, detailRevision
        ) {
            value = vm.linkBuyCandidates(target.id)
        }
        val refundCandidates by produceState<List<com.zwz.offlineledger.data.local.dao.RefundCandidateRow>>(
            emptyList(), target.id, refreshTick, detailRevision
        ) {
            value = vm.refundCandidates(target.id)
        }
        val canUndoClaimRefund by produceState(
            false, target.id, refreshTick, detailRevision
        ) {
            value = vm.canUndoRefundClaim(target.id)
        }
        val relatedRecord by produceState<RelatedRecordSummary?>(
            null, target.id, refreshTick, detailRevision
        ) {
            value = vm.relatedRecordSummary(target.id)
        }
        // 只消费事件，不接管返回动画、不拦 predictive back 预览。
        // 第 163 批：点「关联记录」跳到另一条流水后，系统返回 MUST 先回
        // 上一个详情页，MUST NOT 直接退回列表页。
        BackHandler(enabled = true) {
            if (relatedStack.isNotEmpty()) {
                val previous = relatedStack.last()
                relatedStack = relatedStack.dropLast(1)
                currentId = previous.id
            } else {
                onClose()
            }
        }
        RecordDetailPage(
            row = target,
            onClose = onClose,
            onEdit = { id -> onEdit(id) },
            onDelete = { pendingDelete = target },
            settlementSummary = settlementSummary,
            prizeReturn = prizeReturnSummary,
            walletOffset = walletOffsetSummary,
            relatedRecords = relatedRecord,
            investmentLot = investmentLot,
            linkCandidates = linkCandidates,
            refundCandidates = refundCandidates,
            refundError = refundError,
            canUndoClaimRefund = canUndoClaimRefund,
            onUndoClaimRefund = if (canUndoClaimRefund) {
                { showUndoClaim = true }
            } else null,
            onClaimRefund = { originalId -> scope.launch {
                val err = vm.claimRefund(target.id, originalId)
                if (err == null) {
                    refundError = null
                    detailRevision++
                    onChanged()
                } else {
                    refundError = "认领失败：" + err
                }
            } },
            onPreviewRefundById = if (canUndoClaimRefund) null else {
                { id -> vm.refundPreviewById(id) }
            },
            onAttachLot = { buyId -> scope.launch {
                vm.attachInvestmentLot(target.id, buyId)
                detailRevision++
            } },
            onToggleLotClose = { closed -> scope.launch {
                // 第 201 批：状态刷新与 attach 同款 detailRevision++，
                // 否则组卡不重算、按钮还在，连点会叠加返回层级。
                vm.setInvestmentLotClosed(investmentLot!!.groupId, closed)
                detailRevision++
            } },
            onGiftRebate = if (canSettle) {
                {
                    // 第 159 批口径：全屏页盖在详情页之上，MUST NOT 让详情页让位。
                    giftRebateRow = target
                }
            } else null,
            onOpenRelated = { relatedId ->
                // 第 201 批：压栈去重，重复点同一条不新增返回层级。
                if (relatedId != target.id) {
                    val current = target
                    if (relatedStack.lastOrNull()?.id != current.id) {
                        relatedStack = relatedStack + current
                    }
                    currentId = relatedId
                }
            },
            onPrizeReturn = if (canSettle && prizeReturnSummary == null) {
                {
                    // 第 159 批：详情页留在底层，全屏页盖在它之上。
                    prizeReturnRow = target
                }
            } else null,
            onSettle = if (canSettle) {
                {
                    // 第 159 批：退款弹窗盖在详情页之上，
                    // MUST NOT 让详情页让位回列表页。
                    scope.launch {
                        settleAmount = Cents(vm.remainingSettlement(target.id)).toYuanString()
                        settleError = null
                        settleToAccountId = target.fromAccountId
                        settleTimestamp = System.currentTimeMillis()
                        showSettleAccountPicker = false
                        showSettleDatePicker = false
                        showSettleTimePicker = false
                        settleRow = target
                    }
                }
            } else null
        )
    }

    // 第 207 批：撤销认领二次确认。系统手势返回由这一层消费，
    // MUST NOT 叠加返回层级（第 159 批同款单一注册点）。
    if (showUndoClaim) {
        BackHandler(enabled = true) { showUndoClaim = false }
        AlertDialog(
            onDismissRequest = { showUndoClaim = false },
            title = { Text("撤销认领为收入") },
            text = {
                Column {
                    Text(
                        "将恢复为收入：不再冲减支出、收入重新计入统计；金额 / 时间 / 入账账户 / 导入流水号都不变，撤销后可重新关联到正确的支出。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "分类 / 对方 / 备注沿用认领时补齐的值，可在编辑态校正；账户余额与净资产不变。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showUndoClaim = false
                    scope.launch {
                        val ok = vm.undoRefundClaim(currentId)
                        if (ok) {
                            refundError = null
                            detailRevision++
                            onChanged()
                        } else {
                            refundError = "撤销失败：该记录已不是可撤销的认领退款"
                        }
                    }
                }) { Text("确认撤销") }
            },
            dismissButton = {
                TextButton(onClick = { showUndoClaim = false }) { Text("取消") }
            }
        )
    }
    val settleTarget = settleRow
    /** 第 159 批：单一关闭出口（系统返回 / 取消 / 保存成功共用）。 */
    val closeSettle = {
        settleRow = null
        settleToAccountId = null
        settleError = null
        showSettleAccountPicker = false
        showSettleDatePicker = false
        showSettleTimePicker = false
    }
    // 第 159 批真机修复：picker 展开时 AlertDialog 已收起，系统手势返回 MUST
    // 由这一层消费（先关 picker，再关弹窗），MUST NOT 直接退出 App。
    // 注册在详情页的 BackHandler 之后，优先级更高。
    BackHandler(enabled = settleTarget != null) {
        when {
            showSettleDatePicker -> showSettleDatePicker = false
            showSettleTimePicker -> showSettleTimePicker = false
            showSettleAccountPicker -> showSettleAccountPicker = false
            else -> closeSettle()
        }
    }
    // 第 147 批：到账账户可改、默认原路；第 157 批：日期 / 时间也可改。
    // 模态壳不嵌套：任一 picker 展开时先收起 AlertDialog，选完（state 在顶层）再重开。
    if (settleTarget != null && !showSettleAccountPicker &&
        !showSettleDatePicker && !showSettleTimePicker
    ) {
        val settleAccount = accounts.firstOrNull { it.id == settleToAccountId }
        val settleZoned = Instant.ofEpochMilli(settleTimestamp).atZone(LedgerClock.zoneId)
        val settleLocalDate = LedgerClock.fromEpochMilli(settleTimestamp).localDate
        val settleToday = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate
        val settleTimeLabel = "%02d:%02d".format(settleZoned.hour, settleZoned.minute)
        AlertDialog(
            onDismissRequest = { closeSettle() },
            title = { Text("报销 / 退款") },
            text = {
                Column {
                    Text(
                        text = "原支出 " + formatCents(settleTarget.amountCents) +
                            " 元；输入框已填剩余可报金额。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = settleAmount,
                        onValueChange = { settleAmount = it },
                        label = { Text("金额（元）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "到账账户：" +
                                (settleAccount?.let { accountBaseLabel(it) } ?: "—"),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showSettleAccountPicker = true }) {
                            Text("更改")
                        }
                    }
                    DateTimeRow(
                        localDate = settleLocalDate,
                        timeLabel = settleTimeLabel,
                        isToday = settleLocalDate == settleToday,
                        onPick = { showSettleDatePicker = true },
                        onPickTime = { showSettleTimePicker = true },
                        onToday = { settleTimestamp = System.currentTimeMillis() }
                    )
                    settleError?.let {
                        Text(
                            text = it,
                            color = LedgerColors.ExpenseRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = try {
                        Cents.fromYuan(settleAmount).value
                    } catch (e: IllegalArgumentException) {
                        settleError = e.message ?: "金额格式非法"
                        return@TextButton
                    }
                    if (cents <= 0L) {
                        settleError = "金额必须大于 0"
                        return@TextButton
                    }
                    scope.launch {
                        val ok = vm.settle(
                            settleTarget.id, cents, settleToAccountId, settleTimestamp
                        )
                        if (ok) {
                            closeSettle()
                            detailRevision++
                            vm.bumpRevision()
                            onChanged()
                        } else {
                            settleError =
                                "报销失败：累计已报可能超过原支出金额，或到账账户币种不一致"
                        }
                    }
                }) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { closeSettle() }) { Text("取消") }
            }
        )
    }

    if (settleTarget != null && showSettleAccountPicker) {
        // SETTLEMENT 仍复制原支出币种（主 spec 646 条）：只列同币种、未归档账户；
        // Repository 内再校验一次，防绕过 UI 直接传跨币种 id。
        val originalCurrency = accounts
            .firstOrNull { it.id == settleTarget.fromAccountId }?.currencyCode
        val candidates = accounts.filter { a ->
            !a.isArchived &&
                (originalCurrency == null || a.currencyCode == originalCurrency)
        }
        AccountSelectDialog(
            accounts = candidates,
            selectedId = settleToAccountId,
            allowNone = false,
            title = "退款到账账户",
            onSelect = { id ->
                if (id != null) settleToAccountId = id
                showSettleAccountPicker = false
            },
            onDismiss = { showSettleAccountPicker = false }
        )
    }

    // 第 157 批：日期 / 时间换算与 PrizeReturnScreen 同构（LedgerClock.zoneId），
    // MUST NOT 另写一套时区逻辑；选完 date 保留原时分，选完 time 保留原日期。
    if (settleTarget != null && showSettleDatePicker) {
        LedgerDatePicker(
            timestamp = settleTimestamp,
            onDismiss = { showSettleDatePicker = false },
            onConfirm = { millis ->
                val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                val z = Instant.ofEpochMilli(settleTimestamp).atZone(LedgerClock.zoneId)
                settleTimestamp = day.atTime(z.hour, z.minute)
                    .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
                showSettleDatePicker = false
            }
        )
    }
    if (settleTarget != null && showSettleTimePicker) {
        // 第 159 批真机修复：MUST NOT 在重组里立即把 showSettleTimePicker 置回
        // false —— 那样 AlertDialog 会立刻重新出现，盖住同步 show 的平台
        // TimePickerDialog，表现为「时间弹窗在下层、选不了」。
        // 改为 LaunchedEffect 只 show 一次，dismiss（确认 / 取消 / 系统返回）
        // 后才复位，此时 AlertDialog 才重新出现且金额与到账账户不丢。
        val timeBase = settleTimestamp
        LaunchedEffect(Unit) {
            val z = Instant.ofEpochMilli(timeBase).atZone(LedgerClock.zoneId)
            val dialog = android.app.TimePickerDialog(
                context,
                { _, hour, minute ->
                    val day = Instant.ofEpochMilli(settleTimestamp)
                        .atZone(LedgerClock.zoneId).toLocalDate()
                    settleTimestamp = day.atTime(hour, minute)
                        .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
                },
                z.hour, z.minute, true
            )
            dialog.setOnDismissListener { showSettleTimePicker = false }
            dialog.show()
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这笔流水？") },
            text = {
                val label = target.categoryName ?: "未分类"
                Text(
                    "分类：$label，金额 " + formatCents(target.amountCents) +
                        " 元。删除后会移入回收站，可在设置页恢复，账户余额将同步回滚。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        vm.delete(target.id)
                        pendingDelete = null
                        onChanged()
                        onClose()
                    }
                }) { Text("删除", color = LedgerColors.ExpenseRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}
