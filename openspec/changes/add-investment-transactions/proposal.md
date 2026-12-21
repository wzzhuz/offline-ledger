# 投资类交易与形态账户：本金不虚高、损益可查看

> change-id：`add-investment-transactions`
> 阶段 0 对齐：2026-12-21（六项决策点收口，使用者「确认」）
> 状态：**四件套待过目**。业务代码一行未动；未归档、未推远端、未出包。
> 批次顺延：第 186 批（v0.2.165）。

## 为什么改

从中行导入的历史流水把「本金往返」写成了普通 `EXPENSE` / `INCOME`：
`BocStatementCodec` 用余额链 diff 判方向、只产出两种 type，`importBocStatement` 硬校验
「只支持 EXPENSE / INCOME」并写死 `excludeFromStats = false`，而唯一统计口径
`StatRules.SQL_STAT_RELEVANT = "type IN ('EXPENSE', 'INCOME') AND excludeFromStats = 0"`
正好按这两个 type 收数 → 收入与支出双虚高。余额、期初、净资产其实逐分正确，
**这是口径问题，不是算错账**。

三类真实场景：

1. **借款给他人 / 收到还款**：对方是自然人，一进一出两条流水。
2. **中行「定期一本通」**：购买与到期本息转出各一笔，实际收入只应是利息；一本通是
   虚拟卡、中行 App 导不出它的流水，活期侧两笔挂在同一账户上，现有
   `BocTransferMatcher` 的「两笔都在库 + 不同账户 + 日期差 ≤1 天」四条件永不满足。
3. **购买股票**：App 内已建股票账户，与银行卡之间记 `TRANSFER`；清仓全部转回时
   收益 / 损失没有落点（TRANSFER 对净资产 `SUM(balance)` 贡献恒为 0）。

上一轮给出的「把银行一笔拆成本金 + 利息两笔」方案，使用者明确判定
**拆分两笔不好用、对账不方便**，本 change 整条废止，改用「银行 N 笔 = 账本 N 笔」的
单列快照方案：新增 `INVESTMENT` 交易类型与 `principalCents` 本金列，
`amountCents` 仍填银行实际发生额，两者之差即已实现损益，由余额引擎派生，不拆行、
不补流水、不标不计入。

## 对齐结论（阶段 0）

| # | 项 | 结论 |
|---|---|---|
| ① | 要解决什么 | 三类本金往返造成收支双虚高；要在**不拆行、不补流水、银行 N 笔 = 账本 N 笔**前提下让报表只反映真实收支，体现已实现盈亏，并提供「含 / 不含投资损益」两种查看方式 |
| ② | 改什么 / 不改什么 | 见下「范围」两节 |
| ③ | 关键约束 | 改表（DB 17→18）且 `Migrations.ALL` 仍空 → **卸载重装、装前先导出加密备份**；本金恒正、损益只派生不落库；两处余额算法 MUST 同步 + 单测；投资账户 `initialBalanceCents = 0`、同币种；切换整屏同源且导出跟随；零新增依赖 / 权限 / 网络；可撤销可重跑；新写方法登记 `WRITE_METHODS`，静态契约与当期活跃白名单同批同步；`add-boc-statement-import` 仍活跃且 §11.2 组级确认留白 |
| ④ | 验收标准 | 见下「验收标准」，逐条可测 |
| ⑤ | 被否决的方案及原因 | 结论：拆两笔、补造对手记录 / 形态账户例外、两套独立 SQL 口径、别名表做账户映射、用证券号码认券商结算卡等均不作为实施路径；逐条理由见 `design.md`「考虑过的其他方案」 |

### 六项决策点收口（使用者 2026-12-21）

| # | 决策点 | 结论 |
|---|---|---|
| 1 | 双统计口径 | **提供**，按「一套真相 + 统计页整屏切换」，默认不含、不跨启动记忆、净资产不受影响；否决两套独立 SQL |
| 2 | 投资行识别 | 按推荐，并按第 6 点增强为「结算尾 4 + 证券关键词」双证据 |
| 3 | 本金建议 | 按推荐：到期 / 清仓行默认取投资账户当前 `balanceCents`，预览可改 |
| 4 | 场景① 借款 | 按推荐：保持「标不计入 + 台账标签」，不纳入 INVESTMENT |
| 5 | change 归属 | 按推荐：新开 `add-investment-transactions` |
| 6 | 股票账户识别 | 新增 `settlementTail4`，不再用证券号码 `cardLast4` 匹配 |

### 范围：改什么

- 新增 `RecordType.INVESTMENT`；`RecordEntity` / `TrashEntryEntity` 加 `principalCents: Long?`。
- `AccountEntity` 加 `settlementTail4: String?`（券商结算卡尾 4，可逗号分隔多个），
  仅 `INVESTMENT` 账户使用；账户类型**不加新值**，复用既有 `AccountType.INVESTMENT`。
- 余额算法两处同步：`RecordDao.aggregateAccountDeltas` 与 `LedgerEngine.deltasFrom`
  各加一支 INVESTMENT 规则：`from −principalCents`、`to +amountCents`；
  `gainCents = amountCents − principalCents` 只派生不落库。
