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


## ADDED Requirements

### Requirement: 中行解析修正的纯 JVM 单测覆盖

`BocStatementCodecTest` SHALL 增补并 MUST 全部通过：两页 16 行倒序 + 逐页汇总 15+1、
同日同秒并列行稳定反转、首行「结息」由词表兜底 / 借贷汇总反推方向、重叠区间 `overlapsInitialDate` 判定与起点自检拒绝且零改动、
配对器强命中 / 单账户缺对手 / 冲突组 / 重扫幂等 / 跨年跨文件、
2016 单页单行样例零回归。

`scripts/check_boc_import.py` SHALL 增补 `findAll` / 稳定反转 / 词表兜底 / 重叠提示的静态断言；
`check_*.py` 全量 MUST 零失败。CI MUST NOT 以「单页样例通过」替代多页倒序覆盖。

**理由**：v0.2.149 的单页样例单测不足以覆盖真实多页倒序形态，回归风险集中在解析层。

#### Scenario: 修正后 CI
- **GIVEN** 修正 1 代码与静态契约已提交
- **WHEN** push 触发「编译与校验」
- **THEN** 纯 JVM 单测含两页倒序用例全绿、静态契约零失败、Debug APK 构建成功


## ADDED Requirements

### Requirement: 内部转账配对器纯 JVM 单测与静态契约

`BocTransferMatcher` SHALL 为纯 JVM（不依赖 Context / Room / Android），
`BocTransferMatcherTest` SHALL 覆盖并 MUST 全部通过：

- 两账户都导入时强命中自动配、跨文件跨年份找对；
- 只导一个账户时「缺对手流水 N 笔」且零改写；
- 卡号尾 4 脱敏（`----` / `**`）不命中；同金额同日冲突组不自动配；
- 重扫 0 改动；配对后余额逐分不变、期初与起算日零改动；
- 配对后重复导入被删侧 CSV 跨表去重 0 写入；2016 单页样例与 §8 倒序用例零回归。

`scripts/check_boc_import.py` SHALL 增补「`importBocStatement` 仍只写 EXPENSE/INCOME」、
「`records UNION ALL trash` 去重」、「配对事务不调用 `updateInitialBalance`」、
「单账户不提供 TRANSFER 写入」四类静态断言；`check_*.py` 全量 MUST 零失败。

**理由**：对齐 A 把倒序解析与配对同批改动，两个变量 MUST 由单测分别锁定，
出问题可定位；真机项仍留白，CI 全绿 MUST NOT 替代。

#### Scenario: 对齐 A 同批 CI
- **GIVEN** §8 与 §10 代码同批提交
- **WHEN** push 触发「编译与校验」
- **THEN** 倒序 / 多页 / 重叠 / 配对 / 跨表去重单测全绿、静态契约零失败、Debug APK 构建成功

### Requirement: 中行分类推断 MUST 有纯 JVM 单测与静态契约

`BocCategoryHints` SHALL 为纯 JVM 常量表（`import android` / `import androidx` 禁止）；
`BocStatementCodecTest` SHALL 覆盖「结息 → 理财收益 > 利息」「附言工资 → 工资」
「未命中回退默认」「退款类排除」「同序 memo」「切默认根不覆盖命中行」。
`check_boc_import.py` SHALL 增补「codec 保留 memo」「预览有分类命中汇总」
「写入层有二级分类解析与回退」「退款类不在推断表」断言并继续挂双 workflow。

理由：分类推断命中错误不报错、不触发三道自检，只会让统计口径悄悄偏，
只能靠纯 JVM 单测与结构断言防回归；与 §10 配对器、§8 倒序修正是同一类静默缺陷。

#### Scenario: 推断表退化即 CI 失败
- **GIVEN** 有人把 `categoryRoot` 改回硬编码「其他收入」
- **WHEN** push 触发编译与校验
- **THEN** 静态检查失败，构建不通过
