## ADDED Requirements

### Requirement: 分类流水独立页静态契约整体翻转并发版

`check_stats_merge.py` §5 / §9b SHALL 按行为变更整体翻转：
正面由 `ModalBottomSheet` / `StatsDrillSheet` /
`state.drillCategoryId != null` + `StatsDrillSheet(state` 改为
`StatsDrillScreen(` / `composable("stats-category-drill")` /
`vm = statsVm` / `onOpenDrill`；反面 SHALL 主动拦统计下钻残留
`ModalBottomSheet` / `StatsDrillSheet(` / `rememberModalBottomSheetState`、
点行回调里出现 `closeDrill()`、`StatsScreen.kt` 残留 `viewModel(` 或
sheet 挂载块。`_req_body()` 对两条 `category-stats` Requirement 的
「第 125 批」断言 SHALL 放宽为「第 125 / 166 / 167 批」任一
（归档轮 MODIFIED 整块替换后仍含历史字样）。

`check_modal_sheet_dismiss.py` 的 `total_calls >= 2` / `call_files >= 2`
SHALL 放宽为 `>= 1`，提示文案改为「账户选择器 1 个调用点」；
通用 Requirement 标题与遍历式逐个断言结构 SHALL 保留；
SHALL 新增反面「统计下钻文件残留 `ModalBottomSheet`」。
`check_record_detail_entry.py` 的 `sheet` 读取路径 SHALL 由
`DrillDownDialog.kt` 改为 `StatsDrillScreen.kt`，四处入口断言标签同步改名。
`check_record_layout.py` / `check_share_dimension.py` SHALL 零改动
（账户选择器与第 161 批 VM 状态未动）。

