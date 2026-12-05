# stats-period-picker（第 145 批 · v0.2.121）

## Why

使用者发现：统计页的时间只能靠标题行 `◀ / ▶` 逐月逐年移动，跨年跳转要连点很多次；
而明细页点标题就能一次选到任意年份与月份。两页体验不一致。

核查后确认这不是「缺一个公共组件」——`ui/components/YearMonthPickerDialog.kt`
是第 41 批就落地的公共浮层，明细页月份条 / 记一笔 / 筛选面板三处一直在用。
统计页是**第 125 批把顶部从 4 行压成 1 行时把 picker 摘掉了**：
`PeriodSwitcher` 第 983 行原话「◀ / 时间标题 / ▶ 已上移到标题行，由 StatsScreen
直接调 vm.shift」。于是统计页成了全仓唯一一处 `◀▶` 纯箭头周期条。

因此本批是**把既有公共组件接回统计页**，不是新建抽象层。

## What Changes

### 1 统计页时间标题可点开年月浮层

标题行中间那枚 `Text` 加 `▾` 与 `clickable`，点开 `YearMonthPickerDialog`：

| 当前 mode | 传参 | 点选结果 |
|---|---|---|
| 月度 `MONTH` | `yearMode=false` / `disableEmptyMonths=false` | 选任意月 → 改 `yearMonth` + `year`，mode 不变 |
| 年度 `YEAR` | `yearMode=true` | 年份网格点年直达 → 只改 `year`，mode 不变 |
| 多年 `MULTI_YEAR` | `yearMode=true` | 同上，区间随 `year` 平移 |

`monthCounts = emptyMap()`、`onYearShown = {}`，沿用第 42 批给记一笔 / 筛选面板
定的口径：**不按月显示条数、不灰显空月**。统计页已有卡片数据，条数不是核心；
要显示得新增按月计数 DAO（还涉及币种口径），范围会大一圈。

### 2 `◀ / ▶` 保留

相邻月 / 年一键切换比开弹窗快，picker 专治跨年跳转，两者互补。
`PeriodSwitcher(state, vm)` / `CurrencySwitcher(state, vm)` 函数名保持不动
（`check_stats_merge.py` 锁着这两个锚点）。

### 3 不新建第二套抽象

统计页选的是**统计周期**（三种 mode，决定 `StatsDrillRange.of` 的查询区间），
明细页选的是**筛选区间 granularity**，`monthCounts` 语义也不同。
只共享 `YearMonthPickerDialog` 这个纯 UI 外壳：

- MUST NOT 合并 ViewModel、MUST NOT 抽「周期状态管理器」
- MUST NOT 复用 `StatsViewModel.openYear(year)`（它会把 mode 强制改回 `YEAR`），
  新增一个约 8 行的 `selectPeriod()`：清 `drillRootId` + `reload()`
- `StatsDrillRange` / `range(s)` / 全部图表与卡片算法零改动

## 不改什么

表结构、`AppDatabase.version 13`、备份 `CURRENT` 与 payload、`importBackup`、
统计口径与所有 `SUM` 聚合、三种 mode 的区间算法、`YearMonthPickerDialog` 自身、
明细页 / 记一笔 / 筛选面板三处既有调用、4 Tab、三条铁律、零新增依赖与权限。
零改表 → `v0.2.119 / v0.2.120` 可直接覆盖 `v0.2.121`。

## 被否决方案

- 再抽一层「周期选择器 + 周期状态」公共组件：两页状态语义不同，抽了只会造出
  一个带一堆开关的万能组件，属于新增架构腐化
- 为统计页复制一份 picker 源码：同一事实两份，正是契约卫生要收的东西
- 去掉 `◀▶` 只留 picker：相邻周期切换变慢
- 统计页也显示每月「N 条」：需新增按币种 / 全库计数 DAO，本批不为装饰扩查询
- 把 `openYear()` 直接当确认回调：会静默把 `MULTI_YEAR` 改成 `YEAR`


---

## 第 146 批追加：多年跨度可自定义

使用者：「多年默认近 5 年且不能修改，是不是应该支持自定义查看多少年」。
确认应该做——`ChartData.fillYearlySeries` 的 `years` 本来就是参数，
只是第 23 批起被 6 处写死 5 封住。

**What Changes**：⋮ 菜单「跨度」段仅多年视图显示，预设 3/5/10/15 +
「自定义…」自由输入（2–15、数字键盘、非法不静默变形）；
`StatsUiState.multiYearCount` 收敛成单一真相，`StatsDrillRange.of` 为区间唯一出口，
折线 / 年均除数 / 标题 / 横屏标题 / 洞察卡分母全部同步。
默认仍 5 年，页面内 state，不写偏好、不进备份、不升 `CURRENT`。

**不改**：表结构、备份格式与 `CURRENT`、`LedgerPrefs`、统计聚合 SQL、
`YearMonthPickerDialog`、`◀▶`、`PeriodSwitcher/CurrencySwitcher` 调用、
`openYear()`、4 Tab、三条铁律、零新增依赖与权限。零改表 → v0.2.121 可直接覆盖。

**被否决**：只改折线不改 `StatsDrillRange`（静默错账）；把 TextField 嵌进 ⋮ 菜单；
年数持久化进备份（为一个查看态升 `CURRENT 14`）；自由输入无上限
（>15 年折线只剩线且 X 轴标签失读）。
