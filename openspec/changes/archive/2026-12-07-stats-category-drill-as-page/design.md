# Design：VM 提升 + NavHost 独立页，不跳明细 Tab

## 1. 现状（已读远端 `3341cd3` 代码）

```
StatsScreen.kt:99    val vm: StatsViewModel = viewModel(factory = ...)
StatsScreen.kt:319   if (state.drillCategoryId != null) {
                         StatsDrillSheet(state, vm, onOpenRecord)
                     }
DrillDownDialog.kt   ModalBottomSheet(...) { Row(标题/关闭) + LazyColumn(DrillRecordRow) }
                     DrillRecordRow onClick = { onDismiss(); onOpenRecord(id) }
StatsViewModel.kt    closeDrill() 清空 drillRootId / drillCategoryId /
                     drillChildren / drillRows
LedgerApp.kt:93      MAIN_ROUTES = setOf("detail","assets","stats","settings")
LedgerApp.kt:166/177 if (currentRoute in MAIN_ROUTES) → topBar 薄层 / NavigationBar+FAB
LedgerApp.kt:426     if (detailRecordId != null) RecordDetailHost(...)   // 盖在 Scaffold 外
```

`RecordDetailHost` 的 `BackHandler` 在 Scaffold **之后**注册，
Compose BackHandler 是 LIFO → 详情页优先消费一次返回；
host 消失后独立页的 `BackHandler` 接管。这是「关详情 → 回列表」的关键，
**不需要改第 166 批任何代码**。

## 2. 为什么选 A（VM 提升）而不是 B（路由带参数）

| | B 路由带全参数 | **A VM 提升到 Activity** |
|---|---|---|
| 7 个状态 | 塞进路由串 | 留在 `StatsUiState`，两条 SQL 零改动 |
| 新页取数 | 自建 VM 重查一次 | 共享同一实例，`drillRows` 原样在 |
| 点击→返回 | 要重新拼参数 | 天然保留，含 `LazyColumn` 滚动位置 |
| 真相源 | 分裂两份 | 单一（第 5 批 `DetailViewModel` 同构） |

实现：

```kotlin
// LedgerApp.kt（与 detailVm 并列）
val statsVm: StatsViewModel = viewModel(
    factory = ledgerFactory(context) { ep ->
        StatsViewModel(ep.recordDao(), ep.categoryDao(), ep.budgetDao(), ep.accountDao())
    }
)

composable("stats") {
    StatsScreen(
        refreshTick = refreshTick,
        vm = statsVm,
        onOpenRecord = { rid -> openRecordDetail(rid) },
        onOpenDrill = { navController.navigate("stats-category-drill") }
    )
}
composable("stats-category-drill") {
    StatsDrillScreen(
        vm = statsVm,
        onBack = { statsVm.closeDrill(); goBack() },
        onOpenRecord = { rid -> openRecordDetail(rid) }
    )
}
```

`viewModel()` 按 VM 类型取实例，`StatsViewModel` 与 `DetailViewModel`
类型不同，MUST NOT 冲突；CI 真编译验证。

## 3. 新页 `ui/stats/StatsDrillScreen.kt`

```kotlin
@Composable
fun StatsDrillScreen(vm: StatsViewModel, onBack: () -> Unit,
                     onOpenRecord: (Long) -> Unit = {}) {
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()
    // 独立页不在 NavHost 返回栈之外：系统返回 MUST 同时清 drill 状态。
    BackHandler { vm.closeDrill(); onBack() }
    Scaffold(
        topBar = {
            Row(... statusBarsPadding ...) {
                IconButton(onClick = { vm.closeDrill(); onBack() }) {
                    Icon(Icons.Filled.ArrowBack, "返回")
                }
                Text(state.drillCategoryName + " · 流水", titleLarge)
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            Text("最多显示 100 条，按日期倒序", bodySmall)
            LazyColumn(state = listState) {
                items(state.drillRows, key = { it.id }) { r ->
                    DrillRecordRow(r) { id -> onOpenRecord(id) }   // MUST NOT closeDrill()
                }
            }
            if (state.drillRows.isEmpty()) Text("该范围内没有符合条件的流水")
        }
    }
}
```

