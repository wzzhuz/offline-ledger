# 技术设计（第 149 批）

## 1 现状核查（走 GitHub API 读远端 HEAD `ce9a2ff9`）

| 位置 | 现状 |
|---|---|
| `RecordEntity` | 有 `linkedRecordId`，语义为「SETTLEMENT 指向被冲减的原支出」；有 `excludeFromStats`、`discountCents`、`feeCents`、`categoryId` / `rootCategoryId` |
| `LedgerRepository.recordSettlement` | 生成 SETTLEMENT，`toAccountId` 可改、同币种校验、`excludeFromStats` 继承原支出 |
| `StatRules.SQL_STAT_RELEVANT` | `type IN ('EXPENSE','INCOME') AND excludeFromStats = 0` |
| `AppFacts.MECHANISMS` | 已有「不计入收支」条：「只从收支报表 / 预算 / 趋势里摘出去，账户余额照算」 |
| `SettlementNet`（第 148 批） | 纯 JVM 展示层减法，既有 6 条收支聚合 SQL 一行不动 |
| `RecordDao` | 6 条收支聚合 + 3+3 条 SETTLEMENT 聚合；`settlementTotalFor` 按 `linkedRecordId` 反查 |
| `BackupPayload.BackupRecord` | 带 `linkedRecordId`；全量 CSV `RECORDS` 表头带 `linkedRowKey`，`FullCsvPlanner` 按 rowKey 重映射 |
| `docs/页面优化经验与避坑指南.md` | §3.4「一个字段要同时表达两种含义时，就该拆了」；§7.114 关于页举例；§1.1 转义换行 |

结论：**不需要新建机制**。「明细可见 + 余额照算 + 报表摘出」是既有 `excludeFromStats`，
第 148 批又证明了「新增只读聚合 + 纯 JVM 减法」可以不碰既有 SQL。
本批只补「INCOME 行自描述成本与净结果」这一块。

## 2 为什么改表比零改表架构更清晰（回答使用者第 1 问）

零改表方案是让 `INCOME` 通过 `linkedRecordId` 指向成本 `EXPENSE`，
再用 `JOIN` 反推抵扣额。看似省事，实际有三处架构退化：

1. **一字段两义**：`linkedRecordId` 现有语义是「退款/报销收回款 → 被冲减的原支出」，
   方向是 SETTLEMENT 指向 EXPENSE、金额是冲减额。新用法是「收入 → 成本支出」，
   方向相反、含义是本金。同一个字段两种语义，正是踩坑清单 §3.4 记录的坑
   （当时症状是「两个语义共用一个 `sortOrder`，拖一下全表串味」）。
2. **统计要 JOIN 并猜 type**：抵扣额得写成
   `JOIN records cost ON r.linkedRecordId = cost.id WHERE r.type='INCOME' AND cost.type='EXPENSE'`，
   还要额外排除「恰好也用 linkedRecordId 的 SETTLEMENT」。口径散在 SQL 里，
   第 148 批才刚把「同一屏两套真相」收敛掉，不应再开一条会漂移的路径。
3. **语义易被误读**：成本支出详情页的「退款记录」块按 `type='SETTLEMENT'` 查，
   不会显示这条 INCOME；用户会看到「这笔支出被关联了，但退款记录是空的」。

改表方案让**金额、配对、分类自包含**：INCOME 行自己带 `costCents` / `costRecordId` /
`costCategoryId` / `costRootCategoryId`。统计只需在同一张表聚合，不 JOIN、不按 type 猜关联。
这与项目既有原则同构——流水冗余 `localDate` / `yearMonth` / `rootCategoryId`，
用少量冗余换查询简单与口径唯一。

`costRecordId` 只用于详情页「对应成本流水」跳转与溯源，**不参与任何金额运算**。
`costCategoryId` / `costRootCategoryId` 只用于净支出归类，**不参与账户余额**。
四类信息各管一件事，避免第二种一字段两义。

代价（使用者明确不考虑工作量）：Entity / Trash / 备份 DTO / 全量 CSV 表头与
Planner / 恢复链路 / 静态检查 / 单测全过一遍；稳定版前需卸载重装。
`project.md`「稳定版前的版本策略」显式允许数据结构自由调整，
且「任何阶段 MUST NOT 以会破坏升级为由否决数据结构调整」，故不构成冲突。

## 3 数据模型（零新增表、零新增 RecordType）

`records` 与 `trash` 各加四列：

