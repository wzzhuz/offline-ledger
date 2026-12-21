# 设计：投资类交易与形态账户（第 186 批 / DB 18）

## 1. 数据模型

### 1.1 三处字段

| 位置 | 新增 | 语义 |
|---|---|---|
| `RecordType` | `INVESTMENT` | 枚举按名字符串落库（`Converters`），**加值不改列定义**，与第 6 批加 `SETTLEMENT` 同款 |
| `RecordEntity` / `TrashEntryEntity` | `principalCents: Long? = null` | 本金快照，恒正 Long 分；null = 旧数据，视为等于 `amountCents`（gain = 0）。删→回收站恢复不丢 |
| `AccountEntity` | `settlementTail4: String? = null` | 券商结算卡 / 客户资金账户尾 4，可逗号分隔多个；**仅 `AccountType.INVESTMENT` 使用**，随加密备份与全量 CSV 往返 |

**账户类型不加新值**：`AccountType` 已含 `INVESTMENT`（第 6 批四类之一，displayName「投资理财」），
净资产只按 `includeInTotal` 汇总、不按 type 分支。本批只给它补语义与约束：
`initialBalanceCents = 0`、`cardLast4` 仍是分配给使用者的**证券号码**（不参与识别）、
账单周期 6 列仅 `LIABILITY` 使用。

### 1.2 三个量

```
amountCents    = 银行那笔实际发生额（恒正，对账基准，与 BOC 逐分对齐）
principalCents = 本金快照（恒正）
gainCents      = amountCents - principalCents    # 已实现损益，只派生不落库，可正可负
```

`gainCents` 不落列，沿用 `CostNet.netExpense` / `SettlementNet.netPoint` 允许负点位、
`ChartData.normalize` 把负值画 0 的先例；MUST NOT 为它新增金额列（金额恒正铁律）。

**理由**：银行一笔 = 账本一笔是使用者对账便利的硬要求；损益若落一行就得拆行，
若落一列就得让它进 `SUM(balance)` 以外的第二套算法。放在派生层是唯一同时满足
「逐笔对齐」「不拆行」「不虚高」「能看盈亏」的点。

## 2. 余额规则（唯一算法的两处等价扩展）

```
INVESTMENT 行：  fromAccountId -= principalCents
                toAccountId   += amountCents
净资产变动 = +gainCents
```

其余 `EXPENSE / INCOME / TRANSFER / SETTLEMENT` 规则零改动。改动点**只有两处**，
与第 67 批「转账手续费」的纪律一致：

1. `RecordDao.aggregateAccountDeltas`：`CASE WHEN type = 'TRANSFER' THEN feeCents ELSE 0 END`
   旁加一支 INVESTMENT，from 侧扣 `principalCents`（`COALESCE(principalCents, amountCents)` 兼容旧行），
   to 侧仍 `+amountCents`；
2. `LedgerEngine.deltasFrom`：等价纯 JVM 实现，`MUST` 同步改两处并有单测锁等价。

`rebuildAllBalancesInternal()` 仍是余额的唯一权威写入路径；`SettlementNet` / `CostNet` /
`ChartData` / 既有 12 条聚合 SQL 一行不动。

### 2.1 三类验算（银行 N 笔 = 账本 N 笔）

| 场景 | 账本一行 | 结果 |
|---|---|---|
| 买定期 50000（活期→一本通） | amount=50000, principal=50000 | 活期 −50000、一本通 +50000、净资产 0、收支 0 |
| 到期 50500（一本通→活期） | amount=50500, principal=50000 | 一本通 −50000 **归零**、活期 +50500、净资产 **+500** |
| 股票清仓 92000（股→卡，投入 100000） | amount=92000, principal=100000 | 股票账户 −100000 **归零**、卡 +92000、净资产 **−8000** |

**漂亮之处**：投资账户 `balanceCents` 恒等于「当前投入本金」（gain 不落在它身上），
资产页直接显示持仓，不需要成本基准表或持仓列。清仓盈利 108000 同理得 +8000。

## 3. 统计口径与「含 / 不含投资损益」切换

### 3.1 底层唯一

`StatRules.SQL_STAT_RELEVANT` **一行不动** → INVESTMENT 因 type 不符天然被排除，
不进收入 / 支出 / 趋势双线 / 分类占比 / 预算。新增独立只读聚合出口：

