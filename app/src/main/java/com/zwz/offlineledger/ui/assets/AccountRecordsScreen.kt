package com.zwz.offlineledger.ui.assets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.data.local.dao.RecordRow
import com.zwz.offlineledger.ui.LedgerDi
import com.zwz.offlineledger.ui.components.RecordListFooter
import com.zwz.offlineledger.ui.components.RecordListRowCard
import com.zwz.offlineledger.ui.components.toListRow

/**
 * 第 168 批：账户全量流水**独立导航页** `account-records/{accountId}`。
 * 与明细 Tab 解耦：MUST NOT 调 `detailVm.filterByAccount` / `navigate("detail")`。
 * 关闭后 NavHost pop 回账户详情页，返回栈 `资产 → 账户详情 → 全量流水 → 交易详情`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountRecordsScreen(
    accountId: Long,
    refreshTick: Int = 0,
    onBack: () -> Unit,
    onOpenRecord: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val dao = remember { LedgerDi.entryPoint(context).recordDao() }
    val accountDao = remember { LedgerDi.entryPoint(context).accountDao() }
    var page by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0L) }
    val listState = rememberLazyListState()
    val name by produceState(initialValue = "", accountId) {
        value = accountDao.byId(accountId)?.name ?: "账户"
    }
    LaunchedEffect(refreshTick) { if (refreshTick > 0) page = 0 }
    // 第 168 批真机回归：翻页 MUST 回到列表顶部。
    LaunchedEffect(page) { listState.animateScrollToItem(0) }
    val rows by produceState(initialValue = emptyList<RecordRow>(), accountId, page, refreshTick) {
        total = dao.accountRecordsCount(accountId)
        value = dao.accountRecordsPaged(accountId, 100, page * 100)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("$name · 全部流水", maxLines = 1) },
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
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(rows, key = { it.id }) { r ->
                    RecordListRowCard(
                        row = r.toListRow(),
                        showDate = true,
                        onClick = { onOpenRecord(r.id) }
                    )
                }
            }
            if (rows.isEmpty()) {
                Text(
                    text = "该账户暂无流水",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
            RecordListFooter(
                page = page,
                pageSize = 100,
                totalCount = total,
                onPrev = { if (page > 0) page -= 1 },
                onNext = { page += 1 }
            )
        }
    }
}
