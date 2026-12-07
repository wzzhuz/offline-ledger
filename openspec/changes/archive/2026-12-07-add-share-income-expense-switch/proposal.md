# 第 161 批：分类占比卡右上角改「支出 / 收入」切换

> change-id：`add-share-income-expense-switch`
> 状态：阶段 0 已判定「需要建 change」，本文件为四件套之一；**业务代码零改动、未出包**。

## Why

使用者给三张真机对照图：本 App 统计页「大类」卡右上角是「分类管理 ›」，
一羽记账同类卡右上角是单枚「支出 ⇌」/「收入 ⇌」chip。原话：
「统计页的分类图右上角当前我们是分类管理，用处不大，在这边加的入口使用率低，
换成收入和支出切换吧，类似一羽，默认是支出」。

核查远端代码后发现这不是换一个按钮：

1. `StatsScreen.kt` 第 546 行的「分类管理 ›」是第 69 批的短跳转；
   设置页 `SettingsPages.kt` 第 598 行**已有**「分类管理」一级卡，删它不丢功能。
2. 第 70 批把一羽截图里的右上「支出 ⇌」明确登记为「使用者未要求、不加回项」，
   `check_stats_merge.py` 正面锁「分类管理 ›」、反面拦 `'"支出 ⇌"'`；
   `category-stats` 主 spec 两条 Requirement 里写死 MUST NOT 新增右上「支出 ⇌」类按钮。
   本批是**使用者显式提出**，须整体翻转这组契约，不是绕过它。
3. 最关键：`StatsViewModel.rootSlices / childSlices` 全是 `EXPENSE` 聚合，
   `RecordDao` 只有支出侧分类 SQL，收入侧只有 `totalIncome` 一个总数。
   只换标签会得到「切到收入、饼图仍是支出数字」的假切换。

## 使用者拍板（2026-12-07）

| # | 结论 |
|---|---|
| 默认维度 | 支出 |
| 下钻口径 | **按维度收口**：收入侧只查 INCOME、支出侧只查 EXPENSE |
| 分类管理入口 | 统计页直接删，功能由设置页既有卡承担，不挪进 ⋮ 菜单 |
| 切换态 | 换月份 / 币种 / 大类小类保持当前维度；仅冷启动回默认支出，不持久化 |
| 版本 | `v0.2.138`，零改表可直接覆盖安装 |

## 五项对齐结论

### 1 要解决什么

分类占比卡右上角换成单枚「支出 / 收入」切换（类似一羽），默认支出；
切换后饼图、图例、中心文案与金额、下钻全部跟着变；低使用率的分类管理短跳转撤掉。

### 2 改什么 / 不改什么

**改**：`CategoryShareCard` 右上角 chip、删 `StatsScreen.onOpenCategories` 参数与
`LedgerApp` 传参；`StatsUiState` 增 `shareDimension`（默认 EXPENSE）并保留
大类⇄小类；`RecordDao` 增收入按大类 / 小类的月度与区间只读聚合；
`StatsViewModel` 产出两套切片 + 两套合计校验；`DonutChart` 中心文案与图例金额色
按维度传；两条既有主 spec Requirement 与 `check_stats_merge.py` 整体翻转；
版本 `0.2.138`。
**不改**：`StatRules.SQL_STAT_RELEVANT` 与既有 6 条收支聚合 SQL、
`SettlementNet` / `CostNet` / `ChartData.netSlices`、趋势卡 / 小结卡 /
收款方账户卡、三级下钻结构与 `LIMIT 100`、周期 / 币种切换、表结构、
备份与全量 CSV、4 Tab、红绿语义与 `applyReverseColors`、零新增依赖权限、
5 个活跃 change（含 157 / 158 两批未归档）。

### 3 关键约束

金额恒正 Long 分；收入切片 MUST 按
`type='INCOME' AND excludeFromStats=0 AND currencyCode=:cc` 聚合，
中心 MUST 用既有 `CostNet.incomeDisplay(...)`，MUST NOT 把 SETTLEMENT 抵扣减到收入侧；
默认支出，切周期 / 币种 / 大类小类后保持当前维度不重置，冷启动回默认；
分类管理功能 MUST 仍可从设置一级进入，Navigation 路由 `categories` MUST NOT 删；
右上角 SHALL 是单枚 chip，MUST NOT 用两枚 Tab / 蓝底 Tab / `DropdownMenu`；
零改表（DB 15）可直接覆盖安装。

### 4 验收标准（可测）

- 默认进统计显示支出切片与「净支出 ¥X」，点右上角一次切到收入，显示收入切片、
  「净收入 ¥Y」与绿色金额；再点一次切回支出
- 两套 `ChartData.checkTotals` 都无「合计不一致」；收入切片合计 = `incomeDisplay`
- 切回大类 / 小类、换月份 / 年 / 多年 / 币种都不串数据、不重置维度
- 收入侧点扇区 / 图例下钻只列该分类 INCOME 流水；支出侧只列 EXPENSE
- 设置页仍可进分类管理；统计页不再出现「分类管理 ›」
- 静态契约反面拦「残留分类管理短跳转」「收入侧复用支出切片」「下钻仍 `IN ('EXPENSE','INCOME')`」
- 旧加密备份与全量 CSV 往返零回归；push CI 与 release 全绿

### 5 被否决方案

- 只改按钮文案不补收入聚合：饼图数字仍是支出，假切换，违反「账要算得准」
- 复用支出切片按颜色区分：口径错，收入中心与切片合计对不上
- 右上角两枚并列 Tab / 蓝底「分析 / 概览」Tab：第 69/70 批已明确否决，一羽也是单 chip
- 保留分类管理并再叠一个切换：右上角两个按钮，点区更挤，正是使用者嫌它占位置
- 把分类管理挪进 ⋮ 菜单：又多一层，不解决「使用率低」，且新增入口层级
- 收入侧也减 SETTLEMENT 抵扣：退款只冲支出，减到收入会出现负净收入

## 限制与风险

第 70 批活文档 §7.52 把「右上支出 ⇌」写成「使用者未要求」的否决项，
本批由使用者显式提出后翻转，design MUST 留痕说明「口径随使用者决策变更」，
MUST NOT 被读成「第 70 批做错了」。
真机上 chip 在右上角会不会与「大类 / 小类」标题挤、收入侧绿色金额对比度、
深色模式红绿反转，沙盒验不了。
另外 `v0.2.134`（DB 14）直接跳装 `v0.2.138` 会开库失败，
Release body 的「可直接覆盖安装」只对 `v0.2.137` 及之后成立。
