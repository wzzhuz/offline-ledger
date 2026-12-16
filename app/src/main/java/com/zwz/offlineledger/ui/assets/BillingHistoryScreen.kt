package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.billing.BillingAmountBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdown
import com.zwz.offlineledger.core.billing.BillingBreakdownRecord
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.BillingPeriod
import com.zwz.offlineledger.core.billing.BillingTimelineCodec
import com.zwz.offlineledger.core.installment.InstallmentCodec
import com.zwz.offlineledger.core.installment.InstallmentPlan
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.data.local.dao.AccountDao
import com.zwz.offlineledger.data.local.dao.RecordDao
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.ui.components.formatCents
import com.zwz.offlineledger.ui.ledgerFactory
import com.zwz.offlineledger.ui.theme.LedgerColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * 第 113 批 2A：独立「历史账单」页，对齐银行 App 的按年月账单列表。
 *
 * 这是**只读视图**：不写流水、不改余额、不动全局统计。
 * 账单聚合口径：
 *   周期金额 = 周期内该账户 EXPENSE/INCOME/SETTLEMENT（不过滤 excludeFromStats）
 *            + 按出账日摊入的分期每期金额
 *   有分期计划的那笔全额 EXPENSE MUST 被剔除，否则一期会冒出全额，与银行对不上。
 * 命名 4A：本页叫「历史账单 / 账单周期」，⋮ 里原「对账」仍是余额校准，不改名。
 */
/** 第 116 批 3A：账单日到达日切时刻后、被挪到下一期的临界笔。 */
data class BillingShifted(
    val timeLabel: String,
    val note: String,
    val amountCents: Long
)

data class BillingHistoryRow(
    val period: BillingPeriod,
    val amountCents: Long,
    val recordCount: Int,
    val installmentCents: Long,
    val shiftedToNext: List<BillingShifted> = emptyList(),
    /** 第 168 批：该期已按 `period.contains` 精筛的逐笔 id，供独立明细页取行。 */
    val detailIds: List<Long> = emptyList(),
    /** 第 172 批：只读金额构成分解，逐笔页展开核对用，MUST NOT 改 amountCents 口径。 */
    val breakdown: BillingBreakdown? = null
)

data class BillingHistoryState(
    val accountName: String = "",
    val config: BillingCycleConfig? = null,
    val rows: List<BillingHistoryRow> = emptyList(),
    val loaded: Boolean = false,
    /** 第 173 批：逐笔页导出核对 CSV 用，load 已按账户过滤，纯只读数据。 */
    val accountId: Long = 0L,
    val installmentPlans: List<InstallmentPlan> = emptyList()
)

class BillingHistoryViewModel(
    private val accountDao: AccountDao,
    private val recordDao: RecordDao,
    private val prefs: LedgerPrefs
) : ViewModel() {

    private val _state = MutableStateFlow(BillingHistoryState())
    val state: StateFlow<BillingHistoryState> = _state.asStateFlow()

    fun load(accountId: Long, count: Int = 24) {
        viewModelScope.launch {
            val acc = accountDao.byId(accountId)
                ?: run {
                    _state.value = BillingHistoryState(loaded = true)
                    return@launch
                }
            val name = accountBaseLabel(acc)
            val cfg = BillingCycleConfig.of(
                acc.billingDay, acc.repaymentMode, acc.repaymentValue,
                acc.billingDayIncluded, acc.billingCycleEnabled,
                acc.billingCutoffHour
            )
            if (cfg == null) {
                _state.value = BillingHistoryState(name, null, emptyList(), true)
                return@launch
            }
            val plans = InstallmentCodec.decode(prefs.installmentPlansRaw)
                .filter { it.accountId == accountId }
            val excluded = BillingCycle.excludedRecordIds(plans, accountId)
            // 第 117 批：按规则时间线生成，历史期用当时的规则，不再把当前 config 回推 24 期。
            // 无时间线时 BillingTimelineCodec.decode(null) 为空 → 与旧 history() 逐期等价。
            val timeline = BillingTimelineCodec.decode(acc.billingCycleTimelineRaw)
            val currentYm = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate / 100
            val rows = BillingCycle.periodsFromTimeline(cfg, timeline, currentYm, count).map { period ->
                // 第 116 批：粗筛起点用 queryFromLocalDate（启用日切时往前多取一天），
                // 仍走 Index(localDate,id)；再在 Kotlin 侧按 timestamp 半开区间精筛。
                val coarse = recordDao.recordsForBillingCycle(
                    accountId, period.queryFromLocalDate, period.toLocalDate
                )
                val records = coarse.filter {
                    it.type != RecordType.TRANSFER && it.id !in excluded &&
                        period.contains(it.localDate, it.timestamp)
                }
                // 3A：账单日当天、日切之后的笔按日期口径会算本期，实际已进下期。
                val shifted = coarse.filter {
                    it.type != RecordType.TRANSFER && it.id !in excluded &&
                        period.isShiftedToNext(it.localDate, it.timestamp)
                }.map {
                    val zoned = Instant.ofEpochMilli(it.timestamp).atZone(LedgerClock.zoneId)
                    BillingShifted(
                        timeLabel = zoned.format(
                            DateTimeFormatter.ofPattern("MM/dd HH:mm")
                        ),
                        note = it.counterparty.ifBlank { it.description.ifBlank { it.note } },
                        amountCents = it.amountCents
                    )
                }
                // 分期摊入仍按日期区间，不跟随日切（无真实交易时刻），恒等式不变。
                val installment = BillingCycle.installmentCentsInRange(
                    plans, accountId, period.fromLocalDate, period.toLocalDate
                )
                // 第 172 批：只读分解。复用同一份 coarse / period / plans，
                // 由纯 JVM 分解器按 period.contains 精筛，恒等式 = 下方 amountCents。
                val breakdown = BillingAmountBreakdown.build(
                    coarse.map {
                        BillingBreakdownRecord(
                            id = it.id, type = it.type.name, amountCents = it.amountCents,
                            localDate = it.localDate, timestamp = it.timestamp,
                            excludeFromStats = it.excludeFromStats,
                            currencyCode = it.currencyCode, discountCents = it.discountCents
                        )
                    },
                    period, plans, accountId
                )
                BillingHistoryRow(
                    period = period,
                    amountCents = records.sumOf { it.amountCents } + installment,
                    recordCount = records.size,
                    installmentCents = installment,
                    shiftedToNext = shifted,
                    detailIds = records.map { it.id },
                    breakdown = breakdown
                )
            }.filter { it.amountCents > 0L || it.recordCount > 0 || it.shiftedToNext.isNotEmpty() }
            _state.value = BillingHistoryState(name, cfg, rows, true, accountId, plans)
        }
    }
}

