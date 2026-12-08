# Tasks：第 166 批（实施项全留 `[ ]`，阶段 0 门禁未放行）

> 使用者拍板 5 项：① B 顶层 `RecordDetailHost` 复用、不切 Tab；
> ② 统计 + 账户详情 + 虚拟账本三处一起收口（明细 Tab 亦统一）；
> ③ 保留右上角锁图标；④ 详情关闭回原页；
> ⑤ 第 165 批现在归档 + 升 `v0.2.142` 出包传坚果云。
> 本文件写于四件套阶段，**业务代码一行没动**。

## 1. 第 165 批归档（本轮前置，已执行）

- [x] 1.1 3 份 delta 合入 3 个主 spec：2 ADDED 追加章节 +
      1 MODIFIED「分类流水页内底部 sheet 按明细行渲染」**原位整块替换**
- [x] 1.2 移入 `archive/2026-12-07-align-drill-sheet-skip-partially-expanded/`
- [x] 1.3 `check_archive_state.py`：ARCHIVED_20261207 增至 5 个、
      白名单移除第 165 批并登记第 166 批、新增 2i 主 spec 断言
- [x] 1.4 真机 7 项按「验证了，没发现问题」做**组级确认**回填
- [x] 1.5 `project.md` 归档留痕

## 2. 抽顶层详情页宿主

- [x] 2.1 新建 `ui/detail/RecordDetailHost.kt`，按 `design.md §4`
      从 `DetailScreen.kt` 搬出 `actionRow?.let { ... }` 整块
- [x] 2.2 `RecordDetailHost` 用 `vm.rowById(recordId)` 取流水，
      MUST NOT 逐行查库 / 改 `DrillRow` 投影
- [x] 2.3 3 份摘要、`relatedRecord`、`detailRevision`、
      `relatedStack` + `BackHandler` 原样保留
- [x] 2.4 三个动作弹窗与各自 `BackHandler`（picker 互斥壳）原样保留
- [x] 2.5 `DetailScreen.kt` 列表行改 `onOpenRecord(row.id)`，
      删除本地 `actionRow` 及那一大块状态
- [x] 2.6 `RecordDetailPage.kt` **零改动**：锁图标、交易详情标题、
      三个并列入口、四类关联展示全部原样

## 3. LedgerApp 顶层态与四处分流

- [x] 3.1 新增 `detailRecordId` / `openRecordDetail(id)`；
      顶层 `if (detailRecordId != null) RecordDetailHost(...)`，
      与 `if (showEditor)` 同级
- [x] 3.2 复用同一个 `detailVm` 与 `refreshTick`，不新建 VM
- [x] 3.3 四处入口参数 `onEditRecord` → `onOpenRecord`，
      分流统一为 `openRecordDetail(rid)`
- [x] 3.4 `onEdit` 里 **MUST 先 `detailRecordId = null`** 再
      `openEditor(id)`，避免两层全屏叠盖
- [x] 3.5 `DrillDownDialog.kt` 保持「先 `onDismiss()` 关 sheet，
      再 `onOpenRecord(id)`」，第 165 批 `skipPartiallyExpanded` 零改动

## 4. 主 spec 与静态契约（归档轮合入，本批只写 delta）

- [x] 4.1 `category-stats` 两条 MODIFIED（「三级下钻路径」
      /「下钻明细复用组合筛选且不全量加载」），**MUST 保留「第 125 批」历史字样**
- [x] 4.2 `reporting-ui` 新增跨入口统一 Requirement
- [x] 4.3 `build-and-ci` 新增契约翻转与发版 Requirement
- [x] 4.4 `check_stats_merge.py` / `check_installment.py` /
      `check_virtual_books.py` 三处锚点按 `design.md §5` 翻转
- [x] 4.5 新增 `check_record_detail_entry.py` 挂双 workflow
      （`build.yml` / `release.yml`，缩进 10 空格）
- [x] 4.6 归档轮把 3 份 delta 合入主 spec、移入
      `archive/2026-12-07-open-record-detail-from-stats/`，
      `check_archive_state.py` 新增 2j 断言并移除当期白名单

## 5. 版本与校验

- [x] 5.1 `defaultVersionName` / `version_contract.py` → `0.2.142`
- [x] 5.2 `AppDatabase.version` 保持 16、`Migrations.ALL` 空
- [x] 5.3 本地全量 `scripts/check_*.py` 零失败
- [x] 5.4 推送后按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- [x] 5.5 push CI 静态 / 单测 / Debug / Release lintVital 四步全绿
- [x] 5.6 workflow_dispatch 触发 release：静态 / 单测 / R8 /
      整理产物 / 签名核对 / 建 tag `v0.2.142` / **坚果云上传** 全 success
- [x] 5.7 回填包体、SHA256、run id、坚果云路径与 tasks 勾选

## 6. 真机（留白，9 项见 `docs/真机验收待确认清单.md` 第 166 批）

- [ ] 6.1 统计页点任一行 → 关 sheet → 显示「交易详情」而非表单
- [ ] 6.2 详情页四类关联记录可见、整行可点
- [ ] 6.3 「报销 / 退款」「中奖返款」「返红包 / 赠送」三入口可用，
      退款能选日期与时间
