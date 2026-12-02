# Delta spec：账单日日切时刻（第 116 批）

## ADDED Requirement: 信用账户 SHALL 支持可配账单日日切小时

部分银行在账单日晚间日切，之后的交易计入下一期，但银行未公布具体几点。
App SHALL **MUST NOT 写死任何默认小时**；SHALL 提供每账户可配的
`cutoffHour: Int?`（null = 不启用，值域 0~23，默认 null）。

`billingDayIncluded = false`（账单日整天归下期）时，日切 SHALL 无意义：
UI SHALL 隐藏该配置行，周期计算 SHALL 忽略 `cutoffHour`。

#### Scenario: 未启用日切（默认）
- **WHEN** `cutoffHour == null`
- **THEN** 账单周期归属 SHALL 与第 113 批逐字等价（只比 `localDate`）
- **AND** 24 期历史账单金额 SHALL 零回归

#### Scenario: 启用 23:00 日切
- **WHEN** D=1、`cutoffHour=23`、账单月 2026-12
- **THEN** 显示区间 SHALL 仍为 `11/02–12/01`
- **AND** 归属 SHALL 按半开区间 `[2026-11-01 23:00, 2026-12-01 23:00)` 判定
- **AND** 12/01 22:10 SHALL 归 12 月账单，12/01 23:30 SHALL 归 1 月账单
- **AND** 24 期加总 SHALL 不变（临界笔只在相邻两期之间挪位）

## ADDED Requirement: 粗筛 SHALL 沿用现有索引

`RecordDao.recordsForBillingCycle` SHALL 继续以 `localDate BETWEEN` 粗筛，
起点 SHALL 用 `BillingPeriod.queryFromLocalDate`（启用日切时往前多取一天），
MUST NOT 改成按 `timestamp` 查表、MUST NOT 新增索引、MUST NOT 改 SQL 结构。
精筛 SHALL 在 Kotlin 侧用 `BillingPeriod.contains(localDate, timestamp)` 完成。

`BillingCycle.epochMillis` SHALL 固定 `LedgerClock.zoneId`（Asia/Shanghai），
且 SHALL 保持纯 JVM（MUST NOT 引用 Android）。

## ADDED Requirement: 分期摊入 SHALL NOT 跟随日切

`installmentCentsInRange` SHALL 继续按 `period.fromLocalDate..toLocalDate`
日期区间摊入每期金额。分期每期没有真实交易时刻，跟随日切会破坏
`|本期账单| = |全额余额 + 未到期|` 恒等式。

## ADDED Requirement: 临界笔 SHALL 可见可核（3A）

历史账单页当前周期卡 SHALL 显示「已计入下期 N 笔」（仅日切启用且 N>0 时），
SHALL 可点开列出每笔的时间、对方 / 描述与金额。
`BillingPeriod.isShiftedToNext` SHALL 只收集账单日当天、
`timestamp >= toEpochMilli` 的非 TRANSFER 流水。

## ADDED Requirement: 存储与备份（2A）

`accounts` SHALL 增 `billingCutoffHour: Int?` 列，Room `version = 11`；
`BackupAccount` SHALL 增同名带默认值字段，`BackupSchema.CURRENT = 10`，
`MIN_SUPPORTED` SHALL 仍为 1，v9 及更早备份缺键 SHALL 按「不启用」兼容。
`LedgerMappers` 双向映射、`AccountDao.updateAccountMeta`、
`LedgerRepository`、`AssetsViewModel.addAccount`、
`EditAccountDialog` 回填 SHALL 全部带该字段。

沿用 1B 口径：`Migrations.ALL` SHALL 保持空数组；
**v0.2.94 覆盖安装会开库失败**，MUST 导出加密备份 → 卸载 → 装新版 → 恢复。

## 不变约束

余额引擎、全局统计 / 预算 / 趋势 SQL、CSV、自动记账、虚拟账本、
`ReconcileDialog`、4 Tab、账单周期原有 5 列语义、`onConfirm` 11 参数签名、
共用账户表单组件零改动。零新增依赖 / 权限 / `INTERNET`。
