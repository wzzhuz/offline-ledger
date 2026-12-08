# Tasks：第 167 批

> 使用者拍板 5 项：① A 提升 VM 到 Activity 作用域 + 新路由页；
> ② 独立页隐藏底部 Tab 与中央记账按钮；③ 点行 MUST NOT `closeDrill()`、
> 返回列表仍在；④ 先归档第 166 批再写第 167 批四件套；
> ⑤ 升 `v0.2.143` 出包传坚果云。
> **特别指令**：「写完四件套之后直接继续后续任务，不用停下来」——
> 本批跳过过目门禁，连续执行到出包与回填。

## 1. 第 166 批归档（本轮前置）

- [x] 1.1 3 份 delta 合入 3 个主 spec：2 MODIFIED 原位整块替换 + 2 ADDED 追加章节
- [x] 1.2 移入 `archive/2026-12-07-open-record-detail-from-stats/`，`design §9` 留痕
- [x] 1.3 `check_archive_state.py` 新增 2j 断言、ARCHIVED_20261207 增至 6 个
- [x] 1.4 **真机不做组级确认**：只确认「分类流水 → 交易详情」通路成立，
      同时发现返回栈问题，其余 8 项留白由第 167 批一并验
- [x] 1.5 `project.md` / 真机清单留痕

## 2. 四件套

- [x] 2.1 `proposal.md` / `design.md` / 3 份 delta / `tasks.md`
- [x] 2.2 `check_archive_state.py` 白名单换为第 167 批当期

## 3. 实现：VM 提升 + 独立页

- [x] 3.1 新建 `ui/stats/StatsDrillScreen.kt`，`DrillRecordRow` 整块搬入
- [x] 3.2 删除 `ui/stats/DrillDownDialog.kt`
- [x] 3.3 `StatsScreen` 签名加 `vm: StatsViewModel` / `onOpenDrill`，
      删内部 `viewModel(...)` 与 sheet 挂载块
- [x] 3.4 `openAt(i)` 改为 `vm.openSliceRows(...); onOpenDrill()`
- [x] 3.5 `LedgerApp` 提升 `statsVm`、`composable("stats")` 传参、
      新增 `composable("stats-category-drill")`
- [x] 3.6 独立页 `BackHandler { vm.closeDrill(); onBack() }`，
      点行回调 MUST NOT 调 `closeDrill()`
- [x] 3.7 `MAIN_ROUTES` 零改动（新路由天然不在其中）

## 4. 静态契约（12 处）

- [x] 4.1 `check_stats_merge.py` §5 / §9b 整体翻转
- [x] 4.2 `check_modal_sheet_dismiss.py` 调用点数量断言放宽、加反面
- [x] 4.3 `check_record_detail_entry.py` 读取路径改到 `StatsDrillScreen.kt`
- [x] 4.4 `check_archive_state.py` 新增 2k 轻量检查
- [x] 4.5 新增 `check_stats_drill_page.py` 挂双 workflow
- [x] 4.6 版本 `0.2.143`（`version_contract.py` 单一真相）

## 5. 校验与发版

- [x] 5.1 本地全量 `scripts/check_*.py` 零失败
- [x] 5.2 push 后按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- [x] 5.3 push CI 静态 / 单测 / Debug / Release lintVital 四步全绿
- [x] 5.4 workflow_dispatch 触发 release：静态 / 单测 / R8 / 整理产物 /
      签名核对 / 建 tag `v0.2.143` / **坚果云上传** 全 success
- [x] 5.5 回填包体、SHA256、run id、坚果云路径与 tasks 勾选

## 6. 真机（留白，8 项见 `docs/真机验收待确认清单.md` 第 167 批）

- [ ] 6.1 点扇区进独立页，底部 4 Tab 与中央记账按钮隐藏
- [ ] 6.2 点行进「交易详情」而非表单
- [ ] 6.3 详情返回回分类流水列表，行数 / 滚动位置 / 100 条数据仍在
- [ ] 6.4 再返回回统计页，周期 / 币种 / 收支维度 / 大类小类不变
- [ ] 6.5 收入维度下钻只列 INCOME（第 161 批零回归）
- [ ] 6.6 第 166 批另 8 项随本批一并复验
- [ ] 6.7 覆盖安装冷启动正常
- [ ] 6.8 旧备份 / 全量 CSV 往返零回归

