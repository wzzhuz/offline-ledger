## ADDED Requirements

### Requirement: 流水列表单一公共组件与行日期显示

系统 SHALL 提供 `ui/components/RecordListRow` 作为**流水列表行的唯一公共数据类**，
以及 `RecordListRowCard(row, showDate, onClick)` 作为**唯一渲染出口**。
`RecordRow` 与 `DrillRow` SHALL 各保留原有 DAO 投影，MUST NOT 为统一而改投影结构；
边界处 SHALL 通过 `toListRow()` 扩展一次性转换，MUST NOT 引入哨兵值或新真相源。

`showDate = true` 时 SHALL 显示
`MonthRange.dateLabel(localDate) + " · " + HH:mm + " · " + account`；
`showDate = false` 时 SHALL 保持 `HH:mm + account`（由明细页 `DayHeader` 供日期）。
方向箭头、主标题回退链、划线原价、优惠 / 手续费标签、金额配色 SHALL 与
第 106 批 `RecordRowCard` 逐项一致；无分类 SHALL 显示「未分类」，
MUST NOT 回退成「转账」（第 167 批 `v0.2.145` 口径）。

本批接入方 SHALL 为：统计分类流水独立页、账户详情页内嵌最近 10 条、
账户全量流水独立页、账单周期某期明细页。独立页 MUST NOT 各自自绘流水行。
明细 Tab 本批 SHALL 零改动，二期迁移在 design §9 登记，MUST NOT 借本批重写
Paging3 / `DayHeader` / 撤销 / 批量编辑。

**理由**：`RecordRowCard` 与 `DrillRecordRow` 重复约 120 行渲染逻辑，
账户内嵌 10 条因缺 `DayHeader` 整个丢掉日期，正是「同一组件 A 处修了 B 处漏了」
的同型扩散。抽公共边界而非合并投影，改动面最小且与第 167 批边界归一化同构。

#### Scenario: 账户流水显示日期

- **GIVEN** 账户详情页内嵌最近 10 条流水
- **WHEN** 查看任一行
- **THEN** 显示「12-06 · 21:00 · 交通银行信用卡(2203)」形态的日期+时刻+账户
- **AND** 统计独立页 / 全量页 / 账单周期明细页同款，MUST NOT 出现只显示时刻的行

#### Scenario: 明细 Tab 零回归

- **GIVEN** 明细 Tab 的 Paging3 列表与日期分组头
- **WHEN** 本批上线后查看
- **THEN** 渲染与筛选行为逐项不变，`DetailScreen.kt` 本批零改动

---

### Requirement: 流水列表分页且合计口径不变

分类下钻与账户全量流水 SHALL 提供页脚
「上一页 / 第 x/y 页 · 共 N 条 / 下一页」，首页禁用上一页、末页禁用下一页。
两条 `drillDownRowsFor*Currency` SHALL 加 `offset: Int` 与
`ORDER BY ... LIMIT :limit OFFSET :offset`，`pageSize = 100` 保持不变；
系统 SHALL 新增一条 `COUNT(*)` 只读 SQL，其 WHERE MUST 与下钻 SQL 逐字一致
（含周期区间、收支维度、`excludeFromStats = 0`、未分类 `IS NULL` 分支）。

环图切片、中心净支出 / 净收入、两套 `checkTotals` 合计、排行卡 SHALL
**继续走全量聚合 SQL**，MUST NOT 用分页结果集求和，MUST NOT 把 `COUNT(*)`
结果写进任何统计。写操作触发 `refreshTick` 后 SHALL 把 `drillPage` 归 0 再查，
MUST NOT 停留在旧页看到过期数据。

MUST NOT 把 `LIMIT 100` 改成 `LIMIT 9999` 或任何全量加载写法。

**理由**：按年查看一个分类轻松超过 100 条，现有只有 `LIMIT` 无 `OFFSET`；
同文件 `pagedFiltered` 早有 `LIMIT :limit OFFSET :offset` 可直接同构。
分页只影响「看多少行」，不能影响「账算得准」。

#### Scenario: 按年翻到 101 条以后

- **GIVEN** 按年查看，某分类实际有 260 条流水
- **WHEN** 点「下一页」两次
- **THEN** 显示第 3/3 页且能查到第 101–260 条，页脚「共 260 条」
- **AND** 环图金额与中心合计与翻页前逐分一致

---

### Requirement: 账户全量流水为独立导航页且与明细 Tab 解耦

