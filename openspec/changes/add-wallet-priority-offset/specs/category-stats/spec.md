# Delta for category-stats

## ADDED Requirements

### Requirement: 权益抵扣两条按原价归集且不新开统计分支

同 `paymentGroupId` 的两条 `EXPENSE` SHALL 各自作为普通支出进入
既有 6 条收支聚合 SQL、分类占比、预算与趋势，
合计等于账单原价。`StatRules.SQL_STAT_RELEVANT`、`SettlementNet`、
`CostNet`、`aggregateAccountDeltas` SHALL 全部零改动，
MUST NOT 为权益抵扣新增抵扣表、JOIN 或展示层减法。

**理由**：两条本来就是普通支出，统计天然自洽；
再开一条「权益抵扣」聚合路径会与第 148 批刚收敛的单一真相重复。

#### Scenario: 分类占比

- **GIVEN** 一笔原价 200 的混合抵扣（30 权益 + 170 实付）归「餐饮」
- **WHEN** 查看分类占比
- **THEN** 「餐饮」显示 200，MUST NOT 显示 170 或 400（重复计）

#### Scenario: 跨月归集

- **GIVEN** 权益抵扣发生在与车险返现不同的月份
- **WHEN** 查看月报
- **THEN** 按两条流水各自 `localDate` 归集，累计仍等于原价之和
