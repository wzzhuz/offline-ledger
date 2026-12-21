## MODIFIED Requirements

### Requirement: 账户期初余额带可空起算业务日

（`add-account-initial-balance-date` 归档后本条成为 `specs/` 现行文本；本 change 写修改后的**完整要求文本**。）

`AccountEntity` SHALL 提供 `initialBalanceDate: Int?`（`yyyyMMdd`，与 `RecordEntity.localDate` 同格式，`null` = 未指定）。该字段 SHALL 表示**期初余额的起算业务日**，MUST NOT 表示账户创建时刻、核对动作时刻或任何绝对时刻；MUST NOT 复用 `lastReconciledAt`。

`LedgerEngine.computeBalances` SHALL 保持 `initialBalanceCents + 全部流水增量 + 调整` 算法零改动；起算日 MUST NOT 参与任何余额运算、`balanceCents` 重建、收支统计 SQL、`SettlementNet` / `CostNet`、账单周期 `period.contains` 判断。系统 MUST NOT 因「起算日晚于已有最早流水」而拦截或自动修正。

**唯一例外（本 change 新增）**：仅「导入中行流水」在**预览二次确认后**的单个 `db.withTransaction` 内，SHALL 显式改写 `initialBalanceCents` 与 `initialBalanceDate` 以把记账起点前移；后台、冷启动、其它导入路径、任何按日期切段的算法 MUST NOT 改写二者。改写 MUST 与流水写入同处一个事务，任一步失败整体回滚。

`AppDatabase.version` SHALL 保持 **17**，`Migrations.ALL` SHALL 保持空。

**理由**：使用者「不是从资产 0 就开始记账」，期初余额缺起算日说不清是哪天快照；补录更早流水时又必须能前移起点，但不能把「自动修正」放开成后台行为，否则真相源会被静默改掉。

#### Scenario: 起算日不影响余额
- **GIVEN** 某账户期初 ¥1000、起算日 2026-01-01，之后有 3 笔流水
- **WHEN** 把起算日改成 2025-06-01 或清空为「未指定」
- **THEN** `balanceCents`、净资产、统计收支逐分不变
- **AND** 详情页仅文案变化，MUST NOT 触发任何重算

#### Scenario: 中行导入在同一事务内前移起点
- **GIVEN** 账户期初 888.88 元、起算日 2016-05-06，一份校验通过的中行流水含 2016-05-05 支出 9999.99 元
- **WHEN** 使用者在预览二次确认后导入
- **THEN** `initialBalanceCents` 变为 1088887 分、`initialBalanceDate` 变为 20160505，且两处改写与流水写入同事务提交
- **AND** 期末账面余额逐分不变

#### Scenario: 非导入路径不得改写
- **GIVEN** 冷启动、加密备份恢复、全量 CSV 包重建、Firefly III 导入、自动记账任一路径
- **WHEN** 检测到某账户起算日晚于其最早流水
- **THEN** 系统 MUST NOT 改写 `initialBalanceCents` / `initialBalanceDate`，MUST NOT 弹自动修正提示

## ADDED Requirements

### Requirement: 中行流水导入单事务写入与起点前移

系统 SHALL 在一次 `db.withTransaction` 内按「更新 `accounts.initialBalanceCents` / `initialBalanceDate` → 逐行写入流水 → 末尾一次 `rebuildAllBalancesInternal()`」顺序完成中行流水导入；MUST NOT 拆成多个事务，MUST NOT 直接写 `balanceCents`，MUST NOT 生成 `BalanceAdjustment` 或虚拟支出。

新期初 SHALL 由 `B₀ = B − Δ_R` 计算（`B` = 当前期初分，`Δ_R` = 本批次该账户收入分 − 支出分）；新起算日 SHALL 取导入区间最早交易日，`yyyyMMdd`。任一行非法、账户歧义、校验失败或写入异常 SHALL 使期初、起算日、流水整体回滚，账本零改动。

**理由**：`balanceCents` 是可重建缓存，`initialBalanceCents` 才是真相源；拆事务会在中途留下「起点已改、流水没进」的错账。

#### Scenario: 样例终值守恒
- **GIVEN** B=88888 分、Δ_R=−999999 分、原有流水净变动为 0
- **WHEN** 导入成功
- **THEN** B₀=1088887 分、账面余额仍为 88888 分，逐分不变

#### Scenario: 中途失败整体回滚
- **GIVEN** 一份 5 行中行流水，第 4 行二级分类在本机不存在
- **WHEN** 确认导入
- **THEN** 事务回滚，期初、起算日、前 3 行流水全部未写入，`balanceCents` 与导入前一致

