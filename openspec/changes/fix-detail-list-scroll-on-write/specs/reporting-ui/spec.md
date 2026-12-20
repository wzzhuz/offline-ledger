## ADDED Requirements

### Requirement: 明细节流写操作后刷新 MUST 保持滚动位置与筛选条件

明细 Tab 收到写操作后的进程内数据变更事件（`refreshTick`）、以及
`PullToRefreshBox` 下拉刷新，SHALL 调用 `LazyPagingItems.refresh()` 触发
当前 `PagingSource` 失效，MUST NOT 通过写回 `RecordFilter.revision` 让
`flatMapLatest` 重建 `Pager`。`RecordPagingSource.getRefreshKey()` 的
`anchorPosition` 口径 MUST 保持，列表滚动位置与筛选条件 MUST NOT 因刷新被清空。

理由：`_filter.flatMapLatest { Pager(...) }` 换的是整条 Flow，新 PagingSource
首次必然从 offset=0 加载、`itemCount` 短暂归 0，`LazyListState` 被 clamp 回顶部；
`getRefreshKey` 只在同一个 PagingSource 被 invalidate 时生效。筛选某账户全部记录
逐笔编辑时，每次保存都回顶会让使用者无法顺着列表往后核对。

#### Scenario: 筛选后逐笔编辑不回顶
- **GIVEN** 明细页筛选某账户的全部记录并滑到第 50 条
- **WHEN** 打开该条编辑并保存
- **THEN** 列表仍停在该条附近、行内容已更新、筛选条件不变，可继续往后滑

#### Scenario: 编辑改日期时记录移位但位置不回顶
- **GIVEN** 明细页按 `localDate DESC, timestamp DESC, id DESC` 排序
- **WHEN** 编辑把某条的日期 / 时间改到其它位置并保存
- **THEN** 该条按新排序出现，但列表滚动位置不回到顶部

#### Scenario: 下拉刷新与跨页事件同口径
- **GIVEN** 明细页已滚动到中段，发生导入 / 恢复 / 新记一笔 / 编辑保存任一写操作
- **WHEN** 事件触发 `refreshTick` 或使用者下拉刷新
- **THEN** 均走 `pagingItems.refresh()`，当前月份 / 当前币种立即重查且滚动位置不丢

#### Scenario: 月份定位仍可用
- **GIVEN** 使用者用 YearMonthPicker 定位到某月
- **WHEN** `anchorMonth` 的 `LaunchedEffect` 在 `loadState.refresh` 为 `NotLoading` 时执行
- **THEN** 仍滚到该月首条并消费锚点，`anchorMonth` 单独 Flow 口径不变

### Requirement: 写操作后的候选刷新 MUST 与 Pager 重建解耦

`bumpRevision()` 的附带作用（刷新筛选面板交易对方联想候选）SHALL 拆为
只读的 `refreshCounterparties()`；明细页的 `refreshTick` 与下拉刷新 MUST NOT
调用 `bumpRevision()`。`bumpRevision()` 本身 SHALL 保留供其它入口使用。

理由：只为刷新联想候选而写回 `_filter`，会把整个 Pager 一起重建，
是「顺手刷新」变成「列表回顶」的直接路径。

#### Scenario: 联想候选仍刷新
- **GIVEN** 一次写操作带来了新的交易对方
- **WHEN** 明细页收到 `refreshTick`
- **THEN** 筛选面板的联想候选更新，且 Pager 未被重建
