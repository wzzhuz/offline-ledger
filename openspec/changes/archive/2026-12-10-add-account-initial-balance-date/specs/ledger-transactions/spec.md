## ADDED Requirements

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