- `DrillRecordRow` 从 `DrillDownDialog.kt` **整块搬过来**，行高 ≥60dp、
  30dp 箭头圆、主标题回退链、`accountLabel`、`signedAmount`、
  划线原价与「优惠 / 手续费」标签、`MonthRange.dateLabel` 全部零改动
- 标题栏手写 `Row + IconButton`，MUST NOT 引入
  `CenterAlignedTopAppBar` 等新实验性组件
- `rememberLazyListState()` 让从详情返回时列表滚动位置可保留（Activity 作用域 VM
  + 同一 `LazyColumn` state，Composition 不销毁则不丢）
- **删除 `DrillDownDialog.kt`**：文件名与「独立页」语义不符，
  不保留空壳；所有脚本读取路径按 §5 改到新文件

## 4. 点行与返回栈（翻转第 125/166 批口径）

| 动作 | 旧 | **新** |
|---|---|---|
| 点扇区 | `vm.openSliceRows(...)` → 显示 sheet | `vm.openSliceRows(...)` + `navigate("stats-category-drill")` |
| 点行 | `onDismiss()` → `closeDrill()` → 开详情 | **直接 `onOpenRecord(id)`，drillRows 原样保留** |
| 详情返回 | 回统计页 | **回分类流水独立页** |
| 列表返回 | sheet 一次关闭回统计页 | `closeDrill()` + `popBackStack()` 回统计页 |

`StatsScreen` 里 `openAt(i)` 改为 `vm.openSliceRows(...); onOpenDrill()`；
删掉 `if (state.drillCategoryId != null) { StatsDrillSheet(...) }` 整块与
点扇区说明文案「页内展示，不跳明细页」→「点扇区或图例看该分类流水」。

**MUST NOT 翻的三条**：不跳明细 Tab、不注入 `DetailViewModel`、不加「去明细」按钮。
`StatsViewModel.closeDrill()` 本身保留不删（列表返回与切周期时仍要清），
只是**不再在点行时调用**。

## 5. 静态契约整体翻转（12 处，逐个列清）

| # | 文件 | 改法 |
|---|---|---|
| 1 | `scripts/check_stats_merge.py` §5 | 正面锚点由 `ModalBottomSheet` / `StatsDrillSheet` / `state.drillCategoryId != null` + `StatsDrillSheet(state` 翻成 `StatsDrillScreen(` / `composable("stats-category-drill")` / `vm = statsVm` / `onOpenDrill`；反面拦统计下钻残留 `ModalBottomSheet`、点行 `closeDrill()`、`StatsDrillSheet(` |
| 2 | `scripts/check_stats_merge.py` §9b | `_req_body` 两条 Requirement 字样放宽为「第 125 / 166 / 167 批」任一 |
| 3 | `scripts/check_modal_sheet_dismiss.py` | `total_calls >= 2` → `>= 1`、`call_files >= 2` → `>= 1`，措辞改「账户选择器 1 个调用点」；反面加「统计下钻文件残留 `ModalBottomSheet`」；通用 Requirement `TITLE` 与 `ru` 口径保留 |
| 4 | `scripts/check_record_detail_entry.py` | `sheet` 读取路径 `DrillDownDialog.kt` → `StatsDrillScreen.kt`，四处入口断言里 `DrillDownDialog` 标签改名 |
| 5 | `scripts/check_record_layout.py` | 账户选择器锚点零改动（只读 `AccountSelectSheet.kt`） |
| 6 | `scripts/check_share_dimension.py` | 零改动（第 161 批 VM 状态未动） |
| 7 | `scripts/check_archive_state.py` | 2i 断言**归档轮**改为「第 165 批历史留痕在归档目录、现行以第 167 批为准」；本批只加 2k「第 167 批四件套已在活跃目录」轻量检查 |
| 8 | `scripts/check_stats_drill_page.py` | **新增**，挂双 workflow，正反锚点见下 |
| 9 | `openspec/specs/category-stats/spec.md` | 归档轮：REMOVED 旧「分类流水页内底部 sheet…」+ ADDED 新「分类流水独立页按明细行渲染」+ 2 条 MODIFIED 整块替换 |
| 10 | `openspec/specs/reporting-ui/spec.md` | 归档轮：第 165 批「全仓模态底部弹层 MUST 跳过半屏态」MODIFIED 收窄适用范围，两个统计页 Scenario 改历史留痕 |
| 11 | `openspec/specs/build-and-ci/spec.md` | 归档轮：ADDED 新契约章节 |
| 12 | `.github/workflows/build.yml` / `release.yml` | 挂 `check_stats_drill_page.py`（10 空格缩进） |

