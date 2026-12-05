# Delta for money-precision

## ADDED Requirements

### Requirement: 净结果由 deduction 单一量派生且结余不再减成本

系统 SHALL 定义纯 JVM 单一真相：

```
deduction(gross, cost) = min(gross, cost)   // 中奖款先冲抵掉的本金
incomeDisplay  = totalIncome − deduction(costIncomeGross, costCents)
expenseDisplay = netExpenseBase − deduction(costIncomeGross, costCents)
balance        = SettlementNet.balance(totalIncome, totalExpense, settleTotal)
```

其中 `netExpenseBase` SHALL 已包含成本支出（本批成本支出是普通支出，
正常进入 `totalExpense`）。系统 MUST NOT 再对结余减一次 `costCents`
—— 那会把同一笔成本扣两遍。系统 MUST NOT 使用
`(totalIncome − costCents).coerceAtLeast(0)` 之类的写法，
那会把账本里其它普通收入一起吃掉。

`SettlementNet`、既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL
与 `StatRules` SHALL 零改动。账户余额真相源 SHALL 仍是 `SUM(amountCents)`。

**理由**：v0.2.125 因成本被排除而在结余里额外减成本；本批成本已进毛支出，
两笔流水都入账，`SettlementNet.balance` 天然就是正确现金流。把抵扣收敛成
`min(到账, 成本)` 后，收入与支出展示值对称、可单测、不会口径漂移。

#### Scenario: 四场景恒等式

- **GIVEN** 无退款、无其它收入
- **WHEN** 依次输入「没中奖」「中奖 30」「中奖 10」「中奖 5」（成本均 10）
- **THEN** 收入 / 支出 / 结余依次为 `0/10/−10`、`20/0/+20`、`0/0/0`、`0/5/−5`
- **AND** 每个场景都满足 `incomeDisplay − expenseDisplay == balance`

#### Scenario: 普通收入不被净亏损吃掉

- **GIVEN** 另有普通收入 100.00，同时存在成本 10.00 / 中奖 5.00
- **WHEN** 计算展示值
- **THEN** 收入 100.00 / 支出 5.00 / 结余 95.00，MUST NOT 算成收入 95.00

#### Scenario: 跨月累计等于到账减成本

- **GIVEN** t1 月只有成本支出 10.00，t2 月才中奖 30.00
- **WHEN** 按「全部」区间统计
- **THEN** 净结果 +20.00，MUST NOT 因为跨月而把 t1 的 10.00 重复计为支出

## REMOVED Requirements

### Requirement: 结余等于第 148 批结余减成本（第 149 批留痕）

移除原因：成本支出已回归普通支出并进入 `totalExpense`，再减成本会重复扣。
`CostNet.balance` 函数一并删除。
