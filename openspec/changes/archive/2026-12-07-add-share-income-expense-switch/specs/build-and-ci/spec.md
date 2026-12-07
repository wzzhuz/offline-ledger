# Delta for build-and-ci

## ADDED Requirements

### Requirement: 收支维度静态契约整体翻转

`check_stats_merge.py` SHALL 把正面锚点从「分类占比卡保留分类管理 ›」
换成 `ShareDimension` 枚举、单枚「支出 ⇌」/「收入 ⇌」chip、
两套切片与两次 `ChartData.checkTotals`、设置页仍可进分类管理；
反面锚点 SHALL 主动拦：残留 `分类管理 ›`、`onOpenCategories` 参数、
`centerLabel = "净支出"` 硬编码、下钻 SQL 残留
`IN ('EXPENSE','INCOME')`、两枚并列 Tab / 蓝底 `StatsHeader` /
「分析 / 概览」双 Tab。
第 10 节主 spec 标题清单 SHALL 在归档轮同步移除
「分类占比卡提供分类管理短跳转」，MUST NOT 留下矛盾断言。

新增 `check_share_dimension.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow：
正面 MUST 锁 5 条收入侧 DAO（4 条收入分类聚合 + 1 条按收入分类的带成本聚合）的 `type = 'INCOME' AND excludeFromStats = 0`、
`shareDimension` 默认 EXPENSE、`ShareSlicePolicy` 纯 JVM 护栏、`incomeDisplay` 中心、
`amountColor = LedgerColors.IncomeGreen`、下钻 `typeFilter`；
反面 MUST 主动拦「收入切片复用支出查询」「收入侧按成本分类分组」「收入侧减 SETTLEMENT 抵扣」
「`typeFilter` 缺失」「改动既有 6 条收支聚合 SQL」。

`check_archive_state.py` 白名单 SHALL 登记
`add-share-income-expense-switch` 为第 161 批当期；
`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」。

**理由**：第 150/152 批教训 —— 边界翻转时旧口径 MUST 同时进反面断言，
否则「chip 换了但收入数据仍是支出」不会被 CI 拦下；
本批还要防第 70 批被否决的蓝底双 Tab 借「参考一羽」回潮。

#### Scenario: 假切换被拦下

- **GIVEN** 有人把右上角改成「收入 ⇌」但环仍读 `state.netExpenseCents`
- **WHEN** 跑 `check_share_dimension.py`
- **THEN** 返回非 0，指出「收入维度未接 `incomeDisplay` / 收入切片」

#### Scenario: 旧入口残留被拦下

- **GIVEN** 有人把「分类管理 ›」留在标题行
- **WHEN** 跑 `check_stats_merge.py`
- **THEN** 返回非 0，指出残留短跳转与 `onOpenCategories`

### Requirement: 版本升 0.2.138 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.138`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。本批零改表
（`AppDatabase.version = 15`、`Migrations.ALL` 保持空数组），
Release body SHALL 写「零改表、同签名、可直接覆盖安装」，
**并 SHALL 提醒**从 `v0.2.134`（DB 14）跳装会开库失败，
需先装 `v0.2.135`+ 或卸载重装再导入备份，
MUST NOT 让使用者误以为任何旧版本都能直接覆盖。

release workflow SHALL 产出 `v0.2.138` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致；
push CI 静态检查 / 单测 / Debug / Release lintVital 全绿。

**理由**：本批零改表、同签名，覆盖安装不应丢数据；但 DB 14→15 发生在
`v0.2.135`，跳版本安装的开库失败是真实已知限制，MUST 在 Release body 写明。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.138`，坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致

#### Scenario: 全量静态检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，MUST NOT 因 `check_stats_merge.py` 旧锚点误报
