## ADDED Requirements

### Requirement: 中行导入静态契约与纯 JVM 单测

新增 `scripts/check_boc_import.py` SHALL 挂 `build.yml` 与 `release.yml`：

- **正面**：`BocStatementCodec` 为纯 JVM、按列名定位与脱敏占位读空、三道自检、`importSource="BOC"` 派生幂等键、`db.withTransaction` 单事务且末尾 `rebuildAllBalancesInternal()`、预览含 B / N / Δ_R / B₀ / D₀ / 校验摘要、`AppDatabase.version = 17`、`Migrations.ALL` 仍空、双 workflow 挂载。
- **反面**：`initialBalanceDate` 出现在 `LedgerEngine` / `RecordDao` 统计 SQL / `SettlementNet` / `CostNet` / `BillingCycle`；直接写 `balanceCents`；生成 `BalanceAdjustment`；引入 PDF 库或 `INTERNET`；密码 / 原文落盘；改 `CsvCodec.HEADER` / `FullCsvCodec` 表头 / `BackupPayload`；账户匹配用 `firstOrNull`；为可空列注册 Migration。

纯 JVM 单测 SHALL 覆盖：样例 1 笔（9999.99 / 888.88 → B₀=1088887 分）、余额链篡改拒绝、千分位与 BOM、多页重复表头与 `END`、TSV、非 CNY、空文件、终值守恒、整体回滚、重复导入 0 写入、同名两卡歧义整批拒。

`check_*.py` 全量 SHALL 零失败；`check_docs_consistency.py` / `check_transaction_annotations.py` / `check_stat_rules.py` SHALL 零回归；DB 白名单 SHALL 仍放行 17，MUST NOT 漏翻。

**理由**：沙盒无 Android SDK / Gradle 编译器，纯 JVM 层与静态断言是唯一能自动验证「金额分制正确、事务回滚、隐私边界」的地方；改表白名单漏翻是本项目高频假红。

#### Scenario: 漏挂守护即假红
- **GIVEN** 只改了 Kotlin 源码、`release.yml` 未挂 `check_boc_import.py`
- **WHEN** 跑全量守护
- **THEN** 该检查返回非 0 并指出缺失的 workflow，MUST NOT 靠放宽断言蒙混

### Requirement: 本 change 零改表发版

本 change SHALL 保持 `AppDatabase.version = 17`、`Migrations.ALL` 空、`BackupSchema` 与备份信封头部零改动，因此 SHOULD 可直接覆盖安装；Release body MUST NOT 沿用「卸载重装」提示，也 MUST NOT 沿用「无需导出备份」的绝对措辞，SHALL 提示「导入前建议先导出一份加密备份」。

**理由**：本批只加解析器与写路径，不动 Entity / 备份格式；稳定版前零注册 Migration 口径不变。真机覆盖升级是否完好仍属未验项，不得用 CI 全绿替代。

#### Scenario: 版本契约
- **GIVEN** 合入后的 `AppDatabase.kt` 与 `Migrations.kt`
- **WHEN** 跑 `check_version_single_source.py` 与全量 `check_*.py`
- **THEN** `version = 17`、`Migrations.ALL` 空、无新增 `0.2.x` 字面量散落
