# 账务联动与一致性 Specification

> **第 148 批修订（旧文保留，不删除）**：1653 条「明细页顶部支出/收入/结余
> 月概览」原按毛值聚合，SETTLEMENT 不进结果、结余 = 收入 − 毛支出。
> 第 148 批改为按退款净额：`MonthOverview` 存
> `grossExpenseCents` / `settlementCents`，`expenseCents` =
> `SettlementNet.netExpense`、`balanceCents` = `SettlementNet.balance`，
> 日头按日扣退款，新增三条只读聚合（既有收支 SQL 一行不动）。
> 另：571 条生成的 SETTLEMENT 原硬编码 `excludeFromStats = false`，
> 本批 SHALL 改为继承 `original.excludeFromStats` —— 原支出勾「不计入收支」
> 时退款也被既有 `excludeFromStats = 0` 聚合过滤，结余 MUST NOT 凭空增加。
> 余额聚合 SQL / `LedgerEngine` / `rebuildAllBalancesInternal` 零改动。
> 历史数据里两者标记不一致属既有数据，本批不迁移，登记在 design。
> 旧文一字未删，以本修订说明留痕。

## Purpose

定义流水与账户余额的联动、事务边界、余额可重建性、统计口径与删除语义。目标是「任何时刻账本内部都自洽」。

---

## Requirements

### Requirement: 写操作与余额变更同处一个事务

流水的新增、编辑、删除、恢复 SHALL 与账户余额变更包裹在同一个 Room `@Transaction` 内。系统 MUST NOT 在事务外单独修改 `balance`。

#### Scenario: 事务中途失败

- **GIVEN** 插入一笔支出的过程中发生异常
- **WHEN** 事务回滚
- **THEN** 该流水未落库且账户余额未变
- **AND** 不出现「流水已记但余额未变」

**理由**：原子性是账本的最低要求。事务只保证单次操作原子，长期一致性由下一条的重建机制保证。

---

### Requirement: 余额是派生缓存而非真相源

唯一真相源 SHALL 为 `accounts.initialBalance` + 全部有效流水 + 全部 `BalanceAdjustment`。`accounts.balance` SHALL 明确降级为可重建缓存。

#### Scenario: 余额字段被篡改

- **GIVEN** 直接修改数据库使某账户 `balance` 偏离流水聚合值
- **WHEN** 冷启动触发账本自检
- **THEN** 系统检测到不一致并自动重算修复
- **AND** 写一条审计日志

#### Scenario: 用户手动校验

- **GIVEN** 用户在设置页点「校验并修复余额」
- **WHEN** 执行全量重算
- **THEN** 所有账户余额与流水聚合一致
- **AND** 展示校验结果

**理由**：只靠事务无法覆盖导入、迁移、崩溃、预置数据等场景。把余额设为缓存，等于给长期一致性加了自愈能力。

---

### Requirement: 余额可全量重算

系统 SHALL 提供唯一权威函数 `rebuildAllBalances()`，在事务内按流水对账户的 `+/- amount` 聚合、叠加校准 delta 与期初后写回 `balance`。冷启动、导入完成、任何写操作后 SHALL 调用重算或受影响账户重算。

#### Scenario: 导入后重算

- **GIVEN** 从备份全量恢复账本
- **WHEN** 导入事务完成后
- **THEN** `rebuildAllBalances()` 被执行
- **AND** 净资产与流水聚合结果一致

**理由**：一条聚合 SQL 即可完成，个人账本 5 万行在十毫秒量级，成本远低于维护双写正确性的风险。

---

### Requirement: 编辑流水先回滚旧影响

编辑流水 SHALL 消除旧记录对余额的全部影响后再应用新记录。实现 MAY 采用「写入新记录 → 全量重算」的等价简化路径。

#### Scenario: 修改金额

- **GIVEN** 把一笔 30 元支出改为 50 元
- **WHEN** 保存
- **THEN** 账户余额只再减少 20 元
- **AND** 不是减少 50 元也不是不变

#### Scenario: 修改账户与类型

- **GIVEN** 把一笔支出改为收入并换账户
- **WHEN** 保存
- **THEN** 原账户余额回滚、新账户按收入增加
- **AND** 月报分类与金额同步更新

**理由**：v1 规定「回滚旧 → 写新 → 应用新」三步，逻辑正确但分支多；直接重算更不易错，二者等价即可。

---

### Requirement: 回收站恢复重新走插入事务

恢复已删除流水 SHALL 重新执行插入事务并重算余额，MUST NOT 只翻转一个删除标记而不联动余额。

#### Scenario: 恢复支出

- **GIVEN** 回收站中恢复一笔 30 元支出
- **WHEN** 确认恢复
- **THEN** 该流水回到明细列表
- **AND** 对应账户余额重新扣减 3000 分

**理由**：「只有入口没有出口」是已记录过的真实坑：归档/删除必须配套反向操作，且反向操作要走同一套联动逻辑。

---

### Requirement: 有流水的账户与分类只能归档

系统 SHALL 对存在关联流水的账户与分类使用 `isArchived` 归档，MUST NOT 物理删除。外键 SHALL 使用 `onDelete = RESTRICT`。

#### Scenario: 删除已用账户

- **GIVEN** 用户尝试删除有 200 笔流水的微信零钱账户
- **WHEN** 提交删除
- **THEN** 系统只允许归档，账户与历史明细保持可查
- **AND** 不产生孤儿流水

**理由**：物理删除会留下孤儿流水，历史统计随之失真。归档的成本几乎为零。

---

### Requirement: 全局唯一统计口径

系统 SHALL 定义唯一统计口径 `isStatRelevant = type IN ('EXPENSE', 'INCOME') AND excludeFromStats = 0`，报表、导出、明细概览 MUST 共用该出口（实现为 `StatRules.SQL_STAT_RELEVANT`）。删除流水 SHALL 通过移入 `trash` 表生效，主表 MUST NOT 含 `isDeleted` 字段，因此口径 MUST NOT 包含 `isDeleted = 0`。`TRANSFER` 因 `type` 不符被排除；余额校准记录存放于独立的 `balance_adjustments` 表，根本不在 `records` 中，天然不计入收支统计。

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

**理由**：阶段 1 把软删除改为 trash 表后，旧的 `isDeleted = 0` 口径已无处可指；
同时校准改为独立表，`BALANCE_ADJUST` 也不再是 records 的一种 type。
若只追加新 Requirement 而不 MODIFIED 这一条，specs 会出现两条互相矛盾的要求，
正是 AGENTS.md「改完代码必须同步 spec」要防的规格腐烂。

---

### Requirement: 账本表结构与索引

系统 SHALL 建立 `accounts` / `categories` / `records` / `balance_adjustments` /
`trash` 五张表，`records` SHALL 冗余 `localDate` / `yearMonth` / `rootCategoryId`。
系统 SHALL 为 `localDate DESC,id`、`yearMonth,type`、
`rootCategoryId,categoryId,yearMonth`、`amountCents` 与账户外键建立索引。

#### Scenario: 5 万条切月查询走索引

- **GIVEN** `records` 含 5 万条流水
- **WHEN** 按月范围查询明细
- **THEN** 查询命中 `(localDate, id)` 索引
- **AND** 不对 `timestamp` 做函数运算

**理由**：行数不是瓶颈，全表扫描与函数运算导致索引失效才是。

---

### Requirement: 删除走 trash 表且主表无软删除标记

删除流水 SHALL 在事务内把记录从 `records` 移入 `trash`，
恢复 SHALL 从 `trash` 移回 `records` 并重算余额。
`records` 表 MUST NOT 包含 `isDeleted` 字段。

#### Scenario: 删除后统计不含该笔

- **GIVEN** 一笔 30 元支出被删除
- **WHEN** 生成月报
- **THEN** 该笔不出现在支出合计与分类占比中
- **AND** 无需任何 `WHERE isDeleted = 0` 条件

#### Scenario: 恢复重新联动余额

- **GIVEN** trash 中有一笔 30 元支出
- **WHEN** 用户恢复该笔
- **THEN** 该流水回到 `records`
- **AND** 对应账户余额重新扣减 3000 分

**理由**：主表永远只含有效流水，恢复天然走与 insert 相同的重算路径，
杜绝「只翻转标记却忘了联动余额」以及「漏写过滤条件让删掉的账回到年报」。

---

### Requirement: 写操作统一用 withTransaction 且末尾重算

Repository 的每个写方法 SHALL 使用 `androidx.room.withTransaction`，
并 SHALL 在事务末尾调用 `rebuildAllBalances()`。
系统 MUST NOT 依赖标在 Repository 普通方法上的 `@Transaction` 注解
（Room 只在 DAO 方法上生成事务代码）。

#### Scenario: 事务中途失败

- **GIVEN** 插入流水过程中抛出异常
- **WHEN** 事务回滚
- **THEN** 流水未落库、所有账户余额保持原值
- **AND** 不出现「流水已记但余额未变」

**理由**：写入后全量重算让 update / delete / restore 共用一条路径，
不必分别实现「回滚旧影响 + 应用新影响」两套容易写反的分支。

---

### Requirement: 余额由 SQL 聚合重建

`rebuildAllBalances()` SHALL 由一条 SQL 把流水压成每账户一行的净变动，
再叠加未撤销的校准 delta 与期初余额后写回 `balanceCents`。
系统 MUST NOT 把全部流水读入内存逐条累加。

#### Scenario: 篡改后自检修复

- **GIVEN** `accounts.balanceCents` 被直接改错
- **WHEN** 冷启动执行 `checkAndRepair()`
- **THEN** 自动重算使余额与流水聚合一致
- **AND** 写入一条审计日志记录偏差

**理由**：事务只保证单次操作原子；可重建的缓存才能覆盖导入、迁移、崩溃等长期一致性场景。

---

### Requirement: 显式迁移且 seed 覆盖升级场景

**稳定版前的版本策略（条件性暂缓）**：
使用者至今未装机、稳定版前只会使用测试数据，不存在需要保留的旧库，
覆盖升级路径 MUST NOT 作为当前验收范围。
数据结构 SHALL 可按功能需要自由调整：
允许重置 `AppDatabase version`、不再逐段追加 `Migration`、
不保证旧备份向后兼容、`BackupSchema.CURRENT` / `MIN_SUPPORTED` 可随实现调整。
已落地的三段 Migration 与备份兼容代码 SHALL 保留但冻结，
MUST NOT 作为后续阶段的验收条件，
`check_transaction_annotations.py` 的迁移/版本检查 SHALL 降级为记录性提示。
`fallbackToDestructiveMigration` 禁令在稳定版前暂缓，
但源码中出现仍 SHALL 被静态检查判失败（视为误用）。
**任何阶段 MUST NOT 以「会破坏升级 / 要写 Migration / 旧备份读不了」
为由否决数据结构调整。**
**恢复条件**：使用者明确说明「需要考虑升级迁移」时，
MUST 重新启用显式 `Migration`、备份向后兼容、
`fallbackToDestructiveMigration` 禁令，
并把「从旧版覆盖升级数据完好」加回真机验证清单。

#### Scenario: 稳定版前调整数据结构

- **GIVEN** 某阶段需要给 Entity 加字段
- **WHEN** 评审以「要写 Migration / 旧备份读不了」为由否决
- **THEN** 评审依据 `project.md`「稳定版前的版本策略」驳回该否决
- **AND** 允许直接改 Entity 并重置 version

#### Scenario: 迁移门禁降级

- **GIVEN** 有人删掉 `MIGRATION_3_4`
- **WHEN** 跑 `check_transaction_annotations.py`
- **THEN** 只打印记录性提示，job 不因此失败
- **AND** 删掉某个写方法的事务包裹仍使 job 失败

#### Scenario: 使用者要求恢复升级支持

- **GIVEN** 使用者明确说明「需要考虑升级迁移」
- **WHEN** 下一阶段开工
- **THEN** 重新启用显式 Migration 与备份兼容
- **AND** 真机清单加回覆盖升级验证

**理由**：使用者在 6c-2 前明确「暂时不用考虑升级场景……
除非我说明需要考虑升级迁移」。原 Requirement 要求逐段显式迁移、
seed 覆盖升级场景，与当前阶段的实际约束相反；
若只追加新要求不 MODIFY 旧要求，specs 会同时存在两条矛盾约束。
本 MODIFIED 写清「条件性暂缓 + 恢复条件」，
MUST NOT 被写成「永远不做升级」；其余十几条历史 Requirement 保留不删，
由 `project.md` 暂缓执行清单统一声明优先级。

### Requirement: 组合筛选走单条参数化查询

明细与核对视图 SHALL 由一条带可选参数的 `@Query` 覆盖时间 / 账户 / 类型 /
一级 / 二级分类 / 金额区间 / 备注全文 / 交易对方的全部组合，
所有值 SHALL 通过参数绑定传入，MUST NOT 用字符串拼接 WHERE 值。
查询 SHALL 通过 `LEFT JOIN` 一次取回分类名、主题色与账户名。
交易对方 SHALL 以
`(:counterpartyQuery IS NULL OR COALESCE(r.counterparty, '') LIKE '%' || :counterpartyQuery || '%')`
短路实现，null 时行为 MUST NOT 改变。