@Composable
fun BillingHistoryScreen(
    accountId: Long,
    vm: BillingHistoryViewModel,
    onBack: () -> Unit,
    onOpenBillingRules: (Long) -> Unit = {},
    onOpenPeriod: (Int) -> Unit = {}
) {
    LaunchedEffect(accountId) { vm.load(accountId) }
    val state by vm.state.collectAsState()
    var showShifted by remember { mutableStateOf(false) }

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
                text = "历史账单 · " + state.accountName,
                style = MaterialTheme.typography.titleLarge,
                color = LedgerColors.OnSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
        when {
            !state.loaded -> Text(
                "读取中…", style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral, modifier = Modifier.padding(16.dp)
            )
            state.config == null -> Text(
                "该账户未开启账单周期查看。账户详情 → ⋮ → 编辑账户，\n在「账单信息」里设置出账日与还款日后即可按周期对账。",
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(16.dp)
            )
            state.rows.isEmpty() -> Text(
                "暂无账单周期内的流水",
                style = MaterialTheme.typography.bodyMedium,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(16.dp)
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val first = state.rows.first().period
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LedgerColors.CardSurface, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            "当前账单周期",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                        Text(
                            first.label + " · " + first.rangeLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = LedgerColors.OnSurface
                        )
                        first.dueLabel?.let {
                            Text(
                                "还款日 " + it + "（仅展示，不做后台提醒）",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        first.cutoffHour?.let {
                            Text(
                                "账单日 %02d:00 后计入下期（日切已启用）".format(it),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        // 第 117 批：标注该期用的规则；空 = 无时间线，不显示多余文字。
                        if (first.ruleLabel.isNotBlank()) {
                            Text(
                                first.ruleLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        // 跨段 MUST 首尾相接；若手工覆盖造成区间断裂/重叠，给可跳转的提示。
                        val gaps = (0 until state.rows.size - 1).count { i ->
                            !BillingCycle.isContinuous(
                                state.rows[i + 1].period, state.rows[i].period
                            )
                        }
                        if (gaps > 0) {
                            Text(
                                "有 $gaps 处相邻期区间不连续，可能出现漏记或重复计。",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgerColors.ExpenseRed
                            )
                            TextButton(onClick = { onOpenBillingRules(accountId) }) {
                                Text("去调整逐期区间")
                            }
                        }
                        Text(
                            "账单周期只影响本只读视图；全局统计与预算仍按自然月。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                        // 3A：临界笔可点开核对，避免「金额对不上但不知道差在哪」。
                        val shifted = state.rows.first().shiftedToNext
                        if (shifted.isNotEmpty()) {
                            Text(
                                text = if (showShifted) "▾ 已计入下期 ${shifted.size} 笔" else
                                    "▸ 已计入下期 ${shifted.size} 笔（点开核对）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showShifted = !showShifted }
                                    .padding(vertical = 6.dp)
                            )
                            if (showShifted) {
                                shifted.forEach { x ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Text(
                                            x.timeLabel + "  " + x.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LedgerColors.Neutral,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1
                                        )
                                        Text(
                                            formatCents(x.amountCents) + " 元",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LedgerColors.ExpenseRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                items(state.rows, key = { it.period.yearMonth }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPeriod(row.period.yearMonth) }
                            .background(LedgerColors.CardSurface, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.period.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = LedgerColors.OnSurface
                            )
                            Text(
                                text = row.period.rangeLabel +
                                    " · " + row.recordCount + " 笔" +
                                    (if (row.installmentCents > 0L)
                                        " · 含分期 " + formatCents(row.installmentCents) + " 元" else "") +
                                    (if (row.period.ruleLabel.isNotBlank())
                                        " · " + row.period.ruleLabel else ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgerColors.Neutral
                            )
                        }
                        Text(
                            text = "¥" + formatCents(row.amountCents),
                            style = MaterialTheme.typography.titleMedium,
                            color = LedgerColors.ExpenseRed
                        )
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "没有更多啦",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                }
            }
        }
    }
}
