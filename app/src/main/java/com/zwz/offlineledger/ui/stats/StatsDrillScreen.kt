package com.zwz.offlineledger.ui.stats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.core.time.MonthRange
import com.zwz.offlineledger.data.local.dao.DrillRow
import com.zwz.offlineledger.core.accountLabel
import com.zwz.offlineledger.ui.components.RecordListFooter
import com.zwz.offlineledger.ui.components.RecordListRowCard
import com.zwz.offlineledger.ui.components.toListRow
import com.zwz.offlineledger.ui.theme.LedgerColors

/**
 * 第 167 批：分类流水**独立导航页**（NavHost destination
 * `stats-category-drill`），取代第 69 批起的页内 `ModalBottomSheet`。
 *
 * 弹窗不在返回栈里、且点行时 `closeDrill()` 会清空列表，
 * 导致从交易详情返回直接回统计页。本页与 `composable("stats")`
 * **共享 Activity 作用域的同一个 `StatsViewModel`**，`drillRows` 原样保留。
 *
 * 点行 MUST NOT 调 `closeDrill()`：返回栈由
 * `RecordDetailHost`（第 166 批，注册更晚、LIFO 优先）→ 本页
 * `BackHandler` → NavHost popBackStack 三层承担。
 * MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入筛选状态。
 *
 * **第 167 批真机修复**：`drillRows` 原是 `openSliceRows` 时的一次性快照，
 * 编辑某条流水后返回本页仍是旧值；`reload()` 只算聚合不查列表。
 * 本页 MUST 接 `refreshTick`（任何写操作都会 bump）并 `vm.reload()`，
 * 由 `StatsViewModel.reload()` 内部串行重算聚合 + 重查列表；
 * 同时提供官方 `PullToRefreshBox` 手势刷新，指示器直接绑 `state.loading`
 * 单一真相，MUST NOT 另写一套 `isRefreshing` 本地状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsDrillScreen(
    vm: StatsViewModel,
    refreshTick: Int = 0,
    onBack: () -> Unit,
    onOpenRecord: (Long) -> Unit = {}
) {
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()

    // 第 167 批：编辑 / 报销退款 / 返红包 / 删除 / 导入恢复都会 bump
    // refreshTick；独立页 MUST 跟着重查，否则返回列表还是旧快照。
    // 与 StatsScreen 同款写法，MUST NOT 另起一套刷新机制。
    LaunchedEffect(refreshTick) {
        if (refreshTick > 0) vm.reload()
    }

    // 第 168 批真机回归：翻页后 MUST 回到列表顶部，否则点「下一页」
    // 仍停在上一页的滚动位置，看起来像没换页、也容易划过头。
    LaunchedEffect(state.drillPage) {
        listState.animateScrollToItem(0)
    }

    // 独立页返回：清掉下钻状态并回统计页。详情页的 BackHandler 注册更晚，
    // 会先消费一次返回关掉自己，本 Handler 才接管，故「先回列表、再回统计」。
    BackHandler {
        vm.closeDrill()
        onBack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.closeDrill(); onBack() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    text = state.drillCategoryName + " · 流水",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    ) { pad ->
        // 第 167 批：官方下拉刷新，手势只在列表到顶时接管。
        // isRefreshing 直接读 state.loading（reload() 起止各写一次），
        // 编辑后自动刷新也会显示指示器，用户能看见「正在更新」。
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { vm.reload() },
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // 第 168 批真机回归：Column 里的 LazyColumn MUST 带 weight(1f)。
                // 否则它会吃掉全部剩余高度，把后面的空态与分页页脚挤出屏幕，
                // 表现为「账户页有分页、统计页底部没有分页跳转」。
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp)
                ) {
                    items(state.drillRows, key = { it.id }) { r ->
                        // 第 167 批：MUST NOT 在这里清空下钻状态或关闭页面，
                        // 列表状态由 Activity 作用域 VM 原样保留。
                        // 第 168 批：单一公共行组件，MUST NOT 自绘第二套。
                        RecordListRowCard(
                            row = r.toListRow(),
                            showDate = true,
                            onClick = { onOpenRecord(r.id) }
                        )
                    }
                }
                if (state.drillRows.isEmpty()) {
                    Text(
                        text = "该范围内没有符合条件的流水",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgerColors.Neutral,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                RecordListFooter(
                    page = state.drillPage,
                    pageSize = 100,
                    totalCount = state.drillTotalCount,
                    onPrev = { vm.drillPrevPage() },
                    onNext = { vm.drillNextPage() }
                )
            }
        }
    }
}
