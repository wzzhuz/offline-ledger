# 设计：分类占比卡右上角收支切换

## 1. 现状核查（已读远端 `c4a4948` 代码）

- `StatsScreen.kt` 第 505–565 行 `CategoryShareCard`：左上角
  「蓝色竖条 + 纯文本大类 / 小类 + 独立半箭头图标」，右上角第 546 行
  `TextButton(onClick = onOpenCategories) { Text("分类管理 ›") }`；
  第 550 行 `DonutChart(totalCents = state.netExpenseCents, centerLabel = "净支出")`。
- `StatsScreen.kt` 第 95 行 `onOpenCategories: () -> Unit = {}`；
  `LedgerApp.kt` 第 271 行 `onOpenCategories = { navController.navigate("categories") }`；
  `SettingsPages.kt` 第 598 行**已有**「分类管理」一级卡（路由 `categories` 仍被使用）。
- `StatsViewModel.kt` 第 265–328 行：`rootRows / childRows` 全部来自
  `expenseByRootForCurrency` / `expenseByCategoryForCurrency` /
  `rootTotalsForCurrency` / `categoryTotalsForCurrency`；
  `settleRoot / settleChild` 与 `costRoot / costChild` 合并成 `rootDeductions`；
  中心 `netTotal` 走 `CostNet.expenseDisplay(SettlementNet.netExpense(...))`；
  收入只有 `totalIncome` 与既有 `incomeDisplay = CostNet.incomeDisplay(...)`，
  **没有收入分类切片**。
- `RecordDao.kt` 第 582–598 行：4 条支出分类 SQL（月 / 区间 × 大类 / 小类），
  条件 `type = 'EXPENSE' AND excludeFromStats = 0 AND currencyCode = :currencyCode`。
  第 604 / 608 行下钻 SQL 用 `r.type IN ('EXPENSE','INCOME')`。
- `DonutChart.kt` 第 259–262 行中心文案 / 金额；第 312 行图例金额色硬编码
  `LedgerColors.ExpenseRed`。
- `scripts/check_stats_merge.py` 第 63 行正面锁 `"分类管理 ›"`、
  第 69 行反面拦 `'"支出 ⇌"'`；第 287 行主 spec 标题清单含
  「分类占比卡提供分类管理短跳转」。
- `category-stats` 主 spec 第 292 / 1223 行两处
  「MUST NOT 新增右上『支出 ⇌』类按钮」；`reporting-ui` 主 spec 第 1354 行
  「分类占比卡提供分类管理短跳转」整条 Requirement。

结论：**不是换控件，是补一套收入分类聚合口径 + 翻转一条历史契约**。

### 口径变更留痕（重要）

活文档 §7.52 第 2484–2487 行写的是「右上粉色『支出 ⇌』按钮使用者没提、
第 68 批刚因加戏返工，这次严格只做列出的三条并断言没回来」。
这是**当时**的显式范围收窄，不是永久禁令；本批由使用者 2026-12-07
主动提出「换成收入和支出切换」，属于新决策。本节是唯一变更依据，
MUST NOT 把它写成「第 70 批做错了」，也 MUST NOT 悄悄绕过静态契约：
正面 / 反面锚点都要在实现轮显式翻转。

## 2. 方案

### 2.1 状态：单维度枚举，不持久化

```kotlin
enum class ShareDimension(val type: String) { EXPENSE("EXPENSE"), INCOME("INCOME") }

// StatsUiState
val shareDimension: ShareDimension = ShareDimension.EXPENSE  // 默认支出
```

`vm.setShareDimension(d)` 只改这一个字段，`sliceLevel` / `mode` / `yearMonth` /
`drillRange` / `currencyCode` / `trendMetric` 全部保留，并顺手关掉已打开的下钻 sheet
（`drillCategoryId = null`）——旧维度下钻留在屏幕上会误导。
冷启动由 `StatsUiState` 默认值回到 EXPENSE；**不写 prefs、不持久化**，
避免「上次看收入，隔天打开以为账本变了」。

### 2.2 收入侧只读聚合（新增 4 条 DAO，既有 6 条零改动）