- 新增**独立只读聚合出口**（按账户 / 年月 / 币种分组的 `SUM(amountCents − principalCents)`），
  供统计页「投资损益」、详情页「本金 / 已实现损益」、账户详情「累计收益」使用。
- 统计页加「含投资损益」整屏切换：顶部大数字、趋势双线、日均、排行分母、分类占比、
  明细概览、导出**全部按同一参数派生**并标注「含投资损益」；默认不含、不跨启动记忆；
  净资产与账户余额永不受切换影响。
- 中行导入链路：`settlementTail4` + 证券关键词双证据识别投资行；预览逐行可改 / 可取消，
  给「银行金额 / 本金 / 派生损益」三列汇总；`Δ_R` 修订为「按目标账户的净变动求和」；
  单事务写 `INVESTMENT` 行并带 `principalCents`。
- 记一笔 / 编辑页支持投资类型与本金输入；明细行、详情页、账户编辑页按新字段渲染与维护。
- DB 18 + `BackupSchema` 升版 + 全量 CSV 表头加列 + 旧备份 / 旧 CSV 缺列兼容。
- 静态契约、当期活跃白名单、版本契约、`WRITE_METHODS` 同步；纯 JVM 单测覆盖三类验算。

### 范围：不改什么（硬边界）

- `StatRules.SQL_STAT_RELEVANT` 底层一行不动；`B₀ = B − Δ_R` 公式、`D₀`、三道自检
  （余额链 / 逐页借贷汇总 / 起点反推）、幂等键 `BOC|<cardLast4>|YYYYMMDDHHmmss|<amountCents>|<balanceCents>|<交易名称>`、
  单事务与末尾 `rebuildAllBalancesInternal()`、`records ∪ trash` 去重全部零改动。
- `SettlementNet` / `CostNet` / `ChartData` / 既有 12 条收支聚合 SQL / 6 条 SETTLEMENT 聚合 SQL 零改动；
  `deduction` 口径不参与投资损益。
- 4 Tab 骨架、主导航、`counterparty` 不建账户、`CounterpartyAliasEntity` 别名表零记录、
  `BocTransferMatcher` 四条件与「不补造对手记录」红线零改动。
- 不引入 `INTERNET`、云同步、账号体系、埋点、崩溃上报、远程配置；**不新增 Gradle 依赖 / 权限**；
  不新增 `RecordType` 之外的枚举、不新增表、不新增持仓 / 成本基准表、不记浮盈。
- App 不读加密 PDF、不接收查看密码；不生成 `BalanceAdjustment`、不写虚拟支出、
  不直接写 `balanceCents`；不做借款对方的账户化，不做存量补正。

## 验收标准（可测）

1. 买定期 50000 / 到期 50500：账本**恰好 2 行**，默认口径收入 0、支出 0、净资产 +500、
   一本通账户余额 0、损益维度 +500；切「含投资损益」→ 收入 +500 且大数字 / 趋势 /
   分类 / 导出同值。
2. 股票投入 100000 / 清仓 108000：净资产 +8000、股票账户余额 0、损益 +8000；
   反向清仓 92000 → 净资产 −8000、股票账户 0、损益 −8000。
3. 结算尾 4 命中 → 自动标记投资行；仅关键词命中或同一尾 4 绑多个投资账户 → 只进预览人工确认，
   MUST NOT 自动挑、MUST NOT 整批拒。
4. `B₀` / `D₀` 与三道自检对含投资行的文件全绿；重复导入 0 写入；事务中途失败整体回滚。
5. 加密备份与全量 CSV 往返不丢 `principalCents` / `settlementTail4`；旧备份导入零回归。
6. 「含 / 不含」切换整屏同源、导出跟随、标题标注；净资产与账户余额两态逐分相同；
   重启后默认回「不含」。
7. 两处余额算法单测等价；新写方法在 `WRITE_METHODS` 内；静态契约与活跃白名单同批推送
   不出现中间态假红。

## 装包口径与风险

DB 18 且稳定版前 `Migrations.ALL` 仍空 → **覆盖安装会开库失败，MUST 卸载重装**，
装前先导出加密备份，Release body MUST 写明。旧备份不含 INVESTMENT 流水与两列，
投资账需在装包后重录；旧备份 / 旧 CSV 缺列按空兼容，其余历史流水零回归。
`project.md` 明写「任何阶段 MUST NOT 以会破坏升级 / 要写 Migration / 旧备份读不了为由
否决数据结构调整」，故改表不违反铁律；但仍落在「账要算得准」「记账不能变慢」的约束内。

沙盒无 Android SDK / Gradle / Java 编译器，实现只能推源码到 GitHub 走 Actions 在线编译；
CI 全绿 MUST NOT 替代真机观感与性能验证，真机未验项留白由 `docs/真机验收待确认清单.md` 继承。

## 流程归属

本 change 为**新开**，不并入仍活跃的 `add-boc-statement-import`：后者零改表、
§11.2 真机组级确认留白、且 design.md ⑨ 已否过「混在一起会让归档与发版边界糊掉」；
本 change 是新功能 + 破坏性改表 + 架构调整，独立四件套、独立发版边界。
