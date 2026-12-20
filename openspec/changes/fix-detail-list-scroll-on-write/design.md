## 根因链（逐行核对）

```
onSaved / onChanged / DataRefreshBus.events
  → refreshTick += 1
  → DetailScreen: LaunchedEffect(refreshTick) { vm.bumpRevision() }
  → _filter.value = _filter.value.bumped()   // revision 变
  → pagingData: _filter.flatMapLatest { Pager(...) }  // 取消旧 Flow
  → 新 RecordPagingSource.load(offset=0)，itemCount 短暂归 0
  → LazyListState.firstVisibleItemIndex clamp 到 0 → 回顶
```

`getRefreshKey(state)` 的实现是
`state.anchorPosition?.let { (it - initialLoadSize/2).coerceAtLeast(0) }`，
注释写明「避免配置变化后跳回顶部」。它服务于 **PagingSource invalidation**
（Room / `PagingDataAdapter.refresh()` 路径）；`flatMapLatest` 是外层 Flow 切换，
新 Pager 的首次 load 必然 offset=0，anchor 拿不到。

`listState` 已是 Activity 作用域（`rememberLazyListState()` 在 `LedgerApp`），
切 Tab 不丢位置；丢的是「写操作后刷新」这一条。所以问题不在状态提升，
在**刷新方式**。

## 决策：用官方 refresh，不动 _filter

`pagingItems.refresh()` 是 `LazyPagingItems` 的官方入口：
invalidate 当前 PagingSource → `getRefreshKey(anchorPosition)` 生效 →
新数据以锚点附近 offset 加载 → refresh 期间 `LazyPagingItems` 保留现有
列表（不会 itemCount 归 0），筛选条件与 `listState` 完全不动。

与第 46 批 `anchorMonth` 单独 Flow 同类思路：
**别让刷新去动 `_filter`，否则 `flatMapLatest` 必炸重建**。

具体三处：

1. `LaunchedEffect(refreshTick)`：`if (refreshTick > 0) pagingItems.refresh()`；
   同时调 `vm.refreshCounterparties()` 补回 `bumpRevision()` 唯一的附带作用
   （`_counterparties.value = recordDao.allCounterparties()`，只读）。
2. `PullToRefreshBox.onRefresh`：删 `vm.bumpRevision()`，改 `pagingItems.refresh()`；
   `isRefreshing` 的 420ms 延时与 Snackbar 反馈不动，避免两个转圈。
3. `DetailViewModel` 新增 `fun refreshCounterparties()`；`bumpRevision()` 本身
   **保留**（其它入口仍用），不扩大改动面。

`anchorMonth` 的 `LaunchedEffect(anchorMonth, pagingItems.itemCount,
pagingItems.loadState.refresh)` 依赖 `loadState.refresh` 的 `NotLoading`，
官方 refresh 一样会走 NotLoading → Loading → NotLoading，定位月份照常工作。

## 考虑过的其他方案

| 方案 | 否决原因 |
|---|---|
| `remember { firstVisibleItemIndex }` + 保存后 `scrollToItem` | 官方 refresh 已能保位置；硬恢复会闪烁，且编辑改日期 / 导入插数据后 index 漂移 |
| 把 `getRefreshKey` 改成读 `_filter` 里的锚点 | 仍是 `flatMapLatest` 新 Pager 首次 load，anchorPosition 为 null，无效 |
| `Pager` 换成 `flow.cachedIn` + `PagingData` 手动 merge | 重写第 148 行以来的架构，回归面远大于收益 |
| 彻底不发 `refreshTick`（编辑保存只改本地行） | 明细行是 `RecordRow` 投影，本地 patch 要复制十几列 join 结果，易与 DB 漂移 |
| 明细 Tab 二期迁移到公共 `RecordListPage` | 明确登记在 `unify-record-list-pages` §9，本批不为修滚动顺手做 |

## 约束与验收

- 静态脚本 `check_detail_scroll_on_write.py` MUST 挂双 workflow，断言
  `LaunchedEffect(refreshTick)` 块内**无** `bumpRevision()`、有 `pagingItems.refresh()`；
  `onRefresh` 块内同样；`DetailViewModel` 有 `refreshCounterparties()`；
  `getRefreshKey` / `anchorPosition` / `ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC`
  / `rememberLazyListState` 锚点保持；`bumpRevision()` 仍在（不误删）。
- 本批不新增纯 JVM 单测：故障在 Compose `LazyPagingItems.refresh()` 与
  `LazyListState` 的交互，需 instrumentation / 真机；以静态契约 + 真机组级项覆盖，
  不假装单测已验。
- 版本号 `0.2.158 → 0.2.159`，零改表 DB 17，同签名覆盖安装。