与支出侧四条一一同构，只把 `type` 换成 `'INCOME'`：

```
incomeByRootForCurrency(ym, cc)        GROUP BY rootCategoryId
incomeByCategoryForCurrency(ym, cc)    GROUP BY categoryId
incomeRootTotalsForCurrency(from,to,cc)
incomeCategoryTotalsForCurrency(from,to,cc)
```

四条都 MUST 带 `excludeFromStats = 0`、`yearMonth` 冗余列（月 / 区间口径与
`range(s)` 一致）、`ORDER BY totalCents DESC`；`rootCategoryId IS NULL` 的归类
沿用既有支出查询的 `CategoryTotalRow` 映射，MUST NOT 另写一套 null 处理。
`StatRules.SQL_STAT_RELEVANT`、既有 6 条收支聚合 SQL、`ChartData.netSlices`
MUST NOT 改动。

### 2.3 两套切片与合计校验

**支出侧（现状，一行不动）**

```
slice_exp(cat) = (grossExpense(cat) − settlement(cat) − deduction(cat)).coerceAtLeast(0)
total_exp      = CostNet.expenseDisplay(SettlementNet.netExpense(totalExpense, settleTotal), ...)
```

**收入侧（本批新增）**

```
slice_inc(cat) = (income(cat) − deduction(cat)).coerceAtLeast(0)
total_inc      = CostNet.incomeDisplay(totalIncome, costTotals.grossCents, costTotals.costCents)
```

`deduction(cat) = Σ min(grossCents, costCents)`
按 `costRootCategoryId / costCategoryId` 分组，直接复用
`StatsViewModel` 里已经算好的 `costRoot` / `costChild`（`costRows` 来自
`costByCategoryForCurrency`）。理由：中奖返款的 INCOME 行同时带
`costCents` 快照与收入分类，净收入就是「毛收入减掉被本金覆盖的那部分」，
分类维度同减一次才与中心自洽。

**SETTLEMENT 抵扣 MUST NOT 进收入侧**：报销 / 退款只冲减支出，
减到收入会得到负净收入；第 148 / 150 批的净额口径不受影响。

两套都走同一 `ChartData.netSlices(...)` 与
`ChartData.checkTotals(roots, children, total)`；VM 产出
`rootSlices/childSlices`（支出）与 `incomeRootSlices/incomeChildSlices`（收入），
UI 按 `shareDimension` 取一份，MUST NOT 在同一张环里混两份数据。

### 2.4 图表与下钻

- `DonutChart` 增参数 `amountColor: Color = LedgerColors.ExpenseRed`，
  收入侧传 `LedgerColors.IncomeGreen`；`centerLabel` 由调用方传
  「净支出」/「净收入」，`totalCents` 传对应合计。
  默认值保证支出侧与既有调用零回归；`applyReverseColors` 反转开关、
  `colorHex` 扇区取色 MUST NOT 改动（传语义色常量即可自动跟随反转）。
- 图例金额 / 环外指示线 / 百分比沿用 `StatsLegend.rows(sectors, totalCents)`，
  收入侧 SHALL 用 `incomeDisplay` 作分母，MUST NOT 误用 `netExpenseCents`。
- **下钻按维度收口**：给 `drillDownRowsForCurrency` 与
  `drillDownRowsForRootCurrency` 各加 `typeFilter: String` 参数，
  SQL 改 `r.type = :typeFilter`（MUST NOT 再 `IN ('EXPENSE','INCOME')`），
  `vm.openSliceRows` / `vm.openCategory` 按 `shareDimension.type` 传值。
  `LIMIT :limit`、`excludeFromStats = 0`、`StatsDrillSheet` 页内展示、
  明细行样式全部零改动。
- 收款方 / 账户折叠只读卡、趋势卡、小结卡、预算进度、周期 / 币种切换，
  MUST 继续读支出侧既有 `state` 字段，一行不动。

### 2.5 右上角 chip 与分类管理出口

- 删 `CategoryShareCard` 的 `onOpenCategories` 参数、`StatsScreen` 同名参数、
  `LedgerApp` 的传参；Navigation 路由 `categories` 与设置页一级卡保留。
