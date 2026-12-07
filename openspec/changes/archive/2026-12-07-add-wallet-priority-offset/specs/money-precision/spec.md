# Delta for money-precision

## ADDED Requirements

### Requirement: 权益抵扣按原价计支出且净资产自洽

权益抵扣生成的所有 `EXPENSE` 金额 SHALL 之和 = **账单原价**，
MUST NOT 按「实付金额」记账，MUST NOT 复用 `ExtraAmountRules` 的
「优惠」字段（其语义是 `amountCents = 实付`、优惠只推导原价）。
`amountCents` SHALL 恒正 Long 分，MUST NOT 用浮点，
MUST NOT 为权益抵扣新增金额正则或第二套金额列。

**理由**：1000 的返还已在车险那笔通过 SETTLEMENT 把统计支出从 5000
冲到 4000；花掉权益是真实开销，若再按实付记，1000 会被减两次，
且权益账户少减的那部分会让净资产与统计结余漂移。

#### Scenario: 三步恒等式

- **GIVEN** 车险支出 5000 → 返立减金 1000 → 一笔 100% 权益抵扣消费 200
- **WHEN** 依次按既有「报销 / 退款」与新入口记账
- **THEN** 统计支出 = 5000 − 1000 + 200 = 4200
- **AND** 账户余额和 = 信用卡 −5000 + 立减金 800 = −4200
- **AND** 统计结余 −4200 等于净资产，误差 0 分

#### Scenario: 与优惠字段不混用

- **GIVEN** 一笔用了权益抵扣的消费
- **WHEN** 查看 `discountCents`
- **THEN** 为 null，MUST NOT 把立减金金额写进「优惠」列

## MODIFIED Requirements

### Requirement: 金额恒正 Long 分（既有）

既有金额口径、`ExtraAmountRules`、`TextIntakeInspector` 的整数分校验
SHALL 零改动。新增 `paymentGroupId` 是关联列不是金额列，
MUST NOT 参与任何金额运算。

**理由**：本批改表只增关联列，金额真相源仍是 `SUM(amountCents)`；
把关联列卷入金额运算会重演第 149 批「结余额外减成本」的口径漂移。

#### Scenario: 整数分零回归

- **GIVEN** 原价 0.18、权益余额 0.05
- **WHEN** 混合抵扣
- **THEN** 权益条 5 分、实付条 13 分，合计 18 分，误差 0
