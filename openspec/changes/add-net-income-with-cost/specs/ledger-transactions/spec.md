# Delta for ledger-transactions

## ADDED Requirements

### Requirement: 带成本净结果以两条银行对齐流水落库

系统 SHALL 提供单一写方法 `insertNetIncomeWithCost`，在单个 `db.withTransaction` 内
写入**恰好两条**流水，且末尾 MUST 调用 `rebuildAllBalancesInternal()`：

1. 成本支出 `EXPENSE`：`amountCents = 成本`、`fromAccountId = 付款账户 B`、
   `timestamp = 成本时间 t1`、`excludeFromStats = true`、分类 = 成本分类
2. 到账收入 `INCOME`：`amountCents = 到账`、`toAccountId = 收款账户 A`、
   `timestamp = 到账时间 t2`、`costCents = 成本`、`costRecordId = 第 1 条 id`、
   `costCategoryId` / `costRootCategoryId` = 成本分类，分类字段本身 = 收入分类

两条流水的账户、金额、时间 MUST 与银行流水逐笔一致。
系统 MUST NOT 生成 `SETTLEMENT` / `TRANSFER` 或任何第三条流水。
净支出 SHALL 是统计派生值，MUST NOT 额外插入一条虚拟支出流水。
该写方法 SHALL 登记进 `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`。

#### Scenario: 10 元成本、30 元到账、双账户双时间

- **GIVEN** 付款账户 B、收款账户 A 同为 CNY，成本时间 t1 与到账时间 t2 不同
- **WHEN** 以「成本 10.00 / 到账 30.00」保存一笔本金回收
- **THEN** 明细恰好出现 2 条流水：t1 / B / 10.00 / 支出、t2 / A / 30.00 / 收入
- **AND** `B −10.00`、`A +30.00`，净资产 `+20.00`
- **AND** 交易末尾执行余额重算，无第三条流水

#### Scenario: 零收入（中奖 10 元）

- **GIVEN** 付款账户 B、收款账户 A 不同
- **WHEN** 以「成本 10.00 / 到账 10.00」保存
- **THEN** 仍生成 2 条真实流水，`B −10.00`、`A +10.00`，净资产 `0`
- **AND** 净收入为 0 且保存成功，MUST NOT 被当作非法输入拒绝

#### Scenario: 净亏损（中奖 5 元）

- **GIVEN** 付款账户 B、收款账户 A 不同
- **WHEN** 以「成本 10.00 / 到账 5.00」保存
- **THEN** 仍生成 2 条真实流水，`B −10.00`、`A +5.00`，净资产 `−5.00`
- **AND** 统计派生净支出 5.00，MUST NOT 新增第三条流水
- **AND** 保存成功，MUST NOT 因「到账 < 成本」被拒绝

#### Scenario: 事务中途失败

- **GIVEN** 第 2 条流水写入时校验失败
- **WHEN** 事务回滚
- **THEN** 两条流水都不落库
- **AND** 两账户余额与保存前完全一致

**理由**：银行只有两条流水，账本多一条就逐笔对不上。第 147/148 批的 SETTLEMENT
适合「银行确有扣款与退款两笔」的报销场景，本场景套用会在 A 账上凭空多出本金回收流水。
「不计入收支」是既有能力：明细可见、余额照算、报表摘出，不需要新机制。

---

### Requirement: 本金回收由 INCOME 行自描述且不复用 linkedRecordId

`records` 与 `trash` SHALL 各增可空列：

- `costCents`：单位分，仅 INCOME 可非空，恒正；可大于、等于或小于 `amountCents`
- `costRecordId`：仅 INCOME 可非空，指向成本 EXPENSE 行 id，不参与金额运算
- `costCategoryId`：仅 INCOME 可非空，复制成本 EXPENSE 分类 id，用于净支出归类
- `costRootCategoryId`：仅 INCOME 可非空，复制成本 EXPENSE 一级分类，用于按大类统计净支出

`costCents` SHALL 是统计抵扣额的唯一真相源；`costRecordId` SHALL 只用于详情页溯源，
MUST NOT 参与任何金额运算；`costCategoryId` / `costRootCategoryId` SHALL 只用于净支出归类，
MUST NOT 参与账户余额。`linkedRecordId` SHALL 保持「SETTLEMENT 指向被冲减的原支出」单一语义，
系统 MUST NOT 用它表达成本配对，MUST NOT 通过 JOIN 反推抵扣额或分类。

