## REMOVED Requirements

### Requirement: 分类流水页内底部 sheet 按明细行渲染

**理由**：第 69 批把分类下钻定为「统计页内 `ModalBottomSheet` 唯一落点」，
第 125 批让点行先 `closeDrill()` 再开单条记录，第 165 批补了跳过半屏态。
使用者真机（`v0.2.142`）发现：弹窗不在 NavHost 返回栈里，
且点行时列表状态被清空，导致从交易详情返回直接回统计页、回不到分类列表。
第 167 批改为独立导航页，本条 Requirement 的「页内底部 sheet」前提整体作废，
由 ADDED「分类流水独立页按明细行渲染」取代。
第 165 批「全仓模态弹层跳过半屏」通用契约**不废**，只是统计页不再属于适用范围。

---

## ADDED Requirements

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
`drillRows` SHALL 原样保留，`openSliceRows(categoryId, isRoot, displayName)`
与两条 `LIMIT 100` SQL、`DrillRow` 投影、第 161 批「按维度只查对应 `type`」
全部零改动。

独立页 SHALL 有返回箭头与 `{分类名} · 流水` 标题、
「最多显示 100 条，按日期倒序」副标题、`rememberLazyListState()`、
空态「该范围内没有符合条件的流水」。
每行 `DrillRecordRow` SHALL 逐项零改动沿用：
30dp 方向箭头圆（← / → / ⇄ / ↩）、描述 → 收款方 → 分类的主标题回退链、
「分类 · 收款方 · 备注」副行、经 `accountLabel` 组合的带卡号账户名、
红 / 绿金额与 `signedAmount`、划线原价与蓝 / 灰「优惠 / 手续费」标签、
`MonthRange.dateLabel` 日期、行高 ≥60dp，MUST NOT 用卡片堆叠与阴影。

**点行 SHALL 直接 `onOpenRecord(id)`，MUST NOT 调 `onDismiss()` /
`closeDrill()`**（翻转第 125 / 166 批口径）；
`closeDrill()` SHALL 只在独立页返回 / 切周期时调用。
独立页 SHALL 挂 `BackHandler { vm.closeDrill(); onBack() }` 消费一次系统返回；
第 166 批 `RecordDetailHost` 的 `BackHandler` 因注册更晚 SHALL 优先消费，
于是返回栈为 `统计 → 分类流水 → 交易详情`：
从详情返回 SHALL 回分类流水列表且行数 / 滚动位置 / 数据仍在，
再返回 SHALL 回统计页且周期 / 币种 / 收支维度 / 大类小类不变。
MUST NOT 向 `DetailViewModel` 注入筛选状态，MUST NOT 加「去明细」按钮。

**理由**：`ModalBottomSheet` 不是 NavHost destination，天然没有「返回回列表」
这一层；只记住状态、关详情后重开是假独立页，半屏与遮罩问题还在。
把列表提升为路由页后，第 166 批顶层详情页的返回栈自然补上中间一层，
且不需要改详情页任何代码。行样式整块搬移而非重写，避免统计口径与视觉回归。

#### Scenario: 三级返回栈

- **GIVEN** 统计页点「餐饮」扇区进入独立流水页，点其中一行进交易详情
- **WHEN** 按一次系统返回
- **THEN** 回到「餐饮 · 流水」独立页，`drillRows` 仍在、`LazyColumn` 滚动位置保留
- **WHEN** 再按一次系统返回
- **THEN** 回到统计页，周期 / 币种 / 收支维度 / 大类小类状态不变，
      MUST NOT 出现「直接回统计页」或落到明细 Tab

#### Scenario: 独立页形态与行样式

- **GIVEN** 独立流水页打开
- **WHEN** 查看壳与行
- **THEN** 无 `ModalBottomSheet`、无遮罩、无底部 4 Tab 与中央记账按钮；
      标题「{分类名} · 流水」，每行仍是原 `DrillRecordRow` 全部要素
- **AND** 收入维度下钻只列 `INCOME`，第 161 批口径零回归

---

### Requirement: 无分类流水在分类占比与下钻中 MUST 以 nullable 贯通

`RecordEntity.categoryId` / `rootCategoryId` SHALL 保持可空（无分类流水存 `NULL`），
MUST NOT 为了消除歧义而把无分类流水硬塞进一个默认分类。
`CategoryTotalRow.categoryId` 是非空 `Long` 投影，Room 对 `GROUP BY categoryId`
的 `NULL` 组经 `Cursor.getLong()` 兜成 `0`；该 `0` SHALL 只在
`core/CategoryRef.fromRowId()` 这**唯一边界归一化出口**被还原成 `null`，
MUST NOT 在切片 / 抵扣表 / 下钻 / UI 任何一处再出现「未分类 = 0」常量或 `?: 0L`。

DAO → ViewModel 边界 SHALL 通过 `toCategorySums()` / `toCategorySumMap()`
把全部收支、退款、成本聚合行统一转成 `Long?` 键；
`ChartSlice.id`、`ChartData.netSlices` 的 `settlements`、
`ShareSlicePolicy.incomeDeductions` 返回值 SHALL 同为 `Long?` 键，
无分类抵扣 MUST 按 `settlements[s.id]` 命中，MUST NOT 静默丢失导致合计漂移。

