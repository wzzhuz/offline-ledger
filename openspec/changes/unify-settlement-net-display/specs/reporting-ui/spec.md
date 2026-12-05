# reporting-ui delta（第 148 批）

## MODIFIED Requirements

### Requirement: 统计页与明细页的支出和结余统一按退款净额

统计页「总支出」大数字、结余、进度条、日均、收款方 / 账户排行分母、
趋势卡支出线与净结余线，以及明细页顶部「支出 / 收入 / 结余」三数与日头，
SHALL 全部按退款净额计算，MUST NOT 与同屏「净支出」脚注出现两套真相。

净额口径 SHALL 收敛到 `engine/SettlementNet` 单一出口：

- 展示用支出 = `netExpense(毛支出, 退款)`，钳制到 >= 0
- 结余 = `balance(收入, 毛支出, 退款) = 收入 − 毛支出 + 退款`，
  **MUST NOT** 写成 `收入 − netExpense()`（跨月纯退款月会抹平现金净流入）
- 趋势点位 = `netPoint(毛支出, 退款)`（不钳制，允许负）

系统 MUST NOT 修改既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、
`StatRules.SQL_STAT_RELEVANT` 或 `ChartData.netSlices` 的单分类钳制。

> 第 148 批显式翻转：旧 Requirement（326 条等）把月度概览 / 总结卡的
> 「总支出 / 结余」定义为毛值，`reporting-ui` 1408/1436 把净结余写成
> 「收入 − 支出」而支出未扣退款。旧文以修订说明形式保留，不删除。

##### Scenario: 同月买票退款

- **GIVEN** 车票支出 500、同月退票实退 470、无收入
- **WHEN** 打开明细页与统计页
- **THEN** 两页支出均为 30、结余均为 −30
- **AND** 统计页脚注同时显示「毛支出 500 · 已退 470 · 净支出 30」
- **AND** 分类占比 / 预算仍按净支出，账户余额不受展示改动影响

##### Scenario: 跨月退款按发生期冲减

- **GIVEN** 11 月买票 500、12 月退票 470
- **WHEN** 分别查看 11 月与 12 月
- **THEN** 11 月仍显示支出 500 / 结余 −500（不回溯改写历史）
- **AND** 12 月支出钳制为 0、结余为 +470，趋势净结余线显示 +470

### Requirement: SETTLEMENT 继承原支出的排除标记

`recordSettlement` 生成退款时 `excludeFromStats` SHALL 继承原支出，
MUST NOT 硬编码为 `false`。既有 SETTLEMENT 聚合 SQL 带 `excludeFromStats = 0`，
继承后原支出被排除时退款也被过滤，结余 MUST NOT 凭空增加。

##### Scenario: 不计入收支的支出被退款

- **GIVEN** 一笔勾了「不计入收支」的 500 元支出
- **WHEN** 对它发起 470 元退款
- **THEN** 退款也带 `excludeFromStats = 1`
- **AND** 明细页与统计页结余均不因这次退款凭空增加

## ADDED Requirements

### Requirement: 净额口径可纯 JVM 验证

`SettlementNet` SHALL 为纯 JVM 对象，且 MUST 有单测覆盖
「同月退款 / 跨月纯退款 / 退款超过支出 / 无退款 / 收入不受退款影响」五种情形。
统计页与明细页 MUST 调用同一对象，MUST NOT 各自复制减法。

##### Scenario: 结余不被钳制抹平

- **GIVEN** 某月毛支出 0、退款 470、收入 0
- **WHEN** 调用 `balance` 与 `netExpense`
- **THEN** `netExpense` 为 0 而 `balance` 为 470
- **AND** `netPoint` 为 −470，供净结余线显示正流入
