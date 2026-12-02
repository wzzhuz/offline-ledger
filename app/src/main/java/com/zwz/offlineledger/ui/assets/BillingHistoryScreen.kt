package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zwz.offlineledger.core.billing.BillingCycle
import com.zwz.offlineledger.core.billing.BillingCycleConfig
import com.zwz.offlineledger.core.billing.BillingPeriod
import com.zwz.offlineledger.core.installment.InstallmentCodec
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
data class BillingHistoryRow(
    val period: BillingPeriod,
    val amountCents: Long,
    val recordCount: Int,
    val installmentCents: Long
)

data class BillingHistoryState(
    val accountName: String = "",
    val config: BillingCycleConfig? = null,
    val rows: List<BillingHistoryRow> = emptyList(),
    val loaded: Boolean = false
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
                acc.billingDayIncluded, acc.billingCycleEnabled
            )
            if (cfg == null) {
                _state.value = BillingHistoryState(name, null, emptyList(), true)
                return@launch
            }
            val plans = InstallmentCodec.decode(prefs.installmentPlansRaw)
                .filter { it.accountId == accountId }
            val excluded = BillingCycle.excludedRecordIds(plans, accountId)
            val currentYm = LedgerClock.fromEpochMilli(System.currentTimeMillis()).localDate / 100
            val rows = BillingCycle.history(cfg, currentYm, count).map { period ->
                val records = recordDao.recordsForBillingCycle(
                    accountId, period.fromLocalDate, period.toLocalDate
                ).filter {
                    it.type != RecordType.TRANSFER && it.id !in excluded
                }
                val installment = BillingCycle.installmentCentsInRange(
                    plans, accountId, period.fromLocalDate, period.toLocalDate
                )
                BillingHistoryRow(
                    period = period,
                    amountCents = records.sumOf { it.amountCents } + installment,
                    recordCount = records.size,
                    installmentCents = installment
                )
            }.filter { it.amountCents > 0L || it.recordCount > 0 }
            _state.value = BillingHistoryState(name, cfg, rows, true)
        }
    }
}

@Composable
fun BillingHistoryScreen(accountId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: BillingHistoryViewModel = viewModel(
        factory = ledgerFactory(context) { ep ->
            BillingHistoryViewModel(ep.accountDao(), ep.recordDao(), LedgerPrefs(context))
        }
    )
    LaunchedEffect(accountId) { vm.load(accountId) }
    val state by vm.state.collectAsState()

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
                        Text(
                            "账单周期只影响本只读视图；全局统计与预算仍按自然月。",
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgerColors.Neutral
                        )
                    }
                }
                items(state.rows, key = { it.period.yearMonth }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                                        " · 含分期 " + formatCents(row.installmentCents) + " 元" else ""),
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