账户详情页「查看全部流水」SHALL 打开 NavHost destination
`account-records/{accountId}`（独立页，不在 `MAIN_ROUTES`），
MUST NOT 调 `detailVm.filterByAccount`、MUST NOT `navigate("detail")`。
该页 SHALL 用账户专属 Paged 查询 + 公共页脚，关闭后 SHALL 回账户详情页，
返回栈为 `资产 → 账户详情 → 全量流水 → 交易详情`。
MUST NOT 改动顶层 `RecordDetailHost` 与第 166 批跨入口先详情后编辑口径。

**理由**：第 167 批已把统计分类流水改成独立导航页并验证返回栈更顺；
账户「查看全部」仍借用明细 Tab 的全局筛选状态，是同一架构不一致的残留。
解耦后明细 Tab 的筛选状态不再被账户页隐式改写。

#### Scenario: 查看全部不再跳明细 Tab

- **GIVEN** 在某账户详情页
- **WHEN** 点「查看全部流水」再按系统返回
- **THEN** 回到该账户详情页，MUST NOT 出现在明细 Tab
- **AND** 明细 Tab 既有筛选条件未被改写

---

### Requirement: 账单周期某期可点进该期逐笔明细

历史账单页整期卡片 SHALL 可点，打开该期逐笔流水的独立页。
区间 SHALL 直接复用 `BillingCycle.periodsFromTimeline` 产出的 `period`
（`queryFromLocalDate` / `fromLocalDate` / `toLocalDate` /
`contains(localDate, timestamp)` / `isShiftedToNext`），
MUST NOT 按 `yearMonth BETWEEN` 重算，MUST NOT 丢掉 `billingCutoffHour`
的 timestamp 半开区间精筛。逐笔金额合计 SHALL 与卡片 `amountCents` 相等；
分期摊入 SHALL 单独一行显示，MUST NOT 混进逐笔流水。

**理由**：`recordsForBillingCycle` 本就查了明细，历史账单页只 `sumOf` 不渲染；
且账单周期带日切与时间线覆盖，按自然月重算会与卡上金额对不上。

#### Scenario: 日切交易归期正确

- **GIVEN** 启用账单日日切，某笔交易在账单日 18:00 之后
- **WHEN** 点开它实际所属的那一期明细
- **THEN** 该笔出现在这一期，逐笔合计等于卡片金额
- **AND** MUST NOT 因按自然月重算而串到上一期

---

## MODIFIED Requirements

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

**第 168 批修订**：两条下钻 SQL 的 `LIMIT 100` 改为
`LIMIT :limit OFFSET :offset` 后，`reload()` / `reloadDrillRows()` SHALL
先把 `drillPage` 归 **0**，再按 `OFFSET 0` 重查两条下钻 SQL 与 `COUNT(*)`；
MUST NOT 复用刷新前的页码或旧 `drillTotalCount`。
下拉刷新 SHALL 同样回到第 1 页。
原正文「MUST NOT 改两条 `LIMIT 100` SQL」在本批按 design §3
**整体翻转**为「MUST 加 OFFSET、MUST NOT 改 WHERE 与投影」；
`DrillRow` 投影、第 161 批「按维度只查对应 `type`」、
第 167 批未分类 `IS NULL` 分支、6 条收支聚合 SQL 仍 MUST 零改动。

**理由**：`v0.2.144` 真机发现从独立页进交易详情、编辑后返回，列表仍是旧信息，
必须退回统计卡片重新点扇区才更新；根因是 `drillRows` 是快照、`reload()`
只算聚合不查列表。把重查并入 `reload()` 同一 coroutine，既让 `refreshTick`
与下拉手势共用一条路径，又避开 `s.copy` 的竞态覆盖。第 168 批分页后，
若刷新仍留在第 3 页会看到过期页数据，故新增「归 0 再查」。

#### Scenario: 编辑后返回列表即时刷新并回第一页

- **GIVEN** 用户翻到第 3 页，点某行进交易详情，编辑金额 / 分类 / 时间并保存
- **WHEN** 返回分类流水独立页
- **THEN** `refreshTick` 变化触发 `vm.reload()`，`drillPage` 归 0，
      聚合与 `drillRows` 一起重算，页脚显示「第 1/y 页」且列表含新值
- **AND** 统计卡片的周期 / 币种 / 收支维度 / 大类小类状态不变，
      MUST NOT 退回统计页重新进入，MUST NOT 停在「第 3 页」显示旧值

