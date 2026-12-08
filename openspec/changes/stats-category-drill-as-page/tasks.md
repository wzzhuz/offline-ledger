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

- [ ] 3.1 新建 `ui/stats/StatsDrillScreen.kt`，`DrillRecordRow` 整块搬入
- [ ] 3.2 删除 `ui/stats/DrillDownDialog.kt`
- [ ] 3.3 `StatsScreen` 签名加 `vm: StatsViewModel` / `onOpenDrill`，
      删内部 `viewModel(...)` 与 sheet 挂载块
- [ ] 3.4 `openAt(i)` 改为 `vm.openSliceRows(...); onOpenDrill()`
- [ ] 3.5 `LedgerApp` 提升 `statsVm`、`composable("stats")` 传参、
      新增 `composable("stats-category-drill")`
- [ ] 3.6 独立页 `BackHandler { vm.closeDrill(); onBack() }`，
      点行回调 MUST NOT 调 `closeDrill()`
- [ ] 3.7 `MAIN_ROUTES` 零改动（新路由天然不在其中）

## 4. 静态契约（12 处）

- [ ] 4.1 `check_stats_merge.py` §5 / §9b 整体翻转
- [ ] 4.2 `check_modal_sheet_dismiss.py` 调用点数量断言放宽、加反面
- [ ] 4.3 `check_record_detail_entry.py` 读取路径改到 `StatsDrillScreen.kt`
- [ ] 4.4 `check_archive_state.py` 新增 2k 轻量检查
- [ ] 4.5 新增 `check_stats_drill_page.py` 挂双 workflow
- [ ] 4.6 版本 `0.2.143`（`version_contract.py` 单一真相）

## 5. 校验与发版

- [ ] 5.1 本地全量 `scripts/check_*.py` 零失败
- [ ] 5.2 push 后按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- [ ] 5.3 push CI 静态 / 单测 / Debug / Release lintVital 四步全绿
- [ ] 5.4 workflow_dispatch 触发 release：静态 / 单测 / R8 / 整理产物 /
      签名核对 / 建 tag `v0.2.143` / **坚果云上传** 全 success
- [ ] 5.5 回填包体、SHA256、run id、坚果云路径与 tasks 勾选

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