| 列 | 类型 | 语义 |
|---|---|---|
| `costCents` | `Long?` | 仅 INCOME 可非空；恒正，单位分；可大于、等于或小于 `amountCents` |
| `costRecordId` | `Long?` | 仅 INCOME 可非空；指向同事务写入的成本 EXPENSE 行 id，不参与金额运算 |
| `costCategoryId` | `Long?` | 仅 INCOME 可非空；复制成本 EXPENSE 的分类 id，用于净支出归类 |
| `costRootCategoryId` | `Long?` | 仅 INCOME 可非空；复制成本 EXPENSE 的一级分类，用于按大类统计净支出 |

`linkedRecordId` 保持原义，MUST NOT 被复用。
`amountCents` 仍是银行到账原值（30 / 10 / 5），MUST NOT 写成净额 20 / 0 / −5——
账户余额真相源是 `SUM(amountCents)`，改了就和银行流水对不上。
`AppDatabase.version` 按稳定版前口径重置 / 不注册 Migration，
`SeedData` 与 `Migrations.ALL` 同步核对。

## 4 写路径

```
insertNetIncomeWithCost(
    costAccountId, costCents, costAt, costCategoryId, costRootCategoryId,
    incomeAccountId, incomeCents, incomeAt, incomeCategoryId, incomeRootCategoryId,
    note, ...
): Long = db.withTransaction {
    require(costCents > 0L && incomeCents > 0L)   // 到账 < 成本放行
    require(两账户同币种)
    val costId = insert(EXPENSE, from=costAccountId, amount=costCents,
                        timestamp=costAt, category=costCategoryId,
                        root=costRootCategoryId, excludeFromStats=true, ...)
    val incomeId = insert(INCOME, to=incomeAccountId, amount=incomeCents,
                          timestamp=incomeAt, category=incomeCategoryId,
                          root=incomeRootCategoryId, costCents=costCents,
                          costRecordId=costId,
                          costCategoryId=costCategoryId,
                          costRootCategoryId=costRootCategoryId, ...)
    rebuildAllBalancesInternal()
    incomeId
}
```

- 写方法 MUST 登记进 `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`。
- 两条流水 MUST 由 `withResolvedRoot` 解析分类、继承账户币种。
- 失败 MUST 整体回滚，账本零变化。
- 成本支出的 `excludeFromStats = true` 是既有能力的新用法，spec MUST 写「理由」，
  防止将来被当 bug 改掉。
- 净支出是展示派生值，MUST NOT 额外插入第三条流水。

## 5 统计与展示出口（照第 148 批清单）

新增纯 JVM `engine/CostNet.kt`。聚合层 MUST 同时取回两个量：

```
costIncomeGrossCents = SUM(amountCents) WHERE type='INCOME'
                       AND costCents IS NOT NULL AND excludeFromStats = 0
costCents           = SUM(costCents)   WHERE 同一条件
```

纯 JVM 派生：

```
costNetIncome  = (costIncomeGrossCents - costCents).coerceAtLeast(0)
costNetExpense = (costCents - costIncomeGrossCents).coerceAtLeast(0)
incomeDisplay  = totalIncome - costIncomeGrossCents + costNetIncome
expenseDisplay = SettlementNet.netExpense(grossExpense, settlement) + costNetExpense
balance        = SettlementNet.balance(totalIncome, grossExpense, settlement) - costCents
```

MUST NOT 直接用 `totalIncome − totalCost` 再钳到 0：
若账本还有普通收入 100 元，成本 10 / 到账 5 时正确结果是「收入 100 / 支出 5 / 结余 95」，
直接钳到 0 会把普通收入也吃掉。
MUST NOT 直接改 `SettlementNet`，用组合而非改写，保留第 148 批回归面。

新增只读聚合（按月 / 按日 / 按区间 / 按币种），返回 `costIncomeGrossCents` 与 `costCents`；
分类聚合 SHALL 额外按 `costCategoryId` / `costRootCategoryId` 归集 `costNetExpense`，
按 INCOME 自身分类归集 `costNetIncome`。
既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、`StatRules.SQL_STAT_RELEVANT` 一行不动。

统一出口清单：明细页顶部收入 / 支出 / 结余 / 日头、统计页总收入 / 总支出 / 日均 /
进度条 / 排行分母 / 趋势收入线 / 支出线 / 净结余线、分类占比与预算。
MUST NOT 出现「收入 30」与「净收入 20」两套数同屏；
MUST NOT 出现「收入 5」与「支出 10」两套数同屏。

**跨月口径**：净结果按到账月 t2 归集，与第 148 批「退款发生月体现」同构。
t1 月统计结余 0 而账户 −10；t2 月统计按净结果体现，累计恒等于 `到账 − 成本`；
分月统计与账户变动不同步是「不计入收支」既有语义的延伸，逐笔对账靠明细与账户余额。

## 6 关于页举例（`AppFacts.MECHANISMS` 新增一条）

标题「本金回收怎么记」，正文按 §7.114 拆短行、转义 `\n`、每行 ≤28 字：