从统计页下钻到明细 Tab 时，系统 SHALL 同时带入可执行的条件值（`rootCategoryId` /
`categoryId` / `counterpartyQuery` / `accountId`）与**按维度各自独立的三条只读展示名**
（`categoryDisplayName` / `counterpartyDisplayName` / `accountDisplayName`）；
三条展示名 MUST NOT 共用同一个字段（否则按收款方跳转时「分类」行会串味显示
收款方名），MUST NOT 参与 SQL、MUST NOT 计入 `activeCount()`（它们不是独立条件）。
三个下钻入口 SHALL 各自从全新条件对象起手，MUST NOT 沿用上一份条件快照。
二级分类下钻 SHALL 同时带入父级 `rootCategoryId`，否则筛选面板无法还原该条件；
筛选面板 SHALL 以一行「分类」显示具体名称（一级或「一级 / 二级」），并提供带
搜索的全量单选弹层，让已设的每一项都可见、可改、可清；一级项 SHALL 可选。
收款方下钻的筛选 chip 文案 SHALL 标明「包含」，MUST NOT 写成「等于」；
账户下钻 SHALL 带账户 id。明细页筛选 chip SHALL 始终显示「维度 + 具体值」，
MUST NOT 用维度名兜底成「分类筛选：分类」。
系统 SHALL 允许从一级分类扇区 / 图例直接下钻到明细 Tab 并带 `rootCategoryId`，
MUST NOT 把一级下钻堵在「只能跳二级」的弹窗里；下钻弹窗若出现，SHALL 同时提供
「查看该大类全部流水」入口。

#### Scenario: 组合筛选

- **GIVEN** 用户设置上月 + 微信零钱 + 一级「餐饮」+ 金额 20–100 元 + 备注含「午饭」
- **WHEN** 执行查询
- **THEN** 返回同时满足全部条件的流水
- **AND** 每行已带分类名与账户名，渲染时不再逐行查库

#### Scenario: 交易对方组合筛选

- **GIVEN** 用户输入交易对方「便利」并同时设置账户与金额区间
- **WHEN** 执行查询
- **THEN** 返回同时满足三项条件的流水
- **AND** 清空交易对方后行为与未设置时完全一致

#### Scenario: 注入面

- **GIVEN** 备注搜索框或交易对方输入框输入 `' OR 1=1 --`
- **WHEN** 执行查询
- **THEN** 它被当作字面子串匹配
- **AND** 不返回全部流水

#### Scenario: 统计页二级分类下钻后面板可还原

- **GIVEN** 统计页点二级分类「餐饮 / 外卖」跳到明细 Tab
- **WHEN** 打开组合筛选面板
- **THEN** 「分类」一行显示「餐饮 / 外卖」，已设项计数与 chip 一致
- **AND** 点开该行可在带搜索的全量列表里改选或清除，应用后列表按新条件重查

#### Scenario: 收款方 / 账户下钻

- **GIVEN** 排行卡切到「收款方」或「账户」后点某一行
- **WHEN** 跳到明细 Tab
- **THEN** 分别按包含匹配 / 账户 id 过滤，chip 显示具体名称，收款方标「包含」

#### Scenario: 收款方下钻不污染分类行（第 28 批）

- **GIVEN** 排行卡切到「收款方」点「盒马」跳到明细 Tab
- **WHEN** 打开组合筛选面板
- **THEN** 「分类」一行显示「全部分类」、不出现「盒马」
- **AND** 「交易对方」输入框为「盒马」，已设项计数与 chip 一致

#### Scenario: 饼图一级扇区下钻

- **GIVEN** 分类占比卡切到「按大类」并点某个一级扇区或对应图例
- **WHEN** 跳到明细 Tab
- **THEN** 按 `rootCategoryId` 过滤，命中该一级下全部分类（含未分二级）流水
- **AND** chip 显示该一级名称，筛选面板可在带搜索列表里改选或清除

**理由**：动态组合筛选最容易写成拼 SQL；参数化绑定既零注入面，
又让一条 SQL 覆盖所有组合，避免 `@RawQuery` 或多份 `@Query` 的组合爆炸。
第 11 批新增交易对方时，MUST 沿用同一条查询而不是另开一条。
第 26 批把「查看分类流水」从弹窗改到明细 Tab，但只带条件 id、没带展示名与
父级 id，导致 chip 显示「分类筛选：分类」、筛选面板看不到已选分类——
第 27 批按「下钻契约四层（条件值 / 展示名 / 面板维度 / 跳转入口）」一次补齐，
MUST NOT 只追加 ADDED 让 specs 出现两套条件清单。
第 28 批把单条展示名拆成三条独立字段并补一级扇区直接下钻；核查确认
`pagedFiltered` 早已接 `rootCategoryId`、筛选面板一级项早已可选、图例早已可点，
所以本批 MUST NOT 新增聚合 SQL 出口或复制分页列表。

---

### Requirement: 分页查询不加载全表

明细列表 SHALL 由 `PagingSource<Int, RecordRow>` 以 `LIMIT :limit OFFSET :offset`
按 `localDate DESC, id DESC` 取页，MUST NOT 调用 `getAll()` 后在 Kotlin 里分组。
`nextKey` SHALL 按 `offset + rows.size` 推进，`getRefreshKey` SHALL 以
`anchorPosition` 为中心避免刷新跳回顶部。

#### Scenario: 5 万条首屏

- **GIVEN** `records` 含 5 万条流水
- **WHEN** 打开明细首页
- **THEN** 只查询首屏 60 条并命中 `(localDate, id)` 索引
- **AND** 内存占用不随总记录数线性增长

**理由**：行数不是瓶颈，几万对象 inflate 才是；分页键的推进方式写错
会在滚动时重复或漏掉记录。

### Requirement: 对账是唯一的校准写入路径

系统 SHALL 通过 `LedgerRepository.reconcile(...)` 生成校准，
MUST NOT 让 UI 层直接插入 `BalanceAdjustmentEntity` 或直接改 `balanceCents`。
`reconcile` SHALL 返回差额并 SHALL 在事务内完成插入、重算与锚点推进。

#### Scenario: UI 绕过 Repository

- **GIVEN** 有人试图在 ViewModel 里直接调 `adjustmentDao.insert`
- **WHEN** 静态检查或评审
- **THEN** 被判定为违规
- **AND** 必须改走 `reconcile`

**理由**：唯一写入口才能保证「写后重算」不被漏掉；
阶段 1 已经把 9 个写方法收敛到 Repository，阶段 3 新增 4 个也照此办理。

---

### Requirement: 账户管理写操作走事务且只归档不物理删

`createAccount` / `updateAccountMeta` / `archiveAccount` SHALL 包在
`withTransaction` 内；新增账户后 SHALL 调用 `rebuildAllBalances()` 兜底。
存在关联流水的账户 SHALL 只用 `isArchived` 归档，MUST NOT 物理删除。

#### Scenario: 新增账户

- **GIVEN** 新增一个期初 100.00 元的资产账户
- **WHEN** 保存
- **THEN** `balanceCents = 10000` 且净资产同步增加
- **AND** 不产生负余额或无主流水

#### Scenario: 归档有流水的账户

- **GIVEN** 某账户有 200 笔流水
- **WHEN** 用户点归档
- **THEN** 账户 `isArchived = 1`、历史明细仍可查
- **AND** 不产生孤儿流水

**理由**：物理删除会留下孤儿流水、历史统计失真；归档成本几乎为零。

---

### Requirement: 锚点不参与余额真相源

`rebuildAllBalances()` 的真相源 SHALL 保持为
`initialBalance + 流水净变动 + 未撤销校准 delta`，
`lastReconciledAt` / `lastReconciledBalanceCents` SHALL NOT 出现在余额计算中。
修改或清空锚点 MUST NOT 改变任何账户余额。

#### Scenario: 清空锚点

- **GIVEN** 某账户锚点为 2026-10-01、余额 −50000 分
- **WHEN** 把两个锚点字段置空
- **THEN** 余额与净资产完全不变
- **AND** 只有核对视图的默认范围退回「全部流水」

**理由**：锚点是「上次对到哪」的展示字段，若当期初会破坏
「任何时刻可全量重建」这条账本最不能动的铁律。

### Requirement: 新增统计查询复用唯一口径

阶段 4 新增的只读统计查询 SHALL 带
`type = 'EXPENSE' AND excludeFromStats = 0`（趋势查询为
`type IN ('EXPENSE','INCOME') AND excludeFromStats = 0`），
并 SHALL 被 `scripts/check_stat_rules.py` 覆盖。
系统 MUST NOT 在 UI 层手写裸 SQL 各自过滤。
新查询的函数名 MUST NOT 以已有统计查询名为前缀，
以免静态检查回溯 `@Query` 时指向错误的方法。

#### Scenario: 口径被改歪

- **GIVEN** 有人把 `subcategoryTotalsUnderRoot` 的 `excludeFromStats = 0` 删掉
- **WHEN** CI 运行静态检查
- **THEN** `check_stat_rules` 失败并使 job 失败
- **AND** 不产出一个「不计入收支的流水混进下钻图」的版本

#### Scenario: 下钻金额与一级扇区相等

- **GIVEN** 「餐饮」一级扇区金额 5000 分
- **WHEN** 展开该大类下二级构成
- **THEN** 二级各项金额合计为 5000 分
- **AND** 二者使用完全相同的过滤口径

**理由**：下钻是新增的唯一 SQL 出口，最容易顺手漏掉
`excludeFromStats`；命名前缀约束来自阶段 1 归档两次
「宽泛子串搜索自误报」换来的经验。

### Requirement: 模板与周期规则作为独立表落库

系统 SHALL 提供 `record_templates` 与 `recurring_rules` 两张独立表，
分别存「可直接记一笔的模板」与「周期规则」。两张表 SHALL NOT 声明
`@Index` 或 `@ForeignKey`，使 `Migration(1→2)` 只需两条 `CREATE TABLE`。
模板与规则 MUST 复用 `RecordEntity` 的字段语义（金额 Long 分、
`RecordType`、`rootCategoryId` 冗余、`excludeFromStats`），
MUST NOT 新增三级分类或新的 `RecordType`。

#### Scenario: 两张表结构落地

- **GIVEN** 全新安装或从 v1 升级
- **WHEN** 打开数据库
- **THEN** `record_templates` 与 `recurring_rules` 存在
- **AND** 原有 5 张表与全部索引保持不变

#### Scenario: 字段语义一致

- **GIVEN** 一条「餐饮·正餐 3500 分」模板
- **WHEN** 用它生成流水
- **THEN** `amountCents = 3500`、`rootCategoryId` 指向「餐饮」一级
- **AND** 与手工记一笔产生的 `RecordEntity` 结构一致

**理由**：两张表数据量最多几十行，不需要索引；刻意不声明索引与外键
是为了把 Room 运行时 schema 校验的不一致风险压到最低（见 design.md 第 2 节）。

---

### Requirement: 模板记一笔复用既有事务路径

`recordFromTemplate` SHALL 走 `withResolvedRoot` 解析分类，
SHALL 与 `insertRecord` 一样包在 `db.withTransaction` 内，
并在事务末尾调用 `rebuildAllBalancesInternal()`。
系统 MUST NOT 为模板另开一条写账户余额的路径。

#### Scenario: 从模板记一笔

- **GIVEN** 一条「午餐 35 元 / 餐饮·正餐 / 微信」模板
- **WHEN** 在记一笔点该模板
- **THEN** 生成一笔 `amountCents = 3500` 的支出流水
- **AND** 对应账户余额正确扣减、净资产与流水聚合一致

#### Scenario: 分类被归档

- **GIVEN** 模板引用的二级分类已被归档
- **WHEN** 从模板记账
- **THEN** 仍按原有 `rootCategoryId` 解析成功
- **AND** 不因归档产生孤儿流水

**理由**：账要算得准的唯一保证是「所有写余额走同一条路径」；
多开一条就会像早期方案那样出现流水已记但余额未变。

---

### Requirement: 周期补记幂等且不阻塞冷启动

`applyDueRules` SHALL 在单个 `db.withTransaction` 内批量插入到期流水、
末尾只做一次余额重算，SHALL 通过 `lastGeneratedLocalDate` 保证幂等，
并 SHALL 设 60 天 catch-up 上限。系统 MUST NOT 使用精确闹钟，
MUST NOT 引入 WorkManager 或任何含网络行为的依赖。

#### Scenario: 隔几天冷启动

- **GIVEN** 每月 1 日房租规则，上次生成 3 天前
- **WHEN** 冷启动
- **THEN** 补记到期的一笔，不重复、不漏
- **AND** `localDate` / `yearMonth` 按 Asia/Hong_Kong 正确

