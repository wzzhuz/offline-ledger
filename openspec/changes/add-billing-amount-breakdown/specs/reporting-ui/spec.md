# Delta for reporting-ui

## ADDED Requirements

### Requirement: 账单周期金额构成只读分解（第 172 批）

账单周期某期逐笔页 SHALL 在顶部提供可展开的「金额构成」诊断卡，把卡片
`¥X` 摊开为只读分解行：支出实付合计、收入·退款合计、分期摊入、其它非转账类型、
被剔除的分期全额 EXPENSE、被排除的还款 TRANSFER（仅诊断、不进金额）、
日切临界笔、`excludeFromStats` 笔数与币种标签构成。各分解行 SHALL 可点开查看
对应流水 id 列表，MUST 复用 `BillingHistoryViewModel.load()` 既有的
`detailIds` 精筛集合与 `recordRowsByIds(ids)` 按 id 取行，MUST NOT 全表加载、
MUST NOT 按 `yearMonth BETWEEN` 重算区间。分解各行加总 SHALL 恒等于
`BillingHistoryRow.amountCents`，各子项 id 集合 SHALL 互不重叠、并集 SHALL 等于
当期命中集。本条 MUST NOT 改动 `sumOf { amountCents } + 分期摊入` 的金额口径、
24 期历史账单卡片、公共 `RecordListRowCard` / `RecordListRow`、分页与明细 Tab。

**理由**：银行「本期应还」是账户结算量，App `¥X` 是本期消费流水的单向合计，
逐笔不缺却合不上是口径差而非数据缺失；只给一个压扁的数字会让使用者手工一笔笔加总，
分解只读可核对且不污染任何真相源。

#### Scenario: 分解恒等式与子项集合

- **GIVEN** 某期账单含支出、退款、分期摊入、还款转账与日切临界笔
- **WHEN** 展开「金额构成」诊断卡并点开任一分解行
- **THEN** 各分解行加总等于卡片 `¥X`，各子项 id 集合互不重叠且并集等于该期 `detailIds`
- **AND** 还款 TRANSFER 行仅作诊断展示，不进入任何金额合计

#### Scenario: 已结清分期不凭空消失

- **GIVEN** 某账户存在已结清的分期计划，其全额 EXPENSE 仍被 `excludedRecordIds` 剔除
- **WHEN** 展开该期「金额构成」
- **THEN** 被剔除的全额 EXPENSE 以独立行显式标注「已结清，不摊入」
- **AND** 该行 MUST NOT 计入 `¥X`，也不改动 `excludedRecordIds` 既有行为

#### Scenario: 区间口径不被重算

- **GIVEN** 该期启用了日切小时、规则时间线或过渡期区间覆盖
- **WHEN** 诊断卡取子项 id 列表
- **THEN** 集合仍来自 `period.contains` 精筛后的 `detailIds`
- **AND** MUST NOT 出现按自然月 / `yearMonth BETWEEN` 重新筛选的路径

---

### Requirement: 银行本期应还额差额归因（第 172 批，只读）

系统 SHALL 允许在账单周期逐笔页填入银行「本期应还金额」，并只读展示
Δ = 银行应还额 − 卡片 `¥X` 与成因候选列表。归因器 SHALL 为纯 JVM 实现，
置于 `core/billing/`，MUST 复用分解结果做算术与形态匹配，MUST NOT 引入新依赖、
MUST NOT 全表加载。候选 SHALL 覆盖：退款方向（App 正加、银行冲减）、分期摊入 /
已结清剔除、实付 vs 原价（`discountCents`）、日切归期、还款与上期结转（TRANSFER）、
银行侧利息 / 年费 / 手续费 / 上期应还结转、规则时间线段填错、多币种标签提示。
候选措辞 MUST 用「可能」，首屏 SHALL 明说「本页只读，不改账本；银行应还额与
账单周期消费合计不是同一个量」。系统 MUST NOT 声称两者应相等，MUST NOT 自动改账、
MUST NOT 生成 `BalanceAdjustment`、MUST NOT 写虚拟支出、MUST NOT 改 `balanceCents` 缓存、
MUST NOT 改动全局统计与唯一统计口径。

**理由**：两个量本来恒不必相等，归因的目的是把差额落到可核对的层，而不是把 App 口径
改成银行结算口径；任何自动写回都会引入第二套真相源并违反「账要算得准」。

#### Scenario: 填入银行数字后账本零写入

- **GIVEN** 某期逐笔页已展开「金额构成」
- **WHEN** 填入银行本期应还额并查看 Δ 与候选成因
- **THEN** 只读展示 Δ 与各候选对应的分解行及量级
- **AND** Room / `LedgerPrefs` / 备份 DTO / CSV 全部零写入，余额与统计零改动

#### Scenario: Δ 形态对应候选

- **GIVEN** 差额约等于退款合计的 2 倍量级、或约等于分期摊入、或约等于 `discountCents` 之和、
  或约等于日切临界笔金额
- **WHEN** 生成成因候选
- **THEN** 对应候选排在前列并指向相应分解行，措辞为「可能」
- **AND** MUST NOT 把候选写成确定结论或自动修正动作

#### Scenario: 文案区分两个「账单金额」

- **GIVEN** 诊断卡与输入区同时出现银行「本期应还金额」
- **WHEN** 阅读页面文案
- **THEN** MUST NOT 用第 129 批术语「账单金额（原价）」指代银行数字
- **AND** 明说本页只读、两个量不是同一个量

---

### Requirement: 银行应还额输入不落盘（第 172 批）

银行本期应还额 SHALL 仅作为逐笔页内的临时 `remember` 状态存在，MUST NOT 写入
`LedgerPrefs`、Room、备份 DTO、CSV 或任何持久化介质，退出页面后 SHALL 不残留。
它 SHALL NOT 参与余额重算、统计聚合、备份往返与去重键。本条 MUST NOT 改动
`LedgerPrefs` 的 SharedPreferences 语义、备份信封四项头部与 `BackupPayload` 格式。

**理由**：诊断输入不是账本真相源。持久化会跨设备丢、还多一份真相（活文档 §7.98），
且 `LedgerPrefs` 不进备份 DTO，落盘反而造成「有值但导入后没值」的错觉。

#### Scenario: 退出页面输入不残留

- **GIVEN** 已填入银行本期应还额
- **WHEN** 退出逐笔页后重新进入该期
- **THEN** 输入为空，Δ 与候选不显示
- **AND** 账本数据与备份内容一字未动