```sql
SELECT accountId, yearMonth, currencyCode,
       SUM(amountCents - COALESCE(principalCents, amountCents)) AS gainCents
  FROM records
 WHERE type = 'INVESTMENT' AND excludeFromStats = 0
 GROUP BY accountId, yearMonth, currencyCode
```

类比 `VirtualBookDao` 台账只读聚合：是**新增维度**，不是第二套收支口径。

### 3.2 展示层一个参数

统计页加一枚开关「含投资损益」，形态与已有「支出 / 收入维度」「币种」「时间粒度」切换一致：

- 关闭（默认）：全部按 `StatRules`，另给独立「投资损益」卡显示分组 gain；
- 打开：`gain > 0` 并入收入、`gain < 0` 并入支出（绝对值），由纯 JVM 派生出口统一给出；
- **整屏同源**：顶部大数字、趋势双线、日均、排行分母、分类占比、明细概览、导出
  MUST 全部按同一参数派生，并在标题标注「含投资损益」；MUST NOT 一处含一处不含；
- **净资产与账户余额永不受切换影响**（真相源仍是 `SUM(balance)`）；
- 切换态**不跨启动记忆**，默认永远回「不含」——与虚拟账本切换器同口径，
  免得半年后看数忘了开着开关。

**理由**：铁律 2「全局唯一统计口径」禁止两套 SQL 真相源；第 148 批已踩过
「同一屏总支出 500 / 净支出 30 / 结余 −500」。`SettlementNet` / `CostNet`
是「展示层派生、单一真相」的现成先例，沿用同一形态，兼顾使用者「方便查看」的诉求。

### 3.3 分类占比

INVESTMENT 行 `categoryId` / `rootCategoryId` 为 null。并入视图时归为一个显式
「投资损益」图例项，复用 `category-stats`「无分类流水在分类占比与下钻中 MUST 以 nullable 贯通」
的做法；MUST NOT 硬塞进某个二级分类，MUST NOT 新增三级分类。

## 4. 中行导入链路

### 4.1 识别增强（决策点 6）

`BocTransferMatcher.tail4()` 取「对方卡号 / 账号」最长数字串末 4 位。中行银证转账的
对方是**券商在银行开的结算卡 / 客户资金账户**，而 App 股票账户的 `cardLast4` 是
分配给使用者的**证券号码**——两者不是同一个数，上轮按 `cardLast4` 命中必然失败。

改为**双证据**，纯 JVM 常量表与 `BocCategoryHints` 同构：

1. `settlementTail4`（可多个，逗号分隔）命中该行 `counterparty` 里的数字尾 4；
2. 交易名称 / 对方户名含证券关键词（「证券」「银证」「基金」「理财」等）。

| 命中 | 行为 |
|---|---|
| 双命中且尾 4 唯一绑定一个 INVESTMENT 账户 | 预览自动标记投资行、给出目标投资账户 |
| 仅关键词命中 / 尾 4 绑到多个投资账户 / 账户已归档 | 只进预览人工确认，MUST NOT 自动挑，MUST NOT 整批拒 |
| 都不命中 | 普通 EXPENSE / INCOME，口径不变 |

`counterparty` 原文（含券商结算卡号）照常落库，**不做 normalize 改写**：
`CounterpartyAliasEntity` 是「商户全称 → 简称」语义，且第 97 批明确别名表零记录，
不拿它做账户映射（第 63 批同名两卡、`add-boc-statement-import` proposal
「同名多卡未指定尾号整批拒」的同款纪律）。

### 4.2 Δ_R 修订（必须改的一处）

`BocStatementCodec.deltaCents` 与 `BocImportPlan.deltaCents` 由「收入分 − 支出分」
改为**按目标账户的净变动求和**：INVESTMENT 行 `to = 活期` 记 `+amountCents`、
`from = 活期` 记 `−principalCents`；EXPENSE / INCOME 仍按原方向。
否则 `B₀ = B − Δ_R` 少算、第三道起点自检必拒。改完
`B₀ / D₀`、三道自检、`overlapsInitialDate` 与逐分守恒照旧。

### 4.3 预览与写入

- `BocImportPlan` 增 `investmentRowIndexes` 与每行本金建议：
  **购买行默认 = amountCents；到期 / 清仓行默认 = 该投资账户当前 `balanceCents`**
  （即当前持仓本金，决策点 3），预览只读汇总「银行金额 / 本金 / 派生损益」三列，
  逐行可改类型、改本金、取消标记；顶部给「按结算尾 4 命中 N 笔 → 投资账户 X」。
