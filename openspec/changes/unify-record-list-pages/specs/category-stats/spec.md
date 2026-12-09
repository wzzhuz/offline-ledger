

---

## MODIFIED Requirements

### Requirement: 三级下钻路径

系统 SHALL 支持「分类占比卡 → 该分类流水」的连续路径，
MUST NOT 让使用者看完图还得重新去翻账。
「按大类」口径走 `rootCategoryId` 查该大类全部流水、
「按小类」口径走 `categoryId` 查该分类流水；
「要看小类」SHALL 通过左上角「按大类 ⇄ / 按小类 ⇄」标签切换，
MUST NOT 用一级行「⌄」内联展开二级构成。

**第 168 批修订**：明细 SHALL 走带
`LIMIT :limit OFFSET :offset` 与 `excludeFromStats = 0` 唯一口径的参数化 SQL，
`pageSize` SHALL 保持 100，MUST NOT 全量加载、MUST NOT 新建第二套分页列表。
系统 SHALL 另提供一条 `COUNT(*)` 只读 SQL 供页脚显示「共 N 条」，
其 WHERE MUST 与下钻 SQL 逐字一致（含周期区间、收支维度、
`excludeFromStats = 0`、第 167 批未分类 `IS NULL` 分支）。
统计聚合（环图 / 中心 / 两套 `checkTotals` / 排行卡）SHALL 仍走全量聚合 SQL，
MUST NOT 用分页结果集求和、MUST NOT 把 `COUNT(*)` 写进任何统计。
系统 MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入筛选状态
（第 69 / 167 批口径继续成立）。

**第 69 批原口径**（历史留痕）：下钻落点 SHALL 为**统计页内底部 sheet**。
**第 125 批原口径**（历史留痕）：点击行 SHALL 关闭 sheet 并调用
`openEditor(recordId)`。
**第 166 批修订**：点击行进只读「交易详情」，编辑降级为锁图标显式动作。
**第 167 批修订**：以上三条关于「页内 sheet / 关 sheet / 直接编辑」的表述
整体作废。下钻落点 SHALL 为 NavHost 路由 `stats-category-drill` 的独立页，
点扇区 / 图例 SHALL `vm.openSliceRows(...)` 后 `navigate` 到该路由；
点行 SHALL 直接 `onOpenRecord(recordId)` 打开顶层 `RecordDetailHost`，
MUST NOT `closeDrill()`、MUST NOT 关闭列表、MUST NOT 直接打开编辑器。
`DrillRow.id` SHALL 直接作为 recordId 传入，MUST NOT 新增查询、
MUST NOT 改投影、MUST NOT 逐行查库。

**理由**：第 69 批「不跳明细 Tab」针对的是跨 Tab 跳转与注入筛选状态，
不是禁止统计子路由；第 167 批新增的是统计内部导航页，三条禁令依然成立。
连续三次 MODIFIED 按「先归档前一批再写下一批」顺序落地，
避免同两条 Requirement 叠加未合并的 delta。第 168 批按年查看暴露出
「只有 LIMIT 没有 OFFSET」的截断；同文件 `pagedFiltered` 已有
`LIMIT :limit OFFSET :offset`，属同型复用，不改统计数字。

#### Scenario: 点扇区进独立页

- **GIVEN** 月报中「餐饮」为最大支出扇区
- **WHEN** 点扇区或图例
- **THEN** `openSliceRows` 后 `navigate("stats-category-drill")`，
      显示独立页，MUST NOT 弹出底部 sheet，MUST NOT 切到明细 Tab

#### Scenario: 点行不清列表

- **GIVEN** 独立页展示某一页若干行
- **WHEN** 点其中一行进交易详情再返回
- **THEN** 列表仍在、当前页码 / 行数与滚动位置不变，
      MUST NOT 出现「返回只剩统计页」

#### Scenario: 按年下钻不截断

- **GIVEN** 统计周期为「年」，某分类实际流水数 > 100
- **WHEN** 在独立页翻到末页
- **THEN** 能看到全部流水，页脚「共 N 条」与 N 一致
- **AND** 环图金额、百分比与中心合计与翻页前逐分一致

