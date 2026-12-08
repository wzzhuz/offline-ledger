## ADDED Requirements

### Requirement: 统计分类流水为独立导航页且返回栈完整

统计页分类下钻 SHALL 是 NavHost destination `stats-category-drill`
（`ui/stats/StatsDrillScreen.kt`）而非任何模态弹层。
该路由 SHALL NOT 进入 `MAIN_ROUTES`，底部 `NavigationBar`、
中央 `FloatingActionButton` 与顶部主 Tab 状态栏薄层 SHALL 随之隐藏，
呈现为「点开了一页」的二级页（沿用第 4 批口径）。

`LedgerApp` SHALL 在 Activity 作用域创建唯一 `statsVm: StatsViewModel`
（与第 5 批 `detailVm` 同构），`StatsScreen` SHALL 以参数接收它；
MUST NOT 在 `StatsScreen` 或独立页内部再调 `viewModel(`。
`composable("stats")` SHALL 传 `onOpenDrill = { navController.navigate("stats-category-drill") }`；
独立页 SHALL 传 `onBack = { statsVm.closeDrill(); goBack() }` 与
`onOpenRecord = { rid -> openRecordDetail(rid) }`。

独立页 SHALL 挂 `BackHandler` 消费系统返回并同时 `closeDrill()` +
`popBackStack()`；第 166 批 `RecordDetailHost` 的 `BackHandler` 因注册在
Scaffold 之后（LIFO）SHALL 优先消费，于是系统返回顺序为
**先关交易详情 → 回分类流水独立页 → 回统计页**。
从详情页返回 SHALL 回列表且 `drillRows` / `LazyColumn` 滚动位置仍在；
MUST NOT 直接回统计页、MUST NOT 落到明细 Tab、MUST NOT 退出 App。

`RecordDetailHost` / `RecordDetailPage.kt` / 四处入口
（明细 Tab / 统计下钻 / 账户详情 / 虚拟账本）的 `onOpenRecord`
语义 SHALL 零改动；第 166 批「先详情后编辑」、四类关联反向展示、
三个动作入口、锁图标进编辑全部保持。
独立页标题栏 SHALL 用 `Row + IconButton + statusBarsPadding()` 手写，
MUST NOT 引入实验性 `TopAppBar` 或新增组件依赖。

**理由**：使用者真机发现从分类流水的交易详情返回直接回统计页；
`ModalBottomSheet` 不是导航目的地，天然缺「列表」这一层返回栈。
把列表提升为路由页后，第 166 批顶层详情页的结构不用改一行就补齐中间层。
同类 App 一羽的统计分类 TOP 流水列表也是独立页。

#### Scenario: 二级页形态

- **GIVEN** 从统计页点分类扇区
- **WHEN** 独立页打开
- **THEN** 有返回箭头与「{分类名} · 流水」标题，
      底部 4 Tab 与中央记账按钮隐藏，无遮罩、无半屏态

#### Scenario: 两次返回各回一层

- **GIVEN** 独立页点行进交易详情
- **WHEN** 连按两次系统返回
- **THEN** 第一次回分类流水独立页（数据仍在）、第二次回统计页，
      MUST NOT 出现跳层或退出 App

---

### Requirement: 分类流水独立页随写操作刷新且支持下拉刷新

分类流水独立页 SHALL 接收 `refreshTick: Int` 并挂
`LaunchedEffect(refreshTick) { if (refreshTick > 0) vm.reload() }`。
任何写操作（编辑 / 报销退款 / 中奖返款 / 返红包 / 删除 / 导入恢复）
SHALL 通过 `LedgerApp` 的 `refreshTick += 1` 触发该刷新，
独立页 MUST NOT 停留在 `openSliceRows` 时的一次性 `drillRows` 快照。

