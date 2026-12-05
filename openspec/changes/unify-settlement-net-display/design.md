# 技术设计（第 148 批）

## 1 根因：同一屏两套真相

`StatsViewModel.reload()` 里已经算出 `settleTotal` 与 `netTotal = (totalExpense - settleTotal).coerceAtLeast(0L)`，
但只喂给了 `rootSlices` / `childSlices` / `checkTotals` / `budgetItems` / `topCategories`；
`state.totalExpenseCents` 仍赋 `totalExpense`（毛值）。
`StatsScreen` 的 `balance = totalIncome - totalExpense`、`barDenom`、`averageCents`、
`topCounterparties` / `topAccounts`、`daily` / `monthly` / `yearly` 点位全部读毛值。

明细页更彻底：`DetailViewModel.refreshOverview` 的 `totalExpense` / `totalIncome` /
`dailyTotals` 三条 SQL 里 `type IN ('EXPENSE','INCOME')`，SETTLEMENT 根本不进结果，
`MonthOverview.balanceCents = income - expense` 也没有退款项。

## 2 为什么必须有个 `SettlementNet` 对象

如果直接在 6 个 ViewModel / Screen 位置各写一次减法，就是第 131 批「9 个脚本集体撞红」
同一类腐化。且两个减法**不能共用**：

- 展示用「支出」必须钳制 >= 0（分类切片 / 环形图 / 预算不允许负支出）
- 「结余」必须**不**钳制：`收入 − 毛支出 + 退款`。跨月纯退款月（毛=0、退款=470）
  若写成 `收入 − netExpense(0,470) = 收入 − 0`，+470 现金流会被抹平

所以三个函数分开、`balance` 独立收毛支出与退款，配单测锁住。

## 3 改动点

### 3.1 新增只读 DAO 聚合（不动既有 SQL）

| 方法 | 用途 |
|---|---|
| `dailySettlements(ym, currencyCode: String?)` | 明细页日头按日扣退款（cc=null 全部币种） |
| `dailySettlementsForCurrency(ym, cc)` | 统计页月度日线按日扣退款 |
| `monthlySettlementsForCurrency(fromYm, toYm, cc)` | 统计页年度 / 多年趋势按月扣退款 |

三条都带 `type = 'SETTLEMENT' AND excludeFromStats = 0`，与 `check_stat_rules.py`
的 marker 口径一致；**不进 marker 清单**（它们是新增查询，不是既有被锁查询）。

月合计复用既有 `settlementTotalInRange(ym, ym)` 与 `settlementTotalForCurrency(ym, ym, cc)`，
统计页周期合计复用既有 `settlementTotalForCurrency(from, to, cc)`，零新增。

### 3.2 `MonthOverview`（明细页）

原本 `expenseCents` 是 val 存毛值、`balanceCents` getter 相减。改为存
`grossExpenseCents` + `settlementCents`，两个展示值派生：

```kotlin
val expenseCents: Long get() = SettlementNet.netExpense(grossExpenseCents, settlementCents)
val balanceCents: Long get() = SettlementNet.balance(incomeCents, grossExpenseCents, settlementCents)
```

`DetailScreen` 读 `overview.expenseCents` / `overview.balanceCents` 一行不用改。
日头 `dailyTotals` 的值改为按日 `netExpense`；纯退款日补一行 0，避免日头数字缺失。

### 3.3 `StatsUiState` / `StatsViewModel`（统计页）

- 新增 `grossExpenseCents`（脚注毛支出）与 `balanceCents`（结余单一出口）
- `netTotal = SettlementNet.netExpense(totalExpense, settleTotal)`（替换散落的 coerce）
- `state.totalExpenseCents = netTotal`、`state.netExpenseCents = netTotal`
- `averageCents(netTotal, units)`、`topCounterparties` / `topAccounts` 分母改 `netTotal`
- `daily`：合并 `dailyTotalsForCurrency` 与 `dailySettlementsForCurrency`，
  点位用 `SettlementNet.netPoint`（不钳制），纯退款日补点，`fillDailySeries` 后交给既有图表
