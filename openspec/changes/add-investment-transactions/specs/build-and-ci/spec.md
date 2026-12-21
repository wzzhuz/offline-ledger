# Delta for build-and-ci

## ADDED Requirements

### Requirement: 投资类型静态契约与活跃白名单同批同步

`check_boc_import.py` 的 `version = 17,` 断言 SHALL 翻转 18；`check_boc_duplicate_direction.py` 的 `type IN ('EXPENSE', 'INCOME')` 断言 SHALL 补 INVESTMENT 且保持「疑似匹配同方向」语义。新增 `check_investment.py` SHALL 挂 `build.yml` 与 `release.yml`：正面锁 `INVESTMENT` / `principalCents` / `settlementTail4`、两处余额算法等价锚点、整屏同源与导出跟随、默认不含不记忆、双证据识别、无别名表映射；反面锁「第二套统计 SQL」「gain 落列」「用 `cardLast4` 认结算尾 4」「银行一笔拆两笔」「注册 Migration / 破坏性迁移」。`check_archive_state.py` 的 `CURRENT_ACTIVE` SHALL 登记 `add-investment-transactions`，且**四件套与白名单 MUST 同批推送**，避免当期活跃白名单未登记导致中间态假红（第 182 批踩过、第 183 批验证过）。

#### Scenario: 白名单同批推送
- **GIVEN** 新建 change `add-investment-transactions` 四件套
- **WHEN** 步骤 3 推送提案
- **THEN** `check_archive_state.py` 当期白名单与四件套同 commit 落地，该次 push CI 不因「非当期活跃 change 未归档」假红

#### Scenario: 反面断言生效
- **GIVEN** 有人把 `gainCents` 落成一列，或把 `cardLast4` 当结算尾 4 用
- **WHEN** 跑静态检查
- **THEN** `check_investment.py` 失败并给出可读原因
- **AND** 双 workflow 均挂载该脚本，不能只在 push 侧跑

**理由**：第 182 / 183 批已证「白名单晚一步会假红」；静态契约是本批跨 5 个模块、两处算法等价与唯一口径的唯一机械防线（踩坑清单 §1.1 教训：口头提醒无效，必须落成可执行检查）。

### Requirement: 版本契约与新写方法登记

`scripts/version_contract.py` 的 `EXPECTED_VERSION` 与 `app/build.gradle.kts` 的 `defaultVersionName` SHALL 同步升 `0.2.165`，`check_version_single_source.py` 的单一真相断言零改动；`check_transaction_annotations.py` 的 `WRITE_METHODS` SHALL 登记本批新增写方法，且每个写方法 MUST 包裹在 `db.withTransaction` 内。纯 JVM 单测 SHALL 覆盖两处余额算法等价（`LedgerEngineTest`）、新 Δ_R（`BocStatementCodecTest`）与三类验算（`InvestmentGainTest`）；`build.yml` 的 push 触发 MUST 保持 `branches: ['**']`，MUST NOT 出现分支不匹配导致 Actions 静默不跑。

#### Scenario: 写方法漏事务被拦
- **GIVEN** 新增写方法未登记或漏 `withTransaction`
- **WHEN** 跑 `check_transaction_annotations.py`
- **THEN** 返回非 0 并列出方法名，CI 失败

#### Scenario: 版本单点漂移被拦
- **GIVEN** 只改了 gradle 没改 `version_contract.py`
- **WHEN** 跑版本契约检查
- **THEN** 检查失败，MUST NOT 靠 CI 覆盖参数绕过

**理由**：项目已有「全局版本号单一来源」「写方法清单」两套机械契约；本批改表 + 新写路径 MUST 沿用，避免 CI 全绿但实际未编译 / 未校验的假通过。