## 7. 不做

- 不改 `RecordDetailHost` / `RecordDetailPage.kt` / 两条 `LIMIT 100` SQL /
  `DrillRow` 投影 / 第 161 批收支维度
- 不跳明细 Tab、不注入 `DetailViewModel`、不加「去明细」按钮
- 不动 3 个既有活跃 change、不改表 / 备份 DTO / 全量 CSV
- 不引入新依赖 / 权限 / drawable / INTERNET / 实验性 TopAppBar


## 8. 发版留痕（2026-12-07，v0.2.143）

- [x] 8.1 第 166 批归档 + 第 167 批四件套 + 实现合并提交
      [`205cb2e`](https://github.com/wzzhuz/offline-ledger/commit/205cb2e)
- [x] 8.2 **首轮 CI 真编译失败** `48005752841`：
      `CategoryShareCard` 漏传 `onOpenDrill`（`Unresolved reference`）；
      [`fbfb511`](https://github.com/wzzhuz/offline-ledger/commit/fbfb511)
      修参数传递，复跑 `48006351334` 静态 / 单测 / Debug / lintVital 四步全绿
- [x] 8.3 release [`48006969461`](https://github.com/wzzhuz/offline-ledger/actions/runs/48006969461)
      success：静态 / 单测 / R8 / 整理产物 / 签名核对 / 上传 Release APK /
      建 tag `v0.2.143` / **上传到坚果云** 全 success
- [x] 8.4 包 `offline-ledger-v0.2.143-release-fbfb5116.apk`，**3,821,788 B**（3.7M），
      SHA256 `b42b7456474269ff9c9bc86f52ebc2426b99cfbba7685f69a3443122e5e3286d`；
      坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- [x] 8.5 Release body 走 `release.yml` else 分支，自动带出
      「零改表、可直接覆盖安装」+「DB 14 跳装提醒」，模板零改动
- [x] 8.6 本地全量 `scripts/check_*.py` **零失败**；版本 `0.2.143`、
      `AppDatabase.version` 保持 16、`Migrations.ALL` 空
- [x] 8.7 实施期勘误（`design §9`）共 6 条：KDoc 自误报、
      `onOpenRecord` 参数收紧、`DrillRecordRow` 整块搬移、
      第 165 批契约收窄但主 spec 归档轮才改、双 VM 真编译确认、
      `CategoryShareCard` 漏传参数
- [x] 8.8 真机 8 项（含第 166 批未组级确认的另 8 项）仍留 `[ ]`


## 9. 真机回归修正（`v0.2.144`，2026-12-07）

> 使用者装 `v0.2.143` 后反馈：独立流水页进详情 → 编辑 → 返回，
> 列表仍是旧信息；须退回统计卡片重新进入才更新；
> 独立页也没有下拉刷新能力。
> 按上一轮「写完四件套之后直接继续后续任务，不用停下来」的连续执行偏好，
> 本轮**不另停在门禁**，直接修到出包；属第 167 批真机回归修正，
> 不新建 change，修订写进本批 delta / design / tasks
> （沿用第 159 批 v0.2.136、第 164 批 v0.2.140 口径）。

- [x] 9.1 `StatsUiState` 增 `drillIsRoot: Boolean = false`；
      `openSliceRows` 写入 `isRoot`，其余四个入口复位
- [x] 9.2 `StatsViewModel.reload()` 在 `s.copy(...)` 之后、
      同一 `viewModelScope.launch` 内串行调 `reloadDrillRows()`
      （防异步并发被旧 `drillRows` 覆盖）；写回前校验 `drillCategoryId`
- [x] 9.3 独立页接 `refreshTick` + `LaunchedEffect(refreshTick) { vm.reload() }`
- [x] 9.4 独立页加官方 `PullToRefreshBox`，
      `isRefreshing` 直接绑 `state.loading`、`onRefresh = { vm.reload() }`
- [x] 9.5 `LedgerApp` 传 `refreshTick = refreshTick`
- [x] 9.6 扩展 `check_stats_drill_page.py` 正反锚点（不新建脚本、不动 workflow）
- [x] 9.7 `reporting-ui` delta 追加 1 条 ADDED Requirement + 2 Scenario，
      `design §10` 写根因与竞态分析
- [x] 9.8 版本 `0.2.144`，零改表（DB 16）
- [ ] 9.9 真机复验 2 项（见 `docs/真机验收待确认清单.md` 第 167 批回归节）


## 10. `v0.2.144` 发版留痕（2026-12-07）

- [x] 10.1 实现 [`f2049aa`](https://github.com/wzzhuz/offline-ledger/commit/f2049aa)，
      11 个文件 / +320 行；本地全量 `scripts/check_*.py` **零失败**，
      delta 格式自检 8 Requirement / 13 Scenario 零错误
- [x] 10.2 push CI [`48016642834`](https://github.com/wzzhuz/offline-ledger/actions/runs/48016642834)
      静态 / 单测 / **Debug APK** / **Release lintVital** 四步 success
      —— Kotlin 真编译通过，`PullToRefreshBox` / `@OptIn` / `suspend` 重查无编译错误
- [x] 10.3 release [`48017899035`](https://github.com/wzzhuz/offline-ledger/actions/runs/48017899035)
      success：静态 / 单测 / R8 / 整理产物 / 签名核对 / 上传 Release APK /
      建 tag `v0.2.144` / **上传到坚果云** 全 success
- [x] 10.4 包 `offline-ledger-v0.2.144-release-f2049aae.apk`，**3,821,788 B**（3.7M），
      SHA256 `3a47091eccf50994482b20a42944d1df492926bc362bd93296ff16191f20b688`；
      坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- [x] 10.5 Release body 走 `release.yml` else 分支，自动带出
      「零改表、可直接覆盖安装」+「DB 14 跳装提醒」，模板零改动
- [x] 10.6 真机复验 2 项（§9.9 / 真机清单第 167 批回归节）仍留 `[ ]`；
      第 167 批原 8 项、第 166 批另 8 项仍留白


## 11. `v0.2.145` 真机回归修正 · 未分类扇区空列表（架构优先口径）

> 使用者问「从架构和技术角度避免腐化应该选哪种」，改选
> **边界归一化 + 显式三态**，否决上一轮推荐的「0 哨兵常量」快速修。
> 沿用「写完直接继续、不停门禁」，本批连续执行到出包与回填。
> 仍登记为第 167 批真机回归修正，不新建 change。

- [x] 11.1 `core/CategoryRef.kt` 唯一边界归一化出口
- [x] 11.2 `ui/stats/DrillTarget.kt` 显式三态，`StatsUiState` 删一字段两义
- [x] 11.3 `StatsViewModel` 8 处 `.map` / 2 处 `.associate` 改走两个归一化扩展，
      `nameOf` / `colorOf` / `toSlices` / `merge` / `deductions` 全按 `Long?` 贯通
- [x] 11.4 `ChartData.netSlices` 与 `ShareSlicePolicy.incomeDeductions`
      改 `Map<Long?, Long>`，去掉两处 `?: 0L`
- [x] 11.5 `RecordDao` 两条下钻 SQL 参数可空 + `IS NULL` 分支
- [x] 11.6 `StatsScreen.openAt` 不再吞 null；`StatsDrillScreen` 显示「未分类」
- [x] 11.7 新增 3 个纯 JVM 单测，更新 `ShareSlicePolicyTest` 旧用例
- [x] 11.8 翻 `check_share_dimension.py` / `check_stats_drill_page.py` 旧锚点；
      新增 `check_uncategorized_drill.py` 挂双 workflow
- [x] 11.9 3 份 delta 追加 ADDED（3 Requirement / 6 Scenario）、`design §11`
- [x] 11.10 版本 `0.2.145`，零改表（DB 16）
- [x] 11.11 本地全量 `scripts/check_*.py` 零失败
- [x] 11.12 push CI 静态 / 单测 / Debug / lintVital 四步全绿（Kotlin 真编译）
- [x] 11.13 release 出 `v0.2.145` tag 且坚果云上传 success
- [x] 11.14 回填包体 / SHA256 / run id / 坚果云路径，逐文件 blob 比对一致

### 真机（留白，3 项）

- [ ] 11.15 点「未分类」扇区/图例能看到那 1 条流水，分类显示「未分类」
- [ ] 11.16 编辑该流水后返回列表仍在（自动刷新 + 下拉刷新都验）
- [ ] 11.17 有分类的下钻、两套合计、统计数字逐项零回归


## 12. `v0.2.145` 发版留痕（2026-12-07）

- [x] 12.1 实现 [`0b0724d`](https://github.com/wzzhuz/offline-ledger/commit/0b0724d)，
      **一轮通过、无 CI 修复**；本地全量 `scripts/check_*.py` 零失败，
      delta 格式自检 11 Requirement / 19 Scenario 零错误
- [x] 12.2 push CI [`48042516811`](https://github.com/wzzhuz/offline-ledger/actions/runs/48042516811)
      静态 / 单测 / **Debug APK** / **Release lintVital** 四步 success
      —— Kotlin 真编译通过：`Map<Long?, Long>` 抵扣表、密封三态穷尽 `when`、
      `CategoryTotalRow` 边界扩展、两条 Room 可空参数 SQL 全部编译无误
- [x] 12.3 release [`48043727079`](https://github.com/wzzhuz/offline-ledger/actions/runs/48043727079)
      success：静态 / 单测 / R8 / 整理产物 / 签名核对 / 上传 Release APK /
      建 tag `v0.2.145` / **上传到坚果云** 全 success
- [x] 12.4 包 `offline-ledger-v0.2.145-release-0b0724df.apk`，**3,821,792 B**（3.7M），
      SHA256 `478f51db150c6bcfe28f36fee6a51e35fe37610b2a1f57830e5772ffab4d4546`；
      坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- [x] 12.5 Release body 走 `release.yml` else 分支，自动带出
      「零改表、可直接覆盖安装」+「DB 14 跳装提醒」，模板零改动
- [x] 12.6 真机复验 3 项（§11.15–11.17）仍留 `[ ]`；
      第 167 批原 8 项、第 166 批另 8 项仍留白

---

## 归档合并（2026-12-08）

> 使用者 `v0.2.145` 真机「验证了，没发现问题」+「可以归档」后执行。
> 本目录自 `openspec/changes/stats-category-drill-as-page/` 移入，
> 成为 2026-12-07 第 **7** 个归档 change；`v0.2.143` / `v0.2.144` / `v0.2.145`
> 三次发版留痕、边界归一化与类型链整翻勘误（design §11 / §11.6）全部保留。

- **7 条 ADDED** 合入 `category-stats`(2) / `reporting-ui`(3) / `build-and-ci`(2)
  的 `## 第 167 批归档合并` 新章节
- **3 条 MODIFIED 原位整块替换**：`category-stats`「三级下钻路径」
  「下钻明细复用组合筛选且不全量加载」、`reporting-ui`
  「全仓模态底部弹层 MUST 跳过半屏态」（第 167 批收窄适用范围）
- **1 条 REMOVED 不进主 spec**：`category-stats`
  「分类流水页内底部 sheet 按明细行渲染」整块删除
- **第 165 批契约收窄**：`reporting-ui` 第 165 批章节追加收窄附注，
  两个描述 `v0.2.141` 当时行为的 Scenario 列为历史留痕；
  `check_modal_sheet_dismiss.py` 的 `>= 2` 已在 `v0.2.143` 放宽为 `>= 1`，
  遍历式断言结构保留，当前唯一模态调用点为 `AccountSelectSheet.kt`
- `check_archive_state.py`：白名单移除本 change、`ARCHIVED_20261207` 增至 7 项、
  2i 断言由「页内 sheet 补充锚点」翻成「REMOVED 标题不残留 + 收窄附注」、
  2k 由「四件套存在」翻成「主 spec MUST 已合入第 167 批」10 条锚点
- 真机清单按**组级确认**回填（同 140/150/151/157-158-161/163-164/165/166 批口径，
  非逐条点验）；第 166 批另 8 项、第 167 批原 8 项仍留白，未包装成逐条点验
- 归档后活跃 change 仅 3 个：`stats-period-picker` / `refund-settlement-detail` /
  `unify-settlement-net-display`
- 本轮**不出包、不升版本、不改业务代码**，坚果云最新仍是 `v0.2.145`
