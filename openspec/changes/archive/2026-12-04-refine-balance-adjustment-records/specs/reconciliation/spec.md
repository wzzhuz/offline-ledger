# Delta for reconciliation

## MODIFIED Requirements

### Requirement: 账户详情展示校准记录并支持撤销

账户详情 SHALL 折叠展示该账户的 `BalanceAdjustment` 列表（差额 / 操作时间 /
备注 / 是否已撤销），操作时间 SHALL 以 `yyyy-MM-dd HH:mm` 展示，
MUST NOT 造秒级假精度；`createdAt = 0` 的老数据 SHALL 显示「时间未记录」。
SHALL 支持撤销未撤销的调整；撤销 SHALL 先二次确认，文案 SHALL 写明
「余额回到未校准数值、记录保留为已撤销」，确认后走 `revokeAdjustment` 事务
（标记撤销 + 重算余额）。已撤销的记录 SHALL 提供二次确认后的「彻底删除」；
删除 MUST 只允许 `isRevoked = 1` 的行、MUST 走事务并重算余额，
MUST NOT 影响账户余额（已撤销行本就不参与计算）、MUST NOT 暴露成通用删除。
系统 MUST NOT 为已撤销行提供「编辑差额」，MUST NOT 把校准记录写进 `records` 表。

#### Scenario: 撤销校准

- **GIVEN** 一条 `deltaCents = −1` 的尾差校准
- **WHEN** 用户点「撤销」
- **THEN** 先弹二次确认；取消则数据不变
- **AND** 确认后该记录标记为已撤销、余额回到校准前数值
- **AND** 记录仍显示在折叠区，带操作时间与「已撤销」标记

#### Scenario: 彻底删除已撤销记录

- **GIVEN** 一条已撤销的余额调整记录
- **WHEN** 用户点「彻底删除」并确认
- **THEN** 该行从列表消失，账户余额与全部流水不变
- **AND** 未撤销的记录 MUST NOT 出现删除入口

#### Scenario: 操作时间可见

- **GIVEN** 任意一条余额调整记录
- **WHEN** 展开「余额调整记录」
- **THEN** 每行显示 `yyyy-MM-dd HH:mm`（老数据缺失时显示「时间未记录」）
- **AND** 不显示伪造的秒级精度

**理由**：第 331 行本就要求「时间」，此前 UI 漏渲染；撤销留痕的语义要可追溯、
可回退，但不能留一条既不能编辑、又不能删、又不能恢复的死行。

## ADDED Requirements

### Requirement: 余额调整术语统一

账户详情 ⋮ 入口、校准弹窗标题、指标卡、设置页尾差阈值文案 SHALL 统一使用
「余额调整 / 余额校准」；锚点展示 SHALL 用「上次核对」。
「对账」一词 SHALL 只用于银行账单口径（资产页「本期对账」、历史账单「逐期对账」），
MUST NOT 再指称输实际余额生成 `balance_adjustments` 的功能。
关于页 `AppFacts.MECHANISMS` SHALL 说明「余额调整（余额校准）」与历史账单
只读比对不是一回事，且 MUST NOT 继续说 ⋮ 里叫「对账」。
系统 MUST NOT 为本功能新建一级菜单或独立页面（沿用第 105 批 3A 收敛结论）。

#### Scenario: 从 ⋮ 进入余额调整

- **GIVEN** 用户在账户详情页
- **WHEN** 点右上角 ⋮
- **THEN** 菜单项为「余额调整」，点开标题为「余额调整 · 账户名」
- **AND** 页面其余「本期对账」「逐期对账」文案零回归

#### Scenario: 显式翻转旧结论

- **GIVEN** 归档 change `credit-billing-cycle/proposal.md` 写「⋮ 原『对账』仍是余额校准、不改名」
- **WHEN** 本批落地
- **THEN** 该结论在 design / proposal / 主 spec / 关于页 / 静态断言中逐处标注翻转
- **AND** 不悄悄抹掉旧理由，防止后来人照旧文案改回去


---

## 第 132 批追加 delta（方案 D）

### MODIFIED Requirements

#### Requirement: 对账锚点缩小核对范围