#### Scenario: 字段语义隔离

- **GIVEN** 一笔带 `costRecordId` 的 INCOME 与它指向的成本 EXPENSE
- **WHEN** 打开成本 EXPENSE 的只读详情页并执行 `settlementTotalFor`
- **THEN** 「已退累计」为 0、「退款记录」为空
- **AND** `linkedRecordId` 未被写入，SETTLEMENT 链路零回归

#### Scenario: 成本与分类单表可得

- **GIVEN** 一批 INCOME 流水，部分带 `costCents`
- **WHEN** 聚合本月成本、成本类收入毛额与净支出分类
- **THEN** 由 `SUM(costCents)` / `SUM(amountCents)` / `costCategoryId` 在同一张表得到
- **AND** 不 JOIN `records` 自身、不按关联行的 type 猜测语义

**理由**：踩坑清单 §3.4 记录过「一个字段同时表达两种含义」导致全表串味。
`linkedRecordId` 现有方向是 SETTLEMENT → 原支出、金额是冲减额；
成本配对是 INCOME → 支出、金额是本金，方向相反、含义不同。
金额、配对、分类自包含也延续项目「流水冗余字段换查询简单」的既有原则。

---

### Requirement: 成本支出沿用「不计入收支」既有能力

成本 `EXPENSE` SHALL 设 `excludeFromStats = true`，MUST 仍在明细列表可见、
可改、可删、可从回收站恢复，且 MUST 照常参与账户余额联动；
系统 MUST NOT 为它新增统计开关或独立标记。

#### Scenario: 明细可见但不进报表

- **GIVEN** 一笔成本 10.00 的支出已设 `excludeFromStats = true`
- **WHEN** 查看明细页与本月统计
- **THEN** 明细页能找到该笔并进入编辑
- **AND** 本月支出合计不直接含 10.00；若净结果为亏损，仅按派生净支出计入

**理由**：`AppFacts.MECHANISMS` 已把该语义写死为
「只从收支报表 / 预算 / 趋势里摘出去，账户余额照算」。
复用它可零改 `StatRules.SQL_STAT_RELEVANT` 与既有 6 条收支聚合 SQL。
spec MUST 留此理由，防止将来被当成 bug 改回计入。

---

### Requirement: 到账与成本独立合法且净结果可正零负

系统 SHALL 校验 `成本 > 0` 与 `到账 > 0`，MUST NOT 校验 `到账 >= 成本`。
净结果 SHALL 由 `到账 − 成本` 派生：正值 SHALL 显示为净收入，零值 SHALL 显示为零收入，
负值 SHALL 显示为净支出 `成本 − 到账`。
两账户币种不一致时 MUST 拒绝且账本不变。
系统 MUST NOT 让使用者手填净收入或净支出。

#### Scenario: 零收入放行

- **GIVEN** 成本 10.00、到账 10.00
- **WHEN** 保存
- **THEN** 保存成功、净结果为 0、生成 2 条真实流水

#### Scenario: 净亏损放行

- **GIVEN** 成本 10.00、到账 5.00
- **WHEN** 保存
- **THEN** 保存成功、生成 2 条真实流水
- **AND** 统计显示净支出 5.00，MUST NOT 返回「到账需不小于成本」

#### Scenario: 非法金额被拒

- **GIVEN** 成本或到账为 0 / 负数
- **WHEN** 保存
- **THEN** 拒绝写入且不写库
- **AND** 两账户余额不变

#### Scenario: 跨币种被拒

- **GIVEN** 付款账户为 CNY、收款账户为 HKD
- **WHEN** 保存或绕过 UI 直接传账户 id
- **THEN** 拒绝写入、账本零变化

**理由**：使用者明确补充「支出 10 元，中奖 5 元，2 笔流水，实际支出 5 元」，
所以到账 < 成本是合法业务，不是错误输入。金额恒正仍是项目金额铁律，
故只拒绝 0 / 负数，不拒绝净亏损。同币种校验沿用 `recordSettlement` 既有口径。
