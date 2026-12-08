# Delta for ledger-transactions

## ADDED Requirements

### Requirement: 返红包由支出详情页发起并只新增一条 INCOME

系统 SHALL 新增 `recordGiftRebate` 写方法，由支出详情页
「返红包 / 赠送」入口发起，单事务内插入**恰好一条** `RecordEntity(type = INCOME)`：

- `amountCents` = 使用者填写的红包**毛额**，恒正 Long 分
- `toAccountId` = 使用者选的到账账户（默认原支出 `fromAccountId`）
- `giftRecordId` = 原支出 `id`
- `timestamp` / `localDate` / `yearMonth` 由调用方 `atEpochMilli` 派生
- 对方 / 描述 / 备注 / 标签 SHALL 默认继承原支出值且表单可改

系统 MUST NOT 生成 `SETTLEMENT`、MUST NOT 改动原支出、
MUST NOT 写 `excludeFromStats`、MUST NOT 新增 `RecordType` 或金额列。
校验 SHALL 含：金额 > 0、原流水存在且 `type == EXPENSE`、
到账账户存在未归档且与原支出同币种；任一失败整体回滚、末尾重算余额。
系统 MUST NOT 设「累计返红包 ≤ 原支出金额」上界（红包可大于该笔消费）。
同一原支出 SHALL 允许多条返红包，MUST NOT 套用中奖返款「同一笔只允许一条」。

**理由**：储值卡返红包是商家额外赠送的购买力，不是「这笔消费少花了」；
第 148 批 `SettlementNet.netExpense` 会把 SETTLEMENT 从支出里冲掉，
导致卡花完时统计支出变成 1000 而非实际的 1020。写成普通 INCOME
且不关联则语义不贴切、无法反查，故需要专用入口 + 独立关联列。

#### Scenario: 四步走完统计口径正确

- **GIVEN** 储值卡充值 1000（转账）、加油支出 200、红包 20 充值进卡
- **WHEN** 进加油那笔详情页点「返红包 / 赠送」填 20、到账选储值卡、
      时间选红包充值时刻，再把卡内 820 花完
- **THEN** 卡侧 4 条流水（+1000 / −200 / +20 / −820）与中石化逐笔对齐
- **AND** 统计支出 1020、收入 20、结余 −1000，净资产 −1000

#### Scenario: 红包大于该笔消费

- **GIVEN** 加油支出 200，红包 300 充值进卡
- **WHEN** 填 300 保存
- **THEN** 成功插入一条 INCOME 300，账本余额 +300
- **AND** MUST NOT 因「超过原金额」被拒

#### Scenario: 原流水不是支出

- **GIVEN** 对一条 INCOME 或 TRANSFER 发起返红包
- **WHEN** 保存
- **THEN** Repository 返回 null、账本不变、不新增流水

---

### Requirement: giftRecordId 独立成列且不与既有三类关联混用

系统 SHALL 新增 `giftRecordId: Long?` 独立关联列，语义单一：
**返红包 INCOME → 原成本支出**。该列 MUST NOT 复用
`linkedRecordId`（SETTLEMENT → 被冲减原支出）、
`costRecordId`（中奖返款 INCOME → 成本支出）或
`paymentGroupId`（同组两条 EXPENSE 的 UUID）。
该 INCOME 的 `costCents` / `costRecordId` / `costCategoryId` /
`costRootCategoryId` / `discountCents` / `feeCents` SHALL 全为 null。
写方法 SHALL 登记进 `WRITE_METHODS` 静态清单。

**理由**：`RecordDao.prizeReturnFor` 按
`type='INCOME' AND costRecordId = :originalId LIMIT 1` 查，
复用 `costRecordId` 会把红包误判成中奖返款、触发「同一笔只允许一条」
并显示错误的中奖返款摘要；`linkedRecordId` 方向相反；
`paymentGroupId` 是 UUID 字符串不是外键 id。
第 150/158 批已两次踩过「一字段两义」的坑。

#### Scenario: 误判被静态契约拦下

- **GIVEN** 有人把新关联写成 `costRecordId = originalId`
- **WHEN** 跑 `check_gift_rebate.py`
- **THEN** 返回非 0 并指出「复用既有关联列」

#### Scenario: 中奖返款摘要不串台

- **GIVEN** 一笔加油支出有一条返红包 INCOME
- **WHEN** 打开该支出详情页
- **THEN** 显示「返红包记录」，MUST NOT 显示「中奖返款 / 其中本金 / 净结果」

---

### Requirement: 派生流水 MUST 展示关联的原支出

系统 SHALL 在详情页提供统一「关联记录」只读区块，四类派生流水
SHALL 都能反查并整行可点跳到原流水：

| 派生流水 | 关联列 | 反查目标 |
|---|---|---|
| `SETTLEMENT` | `linkedRecordId` | 被冲减的原支出 |
| 中奖返款 `INCOME` | `costRecordId` | 成本支出 |
| 返红包 `INCOME` | `giftRecordId` | 产生红包的原支出 |
| 权益抵扣同组两条 | `paymentGroupId` | 同组另一条 |

