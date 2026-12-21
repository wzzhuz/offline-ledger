# Delta for ledger-transactions

## MODIFIED Requirements

### Requirement: 全局唯一统计口径

系统 SHALL 定义唯一统计口径 `isStatRelevant = type IN ('EXPENSE', 'INCOME') AND excludeFromStats = 0`，报表、导出、明细概览 MUST 共用该出口（实现为 `StatRules.SQL_STAT_RELEVANT`）。删除流水 SHALL 通过移入 `trash` 表生效，主表 MUST NOT 含 `isDeleted` 字段，因此口径 MUST NOT 包含 `isDeleted = 0`。`TRANSFER`、`SETTLEMENT` 与第 186 批新增的 `INVESTMENT` 因 `type` 不符被排除；余额校准记录存放于独立的 `balance_adjustments` 表，根本不在 `records` 中，天然不计入收支统计。「含投资损益」视图 SHALL 是**展示层派生**：由独立只读聚合出口给出 `gainCents` 并在统计页整屏切换，MUST NOT 新增第二套收支统计 SQL、MUST NOT 改写本常量、MUST NOT 把 `INVESTMENT` 加进 `type IN (...)`。

#### Scenario: 年报不混入转账、校准与已删除流水
- **GIVEN** 账本含 1 笔转账、1 笔余额校准、1 笔不计入收支的垫付，另有 1 笔已移入 trash 的支出
- **WHEN** 生成年度报表
- **THEN** 四者均不出现在收入 / 支出 / 分类占比中
- **AND** 明细页与导出结果口径一致

#### Scenario: 主表无软删除列
- **GIVEN** 查看 `records` 表结构
- **WHEN** 检查字段列表
- **THEN** 不含 `isDeleted`
- **AND** 任何聚合查询都不需要 `WHERE isDeleted = 0`

#### Scenario: 投资流水不进口径且切换不新增 SQL
- **GIVEN** 账本含 2 笔 `INVESTMENT`（买定期 50000 / 到期 50500）
- **WHEN** 分别以「不含」「含投资损益」两态生成年度报表
- **THEN** 底层始终只有一条 `SQL_STAT_RELEVANT`；不含态收入 0、支出 0，含态由展示层派生收入 500
- **AND** 净资产两态均为 +500，逐分相同

**理由**：铁律 2 要求全局唯一统计口径；第 148 批已踩过「同一屏总支出 500 / 净支出 30 / 结余 −500」。`SettlementNet` / `CostNet` 是「展示层派生、单一真相」的现成先例，沿用同一形态可同时满足「不虚高」与「方便查看两种口径」。

## ADDED Requirements

### Requirement: INVESTMENT 交易类型与本金列

`RecordType` SHALL 增加 `INVESTMENT`（枚举按名字符串落库，加值不改列定义）。`RecordEntity` 与 `TrashEntryEntity` SHALL 各增 `principalCents: Long?`，语义为**本金快照、恒正 Long 分**；`null` SHALL 视为等于 `amountCents`（`gain = 0`，兼容旧数据），删除移入回收站与恢复 MUST 原样保留该列。`amountCents` SHALL 恒为银行那笔实际发生额，`gainCents = amountCents − principalCents` 为**已实现损益，只派生不落库**，MUST NOT 为它新增金额列或允许负金额落库。银行 N 笔流水 SHALL 对应账本 N 笔，MUST NOT 拆成「本金 + 利息 / 损益」两条、MUST NOT 补造对手侧记录、MUST NOT 生成 `BalanceAdjustment` 或虚拟支出。

#### Scenario: 本息合并一笔不拆行
- **GIVEN** 中行到期入账 50500 元（本金 50000 + 利息 500）
- **WHEN** 导入并确认
- **THEN** 账本恰好新增 1 条 `INVESTMENT`，`amountCents = 5050000`、`principalCents = 5000000`
- **AND** 派生 `gainCents = 50000` 分，明细与银行逐笔金额对齐

#### Scenario: 本金列随回收站往返
- **GIVEN** 一条带 `principalCents` 的 `INVESTMENT` 流水
- **WHEN** 删除再从回收站恢复
- **THEN** `principalCents` 与删除前一致，余额重算结果与删除前一致

