# unify-settlement-net-display（第 148 批 · v0.2.124）

## Why

使用者真机反馈：**明细页与统计页的「支出」和「结余」没有扣除退款**。

核查确认这不是漏写一行 SQL，而是阶段 6b 留下的口径分裂：

| 出口 | v0.2.123 行为 |
|---|---|
| 分类占比 / 预算 / 环中心 / 「净支出」脚注 | 已扣（`netExpense = 毛支出 − SETTLEMENT`） |
| 明细页顶部三数、日头 | `totalExpense` / `totalIncome` / `dailyTotals` 三条 SQL 只认 `EXPENSE`/`INCOME`，结余 = 收入 − 毛支出 |
| 统计页顶部「总支出」大数字、结余、进度条、日均、收款方/账户排行分母、趋势卡支出线与净结余线 | 全是毛值 |

车票 500 → 退 470 实测：明细页 `支出 500 / 结余 −500`、统计页大数字 `总支出 500` + 脚注 `净支出 30` + `结余 −500`，而账户实际只少 **30**。同一屏出现两套真相，结余与账户余额变动对不上。

`RecordDao` 注释写死「既有 6 条收支聚合 SQL 一行未动，净支出在 ChartData 展示层做减法」，`category-stats` 479 条只把净额约束在分类占比，`reporting-ui` 543/552 还要求「同时看到毛支出、已报销、净支出」。所以是**设计缺口**，第 147 批开始真用退款才撞出来。

## What Changes

### 1 净额口径收敛成单一真相

新增纯 JVM `engine/SettlementNet.kt`：

- `netExpense(毛, 退款) = (毛 − 退款).coerceAtLeast(0)` —— 展示用「支出」，钳制是分类切片/环形图/预算的既有约束
- `balance(收入, 毛, 退款) = 收入 − 毛 + 退款` —— **MUST NOT** 写成 `收入 − netExpense`，否则跨月纯退款月（支出钳制为 0）会把 +470 抹成 0
- `netPoint(毛, 退款) = 毛 − 退款`（不钳制）—— 趋势点位用，净结余线才能显示跨月净退回

明细页与统计页所有出口统一调用，配 5 个纯 JVM 单测。

### 2 明细页

- `MonthOverview` 改为存 `grossExpenseCents` / `settlementCents`，`expenseCents` / `balanceCents` 派生；列表日头按日扣退款。
- 新增 `dailySettlements(ym, cc?)` / `dailySettlementsForCurrency(ym, cc)` 两条只读聚合；月合计复用既有 `settlementTotalInRange` / `settlementTotalForCurrency`。

### 3 统计页

- `totalExpenseCents` 语义改为**净支出**（顶部大数字、日均、进度条、排行分母全部跟着变对）；新增 `grossExpenseCents` 供脚注、`balanceCents` 单一出口供结余。
- 脚注从两数改三数：「毛支出 X · 已退 Y · 净支出 Z」，不丢 spec 552 要求的毛支出。
- 趋势卡日线 / 月线 / 年线的支出值与净结余线按月扣退款；新增 `monthlySettlementsForCurrency(fromYm, toYm, cc)` 一条只读聚合。

### 4 Q5 一起修：SETTLEMENT 继承 `excludeFromStats`

`recordSettlement` 原本硬编码 `excludeFromStats = false`。一旦结余开始扣退款，若原支出勾了「不计入收支」而退款被计入，就会**凭空多 470**。本批改为继承 `original.excludeFromStats`；既有 SETTLEMENT 聚合 SQL 都带 `excludeFromStats = 0`，继承后自动自洽，历史数据不动（design 登记）。

### 5 不改

零改表 / 零 Migration / 零备份格式 / 零全量 CSV 格式变化；既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、`StatRules.SQL_STAT_RELEVANT`、`aggregateAccountDeltas`、`LedgerEngine`、余额重算、`ChartData.netSlices` 单分类钳制、预算按净支出、4 Tab、三条铁律、零新增依赖与权限。

## 验收（真机）

- 车票 500 → 退 470：明细页 `支出 30 / 结余 −30`、统计页大数字 `30`、结余 `−30`、脚注 `毛支出 500 · 已退 470 · 净支出 30`、银行卡 −500 / 微信 +470 不变。
- 跨月退款：退款发生月结余体现 +470，不出现「支出负数」或凭空多钱。
- 原支出勾「不计入收支」后退款：结余不凭空增加。
- 分类占比、预算、下钻明细、旧备份恢复零回归。