#### Scenario: 长期不打开

- **GIVEN** 用户三年没打开 App
- **WHEN** 冷启动
- **THEN** 最多补记 60 天范围内的流水
- **AND** 不生成上千条把启动卡死

#### Scenario: 整体回滚

- **GIVEN** 补记过程中某一笔插入失败
- **WHEN** 事务结束
- **THEN** 本次所有补记流水全部回滚
- **AND** 账户余额保持补记前的值

**理由**：冷启动补记对个人账本已足够；精确闹钟要 `SCHEDULE_EXACT_ALARM`
与零新增权限冲突，WorkManager 的后台行为沙盒验证不了。

---

### Requirement: Migration(1→2) 显式且无破坏性迁移

`AppDatabase` 版本 SHALL 升为 2，`Migrations.ALL` SHALL 含
`Migration(1, 2)`，`DatabaseModule` SHALL 调用 `addMigrations(*Migrations.ALL)`。
系统 MUST NOT 使用 `fallbackToDestructiveMigration`。
`SeedCallback.onCreate` 仍只对全新库生效；6a 不新增预置分类 / 账户，
故 `migrate()` SHALL NOT 补 seed 数据。

#### Scenario: 从 v1 覆盖升级

- **GIVEN** 设备上是 v1 的加密数据库
- **WHEN** 安装 v1.1 并打开
- **THEN** 执行 `Migration(1→2)` 建两张新表
- **AND** 原有账户 / 分类 / 流水 / 校准 / 回收站全部保留

#### Scenario: 全新安装

- **GIVEN** 全新设备
- **WHEN** 首次打开
- **THEN** `SeedCallback.onCreate` 仍预置原有分类与账户
- **AND** 两张新表为空、不预置模板

**理由**：真实账本绝不能破坏性迁移；`exportSchema` 保持 false，
因为 CI 无模拟器跑不了 MigrationTestHelper，导出 JSON 不产生验证价值。

### Requirement: SETTLEMENT 作为独立流水类型且余额联动复用既有算法

`RecordType` SHALL 增加 `SETTLEMENT`，`RecordEntity` SHALL 增加
可空 `linkedRecordId`。SETTLEMENT 金额 MUST 恒为正整数分，
生成时 `fromAccountId = null`、`linkedRecordId = 原流水 id`。
`toAccountId` SHALL 为**退款到账账户**：默认取原支出 `fromAccountId`
（原路退回），使用者可在退款弹窗改为其它账户；系统 MUST 校验到账账户币种
与原支出 `currencyCode` 一致，不一致 MUST 拒绝且不写入任何流水。
系统 MUST NOT 修改 `aggregateAccountDeltas`、`LedgerEngine`
或 `rebuildAllBalancesInternal()`。

**第 147 批修订（旧文留痕）**：本 Requirement 原写死
「`toAccountId = 原支出账户`」，只允许原路退回。本批翻转为可选到账账户、
默认仍原路，并补同币种校验；旧结论不删除，以修订说明形式保留。

#### Scenario: 报销后净资产回到垫付前

- **GIVEN** 微信支付一笔 38.50 元餐饮支出
- **WHEN** 对该笔发起全额报销
- **THEN** 生成一条 SETTLEMENT 流水，钱回到微信账户
- **AND** 净资产与垫付前完全相同

#### Scenario: 统计口径不被污染

- **GIVEN** 账本含一条 SETTLEMENT
- **WHEN** 查看年度收入与收支趋势
- **THEN** 年度收入不增加、趋势双线不含该笔
- **AND** `StatRules.SQL_STAT_RELEVANT` 保持原样

**理由**：`toAccountId += amount` 已经能表达「钱回来了」，
改余额算法会引入新分支；新增 type 天然被既有统计口径排除。

#### Scenario: 退款到账账户改为其它账户

- **GIVEN** 银行卡支付 500 元车票支出，微信零钱与银行卡同为 CNY
- **WHEN** 对该支出发起 470 元退款并把到账账户改为微信零钱
- **THEN** 生成一条 SETTLEMENT 470，`toAccountId` = 微信零钱
- **AND** 银行卡余额为 −500、微信零钱为 +470，统计净支出仍为 30 元
- **AND** 年度收入不增加、分类仍沿用原支出分类

#### Scenario: 跨币种到账账户被拒

- **GIVEN** 原支出币种为 CNY，账本里存在一个 HKD 账户
- **WHEN** 发起退款并尝试把到账账户选为该 HKD 账户，或绕过 UI 直接传其 id
- **THEN** 系统拒绝写入、两账户余额不变、原支出不变
- **AND** 账户选择器 MUST NOT 列出该 HKD 账户

---

### Requirement: 报销入口只针对支出且累计不超过原金额

系统 SHALL 只在 `EXPENSE` 流水上提供「报销 / 退款」入口，
SHALL 校验「累计已报销 + 本次金额 <= 原支出金额」，
超额 MUST 被拒绝且账本不变。SETTLEMENT 生成 MUST 走
`withResolvedRoot` 与既有 `db.withTransaction` + 末尾重算。

#### Scenario: 部分报销

- **GIVEN** 一笔 100 元支出
- **WHEN** 先报 30 元再报 70 元
- **THEN** 生成两条 SETTLEMENT，账户余额累计回补 100 元

#### Scenario: 超额被拒

- **GIVEN** 一笔 100 元支出且已全额报销
- **WHEN** 再次发起 1 元报销
- **THEN** 返回错误、不写入任何流水
- **AND** 账户余额不变

#### Scenario: 对收入或转账发起

- **GIVEN** 一条收入流水
- **WHEN** 查看明细行
- **THEN** 不显示报销入口

**理由**：负金额冲减违反金额铁律；累计上限是防止误操作
把账户余额做成虚高的最后一道闸。

---

### Requirement: linkedRecordId 支持明细展示成对关系

SETTLEMENT 流水 SHALL 保留对原支出的关联，
明细页 SHALL 能据此识别「已报销」关系，
且归档 / 删除原分类 MUST NOT 改写历史流水的 `rootCategoryId`。
**第 147 批**：原支出的只读详情页 SHALL 逐笔展示关联退款
（金额 / 时间 / 到账账户），并显示「已退累计」与「剩余可报」；
三者 MUST 来自同一查询组装，MUST NOT 由 UI 自行按行数推算。

#### Scenario: 查看关联

- **GIVEN** 一笔支出及其 SETTLEMENT
- **WHEN** 打开明细
- **THEN** 两条流水都可见，SETTLEMENT 显示为收回款
- **AND** 分类名仍能解析（即使分类已归档）

**理由**：报销不是凭空出现的一笔收入，
要能回答「这笔钱是冲哪笔垫付的」。

#### Scenario: 多次部分退款在原支出详情页可见

- **GIVEN** 一笔 100 元支出，先后发起 30 元与 70 元两次退款
- **WHEN** 打开原支出的只读详情页
- **THEN** 「退款记录」块逐笔列出 30 / 70 及各自时间与到账账户
- **AND** 显示「已退累计 100」「剩余可报 0」
- **AND** 统计净支出仍为 0、收入不增加

### Requirement: 流水币种从账户继承且转账须同币种

`records` 与 `trash` SHALL 带 `currencyCode`。
EXPENSE SHALL 取 `fromAccountId` 账户币种，
INCOME SHALL 取 `toAccountId` 账户币种，
SETTLEMENT SHALL 复制原支出流水币种，
模板与周期补记 SHALL 走同一继承路径。
TRANSFER 的两个账户币种不一致时 MUST 被拒绝并提示，
且 MUST NOT 写入任何流水。

#### Scenario: 支出继承账户币种

- **GIVEN** 一个 CNY 微信账户与一笔该账户的支出
- **WHEN** 保存流水
- **THEN** 流水的 `currencyCode` 为 CNY
- **AND** 账户余额按 Long 分正常联动

#### Scenario: 跨币种转账被拒

- **GIVEN** HKD 账户向 CNY 账户转账
- **WHEN** 保存
- **THEN** 返回「转账双方币种必须一致」错误
- **AND** 数据库不新增流水、两账户余额不变

#### Scenario: 余额重算不按币种过滤

- **GIVEN** 账本含 HKD 与 CNY 两类流水
- **WHEN** 执行 `rebuildAllBalances()`
- **THEN** `aggregateAccountDeltas()` 汇总全部流水
- **AND** 每个账户余额与该账户全部流水一致

**理由**：账户余额本就是账户自身币种，按币种过滤重算会算错余额；
币种只在「展示与统计」层起隔离作用，不进余额算法。

---

### Requirement: 多币种字段通过显式迁移与备份兼容落地

`AppDatabase` SHALL 为 `version = 4`，
`Migrations.ALL` SHALL 同时含 `MIGRATION_1_2` / `MIGRATION_2_3` / `MIGRATION_3_4`。
`Migration(3,4)` SHALL 给 `records` 与 `trash` 各加一列
`currencyCode TEXT NOT NULL DEFAULT 'HKD'`。
系统 SHALL 保持 `BackupSchema.MIN_SUPPORTED = 1`，
v1 / v2 / v3 备份导入时旧流水 SHALL 默认 HKD。

#### Scenario: 导入 v2 备份

- **GIVEN** 一份不含 `currencyCode` 键的 v2 加密备份
- **WHEN** 用 6c-1 包导入
- **THEN** 解析成功、所有旧流水币种为 HKD
- **AND** 余额重算后各账户余额一致

#### Scenario: 漏登记第三段迁移

- **GIVEN** 有人把 `ALL` 改回只含两段
- **WHEN** CI 执行静态检查
- **THEN** 检查失败并使 job 失败

**理由**：SQLite 给 `NOT NULL` 列做 `ADD COLUMN` 必须给默认值；
逐段保留迁移是为了任何中间版本装机都有路径，不是因为使用者有历史数据。

### Requirement: 导入流水复用既有写路径且不新增去重字段

`LedgerRepository.importRecords` SHALL 登记进 `WRITE_METHODS`
并 SHALL 包裹在 `db.withTransaction` 内。
每行 SHALL 经 `withResolvedRoot`（含一级分类解析与 `withCurrency` 币种继承）后
由 `recordDao.insert` 写入，事务末尾 MUST 调用 `rebuildAllBalancesInternal()`。
系统 MUST NOT 为导入新开一条写余额的分支。
去重 SHALL 按「账户 + `amountCents` + `localDate` + `note`」
走参数化 `SELECT COUNT(*)` 查询，MUST NOT 为此新增字段或表。

#### Scenario: 导入 8 条合法流水

- **GIVEN** 8 行通过全量校验的 CSV
- **WHEN** 确认导入
- **THEN** 8 条流水走同一事务、末尾一次重算
- **AND** 每条币种等于其账户币种、一级分类正确

#### Scenario: 事务中途抛异常

- **GIVEN** 批量写入第 5 行时解析失败
- **WHEN** 事务结束
- **THEN** 前 4 行也不落库
- **AND** 账户余额与导入前完全一致

**理由**：复用 `withResolvedRoot` 是避免「导入流水币种错 / 一级分类空 /
余额没重算」三件套的最稳做法；去重不加字段，
正好验证稳定版前不再为升级背负担。

### Requirement: 收款方是流水级自由文本标签

`records` 与 `trash` SHALL 各有 `counterparty TEXT NOT NULL DEFAULT ''` 列，
模板与周期规则 SHALL 能把收款方带入生成的流水。收款方 MUST NOT 建成账户、
MUST NOT 有外键、MUST NOT 产生任何复式分录或余额联动。
删除后从回收站恢复 SHALL 保留收款方。

#### Scenario: 删除恢复不丢

- **GIVEN** 一条带收款方「盒马」的支出
- **WHEN** 删除再从回收站恢复
- **THEN** 恢复后的流水收款方仍为「盒马」
- **AND** 余额重算结果与删除前一致

#### Scenario: 模板带入

- **GIVEN** 模板设了收款方「房租中介」
- **WHEN** 从模板记一笔
- **THEN** 生成的流水带同一收款方

**理由**：使用者明确「只是不用那么严格，也不需要搞成账户」；
一个带默认值的文本列即可满足核对，不引入第二套账务模型。

---

### Requirement: 账户编辑改期初余额后必须重算

`updateAccountMeta` SHALL 在同一 `db.withTransaction` 内更新账户元数据，
改动 `initialBalanceCents` 时 SHALL 在事务末尾调用 `rebuildAllBalancesInternal()`。
系统 MUST NOT 让 `balanceCents` 缓存与「期初 + 流水 + 校准」真相源漂移。

#### Scenario: 期初余额生效

- **GIVEN** 账户期初 0、无流水、余额 0
- **WHEN** 编辑期初为 100000 分
- **THEN** `balanceCents` 变 100000 分
- **AND** 资产页分组小计同步变化

**理由**：`balanceCents` 是可重建缓存，任何改真相源的写路径都必须触发重算。

