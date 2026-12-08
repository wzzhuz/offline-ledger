## ADDED Requirements

### Requirement: 跨入口详情页静态契约整体翻转并锁死直接编辑

`check_stats_merge.py` / `check_installment.py` /
`check_virtual_books.py` 三处既有锚点 SHALL 按行为变更整体翻转：

- `check_stats_merge.py` 正面由
  `onEditRecord = { rid -> openEditor(rid) }` 改为
  `onOpenRecord = { rid -> openRecordDetail(rid) }`，
  并**反面主动拦**旧整句与 `StatsScreen` / `DrillDownDialog` 里残留的
  `onEditRecord`
- `check_installment.py` / `check_virtual_books.py` 的
  `"onEditRecord"` 正面锚点 SHALL 改为 `"onOpenRecord"`
- 第 125 批 `_req_body()` 对两条 `category-stats` Requirement
  「含第 125 批字样」的断言 SHALL 放宽为「含第 125 批或第 166 批」，
  MODIFIED delta MUST 保留「第 125 批原口径（历史留痕）」字样

新增 `scripts/check_record_detail_entry.py` SHALL 挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow
（缩进 10 空格，沿用第 163/165 批 YAML 缩进教训）。
正面 SHALL 锁：`LedgerApp.kt` 含 `detailRecordId` /
`openRecordDetail(` / `RecordDetailHost(` / 顶层 `if (detailRecordId != null)`；
`ui/detail/RecordDetailHost.kt` 含 `vm.rowById(` / `relatedStack` /
`RecordDetailPage(` / 三个动作回调 / `BackHandler`；
`RecordDetailPage.kt` 仍含 `Icons.Filled.Lock` 与「交易详情」；
四处入口参数均为 `onOpenRecord`；`AppDatabase.version` 仍 16、
`Migrations.ALL` 空；版本 `0.2.142` 由 `version_contract.py` 单一真相校验，
新脚本 MUST NOT 写当前版本号字面量。

反面 SHALL 主动拦：任一入口残留 `onEditRecord = { rid -> openEditor(rid) }`；
`DetailScreen.kt` 残留 `actionRow` 那一大块状态；
出现 `navigate("detail")` 作为打开单条的落点；
出现第二份 `RecordDetailPage(` 宿主或新做只读 `Dialog`；
`RecordDetailPage.kt` 被改动（锁图标 / 交易详情标题 / 三个入口消失）。

本地全量 `scripts/check_*.py` SHALL 零失败；
`defaultVersionName` 与 `scripts/version_contract.py` SHALL 同步 `0.2.142`；
push CI 静态 / 单测 / Debug / lintVital 与 release 静态 / 单测 / R8 /
整理产物 / 签名核对 / 建 tag / **坚果云上传** SHALL 全 success；
Release body SHALL 写「零改表、从 `v0.2.141` 可直接覆盖安装」，
MUST NOT 写成「改表 / 卸载重装」。

**理由**：第 125 批的正面断言会把「先查看」判成回归，
只加新脚本不改旧断言第一次推送就会假红；
沿用第 150/152/154/158/161/163/164/165 批
「正反锚点 + 改了没改干净」口径，把旧口径也进反面。

#### Scenario: 旧写路径回归被拦

- **GIVEN** 有人把统计页分流改回 `onEditRecord = { rid -> openEditor(rid) }`
- **WHEN** 跑 `check_record_detail_entry.py` 与 `check_stats_merge.py`
- **THEN** 两者返回非 0 并指出「统计页残留直接打开编辑器」

#### Scenario: 全链路发版

- **GIVEN** 改动落地
- **WHEN** 跑本地全量静态检查并推送
- **THEN** 零失败，push CI 四步全绿，
      release 出 `v0.2.142` tag 且坚果云上传 step 未跳过
- **AND** 按最终 commit sha 用 Trees API 逐文件比对远端 blob 一致

---