**新增脚本正面**：`LedgerApp.kt` 含 `val statsVm: StatsViewModel = viewModel(` /
`composable("stats-category-drill")` / `vm = statsVm` / `onOpenDrill = {` /
`MAIN_ROUTES` 不含该路由；`StatsDrillScreen.kt` 含 `BackHandler` /
`vm.closeDrill()` / `onOpenRecord(id)` / `rememberLazyListState` /
`DrillRecordRow` / `statusBarsPadding`；`StatsScreen.kt` 含 `vm: StatsViewModel` /
`onOpenDrill` / `vm.openSliceRows`；`AppDatabase.version` 仍 16；版本 `0.2.143`
由 `version_contract.py` 单一真相校验，新脚本 MUST NOT 写当前版本号字面量。

**反面（主动拦）**：统计下钻残留 `ModalBottomSheet` / `StatsDrillSheet(` /
`rememberModalBottomSheetState`；点行回调里出现 `closeDrill()`；
`StatsScreen.kt` 残留 `viewModel(` 或 `state.drillCategoryId != null` 挂载 sheet；
出现 `navigate("detail")` 作为分类流水的落点；`DetailViewModel.filterBy` 注入；
`DrillDownDialog.kt` 文件仍存在。沿用第 150/152/154/158/161/163/164/165/166 批
正反锚点口径。

## 6. 版本与安装口径

- `defaultVersionName` / `scripts/version_contract.py` → `0.2.143`
- **零改表**：DB 仍 16、`Migrations.ALL` 空
- 从 `v0.2.142` 可直接覆盖安装；从 `v0.2.134`（DB 14）跳装仍开库失败，
  `release.yml` else 分支既有提醒自动生效，本批不改模板
- Release body MUST NOT 写成「改表 / 卸载重装」；包仍 debug 密钥签名，勿对外分发

## 7. 不做的（如实登记）

- 不改第 166 批 `RecordDetailHost` / `RecordDetailPage.kt` 一行
- 不改两条 `LIMIT 100` SQL、不改 `DrillRow` 投影、不改第 161 批收支维度
- 不动 `MAIN_ROUTES` 其余四项、不动 4 Tab 骨架与 `goBack()`
- 不动 3 个既有活跃 change、不改备份 DTO / 全量 CSV、不改表
- 不引入任何新依赖 / 权限 / drawable / INTERNET / 实验性 TopAppBar
- 不做「返回后重查」（VM 提升后数据原样在，重查反而多一次 SQL）

## 8. 真机验收（留白）

见 `docs/真机验收待确认清单.md` 第 167 批，8 项全部 `[ ]`：
点扇区进独立页且无底栏 / FAB、点行进交易详情、
返回回分类列表且行数与滚动位置在、再返回回统计页且四项状态不变、
收入维度只列 INCOME、第 166 批另 8 项随本批一并复验、
覆盖安装冷启动、旧备份 / CSV 往返。
CI 全绿不替代真机返回栈与手势观感。


## 9. 实施期勘误（2026-12-07）

### 9.1 `check_stats_merge.py` 反面断言被自己的 KDoc 判失败

`StatsDrillScreen.kt` 的 KDoc 写了「取代第 69 批起的页内 `ModalBottomSheet`」，
而 §5 反面断言用全文 `in sheet` 判断，第一次全量检查即报
`分类流水独立页残留弹层: ModalBottomSheet`。
这是第 155 批同型问题（注释里的「MUST NOT」把自己判成残留）。
**改法**：反面断言先拼 `sheet_code`（剥掉以 `//` / `*` / `/*` 开头的行）再判断，
约束强度不降。正面锚点仍读全文，不受影响。
以后凡新增「反面拦 XXX 字样」的断言，MUST 先剥注释。

### 9.2 `StatsScreen` 的 `onOpenRecord` 参数一并删掉