---

### Requirement: 稳定版前重置 Room 版本且不注册迁移

稳定版前 `AppDatabase version` SHALL 为 `1`，`Migrations.ALL` SHALL 为空数组，
系统 MUST NOT 注册任何 `Migration`。迁移 SQL 常量 MAY 保留供测试与历史追溯，
但 MUST NOT 被 Room 在运行时执行。

#### Scenario: 全新安装

- **GIVEN** 设备未装过本应用
- **WHEN** 首次打开
- **THEN** 走 `onCreate` 按 Entity 建库，含 `counterparty` 列
- **AND** 不执行任何迁移 SQL

#### Scenario: 覆盖安装需卸载

- **GIVEN** 设备已装 version 4 的包
- **WHEN** 直接覆盖安装本版本
- **THEN** 明确要求先卸载再用 CSV / 加密备份带走测试数据
- **AND** 文档不得声称可直接升级

**理由**：使用者明确「稳定版前只会用测试数据，数据结构完全不需要考虑升级迁移」。
保留三段迁移反而会让「加字段」每次都要写脚本，与当前阶段目标冲突。

---

### Requirement: 账户类型可改与自定义排序


系统 SHALL 允许修正账户类型（资产 ↔ 信用负债）并重算余额；
SHALL 允许无流水账户物理删除、有流水账户 MUST 改为归档；
SHALL 提供已归档账户查看与恢复入口。
**第 60 批：排序 SHALL 拆为两套互不干涉的顺序**：

- `sortOrder` SHALL 只作用于资产页**同 `AccountType` 分组内**排序，
  SHALL 与分类一级 / 模板共用 `sh.calvin.reorderable:reorderable:3.1.0`
  （`ReorderableItem` + `longPressDraggableHandle` + `rememberKeyedReorder`），
  资产页容器 SHALL 为 `LazyColumn`；松手 SHALL 经 `commitAccountOrderAll`
  一次性写入；上移 / 下移 SHALL 保留在「⋯」菜单内作无障碍兜底。
  MUST NOT 改动 `moveAccount` 的分组内交换语义。
- `quickOrder` SHALL 作用于**全部账户、不分类型**的「记一笔优先」顺序，
  SHALL 由独立「全部账户排序」页维护，该页 SHALL 用同一套 reorderable 库、
  SHALL 提供「保存 / 放弃」，`draftOrder` MUST 与已落库 `quickOrder` 完全分离：
  放弃 MUST 零写库，保存 SHALL 经 `commitQuickOrderAll` 一次性写入。
  记一笔常用候选 SHALL 按 `quickOrder` 取前 4，SHALL 允许跨类型混排把常用置顶。
- 两套顺序 MUST NOT 互相写入；独立排序页 MUST NOT 改动 `sortOrder`。
- `AccountEntity` SHALL 新增 `quickOrder` 列，Room SHALL 升 `version 6`。
  **使用者明确「现在都是测试数据，不需要考虑升级迁移」**：
  `Migrations.ALL` SHALL 保持 `emptyArray()`，MUST NOT 注册迁移常量，
  `MigrationContractTest` 的 ALL 断言 SHALL 零改动，
  `SeedData` 的 accounts INSERT 列清单 SHALL 补齐两字段以保证全新库可建。
  测试期 SHALL 卸载重装、装前导出，MUST NOT 用 `fallbackToDestructiveMigration`。

**基线「顺序 SHALL 同步到记一笔的常用账户平铺」由此作废**：
正是这一句让分组内排序污染记一笔，是使用者第 5 条反馈的根因。

#### Scenario: 分组内排序不污染记一笔

- **GIVEN** 资产页「资产账户」分组内有 A、B 两个账户
- **WHEN** 把 B 拖到 A 前面并松手
- **THEN** `sortOrder` 改变、资产页分组内顺序变化
- **AND** `quickOrder` 零变化，记一笔常用候选前 4 与拖动前完全一致

#### Scenario: 独立页保存与放弃

- **GIVEN** 打开「全部账户排序」页，把某个信用负债账户拖到首位
- **WHEN** 点「放弃」后重进
- **THEN** 顺序与进入前一致、`quickOrder` 零写库
- **WHEN** 改点「保存」后打开记一笔
- **THEN** 该账户出现在常用候选前 4，且资产页分组内顺序不变

---

### Requirement: 模板与分类的删除恢复
系统 SHALL 允许删除模板（草稿，不影响已生成流水）；
删除分类时 MUST 先检查关联流水，有流水 SHALL 自动降级为归档，
无流水 SHALL 才物理删除；已归档分类 SHALL 可恢复。

**理由**：使用者反馈「模板没有编辑和删除能力」「分类管理中没有删除功能」。

#### Scenario: 分类有流水
- **GIVEN** 分类「餐饮」下已有流水
- **WHEN** 用户删除该分类
- **THEN** 分类被归档而非删除，历史流水的分类归属不变

---

### Requirement: 账户类型支持四类且净资产不按类型分支

`AccountType` SHALL 包含 `ASSET` / `LIABILITY` / `PREPAID` / `INVESTMENT`，
分别对应资产账户、信用负债、充值储值卡、投资理财账户；资产页 SHALL 按类型分组展示。
净资产 SHALL 只按 `includeInTotal` 汇总余额，MUST NOT 按类型分支计算；
只有 `LIABILITY` SHALL 触发信用额度与负债展示。
枚举 SHALL 以名称字符串落库，新增类型 MUST NOT 需要改列定义或备份格式。

#### Scenario: 新增储值卡
- **GIVEN** 用户新增「公交卡」为 `PREPAID`、期初余额 100 元
- **WHEN** 打开资产页
- **THEN** 它出现在「充值 / 储值卡」分组，并按 `includeInTotal` 计入净资产

#### Scenario: 类型切换不算错钱
- **GIVEN** 一个 `ASSET` 账户有 3 条流水
- **WHEN** 用户把它改成 `INVESTMENT`
- **THEN** 余额按流水重算结果不变，净资产变化仅来自 `includeInTotal` 开关

**理由**：使用者反馈「账号类型除了资产账户、负债账户，是否再加充值账户、
投资理财账户」，公交卡 / 加油卡 / 股票基金是主流场景；钱迹也内置储值卡与投资账户。
边界是 v1 不做行情、净值与汇率，避免开无底洞。

---

### Requirement: 模板字段自由且顺序可调

模板 SHALL 是预填草稿：金额、分类、账户、备注、交易对方全部可选（仅名称必填），
生成流水时由默认账户兜底。周期规则会自动写入流水，其账户字段 SHALL 仍必填。
模板管理 **第 20 批修订**：SHALL 与分类一级 / 账户共用
`sh.calvin.reorderable:reorderable:3.1.0` 与 `rememberKeyedReorder` 适配层，
长按手柄拖动过程中由库 `animateItem()` 让位补间、边缘按距离变速滚动，
MUST NOT 再自研「禁用用户滚动 / 实测行高阈值」；松手一次性写入 `sortOrder`；
上移 / 下移 SHALL 保留在 ⋯ 菜单内作为无障碍兜底，MUST NOT 作为主入口。顺序 SHALL 复用到记一笔的常用模板平铺；
排序 MUST 走既有 `reorderTemplates` 单事务，MUST NOT 新开写余额路径。

#### Scenario: 支出模板不填转出账户
- **GIVEN** 新建支出模板「午餐」，只选了分类，账户留空
- **WHEN** 保存模板
- **THEN** 保存成功，不出现「请选择转出账户」

#### Scenario: 模板拖拽生效
- **GIVEN** 5 个模板，按 sortOrder 排列
- **WHEN** 长按第 5 个模板手柄向上拖过两个模板后松手
- **THEN** 它升到第 3 位，拖动过程中其余模板实时让位
- **AND** 记一笔常用模板前 6 个随之变化

**理由**：使用者反馈「模板页的排序还是上移、下移，考虑整改 app 的排序方案，
风格尽量统一」；按标题整块 MODIFIED，不留矛盾文本。

### Requirement: Firefly III 复式转单式映射

导入 Firefly III 导出时，系统 SHALL 把复式流水收敛成本项目单式流水，
MUST NOT 把外部对方账户建成账户、MUST NOT 引入复式分录。
映射 SHALL 为：Withdrawal → EXPENSE（账户取 source、收款方取 destination）；
Deposit → INCOME（账户取 destination、付款方取 source）；
Transfer → TRANSFER（source 与 destination 都映射成自有账户、交易对方留空）；
Opening balance → 不生成流水，转成账户期初余额且保留原符号；
Reconciliation 与未知类型 → 跳过并在报告列出。
流水金额 SHALL 一律取绝对值并转成 `Long` 分，恒正；
期初余额 SHALL 保留原符号（信用负债期初可为负）。
时间 SHALL 由 ISO 8601 带偏移解析成 epoch millis，
再经 `LedgerClock` 派生 `localDate` 与 `yearMonth`。
拆分交易 SHALL 按导出的每一行独立成一条流水，
`group_title` 写进备注作为分组线索，MUST NOT 把多行合并成一笔。
转账 SHALL 不设分类，原 FF3 分类名写进备注，避免污染统计口径唯一出口。

#### Scenario: 支出带收款方

- **GIVEN** 一行 `Withdrawal`，source = 交通银行信用卡2203，
  destination = 盒马，amount = -112.59，category = 活-购物
- **WHEN** 按映射生成流水
- **THEN** 得到一条 EXPENSE，金额 11259 分，
  账户 = 交通银行信用卡2203，收款方 = 盒马，
  一级分类 = 活、二级分类 = 购物

#### Scenario: 拆分交易不合并

- **GIVEN** 同一 `group_id` 下两行：鞋 124.00 与袜子 39.90，各有独立 `journal_id`
- **WHEN** 生成流水
- **THEN** 得到两条独立流水，金额分别 12400 分与 3990 分
- **AND** 两条备注都含同一个 `group_title` 分组名

**理由**：6.6.6 的真实导出每个 split 独立一行，合并会丢金额与分类明细；
本项目本来就是「一笔流水一个分类」，按行落库才是保真映射。

---

### Requirement: 导入来源唯一标记
导入流水的来源 MUST 完全由 `importSource` + `sourceId` 字段承载，MUST NOT 写入
备注；备注 MUST 逐字保留来源文件的原文（Firefly III 为 `notes` 列）；流水详情
MUST 显示来源信息；无对应字段的元数据（description / tags / budget / 分组）
MUST NOT 拼接进备注，且 MUST 在导入结果中明示未迁移。

#### Scenario: Firefly III 导入不改备注
- **WHEN** 导入含 `notes` 列的 Firefly III 导出
- **THEN** 落库备注与 `notes` 原文一致，不含 `ff3:` 前缀或「分组：」等拼接文本

#### Scenario: 详情看来源
- **WHEN** 使用者点开一条导入流水
- **THEN** 详情显示「来源：firefly-iii · journal xxx」，去重仍走唯一索引

## 归档合入：polish-stats-and-import-metadata

### Requirement: 分类显示名单一出口
分类显示名 MUST 由单一纯 JVM 出口构造：二级分类 MUST 显示为
「一级 / 二级」，一级分类 MUST 保持不含父级前缀的裸名。占比图例、占比扇区
下钻、筛选面板与明细筛选 chip MUST 全部经该出口渲染，MUST NOT 各自拼接
分隔符；只用于展示，MUST NOT 参与 SQL、MUST NOT 计入 `activeCount()`。

#### Scenario: 同名二级分类可分辨
- **WHEN** 统计页切「按小类」且两个不同一级下均存在名为「其他」的二级分类
- **THEN** 图例分别显示「餐饮 / 其他」与「交通 / 其他」，扇区与图例点击下钻
  后明细筛选 chip 显示同样的带父级全名

#### Scenario: 统计跳转与手工选一致
- **WHEN** 分别由统计页二级下钻、筛选面板手工选、明细 chip 兜底反查三种
  入口渲染同一个二级分类
- **THEN** 三者输出完全相同；一级下钻与手工选一级时均只显示一级名

### Requirement: 预置数据来源与数据库版本
预置分类 SHALL 来自随包 JSON 而非 Kotlin 常量；`AppDatabase.version` SHALL 为 5（第 51 批核实，旧文写 3 为文档债）。`SeedCallback.onCreate` 只对**全新库**生效，更换预制清单 MUST 全新安装，MUST NOT 声称覆盖安装或导入旧备份后能生效。

### Requirement: 快捷账户模板替代预制账户行


