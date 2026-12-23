# ledger-transactions delta（unify-record-links）

## MODIFIED Requirements

### Requirement: 记录关联的通用承载
系统 SHALL 用 `record_link_groups` 与 `record_link_members` 承载全部记录关联，
并由单一 kind 注册表定义 role 集合、基数、展示模板与是否参与余额/统计；
主 `records` 表 MUST NOT 保留任何关联列。

**理由**：5 个关联字段已让主表、Trash、备份、CSV、DAO 同步膨胀，且各字段方向不同；
收编后新增关联只改注册表与关联表，主表零改动。

**Scenario: 新增一种关联类型**
- GIVEN 已有 5 种 kind 登记在册
- WHEN 需要新增第 6 种关联
- THEN SHALL 只在注册表加一项与一个展示模板，主表与备份结构不变

**Scenario: 主表零关联列**
- GIVEN 升级到 DB 21
- WHEN 检查 `RecordEntity` 与 `TrashEntryEntity` 列定义
- THEN MUST NOT 出现 `linkedRecordId` / `costRecordId` / `giftRecordId` /
  `paymentGroupId` / `linkedInvestmentId`

### Requirement: 既有关联语义等价收编
报销冲减、中奖返款、返红包、同笔支付四类关联 SHALL 在收编后保持原有基数、
校验与数值结果逐分等价。

**理由**：这四类挂接 `SettlementNet` / `CostNet` 等净额模型，漏改会静默改变月度结余。

**Scenario: SETTLEMENT 累计限额**
- GIVEN 一条原支出与 N 条 SETTLEMENT 在同一组
- WHEN 再记一条 SETTLEMENT
- THEN 累计额 MUST 仍 ≤ 原支出金额，且 `SettlementNet.balance` 与收编前一致

**Scenario: 中奖返款唯一**
- GIVEN 一条成本记录
- WHEN 查询其返款
- THEN MUST 最多返回 1 条，`CostNet.deduction` 与收编前一致

**Scenario: 同笔支付恰好两条**
- GIVEN 一个 `PAYMENT_SPLIT` 组
- WHEN 读取成员
- THEN MUST 恰好 2 条 EXPENSE，`WalletOffsetMath` 结果不变

### Requirement: 关联不参与余额与唯一口径
关联层 SHALL 为只读分组维度，MUST NOT 参与本金推算、余额规则、`StatRules` 唯一口径、
`Δ_R` / `B₀` / 三道自检。

**理由**：第 195/196 批已把 `principalCents` 定成纯派生列并修掉互链自激，关联回写会复发。

**Scenario: 成本池重算不受关联影响**
- GIVEN 一批 INVESTMENT 行已关联成 `INVESTMENT_LOT` 组
- WHEN 执行成本池重算
- THEN MUST 各行 `principalCents` 与未关联时逐分相同