- `importBocStatement` 把「只支持 EXPENSE / INCOME」硬校验放宽到 INVESTMENT，
  按行设 `from/toAccountId`（活期 ↔ 投资账户，按余额链 diff 定向）与 `principalCents`；
  `timestamp`（第 181 批）、`sourceId`、`importSource = "BOC"`、`description`、
  `counterparty` 全沿用。
- 单事务顺序不变：改 `accounts.initialBalanceCents / initialBalanceDate` → 逐行写流水 →
  末尾一次 `rebuildAllBalancesInternal()`；MUST NOT 拆事务、MUST NOT 直接写 `balanceCents`、
  MUST NOT 生成 `BalanceAdjustment`。
- 幂等键、`records ∪ trash` 去重、§10 配对四条件、`BocTransferMatcher` 全部零改动；
  `BocTransferMatcher` 不再用于场景 ②③。

## 5. UI 改动清单

| 位置 | 改动 |
|---|---|
| `RecordEditorViewModel` / `RecordEditorDialog` | 记一笔加「投资」；`setType` / `save` 的 `when (s.type)` 分支补齐；加「本金」数字键盘输入；`from/to` 账户按「投资账户 ↔ 资金账户」校验同币种（复用 SETTLEMENT 校验写法）；`INVESTMENT` 不带 `categoryId` |
| `RecordDetailPage` / `RecordListRowCard` / `RecordRowCard` | `signedAmount` / `amountColor` / 箭头 / 类型文案补 INVESTMENT；详情页「本金 / 已实现损益」 |
| 账户编辑页 | `settlementTail4` 维护入口，仅 INVESTMENT 账户可见；`cardLast4` 仍只作证券号码显示 |
| 统计页 | 「含投资损益」整屏切换 + 独立「投资损益」卡；标题标注；不记忆 |
| 账户详情页 | 「累计收益」由独立只读聚合给出 |
| 中行导入预览 | 投资行标记、三列汇总、逐行可改 |

**形态账户例外不再需要**：一条 INVESTMENT 流水自带两个账户，不配对、不补造、不拆行，
`design.md §15.2` 的红线保持原样。

## 6. 备份 / CSV / 版本 / 装包

- `BackupSchema.CURRENT` 升版，`BackupPayload` 的 `BackupAccount` 加 `settlementTail4`、
  `BackupRecord` 加 `principalCents`；`LedgerMappers` 双向同步；旧备份缺键按 null 兼容
  （gain = 0、无结算尾 4，历史流水零回归）。
- `FullCsvCodec` 的 accounts 表头加 `settlementTail4`、records / trash 表头加
  `principalCents`；旧 CSV 缺列按空串兼容（同 16 列模板既有做法）。
- `AppDatabase.version = 18`，`Migrations.ALL` 仍 `emptyArray()`（稳定版前既定口径）；
  覆盖安装开库失败 → **MUST 卸载重装**，装前先导出加密备份，Release body 写明。
- `version_contract.py` 与 `build.gradle.kts` 升 `0.2.165`；`check_archive_state.py`
  登记当期活跃白名单。

## 7. 静态契约与白名单同批同步

- `check_boc_import.py` 的 `version = 17,` 翻转 18；`check_boc_duplicate_direction.py`
  的 `type IN ('EXPENSE', 'INCOME')` 断言补 INVESTMENT 且保持「同方向」；
- 新增 `check_investment.py` 挂 `build.yml` / `release.yml`：正面锁两列 / 新 type /
  两处余额算法等价锚点 / 整屏同源 / 默认不含不记忆 / 双证据 / 无别名表映射；
  反面锁「第二套统计 SQL」「gain 落列」「用 `cardLast4` 认结算尾 4」「拆两笔」；
- `check_transaction_annotations.py` 的 `WRITE_METHODS` 登记新写方法；
- **四件套与 `check_archive_state.py` 当期活跃白名单同批推送**，避免第 182 批出现过的
  「白名单未登记导致中间态假红」（第 183 批验证过的做法）。
- 纯 JVM 单测：`LedgerEngineTest` 锁两处等价、`BocStatementCodecTest` 锁新 Δ_R、
  `InvestmentGainTest` 锁三类验算与旧数据 null 兼容。

## 8. 真机未验（留白，组级确认由使用者给）

