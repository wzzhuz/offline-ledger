# Delta for money-precision

## ADDED Requirements

### Requirement: 收支切换的金额展示仍由整数分换算

分类占比卡在支出 / 收入两个维度间切换时，环中心、图例金额、百分比、
指示线标注与合计一致性警告 SHALL 全部由 `Long` 整数分换算，
MUST NOT 引入 `Float` / `Double` 参与金额计算，
MUST NOT 因切换维度改写 `amountCents` 或任何流水字段。
收入侧中心 SHALL 直接取既有 `CostNet.incomeDisplay(...)` 的 `Long` 结果，
收入切片 SHALL 按 `ChartData.netSlices` 钳制 `>= 0`，
支出侧 SHALL 继续走 `CostNet.expenseDisplay(SettlementNet.netExpense(...))`；
两个维度 SHALL 各跑一次 `ChartData.checkTotals(roots, children, total)`，
MUST NOT 把两套合计相加、相减或跨维度取分母。
`SettlementNet` / `CostNet` / `ExtraAmountRules` MUST NOT 改动。

**理由**：三条铁律里「账要算得准」要求全局唯一统计口径；
新增收入维度是**新增一份只读展示**，不是新增一套金额算法，
否则「切一下收入，账本数字变了」是最危险的回归。

#### Scenario: 切换不改写金额

- **GIVEN** 当月支出 169.00、收入 800.00
- **WHEN** 在支出 / 收入维度之间来回切换 3 次
- **THEN** 中心分别为 169.00 与 800.00，逐次一致，流水 `amountCents` 零变化
- **AND** 两套 `checkTotals` 都不报「合计不一致」

#### Scenario: 收入抵扣钳制不出负数

- **GIVEN** 某收入分类 `income(cat) = 500` 分、`deduction(cat) = 800` 分
- **WHEN** 生成收入切片
- **THEN** 该分类不绘制扇区，MUST NOT 出现 −300 分环段
- **AND** 其余分类百分比按中心合计重算
