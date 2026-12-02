# Delta spec：信用账户账单周期（第 113 批）

## ADDED Requirement: 信用账户 SHALL 支持按账单周期只读对账

`accounts` 表 SHALL 增加 5 列（1B）：`billingDay`（1~28）、
`repaymentMode`（`FIXED_DAY` / `AFTER_BILLING`）、`repaymentValue`、
`billingDayIncluded`、`billingCycleEnabled`。
Room SHALL 为 `version = 10`；沿用测试期「卸载重装」口径，
`Migrations.ALL` SHALL 保持空数组、`MigrationContractTest` 零改动。
覆盖安装 v0.2.91 SHALL 明确要求先导出加密备份并卸载重装。

5 项配置 SHALL 随加密备份往返：`BackupAccount` 加带默认值字段、
`BackupSchema.CURRENT = 9`、`MIN_SUPPORTED` 仍 1，
v8 及更早备份缺键按「未开启账单周期」解析。

编辑账户与新建账户表单 SHALL 在 `AccountType.LIABILITY` 时显示
共用「账单信息」组；花呗 / 京东白条 / 美团月付 / 抖音月付同属
`LIABILITY`，SHALL 按 type 自动获得，MUST NOT 特判模板名。

#### Scenario: 出账日 1 日、账单月 2026-12
- **GIVEN** `billingDay = 1`、`billingDayIncluded = true`
- **WHEN** 计算 2026-12 账单周期
- **THEN** 区间 SHALL 为 `11/02–12/01`（与银行账单截图一致）
- **AND** `AFTER_BILLING` 且 N=8 时还款日 SHALL 为 `12/09`

## ADDED Requirement: 历史账单页 SHALL 按周期只读聚合

新增独立 `billing-history/{accountId}` 页，SHALL 按年月列出账单金额
（对齐银行 App「历史账单」），顶部 SHALL 给出当前周期与还款日。

聚合口径 SHALL 为：
```
周期内该账户 EXPENSE / INCOME / SETTLEMENT 金额之和
+ 按 InstallmentMath.periodBillingDate 摊入本周期的分期每期金额
```
且 MUST：
- 排除 `TRANSFER`（还款不进账单消费额）
- MUST NOT 过滤 `excludeFromStats`（余额口径，与统计页不同）
- 把**有分期计划的全额 EXPENSE 剔除**，避免一期冒出全额（3A）
- 只读：MUST NOT 写流水、MUST NOT 改余额、MUST NOT 动全局统计 SQL

恒等式 SHALL 由 JVM 单测守住：
`|本期账单| == |InstallmentMath.reconcileCents(余额, 计划, 今天)|`。

全局统计 / 预算 / 趋势 SHALL 继续按自然月 `yearMonth`。
还款日 SHALL 仅静态展示，MUST NOT 做后台提醒或定时推送。

## ADDED Requirement: 命名 SHALL NOT 与余额校准冲突

新功能统一称「账单周期 / 历史账单 / 按账单周期查看」。
⋮ 里原有「对账」SHALL 继续指 `ReconcileDialog` 的余额校准
（写 `lastReconciledAt` 与 `balance_adjustments`），不改名、不合并。
`AppFacts.MECHANISMS` SHALL 说明两者不是一回事。

#### Scenario: 使用者点 ⋮
- **GIVEN** 一个开启了账单周期的信用账户
- **WHEN** 展开 ⋮
- **THEN** 同时存在「对账」（余额校准）与「历史账单」（周期视图）两项
- **AND** 两者动作互不影响