---

### Requirement: 下钻明细复用组合筛选且不全量加载

`DrillRow` 新增字段 SHALL 全部带默认值，旧调用点零改动可编译；
新增字段 MUST NOT 改写统计口径或 `SUM(amountCents)` 结果。
`DetailViewModel` 的三个 `filterBy*` 方法 SHALL 保留不删，
但统计侧 MUST NOT 再触发它们。
分类占比卡的扇区与**图例** SHALL 都能触发同一份下钻。

**第 125 批原口径**（历史留痕）：行点击 SHALL 只走
`openEditor(recordId)`，复用明细页、账户详情页、虚拟账本页共用的
同一条编辑路径。
**第 166 批修订**：行点击 SHALL 走 `onOpenRecord(recordId)`，
复用四处入口共用的同一个顶层 `RecordDetailHost`。
**第 167 批修订**：以上「共用编辑器 / 共用详情页」表述继续有效，
但**取数宿主**由 `StatsScreen` 内部 `viewModel()` 提升为
`LedgerApp` 的 Activity 作用域 `statsVm`，统计页与独立页共享同一实例；
MUST NOT 在两个路由各建一个 `StatsViewModel`、MUST NOT 把状态塞进路由参数、
MUST NOT 在新页重跑 `openSliceRows`。
`StatsScreen` SHALL 通过参数接收 `vm: StatsViewModel` 与
`onOpenDrill: () -> Unit`，MUST NOT 再内部创建 VM、
MUST NOT 再以 `state.drillCategoryId != null` 挂载任何页内 sheet。
编辑仍由详情页锁图标触发，四处 MUST NOT 各自再留一套详情页或直接打开编辑器。

**第 168 批修订**：`StatsViewModel` SHALL 新增
`drillPage: Int` 与 `drillTotalCount: Long`，
`openSliceRows` / `reloadDrillRows` SHALL 按 `drillPage * 100` 计算 `offset`；
`reload()` 由写操作触发时 SHALL 把 `drillPage` 归 0 再查，
MUST NOT 停留在旧页看到过期数据。
两条 `drillDownRowsFor*Currency` SHALL 加 `offset: Int` 参数与
`OFFSET :offset`，`DrillRow` 投影与第 167 批未分类 `IS NULL` 分支 SHALL 零改动。
MUST NOT 在分页后把 `COUNT(*)` 结果写进任何统计聚合。

**理由**：VM 提升已是 Activity 作用域单一实例，页码作为 `StatsUiState`
的一个字段最自然；塞路由串会分裂真相源，与项目单一真相口径冲突。
两条 SQL 的 WHERE 与投影零改动，统计结果不受影响。

#### Scenario: 两个路由共享同一分页状态

- **GIVEN** `composable("stats")` 与 `composable("stats-category-drill")`
- **WHEN** 在独立页翻到第 2 页再返回统计页、换月份
- **THEN** 换月份后回到第 1 页（`openSliceRows` 重置 `drillPage`）
- **AND** 两个路由仍接收同一个 `statsVm`，独立页 SHALL NOT 调 `viewModel(`

---

### Requirement: 分类流水独立页按明细行渲染

统计页分类占比卡点扇区 / 图例 SHALL 通过
`navController.navigate("stats-category-drill")` 打开**独立全屏页**
`ui/stats/StatsDrillScreen.kt`，MUST NOT 再用 `ModalBottomSheet` /
`AlertDialog` / `Dialog` 承载分类流水，MUST NOT 跳明细 Tab。
`stats-category-drill` SHALL NOT 出现在 `MAIN_ROUTES` 中，
因此底部 4 Tab 与中央记账按钮 SHALL 自动隐藏（沿用第 4 批二级页口径）。

`StatsViewModel` SHALL 提升到 `LedgerApp` 的 Activity 作用域，
`composable("stats")` 与 `composable("stats-category-drill")` SHALL 共享
**同一实例**；MUST NOT 把周期 / 币种 / 收支维度 / 大类小类 7 个状态塞进路由串，
MUST NOT 在新页自建 `StatsViewModel` 重查一次。
`drillRows` SHALL 原样保留，`openSliceRows(categoryId, isRoot, displayName)`、
两条下钻 SQL 的 WHERE 与 `DrillRow` 投影、第 161 批「按维度只查对应 `type`」、
第 167 批未分类 `IS NULL` 分支全部零改动。