反查 SHALL 复用 `RecordDao.byId`（`paymentGroupId` 按 gid 且排除自身），
整行 `clickable` 触控区 SHALL ≥40dp，点击 SHALL 换当前 `row` 而不新开路由，
系统返回 SHALL 回当前详情页。区块 SHALL 与既有「退款记录」「中奖返款」
「合成三段」并列独立，MUST NOT 混进三种既有 Summary，
MUST NOT 改动任何统计 / 余额 / 写路径。

**理由**：`RecordDetailPage.kt` 第 169 行注释已写「`linkedRecordId` 一直存着，
差的只是渲染」，但当前只有 `type == EXPENSE` 才渲染关联摘要；
使用者真机反馈「从报销/退款产生的流水里看不到关联的是哪笔」。
四类关联是同一缺陷的四个面，合在一处收口最省。

#### Scenario: 从退款流水反查

- **GIVEN** 一笔支出 100 与一条 SETTLEMENT 100
- **WHEN** 点开那条 SETTLEMENT 的详情页
- **THEN** 「关联记录」显示原支出 100 的对方 / 时间 / 账户，整行可点
- **AND** 点进去后系统返回回到退款详情页，MUST NOT 退出 App

#### Scenario: 原支出侧正向摘要

- **GIVEN** 一笔加油支出有两条返红包（20 与 30）
- **WHEN** 打开原支出详情页
- **THEN** 「返红包记录」按时间列出两条，MUST NOT 只显示 `LIMIT 1` 的一条


### Requirement: 编辑派生流水 MUST 原样保留全部关联列

编辑态保存 SHALL 以 `recordDao.byId(editingId)` 取回原 `RecordEntity`，
再基于 `existing.copy(可编辑字段…)` 生成写回实体；系统 MUST NOT 在编辑分支
全新构造 `RecordEntity(...)`。以下 8 列 SHALL 由原实体原样带入、逐列不变：

`linkedRecordId`、`currencyCode`、`costCents`、`costRecordId`、
`costCategoryId`、`costRootCategoryId`、`paymentGroupId`、`giftRecordId`。

系统 SHALL 提供纯 JVM `EditorEntityMerge.applyEditable(existing, patch)`，
`EditablePatch` MUST NOT 含上述 8 列。新建态 SHALL 仍走 `RecordEntity(...)`
构造；`Repository.updateRecord` / `withResolvedRoot` / `setRecordTags` /
分期计划原地更新 SHALL 全部零改动。
`EditorState` MUST NOT 新增 8 列关联字段做逐个回填。

系统 MUST NOT 自动恢复已丢失的关联，MUST NOT 按时间或金额相似度猜测原流水。

**理由**：`RecordEditorViewModel.save()` 编辑态只传 18/25 字段，
`recordDao.update` 是全字段覆盖写回，导致退款 / 中奖返款 / 权益抵扣 /
返红包 / 非 CNY 流水在「只改分类或时间」后关联整行变 null。
其中 `costCents` 丢失会让 `costTotalsForCurrency` 的
`costCents IS NOT NULL` 聚合漏掉该行、`CostNet` 统计漂移；
`linkedRecordId` 丢失让 `settlementTotalFor` 累计归零、退款限额可被绕过。
第 128 批已修过同型问题（当时只补 `importSource` / `sourceId`），
把 8 列逐个塞进 `EditorState` 需改三处、正是漏因，故用 `existing.copy()`
单一出口；已丢关联无可靠线索，猜值违反「账要算得准」。

#### Scenario: 改返红包流水的分类与时间

- **GIVEN** 一条 `INCOME` 带 `giftRecordId = 42`，从支出详情页发起的返红包
- **WHEN** 进「编辑流水」只改分类与时间并保存
- **THEN** `giftRecordId` 仍为 42，详情页「关联记录」与原支出页
      「返红包记录」都仍可点回原支出
- **AND** 金额、到账账户、对方 / 描述 / 备注 / 标签按编辑结果更新

#### Scenario: 退款与中奖返款不串台、统计不漂移

- **GIVEN** 一条 SETTLEMENT 带 `linkedRecordId = 7`，
      一条中奖返款 INCOME 带 `costCents = 1000` 与成本分类快照
- **WHEN** 分别只改分类并保存
- **THEN** 原支出页「已退累计 / 剩余可报」不变、累计限额仍生效；
      中奖返款四列不变，`CostNet.incomeDisplay` 与该笔统计结果不变，
      `prizeReturnFor` 仍能查到该行
- **AND** 原支出详情页 MUST NOT 出现「返红包记录」

#### Scenario: 币种与同组两条

- **GIVEN** 一条 HKD 流水、两条共享 `paymentGroupId` 的权益抵扣 EXPENSE
- **WHEN** 分别编辑保存
- **THEN** `currencyCode` 仍为 HKD、同组两条仍能合成详情页三段展示

#### Scenario: 编辑分支不再全新构造

- **GIVEN** `RecordEditorViewModel.save()` 的 `editingId != null` 分支
- **WHEN** 跑 `check_editor_preserves_links.py`
- **THEN** 正面锚点命中 `EditorEntityMerge.applyEditable`，
      反面锚点「编辑分支残留 `val entity = RecordEntity(`」不命中