#### Scenario: 下拉刷新且行样式零回归

- **GIVEN** 独立流水页已打开
- **WHEN** 在列表顶部下拉
- **THEN** 官方 `PullToRefreshBox` 指示器出现，`vm.reload()` 重查列表并回第 1 页
- **AND** 公共 `RecordListRowCard` 行样式、收入维度只列 `INCOME`、
      未分类显示「未分类」全部零回归，无新增业务按钮、无第三方依赖

---

### Requirement: 账户详情独立页与卡片直达

账户详情 SHALL 为**独立页**（route `account-detail/{accountId}`），MUST NOT 再是
居中弹窗；系统返回键与左上角返回 SHALL 回资产页，MUST NOT 改 4 Tab 主结构。
资产页 SHALL 支持**短按整张账户卡直达**详情页；整格长按 SHALL 仍由
`longPressDraggableHandle` 拖动排序，两种手势 MUST 共存、MUST NOT 互相抢占。

详情页右上角 ⋮ SHALL 收口 5 项：对账 / 编辑账户 / 删除账户 /
归档或恢复 / 查看全部流水。**「上移」「下移」MUST 砍掉** —— 长按拖动排序
已覆盖，菜单里再放是冗余。资产页卡片右侧 ⋮ 与它下面的 7 项菜单 SHALL 撤掉。

详情页 SHALL 展示账户汇总信息（当前余额、本期对账、上次对账、关联笔数）、
逐笔分期（已出 / 剩余 / 未到期 / 首期出账日 / 每月账单日 / 编辑 / 标记结清）、
余额调整记录折叠与账户专属流水。第 106 批 2A MODIFIED：页内 SHALL 保留
**最近 10 条**内嵌列表，另 SHALL 提供「查看全部流水」入口。

**第 168 批修订**：「查看全部流水」SHALL 打开 NavHost 独立页
`account-records/{accountId}`（由 ADDED「账户全量流水为独立导航页且与明细 Tab 解耦」
约束），MUST NOT 再 `navigate("detail")` + `detailVm.filterByAccount`，
MUST NOT 依赖 `DetailFilterLauncher` 的跨 Tab 注入。
内嵌最近 10 条 SHALL 改调 `RecordListRowCard(showDate = true)`，
每行 MUST 显示日期以便对账。
整页 SHALL 用一个 `LazyColumn` 承载所有区块，
MUST NOT 在 `Column` 里嵌套 `LazyColumn` 造成无限高度或内嵌滚动打架。

**理由**：第 167 批已把统计分类流水改成独立导航页并验证返回栈更顺；
账户「查看全部」仍借用明细 Tab 的全局筛选状态，是同一架构不一致的残留。
解耦后明细 Tab 的筛选状态不再被账户页隐式改写；内嵌速览缺日期则失去对账能力。

#### Scenario: 点卡片进详情、返回回资产页

- **GIVEN** 资产页任意一张未归档账户卡
- **WHEN** 短按卡片、再按系统返回键
- **THEN** 进入独立详情页、按返回回到资产页，MUST NOT 直接退到桌面
- **AND** 长按同一张卡仍能拖动排序，MUST NOT 误触进详情页

#### Scenario: 账户页查看全部不再跳明细 Tab

- **GIVEN** 已进入账户详情页
- **WHEN** 点右上角 ⋮ →「查看全部流水」，再按系统返回
- **THEN** 进入 `account-records` 独立页、返回回到该账户详情页，
      MUST NOT 出现在明细 Tab
- **AND** ⋮ 仍恰好 5 项，明细 Tab 既有筛选条件未被改写

---

### Requirement: 账户概括页（第 106 批）

第 105 批把旧弹窗整块平移进独立页，汇总、分期、校准、流水仍堆在一条
`LazyColumn` 里；分期逐笔 3 行文本 + 2 个按钮无卡片无间距，结清笔不判定完成、
永久占位，流水行只有「分类 / 日期 / 金额」三列。本批 SHALL 升级为**账户概括页**：

- **3A 分区**：顶部 SHALL 为汇总大卡（大号全额余额、`headlineMedium`；本期对账
  次大；关联流水 / 活跃分期 / 余额校准 / 未到期 4 个现成指标），四个模块
  SHALL 各自独立 `SectionCard` + 小节标题，MUST NOT 再靠 `Spacer(8.dp)` 分界。
  4A：MUST NOT 新增按账户月度流入流出聚合 SQL。
