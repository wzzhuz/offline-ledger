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
