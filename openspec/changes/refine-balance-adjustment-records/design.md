# 设计：余额调整记录可用性收口（第 131 批）

## 触发与现状盘点

| 位置 | 改前 | 改后 |
|---|---|---|
| 账户详情 ⋮ | 对账 | **余额调整** |
| `ReconcileDialog` 标题 | 对账 · 账户名 | **余额调整 · 账户名** |
| 指标卡 | 余额校准 N 笔 | **余额调整 N 笔** |
| 折叠列表 | 余额调整记录 | 不变 |
| 设置页阈值 | 对账尾差阈值 | **余额调整尾差阈值** |
| 锚点展示 | 上次对账 | **上次核对** |
| 关于页 | ⋮ 里的「对账」仍是余额校准 | ⋮ 里的「余额调整」是余额校准 |
| 资产页「本期对账」/ 历史账单「逐期对账」 | 银行账单口径 | **保留**，不是本功能 |

**显式翻转留痕**：归档 change `2026-12-02-credit-billing-cycle/proposal.md` 第 17、
21–23 行写「4A 新功能命名『账单周期 / 历史账单』，⋮ 原『对账』仍是余额校准 /
4A 把两者分开命名，不改名、不合并」。当时是为了避开一羽「对账模式」把**新功能**
改名，原入口保留；结果一名三态，还得靠关于页专门解释。本批把功能侧全部统一为
「余额调整」，银行账单侧继续用「对账」，两边不再互相借词。

**不新建独立入口**：仍是账户详情 ⋮ 里同一项、同一个 `ReconcileDialog`，
零 route、零菜单增删，避免第 105 批 3A「全部收敛到详情页 ⋮」被推翻。

## 改实际余额会发生什么（答疑口径，写进文档）

`LedgerRepository.reconcile()` 一个事务三步：

1. `delta = 实际 − 账面`；`delta != 0` 时往 `balance_adjustments` 插一条
   （`deltaCents / memo / source / createdAt=now / isRevoked=false`）——
   **不写 `records` 表**；
2. `rebuildAllBalancesInternal()` 全量重算，真相源 =
   `期初余额 + 流水聚合 + 未撤销校准`，结果正好等于输入的实际余额；
3. `updateReconciliationAnchor(accountId, now, actual)` 推进锚点，
   **只用于缩小核对范围与展示，MUST NOT 参与余额计算**。

差额 0 → 不生成记录、仍推进锚点；`≤ 阈值`（默认 1.00 元，设置页可配）→ 一键校准；
`> 阈值` → 默认「先核对」进 `ReviewDialog` 反查锚点后流水，「仍要校准」需备注必填
+ 二次确认。校准不进支出明细 / 分类统计 / 月报 / 年报，只叠加到账户余额。

## 撤销：漏做的二次确认 + 设计留痕没给出口

改前行内是裸 `TextButton` → `vm.revoke()` → `UPDATE isRevoked=1` + 重算，
中间没有任何确认；而同文件「清理已完成分期」「删除账户」都有标准 `AlertDialog`。
`reload()` 取 `byAccountId()`（不过滤 `isRevoked`），所以行还在、加一行「已撤销」；
`if (!a.isRevoked)` 让按钮消失；DAO 只有 `insert / allActive / all / revoke / clear /
byAccountId / byId`，**没有 update、没有按 id 删除** —— 于是既不能编辑、
不能删、也不能恢复。

留痕不能简单删掉：`reconciliation/spec.md` 第 335–340 行 Scenario 明确
「THEN 该记录标记为已撤销 / AND 余额回到校准前数值」，第 349 行理由写
「语义要可追溯、可回退」。所以本批：

- 撤销补二次确认，文案写明「余额回到未校准数值、记录保留为已撤销」；
- 已撤销行补「彻底删除」+ 二次确认，`DELETE ... WHERE id = :id AND isRevoked = 1`，
  Repository 事务内 `byId` 校验 + `require(a.isRevoked)` + 删除 + 重算余额；
- 已撤销行本就不参与余额计算，删除后余额不变，弹窗写明这一点；
- **不做「编辑差额」**（会篡改历史真相源）、**不做「恢复」**（要重定义余额与锚点）。

## 操作时间：字段早有，UI 漏渲染

`BalanceAdjustmentEntity.createdAt` 与 `BackupAdjustment.createdAt` 一直存在，
`reconcile()` 也写了 `System.currentTimeMillis()`，但列表只渲染
「`+差额 元 · source`」与「备注 · 已撤销」。第 331 行 spec 原文就要求
「差额 / 备注 / 时间 / 是否已撤销」——这是 spec 违背，不是新功能。

用 `RecordTimeText.detail(createdAt, false)` 显示到分钟（与详情页同款纯 JVM 出口），
`createdAt <= 0` 显示「时间未记录」。**不造秒级假精度**。
若以后要「撤销于 xx」，实体只有 `createdAt + isRevoked`，需 `version 13` +
Migration + 备份 DTO 升版 + 兼容测试，本批明确不做。

## 已知但本批不修：锚点不回退

`revokeAdjustment()` 只做 revoke + 重算，**不回退** `lastReconciledAt` /
`lastReconciledBalanceCents`。撤销后「上次核对」仍停在旧时间、
`lastReconciledBalanceCents` 还停在校准后的值，与当前余额对不上；
下次打开「余额调整」，`anchorAfterCount` 仍按旧锚点算。锚点没有历史表，
「回退到哪」需要单独定义（回上一条校准时间 / 清空 / 保留展示但标注已撤销）。
本批只在 design 与 project.md 登记，不改代码，避免范围扩散。

## 被否决方案

| 方案 | 否决理由 |
|---|---|
| 撤销即硬删、列表消失 | 需翻转 spec「标记为已撤销」Scenario，语义丢失 |
| 把校准塞回 `records` 表当一笔流水 | 第 349 行理由已否决：不能在支出明细里伪装成消费 |
| 已撤销行加「编辑差额」 | 篡改历史真相源，重算结果不可追溯 |
| 已撤销行加「恢复」 | 余额与锚点都要重定义，超出本批 |
| 为显示时间新增表字段 | 现有 `createdAt` 零改表即可，改表无收益 |
| 术语只改一半（只改入口） | 正是本批要修的病 |
| 给「余额调整」另建一级菜单 / 独立页面 | 推翻第 105 批 3A 收敛结论 |
