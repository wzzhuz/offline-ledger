# 信用卡分期一次性记账 + 只读对账金额

## Why

真机口径：分期 1000 元（5 × 200）+ 其他消费 380，银行 App 账单只显示当期
应还 -580；按「消费一次性记全额」后信用卡账户显示 -1380，之后每个月
对账都要手工扣掉未到期期数。若改成逐期 EXPENSE，净资产轨迹又会反向。

用户明确要求：**消费时一次性记录**，记一笔时填「每期应扣减数」，
资产页信用卡显示两种金额（全额 / 不含未到期），后者用于和银行 App 对账；
统计之类保持不变。并强调数据仍是测试期、允许卸载重装，
但**重装后不得重新设置分期信息**。

## What Changes

- 记一笔新建 EXPENSE 时新增可折叠「分期」区块：每期金额、总期数。
- 新增纯 JVM `InstallmentPlan` / `InstallmentCodec` / `InstallmentMath`：
  `本期对账 = balanceCents + Σ（剩余期数 × 每期金额）`，已出期数按当前年月自动推算。
- 资产页账户卡片与账户详情弹窗显示第二行只读对账金额；账户详情提供分期列表与「标记结清」。
- 分期计划存 `LedgerPrefs`，同时写入 `BackupPayload.installmentPlans`；
  `BackupSchema.CURRENT` 5 → 6，`MIN_SUPPORTED` 保持 1。
- Hilt `DatabaseModule` 补 `provideLedgerPrefs` 绑定。
- 3B：每期×期数允许不等于本笔金额，差额存 `feeOrTailCents` 作手续费 / 尾差。

## Capabilities

- `reporting-ui`：分期消费一次性全额记账 / 分期对账金额只读展示 / 分期计划随加密备份往返。

## Impact

零改表（Room version 仍 9）、零改备份 Envelope 四项头部、零改余额引擎与统计 SQL、
零改 CSV、零新增依赖 / 权限 / `INTERNET`。可直接覆盖 v0.2.81。
旧加密备份（v1~v5）缺 `installmentPlans` 键解析为空列表，恢复后不显示对账行。
