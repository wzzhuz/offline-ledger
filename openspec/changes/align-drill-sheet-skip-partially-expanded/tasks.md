# Tasks：第 165 批（实施项全留 `[ ]`，阶段 0 门禁未放行）

> 使用者拍板 4 项：① `skipPartiallyExpanded = true`；
> ② 抽成全仓通用 Requirement + 脚本遍历断言；③ 顺带全仓审计；
> ④ 升 `v0.2.141` 出包传坚果云。
> 本文件写于四件套阶段，**业务代码一行没动**。

## 1. 实现（唯一改动点）

- [x] 1.1 `ui/stats/DrillDownDialog.kt` 新增
      `import androidx.compose.material3.rememberModalBottomSheetState`
- [x] 1.2 `StatsDrillSheet` 内加
      `val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`
- [x] 1.3 `ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState)`
      —— 原 `Column` / `LazyColumn` / `DrillRecordRow` / 「关闭」按钮 /
      点行回调一字不动
- [x] 1.4 `StatsScreen.kt` 调用点与显示条件零改动；
      `AccountSelectSheet.kt` 零改动

## 2. 主 spec 通用契约（归档轮合入，本批只写 delta）

- [x] 2.1 `reporting-ui` delta 新增
      `### Requirement: 全仓模态底部弹层 MUST 跳过半屏态`
      （含第 85 批历史留痕 + 2 个 Scenario）
- [x] 2.2 `category-stats` delta 对
      `### Requirement: 分类流水页内底部 sheet 按明细行渲染`
      做 MODIFIED，补一句遵守通用契约，不改标题、不删既有行
- [x] 2.3 `build-and-ci` delta 新增静态契约与发版 Requirement
- [ ] 2.4 归档轮把 3 份 delta 合入主 spec，移入
      `archive/2026-12-07-align-drill-sheet-skip-partially-expanded/`，
      `check_archive_state.py` 新增 2i 断言并移除当期白名单

## 3. 静态契约

- [x] 3.1 新增 `scripts/check_modal_sheet_dismiss.py`，
      按 `design.md §5` 正面 / 反面锚点
- [x] 3.2 挂 `build.yml` / `release.yml` 双 workflow，缩进 10 空格
- [x] 3.3 全量审计：遍历 `app/src/main/java/**/*.kt` 列出所有
      `ModalBottomSheet(` 真实调用点（预期 2 个），
      逐个确认 `sheetState = sheetState`
- [x] 3.4 本地全量 `scripts/check_*.py` 零失败

## 4. 版本

- [x] 4.1 `app/build.gradle.kts` / `scripts/version_contract.py` → `0.2.141`
- [x] 4.2 `AppDatabase.version` 保持 16、`Migrations.ALL` 空、
      `check_version_single_source.py` 通过（新脚本 MUST NOT 写版本字面量）
- [x] 4.3 `release.yml` body 模板零改动（else 分支第 164 批已补跳装提醒）

## 5. 校验与发版

- [x] 5.1 推送后按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- [x] 5.2 push CI 静态 / 单测 / Debug / Release lintVital 四步全绿
- [x] 5.3 workflow_dispatch 触发 release：静态 / 单测 / R8 /
      整理产物 / 签名核对 / 建 tag `v0.2.141` / **坚果云上传** 全 success，
      上传 step 未跳过
- [x] 5.4 回填包体、SHA256、run id、坚果云路径与 tasks 勾选

## 6. 真机（留白，见 `docs/真机验收待确认清单.md` 第 165 批）

- [ ] 6.1 统计页点扇区 / 图例 / 分类 TOP，弹层打开即接近全屏、无半屏停留
- [ ] 6.2 系统返回手势 **1 次**关闭
- [ ] 6.3 下滑 **1 次**关闭（列表滚到顶后交接正常）
- [ ] 6.4 点遮罩 **1 次**关闭、点「关闭」按钮 **1 次**关闭
- [ ] 6.5 点某行仍关 sheet 并打开单条编辑器（第 125 批零回归）
- [ ] 6.6 支出 / 收入维度、大类 / 小类、换月份 / 币种后行为一致
- [ ] 6.7 账户选择器（第 85 批）零回归；覆盖安装冷启动正常

## 7. 不做