- 右上角改为**单枚**可点 chip：停在支出显示「支出 ⇌」，停在收入显示「收入 ⇌」，
  点击切到另一维度。选中态用 `ExpenseRed` / `IncomeGreen` 浅底，
  MUST NOT 改全局配色板；MUST NOT 用两枚并列 Tab、蓝底 `StatsHeader`、
  「分析 / 概览」Tab 或 `DropdownMenu`；MUST NOT 新增第二个「分类管理」入口。
- chip 与左上角「大类 / 小类」是**两个独立维度**，互不重置。

## 3. 考虑过的其他方案

| 方案 | 为什么不选 |
|---|---|
| 只把「分类管理 ›」文案换成「支出 ⇌」，数据仍用支出切片 | 假切换，违反「账要算得准」；中心写净收入却是支出数字 |
| 收入侧复用同一份 `rootSlices`，只改颜色与 centerLabel | 口径错，百分比分母与分类金额都不对 |
| 右上角放两枚 Tab（支出 / 收入） | 第 69/70 批已否决蓝底双 Tab，一羽也是单 chip；占位置 |
| 保留分类管理，旁边再叠一个切换 chip | 右上角两个按钮，点区更挤，与「用处不大」的原诉求相反 |
| 分类管理挪进 ⋮ 菜单 | 又多一层，新增入口层级，不解决使用率低 |
| 收入侧也减 SETTLEMENT 抵扣 | 退款只冲支出；减到收入会出现负净收入，打破第 148 批单一真相 |
| 收入分类用 `totalIncome` 按支出分类比例分摊 | 凭空猜值，MUST NOT 用于账本 |
| 切换态写 prefs 持久化 | 隔天打开停在收入易误读；本批明确不持久化 |

## 4. 静态契约整体翻转（实现轮）

`check_stats_merge.py`：

- 正面锁从 `"分类管理 ›"` 换成 `ShareDimension` / 单枚 chip 文本 /
  两套切片与 `checkTotals` / 设置页仍可进分类管理；
- 反面拦从 `'"支出 ⇌"'` 换成「残留 `分类管理 ›`」「`onOpenCategories` 残留」
  「`centerLabel = "净支出"` 硬编码」「下钻仍 `IN ('EXPENSE','INCOME')`」
  「两枚 Tab / 蓝底 `StatsHeader` / `分析 / 概览`」；
- 第 10 节主 spec 标题清单在**归档轮**同步移除
  「分类占比卡提供分类管理短跳转」，MUST NOT 留下矛盾断言。

新增 `check_share_dimension.py` 挂 `.github/workflows/build.yml` 与 `release.yml`：
正面锁 4 条收入 DAO、`shareDimension` 默认支出、`incomeDisplay` 中心、
`amountColor` 绿色、收入下钻单类型；反面拦「收入切片复用支出查询」
「收入侧减 SETTLEMENT」「`typeFilter` 缺失」「改既有 6 条 SQL」。

`check_version_single_source.py` 保持「其它脚本零 `0.2.x` 字面量」；
`check_archive_state.py` 白名单登记本 change 为第 161 批当期。

## 5. 版本与安装

`app/build.gradle.kts` 与 `scripts/version_contract.py` 同步 `0.2.138`；
`AppDatabase.version` 保持 15、`Migrations.ALL` 保持空数组，零改表。
Release body 沿用「零改表、同签名、可直接覆盖安装」，
**但 MUST 如实提醒**：从 `v0.2.134`（DB 14）跳装会开库失败，
需先装 `v0.2.135`+ 或卸载重装再导入备份。

## 6. 已知遗留（不修）

- 收入分类若全部落在 `rootCategoryId = null`，环上仍按既有支出口径归到
  「未分类」，不做额外推断。
- 收入侧暂不做「按收款方 / 账户」排行切换：那两张卡本就是支出侧只读卡，
  扩维度会连带改预算 / 趋势口径，超出本批范围。
- 真机 chip 宽度、收入绿色金额对比度、深色模式红绿反转，沙盒验不了，
  列入真机清单留白。