生成调整记录时 SHALL 同时保存「本次校准前的锚点快照」（`anchorBeforeAt` /
`anchorBeforeBalanceCents` / `hasAnchorSnapshot`）；撤销该调整时 SHALL 在同一事务内
把账户锚点精确写回该快照。快照缺失的老数据撤销时 MUST NOT 改动锚点。
彻底删除已撤销记录 MUST NOT 再次改动锚点（撤销时已回退）。

##### Scenario: 撤销后锚点精确回退

- **GIVEN** 一个从未核对过的账户、一条刚生成的余额调整记录
- **WHEN** 用户撤销该记录
- **THEN** `lastReconciledAt` / `lastReconciledBalanceCents` 写回 NULL
- **AND** 账户详情不再显示「上次核对」，核对视图下界回到 0

##### Scenario: 两条校准逆序撤销

- **GIVEN** 同账户先后两条校准 A / B，各存自己的校准前快照
- **WHEN** 先撤销 B 再撤销 A
- **THEN** 锚点先回到「A 推进后」，再回到「A 之前」

##### Scenario: 老数据撤销不动锚点

- **GIVEN** 一条 `hasAnchorSnapshot = false` 的旧调整记录（含 v11 及更早备份导入）
- **WHEN** 用户撤销
- **THEN** 余额回到校准前，锚点保持原值

#### Requirement: 校准与锚点推进同处一个事务

系统 SHALL 在单个 `withTransaction` 内完成：生成独立 `BalanceAdjustment`
（含校准前锚点快照）→ `rebuildAllBalances()` → 更新
`lastReconciledAt` / `lastReconciledBalanceCents`。
撤销 SHALL 在单个 `withTransaction` 内完成：标记撤销 → 按快照写回锚点 →
`rebuildAllBalances()`。锚点 SHALL 只用于缩小核对范围与展示，
MUST NOT 参与余额计算、MUST NOT 锁定锚点前流水。

### ADDED Requirements

#### Requirement: 核对锚点快照的备份兼容

`BackupAdjustment` SHALL 携带 `anchorBeforeAt` / `anchorBeforeBalanceCents` /
`hasAnchorSnapshot` 三个带默认值字段，`BackupSchema.CURRENT` SHALL 升到 12、
`MIN_SUPPORTED` SHALL 保持 1。v11 及更早备份缺键 SHALL 解析为
「无快照」，恢复后撤销这些记录 MUST NOT 改动锚点。
备份信封四项头部字段与 `LedgerSnapshot` 结构 MUST NOT 改变。

##### Scenario: v11 备份导入后撤销

- **GIVEN** 一份 `schemaVersion = 11` 的加密备份，含一条调整记录
- **WHEN** 导入后撤销该记录
- **THEN** `hasAnchorSnapshot = false`，余额回到校准前、锚点保持原值
- **AND** 不出现「锚点被误清空」

**理由**：锚点在 `accounts` 表、调整记录在 `balance_adjustments` 表，
删 A 不会动 B；第 131 批登记为「已知未修」，本批按使用者拍板的方案 D 精确解决。
差额 0 的账实相符仍不生成调整记录，其锚点不进快照（刻意不建历史表，
避免制造没有 UI 出口的僵尸行）。


---

## 第 133 批追加 delta（关于页举例，无 Requirement 变更）

本批**纯文案**，不改 `reconciliation` 主 spec 的任何 Requirement / Scenario：
只在 `AppFacts.MECHANISMS` 新增一条关于页说明，讲清
「校准之后余额 / 记录 / 上次核对各是什么、之后怎么用、填错怎么退」。

关于页 SHALL 用具体数字举例（账面余额 1,000.00 → 实际 998.50 → 差额 -1.50），
SHALL 拆成 6~8 行短句、每行 ≤ 28 字，
SHALL 用「余额调整」作标题并在正文接住「也叫余额校准」别名，
SHALL 与弹窗 / 列表的「账面余额 / 实际余额 / 差额 / 上次核对 / 撤销 / 彻底删除」
逐词对齐。关于页 MUST NOT 承载尾差阈值、锚点快照字段或完整设计口径
（第 108 批「常用机制的单一真相」约束）。

**理由**：使用者问「余额校准之后要怎么用」。校准不是一笔消费，
是给账户钉「上次对到哪」的起点；把这点用一个尾差例子说清，
比再加一段抽象说明更不容易被略过。