- **1A 分期**：活跃笔 SHALL 用卡片（交易名 + 进度条 + 每期 / 已出 / 剩余 +
  本期应还 / 未到期），首期出账日 / 账单日 / 差额 / 编辑 / 标记结清等次级字段
  SHALL 展开才显示；已完成笔 SHALL 用紧凑表格式一行、默认折叠在「已完成（N）」
  里，MUST NOT 带操作按钮。
- **完成判定**：唯一出口 `InstallmentMath.isCompleted` SHALL 为
  `settled || remainingPeriods <= 0`，MUST NOT 只看 `settled`（自然走完但没点
  结清的计划会永久占列表）。
- **清理已完成**：折叠区 SHALL 提供「清理已完成」一键入口 + 二次确认，
  SHALL 走纯 JVM `InstallmentCodec.pruneCompleted`。清理 MUST 只删
  `installmentPlansRaw` 里的计划，MUST NOT 删任何交易流水、MUST NOT 动
  `installmentTrashRaw`、MUST NOT 影响 `unbilledByAccount` 与对账金额。
  MUST NOT 自动定时清理；恢复旧加密备份把已完成计划带回来是备份语义，不是 bug。
- **2A 流水与交易摘要**：分期卡片 SHALL 按 `recordId` 单独反查交易摘要
  （描述 → 对方 → 分类 → 备注 → 流水号），MUST NOT 依赖内嵌流水 LIMIT；
  内嵌列表 SHALL 缩到最近 10 条。
  **第 168 批修订**：内嵌列表 SHALL 改调
  `RecordListRowCard(row = r.toListRow(), showDate = true, onClick = ...)`
  —— 公共单一渲染出口，MUST NOT 在账户详情页保留第二套自绘行、
  MUST NOT 直调旧 `RecordRowCard`；每行 MUST 显示日期 + 时刻 + 账户。
  `RecordRowCard` 本批 SHALL 继续由明细 Tab 使用（二期迁移登记），
  MUST NOT 删除。「查看全部流水」SHALL 置顶并走第 168 批独立页。
- **零回归**：第 106 批原始口径为零改表（Room version 仍 9）、零改备份 DTO
  （CURRENT 仍 8）、零改 CSV / 统计 SQL / 4 Tab / ⋮ 五项；
  第 168 批同样**零改表（DB 16）**、零改备份与 CSV 格式语义，
  从 `v0.2.145` 可直接覆盖安装。

**理由**：第 106 批把 `RecordRowCard` 抽成「单一渲染出口」，
第 167 批又在统计页自绘一套 `DrillRecordRow`；本批把两处一起收口到
`RecordListRowCard`，避免单一出口名存实亡，并顺带补上账户内嵌速览缺的日期。

#### Scenario: 5 笔分期含 3 笔完成，首屏不炸

- **GIVEN** 某信用卡有 2 笔进行中、3 笔已完成分期
- **WHEN** 进入账户详情
- **THEN** 顶部汇总卡显示「活跃分期 2 笔」，分期区常驻 2 张活跃卡片，
  3 笔已完成收在折叠的「已完成（3）」里，MUST NOT 平铺 3 行文本
- **AND** 每张活跃卡片显示「交易名 · 日期 · 总额」，能据此判断是哪笔消费

#### Scenario: 一键清理已完成后对账不变

- **GIVEN** 已完成区展开，有 3 笔完成计划
- **WHEN** 点「清理已完成」并确认
- **THEN** 二次确认弹窗 MUST 明说「只删辅助计划、不删流水、旧备份可能带回」
- **AND** 清理后资产页「本期对账」与账户余额 MUST 不变，主账本明细里
  这些消费流水 MUST 仍在，回收站配套计划 MUST 不受影响
- **AND** 下次导出加密备份 MUST NOT 再带这 3 笔计划

#### Scenario: 最近流水带日期且与公共组件同口径

- **GIVEN** 账户有多笔带对方 / 标签 / 卡号的流水
- **WHEN** 看账户详情「最近流水」
- **THEN** 每行 SHALL 显示主标题 / 副行 / **日期 · 时刻 · 账户** / 标签 /
      带符号金额，与公共 `RecordListRowCard` 完全一致，整行可点进交易详情
- **AND** 内嵌 MUST 最多 10 条，点「查看全部流水」进 `account-records` 独立页，
      MUST NOT 跳明细 Tab
