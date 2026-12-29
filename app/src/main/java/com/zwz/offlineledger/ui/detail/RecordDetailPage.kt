package com.zwz.offlineledger.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.core.time.RecordTimeText
import com.zwz.offlineledger.core.money.Cents
import com.zwz.offlineledger.core.accountLabel
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.ui.components.InvestmentDisplay
import com.zwz.offlineledger.ui.components.ListDivider
import com.zwz.offlineledger.ui.components.TagChips
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.components.amountColor
import com.zwz.offlineledger.engine.CostNet
import com.zwz.offlineledger.ui.components.signedAmount
import com.zwz.offlineledger.core.record.InvestmentLotSummary
import com.zwz.offlineledger.core.record.RecordLinkRegistry
import com.zwz.offlineledger.ui.theme.LedgerColors
import com.zwz.offlineledger.ui.theme.LedgerType

/**
 * 第 45 批：点击记录直接进只读详情页。
 *
 * 锁图标 = 解锁进入编辑（复用既有全屏 RecordEditorDialog 表单，不重写）；
 * 删除 / 报销 / 退款一步到位，二次确认与事务路径仍由 DetailScreen 负责。
 * 不新增 NavHost 路由：actionRow 非空时明细列表整体让位，等价于二级页。
 */
@Composable
fun RecordDetailPage(
    row: RecordRow,
    onClose: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: () -> Unit,
    onSettle: (() -> Unit)?,
    /** 第 147 批：原支出详情页的关联退款摘要；非支出传 null。 */
    settlementSummary: SettlementSummary? = null,
    /** 第 150 批：中奖返款摘要；null = 尚无返款，入口才可见。 */
    prizeReturn: PrizeReturnSummary? = null,
    /** 第 150 批：与「报销 / 退款」并列的独立入口。 */
    onPrizeReturn: (() -> Unit)? = null,
    /** 第 198 批：INVESTMENT_LOT 组汇总卡；null = 未关联。 */
    investmentLot: InvestmentLotSummary? = null,
    /** 第 198 批：时间严格更早 / 同账户 / 未 CLOSED 的候选买入行。 */
    linkCandidates: List<com.zwz.offlineledger.data.local.dao.LinkBuyCandidateRow> = emptyList(),
    /** 第 198 批：人工关联入口；返回是否成功。 */
    onAttachLot: ((Long) -> Unit)? = null,
    /** 第 201 批：toggle 组 CLOSED；true = 标记完全取回，false = 撤销（可纠错）。 */
    onToggleLotClose: ((Boolean) -> Unit)? = null,
    /** 第 158 批：同笔支付组合成；null = 普通单条流水。 */
    walletOffset: WalletOffsetSummary? = null,
    /** 第 163 批：四类关联统一反向展示；null = 无关联。 */
    relatedRecords: RelatedRecordSummary? = null,
    /** 第 163 批：与「报销 / 退款」「中奖返款」并列的第三个入口。 */
    onGiftRebate: (() -> Unit)? = null,
    /** 第 163 批：关联记录整行点击，由 DetailScreen 压栈换 actionRow。 */
    onOpenRelated: ((Long) -> Unit)? = null,
    /** 第 206 批：INCOME 行认领为退款的候选原支出。 */
    refundCandidates: List<com.zwz.offlineledger.data.local.dao.RefundCandidateRow> = emptyList(),
    /** 第 206 批：认领为某笔支出的退款。 */
    onClaimRefund: ((Long) -> Unit)? = null,
    /** 第 206 批：认领失败的可读原因。 */
    refundError: String? = null,
    /** 第 208 批：按编号查支出的只读预览；返回 null 表示编号不存在 / 不是支出。 */
    onPreviewRefundById: (suspend (Long) -> String?)? = null,
    /** 第 207 批：当前行是否为「导入收入认领来的退款」。 */
    canUndoClaimRefund: Boolean = false,
    /** 第 207 批：撤销认领（宿主负责二次确认）。 */
    onUndoClaimRefund: (() -> Unit)? = null
) {
    val type = try {
        RecordType.valueOf(row.type)
    } catch (e: IllegalArgumentException) {
        RecordType.TRANSFER
    }
    // 第 99 批：有外部来源（自动记账 / CSV / Firefly）才显示到秒，
    // 手动笔的秒是假精度。口径收敛在 core/RecordTimeText，UI 不自行拼串。
    val timeText = RecordTimeText.detail(row.timestamp, row.importSource.isNotBlank())
    val scope = rememberCoroutineScope()
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "返回")
                }
                Text(
                    text = "交易详情",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onEdit(row.id) }) {
                    Icon(Icons.Filled.Lock, contentDescription = "解锁进入编辑")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除")
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = signedAmount(type, row.amountCents) + " 元",
                    style = LedgerType.AmountDisplay,
                    color = amountColor(type)
                )
                // 第 67 批：附加金额三行只读展示；原价由 amount + discount 推导，
                // MUST NOT 从数据库读一个不存在的原价列。
                val d = row.discountCents
                val f = row.feeCents
                if (type == RecordType.EXPENSE && d != null && d > 0L) {
                    // 第 129 批：与记一笔三行预览同词，账单金额 = 实付 + 优惠。
                    DetailLine("账单金额（原价）", Cents(row.amountCents + d).toYuanString() + " 元")
                    DetailLine("优惠", "-" + Cents(d).toYuanString() + " 元")
                    DetailLine("实付（上方金额）", Cents(row.amountCents).toYuanString() + " 元")
                } else if (type == RecordType.TRANSFER && f != null && f > 0L) {
                    DetailLine("手续费", Cents(f).toYuanString() + " 元")
                    DetailLine("转出实际扣款", Cents(row.amountCents + f).toYuanString() + " 元")
                } else if (type == RecordType.TRANSFER && f != null && f < 0L) {
                    DetailLine("转账优惠", Cents(-f).toYuanString() + " 元")
                    DetailLine("转出实际扣款", Cents(row.amountCents + f).toYuanString() + " 元")
                }
                // 第 158 批：权益钱包优先抵扣的同组两条，合成显示「一笔消费」。
                // 词与记一笔预览逐词对齐；discountCents 为 null，MUST NOT 与上面三行混。
                val wo = walletOffset
                if (type == RecordType.EXPENSE && wo != null) {
                    DetailLine("账单金额（原价）", Cents(wo.originalCents).toYuanString() + " 元")
                    DetailLine("立减金抵扣", Cents(wo.walletCents).toYuanString() + " 元")
                    DetailLine("实付", Cents(wo.actualCents).toYuanString() + " 元")
                }
                Spacer(Modifier.height(12.dp))
                DetailLine("类型", when (type) {
                    RecordType.EXPENSE -> "支出"
                    RecordType.INCOME -> "收入"
                    RecordType.TRANSFER -> "转账"
                    RecordType.SETTLEMENT -> "报销 / 退款"
                    RecordType.INVESTMENT -> "投资"
                })
                if (type == RecordType.INVESTMENT) {
                    DetailLine("方向",
                        com.zwz.offlineledger.ui.components.InvestmentDisplay
                            .directionWord(row.investmentDirection))
                }
                DetailLine("时间", timeText)
                // 第 99 批：按交易类型整块渲染。语义上不存在的字段
                // MUST NOT 渲染（连标签都不显示），不再留一行 "-"/"—"。
                // 第 62 批：账户显示名仍统一走 accountLabel。
                when (type) {
                    RecordType.EXPENSE -> {
                        DetailLine("分类", row.categoryName?.takeIf { it.isNotBlank() } ?: "未分类")
                        DetailLine("付款账户", accountLabel(row.fromAccountName, row.fromAccountLast4) ?: "—")
                    }
                    RecordType.INCOME -> {
                        DetailLine("分类", row.categoryName?.takeIf { it.isNotBlank() } ?: "未分类")
                        DetailLine("入账账户", accountLabel(row.toAccountName, row.toAccountLast4) ?: "—")
                    }
                    RecordType.TRANSFER -> {
                        DetailLine("转出账户", accountLabel(row.fromAccountName, row.fromAccountLast4) ?: "—")
                        DetailLine("转入账户", accountLabel(row.toAccountName, row.toAccountLast4) ?: "—")
                    }
                    RecordType.SETTLEMENT -> {
                        DetailLine("入账账户", accountLabel(row.toAccountName, row.toAccountLast4) ?: "—")
                        row.categoryName?.takeIf { it.isNotBlank() }?.let { DetailLine("分类", it) }
                    }
                    RecordType.INVESTMENT -> {
                        DetailLine("转出账户", accountLabel(row.fromAccountName, row.fromAccountLast4) ?: "—")
                        DetailLine("到账账户", accountLabel(row.toAccountName, row.toAccountLast4) ?: "—")
                        // 第 188 批：本金 / 损益只读派生；定期一一互链可点跳买入行。
                        val p = row.principalCents
                        if (p != null) {
                            DetailLine("本金", Cents(p).toYuanString() + " 元")
                            val g = row.amountCents - p
                            DetailLine("已实现损益",
                                (if (g >= 0) "+" else "-") +
                                    Cents(kotlin.math.abs(g)).toYuanString() + " 元")
                        }
                    }
                }
                if (row.counterparty.isNotBlank()) DetailLine("交易对方", row.counterparty)
                if (row.description.isNotBlank()) DetailLine("描述", row.description)
                if (row.note.isNotBlank()) DetailLine("备注", row.note)
                if (row.tagNames.orEmpty().isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    TagChips(row.tagNames, limit = Int.MAX_VALUE)
                }
                DetailLine("不计入收支", if (row.excludeFromStats) "是" else "否")
                // 第 208 批：库内唯一 id，用于「按编号关联」精确定位；
                // 不是跨备份稳定键，备份重建后会重排（关联表仍用 groupKey）。
                DetailLine("记录编号", "#" + row.id.toString())
                if (row.importSource.isNotBlank()) {
                    DetailLine(
                        "来源",
                        row.importSource + if (row.sourceId.isNotBlank()) " · " + row.sourceId else ""
                    )
                }
                // ===== 第 201 批：区块 2「关联与收益（只读派生）」=====
                // 横线 + 标题 + 浅底卡，与上面的流水基础信息显式分块；
                // 关联按钮与收益总结不再插在「交易对方」等基础信息中间。
                if (type == RecordType.INVESTMENT) {
                    Spacer(Modifier.height(8.dp))
                    ListDivider(strong = true)
                    Text(
                        "关联与收益",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                    )
                    Text(
                        "只读派生 · 不参与余额与统计",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .background(LedgerColors.CardSurface, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        val lot = investmentLot
                        if (lot != null) {
                            // 第 202 批：同一组卡会同时挂在买入行与取回行上，
                            // MUST 按当前流水方向切换视角：取回行看「对应买入」，
                            // 买入行看「关联取回」，MUST NOT 把买入行自己列成可跳的「对应买入」。
                            val fromBuySide = row.investmentDirection == 1
                            Text("这笔定期 · 关联组" + if (fromBuySide) "（买入视角）" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = InvestmentDisplay.accent(row.investmentDirection, lot.status))
                            if (!fromBuySide) {
                                Text("对应买入", style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral)
                                lot.buys.forEach { b ->
                                    TextButton(onClick = { onOpenRelated?.invoke(b.recordId) }) {
                                        Text("对应买入 " + b.localDate + " · " +
                                            Cents(b.amountCents).toYuanString() + " 元 ›")
                                    }
                                }
                            }
                            DetailLine("累计投入", Cents(lot.investedCents).toYuanString() + " 元")
                            DetailLine("累计到账", Cents(lot.returnedCents).toYuanString() + " 元")
                            DetailLine("已实现收益",
                                (if (lot.gainCents >= 0) "+" else "-") +
                                    Cents(kotlin.math.abs(lot.gainCents)).toYuanString() + " 元")
                            DetailLine("持有天数", lot.holdDays.toString() + " 天")
                            DetailLine("简化年化（首笔买入至末笔取回）",
                                if (lot.annualRate == null) "—" else
                                    String.format("%.2f%%", lot.annualRate * 100))
                            Text(if (fromBuySide) "关联取回" else "组内取回",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral)
                            // 第 201 批：可读行按钮替代早期的裸编号按钮。
                            // 取回视角过滤掉本笔自身（它已在组内，自跳无意义）。
                            lot.exits.filter { fromBuySide || it.recordId != row.id }.forEach { e ->
                                TextButton(onClick = { onOpenRelated?.invoke(e.recordId) }) {
                                    Text(e.localDate.toString() + " · " +
                                        Cents(e.amountCents).toYuanString() + " 元" +
                                        if (e.isSettlement) "（最终结算）›" else "（部分取回）›")
                                }
                            }
                            if (!fromBuySide && lot.exits.any { it.recordId == row.id }) {
                                Text("本笔取回已计入上方汇总",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral)
                            }
                            if (onToggleLotClose != null) {
                                TextButton(onClick = {
                                    onToggleLotClose(lot.status != RecordLinkRegistry.STATUS_CLOSED)
                                }) {
                                    Text(if (lot.status == RecordLinkRegistry.STATUS_CLOSED)
                                        "撤销完全取回（重新出现在候选）" else "标记完全取回")
                                }
                            }
                            if (lot.status == RecordLinkRegistry.STATUS_CLOSED) {
                                Text("已标记完全取回（不再出现在关联候选）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral)
                            }
                        } else if (linkCandidates.isNotEmpty() && onAttachLot != null) {
                            var linkMenu by remember { mutableStateOf(false) }
                            androidx.compose.material3.OutlinedButton(onClick = { linkMenu = true }) {
                                Text("关联买入（" + linkCandidates.size + " 笔候选）")
                            }
                            DropdownMenu(expanded = linkMenu, onDismissRequest = { linkMenu = false }) {
                                linkCandidates.forEach { c ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(c.localDate.toString() + " · " +
                                                Cents(c.amountCents).toYuanString() + " 元 · " +
                                                c.description.ifBlank { c.counterparty })
                                        },
                                        onClick = {
                                            linkMenu = false
                                            onAttachLot(c.recordId)
                                        }
                                    )
                                }
                            }
                        } else if (row.investmentDirection == -1) {
                            Text("暂无可关联的买入行（需更早、同投资账户、未标记完全取回）",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral)
                        }
                    }
                }
                // ===== 第 206 批：区块「关联记录 · 退款」=====
                // 与投资组卡同款分块（横线 + 标题 + 浅底卡），不插进基础信息中间。
                if ((type == RecordType.INCOME && onClaimRefund != null) ||
                    (type == RecordType.SETTLEMENT && canUndoClaimRefund &&
                        onUndoClaimRefund != null)
                ) {
                    Spacer(Modifier.height(8.dp))
                    ListDivider(strong = true)
                    Text(
                        "关联记录 · 退款",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                    )
                    Text(
                        if (type == RecordType.INCOME)
                            "把这笔收入认领为某笔支出的退款；统计按退款冲减，不再计收入"
                        else "这笔导入收入已认领为退款；关联错了可撤销后重新关联",
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgerColors.Neutral
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .background(LedgerColors.CardSurface, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        if (type == RecordType.SETTLEMENT) {
                            // 第 207 批：SETTLEMENT 视角只给撤销，不再列候选。
                            Text("已认领为退款（关联组：报销 / 退款）",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral)
                            androidx.compose.material3.OutlinedButton(
                                onClick = { onUndoClaimRefund!!.invoke() }
                            ) { Text("撤销认领为收入") }
                            Text(
                                "撤销后恢复计收入、退款冲减消失；分类 / 对方 / 备注沿用认领时补齐值，可在编辑态校正",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        } else if (refundCandidates.isEmpty()) {
                            Text(
                                "暂无可关联的支出（需同币种、金额不小于本笔、账户未归档）",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        } else {
                            var refundMenu by remember { mutableStateOf(false) }
                            androidx.compose.material3.OutlinedButton(
                                onClick = { refundMenu = true }
                            ) {
                                Text("选择关联记录（退款，" + refundCandidates.size + " 笔候选）")
                            }
                            DropdownMenu(expanded = refundMenu,
                                onDismissRequest = { refundMenu = false }) {
                                refundCandidates.forEach { c ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(c.localDate.toString() + " · " +
                                                Cents(c.amountCents).toYuanString() + " 元 · " +
                                                c.description.ifBlank { c.counterparty })
                                        },
                                        onClick = {
                                            refundMenu = false
                                            onClaimRefund?.invoke(c.recordId)
                                        }
                                    )
                                }
                            }
                        }
                        // 第 208 批：按记录编号关联（候选列表的精确捷径，仍走同一 claimRefund）。
                        if (type == RecordType.INCOME && onPreviewRefundById != null) {
                            var refundIdText by remember(type) { mutableStateOf("") }
                            var refundIdTarget by remember(type) { mutableStateOf<Long?>(null) }
                            var refundIdPreview by remember(type) { mutableStateOf<String?>(null) }
                            var refundIdBusy by remember(type) { mutableStateOf(false) }
                            Spacer(Modifier.height(8.dp))
                            Text("按记录编号关联",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral)
                            Text("编号在该笔支出详情页「记录编号」一行；仅当前账本内有效，备份重建后会重排",
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = refundIdText,
                                    onValueChange = { v ->
                                        refundIdText = v.filter { it.isDigit() }
                                        refundIdTarget = null
                                        refundIdPreview = null
                                    },
                                    label = { Text("支出记录编号") },
                                    singleLine = true,
                                    keyboardOptions =
                                        androidx.compose.foundation.text.KeyboardOptions(
                                            keyboardType =
                                                androidx.compose.ui.text.input.KeyboardType.Number
                                        ),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    enabled = refundIdText.isNotBlank() && !refundIdBusy,
                                    onClick = {
                                        val id = refundIdText.toLongOrNull()
                                        if (id == null) {
                                            refundIdPreview = "编号格式不正确"
                                        } else {
                                            refundIdBusy = true
                                            scope.launch {
                                                val pv = onPreviewRefundById!!.invoke(id)
                                                refundIdPreview = pv
                                                    ?: "找不到该编号对应的支出（编号不存在或不是支出）"
                                                refundIdTarget = if (pv != null) id else null
                                                refundIdBusy = false
                                            }
                                        }
                                    }
                                ) { Text("查找") }
                            }
                            if (refundIdPreview != null) {
                                Text("将关联到：" + refundIdPreview!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (refundIdTarget != null) LedgerColors.Neutral
                                        else LedgerColors.ExpenseRed)
                                if (refundIdTarget != null) {
                                    TextButton(onClick = {
                                        onClaimRefund?.invoke(refundIdTarget!!)
                                    }) { Text("确认关联（仍走全额校验）") }
                                }
                            }
                        }
                        if (refundError != null) {
                            Text(refundError, style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.ExpenseRed)
                        }
                    }
                }
                // 第 147 批：linkedRecordId 一直存着，差的只是渲染。
                // 逐笔 + 累计 + 剩余全部来自 SettlementSummary 单一出口。
                val summary = settlementSummary
                if (type == RecordType.EXPENSE && summary != null
                    && summary.rows.isNotEmpty()
                ) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "退款记录",
                        style = MaterialTheme.typography.titleSmall
                    )
                    summary.rows.forEach { r ->
                        DetailLine(
                            RecordTimeText.detail(r.timestamp, false) + " · " +
                                (accountLabel(r.toAccountName, r.toAccountLast4) ?: "—"),
                            "+" + Cents(r.amountCents).toYuanString() + " 元"
                        )
                    }
                    DetailLine(
                        "已退累计",
                        Cents(summary.settledCents).toYuanString() + " 元"
                    )
                    DetailLine(
                        "剩余可报",
                        Cents(summary.remainingCents).toYuanString() + " 元"
                    )
                }
                // 第 150 批：中奖返款摘要，与第 147 批「退款记录」独立，
                // MUST NOT 混进 SettlementSummary。
                val prize = prizeReturn
                if (type == RecordType.EXPENSE && prize != null) {
                    Spacer(Modifier.height(12.dp))
                    Text("中奖返款", style = MaterialTheme.typography.titleSmall)
                    DetailLine("到账金额（毛额）", Cents(prize.amountCents).toYuanString() + " 元")
                    DetailLine("其中本金", Cents(prize.costCents).toYuanString() + " 元")
                    val ni = CostNet.netIncome(prize.amountCents, prize.costCents)
                    val ne = CostNet.netExpense(prize.amountCents, prize.costCents)
                    DetailLine(
                        "净结果",
                        when {
                            ni > 0L -> "净收入 " + Cents(ni).toYuanString() + " 元"
                            ne > 0L -> "净支出 " + Cents(ne).toYuanString() + " 元"
                            else -> "零收入 0.00 元"
                        }
                    )
                }
                // 第 163 批：四类关联统一「关联记录」只读区块。
                // 整行可点、触控区 >=40dp，MUST NOT 混进三种既有 Summary。
                val related = relatedRecords
                if (related != null && related.rows.isNotEmpty() && onOpenRelated != null) {
                    Spacer(Modifier.height(12.dp))
                    Text("关联记录", style = MaterialTheme.typography.titleSmall)
                    related.rows.forEach { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 40.dp)
                                .clickable { onOpenRelated.invoke(r.recordId) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    RecordTimeText.detail(r.timestamp, false) + " · " + r.accountLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgerColors.Neutral
                                )
                            }
                            Text(
                                Cents(r.amountCents).toYuanString() + " 元",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                // 第 150 / 163 批：三个入口并列，各自独立文案，
                // MUST NOT 合并成同一个选择器。
                if (onSettle != null || onPrizeReturn != null || onGiftRebate != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onSettle != null) {
                            TextButton(
                                onClick = { onSettle.invoke() },
                                modifier = Modifier.weight(1f)
                            ) { Text("报销 / 退款") }
                        }
                        if (onPrizeReturn != null) {
                            TextButton(
                                onClick = { onPrizeReturn.invoke() },
                                modifier = Modifier.weight(1f)
                            ) { Text("中奖返款") }
                        }
                        if (onGiftRebate != null) {
                            TextButton(
                                onClick = { onGiftRebate.invoke() },
                                modifier = Modifier.weight(1f)
                            ) { Text("返红包 / 赠送") }
                        }
                    }
                }
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text("返回列表")
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LedgerColors.Neutral
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}