记一笔「投资」表单本金输入手感、统计页切换后整屏观感与标注可读性、
中行导入预览三列汇总不挤、结算尾 4 维护入口可达性、投资账户余额与资产页持仓一致、
卸载重装后加密备份恢复、覆盖安装失败提示、导出 CSV 含 / 不含两态一致性。
CI 全绿 MUST NOT 替代真机观感；未验项由 `docs/真机验收待确认清单.md` 第 186 批继承，
MUST NOT 提前勾选。

## 9. 考虑过的其他方案（对齐结论 ⑤ 流入）

| 方案 | 结论 | 原因 |
|---|---|---|
| ① 银行一笔拆成「本金 + 利息」两笔 | ❌ 否决（使用者 2026-12-21） | 拆分两笔不好用、对账不方便；本 change 硬约束是银行 N 笔 = 账本 N 笔 |
| ② 登记一本通账户 + 导流水 + 走 §10 配对 | ❌ 否决 | 一本通虚拟卡导不出流水；活期两笔同账户，`scan` 的 `to == from` 直接跳过，四条件永不满足 |
| ③ 为「期初 0 的形态账户」开配对例外、补造对手侧记录 | ❌ 否决 | 仍要求银行一笔→账本两笔；且 §15.2 红线与归档边界要改，本方案整条不需要 |
| ④ 两笔都标 `excludeFromStats = true` + 台账标签 | ⏸ 仅场景① 借款保留 | 对方是自然人、无投资账户；对 ②③ 不能体现持仓与盈亏，且要逐笔手工 |
| ⑤ 收益补一条 `INCOME` / 亏损补一条 `EXPENSE` | ❌ 否决 | 产生第三条流水，破坏逐笔对账；且要按券商差额手算 |
| ⑥ `BalanceAdjustment` 表达收益 | ❌ 否决 | 校准不进任何报表（铁律 2），语义滥用 |
| ⑦ `SETTLEMENT` / 返款四列 / 中奖返款 / 返红包模型 | ❌ 否决 | 四类关联方向语义已定义死（第 150 / 163 批），与本金搬运不符 |
| ⑧ 两套独立 SQL / 两个 DAO 口径做「含 / 不含」 | ❌ 否决（决策点 1） | 违反铁律 2「全局唯一统计口径」；易复发第 148 批「同屏两个数」 |
| ⑨ 损益直接塞进月度收入 / 支出大数字、不给切换 | ❌ 否决 | 不满足使用者「方便查看两种口径」的诉求，且要改 12 条聚合 SQL |
| ⑩ `principalCents` 换成 `gainCents` 落库列 | ❌ 否决 | gain 可负，违反「金额恒正 Long 分」；且派生量落列会制造第二真相源 |
| ⑪ 给 `AccountType` 加 `SECURITIES` / `TERM_DEPOSIT` | ❌ 否决 | 既有 `INVESTMENT` 已覆盖，净资产不按 type 分支；加值只增 UI 分支 |
| ⑫ 新建持仓 / 成本基准表 | ❌ 否决 | 投资账户 `balanceCents` 已等于当前投入本金，无需第二份状态 |
| ⑬ 持有期记浮盈 / 按市值重估 | ❌ 否决 | 本地离线无市值来源，制造虚拟流水 |
| ⑭ 用 `CounterpartyAliasEntity` 做「结算卡号→投资账户」映射 | ❌ 否决（决策点 6） | 别名表是「商户全称→简称」语义、第 97 批明确零记录；改为独立 `settlementTail4` 字段 |
| ⑮ 用投资账户 `cardLast4`（证券号码）认券商结算卡 | ❌ 否决（决策点 6） | 字段认错，中行流水里是证券公司的银行卡号，不是分配给使用者的证券号码 |
| ⑯ 单靠证券关键词自动判投资行 | ❌ 否决 | 误命中风险；改为「结算尾 4 + 关键词」双证据，单命中进人工确认 |
| ⑰ 并入仍活跃的 `add-boc-statement-import` | ❌ 否决（决策点 5） | 后者零改表、§11.2 组级确认留白；design.md ⑨ 已否过「混在一起让归档与发版边界糊掉」 |
| ⑱ 改表但注册 `Migration(17→18)` | ❌ 否决 | 稳定版前既定口径 `Migrations.ALL` 仍空、`project.md` 条件性暂缓；使用者明确接受卸载重装 |
| ⑲ 把借款对方也建成投资账户 | ❌ 否决 | 违反 `counterparty` MUST NOT 建成账户（收款方是流水级自由文本标签） |