---

## 7. 第 161 批实施期勘误（2026-12-07，v0.2.138）

### 7.1 收入侧抵扣的分类树 MUST 是 INCOME 自身分类

§2.3 初版写「复用 `StatsViewModel` 已经算好的 `costRoot` / `costChild`」
是**错的**。核查 `LedgerRepository.recordPrizeReturn` 后确认，返款 INCOME 行
同时带两套分类：

- `categoryId` / `rootCategoryId`：使用者在返款页选的**收入分类**；
- `costCategoryId` / `costRootCategoryId`：原成本支出的分类快照。

`costByCategoryForCurrency` 的 SQL 是
`GROUP BY costCategoryId, costRootCategoryId`，即**成本支出分类树**，
供支出侧把成本净额扣回原分类。把它直接减到收入侧，抵扣会挂到支出分类 id 上，
收入分类的 30 元毛额一分不减，中心 `incomeDisplay` 与切片必然对不上。

**现行口径**：新增 `incomeCostByCategoryForCurrency`，按
`GROUP BY categoryId, rootCategoryId` 聚合带成本 INCOME 行；
抵扣规则收口到纯 JVM `engine/ShareSlicePolicy.incomeDeductions(rows, byRoot)`，
VM 只做 DAO 行 → 纯 JVM 行的映射。`costRoot` / `costChild` 仍只服务支出侧，
MUST NOT 混用。§2.2 的「新增 4 条 DAO」相应订正为 **5 条**（4 条收入分类聚合
+ 1 条按收入分类的带成本聚合），`IncomeCostCategoryRow` / `ShareSlicePolicy`
一并登记。

### 7.2 右上角 chip 用自绘胶囊，不用 M3 `FilterChip`

`category-stats` 主 spec 与 delta 里「MUST NOT 出现 `FilterChip` 式口径标签」
针对的是左上角「大类 / 小类」口径标签；右上角收支 chip 若也用 M3
`FilterChip`，静态契约无法区分二者且会带回边框/大留白。实现改为
`Box + clip + background + clickable` 自绘胶囊（选中态红/绿 14% 浅底），
与第 127 批 `TrendMetricTab` 同一套路。

### 7.3 主 spec 合并时机订正为归档轮

tasks §5 的 5.1 / 5.2 / 5.3 标注为**归档轮**（阶段 5「把 delta 合并回
specs」），与 §4 及 `reporting-ui` delta 的 REMOVED 段口径一致。
实施轮不动主 spec，`check_stats_merge.py` 第 10 节标题清单保留
「分类占比卡提供分类管理短跳转」；归档轮删 Requirement 时同步移除该清单项，
MUST NOT 留下矛盾断言。

### 7.4 两条静态契约的分工

- `check_stats_merge.py`：第 69/70 批历史契约的整体翻转（正反锚点）、
  第 10 节标题清单、DonutChart 指示线等既有零回归。
- `check_share_dimension.py`：本批新增能力（枚举 / 护栏 / 5 条收入 DAO /
  下钻 typeFilter / 语义色 / 双 workflow / 单测）的独立正反断言。

两者都挂 `build.yml` 与 `release.yml`。

### 7.5 已知遗留：两套 checkTotals 的 drift 与支出侧同构

`incomeCheckTotal` 走 `CostNet.incomeDisplay`，用的是**全局**
`min(Σ到账毛额, Σ成本)`；收入切片抵扣按 INCOME 自身分类分组求和
`Σ min(组毛额, 组成本)`，且 `ChartData.netSlices` 会过滤 `<= 0` 的切片。
多笔返款且「中奖额互相反向跨越成本」时，两者可能相差几分，
`checkTotals` 会如实显示「合计不一致」警告卡。

这与支出侧 `netTotal` 与 `costRoot/costChild` 的既有关系**完全同构**（第 150 批口径），
不是本批引入的回归；修它要改 `CostNet.incomeDisplay` 这个全局单一真相，
超出本批范围。真机上若出现该警告，按既有解释处理：逐笔对账以明细与账户余额为准。
