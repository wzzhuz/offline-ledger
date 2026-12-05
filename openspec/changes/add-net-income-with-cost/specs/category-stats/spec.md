# Delta for category-stats

## ADDED Requirements

### Requirement: 带成本净结果作为统计单一出口

系统 SHALL 以纯 JVM `CostNet` 为带成本 INCOME 净结果的唯一真相，
并 SHALL 新增只读聚合，在
`type='INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0`
条件下同时返回 `costIncomeGrossCents = SUM(amountCents)` 与 `costCents = SUM(costCents)`，
覆盖按月 / 按日 / 按区间 / 按币种四种粒度。

展示值 SHALL 由 `CostNet` 派生：
收入展示值 = `totalIncome − costIncomeGrossCents + costNetIncome`；
支出展示值 = `SettlementNet.netExpense(grossExpense, settlement) + costNetExpense`；
结余 SHALL 由 `money-precision` 定义的单一出口给出。
分类占比、预算、趋势、日均、进度条与排行分母 MUST 全部随净结果。
`costNetExpense` SHALL 按 `costCategoryId` / `costRootCategoryId` 归入支出分类；
`costNetIncome` SHALL 按 INCOME 自身分类归入收入分类。
系统 MUST NOT 改写 `StatRules.SQL_STAT_RELEVANT` 或既有 6 条收支聚合 SQL，
MUST NOT 在 UI 层手写裸 SQL 各自过滤。

#### Scenario: 10 成本 / 30 到账的统计

- **GIVEN** 本月仅有一笔本金回收（成本 10.00 不计入收支、到账 30.00）
- **WHEN** 生成月报
- **THEN** 收入合计为 20.00、支出合计为 0、结余为 +20.00
- **AND** 收入分类占比、趋势收入线、日均、进度条、收款方排行分母均按 20.00

#### Scenario: 零收入

- **GIVEN** 成本 10.00、到账 10.00
- **WHEN** 生成月报
- **THEN** 收入合计为 0、支出合计为 0、结余为 0
- **AND** 不出现负收入

#### Scenario: 净亏损

- **GIVEN** 成本 10.00、到账 5.00，成本分类为「娱乐」
- **WHEN** 生成月报
- **THEN** 收入合计为 0、支出合计为 5.00、结余为 −5.00
- **AND**「娱乐」分类占比与预算按 5.00 计，MUST NOT 记成负收入

#### Scenario: 与普通收入共存

- **GIVEN** 另有一笔普通收入 100.00，且存在「成本 10.00 / 到账 5.00」净亏损
- **WHEN** 生成月报
- **THEN** 收入合计为 100.00、支出合计为 5.00、结余为 95.00
- **AND** 普通收入 MUST NOT 被「收入 − 成本」整体钳掉

#### Scenario: 跨月累计不丢

- **GIVEN** 成本支出在 t1 月、到账在 t2 月
- **WHEN** 分别查看两个月与累计区间
- **THEN** 净结果在 t2 月体现，两月累计恒等于 `到账 − 成本`
- **AND** 不出现「支出负数」或凭空多钱

**理由**：第 148 批用「新增只读聚合 + 纯 JVM 减法」修好了支出侧净额，
不动既有 SQL 是那次验证过的低风险路径。带成本 INCOME 同时返回毛额与成本，
才能让「中奖 5 元」显示为支出 5，而不是负收入 5 或吃掉普通收入。

---

### Requirement: 净结果按到账月归集

成本回收的净收入 / 零收入 / 净支出 SHALL 按到账流水 `INCOME` 的
`localDate` / `yearMonth` 归集，MUST NOT 按成本支出的月份归集；
跨币种统计 SHALL 按 `currencyCode` 隔离。

#### Scenario: 跨月归集

- **GIVEN** 成本支出 11 月、到账 12 月，且到账小于成本
- **WHEN** 查看 11 月与 12 月统计
- **THEN** 11 月不含该笔净亏损、12 月支出按净支出显示
- **AND** 分月统计与账户变动不完全同步，累计值恒等于 `到账 − 成本`

**理由**：与第 148 批「退款发生月体现」同构。分月统计与账户变动不同步
是「不计入收支」既有语义的延伸，逐笔对账靠明细与账户余额，不靠报表。