#### Scenario: 旧数据缺列
- **GIVEN** 旧备份导入的一条无 `principalCents` 的流水
- **WHEN** 重算余额与生成损益聚合
- **THEN** 按 `principalCents = amountCents` 处理，`gainCents = 0`，历史流水零回归

**理由**：银行一笔 = 账本一笔是使用者对账便利的硬要求；损益若落一行就得拆行（已被否决），若落一列就得让它进 `SUM(balance)` 以外的第二套算法。放在派生层是唯一同时满足「逐笔对齐」「不拆行」「不虚高」「能看盈亏」的点。

### Requirement: INVESTMENT 余额联动两处等价

`INVESTMENT` 流水 SHALL 以「`fromAccountId` 扣 `principalCents`、`toAccountId` 加 `amountCents`」参与账户余额，净资产变动 SHALL 恰为 `+gainCents`。`RecordDao.aggregateAccountDeltas` 与 `LedgerEngine.deltasFrom` SHALL 同步该规则并 MUST 由单测锁死等价，MUST NOT 只改一处。`rebuildAllBalancesInternal()` SHALL 仍是余额唯一权威写入路径；`EXPENSE / INCOME / TRANSFER / SETTLEMENT` 的净变动规则 SHALL 零改动，`SettlementNet` / `CostNet` / `ChartData` / 既有 12 条收支聚合 SQL MUST NOT 改动。投资账户 `balanceCents` SHALL 恒等于当前投入本金，MUST NOT 新增持仓表或成本基准表。

#### Scenario: 到期本息归零与净资产守恒
- **GIVEN** 一本通账户余额 5000000 分（买定期 50000 后）、活期账户期初若干
- **WHEN** 写一条 `INVESTMENT`（from=一本通、to=活期，amount=5050000、principal=5000000）
- **THEN** 一本通 −5000000 归零、活期 +5050000，净资产 +50000 分
- **AND** 两处余额算法聚合结果逐分相同

#### Scenario: 清仓亏损
- **GIVEN** 股票账户余额 10000000 分（累计投入 100000）
- **WHEN** 写一条 `INVESTMENT`（from=股票、to=银行卡，amount=9200000、principal=10000000）
- **THEN** 股票账户 −10000000 归零、银行卡 +9200000，净资产 −800000 分
- **AND** 不出现负余额账户、不补记 `EXPENSE` 流水

**理由**：引擎只按 `from/toAccountId` 累加、不按 `type` 分支；把本金与到账额分别落到两侧，收益 / 亏损自然通过两条金额不等体现，无需第三条流水或校准。

### Requirement: 投资损益独立只读聚合

系统 SHALL 新增独立只读聚合出口，按账户 / `yearMonth` / `currencyCode` 分组求 `SUM(amountCents − COALESCE(principalCents, amountCents))`，带 `type = 'INVESTMENT' AND excludeFromStats = 0` 条件，供统计页「投资损益」、详情页「本金 / 已实现损益」、账户详情「累计收益」共用。该出口 SHALL 是**新增维度**，MUST NOT 改动 `StatRules`、既有 6 条收支聚合 SQL、`SettlementNet.netExpense`、`CostNet.deduction` 或任何分类抵扣公式。损益 SHALL 只在到期 / 清仓等已实现时点出现，MUST NOT 记持有期浮盈或按市值重估。

#### Scenario: 同月两笔的损益汇总
- **GIVEN** 当月买定期 50000（principal=50000）、到期 50500（principal=50000）
- **WHEN** 查询该投资账户当月损益
- **THEN** 聚合结果为 +50000 分，两笔本金不进收入 / 支出合计
- **AND** 一级 / 二级 / 总额合计一致性校验不受影响

#### Scenario: 导出跟随切换
- **GIVEN** 统计页开关为「含投资损益」
- **WHEN** 导出当期 CSV
- **THEN** 导出口径与页面同值并在标题标注「含投资损益」
- **AND** 切回「不含」后导出不含损益，两态净资产数字相同

**理由**：类比 `VirtualBookDao` 台账只读聚合，新增维度而非第二套口径；单一出口避免各页面各自 `SUM` 造成口径漂移。

### Requirement: 中行导入投资行与按账户净变动的 Δ_R

