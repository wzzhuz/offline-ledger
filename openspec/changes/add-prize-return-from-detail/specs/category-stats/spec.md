# Delta for category-stats

## ADDED Requirements

### Requirement: 分类维度按 deduction 抵扣，成本支出不重复计

成本支出 SHALL 正常进入既有 `expenseByCategory` / `expenseByRoot` 聚合。
为避免它被计两次，系统 SHALL 按成本分类对返款流水做分组抵扣：

```
slice(cat) = (grossExpense(cat) − settlement(cat) − deduction(cat)).coerceAtLeast(0)
deduction(cat) = Σ min(grossCents, costCents)  按 costCategoryId 分组
```

> **公式勘误（实施时修正）**：初版 delta 曾多写一项 `+ netExpense(cat)`，
> 会把中奖 5 / 成本 10 算成支出 10（正确是 5）。成本支出已在
> `grossExpense(cat)` 里，减得不够留下的余数即净亏损，MUST NOT 重复加项。

`grossCents` / `costCents` SHALL 来自既有 `CostCategoryRow` 只读聚合。
因为 `costCents` 是成本支出的金额快照、`costCategoryId` 是它的分类，
`deduction(cat)` 恰好等于「该分类下被返款覆盖掉的那部分成本支出」，
系统 MUST NOT 额外 JOIN 反查成本 `EXPENSE` 行，MUST NOT 把成本再单独加项。

预算 `BudgetScope.ROOT` / `CATEGORY` 的 spent、日均、排行分母、
日线 / 月线 / 年线的收入线与支出线 SHALL 全部按同一公式替换，
MUST NOT 残留任何一处旧口径。

**理由**：第 149 批成本被排除，分类聚合天然不含它；本批成本回归普通支出后，
若只改顶层公式不改分类公式，饼图会把 10 元成本与 0 元净支出同时算进去。
四列快照设计让这个抵扣能单表完成，是本批「架构合理」的直接收益。

#### Scenario: 中奖 30 分类切片归零

- **GIVEN** 成本支出 10.00 落在分类 X，中奖 30.00
- **WHEN** 查看分类占比 / 一级排行 / 预算 X 消耗
- **THEN** 分类 X 的净支出为 0，MUST NOT 仍显示 10.00

#### Scenario: 中奖 5 净支出落在成本分类

- **GIVEN** 成本支出 10.00 落在分类 X，中奖 5.00
- **WHEN** 查看分类占比 / 预算 X 消耗
- **THEN** 分类 X 显示净支出 5.00，且该 5.00 归在**成本分类**而非收入分类

#### Scenario: 没中奖分类切片照常

- **GIVEN** 成本支出 10.00 落在分类 X，无返款流水
- **WHEN** 查看分类占比
- **THEN** 分类 X 显示 10.00，MUST NOT 因返款聚合为空而被清零