点行落点已移到独立页，统计页不再需要该回调。若保留一个**未使用参数**，
会与「定义清晰」口径冲突，且 `check_record_detail_entry.py` 的
「四处入口」列表得继续把统计页算进去。
本批把该参数与 `composable("stats")` 的传参一起删掉，
`check_record_detail_entry.py` 的入口列表相应改为
`StatsDrillScreen` / 账户详情页 / 虚拟账本页 / 明细 Tab；
点行回调实际落在 `StatsDrillScreen` 的 `onOpenRecord: (Long) -> Unit`。

### 9.3 `DrillRecordRow` 用「整块搬移」而非复制改写

实施时直接从 `DrillDownDialog.kt` 抽取该函数原文拼进
`StatsDrillScreen.kt`，只改了 KDoc 注释，函数体 0 行改动。
这样 30dp 箭头圆 / 主标题回退链 / `accountLabel` / `signedAmount` /
划线原价 / 优惠与手续费标签 / `MonthRange.dateLabel` / ≥60dp 行高
全部零回归，`check_stats_merge.py` §5 的样式正面锚点逐项仍成立。

### 9.4 第 165 批通用契约收窄，但主 spec 本轮不动

`check_modal_sheet_dismiss.py` 的 `>= 2` 调用点断言放宽为 `>= 1`、
加「统计下钻残留模态弹层」反面；`reporting-ui` 第 165 批归档章节的
两个统计页 Scenario 在 delta 里登记为**历史留痕**。
按流程主 spec 只在归档轮合入，所以本轮主 spec 仍是第 165 批原文，
`check_archive_state.py` 2i 断言继续成立，不必为发版临时改它。
归档轮 MUST 把 `category-stats` 旧 Requirement 整块删除、
`reporting-ui` 通用 Requirement MODIFIED 收窄，并同步调整 2i。

### 9.5 一个真编译才能确认的点

`StatsViewModel` 与 `DetailViewModel` 都在 `LedgerApp` 用
`viewModel(factory = ledgerFactory(context) { ... })` 创建。
`viewModel()` 按 VM 类型取实例，两者类型不同，理论上不冲突；
但静态脚本只能锁字面锚点，**必须由 push CI 的 Debug / Release 真编译确认**。


### 9.6 CI 真编译抓出 `CategoryShareCard` 漏传 `onOpenDrill`

首轮 push CI `48005752841` 挂在 `compileDebugKotlin`：
`StatsScreen.kt:500 Unresolved reference 'onOpenDrill'`。
根因是点扇区的 `openAt(i)` 定义在 `CategoryShareCard` 这个独立 composable 里，
而本批只给 `StatsScreen` 函数签名加了 `onOpenDrill`，
`CategoryShareCard(state, vm)` 没接这个参数，作用域里取不到。
本地全量 `check_*.py` 是文本锚点检查，读不出 Kotlin 作用域，因此零失败。

**修法**：`CategoryShareCard` 增 `onOpenDrill: () -> Unit = {}` 参数，
`StatsScreen` 调用处改 `CategoryShareCard(state = state, vm = vm, onOpenDrill = onOpenDrill)`。
`fbfb511` 推送后 CI `48006351334` 静态 / 单测 / Debug APK / Release lintVital
四步全绿，**Kotlin 真编译通过**，也顺带验证了 §9.5 那一条
（两个不同类型 VM 在 `LedgerApp` 共存无冲突）。

**教训**：给顶层 Screen 加回调时 MUST 全仓扫「谁真正调用了它」，
尤其是拆出去的 private composable；静态契约只能锁字面量，
真编译这一步不可省。


## 10. 真机回归修正：`drillRows` 快照不刷新（v0.2.144）

使用者装 `v0.2.143` 后反馈：从统计页分类进独立流水页 → 点某条进交易详情 →
编辑后返回，列表**还是旧信息**；要退回统计卡片重新点扇区才更新；
独立页也没有下拉刷新能力。

### 10.1 根因