首次启动 SHALL 为零账户；新增账户页 SHALL 提供只读快捷模板，
由 `AccountTemplateSheet` 底部 sheet 承载，按 `group` 分为
「支付余额 / 银行储蓄卡 / 银行信用卡 / 网络信用」四组，
**资产组与信用负债组 MUST NOT 混在同一组**。
模板清单 SHALL 覆盖六大行、邮储 / 交行、主要股份行与南京银行等城商行，
共 21 家银行，每家 SHALL 各有储蓄卡与信用卡一条，
连同支付余额与网络信用合计 48 条。
模板 `label` / `name` SHALL 用银行**正规全称**（如「工商银行」），
MUST NOT 再用「工行储蓄卡」这类把卡种拼进名称的写法；
卡种 SHALL 由 `cardKind`（`DEBIT` / `CREDIT` / null）表达，
UI SHALL 以**12dp 小角标单字**（「储」/「信」）贴在账户图标右下角，
MUST NOT 用文字后缀挤占名称宽度。
花呗 / 白条 / 美团月付 / 抖音月付 SHALL 归「网络信用」组，
MUST NOT 与支付宝余额、微信零钱并列。
sheet SHALL 为 2 列等宽图标格、末行不足 2 个补 `weight(1f)` 空占位，
4~5 字名 SHALL 单行完整可见。
点选模板 SHALL 只回填账户名称、账户类型与 `cardKind`，
SHALL 立即关闭 sheet，MUST NOT 写库、MUST NOT 清空已填卡号后四位；
sheet 底部 SHALL 保留「自定义名称」入口。
主表单 SHALL 保留「卡号后四位（可选）」输入，`needsLast4` 模板仍 SHALL 可落库。
模板 `iconKey` SHALL 映射到**随包本地**品牌图形
（27 个键位 / 26 个 PNG，逐项授权登记见 `privacy-security`），
MUST NOT 引入在线图标库 / PNG 下载 / 字母索引，
MUST NOT 复制其它 App 的视觉资产。

#### Scenario: 三击建卡不再冗余拼接

- **WHEN** 使用者选「招商银行」储蓄卡模板、输入 1234 后保存
- **THEN** `name` 为纯名「招商银行」、`cardLast4 = "1234"`、`cardKind = "DEBIT"` 落库
- **AND** 展示名为「招商银行 (1234)」且**只出现一次**后缀
- **AND** 不产生任何预制账户行

#### Scenario: 同名银行的储蓄卡与信用卡可区分

- **GIVEN** 已存在「工商银行」储蓄卡账户
- **WHEN** 再从「银行信用卡」组选「工商银行」信用卡模板并保存
- **THEN** 两个账户 `name` 同为正规全称，但 `cardKind` 分别为 `DEBIT` / `CREDIT`
- **AND** 列表与记一笔 chip 上各有一个不占名称宽度的小标志

#### Scenario: 四组不混排

- **GIVEN** 打开模板 sheet
- **WHEN** 查看分组
- **THEN** 支付余额 / 银行储蓄卡 / 银行信用卡 / 网络信用四组各自独立
- **AND** 花呗 / 京东白条 / 美团月付 / 抖音月付均在网络信用组

**理由**：Q5A 扩清单 + Q6A 正规命名 + Q3A 卡号单一真相源，三项合并整块
替换基线原文，MUST NOT 追加 ADDED 让「显示名带 `(1234)`」与
「`name` 不冗余拼接」两条相反要求并存。

---

### Requirement: 商户别名归一一期
`counterparty_aliases(pattern → shortName)` SHALL 在 CSV / Firefly III 导入落库前把商户全称归一成手工简称；`records.counterparty` MUST 保持自由文本，MUST NOT 引入外键或对方管理页。无命中时 MUST 原样返回。

#### Scenario: 全称归一
- **WHEN** 导入含「南京盒马网络科技有限公司」且别名表有「盒马网络科技 → 盒马」
- **THEN** 落库的 `counterparty` 为「盒马」

#### Scenario: 未知商户不动
- **WHEN** 交易对方无匹配别名
- **THEN** 落库文本与账单原文逐字一致

---

### Requirement: 账户卡号后四位可编辑且名称不冗余拼接

`cardLast4` SHALL 是卡号后四位的**单一真相源**，`name` SHALL 只存纯账户名，
MUST NOT 再把 ` (1122)` 拼进 `name` 落库。
新增与编辑账户 SHALL 都提供「卡号后四位（可选）」输入（4 位数字过滤），
编辑 SHALL 经 `vm.editAccount` → `repository.updateAccountMeta` → DAO `UPDATE`
写回 `cardLast4`，MUST NOT 出现「编辑改不了卡号」。
全站展示 SHALL 统一由 `accountLabel(name, last4)` **唯一实现**产出
`name + cardLast4`（`accountBaseLabel(account)` 只是它的 Entity 重载），
**第 61 批**覆盖资产页账户行、记一笔快捷候选、记一笔全账户选择弹层、
「当前：」文案、独立全部账户排序页；
**第 62 批全量排查**后再覆盖筛选面板账户选项、明细筛选 chip、
统计页账户排行（及其下钻 chip）、明细列表副行、流水详情页、
账户详情标题、删除确认弹窗、默认账户设置、对账 / 核对标题、回收站行。
DAO 投影（`RecordRow` / `ReviewRow`）SHALL 只把 `name` 与 `cardLast4`
原样带出，组合 MUST 在 UI 侧调用 `accountLabel()`，
**MUST NOT 在 SQL 里再拼一遍字符串**（两处逻辑会漂移）。
MUST NOT 各自内联拼一遍。
对旧库中 `name` 已含 ` (xxxx)` 且 `cardLast4` 相同的账户，
展示 SHALL 去重，MUST NOT 出现「中行储蓄卡(1122)(1122)」；
旧 `name` SHALL 不被数据迁移改写（零数据迁移）。
编辑页初始化 SHALL 经 `stripLegacyCardSuffix()` 剥掉历史后缀再填入
名称输入框，MUST NOT 因一次编辑把后缀重新写回 `name`。

#### Scenario: 编辑改卡号

- **GIVEN** 一个 `name = "中国银行"`、`cardLast4 = "1122"` 的账户
- **WHEN** 编辑把卡号改为 3344 并保存
- **THEN** `name` 仍是「中国银行」、`cardLast4 = "3344"`
- **AND** 列表与记一笔显示「中国银行 (3344)」，只出现一次后缀

#### Scenario: 旧库双后缀被治愈

- **GIVEN** 旧库账户 `name = "中行储蓄卡 (1122)"`、`cardLast4 = "1122"`
- **WHEN** 卸载重装并恢复旧备份后打开资产页（测试数据、不考虑迁移）
- **THEN** 只显示一次「(1122)」，MUST NOT 重复
- **AND** 记一笔候选与全账户选择弹层同样只显示一次

---

---

### Requirement: 删除账户必须有可达的二次确认

资产页删除账户 SHALL 弹出二次确认 `AlertDialog`，
SHALL 显示账户名、当前余额与「有流水的账户不能删除，只能归档」提示，
SHALL 有红色警示文案，确认按钮 SHALL 为红色「确认删除」，
SHALL 有「取消」按钮。取消 MUST NOT 删除。
确认弹窗的触发 SHALL 与 `DropdownMenu` 的 dismiss **解耦**
（`pendingDelete + LaunchedEffect(menu)`），
MUST NOT 因 Popup 与新窗口同帧竞争而「点了删除没弹窗」。
`vm.deleteAccount` 的「有流水只能归档」事务语义 SHALL 零改动。

#### Scenario: 点删除一定弹确认

- **GIVEN** 资产页某账户行
- **WHEN** 点「⋮」→「删除」
- **THEN** 一定出现二次确认弹窗，含账户名 / 余额 / 红字警示 /「确认删除」/「取消」
- **AND** 点「取消」后账户仍在、零写库

---

---

### Requirement: CSV 与 Firefly 导入按账户名与卡号后四位复合匹配

**第 63 批**：账户表 SHALL 继续允许同名，唯一键仍是自增 `id`；
CSV 与 Firefly 导入 MUST NOT 再用 `firstOrNull { it.name == ... }`
静默命中同名第一张卡。
CSV 导出 SHALL 在 `account` 列写 `accountLabel(name, cardLast4)` 展示名，
并 SHALL 新增可选 `cardLast4` 列写卡号后四位；
导入 SHALL 经 `parseAccountCell` 解析出 `(纯名, 后四位?)`，
再经 `resolveAccount` 按复合键匹配：
唯一命中 SHALL 用该 `id` 落流水；零命中 SHALL 明确报「账户不存在」；
**多命中 SHALL 报歧义并列出候选展示名，MUST NOT 静默取第一条**。
老 CSV / 第三方账单缺 `cardLast4` 列时 SHALL 回退纯名匹配且仍遵守上述唯一性要求。
旧库 `name` 已含 ` (xxxx)` 后缀的账户 SHALL 经
`stripAccountCardSuffix` 还原纯名后参与匹配。
Firefly 映射 SHALL 携带 `targetCardLast4`，源名同名多条时 SHALL
不自动映射、由使用者在显示展示名的下拉里明确选择。
**加密备份 `BackupAccount.name` 与 Room `accounts.name` SHALL 仍是纯名**，
`CsvRow.duplicateKey()` 契约 SHALL 不变。
组合逻辑 SHALL 只有 `core/accountLabel` 一份实现，
MUST NOT 在 SQL / Codec / Repository 里再拼一遍字符串。
**第 98 批实现约束**：`parseAccountCell` SHALL 兼容**无空格**的 `(xxxx)` 后缀
（支付宝 / 第三方账单写「交通银行信用卡(2203)」），显式 `cardLast4` 列仍优先。
`resolveAccount` 精确等值匹配无命中时，SHALL 把待匹配名与候选名都经
`stripCardKind` 剥「信用卡 / 储蓄卡 / 借记卡」再比一次；精确命中时
MUST NOT 放宽到第二口径。归一 SHALL 只用于匹配计算，MUST NOT 改写
`accounts.name`、MUST NOT 写回数据库。第二口径仍 MUST 遵守复合键唯一性：
归一后多条且无 `last4` 时 SHALL 报歧义，MUST NOT 静默取第一条。
自动记账 `TextIntakeInspector` 的付款方式行 SHALL 允许**不带卡种词**，
抽出的账户名 SHALL 复用同一份 `stripCardKind`。

#### Scenario: 同名两卡往返各自归位

- **GIVEN** 两张 `name = "工商银行"`、`cardLast4` 为 1122 / 3344 的账户各有流水
- **WHEN** 导出 CSV 再重建
- **THEN** 两笔流水分别回到原 `id` 账户，MUST NOT 归到同一张卡
- **AND** 加密备份的账户名仍是纯名「工商银行」

#### Scenario: 老文件歧义不静默错配

- **GIVEN** 库里两张同名「工商银行」、一份无 `cardLast4` 列且账户列为纯名的老 CSV
- **WHEN** 导入
- **THEN** 报「账户不唯一，请指定 cardLast4」并整批回滚
- **AND** 不产生任何流水写入

---

### Requirement: 台账聚合走独立只读查询

虚拟台账 SHALL 使用 `VirtualBookDao` 的独立只读查询，MUST NOT 复用 `tagStats`
（后者过滤不计入且不分方向）。聚合 SHALL 按 `counterparty` 分组、空对方归
「（未填对方）」、分 INCOME / EXPENSE 求和、带 `currencyCode` 条件，
MUST NOT 写 Room、MUST NOT 新开写余额分支。

#### Scenario: 收还方向不串

- **GIVEN** 张三收 500、还 600
- **WHEN** 打开台账页
- **THEN** 显示 收 500.00 / 还 600.00 / 待还 -100.00
- **AND** 不把两笔相消成单一净额记录

---

### Requirement: 标签按需创建且定义不进备份

`台账:` 标签 SHALL 由既有 `LedgerRepository.bindTags` 在保存流水时按需自动创建，
MUST NOT 改预制种子数据。虚拟账本定义 SHALL 存 SharedPreferences，
MUST NOT 进 Room、备份 DTO 或 Migration；但流水标签 SHALL 随
`BackupRecord.tagNames` 完整往返。

#### Scenario: 换设备重建视图

- **GIVEN** 用户在旧设备把加密备份恢复到新设备
- **WHEN** 在设置页新建同名「结婚礼金」虚拟账本
- **THEN** 台账页重新聚合出历史收礼 / 还礼流水
- **AND** 不计入收支标志仍为 true

#### Scenario: 支付宝账单带卡种词，本机账户不带也能归位

- **GIVEN** 本机账户名为「交通银行」、`cardLast4 = "2203"`
- **WHEN** 分享原文含「付款方式 / 交通银行信用卡(2203)」并自动落库
- **THEN** 该笔流水落到「交通银行 (2203)」，MUST NOT 报「账户不存在」
- **AND** 本机账户名保持「交通银行」不变

#### Scenario: 本机账户带卡种词，原文不带也能归位并关联图标

- **GIVEN** 本机账户名为「中国银行储蓄卡」、`cardLast4 = "1122"`
- **WHEN** 导入含「中国银行 (1122)」的 CSV 或在原文里出现「中国银行(1122)」
- **THEN** 流水归到该账户，且 `auto` 图标反查命中「中国银行」品牌图标，
  MUST NOT 退回中性圆