独立页 SHALL 有返回箭头与 `{分类名} · 流水` 标题、
`rememberLazyListState()`、空态「该范围内没有符合条件的流水」。

**第 168 批修订**：独立页 SHALL 删掉自绘 `DrillRecordRow`，改调
`RecordListRowCard(row = r.toListRow(), showDate = true, onClick = ...)`，
MUST NOT 保留第二套行渲染。副标题 SHALL 由
「最多显示 100 条，按日期倒序」改为页脚形态
「第 x/y 页 · 共 N 条 · 按日期倒序」+ 上一页 / 下一页，
首页禁用上一页、末页禁用下一页；`pageSize = 100` 保持不变。
行内容 SHALL 逐项零改动沿用：30dp 方向箭头圆（← / → / ⇄ / ↩）、
描述 → 收款方 → 分类的主标题回退链、「分类 · 收款方 · 备注」副行、
经 `accountLabel` 组合的带卡号账户名、红 / 绿金额与 `signedAmount`、
划线原价与蓝 / 灰「优惠 / 手续费」标签、
`MonthRange.dateLabel` 日期 + 时刻、行高 ≥60dp，
MUST NOT 用卡片堆叠与阴影。
无分类 SHALL 继续显示「未分类」，MUST NOT 回退成「转账」、
MUST NOT 把 Room 隐式 0 重新升格为常量（第 167 批 `v0.2.145` 口径）。

**点行 SHALL 直接 `onOpenRecord(id)`，MUST NOT 调 `onDismiss()` /
`closeDrill()`**（第 167 批口径）；
`closeDrill()` SHALL 只在独立页返回 / 切周期时调用。
独立页 SHALL 挂 `BackHandler { vm.closeDrill(); onBack() }` 消费一次系统返回；
第 166 批 `RecordDetailHost` 的 `BackHandler` 因注册更晚 SHALL 优先消费，
于是返回栈为 `统计 → 分类流水 → 交易详情`：
从详情返回 SHALL 回分类流水列表且页码 / 行数 / 滚动位置 / 数据仍在，
再返回 SHALL 回统计页且周期 / 币种 / 收支维度 / 大类小类不变。
MUST NOT 向 `DetailViewModel` 注入筛选状态，MUST NOT 加「去明细」按钮。
`PullToRefreshBox` 与 `refreshTick` 刷新机制 SHALL 零改动（写操作后页码归 0 除外）。

**理由**：`ModalBottomSheet` 不是 NavHost destination，天然没有「返回回列表」
这一层；第 167 批把列表提升为路由页后，顶层详情页的返回栈自然补上中间一层。
第 167 批为赶独立页自绘了一份行，与 `RecordRowCard` 重复约 120 行；
第 168 批抽公共组件后必须收口，否则「单一渲染出口」契约名存实亡。

#### Scenario: 三级返回栈

- **GIVEN** 统计页点「餐饮」扇区进入独立流水页，点其中一行进交易详情
- **WHEN** 按一次系统返回
- **THEN** 回到「餐饮 · 流水」独立页，`drillRows` 仍在、当前页码与滚动位置保留
- **WHEN** 再按一次系统返回
- **THEN** 回到统计页，周期 / 币种 / 收支维度 / 大类小类状态不变，
      MUST NOT 出现「直接回统计页」或落到明细 Tab

#### Scenario: 独立页收口到公共组件

- **GIVEN** 全仓 `app/src/main/java/**/*.kt`
- **WHEN** 搜索流水行渲染
- **THEN** `ui/stats/` 下无 `DrillRecordRow`，独立页调 `RecordListRowCard(`
- **AND** 无 `ModalBottomSheet` / 遮罩 / 底部 4 Tab / 中央记账按钮；
      行内日期 / 时刻 / 账户 / 金额与改版前逐项一致，
      收入维度下钻只列 `INCOME`，未分类显示「未分类」
