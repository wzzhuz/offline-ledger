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

- [ ] 2.1 新建 `ui/detail/RecordDetailHost.kt`，按 `design.md §4`
      从 `DetailScreen.kt` 搬出 `actionRow?.let { ... }` 整块
- [ ] 2.2 `RecordDetailHost` 用 `vm.rowById(recordId)` 取流水，
      MUST NOT 逐行查库 / 改 `DrillRow` 投影
- [ ] 2.3 3 份摘要、`relatedRecord`、`detailRevision`、
      `relatedStack` + `BackHandler` 原样保留
- [ ] 2.4 三个动作弹窗与各自 `BackHandler`（picker 互斥壳）原样保留
- [ ] 2.5 `DetailScreen.kt` 列表行改 `onOpenRecord(row.id)`，
      删除本地 `actionRow` 及那一大块状态
- [ ] 2.6 `RecordDetailPage.kt` **零改动**：锁图标、交易详情标题、
      三个并列入口、四类关联展示全部原样

## 3. LedgerApp 顶层态与四处分流

- [ ] 3.1 新增 `detailRecordId` / `openRecordDetail(id)`；
      顶层 `if (detailRecordId != null) RecordDetailHost(...)`，
      与 `if (showEditor)` 同级
- [ ] 3.2 复用同一个 `detailVm` 与 `refreshTick`，不新建 VM
- [ ] 3.3 四处入口参数 `onEditRecord` → `onOpenRecord`，
      分流统一为 `openRecordDetail(rid)`
- [ ] 3.4 `onEdit` 里 **MUST 先 `detailRecordId = null`** 再
      `openEditor(id)`，避免两层全屏叠盖
- [ ] 3.5 `DrillDownDialog.kt` 保持「先 `onDismiss()` 关 sheet，
      再 `onOpenRecord(id)`」，第 165 批 `skipPartiallyExpanded` 零改动

## 4. 主 spec 与静态契约（归档轮合入，本批只写 delta）

- [ ] 4.1 `category-stats` 两条 MODIFIED（「三级下钻路径」
      /「下钻明细复用组合筛选且不全量加载」），**MUST 保留「第 125 批」历史字样**
- [ ] 4.2 `reporting-ui` 新增跨入口统一 Requirement
- [ ] 4.3 `build-and-ci` 新增契约翻转与发版 Requirement
- [ ] 4.4 `check_stats_merge.py` / `check_installment.py` /
      `check_virtual_books.py` 三处锚点按 `design.md §5` 翻转
- [ ] 4.5 新增 `check_record_detail_entry.py` 挂双 workflow
      （`build.yml` / `release.yml`，缩进 10 空格）
- [ ] 4.6 归档轮把 3 份 delta 合入主 spec、移入
      `archive/2026-12-07-open-record-detail-from-stats/`，
      `check_archive_state.py` 新增 2j 断言并移除当期白名单

## 5. 版本与校验

- [ ] 5.1 `defaultVersionName` / `version_contract.py` → `0.2.142`
- [ ] 5.2 `AppDatabase.version` 保持 16、`Migrations.ALL` 空
- [ ] 5.3 本地全量 `scripts/check_*.py` 零失败
- [ ] 5.4 推送后按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- [ ] 5.5 push CI 静态 / 单测 / Debug / Release lintVital 四步全绿
- [ ] 5.6 workflow_dispatch 触发 release：静态 / 单测 / R8 /
      整理产物 / 签名核对 / 建 tag `v0.2.142` / **坚果云上传** 全 success
- [ ] 5.7 回填包体、SHA256、run id、坚果云路径与 tasks 勾选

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
