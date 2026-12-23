# 统一记录关联层：主表零关联列、通用可扩展

> change-id：`unify-record-links`
> 阶段 0 对齐：2026-12-23（七项决策点收口，使用者「按推荐来」）
> 状态：**四件套待过目**。业务代码一行未动；未推远端、未出包、未归档。
> 批次顺延：第 198 批（v0.2.177），DB 20 → **21**，`Migrations.ALL` 仍空。

## 为什么改

记一笔与详情页目前已积累 **5 个关联字段**：`linkedRecordId`（报销冲减）、
`costRecordId`（中奖返款）、`giftRecordId`（返红包）、`paymentGroupId`（同笔支付拆两条）、
`linkedInvestmentId`（第 188 批定期互链）。再加第 6 种关联就要再改主表、Trash、
BackupPayload、全量 CSV、DAO、编辑器——**主表会随关联类型无限膨胀**，且每类方向不同，
「一字段两义」已被列为项目红线。

使用者诉求：把 4 类既有字段**全收编**为通用关联层，后续新增关联只动关联表与类型注册表，
不动主表；并借此提供「一笔定期的实际收益 / 收益率」的手动关联与下钻展示。
投资类型当前实际没有关联数据（第 195/196 批已把 `principalCents` 定成纯派生列、互链不参与
本金推算），故 `linkedInvestmentId` 直接删除即可，**无需数据迁移**。

## 关键结论

- 关联层 = `record_link_groups`（id / kind / groupKey / status / createdAt）+ `record_link_members`
  （groupId / recordId / role / sortOrder）+ 纯 JVM **kind 注册表**（role 集合、基数、
  详情展示模板、是否参与余额/统计）。
- 5 个主表字段全删；`RecordEntity`、`TrashEntryEntity`、`BackupPayload`、全量 CSV 表头
  **零关联字段**，由静态契约反面锁守护。
- 4 类既有语义与数值结果**等价收编**：`SettlementNet` / `CostNet` / `GiftRebateRules` /
  `WalletOffsetMath` 的出口逐类配单测。
- 新 `INVESTMENT_LOT` 组：1 条 BUY + N 条 EXIT；`status = CLOSED` 即「标记完全取回」。
  关联候选只列**时间严格更早（同日比 timestamp）、同投资账户、组未 CLOSED** 的买入行。
- 详情页按 kind 分流展示：`INVESTMENT_LOT` 给组汇总卡（累计投入 / 到账 / 已实现收益 /
  持有天数 / **简化年化收益率**，标注「首笔买入至末笔取回」）；其余 4 类沿用原展示。
- **关联绝不参与本金推算、余额规则、唯一统计口径**。成本池重算器一行不动。

## 七项决策点收口

| # | 决策 |
|---|---|
| 1 | 4 类全收编、主表零关联列；`linkedInvestmentId` 直接删（投资当前无关联数据） |
| 2 | CSV + 加密备份双通道，导入器一处自动转换旧格式，用户不手工改 CSV |
| 3 | groups + members 两表 + kind 注册表 |
| 4 | 基数按现状：SETTLEMENT 1:N、PRIZE_RETURN 1:1、GIFT_REBATE 1:N、PAYMENT_SPLIT 恰好 2 条、INVESTMENT_LOT BUY 1 / EXIT N |
| 5 | 简化首末日期年化 + 明确标注 |
| 6 | A（收编）与 B（新能力）合并一版，DB 21，只卸载重装一次；导数据/重装步骤写进 design.md 并在 Release body 复述 |
| 7 | 新版导出文件加显式版本守卫，旧版拒绝读；新版必须能读旧版文件 |

## 可测验收

- 迁移前后逐类抽查：`SettlementNet.balance`、`CostNet.deduction`、同组恰好两条、
  返款 LIMIT 1、SETTLEMENT 累计限额 ≤ 原金额，数值逐分一致
- 主表 / Trash / BackupPayload / CSV 表头无 5 个旧关联字段
- 旧备份与旧全量 CSV 导入后 4 类关联完整还原；新备份 / 新 CSV 往返不丢组与成员
- `INVESTMENT_LOT` 组：一对多关联、CLOSED 后不再出现在候选、时间更早过滤、
  组卡收益 = 累计到账 − 累计投入、简化年化与标注文案正确
- 组卡只读，`Σ组收益 = 账户投资损益`，不产生任何写库
- `StatRules`、余额规则、`Δ_R`/`B₀`/三道自检、成本池重算器输出不变
- 重复导入 0 写入；删除→回收站恢复关联不丢

## 装包口径

DB 21、`Migrations.ALL` 仍空 → **覆盖安装会开库失败，MUST 卸载重装**。
装前导出全量 CSV + 加密备份各一份并**传出手机留存**（卸载会清掉）。
失败可装回 v0.2.176 用留存的旧格式备份恢复。

## 为什么不并入 `add-investment-transactions`

后者是投资功能 change（DB 18→20、成本池模型），已发到 v0.2.176 且仍活跃待归档；
本批是**跨 4 类既有语义的架构重构 + 破坏性改表**，边界与发版留痕都应独立，
混进去会让归档与 §11.2 组级确认糊掉。