`drillRows` 是 `openSliceRows()` 里 `recordDao.drillDownRows*()` 一次性查出后
写进 `StatsUiState` 的**快照**。`RecordEditorDialog.onSaved` 与
`RecordDetailHost.onChanged` 都会 `refreshTick += 1`，但
`StatsScreen` 的 `LaunchedEffect(refreshTick) { vm.reload() }` 只重算
6 条聚合 SQL / 两套切片 / 洞察卡，**完全不碰 `drillRows`**。
且 Navigation Compose 切到 `stats-category-drill` 时会 dispose
`stats` destination 的 composition，那个 `LaunchedEffect` 在独立页期间
根本不存活。于是编辑后列表永远停在旧快照；退回统计卡片再点扇区才会
重新 `openSliceRows` 查一次 —— 与真机观察完全一致。

### 10.2 为什么把重查并进 `reload()` 而不是另起方法并发调

`reload()` 第 276 行 `val s = _state.value.copy(...)` 捕获旧 state，
第 566 行 `_state.value = s.copy(...)` 写回（`s` 里带着**旧 `drillRows`**）。
若 `reloadDrillRows()` 另起 `viewModelScope.launch`，两者并发时
`reload()` 的写回会把刚查到的新 `drillRows` 覆盖回旧值 —— 真竞态，
而且偶发，最难查。

**修法**：`reloadDrillRows()` 声明为 `private suspend fun`，
在 566 行 `s.copy(...)` **之后、同一个 `viewModelScope.launch` 内**串行调用，
写回用 `_state.value.copy(drillRows = rows)` 读最新值。
写回前再校验 `_state.value.drillCategoryId == cid`：
查询期间若用户已返回统计页并 `closeDrill()`，MUST NOT 把列表复活。

### 10.3 `drillIsRoot` 是必须新增的一列状态

`openSliceRows(categoryId, isRoot, displayName)` 里 `isRoot` 决定走
按大类 / 按小类哪条 SQL，但原 `StatsUiState` 只存了 `drillCategoryId`，
没存 `isRoot`。重查时若一律走小类 SQL，大类下钻会查错数据。
故新增 `drillIsRoot: Boolean = false`，`openSliceRows` 写入 `isRoot`，
`openCategory` / `closeDrill` / `backToChildren` / `setShareDimension`
复位。**零改表**：这是内存 `StateFlow` 字段，不进 Room / 备份 DTO / CSV。

### 10.4 独立页两条刷新路径共用 `vm.reload()`

- `refreshTick: Int` 参数 + `LaunchedEffect(refreshTick) { if (refreshTick > 0) vm.reload() }`
  —— 覆盖编辑、退款、中奖返款、返红包、删除、导入恢复（都 bump refreshTick）
- 官方 `PullToRefreshBox` 下拉手势，`onRefresh = { vm.reload() }`

`isRefreshing` **直接绑 `state.loading`**（`reload()` 起止各写一次），
不另起 `mutableStateOf`：编辑后自动刷新也会显示指示器，
用户能看见「正在更新」，且全仓只有一份刷新状态真相。
沿用明细页第 41 批「官方 PullToRefreshBox、手势只在列表到顶接管、
MUST NOT 加无障碍刷新按钮」口径，零新增依赖。

### 10.5 契约落点

**扩展既有 `check_stats_drill_page.py`**，不新建脚本、不动双 workflow：
第 167 批这个脚本已经覆盖「独立页 / VM 提升 / 点行不清列表」，
刷新属于同一功能的真机回归，再建一个脚本会把同一真相拆到两处。
新增正面：`refreshTick: Int = 0` / `LaunchedEffect(refreshTick)` /
`PullToRefreshBox(` / `isRefreshing = state.loading` /
`onRefresh = { vm.reload() }` / `refreshTick = refreshTick` /
`reloadDrillRows()` 在 `s.copy(` 之后 / `drillIsRoot` 四处写入；
反面：独立页 MUST NOT 另写本地 `isRefreshing` 可变状态。

版本 `0.2.144`，零改表（DB 16），从 `v0.2.143` 可直接覆盖安装。
`RecordDetailHost` / `RecordDetailPage.kt` / `RecordEditorDialog` /
两条 `LIMIT 100` SQL / `DrillRow` 投影 / 6 条聚合 SQL 全部零改动。

### 10.6 已知边界（如实登记）