- 不做半屏预览开关 / 展开态偏好
- 不删第 69 批「关闭」按钮、不改 `DrillRow` SQL 与下钻口径
- 不改 `AccountSelectSheet.kt`、不动 3 个既有活跃 change
- 不引入第三方 sheet 库、`BottomSheetScaffold`、自造 `BackHandler` /
  `NestedScrollConnection` / `userScrollEnabled = false`
- 不改表、不改备份 DTO / 全量 CSV、不新增依赖 / 权限 / drawable / INTERNET


## 10. 发版留痕（2026-12-07，v0.2.141）

> 上一轮「归档 + 四件套」的 `git commit && git push` 因工具服务中断**未落地**，
> 本地 / 远端 HEAD 都停在 `323de23`（第 164 批回填）。
> 本轮开场复核后补齐：
> - [`f6aa4cf`](https://github.com/wzzhuz/offline-ledger/commit/f6aa4cf) 归档 + 四件套，
>   push CI [47972949254](https://github.com/wzzhuz/offline-ledger/actions/runs/47972949254) 四步全绿，
>   按该 sha 比对 **1026 个 blob 全一致**；12-07 归档目录 4 个、活跃 change 4 个

- [x] 10.1 实现 [`38b1b38`](https://github.com/wzzhuz/offline-ledger/commit/38b1b38)：
      `StatsDrillSheet` 加 `rememberModalBottomSheetState(skipPartiallyExpanded = true)`
      与 `sheetState = sheetState`；`StatsScreen` 调用点、第 69 批「关闭」按钮、
      第 125 批点行编辑、`AccountSelectSheet.kt` 全部零改动
- [x] 10.2 新增 `scripts/check_modal_sheet_dismiss.py` 挂双 workflow：
      遍历 `app/src/main/java/**/*.kt` 真实调用点（实测 **2 个 / 2 文件**）逐个断言，
      正反锚点按 `design.md §5`；挂 `build.yml:97` / `release.yml:136`（10 空格缩进）
- [x] 10.3 **实施期勘误（`design.md §9`）**：原 design 写「主 spec 含通用 Requirement」，
      但第 165 批 delta 要归档轮才合入主 spec，实现轮直接断言会假红；
      脚本改为查「主 spec 或第 165 批 delta（活跃 / 归档任一）」，归档后仍成立
- [x] 10.4 **实施期勘误（脚本反面锚点）**：第 85 批 `AccountSelectSheet.kt`
      的 KDoc 注释里就写着「MUST NOT 手写 NestedScrollConnection」，
      全文 `in` 会误报；反面检查改为只扫**代码行**（`code_lines()` 过滤注释）
- [x] 10.5 本地全量 `scripts/check_*.py` **零失败**；
      `check_modal_sheet_dismiss` 单独输出 PASS（2 调用点 / 2 文件）
- [x] 10.6 版本 `defaultVersionName` / `version_contract.py` → `0.2.141`；
      `AppDatabase.version` 保持 16、`Migrations.ALL` 空、
      新脚本无当前版本号字面量（`check_version_single_source.py` PASS）
- [x] 10.7 push CI [47974692577](https://github.com/wzzhuz/offline-ledger/actions/runs/47974692577)
      静态 / 单测 / Debug / Release lintVital 四步 success
- [x] 10.8 release [47975273899](https://github.com/wzzhuz/offline-ledger/actions/runs/47975273899)
      success：静态 / 单测 / R8 / 整理产物 / 签名核对 / 上传 Release APK /
      建 tag `v0.2.141` / **上传到坚果云** 全部 success，上传 step 未跳过
- [x] 10.9 包 `offline-ledger-v0.2.141-release-38b1b381.apk`，
      **3,821,788 B**（3.7M），SHA256
      `37328d810a9bbfd6252e979209fa5eff676a7f401ed9951e8f8e8dd60b10e19b`；
      坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- [x] 10.10 Release body 走 `release.yml` else 分支，自动带出
      「零改表、可直接覆盖安装」+「DB 14 跳装提醒」两条，无需改模板
- [x] 10.11 按最终 sha 用 Trees API 逐文件比对远端 blob 一致；
      真机 7 项（`docs/真机验收待确认清单.md` 第 165 批）仍留 `[ ]`
