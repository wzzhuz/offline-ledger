# Delta for build-and-ci（add-investment-analysis）

## ADDED Requirements

### Requirement: 分析层静态契约与当期活跃白名单同批同步
系统 SHALL 新增 `scripts/check_investment_analysis.py` 并挂 `build.yml` / `release.yml` 静态检查步；
正面 SHALL 锁两表名、`AppDatabase` 的 `entities` 登记与 `version = 22`、三口径年化与
「同名同公式」锚点、双线对账与双条件阈值、`markAt`、零写库断言、
`BackupSchema.CURRENT = 16`、`FullCsvCodec.VERSION = 3`、旧包缺段兼容；
反面 SHALL 锁分析表写 `records` / `trash` / `BalanceAdjustment`、调用
`rebuildAllBalances` / `rebuildInvestmentPrincipals`、收益或年化落库列、
引 `INTERNET` / 行情源 / 自动市值重估、`RecordType` / `AccountType` 加值、TWR、
第二套统计 SQL、修改挂起 change 的「不新增表」边界。
`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` SHALL 同批加入
`"add-investment-analysis": "第 199 批当期"`；四件套与该白名单 MUST 同批推送，
MUST NOT 出现中间态假红。

#### Scenario: 同批推送
- **GIVEN** 本 change 四件套与白名单改动在同一批
- **WHEN** 触发「编译与校验」
- **THEN** 静态检查全 PASS，无「活跃目录未登记」类假红

#### Scenario: 反面锁拦截
- **GIVEN** 假设实现里误把验证差额写进 `BalanceAdjustment`
- **WHEN** 跑 `check_investment_analysis.py`
- **THEN** 检查 MUST 失败并给出明确条目，CI 不静默通过

**理由**：第 182 批踩过「白名单未登记导致中间态假红」；静态契约是本项目把红线落成可执行检查的手段。

---

### Requirement: 分析表写方法与 WRITE_METHODS 登记
分析表自身的写方法（如 `saveKnotPoint` / `deleteKnotPoint` / `saveSecurityAnalysis` /
`deleteSecurityAnalysis`）SHALL 登记进 `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`，
各自 `suspend fun` 且 `db.withTransaction` 包裹；事务内 MUST 只写两张独立分析表，
MUST NOT 触碰 `records` / `trash` / `accounts` / `balance_adjustments` 等主账本表。

#### Scenario: 事务登记
- **GIVEN** 新增的分析表写方法
- **WHEN** 跑 `check_transaction_annotations.py`
- **THEN** 四个方法均在 `WRITE_METHODS` 内且通过 `db.withTransaction` 检查

#### Scenario: 事务边界
- **GIVEN** 保存一个打结点
- **WHEN** 事务结束
- **THEN** 仅 `investment_knot_points` 增一行，主账本任何表零写入

**理由**：事务包裹 ≠ 写主账本；登记写方法是既有静态契约要求，同时由零写库反面锁互为双保险。

---

### Requirement: DB 22 版本契约与稳定版前装包口径
`AppDatabase.version` SHALL 为 **22**，`Migrations.ALL` 仍 `emptyArray()`，
`DatabaseModule` MUST NOT 注册 Migration、MUST NOT 用 `fallbackToDestructiveMigration`；
`version_contract.EXPECTED_VERSION` 与 `app/build.gradle.kts` 的 `defaultVersionName`
SHALL 同为 `0.2.178`（第 199 批）。
Release body SHALL 写明「覆盖安装开库失败、MUST 卸载重装、装前导出加密备份 + 全量 CSV 包各一份」。

#### Scenario: 版本契约
- **GIVEN** 升版改动
- **WHEN** 跑 `check_version_single_source.py` 与 `check_investment_analysis.py`
- **THEN** gradle 与本模块版本号一致、DB 22 成立，其它脚本无 `0.2.x` 字面量残留

#### Scenario: 装包口径
- **GIVEN** v0.2.178 发版
- **WHEN** 查看 Release body
- **THEN** 含卸载重装与导出步骤说明，口径与 `project.md`「稳定版前条件性暂缓」一致

**理由**：稳定版前 `project.md` 明写不得因「要写 Migration / 旧备份读不了」否决数据结构调整；
但仍要把重装与导出风险显式告知使用者。

---

### Requirement: 零回归守护与真机留白
`StatRules.SQL_STAT_RELEVANT`、`RecordDao.aggregateAccountDeltas`、`LedgerEngine.deltasFrom`、
既有 12 条收支聚合 SQL / 6 条 SETTLEMENT 聚合 SQL、`InvestmentPool` 成本池、
`record_link_groups` / `record_link_members` 关联层与 `INVESTMENT_LOT` 组卡
SHALL 全部零改动；CI 全绿 MUST NOT 替代真机观感与性能验证，
真机未验项 SHALL 由 `docs/真机验收待确认清单.md` 第 199 批继承且 MUST NOT 提前勾选。
交付前 SHALL 给出可点开的真实 commit sha 与 run id，并按该 commit sha 逐文件比对 blob sha。

#### Scenario: 零回归
- **GIVEN** 本 change 实现完成
- **WHEN** 对照 `HEAD` 检查上述文件
- **THEN** 逐文件无 diff，既有纯 JVM 单测全部通过

#### Scenario: 真机留白
- **GIVEN** CI 全绿、出包完成
- **WHEN** 查看第 199 批真机验收清单
- **THEN** 打结点手感 / 三口径并列观感 / 归因清单 / 卸载重装恢复等项仍为 `[ ]`，未被提前勾选

**理由**：本项目发生过「没做说做了」「没查当通过」三次状态事故；CI 全绿只是编译与静态契约通过，
不等于真机可用。