- `monthly` / `yearly`：`monthlySettlementsForCurrency` 按 yearMonth / 年归并后同样 `netPoint`
- `checkTotals(roots, children, netTotal)` 不变（netTotal 已钳制，不会误报不一致）
- `budgetItems` 的 `mNetTotal` 与 `ChartData.netSlices` 单分类钳制**一行不动**

### 3.4 `StatsScreen`

- `val balance = state.balanceCents`（不再自己减）
- 脚注改三数「毛支出 X · 已退 Y · 净支出 Z」
- 顶部大数字 / 进度条 / 趋势卡 / 气泡全部因为 state 变成净额而自动对齐，零改动
- 「净结余＝收入 − 支出，可为负」一句保留：支出已是净额，语义仍成立

### 3.5 Q5：`recordSettlement` 继承 `excludeFromStats`

```kotlin
excludeFromStats = original.excludeFromStats
```

既有 3+3 条 SETTLEMENT 聚合 SQL 全部带 `excludeFromStats = 0`：原支出被排除时，
新生成的退款也被过滤掉，不会「毛支出没算、退款却加进结余」。历史数据（退款 `false`、
原支出 `true`）仍会多扣，属既有数据，本批不迁移，登记在案。

## 4 跨月边界（按使用者 Q2：按退款发生期冲减）

退款按其**自身 yearMonth** 冲减当期，MUST NOT 回溯改写原支出所属月份的历史展示。
于是「11 月买票、12 月退」：11 月仍显示 500 / −500，12 月显示
`支出 0 · 已退 470 · 净支出 0 · 结余 +470`。现金流正确，且与账户余额变动一致。

纯退款日在日线 / 月线里 `netPoint` 为负，`ChartData.normalize` 会把支出线画成 0，
净结余线显示 +470；这是刻意行为，不是错账。

## 5 被否决方案

| 方案 | 原因 |
|---|---|
| 直接改既有 6 条收支 SQL，把 SETTLEMENT 用 CASE 减进去 | `check_stat_rules.py` marker 锁着「既有 SQL 一行未动」的书面口径；改了会让余额聚合与统计口径混在一起，风险大 |
| 只修结余，支出仍显示毛值 | 用户明确说「支出和结余」都没扣；同屏 500 / 30 仍是两套真相 |
| 把 `balance` 写成 `收入 − netExpense` | 跨月纯退款月 +470 被钳制抹平 |
| 把退款计入收入 | 违反「SETTLEMENT 天然被 StatRules 排除」，收入虚高 |
| 为历史 `excludeFromStats` 不一致写数据迁移 | 要改表 / 备份格式，超出本批；登记不动 |

## 6 不改清单（守护）

零改表 `version 13` / `Migrations.ALL` / 备份 `CURRENT 13` / 全量 CSV 格式；
`StatRules.SQL_STAT_RELEVANT`、`aggregateAccountDeltas`、`LedgerEngine`、
`rebuildAllBalancesInternal`、`ChartData.netSlices` / `checkTotals` / `sectors`、
`ChartData.fillDailySeries` / `fillYearSeries` / `fillYearlySeries`、
预算 `mNetTotal`、`recordSettlement` 的累计上限与同币种校验、金额恒正、
4 Tab、三条铁律、零新增依赖与权限。

## 7 已知遗留（登记，不修）

- 历史 SETTLEMENT 的 `excludeFromStats` 与原支出不一致时，结余可能多扣。
- 统计页 `TagRankCard` 的 `MULTI_YEAR -> 0 to 999999` 全量区间仍与周期不一致（第 146 批已登记）。
- `reporting-ui` 543 条写「已报销 / 净支出两行」，实现从第 125 批起就是一行；本批顺带改成三数一行，措辞在修订章节留痕。
