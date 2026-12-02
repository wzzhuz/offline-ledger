# Delta spec：账单规则时间线（第 117 批）

## MODIFIED Requirement: 历史账单 SHALL 按当期规则生成

银行中途调整出账日 / 还款日后，App SHALL **MUST NOT 把当前一份配置回推全部历史期**。
SHALL 提供按「生效账单月 YYYYMM」分段的规则时间线；生成某期时 SHALL 选
「生效月 ≤ 该期账单月」的最后一段规则，`ym >= currentFromYm` SHALL 用当前
`accounts` 6 列规则。无时间线时 SHALL 与第 116 批逐期逐字段等价。

#### Scenario: 自 2026-09 账单起出账日 1 → 12
- **WHEN** 段 = `[{190001, 出账日1}]`、`currentFromYm=202609`、当前出账日 12
- **THEN** 2026-08 账单 SHALL 为 `7/02–8/01` 并标「旧规则 · 1 日」
- **AND** 2026-09 账单 SHALL 为 `8/02–9/12`（跨段过渡期自动拉长）
- **AND** 2026-10 账单 SHALL 为 `9/13–10/12`
- **AND** 24 期内任意两相邻期 SHALL 满足 `上期 to + 1 == 本期 from`

## ADDED Requirement: 跨段 MUST 首尾相接

`periodsFromTimeline` SHALL 正序生成，本期 `fromLocalDate` SHALL 恒等于
上一期**实际** `toLocalDate + 1`；段的规则 SHALL 只决定本期 `to`（账单日）。
锚点 SHALL 取最老一期再往前一期的 `to`。MUST NOT 让各段独立计算 `from`，
否则换规则当月会漏记或重复计。

## ADDED Requirement: 逐期区间覆盖 SHALL 只改区间

`BillingPeriodOverride` SHALL 只覆盖该期 `fromLocalDate / toLocalDate`，
**MUST NOT 改金额**（金额仍来自流水）。覆盖期 SHALL 标 `overridden = true`，
SHALL 忽略日切（纯日期口径），SHALL 标「过渡期 · 区间手动覆盖」。
覆盖后下一期起点 SHALL 跟随覆盖后的 `to`，保持连续。

## ADDED Requirement: 变更 MUST 显式添加

App SHALL **MUST NOT 在编辑账户保存时自动封存规则变更**（会把「填错了」
误当成银行调整）。时间线 SHALL 只能由独立「账单规则变更」管理页显式维护。
`accounts` 现有 6 列 SHALL 仍是当前段唯一真相源。

## ADDED Requirement: 存储与备份（2A）

`accounts` SHALL 增 `billingCycleTimelineRaw: String?` 列，Room `version = 12`；
`BackupAccount` SHALL 增同名带默认值字段，`BackupSchema.CURRENT = 11`，
`MIN_SUPPORTED` SHALL 仍为 1，v10 及更早备份缺键 SHALL 按「无时间线」兼容。

时间线 SHALL 走独立 DAO 路径 `updateBillingTimeline(id, raw)`，
**MUST NOT 并进 `updateAccountMeta`**；编辑账户表单 `onConfirm` 11 参数签名
与 `BillingCycleSection` 函数签名 SHALL 零改动。

## ADDED Requirement: 分期与恒等式口径

`installmentCentsInRange` SHALL 继续按该期最终 `from..to` 日期区间摊入，
过渡期拉长可能一次摊入 2 期，SHALL NOT 自动拆。
`|本期账单| = |全额余额 + 未到期|` 恒等式 SHALL 只对按规则生成的常规期成立。

## ADDED Requirement: 断裂可见

历史账单页 SHALL 在相邻期不连续时给红字提示与「去调整逐期区间」入口，
SHALL 在副行显示每期 `ruleLabel`（无时间线时为空，不显示多余文字）。

## 不变约束

余额引擎、全局统计 / 预算 / 趋势 SQL、CSV、自动记账、虚拟账本、
`ReconcileDialog`、4 Tab、账单周期 6 列语义、共用账户表单组件零改动。
零新增依赖 / 权限 / `INTERNET`。
`Migrations.ALL` 保持空；**v0.2.95 覆盖安装会开库失败**，
MUST 导出加密备份 → 卸载 → 装新版 → 恢复。