编辑把某条流水改成**不属于当前分类 / 周期 / 币种**后，重查会让该行
从列表消失。这是 SQL 唯一口径的正确结果，不做「保留旧行」的兜底 ——
否则列表会与统计卡片口径分裂。


## 11. 真机回归修正：未分类扇区点开是空列表（v0.2.145）

### 11.1 根因：同一个「未分类」有四套表示

使用者真机（`v0.2.144`）发现统计页「未分类」扇区点进去看不到流水，
但库里确有一条 `categoryId IS NULL` 的支出。链路：

1. `RecordEntity.categoryId: Long? = null`（存储真相）
2. `CategoryTotalRow.categoryId: Long` 非空投影 → Room `Cursor.getLong()`
   把 `GROUP BY categoryId` 的 NULL 组隐式兜成 **0**
3. `ChartSlice.id: Long?` 实际收到 `0L`；`nameOf(0)` 查不到分类才回退「未分类」；
   `DonutChart` 的 `if (cid != null)` 因此**从来没被触发过**
4. `StatsScreen.openAt()` 的 `val id = sl.id ?: return` 不拦 0，
   但下钻 SQL 写死 `WHERE r.categoryId = :categoryId` → 查 `= 0` → 0 行

`StatsViewModel:351` 还有一处**主动写的** `groupBy { key(it) ?: 0L }`，
`ShareSlicePolicy.incomeDeductions` 也有 `key ?: 0L`。
即 0 不是孤例，而是一类正在扩散的哨兵写法。

### 11.2 为什么否决「引入 UncategorizedPolicy.ID = 0L」快速修

把框架隐式行为升格成正式常量，等于**把技术债写进契约**：
以后任何新写的按 `categoryId` 查的 SQL、任何新消费 `CategoryTotalRow` 的地方
都得记得特判 0；静态脚本能锁住已知的 2 条，锁不住未来的消费方。
这正是第 128/164 批「漏列」、第 165 批「A 处修了 B 处漏了」的复发路径。
按「避免架构腐化」口径，改为**边界归一化 + 显式三态**。

### 11.3 落地

- `core/CategoryRef.kt`（纯 JVM）：`fromRowId(0) = null`，
  是该隐式行为的**唯一消解点**，方向是消除哨兵、不是固化哨兵
- `StatsViewModel` 两个扩展 `toCategorySums()` / `toCategorySumMap()`
  把全部收支 / 退款 / 成本聚合行在 DAO → VM 边界统一转成 `Long?` 键；
  8 处 `.map { r -> r.categoryId to ... }` 与 2 处 `.associate { ... }` 全部改走它们
- `ChartSlice.id` 真正变成 `null`；`ChartData.netSlices` 的
  `settlements` 改 `Map<Long?, Long>`，`settlements[s.id]` 直接按 null 键查；
  `ShareSlicePolicy.incomeDeductions` 同样返回 `Map<Long?, Long>`，
  去掉 `key ?: 0L`。**统计数字逐项不变**：修前 0/0 也能命中抵扣，
  修后 null/null 同样命中，不存在合计漂移
- `ui/stats/DrillTarget.kt`：密封三态 `None` / `Category(id)` / `Uncategorized`。
  `StatsUiState` 删掉 `drillCategoryId: Long?`，杜绝一字段两义
- `openSliceRows(categoryId: Long?)` 接受 null；`reloadDrillRows()`
  用穷尽 `when` 把 `Uncategorized` 映射为 SQL 参数 `null`
- 两条下钻 SQL 加 `(:cid IS NULL AND r.categoryId IS NULL) OR r.categoryId = :cid`
  （大类侧同理），`LIMIT 100` / `typeFilter` / `excludeFromStats = 0` / 币种全保留
- `StatsScreen.openAt()` 删掉 `val id = sl.id ?: return`；
  `StatsDrillScreen` 的 `?: "转账"` → `?: "未分类"`；
  `DonutChart` 的 null 分支自然被接通，无需改动
- **不改**：6 条收支聚合 SQL、`StatRules`、`SettlementNet`、`CostNet`、
  `check_stat_rules.py` 的 marker 清单、第 161 批收支维度、
  第 167 批返回栈与刷新机制、表结构（DB 16）、备份 / CSV