中行导入 SHALL 支持 `INVESTMENT` 行：`BocStatementCodec.deltaCents` 与 `BocImportPlan.deltaCents` SHALL 由「收入分 − 支出分」修订为**按目标账户的净变动求和**——`INVESTMENT` 行 `to = 目标账户` 记 `+amountCents`、`from = 目标账户` 记 `−principalCents`，`EXPENSE / INCOME` 仍按原方向。`B₀ = B − Δ_R`、`D₀`、三道自检（余额链 / 逐页借贷汇总 / 起点反推）、`overlapsInitialDate`、单事务顺序与末尾重算 SHALL 全部保持守恒不变；`importBocStatement` 的硬校验 SHALL 放宽到 `INVESTMENT`，MUST NOT 拆事务、MUST NOT 直接写 `balanceCents`。`timestamp`（第 181 批）、`importSource = "BOC"`、派生 `sourceId`、幂等键、`records ∪ trash` 去重、§10 配对四条件 SHALL 零改动。

#### Scenario: 含投资行的起点自检
- **GIVEN** 一份中行流水含 1 笔买定期 50000 与 1 笔到期 50500，余为普通收支
- **WHEN** 预览并确认导入
- **THEN** `Δ_R` 含 `−5000000 + 5050000` 两笔本金口径的净变动，三道自检全绿、`B₀` 与首行反推逐分相等
- **AND** 期末账面余额与导入前逐分不变

#### Scenario: 重复导入与回滚
- **GIVEN** 同一份含投资行的文件已成功导入一次，或第 4 行账户校验失败
- **WHEN** 再次导入 / 确认导入
- **THEN** 前者 `written = 0`、期初不二次改写；后者整体回滚，期初、起算日、前 3 行流水全部未写入

**理由**：`B₀` 来自账户级 `initialBalanceCents`，与流水 type 无关；若 Δ_R 漏算投资行的本金侧，第三道起点自检必拒（保护不是缺陷）。

### Requirement: 投资账户形态约束与结算尾 4 识别

`AccountType.INVESTMENT` 账户 SHALL 满足 `initialBalanceCents = 0`，`cardLast4` SHALL 仅表示分配给使用者的**证券号码**、MUST NOT 用于识别中行流水；系统 SHALL 新增 `AccountEntity.settlementTail4: String?` 存**券商结算卡 / 客户资金账户尾 4**（可逗号分隔多个），仅 INVESTMENT 账户使用，随加密备份与全量 CSV 往返。中行投资行识别 SHALL 采用**双证据**：`settlementTail4` 命中该行 `counterparty` 数字尾 4 **且**交易名称 / 对方户名含证券关键词；仅关键词命中、同一尾 4 绑多个投资账户、或账户已归档 SHALL 只进预览人工确认，MUST NOT 自动挑、MUST NOT `firstOrNull`、MUST NOT 整批拒。`counterparty` 原文 SHALL 照常落库，MUST NOT 经 `CounterpartyNormalizer` 改写成账户映射；`CounterpartyAliasEntity` 别名表 MUST 保持零记录语义。INVESTMENT 行 SHALL 校验两账户同币种，MUST NOT 跨币种混算或汇率折算。

#### Scenario: 券商结算卡尾 4 命中
- **GIVEN** 股票账户 `cardLast4 = 证券号码尾4`、`settlementTail4 = "6222"`，中行流水对方卡号为券商结算卡尾 4 `6222` 且交易名称含「银证转账」
- **WHEN** 预览该份中行流水
- **THEN** 该行自动标记为投资行并给出目标股票账户
- **AND** MUST NOT 用 `cardLast4` 的证券号码做匹配

#### Scenario: 单证据与多绑定
- **GIVEN** 仅交易名称含「证券」但尾 4 未命中，或 `settlementTail4 = "6222"` 绑到两个投资账户
- **WHEN** 预览
- **THEN** 该行只进人工确认列表，不自动判、不整批拒；`counterparty` 原文不变、别名表零记录

#### Scenario: 本金建议来源
- **GIVEN** 投资账户当前 `balanceCents = 10000000` 分
- **WHEN** 预览一条到期 / 清仓方向的投资行
- **THEN** 本金建议默认取 10000000 分，购买行默认取 `amountCents`，两者均可改且给出派生损益

**理由**：中行银证转账的对方是券商在银行开的结算卡，与分配给使用者的证券号码不是同一个数；上轮按 `cardLast4` 命中必然失败。`counterparty` 是流水级自由文本标签（收款方 Requirement 明写 MUST NOT 建成账户），故账户关联只能靠独立字段。