- [ ] 6.4 点右上角锁图标才进编辑器
- [ ] 6.5 详情关闭回统计页，MUST NOT 落到明细 Tab
- [ ] 6.6 账户详情页 / 虚拟账本页点行行为一致
- [ ] 6.7 明细 Tab 列表 → 详情 → 编辑零回归
- [ ] 6.8 关联跳转后系统返回先回上一个详情页；
      动作弹窗 / picker 返回不退出 App
- [ ] 6.9 覆盖安装冷启动正常、旧备份 / CSV 往返零回归

## 7. 不做

- 不改 `RecordDetailPage.kt`、不做双按钮 / 轻量只读层 / 第二套详情页
- 不切 Tab、不新增 NavHost 路由、不注入 `DetailViewModel` 筛选状态
- 不动 `DrillRow` SQL / `LIMIT 100` / 第 161 批收支维度 / 第 165 批半屏口径
- 不动 3 个既有活跃 change、不改表 / 备份 DTO / 全量 CSV
- 不引入新依赖 / 权限 / drawable / INTERNET


## 8. 发版留痕（2026-12-07，v0.2.142）

- [x] 8.1 归档 + 四件套 [`4c936dd`](https://github.com/wzzhuz/offline-ledger/commit/4c936dd)，
      push CI [47986812883](https://github.com/wzzhuz/offline-ledger/actions/runs/47986812883)
      四步全绿、按该 sha 比对 **1033 个 blob 全一致**；第 165 批归档完成，
      12-07 归档目录 5 个
- [x] 8.2 实现 [`2eca94a`](https://github.com/wzzhuz/offline-ledger/commit/2eca94a)：
      新建 `ui/detail/RecordDetailHost.kt`（423 行），
      `DetailScreen.kt` 瘦身为列表薄壳（原 992 行 → 642 行），
      `LedgerApp.kt` 顶层 `detailRecordId` / `openRecordDetail` / `RecordDetailHost`，
      四处入口参数 `onEditRecord` → `onOpenRecord`，`RecordDetailPage.kt` **零改动**
- [x] 8.3 **实施期勘误（`design.md §9`）**：四件套 §5 漏列 4 个按文件读结构锚点的脚本
      （`check_gift_rebate` / `check_prize_return` / `check_refund_settlement` /
      `check_settlement_time`），只改各自 `screen` 读取路径指向 `RecordDetailHost.kt`，
      断言内容一字不动；缩进敏感的多行 `vm.settle(...)` 锚点与
      「四个摘要 count == 4」逐项验证通过
- [x] 8.4 关联跳转改为「压栈 + 换 `currentId`」由 `produceState` 统一重查；
      删除确认框改盖在详情页之上、成功后 `onClose()` 回原页（§9.2 / §9.3 已登记）
- [x] 8.5 翻转 7 个既有脚本（3 个入口锚点 + 4 个读取路径），新增
      `scripts/check_record_detail_entry.py` 挂双 workflow
      （`build.yml:98` / `release.yml:137`，10 空格缩进）
- [x] 8.6 本地全量 `scripts/check_*.py` **零失败**；版本 `0.2.142`、
      `AppDatabase.version` 保持 16、`Migrations.ALL` 空
- [x] 8.7 push CI [47991690059](https://github.com/wzzhuz/offline-ledger/actions/runs/47991690059)
      静态 / 单测 / **Debug APK** / **Release lintVital** 四步 success
      —— Kotlin 真编译通过，抽宿主无编译错误
- [x] 8.8 release [47992649898](https://github.com/wzzhuz/offline-ledger/actions/runs/47992649898)
      success：静态 / 单测 / R8 / 整理产物 / 签名核对 / 上传 Release APK /
      建 tag `v0.2.142` / **上传到坚果云** 全 success，上传 step 未跳过
- [x] 8.9 包 `offline-ledger-v0.2.142-release-2eca94a4.apk`，
      **3,821,792 B**（3.7M），SHA256
      `de4a1d327ec996a5c834e8e05d2f26734266900472a24a4a502b0b6a731d0317`；
      坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- [x] 8.10 Release body 走 `release.yml` else 分支，自动带出
      「零改表、可直接覆盖安装」+「DB 14 跳装提醒」两条，模板零改动
- [x] 8.11 真机 9 项（`docs/真机验收待确认清单.md` 第 166 批）仍留 `[ ]`


## 9. 归档留痕（2026-12-07）

- [x] 9.1 3 份 delta 合入 3 个主 spec：2 条 MODIFIED（原位整块替换）+
      2 条 ADDED 追加章节；章节 `## 第 166 批归档合并`
- [x] 9.2 移入 `archive/2026-12-07-open-record-detail-from-stats/`，
      `design §9` 四条实施期勘误随目录保留
- [x] 9.3 `check_archive_state.py` 新增 2j 断言、ARCHIVED_20261207 增至 6 个
- [x] 9.4 **真机不做组级确认**：使用者只确认「分类流水 → 交易详情」通路成立，
      同时发现返回直接回统计页，其余 8 项仍留白，由第 167 批一并验