下钻目标 SHALL 由 `ui/stats/DrillTarget` 显式三态表达：
`None`（未打开）/ `Category(id)`（具体分类）/ `Uncategorized`（无分类）。
`StatsUiState` MUST NOT 再用一个 `drillCategoryId: Long?` 同时兼任
「未打开」与「未分类」（一字段两义）。下钻 SQL 参数 SHALL 为 `Long?`：
`drillDownRowsForCurrency` / `drillDownRowsForRootCurrency` MUST 含
`(:cid IS NULL AND r.categoryId IS NULL) OR r.categoryId = :cid` 分支
（大类侧同理），MUST NOT 用 `= 0` 查真实 `NULL` 数据；
`LIMIT :limit`、`excludeFromStats = 0`、`r.type = :typeFilter`、
`currencyCode = :currencyCode` 全部 SHALL 保持零改动。

点扇区 / 图例时 `StatsScreen.openAt()` SHALL 把 `sl.id == null` 当作合法的
「未分类」目标传入 `vm.openSliceRows`，MUST NOT 用 `val id = sl.id ?: return` 吞掉。
`reloadDrillRows()` SHALL 用穷尽 `when` 处理三态，`None` 直接返回、
`Uncategorized` 传 `null`，MUST NOT 另起一套刷新机制。

**理由**：使用者真机发现「未分类」扇区点进去是空列表，但库里确有一条无分类流水。
根因是投影层把 `NULL` 隐式兜成 `0`，而下钻 SQL 写死 `= :categoryId` 查 `0`。
把 `0` 升格成常量（哨兵方案）会让以后每个新消费方都得记得特判，
正是第 128/164/165 批「同一概念多处漏改」的腐化路径。
边界归一化 + 显式三态让编译器替我们找漏，且不碰 6 条收支聚合 SQL 敏感区。

#### Scenario: 未分类扇区能点开并列出流水

- **GIVEN** 当前币种当月有且仅有一条 `categoryId IS NULL` 的支出流水
- **WHEN** 点分类占比卡的「未分类」扇区或图例行
- **THEN** 进入独立流水页并列出该 1 条流水，MUST NOT 是空列表
- **AND** `drillTarget == DrillTarget.Uncategorized`，
      下钻 SQL 走 `IS NULL` 分支，MUST NOT 走 `= 0`

#### Scenario: 写操作刷新后仍未分类数据

- **GIVEN** 独立流水页正显示「未分类」的 1 条流水
- **WHEN** 编辑该流水保存，或下拉刷新
- **THEN** `reloadDrillRows()` 穷尽三态后仍传 `null`，流水仍在列表里
- **AND** 有分类的下钻、两套合计校验、统计数字 MUST 逐项零回归

---

## MODIFIED Requirements

### Requirement: 三级下钻路径

系统 SHALL 支持「分类占比卡 → 该分类流水」的连续路径，
MUST NOT 让使用者看完图还得重新去翻账。
「按大类」口径走 `rootCategoryId` 查该大类全部流水、
「按小类」口径走 `categoryId` 查该分类流水；
「要看小类」SHALL 通过左上角「按大类 ⇄ / 按小类 ⇄」标签切换，
MUST NOT 用一级行「⌄」内联展开二级构成。
明细 SHALL 走带 `LIMIT :limit` 与 `excludeFromStats = 0` 唯一口径的参数化 SQL，
MUST NOT 全量加载、MUST NOT 新建第二套分页列表。
系统 MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入筛选状态。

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
MUST NOT 改 `LIMIT :limit` 投影、MUST NOT 逐行查库。

**理由**：第 69 批「不跳明细 Tab」针对的是跨 Tab 跳转与注入筛选状态，
不是禁止统计子路由；第 167 批新增的是统计内部导航页，三条禁令依然成立。
连续两次 MODIFIED 按「先归档第 166 批再写第 167 批」顺序落地，
避免同两条 Requirement 叠加未合并的 delta。

#### Scenario: 点扇区进独立页

- **GIVEN** 月报中「餐饮」为最大支出扇区
- **WHEN** 点扇区或图例
- **THEN** `openSliceRows` 后 `navigate("stats-category-drill")`，
      显示独立页，MUST NOT 弹出底部 sheet，MUST NOT 切到明细 Tab

#### Scenario: 点行不清列表

- **GIVEN** 独立页展示 100 条内若干行
- **WHEN** 点其中一行进交易详情再返回
- **THEN** 列表仍在、行数与滚动位置不变，
      MUST NOT 出现「返回只剩统计页」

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
MUST NOT 在新页重跑 `openSliceRows` / 两条 `LIMIT 100` SQL。
`StatsScreen` SHALL 通过参数接收 `vm: StatsViewModel` 与
`onOpenDrill: () -> Unit`，MUST NOT 再内部创建 VM、
MUST NOT 再以 `state.drillCategoryId != null` 挂载任何页内 sheet。
编辑仍由详情页锁图标触发，四处 MUST NOT 各自再留一套详情页或直接打开编辑器。

**理由**：VM 提升是「列表状态在返回后仍在」的唯一干净实现；
若路由带全参数、新页自建 VM，7 个状态会分裂成两份真相源，
与项目「单一真相」口径冲突。两条 SQL 与投影零改动，统计结果不受影响。

#### Scenario: 两个路由共享同一 VM

- **GIVEN** `composable("stats")` 与 `composable("stats-category-drill")`
- **WHEN** 检查两处调用
- **THEN** 都接收同一个 `statsVm`，独立页 SHALL NOT 再调 `viewModel(`
- **AND** `drillDownRowsForCurrency` / `drillDownRowsForRootCurrency`
      两条 SQL 与 `LIMIT 100` 口径零改动

---