```
例：B 付款 10，A 到账 30
记一笔 → 本金回收，填两个数
成本 10 记 B，到账 30 记 A
时间分别填银行那两笔的时刻
· 明细仍是 2 条，和银行逐笔对
· 统计只认净收入 20，支出 0
中奖 10 记零收入，中奖 5 记支出 5
```

- 词与 UI 逐词对齐：本金回收 / 成本 / 到账 / 净收入 / 净支出。
- MUST NOT 承载 `costCents` / 阈值 / 备份兼容 / 完整口径链等设计口径。
- `AppFacts` 是单一真相，规则页与提示词不需要改。
- 写完 MUST 跑 `scripts/check_kotlin_strings.py`；
  `check_about_and_launcher.py` 与 `AppFactsTest` 补条目断言。

## 7 备份 / CSV / 静态契约

| 处 | 改动 |
|---|---|
| `RecordEntity` / `TrashEntryEntity` | 加四列 |
| `BackupPayload.BackupRecord` | 加四字段，带默认值让旧备份缺键解析为 null |
| 全量 CSV `RECORDS` 表头 | 加 `costCents` / `costRowKey` / `costCategoryKey` / `costRootKey`；不写 rowid |
| `FullCsvPlanner` | 按 `costRowKey` 重映射回 `costRecordId`；按分类稳定键映射 `costCategoryId` / `costRootCategoryId` |
| `scripts/check_transaction_annotations.py` | `WRITE_METHODS` 增新写方法 |
| `scripts/check_archive_state.py` | 白名单加本 change |
| `check_about_and_launcher.py` / `AppFactsTest` | 断言新举例条目 |
| 新增静态断言 | 锁「到账 < 成本放行」，MUST NOT 锁死 `require(income >= cost)` 旧边界 |
| `app/build.gradle.kts` `defaultVersionName` + `EXPECTED_VERSION` | 同步 `0.2.125` |

## 8 版本与装包

- `0.2.125`；零新增依赖、零新增权限、零 `INTERNET`。
- **改表 → 稳定版前需卸载重装**：装前 MUST 先导出加密备份或全量 CSV，
  重装后导入重建；覆盖安装会开库失败。Release body 追加醒目提示。
- 沙盒无 Android SDK，走 GitHub Actions 在线编译；CI 全绿 MUST NOT 替代真机观感与逐笔对账。

## 9 考虑过的其他方案

| 方案 | 原因 |
|---|---|
| **采用**：INCOME 行自描述成本 / 配对 / 成本分类，改表 | 字段语义单一；金额、配对、分类自包含；统计单表聚合不 JOIN；净亏损可按成本分类进支出 |
| 3 笔含 SETTLEMENT（上一轮方案） | A 账凭空多一条本金回收流水，银行第二笔明明是到账原值，逐笔对不上 |
| 复用 `linkedRecordId` 零改表 | 一字段两义 + 关联方向相反（§3.4），统计须 JOIN 猜 type，口径会漂移 |
| 两笔直记（支出 10 + 收入 30 / 10 / 5） | 报表 30 收 / 10 支或 5 收 / 10 支，不符净结果诉求 |
| 只记净结果 20 / 0 / −5 | A 少 10、B 多 10，账户与银行对不上 |
| 把 `amountCents` 写成净结果 | 账户余额 ≠ 银行流水，且余额真相源被改坏 |
| 复用 `discountCents` 表达本金 | 支出侧是「实付 + 优惠 = 原价」，收入侧要减，一字段两义且方向相反 |
| 独立 `cost_links` 配对表 | 关系表最规范，但统计每次 JOIN、FK 拓扑再长一层；项目阶段 6b 刻意把四表收敛成两表，不为结构纯度冒风险 |
| 新增 `RecordType`（如 PRIZE / NET_INCOME） | 污染 `StatRules` 唯一口径与备份 / CSV 格式，改动面远大于收益 |
| 把成本记成 `TRANSFER` | 会再扣一次 B，账户流水重复 |
| 把净亏损记成「负收入」 | 使用者明确说「实际支出 5 元」；负收入会让支出合计、预算、分类占比都看不到 5 元 |
| 到账 < 成本时拒绝 | 第 4 点边界调整已明确必须支持「支出 10、中奖 5、实际支出 5」 |

## 10 已知遗留（登记，不修）

- 成本 / 到账为 0 或负数仍拒绝（`amountCents` 恒正为项目金额铁律）。
- 跨币种不做（沿用既有同币种校验）。
- 收支账户相同也可用，只是表单允许两处选同一账户，不额外拦截。
- 分月统计与账户变动不同步见 §5，属既有语义延伸，不新增按范围聚合以外的口径。