### Requirement: 明细列表严格按交易时间倒序

**第 99 批**：所有按日分组展示流水的列表（首页明细、账户明细、分类明细、
标签明细、对方筛选结果）SHALL 使用三级排序
`ORDER BY localDate DESC, timestamp DESC, id DESC`。
`id` 仅作**同一秒内**的稳定 tie-breaker，MUST NOT 再作为同日内的时间代理
（自增 id 反映录入顺序，补记 / 导入时会与时间顺序相反，造成「跨天倒序、
同日正序」的观感错乱）。

`localDate` 保留为第一键的理由是**索引前缀 `Index(localDate, id)` 与日期头
分组口径一致**，不是逻辑必需：`localDate` 由 `timestamp` 经 `LedgerClock`
（固定 Asia/Shanghai）确定性派生，`timestamp` 本身已含日期。因此
MUST NOT 以「localDate 冗余」为由把第一键换成 `timestamp DESC` 却丢掉
`timestamp` 作为第二键；真正修复的是补上第二级 `timestamp DESC`。
按日分组统计（仅列日期头、`GROUP BY localDate`）的查询不受本条约束。

#### Scenario: 同日三笔按时间从晚到早

- **GIVEN** 同一 `localDate` 下三笔，时间 09:00 / 12:30 / 17:45:47，
  且录入顺序恰好是 09:00 → 12:30 → 17:45:47（id 递增）
- **WHEN** 打开首页明细列表
- **THEN** 显示顺序为 17:45:47、12:30、09:00，MUST NOT 因 id 倒序而颠倒
- **AND** 账户明细 / 分类明细 / 标签明细三个入口顺序一致

#### Scenario: 补记与导入不靠 id 猜时间

- **GIVEN** 先记当天 17:00 一笔，再补记当天 08:00 一笔（后者 id 更大）
- **WHEN** 查看明细
- **THEN** 17:00 仍排在 08:00 之上


### Requirement: 编辑流水保留导入来源且支持手动填写（第 128 批）

系统 SHALL 在 `RecordEditorViewModel` 的编辑态完整回填 `records.importSource` 与
`records.sourceId`，并在 `save()` 构造 `RecordEntity` 时原样写回；
MUST NOT 因使用者只调整分类 / 补齐描述或备注而把两列覆盖为 `null`。
只读详情页的「来源 · 编号」与 CSV 明文导出的 `importSource` / `sourceId` 两列
SHALL 在编辑后保持可读。

系统 SHALL 允许在记一笔里手动填写来源名与交易编号，复用既有两列，
MUST NOT 新增表字段、MUST NOT 新增 Migration、MUST NOT 存整段原文。
归一化规则 SHALL 由 `core/RecordSourceRules` 单一出口定义：
两者皆空写 `null / null`（普通手工流水，不参与唯一约束）；
一空一非空 SHALL 拦截并提示「来源与交易编号请同时填写或同时留空」；
两者皆有值 SHALL 在保存前查 `records(importSource, sourceId)` 复合唯一键，
编辑态查重 MUST 排除当前 `recordId`，
MUST NOT 依赖 SQLite 唯一索引抛原始异常给使用者。

#### Scenario: 自动记账流水改分类不丢来源

- **GIVEN** 一笔由支付宝分享落库的流水，带 `importSource=alipay` 与订单号
- **WHEN** 在明细里打开「编辑流水」，只把分类改成「餐饮 / 正餐」并保存
- **THEN** 详情页仍显示「来源 alipay · 订单号」，CSV 导出仍带两列
- **AND** 分类改动生效，余额如实重算

#### Scenario: 自定义来源手工填写

- **GIVEN** 新建一笔手工支出
- **WHEN** 点第二排「来源」chip，写来源名「京东」与编号「JD-20261203-9」并保存
- **THEN** 落库成功，chip 显示有值小圆点，详情页显示「来源 京东 · JD-20261203-9」
- **AND** 再次用同一来源名 + 编号保存另一笔时被拦截并提示重复

#### Scenario: 编辑态不改来源也能直接保存

- **GIVEN** 一笔带来源的流水
- **WHEN** 打开编辑、什么都不改直接点保存
- **THEN** 不误判「该来源与交易编号已存在」，保存成功


### Requirement: 优惠上界翻转（第 129 批）

系统 SHALL 允许优惠金额大于实付金额：`ExtraAmountRules.validate`
对 `discountCents` 只校验 `d > 0`，MUST NOT 以 `amountCents` 作上界，
MUST NOT 返回「优惠金额不能超过账单金额」。账单金额（原价）SHALL 由
`amountCents + discountCents` 推导。第 67 批把竞品手册的「账单金额」
错安到实付列，制造了「实付 5 / 优惠 10」被误拦的假阳性，本批显式翻转。
所有 `SUM(amountCents)` 统计 / 预算 / 图表 / 余额联动、CSV 列与
`duplicateKey()` SHALL 零改动；自动记账算术护栏与转账 `abs(fee) < amount`
SHALL 保持原样。额度、符号与校验细节以活跃 change
`add-discount-and-fee` 的 delta 为准。


### Requirement: 微信草稿原文优惠不丢（第 130 批）

自动记账的微信消费凭证草稿 SHALL 保留原文明确给出的优惠金额到
`discountCents`，MUST NOT 因「实付是推导候选」而一并丢弃。
实付仍 SHALL 由 `原价 − 优惠` 推导并标注需核对，微信 SHALL 恒只到草稿；
修改实付或显式清除优惠时 SHALL 丢弃优惠以保持
`原价 = 实付 + 优惠` 恒等式。落库 SHALL 仍过 `ExtraAmountRules.validate`，
所有 `SUM(amountCents)` 统计 / 预算 / 图表 / 余额联动 SHALL 零改动。
细则以活跃 change `text-intake-diagnosis` 的 `reporting-ui` delta 为准。


---
## 第 141 批归档补入（2026-12-04）

> 本节由 17 个活跃 change 的 delta 归档合入。**主 spec 原有的 Requirement 全部保留、零覆盖**：同名条目普遍含更晚批次的修订段落，
> 用 delta 整块替换会把旧正文写回去。以下仅补入「主 spec 既无同名标题、正文特征句也未出现」的原创需求。
> 每条标注来源 change；完整 delta 原文见 `openspec/changes/archive/2026-12-04-<change>/specs/`。

<!-- 归档来源: ff3-description-field -->
### Requirement: 交易描述独立字段
流水 SHALL 以独立可空 `description` 列保存「这笔干嘛的」，MUST NOT 拼进备注、MUST NOT 覆盖交易对方。

#### Scenario: Firefly III 导入三值分离

- **WHEN** 导入一行 FF3 交易，其 `description` 为「牛奶鸡蛋」、`notes` 为「另有信息」、对方为「虚拟-不记录」
- **THEN** 落库后 description / note / counterparty 三者各在各的，导入结果不静默丢弃 description

#### Scenario: 描述为空时主标题回退

- **WHEN** 明细列表渲染一条 description 为空、交易对方为「肯德基」的流水
- **THEN** 主标题显示「肯德基」，不显示空描述占位；description 有值时主标题改用描述，对方与分类退到副行

#### Scenario: 描述可空且可联想

- **WHEN** 使用者在记一笔不填描述、或在筛选/规则中输入描述关键词
- **THEN** 不强制填写；筛选与规则 MUST 支持「描述包含 / 为空 / 不为空」并给出限量联想

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 交易记录查看与编辑入口
点击一条记录 MUST 直接进入只读详情页；详情页 MUST 提供进入编辑、删除、报销 / 退款的一步入口，
删除与报销 MUST 保留二次确认与末尾重算。编辑态 MUST 把本记录引用的账户与交易对方置于候选最前，
且 MUST NOT 因排序改变选中项或静默改写账户。

#### Scenario: 查看并编辑
- **WHEN** 用户点击记录后点右上锁图标
- **THEN** 进入编辑态，字段按 id 精确回填，转出 / 转入账户显示在候选最前

#### Scenario: 不改直接保存
- **WHEN** 用户进入转账编辑、不修改任何字段并保存
- **THEN** 转出 / 转入账户与保存前完全一致

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 优惠校验不把实付列当上界（第 129 批）
`ExtraAmountRules.validate` SHALL 对 EXPENSE / INCOME 的 `discountCents`
只校验 `d > 0`，MUST NOT 校验 `d <= amountCents`，MUST NOT 返回
「优惠金额不能超过账单金额」。系统 SHALL 以
`originalCents(amountCents, discountCents) = amountCents + discountCents`
推导账单金额（原价），该值 SHALL 大于或等于实付。
MUST NOT 因此改写 `SUM(amountCents)` 统计口径、预算、图表、余额联动、
CSV 列定义或 `duplicateKey()`；自动记账的「原价 = 实付 + 优惠」算术护栏
SHALL 保持原样。转账 `abs(fee) < amount` SHALL 不受本条影响。

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 信用卡还款优惠以转账优惠表达
信用卡还款优惠 SHALL 以 `TRANSFER` + 负 `feeCents`（转账优惠）表达，
MUST NOT 给 `SETTLEMENT` 附加金额、MUST NOT 自动补一笔独立冲减流水。
口径依据一羽记账官方资产管理手册「还款相当于转账」与 CSV 手册
「手续费填写负数金额表示转账优惠」。
`SETTLEMENT` SHALL 保持退款 / 报销收回款的原语义不变。
系统 SHALL 在 UI 明示「转账金额填账单全额、优惠填差额」，
使转出实扣 = 账单全额 − 优惠、转入 = 账单全额、欠款归零。
该笔 MUST NOT 进收入概览与趋势双线（`TRANSFER` 天然不进 `StatRules`）。

#### Scenario: 还款优惠平账

- **WHEN** 账单 500.00、还款优惠 29.99，按「金额 500.00 / 转账优惠 29.99」记账
- **THEN** 转出账户减少 470.01、信用账户增加 500.00、欠款归零
- **AND** 收支统计不出现 29.99 的「收入」

#### Scenario: SETTLEMENT 不受污染

- **WHEN** 一笔退款 / 报销收回款带附加金额
- **THEN** `ExtraAmountRules.validate` 拒绝保存
- **AND** `linkedRecordId` 仍只指向原支出流水

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 切换月份或年份时列表默认刷新
切换查看周期 MUST 触发列表重新取数，标题与列表范围 MUST 同步；
系统 MUST NOT 用「记录尚未加载，继续下滑后再点一次」之类的提示把刷新责任转嫁给用户。
在全部时间模式下，月份仍 MUST 只作定位锚点、MUST NOT 注入月份过滤。
切月 MUST NOT 清空任何已设置的筛选条件。

#### Scenario: 月粒度切月
- **WHEN** 无筛选、月粒度下点左 / 右箭头或从年月选择器跳到另一月
- **THEN** 标题与列表立即变为该月，无需用户再点一次或先下滑

#### Scenario: 全部时间模式切月
- **WHEN** 有筛选且未设时间段时切月
- **THEN** 列表仍是全部时间的命中记录，并定位到目标月首条附近

#### Scenario: 目标月无记录
- **WHEN** 切到的月份没有任何命中记录
- **THEN** 列表为空且标题显示该月，MUST NOT 提示「尚未加载」

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 周期粒度切换不独占一行
「月 / 年」粒度切换 MUST 与月份 / 年份标题处于同一行，MUST NOT 独立占据第二行；
标题 MUST 单行显示，MUST NOT 因挤压与相邻控件重叠。

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 明细页单一周期源
明细页的表头周期、年月选择器、左右箭头基准、锚点与顶部概览隐藏判断 MUST 由 `RecordFilter`
派生出的单一周期（`displayYearMonth()` / `displayPeriodLabel()` / `displayGranularity()`）决定，
MUST NOT 再从 `_overview.yearMonth` 另存一份独立月份。
统计页下钻 MUST 覆盖月 / 年 / 多年三类周期，进入后表头与列表 MUST 显示同一周期；
下钻态切月 MUST 把时间范围换成目标月闭区间、保留其余筛选条件、并把「来自统计」转为普通筛选结果。
清空筛选 MUST 回到默认当前月窄视图并递增 `revision` 触发 Pager 重建，MUST NOT 留下下钻月份。
系统 MUST NOT 为修此问题新增按范围聚合查询或改动统计口径唯一出口。

#### Scenario: 统计页看 10 月跳转
- **WHEN** 明细页停在 11 月、统计页查看 10 月并下钻进入明细
- **THEN** 表头、年月选择器与列表同为 2026-10，顶部不出现 11 月数字

#### Scenario: 下钻态直接翻月
- **WHEN** 在统计下钻结果里点选 9 月
- **THEN** 列表变为 9 月、其余筛选条件仍在、来源标记转为「筛选结果」

