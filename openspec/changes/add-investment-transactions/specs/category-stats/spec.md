# Delta for category-stats

## ADDED Requirements

### Requirement: 含投资损益视图以独立图例项呈现

当统计页切到「含投资损益」时，INVESTMENT 行 `categoryId` / `rootCategoryId` 为 null，分类占比卡 SHALL 将其归为一个显式「投资损益」图例项，复用「无分类流水在分类占比与下钻中 MUST 以 nullable 贯通」的既有做法；MUST NOT 硬塞进某个一级 / 二级分类，MUST NOT 新增三级及以上分类。收入侧与支出侧切片的「净收入」「净支出」分母 SHALL 与统计页整屏同源参数一致，图例金额之和 SHALL 等于环中心。不含态 SHALL 完全不绘制该项。

#### Scenario: 含态图例与中心自洽
- **GIVEN** 当月工资 800.00、到期投资损益 +500.00
- **WHEN** 切到「含投资损益」并切收入维度查看分类占比
- **THEN** 环中心为 1300.00，图例含「工资 800.00」与显式「投资损益 500.00」两项，和为 1300.00
- **AND** 不出现把 500.00 归到「理财收益 > 利息」或任何二级分类

#### Scenario: 不含态零回归
- **GIVEN** 同一份数据
- **WHEN** 切回「不含投资损益」
- **THEN** 环中心 800.00、图例仅工资，既有净收入 / `deduction` 计算零改动

**理由**：INVESTMENT 行天然无分类，nullable 贯通已有规格；显式图例项既满足「方便查看」又不破坏两级分类树与合计一致性校验。

### Requirement: 投资损益不参与净支出与净收入抵扣

`SettlementNet.netExpense`、`CostNet.deduction` / `incomeDisplay` / `expenseDisplay`、按成本的 `deduction(cat)` 与「分类维度按 deduction 抵扣」公式 SHALL 一行不动；`gainCents` MUST NOT 参与任何分类抵扣、MUST NOT 进入 `expenseByCategory` / `expenseByRoot` / 收入侧 4 条 DAO 的 `type IN (...)` 条件。预算 `BudgetScope.ROOT` / `CATEGORY` 的 spent、日均、排行分母 SHALL 只在「含投资损益」展示态按整屏同源参数派生，底层预算聚合 SQL MUST NOT 改动。

#### Scenario: 报销与投资收益同月
- **GIVEN** 当月餐饮支出 100.00、报销 SETTLEMENT 100.00、工资 800.00、投资损益 +500.00
- **WHEN** 分别在「不含」「含」两态查看支出 / 收入维度占比
- **THEN** 不含态支出侧餐饮净支出 0 不绘制、收入侧 800.00；含态收入侧 1300.00
- **AND** SETTLEMENT 抵扣 MUST NOT 减到收入侧，`deduction(cat)` 不因投资损益变化

**理由**：第 148 / 150 批把净额口径收敛成单一真相；若让 gain 混入抵扣公式，等于给分类维度开第二套口径，会复发「一级 / 二级 / 总额合计不一致」的假绿灯。