`StatsViewModel.reload()` SHALL 在 `s.copy(...)` 聚合写回之后，
**同一个 `viewModelScope.launch` 内串行**调用
`private suspend fun reloadDrillRows()`，按 `drillCategoryId` 与
`drillIsRoot` 选择 `drillDownRowsForRootCurrency` /
`drillDownRowsForCurrency` 重查当前分类流水。
`StatsUiState` SHALL 增 `drillIsRoot: Boolean = false`，
`openSliceRows(categoryId, isRoot, displayName)` SHALL 写入 `isRoot`，
`openCategory` / `closeDrill` / `backToChildren` / `setShareDimension`
SHALL 复位为 `false`。
`reloadDrillRows()` 写回前 SHALL 校验
`_state.value.drillCategoryId == cid`，查询期间若已 `closeDrill()`
MUST NOT 把已关闭的列表复活。
MUST NOT 为 drillRows 另起 `viewModelScope` —— `reload()` 用
`s.copy(...)` 写回，异步并发会让旧 `drillRows` 覆盖新值（竞态）。
MUST NOT 改两条 `LIMIT 100` SQL、`DrillRow` 投影、
第 161 批「按维度只查对应 `type`」口径、6 条收支聚合 SQL。

独立页 SHALL 使用官方
`androidx.compose.material3.pulltorefresh.PullToRefreshBox` 提供下拉刷新，
手势只在 `LazyColumn` 到顶时接管（与明细页第 41 批同款），
`isRefreshing` SHALL 直接绑定 `state.loading` 单一真相，
`onRefresh` SHALL 调 `vm.reload()`。
MUST NOT 另写一套本地 `isRefreshing` 可变状态、
MUST NOT 加「刷新」业务按钮（第 41 批口径）、
MUST NOT 引入第三方下拉刷新库。
编辑后自动刷新 SHALL 同样显示指示器，让用户看见「正在更新」。

若编辑把某条流水改成不属于当前分类 / 当前周期 / 当前币种，
重查后该行消失 SHALL 是正确结果，MUST NOT 为「保留旧行」而绕过 SQL 口径。

**理由**：真机发现从独立页进交易详情、编辑后返回，列表仍是旧信息，
必须退回统计卡片重新点扇区（`openSliceRows` 重查）才更新；
独立页也没有下拉刷新能力。根因是 `drillRows` 是快照、而 `reload()`
只算聚合不查列表。把重查并入 `reload()` 同一 coroutine，
既让 `refreshTick` 与下拉手势共用一条路径，又避开 `s.copy` 的竞态覆盖。

#### Scenario: 编辑后返回列表即时刷新

- **GIVEN** 统计页点「餐饮」进独立流水页，点某行进交易详情，
      点锁图标编辑金额 / 分类 / 时间并保存
- **WHEN** 返回分类流水独立页
- **THEN** `refreshTick` 变化触发 `vm.reload()`，
      聚合与 `drillRows` 一起重算，列表显示编辑后的新值，
      刷新期间显示官方指示器
- **AND** 统计卡片的周期 / 币种 / 收支维度 / 大类小类状态不变，
      MUST NOT 退回统计页重新进入，MUST NOT 停在旧快照

#### Scenario: 下拉刷新且行样式零回归

- **GIVEN** 独立流水页已打开
- **WHEN** 在列表顶部下拉
- **THEN** 官方 `PullToRefreshBox` 指示器出现，`vm.reload()` 重查列表，
      松手后数据更新，无新增业务按钮、无第三方依赖
- **AND** `DrillRecordRow` 行样式、100 条上限、
      收入维度只列 `INCOME` 全部零回归

---

### Requirement: 未分类图例与分类流水行 MUST 显式标注

`DonutChart` 图例 SHALL 保留 `if (cid != null)` 的 nullable 分支：
`cid == null` 时 MUST 走 `CategoryIcon(name = row.name, colorHex = null, size = 32)`，
MUST NOT 拿 `0` 去查 `CategoryGlyph` 图标。
`StatsDrillScreen.DrillRecordRow` 对 `r.categoryName == null` 的流水
SHALL 显示「**未分类**」，MUST NOT 沿用 `?: "转账"` 把无分类支出混成转账。
分类占比卡 SHALL 继续用 `nameOf(null) → "未分类"` 的显式回退，
MUST NOT 依赖「查 0 查不到分类名」的巧合。

**理由**：修下钻 SQL 后未分类流水能查出来，但若图例仍查 id=0 图标、
明细行仍显示「转账」，使用者点进去会更困惑。三处展示语义 MUST 与
`DrillTarget.Uncategorized` 一致。

