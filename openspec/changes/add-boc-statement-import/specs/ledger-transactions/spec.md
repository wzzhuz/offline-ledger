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
