# Delta for category-stats

## ADDED Requirements

### Requirement: 返红包场景统计支出等于原价之和且结余与净资产自洽

返红包生成的 `INCOME` SHALL 作为普通收入进入既有 6 条收支聚合 SQL、
`totalIncomeCents` 与收入侧分类切片；
原 `EXPENSE` SHALL 作为普通支出进入支出侧分类切片、预算与趋势。
系统 MUST NOT 为返红包新增分类抵扣、跨类型 JOIN 或展示层减法，
`ChartData.netSlices` / `SettlementNet` / `CostNet` /
`ShareSlicePolicy` / `aggregateAccountDeltas` SHALL 全部零改动。

**理由**：两条本来就是普通流水，统计天然自洽；
再开一条「红包抵扣」聚合路径会与第 148/150/161 批刚收敛的
单一真相重复，且容易把支出侧 200 再减一次。

#### Scenario: 支出维度分类占比

- **GIVEN** 加油支出 200 与 820 归「交通」，返红包 INCOME 20 归「其他收入」
- **WHEN** 查看支出维度分类占比
- **THEN** 「交通」显示 1020，环中心「净支出」与切片合计一致
- **AND** 两套 `ChartData.checkTotals` 均无「合计不一致」警告

#### Scenario: 收入维度分类占比

- **GIVEN** 同上
- **WHEN** 切到收入维度
- **THEN** 「其他收入」显示 20、环中心「净收入 20」、金额为绿色
- **AND** 下钻只列该分类的 INCOME 流水，不夹带支出

#### Scenario: 跨月归集

- **GIVEN** 加油支出在 11 月、红包充值进卡在 12 月
- **WHEN** 查看 11 月与 12 月月报
- **THEN** 支出按 11 月、收入按 12 月各自 `localDate` 归集
- **AND** 累计口径仍为支出 1020 / 收入 20 / 结余 −1000