### Requirement: 中行流水幂等键与重叠疑似匹配

系统 SHALL 为中行流水派生 `importSource="BOC"` 与稳定 `sourceId`：`BOC|<cardLast4>|YYYYMMDDHHmmss|<amountCents>|<balanceCents>|<交易名称>`，并复用 `recordDao.countByImportSource` 与 `countDuplicate` 去重。账户 SHALL 由使用者在预览里选定并按 `(name, cardLast4)` 复合匹配；同名多卡未指定尾号 SHALL 报错整批拒，MUST NOT `firstOrNull`。与已有流水重叠 SHALL 复用「金额 + 账户 + ±1 天」疑似匹配逐笔勾选，MUST NOT 自动合并或删除。

**理由**：中行 PDF / 文本没有稳定流水号列，且样例卡号全 0 脱敏，无法自动反查账户；静默挂到第一张同名卡是第 63 批已踩过的坑。

#### Scenario: 重复导入
- **GIVEN** 同一份中行流水已成功导入一次
- **WHEN** 再次导入
- **THEN** `written = 0`，期初与起算日 MUST NOT 二次改写，结果摘要显示「全部跳过」

#### Scenario: 同名两卡歧义
- **GIVEN** 本机有两张「中国银行」尾号 9565 / 7375，预览未指定尾号
- **WHEN** 确认导入
- **THEN** 整批拒绝并提示「账户不唯一，请指定卡号后四位」，账本零改动

#### Scenario: 重叠一笔
- **GIVEN** 本机已有一笔 2016-05-05 支出 9999.99 元
- **WHEN** 导入含同额同日流水的中行文件
- **THEN** 预览列出疑似匹配并默认勾选跳过，使用者可逐笔改为「仍导入」


## ADDED Requirements

### Requirement: 中行内部转账导入后扫描配对

系统 SHALL 在设置页提供独立于导入的「识别内部转账」入口：扫描**全库**
`importSource = 'BOC'` 且 `type ∈ {EXPENSE, INCOME}` 的 active 记录，
可重跑、可跨文件跨年份找对；MUST NOT 按导入批次或文件名匹配。
`importBocStatement` SHALL 仍只写 `EXPENSE/INCOME`，配对 MUST NOT 混进导入事务。

**强命中** SHALL 同时满足四条才自动配：

1. 库中**确实存在**另一笔 BOC 流水：金额分相同、方向相反、`|localDate 差| ≤ 1` 天、
   两笔落在不同账户、币种一致；
2. 支出侧「对方卡号/账号」尾 4 位命中**收入侧账户**的 `cardLast4`（或反向命中）；
   `----` / `**` 等脱敏占位 SHALL 视为未命中；
3. 该「金额 + 日期窗口」内唯一（无第二笔同向候选）；
4. 两笔均不带 `linkedRecordId` / 分期 / 结算关联 / 校准标记。

卡号命中但库中**缺少对手流水**时 SHALL 只提示「缺对手流水」，MUST NOT 补造对手侧记录：
对手账户期初余额已含该笔，补造即双算。冲突组（同金额同日多笔 / 卡号对不上 / 跨币种 /
带关联列）SHALL 只进人工确认列表，MUST NOT 按分数自动挑一个。

**理由**：真实输入是 M 账户 × N 年份逐份导入，A 侧转出与 B 侧转入可能在不同年份的不同文件里；
「导入时识别」在单份导入时看不到对手流水，且只导一张卡会凭卡号误配成双算。

#### Scenario: 两个账户都导入，强命中自动配
- **GIVEN** A6222 的 `EXPENSE 500.00 / 2018-12-30 / 对方卡号尾 4 = 1888`，
  与 B1888 的 `INCOME 500.00 / 2018-12-31` 均已在库，窗口内唯一，币种同为 CNY
- **WHEN** 运行「识别内部转账」并确认
- **THEN** 两笔收敛为**单条** `TRANSFER(from=A6222, to=B1888, 50000 分)`，另一笔移入回收站；
  两账户余额逐分不变；期初 / 起算日 / 对账锚点零改动

#### Scenario: 只导出一个账户的流水
- **GIVEN** 仅 A6222 的 M 份 CSV 已导入，B1888 流水未导；A 侧有 3 笔疑似互转，
  对方卡号尾 4 均能命中已登记账户 B1888
- **WHEN** 运行「识别内部转账」
- **THEN** 预览显示「自动 0 对 / 待确认 0 对 / 缺对手流水 3 笔」；
  **不配、不改写、不删**，3 笔保持 `EXPENSE`；A、B 两账户余额逐分正确；账本零改动