新增 `scripts/check_stats_drill_page.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow
（缩进 10 空格，沿用第 163 / 165 / 166 批 YAML 缩进教训）。
正面 SHALL 锁：`LedgerApp.kt` 含
`val statsVm: StatsViewModel = viewModel(` /
`composable("stats-category-drill")` / `vm = statsVm` / `onOpenDrill = {`，
且 `MAIN_ROUTES` 不含该路由；`StatsDrillScreen.kt` 含 `BackHandler` /
`vm.closeDrill()` / `onOpenRecord(id)` / `rememberLazyListState` /
`DrillRecordRow` / `statusBarsPadding`；`StatsScreen.kt` 含
`vm: StatsViewModel` / `onOpenDrill` / `vm.openSliceRows`；
`AppDatabase.version` 仍 16、`Migrations.ALL` 空；
版本 `0.2.143` 由 `version_contract.py` 单一真相校验，
新脚本 MUST NOT 写当前版本号字面量。

反面 SHALL 主动拦：`DrillDownDialog.kt` 文件仍存在；
统计下钻残留 `ModalBottomSheet` / `StatsDrillSheet(`；
点行回调里出现 `closeDrill()`；
`StatsScreen.kt` 残留 `viewModel(` 或 `state.drillCategoryId != null` 挂载；
出现 `navigate("detail")` 作为分类流水的落点；
`DetailViewModel.filterBy` 注入；独立页内部自建 `StatsViewModel`。

本地全量 `scripts/check_*.py` SHALL 零失败；
`defaultVersionName` 与 `scripts/version_contract.py` SHALL 同步 `0.2.143`；
push CI 静态 / 单测 / Debug / lintVital 与 release 静态 / 单测 / R8 /
整理产物 / 签名核对 / 建 tag / **坚果云上传** SHALL 全 success；
Release body SHALL 写「零改表、从 `v0.2.142` 可直接覆盖安装」，
MUST NOT 写成「改表 / 卸载重装」；
包体与 SHA256 SHALL 回填 `tasks.md` / `project.md` / 真机清单。

**理由**：第 125 / 165 / 166 批的正面断言会把「独立页」判成回归，
只加新脚本不改旧断言第一次推送就会假红；沿用
第 150/152/154/158/161/163/164/165/166 批「正反锚点 + 改了没改干净」口径。

#### Scenario: 旧弹层口径回归被拦

- **GIVEN** 有人把统计下钻改回 `ModalBottomSheet` 或点行加回 `closeDrill()`
- **WHEN** 跑 `check_stats_drill_page.py` 与 `check_stats_merge.py`
- **THEN** 两者返回非 0 并指出具体文件与残留锚点

#### Scenario: 全链路发版

- **GIVEN** 改动落地
- **WHEN** 跑本地全量静态检查并推送
- **THEN** 零失败，push CI 四步全绿（含 Kotlin 真编译），
      release 出 `v0.2.143` tag 且坚果云上传 step 未跳过
- **AND** 按最终 commit sha 用 Trees API 逐文件比对远端 blob 一致

---

### Requirement: 未分类下钻的静态契约 MUST 锁「无哨兵」而非锁 0 常量

新增 `scripts/check_uncategorized_drill.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow（缩进 10 空格）。
正面 SHALL 锁：`core/CategoryRef.kt` 的 `object CategoryRef` /
`fun fromRowId(id: Long): Long?` 唯一存在；`ui/stats/DrillTarget.kt`
的 `sealed interface` 三分支；`StatsViewModel` 的
`val drillTarget: DrillTarget = DrillTarget.None` /
`fun openSliceRows(categoryId: Long?` / `.toCategorySums()` /
`.toCategorySumMap()` / `Map<Long?, Long>` / 穷尽 `when` 三分支 /
`if (_state.value.drillTarget != target) return`；
`ChartData.netSlices` 的 `settlements: Map<Long?, Long>` 与 `settlements[s.id]`；
`RecordDao` 两条下钻 SQL 的 `IS NULL` 分支与可空形参；
`StatsScreen` 的 `vm.openSliceRows(sl.id, isRoot, sl.name)`；
`StatsDrillScreen` 的 `?: "未分类"`；`DonutChart` 的 `if (cid != null)`；
`AppDatabase.version` 保持 16；版本由 `version_contract.py` 单一真相校验。

反面 SHALL 主动拦（**必须先剥 Kotlin 注释**，沿用第 155/167 批教训）：
任一统计文件残留 `drillCategoryId`；`UNCATEGORIZED_ID` / `ID = 0L` /
`ChartSlice(0L` / `key(it) ?: 0L` / `key ?: 0L` 等 0 哨兵；
`ShareSlicePolicy` 残留 `?: 0L`；`val id = sl.id ?: return`；
`?: "转账"`；下钻 SQL 残留 `AND r.categoryId = :categoryId AND` 旧等值单分支。
契约 MUST NOT 写死任何「未分类 = 0」常量，MUST NOT 把 0 升格成正式语义。

`check_share_dimension.py` 的 `setShareDimension` 锚点 SHALL 由
`drillCategoryId = null` 翻成 `drillTarget = DrillTarget.None`；
`check_stats_drill_page.py` 的 `if (_state.value.drillCategoryId != cid) return`
SHALL 翻成 `if (_state.value.drillTarget != target) return`。
本批 MUST NOT 改 `check_stat_rules.py` 锁的 6 条收支聚合 SQL，
MUST NOT 改表（DB 16），`defaultVersionName` 与 `version_contract.py` SHALL 同步 `0.2.145`。

**理由**：把框架隐式行为固化成 `0` 常量等于把技术债写进契约；
静态契约的职责是**禁止**哨兵扩散，而不是替哨兵背书。
只加新脚本不翻旧正面断言会在第一次推送假红（第 125/165/166 批同型）。

#### Scenario: 哨兵写法回归被拦

- **GIVEN** 有人把 `drillTarget` 改回 `drillCategoryId: Long?`，
      或在 `ShareSlicePolicy` 写回 `key ?: 0L`
- **WHEN** 跑 `check_uncategorized_drill.py`
- **THEN** 返回非 0 并指出具体文件与残留锚点

#### Scenario: 全链路发版

- **GIVEN** 改动落地
- **WHEN** 跑本地全量 `scripts/check_*.py` 并推送
- **THEN** 零失败，push CI 静态 / 单测 / Debug / lintVital 与
      release 静态 / 单测 / R8 / 建 tag `v0.2.145` / 坚果云上传全 success
- **AND** 按最终 commit sha 用 Trees API 逐文件比对远端 blob 一致

---