#### Scenario: 清空筛选
- **WHEN** 用户点 ✕ 清空全部筛选条件
- **THEN** 表头与列表一起回到当前月默认窄视图，不再保留 10 月结果

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 明细页默认时间范围语义
无任何筛选条件时，系统 MUST 按用户选择的周期粒度（月 / 年）只显示当前月 / 当前年，
且顶部标题 MUST 与列表范围一致；存在任意筛选条件且未设置时间段时，系统 MUST 显示全部时间的命中记录；
显式时间段与统计页下钻带入的周期 MUST 优先于默认粒度。
周期粒度切换 MUST NOT 清空其它筛选条件；月份条 MUST 仅作定位锚点、MUST NOT 注入月份过滤。

#### Scenario: 刚进入明细页
- **WHEN** 用户首次进入明细页或清空筛选
- **THEN** 标题显示当前月（或当前年），列表只包含该周期的记录

#### Scenario: 有筛选但无时间段
- **WHEN** 用户设置了分类 / 账户 / 对方等筛选、时间范围留空
- **THEN** 列表显示全部时间的命中记录，摘要明示「全部记录」与命中数

#### Scenario: 统计下钻
- **WHEN** 用户从统计页按分类 / 对方 / 账户下钻
- **THEN** 明细页沿用下钻瞬间的月 / 年 / 多年周期，不受默认粒度影响

---

<!-- 归档来源: add-record-tags -->
### Requirement: 组合筛选支持按标签且不改既有聚合 SQL
`FilterValues` / `RecordFilter` SHALL 增加标签条件，
`RecordDao.pagedFiltered` SHALL 用 `EXISTS` 子查询按 `record_tags` 过滤，
MUST NOT 用 `LIKE` 模糊匹配标签，MUST NOT 修改既有 `SUM(amountCents)` 聚合 SQL
与统计口径唯一出口。无标签条件时 SHALL 与现在行为完全一致。
明细行、详情页与统计下钻 sheet SHALL 显示该笔的标签 chips，
MUST NOT 挤压金额与账户显示名。

#### Scenario: 按标签筛选

- **GIVEN** 「家用」标签下 8 笔流水分散在餐饮 / 居住 / 人情社交
- **WHEN** 筛选选「家用」
- **THEN** 列表恰为这 8 笔，跨分类都出现

#### Scenario: 名字相近不误命中

- **GIVEN** 存在标签「家用」与「家用支出」
- **WHEN** 只筛「家用」
- **THEN** MUST NOT 出现只挂「家用支出」的流水

---

<!-- 归档来源: detail-filter-and-transfer-edit -->
### Requirement: 统计下钻携带查看周期
从统计页带筛选跳转明细 SHALL 按下钻瞬间的统计粒度注入时间范围，
MUST NOT 沿用「不带时间 = 全部记录」的明细页默认语义。

#### Scenario: 月度视图下钻

- **WHEN** 统计页按月查看 2026-11，点分类扇区 / 图例或排行任意一维
- **THEN** 明细筛选带 20261101~20261130，chip 显示「时间：2026-11（来自统计）」

#### Scenario: 年度与多年视图下钻

- **WHEN** 统计页按年查看 2026、或按多年查看近 5 年
- **THEN** 明细分别带该年 1/1~12/31，或近 5 年整段；无界视图不带时间

#### Scenario: 覆盖全部下钻入口且可清空

- **WHEN** 从分类一级 / 二级、饼图扇区 / 图例、排行分类 / 收款方 / 账户跳转
- **THEN** 七类入口共用同一跳转出口与同一周期快照；进明细后清空时间即回全部记录，
  切月与已有筛选条件不丢失

---

<!-- 归档来源: detail-filter-and-transfer-edit -->
### Requirement: 编辑态账户按 id 精确回填
转账记录编辑 SHALL 按记录里的账户 id 精确显示转出 / 转入账户，
MUST NOT 因常用排序或归档状态静默替换账户。

#### Scenario: 冷门或归档账户仍可见

- **WHEN** 编辑一笔转账，其转出或转入账户是冷门账户或已归档账户
- **THEN** 该账户出现在可见候选里并标为选中；归档项附「（已归档）」标注

#### Scenario: 原账户已删除

- **WHEN** 记录引用的账户已被删除
- **THEN** 编辑页提示「原账户已删除，请重新指定」，保存前拦截，
  MUST NOT 静默兜底成常用账户

#### Scenario: 不改直接保存零变化

- **WHEN** 进入转账编辑后不改任何字段直接保存
- **THEN** 转出 / 转入账户字段与进入前完全一致

---

<!-- 归档来源: add-record-tags -->
### Requirement: 记一笔支持多选标签并回填编辑态
记一笔 SHALL 提供多选标签入口，一次可选多个标签并允许在弹层内新建标签；
编辑已有流水时 SHALL 回填该流水的标签，保存后 SHALL 整体替换关联
（`TagDao.replaceForRecord`），MUST NOT 追加导致重复。
新建时 SHALL 复用 `insertRecord` 已返回的 `Long` 作为 recordId，
MUST NOT 为此改动 `insertRecord` 签名或 `RecordEntity` 既有列。
标签弹层 MUST NOT 复用 `CategorySelectDialog`（该组件按收支类型过滤、
按分类 id 映射，与标签的全账本级 / 按名匹配契约不同）。

#### Scenario: 新建多标签

- **WHEN** 新建支出并选 3 个标签后保存
- **THEN** `record_tags` 恰有 3 行，重试保存不会变成 6 行

#### Scenario: 编辑回填

- **GIVEN** 一笔已有 2 个标签的流水
- **WHEN** 打开编辑
- **THEN** 两个标签处于选中态，取消一个再保存后只剩 1 行关联

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 详情页消费系统返回手势
详情页打开时，系统返回（含全面屏左滑返回）MUST 被内部页消费并回到明细列表，
MUST NOT 直接退出应用；顶部关闭图标与「返回列表」按钮 MUST 走同一返回出口。
系统返回 MUST NOT 接管返回动画、MUST NOT 拦截 predictive back 预览。

#### Scenario: 全面屏左滑返回
- **WHEN** 用户在只读详情页从左边缘右滑 / 触发系统返回
- **THEN** 回到明细列表，应用保持在前台

---

<!-- 归档来源: add-record-tags -->
### Requirement: 账单标签采用关联表多对多模型
系统 SHALL 建立 `tags` 定义表与 `record_tags` 关联表，`record_tags` 以
`(recordId, tagId)` 为复合主键，两个外键 SHALL 指向 `records.id` 与 `tags.id`
且均为 `ON DELETE CASCADE`，并 SHALL 建 `tagId` 索引。
一笔流水 SHALL 可挂多个标签，一个标签 SHALL 可挂多笔流水；标签为全账本级，
MUST NOT 按收支类型隔离，MUST NOT 影响分类的两级互斥模型与 `rootCategoryId`。
标签名 SHALL 唯一，MUST NOT 含逗号（CSV / Firefly / 回收站快照均以逗号分隔），
新建、改名与导入时 SHALL 统一校验并拒绝含逗号的名字，MUST NOT 静默截断。
删除流水 SHALL 由级联清掉关联；标签管理页默认 SHALL 用归档而非物理删除。

#### Scenario: 一笔流水挂多个标签

- **GIVEN** 一笔「人情社交」支出
- **WHEN** 记一笔时选了「给老婆」与「家用」
- **THEN** `record_tags` 有两条关联，分类仍只有一个
- **AND** 两个标签都能在各自的标签筛选里查到这笔

#### Scenario: 转账也能挂标签

- **GIVEN** 一笔转账无分类
- **WHEN** 打上「给老婆」标签
- **THEN** 关联正常写入，转账仍不进分类统计

#### Scenario: 标签名含逗号被拒

- **WHEN** 新建或导入名为「家用,旅行」的标签
- **THEN** 报错并列入导入报告，MUST NOT 被拆成两个、MUST NOT 静默截断

#### Scenario: 改名不产生重复

- **GIVEN** 标签「家用」已挂在 12 笔流水上
- **WHEN** 在管理页改名为「家庭」
- **THEN** 12 笔流水全部显示「家庭」，`tags` 表仍只有一行

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 转账手续费参与余额且不进收支
TRANSFER 流水 SHALL 以「转出扣 `amount + fee`、转入收 `amount`」
参与账户余额；手续费 MUST NOT 产生对应入账、MUST NOT 进收支统计。
`RecordDao.aggregateAccountDeltas` 与 `LedgerEngine.deltasFrom`
SHALL 同步该规则，MUST NOT 只改一处。`feeCents` 为负时 SHALL 表示
「转账优惠」并在 UI 明示。EXPENSE / INCOME / SETTLEMENT 的净变动规则
SHALL 保持 `from -amount` / `to +amount` 零改动。

#### Scenario: 转账带手续费

- **GIVEN** A 转 B 1000.00、手续费 5.00
- **WHEN** 重算余额
- **THEN** A 减少 1005.00、B 增加 1000.00
- **AND** 收支统计不含 5.00，UI 明示「手续费不计入收支」

#### Scenario: 负 fee 为转账优惠

- **WHEN** `feeCents = -300`（转账优惠 3.00）
- **THEN** 转出少扣 3.00，文案显示「转账优惠」而非「手续费」

---

<!-- 归档来源: detail-scope-and-record-page -->
### Requirement: 顶部月概览显示语义
明细页顶部「支出 / 收入 / 结余」月概览 MUST 仅在「无任何筛选条件、月粒度、单月窄视图」时显示；
年粒度、全部时间、显式时间段、统计下钻或任意筛选条件下，系统 MUST NOT 显示该组数字，
MUST 只保留 timeSummary() 的范围说明与筛选入口。
系统 MUST NOT 为隐藏态新增按范围的聚合查询，MUST NOT 把统计页数字并列搬入，
隐藏后 MUST NOT 留下空白占位；日头合计在跨范围态 MUST NOT 显示错月或 0 值。

#### Scenario: 统计下钻到别的月份
- **WHEN** 明细页停在 11 月、统计页查看 10 月并下钻进入明细
- **THEN** 列表为 10 月记录，顶部不出现 11 月的支出 / 结余数字，范围说明写明「时间：2026-10（来自统计）」

#### Scenario: 有筛选无时间段
- **WHEN** 用户设置筛选条件、时间范围留空
- **THEN** 顶部不显示月概览数字，范围说明明示「全部记录」与命中数

#### Scenario: 清空筛选
- **WHEN** 用户清空全部筛选回到默认月粒度
- **THEN** 顶部恢复显示当前月的支出 / 收入 / 结余

---


## 第 149 批历史留痕（已由第 150 批推翻，不作当前行为）

> `add-net-income-with-cost` 的一次性双录页、成本支出 `excludeFromStats = true`、
> `CostNet.balance` 减成本、v0.2.125 卸载重装、`check_cost_recovery.py` 均已作废，
> 详见 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`。
> 仍有效的只有数据层：四列快照、DB version 14、备份与全量 CSV 四列兼容，
> 这些已由第 150 批下述正式 Requirement 继承并重新定义。

## 第 150 批归档合并：中奖返款（add-prize-return-from-detail）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`。

### Requirement: 中奖返款由支出详情页发起并只新增一条流水

系统 SHALL 在支出流水的详情页提供与「报销 / 退款」**并列**的「中奖返款」入口。
支出本身 MUST 由既有「记一笔」原页面录入，是普通 `EXPENSE`，
`excludeFromStats` 由该页面决定，App MUST NOT 硬编码 `true`。

中奖时用户 SHALL 通过该入口提交**到账毛额**、到账账户、到账时间、收入分类，
系统 SHALL 在单个 `db.withTransaction` 内写入**恰好一条** `INCOME` 流水，
自动关联原支出，末尾 MUST 调用 `rebuildAllBalancesInternal()`。
没中奖时用户 MUST NOT 被要求进行任何后续操作。

系统 MUST NOT 生成 `SETTLEMENT` / `TRANSFER` 或任何第三条流水。
银行两笔流水 SHALL 与账本两笔流水逐笔一致。
新写方法 `recordPrizeReturn` SHALL 登记进
`scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`。

**理由**：没中奖时 10 元是真实支出；v0.2.125 把成本支出写死为「不计入收支」
导致统计里这 10 元凭空消失，是本批必须修掉的 bug。

#### Scenario: 没中奖，零后续操作

- **GIVEN** 用户用记一笔原页面记了支出 10.00（对方 / 描述 / 备注 / 标签齐全）
- **WHEN** 本次未中奖，用户不再进入详情页
- **THEN** 明细恰好 1 条 EXPENSE，账户 −10.00，统计支出 10.00 / 结余 −10.00
- **AND** 该支出未被标记为「不计入收支」

#### Scenario: 中奖 30 元，两条流水逐笔对齐

- **GIVEN** 原支出 10.00 在 t1 从账户 B 扣款，中奖款 30.00 在 t2 入账户 A
- **WHEN** 用户在原支出详情页点「中奖返款」并填到账毛额 30.00
- **THEN** 明细恰好 2 条：t1 / B / 10.00 / EXPENSE、t2 / A / 30.00 / INCOME
- **AND** `B −10.00`、`A +30.00`，净资产 `+20.00`，无第三条流水

