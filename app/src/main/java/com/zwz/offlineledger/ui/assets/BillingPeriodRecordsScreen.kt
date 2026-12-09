package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
            Text(
                text = "本期合计 ¥" + formatCents(row?.amountCents ?: 0L) +
                    " · " + details.size + " 笔" +
                    (if ((row?.installmentCents ?: 0L) > 0L)
                        " · 含分期 ¥" + formatCents(row!!.installmentCents) else ""),
                style = MaterialTheme.typography.bodySmall,
                color = LedgerColors.Neutral,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(details, key = { it.id }) { r ->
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
