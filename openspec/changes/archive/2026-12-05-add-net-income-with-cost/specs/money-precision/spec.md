# Delta for money-precision

## ADDED Requirements

### Requirement: 本金回收金额以整数分自包含且净结果可负

`costCents` SHALL 以 `Long` 存储、单位为分，MUST NOT 使用 `Float` / `Double`。
`amountCents` SHALL 保持银行到账原值，MUST NOT 改写为净结果。
纯 JVM `CostNet` SHALL 以带成本 INCOME 行的「成本类收入毛额」与 `costCents` 为输入：

- `costNetIncome = (costIncomeGrossCents − costCents).coerceAtLeast(0L)`
- `costNetExpense = (costCents − costIncomeGrossCents).coerceAtLeast(0L)`

系统 MUST NOT 把亏损显示为负收入，MUST NOT 用 `totalIncome − totalCost` 钳到 0
作为收入展示值（那会连普通收入一起吃掉）。

#### Scenario: 10 元成本、30 元到账

- **GIVEN** `amountCents = 3000`、`costCents = 1000`、`costIncomeGrossCents = 3000`
- **WHEN** 计算净结果
- **THEN** `costNetIncome = 2000`（20.00 元）、`costNetExpense = 0`
- **AND** 账户入账仍按 `3000` 联动

#### Scenario: 零收入

- **GIVEN** `amountCents = 1000`、`costCents = 1000`、`costIncomeGrossCents = 1000`
- **WHEN** 计算净结果
- **THEN** `costNetIncome = 0`、`costNetExpense = 0`
- **AND** 不出现负值或浮点尾差

#### Scenario: 净亏损

- **GIVEN** `amountCents = 500`、`costCents = 1000`、`costIncomeGrossCents = 500`
- **WHEN** 计算净结果
- **THEN** `costNetIncome = 0`、`costNetExpense = 500`（5.00 元）
- **AND** 账户入账仍按 `500` 联动

**理由**：账户余额真相源是 `SUM(amountCents)`，把 5 改写成 −5 会让 A 账
与银行 +5 对不上。净结果只在展示层派生，落库值永远等于银行流水原值。

---

### Requirement: 结余与净资产在本场景下恒等

系统 SHALL 以
`balance = SettlementNet.balance(totalIncome, grossExpense, settlement) − costCents`
作为结余单一出口，MUST NOT 直接改写 `SettlementNet`。
成本支出因 `excludeFromStats = true` 不进 `grossExpense`；
`costCents` 只从带成本的 INCOME 行聚合。
净资产 SHALL 仍为 `SUM(balance WHERE includeInTotal = 1)`，MUST NOT 另立算式。

#### Scenario: 常规场景金额自洽

- **GIVEN** 成本支出 10.00（不计入收支）、到账 30.00、成本 10.00
- **WHEN** 查看统计结余与净资产
- **THEN** 结余为 `+20.00`、净资产为 `+20.00`
- **AND** 二者相等，且与 `B −10 / A +30` 的账户变动一致

#### Scenario: 零收入场景金额自洽

- **GIVEN** 成本支出 10.00、到账 10.00、成本 10.00
- **WHEN** 查看统计结余与净资产
- **THEN** 结余为 `0`、净资产为 `0`
- **AND** 无「支出负数」或凭空多钱

#### Scenario: 净亏损场景金额自洽

- **GIVEN** 成本支出 10.00、到账 5.00、成本 10.00
- **WHEN** 查看统计结余与净资产
- **THEN** 结余为 `−5.00`、净资产为 `−5.00`
- **AND** 统计显示支出 5.00、收入 0，不出现负收入

#### Scenario: 与普通收入共存

- **GIVEN** 另有一笔普通收入 100.00，且存在「成本 10.00 / 到账 5.00」净亏损
- **WHEN** 查看统计
- **THEN** 收入显示 100.00、支出显示 5.00、结余显示 95.00
- **AND** 普通收入 MUST NOT 被 `totalIncome − totalCost` 钳掉

#### Scenario: 与第 148 批退款共存

- **GIVEN** 账本同时存在一笔 SETTLEMENT 退款与一笔本金回收
- **WHEN** 计算结余
- **THEN** 两项抵扣分别生效、互不覆盖
- **AND** `SettlementNet` 原有 5 个单测零回归

**理由**：第 148 批已把退款净额收敛成单一真相，本批用组合而非改写，
避免「同一屏两套真相」在收入侧与支出侧重演。