#### Scenario: 到账小于成本仍放行

- **GIVEN** 原支出 10.00
- **WHEN** 用户填到账 5.00 并保存
- **THEN** 两条流水均落库，净资产 −5.00，MUST NOT 被当作非法输入拒绝

---

### Requirement: 返款四列定义唯一且与 SETTLEMENT 语义隔离

系统 SHALL 在返款 `INCOME` 行上写入四个字段，其语义 MUST 唯一：

| 字段 | 定义 |
|---|---|
| `costCents` | 关联成本支出的金额**快照**，恒正 Long 分，MUST 可大于 `amountCents` |
| `costRecordId` | 指向成本 `EXPENSE` 的 id，**仅溯源**，MUST NOT 参与金额运算 |
| `costCategoryId` / `costRootCategoryId` | 成本支出的分类快照，净支出按它归类 |

`linkedRecordId` SHALL 保持 `null`：它是 `SETTLEMENT` 专用字段（指向被冲减的
原支出），与返款方向相反，两者 MUST NOT 复用或混用。
四列 SHALL 是历史快照：原支出后续被编辑 / 删除 MUST NOT 回写返款流水。

**理由**：使用者第 4 点明确「数据库架构要合理、定义清晰」。
四列自带金额与分类快照，使顶层与分类维度净结果都能单表 `SUM` 派生，
零 JOIN、零依赖原支出是否还在主表；复用 `linkedRecordId` 会逼统计层靠
`type` 猜方向，删除 / 恢复 / 备份重建都容易串味。

#### Scenario: 删除原支出后返款流水仍自洽

- **GIVEN** 返款 INCOME 已关联某成本支出
- **WHEN** 成本支出被删进回收站
- **THEN** 返款四列不变、净结果仍按快照派生，MUST NOT 因 JOIN 不到原支出而变 0

#### Scenario: 同一原支出只允许一条返款

- **GIVEN** 某支出已存在返款 INCOME
- **WHEN** 用户再次进入详情页
- **THEN** 入口 MUST 提示「已记录中奖返款」并跳查看，MUST NOT 再插入第二条

---

### Requirement: 返款字段默认继承原支出且可改

返款 INCOME 的交易对方 / 描述 / 备注 / 标签 SHALL 默认继承原支出的值，
用户 SHALL 可在返款表单中修改，落库 MUST 按修改后的值。
标签 SHALL 走既有 `setRecordTags` 绑定路径，与既有写入同一事务口径。

**理由**：彩票场景下对方（投注站 / 兑奖机构）通常不变，默认继承省一次输入；
可改是为了兼容「兑奖方与购买方不同名」的真实情况。

#### Scenario: 继承后改对方

- **GIVEN** 原支出对方为「体彩 3201 网点」
- **WHEN** 打开返款表单并把对方改为「省体彩中心」
- **THEN** 返款流水对方为「省体彩中心」，原支出对方不变，标签按改后值绑定

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：带成本净结果以两条银行对齐流水落库（第 149 批）。


---

## 第 157/158/161 批归档合并

> 归档日期 2026-12-07。第 157 批（退款可指定时间 + 刷卡金返还案例）、
> 第 158 批（权益钱包优先抵扣 + 立减金案例，改表 14→15）、
> 第 161 批（分类占比卡收支切换，零改表）的 delta 已逐条合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 修订留痕见
> `openspec/changes/archive/2026-12-07-*`。同名 MODIFIED 已在上方整块替换；
> REMOVED「分类占比卡提供分类管理短跳转」已从 reporting-ui 删除。

### Requirement: 报销 / 退款流水时间 MUST 可由调用方指定

`SETTLEMENT` 流水的 `timestamp` / `localDate` / `yearMonth` SHALL 由
调用方传入的 `atEpochMilli` 派生，MUST NOT 固定为写入时刻。
`DetailViewModel.settle()` SHALL 暴露 `atEpochMilli` 参数（默认当前时刻，
保持既有调用兼容），退款对话框 SHALL 显式传入使用者选中的日期与时间。
既有校验 SHALL 零改动：累计退款 ≤ 原支出 `amountCents`、
到账账户与原支出同币种、`linkedRecordId` 指向原支出、
继承原支出 `excludeFromStats`、金额恒正 Long 分、单事务末尾重算余额。

**理由**：信用卡刷卡金返还等场景在银行账单里是带确切时分的独立流水，
写死当前时刻会让账本明细与银行逐笔对不上；`recordSettlement` 早已支持
任意时间，只是 UI 层没接出来，属真 bug 而非新口径。

#### Scenario: 选历史时间对齐银行流水

- **GIVEN** 一笔消费 18 元，银行 2026-12-01 12:14 有一条 `-¥0.18` 刷卡金返还
- **WHEN** 进该支出详情页点「报销 / 退款」填 0.18、日期时间选 12-01 12:14
- **THEN** 生成 SETTLEMENT 的 `timestamp` / `localDate` 与 12-01 12:14 一致
- **AND** 明细页显示该时间，统计支出 `18 − 0.18 = 17.82`

#### Scenario: 跨月归集按到账月

- **GIVEN** 原支出在 11 月、退款实际发生在 12 月
- **WHEN** 退款时间选 12 月某日
- **THEN** 退款按 12 月归集，与第 148 批「退款发生月体现」口径一致
- **AND** 累计口径仍为净支出 17.82

#### Scenario: 既有限额校验不被放宽

- **GIVEN** 原支出 100、已退 100
- **WHEN** 再填任意时间发起退款
- **THEN** Repository 返回 null、账本不变、不新增流水

---

### Requirement: 权益钱包优先抵扣且同笔支付组独立成列

系统 SHALL 新增 `recordWalletOffset` 写方法，支持从「充值 / 储值卡」
（PREPAID）权益账户优先抵扣一笔 EXPENSE：

- `walletUsed = min(权益账户当前余额, 账单原价)`，权益账户 MUST NOT 透支
- `walletUsed == 原价`（100% 抵扣）：SHALL 只插 **1 条** `EXPENSE`，
  `amountCents = 原价`，`fromAccountId = 权益账户`
- 否则：SHALL 插 **2 条** `EXPENSE`，权益条 `walletUsed`、实付条
  `原价 − walletUsed`，分别挂权益账户与实付账户
- 两条 SHALL 共享新增列 `paymentGroupId`（UUID 字符串）、同一时间、
  分类、对方、描述、备注与标签；同事务、失败全回滚、末尾重算余额

`paymentGroupId` SHALL 是独立新列，MUST NOT 复用 `linkedRecordId`
（SETTLEMENT → 被冲减原支出）或 `costRecordId`（返款 INCOME → 成本支出）。
账户 SHALL 校验存在、未归档、与实付账户同币种。
本批 `AppDatabase.version` SHALL 14→15；按项目稳定版前既定口径
**不注册 Migration**（实施期核查修正），覆盖安装需卸载重装再导入备份。

**理由**：使用者明确「立减金充足时 100% 优先、最后一笔才混合」，
且「返的立减金是我们的钱，换了个账户」。一个字段两种方向相反的关联
会让详情页「退款记录」与「中奖返款摘要」串台（第 150 批教训）。

#### Scenario: 100% 抵扣

- **GIVEN** 立减金账户余额 1000，一笔消费原价 200
- **WHEN** 选「用立减金抵扣」并保存
- **THEN** 只插 1 条 EXPENSE 200 挂立减金账户，余额变 800
- **AND** 信用卡账户无新增流水，与银行存款侧零流水一致

#### Scenario: 最后一笔混合

- **GIVEN** 立减金账户余额 30，一笔消费原价 200
- **WHEN** 选「用立减金抵扣」并保存
- **THEN** 插 2 条 EXPENSE：30 挂立减金、170 挂信用卡，共享 `paymentGroupId`
- **AND** 银行 `−170` 与信用卡账户逐笔对齐，立减金余额归 0

#### Scenario: 余额为 0 或跨币种

- **GIVEN** 权益账户余额为 0、已归档或与实付账户币种不同
- **WHEN** 发起抵扣
- **THEN** 明确拒绝、账本不变、MUST NOT 生成透支流水

---

### Requirement: 账户分别逐笔对账

信用卡 / 银行类账户 SHALL 与银行流水逐笔一致；权益账户 SHALL 与
支付宝立减金明细逐笔一致。MUST NOT 要求两类账户流水条数相等 ——
100% 权益抵扣时银行侧本就没有流水，账本也不在该账户生成记录。

**理由**：第 150 批彩票场景是「两个真实银行账户逐笔相等」，
本批一个账户是账本内部权益账户，强行凑条数会凭空造流水。

#### Scenario: 车险全流程

- **GIVEN** 车险信用卡支出 5000，返立减金 1000
- **WHEN** 用既有「报销 / 退款」入口填 1000、到账改选立减金账户
- **THEN** 信用卡明细仅 `−5000` 一条、立减金账户 `+1000` 一条
- **AND** 统计车险开销 4000（第 148 批退款净额口径）

---

### 归档附注 · 第 157 批 · 第 159 批真机修复修订（v0.2.136）

`recordSettlement` 的 `atEpochMilli` 写库路径零改动；
本批只修 UI 层「时间选不了」与「返回栈」两处回归，
时间参数 MUST 仍由调用方显式传入且真正落库，MUST NOT 借修复退回
`System.currentTimeMillis()`。详见 `reporting-ui` delta 的同名章节。

---

---

## 第 163/164 批归档合并

> 归档日期 2026-12-07。第 163 批（储值卡返红包 `giftRecordId` 独立成列 +
> 四类关联反向展示 + 关于页第 6 条案例，改表 15→16）、
> 第 164 批（真机回归修正：编辑派生流水不再抹掉 8 列关联，
> 零改表）的 delta 已逐条合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / 实施期勘误见
> `openspec/changes/archive/2026-12-07-add-gift-rebate-from-detail/`。
>
> **版本留痕按批次**：第 163 批首版 `v0.2.139`（改表 15→16，装前导出、
> 卸载重装再导入）；第 164 批 `v0.2.140`（零改表，从 `v0.2.139`
> 可直接覆盖安装）。两条版本 Requirement 原样保留作历史快照，
> **现行版本与安装口径**以 `scripts/version_contract.py` 与
> `.github/workflows/release.yml` 单一真相为准。
> 真机 `v0.2.139` 8 项 / `v0.2.140` 8 项按使用者「可以归档」做
> **组级确认**回填，非逐条点验（同第 140/150/151 批口径）。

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

---

## 第 169 批归档合并（账户期初余额起算日，DB 16→17）

### Requirement: 账户期初余额带可空起算业务日

`AccountEntity` SHALL 提供 `initialBalanceDate: Int?`（`yyyyMMdd`，
与 `RecordEntity.localDate` 同格式，`null` = 未指定）。
该字段 SHALL 表示**期初余额的起算业务日**，MUST NOT 表示账户创建时刻、核对动作时刻
或任何绝对时刻；MUST NOT 复用 `lastReconciledAt`（那是事件时间，两类语义）。

`LedgerEngine.computeBalances` SHALL 保持
`initialBalanceCents + 全部流水增量 + 调整` 算法零改动；
起算日 MUST NOT 参与任何余额运算、`balanceCents` 重建、
收支统计 SQL、`SettlementNet` / `CostNet`、账单周期 `period.contains` 判断。
系统 MUST NOT 因「起算日晚于已有最早流水」而拦截或自动修正（那是手工业务标注）。

`AppDatabase.version` SHALL 升为 **17**，`Migrations.ALL` SHALL 保持空
（稳定版前零注册口径，第 163 批实施期勘误），`MigrationContractTest` 零改动。

**理由**：使用者「不是从资产 0 就开始记账」，期初余额缺一个起算日就说不清
「这个余额是哪一天的快照」。全仓 40 处 `localDate` / `yearMonth` 比较都是
`Int` 日历日口径；完整时间戳 `Long?` 在 SQL 无 Java 时区、且账户期初根本不参与
账单日 `timestamp` 精筛，会引入第二套时间口径，按避免架构腐化的口径不采用。

#### Scenario: 起算日不影响余额

- **GIVEN** 某账户期初 ¥1000、起算日 2026-01-01，之后有 3 笔流水
- **WHEN** 把起算日改成 2025-06-01 或清空为「未指定」
- **THEN** `balanceCents`、净资产、统计收支逐分不变
- **AND** 详情页仅文案变化，MUST NOT 触发任何重算

#### Scenario: 类型与可空性

- **GIVEN** 全仓 `AccountEntity` 定义
- **WHEN** 检查字段声明
- **THEN** 为 `Int? = null`，MUST NOT 出现 `Long?` / `Instant` / 非空默认值
- **AND** `Migrations.ALL` 仍为空、`version = 17`
