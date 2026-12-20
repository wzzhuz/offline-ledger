## 为什么

真机反馈：**明细页筛选某账户全部记录，逐笔编辑修改后，保存一次列表就跳回前面**，
刚导入中行流水做手工调整时，每次都得重新往后滑，无法顺着列表核对。

根因不是记录重排：`pagedFiltered` 的 `ORDER BY localDate DESC, timestamp DESC, id DESC`
只在编辑改了日期 / 时间时移动单条；整列回顶来自刷新机制——
`pagingData = _filter.flatMapLatest { Pager(...) }`，而编辑保存
（`onSaved` / `onChanged` / `DataRefreshBus`）→ `refreshTick += 1`
→ `LaunchedEffect(refreshTick) { vm.bumpRevision() }` → `_filter.bumped()`
→ `flatMapLatest` 取消旧 Flow、新建 Pager → 新 PagingSource 从 offset=0 加载、
`itemCount` 短暂归 0 → `LazyListState.firstVisibleItemIndex` 被 clamp 到 0。

`RecordPagingSource.getRefreshKey()` 已写「以 anchorPosition 为中心刷新，
避免配置变化后跳回顶部」，但它**只在同一个 PagingSource 被 invalidate 时生效**；
`flatMapLatest` 换的是整条 Flow，根本走不到它。第 5 批把 `listState` 提升到
Activity 作用域解决了「切 Tab 保持位置」，写操作后保持这一层没做。

**与既有规格冲突**：`backup-restore` 的 Scenario「导入后不切月份」已写明
「列表滚动位置与筛选条件不因刷新而被清空」。第 23 批的 EventBus 承诺了这一点，
实现却用重建 Pager 兑现，编辑保存这个入口露馅了。

## 五项对齐结论

① **解决什么**：筛选后逐笔编辑，保存后回顶，无法继续往后核对。

② **改什么 / 不改什么**
- 改：`LaunchedEffect(refreshTick)` 不再 `bumpRevision()`，改调
  `pagingItems.refresh()`（invalidate 当前 PagingSource，`getRefreshKey(anchorPosition)`
  生效，refresh 期间保留现有列表）；`bumpRevision()` 的附带作用
  （刷新交易对方联想候选）拆成只读 `refreshCounterparties()`；
  `PullToRefreshBox.onRefresh` 统一走 `pagingItems.refresh()` 同口径，
  `refreshTick` 与下拉刷新两条入口都覆盖导入 / 恢复 / 新记一笔 / 编辑保存的 Bus 事件。
- **不改**：`_filter` / `RecordFilter`、`Pager` 配置、`RecordPagingSource`、
  `pagedFiltered` SQL 与排序、`listState` 作用域、`anchorMonth` 定位月份逻辑、
  编辑器与详情页的保存 / 事务、任何 CSV / 备份格式、4 Tab 与主导航；
  零改表（DB 仍 17）、零新增依赖、零 `INTERNET`。

③ **约束**：刷新态只读，MUST NOT 触发写库；`PullToRefreshBox` 与首屏加载标志仍分离；
`anchorMonth` 的 `LaunchedEffect(anchorMonth, itemCount, loadState.refresh)` 必须继续有效；
静态契约锁「refreshTick 的 effect 内 MUST NOT 出现 bumpRevision」。

④ **验收**：筛某账户全部 → 滑到第 50 条编辑保存 → 仍停在该条附近、行内容已更新、
可继续往后滑；编辑改日期时记录移位但位置不回顶；下拉刷新 / 导入恢复 /
新记一笔 / 切 Tab 返回 / 月份定位零回归；CI 静态 + 单测全绿；真机项留白。

⑤ **被否决方案**
- 保存 `firstVisibleItemIndex` 再 `scrollToItem` 硬恢复 → 会闪烁，
  且新数据插入 / 记录移位让 index 漂移，治标 ❌
- 编辑保存后不刷新明细 → 列表显示旧值，比回顶更糟 ❌
- 给 Pager 加 `key` 让它不重建 → Paging3 无此用法，且数据不会更新 ❌
- 连明细 Tab 一起迁移到 `RecordListPage` → `unify-record-list-pages` 明确
  「明细 Tab 二期迁移」，为修滚动炸掉最重的 Paging3 + 复杂筛选，回归面失控 ❌

## 影响

`reporting-ui`（明细页刷新行为）、`backup-restore`（既有 Scenario 收口）、
`build-and-ci`（静态契约）。`money-precision` / `privacy-security` /
`ledger-transactions` 不动。计划 `v0.2.158 → v0.2.159`，同签名覆盖安装。