### 11.4 一个刻意保留的边界

`CategoryTotalRow.categoryId` 仍是 `Long`，0 仍来自 Room 隐式兜底。
本批没有把它改成 `Long?`（十几个 DAO 方法共用，代价过大），
而是用「唯一归一化函数 + 静态契约禁止哨兵扩散 + 单测」把它钉在边界内。
**不假装它是显式 SQL 契约**。若要彻底贯通，留作后续独立批次。

### 11.5 单测

`CategoryRefTest`（0 → null、真实 id 透传）、`DrillTargetTest`（三态互斥与 isOpen）、
`UncategorizedSliceTest`（null id 切片命中 null 键抵扣、无抵扣保毛额、null 键保留）；
`ShareSlicePolicyTest` 的「null category keys」用例由 `mapOf(0L to ...)` 翻成
`mapOf<Long?, Long>(null to ...)`。


### 11.6 一轮通过，但有一个值得记下的判断

本批改了 `ChartData.netSlices` 的签名（`Map<Long, Long>` → `Map<Long?, Long>`）、
`ShareSlicePolicy.incomeDeductions` 的返回类型、8 处聚合行映射、
以及 `StatsUiState` 的一个字段，是第 167 批里类型面最广的一次改动。
首轮 push CI `48042516811` **没有**出现 `v0.2.143` 那种
`Unresolved reference` / `Unresolved reference: CategoryShareCard` 类错误。

原因不是运气：改签名时先把全仓 `netSlices(` 调用点（5 处 app + 3 处 test）
与 `CategoryTotalRow` 消费点全部列清，再一次性把所有抵扣表 /
切片键统一成 `Long?`，没有留下「一半 nullable、一半非 null」的中间态。
**类型变更要整条链一起翻，不能逐个文件迁就编译器。**

`v0.2.144` 的「验证了，有刷新，未发现问题」按组级确认回填（非逐条点验）；
本批真机 3 项仍留白，第 167 批尚未归档。

---

## 归档合并（2026-12-08）

> 使用者 `v0.2.145` 真机「验证了，没发现问题」+「可以归档」后执行。
> 本目录自 `openspec/changes/stats-category-drill-as-page/` 移入，
> 成为 2026-12-07 第 **7** 个归档 change；`v0.2.143` / `v0.2.144` / `v0.2.145`
> 三次发版留痕、边界归一化与类型链整翻勘误（design §11 / §11.6）全部保留。

- **7 条 ADDED** 合入 `category-stats`(2) / `reporting-ui`(3) / `build-and-ci`(2)
  的 `## 第 167 批归档合并` 新章节
- **3 条 MODIFIED 原位整块替换**：`category-stats`「三级下钻路径」
  「下钻明细复用组合筛选且不全量加载」、`reporting-ui`
  「全仓模态底部弹层 MUST 跳过半屏态」（第 167 批收窄适用范围）
- **1 条 REMOVED 不进主 spec**：`category-stats`
  「分类流水页内底部 sheet 按明细行渲染」整块删除
- **第 165 批契约收窄**：`reporting-ui` 第 165 批章节追加收窄附注，
  两个描述 `v0.2.141` 当时行为的 Scenario 列为历史留痕；
  `check_modal_sheet_dismiss.py` 的 `>= 2` 已在 `v0.2.143` 放宽为 `>= 1`，
  遍历式断言结构保留，当前唯一模态调用点为 `AccountSelectSheet.kt`
- `check_archive_state.py`：白名单移除本 change、`ARCHIVED_20261207` 增至 7 项、
  2i 断言由「页内 sheet 补充锚点」翻成「REMOVED 标题不残留 + 收窄附注」、
  2k 由「四件套存在」翻成「主 spec MUST 已合入第 167 批」10 条锚点
- 真机清单按**组级确认**回填（同 140/150/151/157-158-161/163-164/165/166 批口径，
  非逐条点验）；第 166 批另 8 项、第 167 批原 8 项仍留白，未包装成逐条点验
- 归档后活跃 change 仅 3 个：`stats-period-picker` / `refund-settlement-detail` /
  `unify-settlement-net-display`
- 本轮**不出包、不升版本、不改业务代码**，坚果云最新仍是 `v0.2.145`