#### Scenario: 图例不查哨兵图标

- **GIVEN** 分类占比卡含「未分类」扇区，`categoryIds` 对应项为 `null`
- **WHEN** 渲染图例行
- **THEN** 走 `CategoryIcon` 分支，MUST NOT 以 0 为 id 查 `CategoryGlyph`

#### Scenario: 明细行显示未分类

- **GIVEN** 独立流水页列出一条 `categoryName == null` 的支出
- **WHEN** 渲染该行
- **THEN** 主标题或副行出现「未分类」，MUST NOT 出现「转账」

---

## MODIFIED Requirements

### Requirement: 全仓模态底部弹层 MUST 跳过半屏态

全仓所有以 `androidx.compose.material3.ModalBottomSheet` 为壳的**模态**
弹层 SHALL 显式传
`sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`，
MUST NOT 使用默认三态 `Hidden / PartiallyExpanded / Expanded`。
打开 SHALL 直接进入 `Expanded`（接近全屏），MUST NOT 停在半屏预览态。
系统返回键 / 侧滑返回手势 SHALL **一次**触发 `onDismissRequest` 并关闭弹层，
MUST NOT 先退回 `PartiallyExpanded` 再要求第二次返回；
下滑弹层、点遮罩（scrim）SHALL 同样一次关闭。

**第 167 批收窄适用范围**：统计页分类下钻已改独立导航页，
**不再属于本契约适用范围**；当前唯一适用点为
`AccountSelectDialog`（`ui/components/AccountSelectSheet.kt`），
自第 85 批起已遵守，本批 MUST 保持零改动。
第 165 批归档章节里「统计页系统返回一次关闭」「打开即全展开且点行仍走编辑路径」
两个 Scenario 改列为**历史留痕**（描述 `v0.2.141` 当时行为），
现行行为以本批 ADDED「统计分类流水为独立导航页且返回栈完整」为准。
`check_modal_sheet_dismiss.py` 的调用点数量断言 SHALL 从 `>= 2` 放宽为
`>= 1`，并 SHALL 主动拦「统计下钻文件残留 `ModalBottomSheet`」；
遍历式逐个断言的结构 SHALL 保留，以后新增第三个模态弹层 CI 仍立刻拦。

MUST NOT 自造 `BackHandler` 接管**模态弹层**返回（只修一条路径，
下滑仍回半屏，且会与 scrim / 内部 `LazyColumn` 嵌套滚动抢事件）；
本批独立导航页的 `BackHandler` 不受此限（它是 NavHost destination，
不是模态弹层）。
MUST NOT 手写 `NestedScrollConnection`；
MUST NOT 给 `LazyColumn` 设 `userScrollEnabled = false`；
MUST NOT 改用 `BottomSheetScaffold`；MUST NOT 引入第三方 bottom-sheet 实现库。
`ModalBottomSheet` SHALL 继续来自已在用的
`androidx.compose.material3:material3`（Compose BOM 2026.06.00），
零新增依赖 / 零新增权限 / 零新增 drawable / 零 `INTERNET`。

**理由**：第 165 批把口径升格为通用契约 + 遍历式断言是因为当时统计页漏网；
第 167 批删掉统计页弹层后，若仍锁 `>= 2` 个调用点会逼出假实现。
契约本身不废，只是适用范围回到第 85 批的账户选择器，
并新增一条反面防止统计页弹层回归。这是刚归档就收窄，如实登记。

#### Scenario: 账户选择器零回归

- **GIVEN** 退款 / 中奖返款 / 返红包页的账户选择器
- **WHEN** 打开并做系统返回
- **THEN** 仍一次关闭、打开即全展开，第 85 / 165 批修复零回归

#### Scenario: 统计下钻不再有模态弹层

- **GIVEN** 全仓 `app/src/main/java/**/*.kt`
- **WHEN** 跑 `check_modal_sheet_dismiss.py`
- **THEN** 唯一 `ModalBottomSheet(` 调用点在 `AccountSelectSheet.kt`
- **AND** 若有人在 `ui/stats/` 下重新加回 `ModalBottomSheet`，脚本返回非 0

---