#### Scenario: 单账户下禁止手工改成转账
- **GIVEN** 仅 A 卡流水在库，使用者想把那笔 `EXPENSE` 手工改成 `TRANSFER(from=A,to=B)`
- **WHEN** 系统给出提示
- **THEN** SHALL 提示「对手账户流水未导入，改成转账会使 B 账户余额多算一笔」；
  B 的期初 MUST NOT 被绕过（该操作在配对入口 MUST NOT 提供）

### Requirement: 配对写库事务与终值守恒

配对确认 SHALL 在单事务内：保留侧以 `existing.copy(...)` 改 `type=TRANSFER`、
设好 `from/toAccountId`、`categoryId/rootCategoryId=null`、清 `discountCents/feeCents`，
其余字段（含 `importSource/sourceId` 与 8 列关联）原样带入 → 另一侧
`toTrash()` + `deleteById()`（标签快照随行）→ 末尾一次 `rebuildAllBalancesInternal()`。
MUST NOT 全新构造 `RecordEntity`。

配对 SHALL 满足 `EXPENSE(A,−X) + INCOME(B,+X) ≡ TRANSFER(A→B, X)` 净变动等价；
MUST NOT 触碰 `initialBalanceCents` / `initialBalanceDate` / `balanceCents` 直接写 /
`lastReconciledBalanceCents`，MUST NOT 生成 `BalanceAdjustment` 或虚拟支出。
各账户后续按「从近到远」继续导入更早年份 SHALL 不受影响（`B₀` 来自账户级期初字段，与流水无关）。

**理由**：引擎只按 `from/toAccountId` 累加、不按 `type` 分支；改期初反而双算。
第 164 批已证「编辑态全新构造实体会抹掉 8 列关联」。

#### Scenario: 配对后重复扫描
- **GIVEN** 上一步配对已完成
- **WHEN** 再次运行「识别内部转账」
- **THEN** 只挑 `EXPENSE/INCOME`，已是 `TRANSFER` 的自然跳过，trash 里的不参与；
  写入 0 条、账本零改动

#### Scenario: 配对不影响后续链式前移
- **GIVEN** A 卡已配完 2025 年份的一对互转，当前起算日已前移
- **WHEN** 继续导入 `A6222_2024.csv`
- **THEN** `B₀ = 当前期初 − Δ_2024` 与前移链自洽，三道自检全绿，余额逐分不变

### Requirement: 中行流水导入按银行关键词推断分类

系统 SHALL 为每行中行流水按「交易名称优先、附言兜底」推断分类建议，
命中时 SHALL 写入对应的 `categoryRoot` / `category`；未命中 SHALL 沿用该类型默认根。
推断表 SHALL 为纯 JVM 常量表，同类型多命中取表内顺序第一条；
「退款 / 退货 / 冲正 / 返款」类 SHALL 明确排除，MUST NOT 自动归类。
附言 SHALL 由解析层单独保留与 `rows` 同序的 `memo`，MUST NOT 从合并后的 `note` 反解。
命中目标 SHALL 在预览层与本机分类表比对后回退，写入层找不到二级分类 SHALL 回退一级 `root.id`，
MUST NOT 抛异常导致整批回滚。

理由：现有 codec 把每行 `categoryRoot` 硬编码「其他 / 其他收入」、
`buildBocPlan` 又用全局默认根覆盖，导致「结息」「工资」全落「其他收入」，
使用者要逐条手工编辑。分类只影响 `categoryId`，MUST NOT 触碰金额 / Δ /
期初 / 起算日 / 余额 / 排序 / 幂等键。

#### Scenario: 结息落到二级利息
- **GIVEN** 交易名称「结息」的一笔收入
- **WHEN** 导入
- **THEN** 该行 `categoryRoot = 理财收益`、`category = 利息`，写入 `categoryId` 为「利息」子类 id

#### Scenario: 附言含工资
- **GIVEN** 交易名称「转账收入」、附言含「工资」的一笔收入
- **WHEN** 导入
- **THEN** 该行 `categoryRoot = 工资`（一级），不再落「其他收入」

#### Scenario: 未命中与排除类
- **GIVEN** 交易名称「POS退货」或普通「网上支付」
- **WHEN** 导入
- **THEN** 分别保持默认根 / 按方向落默认支出根，MUST NOT 被自动归类干扰配对与判重

#### Scenario: 分类改动不破坏既有守恒
- **GIVEN** 一份含关键词命中的中行流水
- **WHEN** 确认导入
- **THEN** 三道自检、B₀ / D₀、单事务重算、重复导入 0 写入、时间写入全部与分类推断前一致
