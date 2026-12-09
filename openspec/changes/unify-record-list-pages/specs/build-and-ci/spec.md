## ADDED Requirements

### Requirement: 公共流水列表静态契约与下钻分页契约

新增 `scripts/check_record_list_pages.py` SHALL 挂
`build.yml` 与 `release.yml` 双 workflow：

- **正面**：`RecordListRow` / `RecordListRowCard(` / `showDate`、
  `toListRow()` 两处扩展、`LIMIT :limit OFFSET :offset`、
  `COUNT(*)`、`drillPage` / `drillTotalCount`、
  `composable("account-records` / `composable("billing-period-records`、
  `onOpenAllRecords`、页脚「共 N 条」三处文案
- **反面**：独立页残留自绘流水行、`LedgerApp` 查看全部分支残留
  `filterByAccount` / `navigate("detail")`、账单周期按 `yearMonth BETWEEN`
  重算、`LIMIT 9999`、分页结果集进统计聚合 SQL、明细 Tab 被改动

既有脚本 SHALL 按 design §8 逐个翻转：
`check_stats_drill_page.py` 的「最多显示 100 条」文案锚点改页脚锚点，
且 `:53` / `:101` 的 `DrillRecordRow` 正面锚点 MUST 翻成 `RecordListRowCard`；
`check_stats_merge.py` §5 / §9b 正面加 `LIMIT :limit OFFSET :offset` / `COUNT(*)`，
且 `:191` 的 `DrillRecordRow` 锚点 MUST 同步翻成 `RecordListRowCard`；
`check_uncategorized_drill.py` 正面加 `OFFSET :offset`，
其**「无哨兵」反面断言 MUST 一字不动**（第 167 批架构口径不得被稀释）；
`check_account_detail_ia.py` 与三个 billing 脚本补入口与区间断言。
MUST NOT 用「放宽成任一命中」的方式绕过旧锚点，约束强度不得降低。

**理由**：本批是「抽公共组件」而非「加功能」，最大回归风险是某处又自绘一套
或把分页结果误当统计口径；静态契约要同时锁结构收敛与数字隔离。

#### Scenario: 假实现被拦

- **GIVEN** 有人把统计独立页的行复制粘贴成第二套 `private fun ...Row(`
- **WHEN** 跑全量 `check_*.py`
- **THEN** `check_record_list_pages.py` 返回非 0 并指出文件路径
- **AND** 若把 `COUNT(*)` 结果写进环图聚合，同样返回非 0

---

### Requirement: 流水列表公共化发版且零改表

本批 SHALL 升 `versionName = 0.2.146`，`AppDatabase.version` MUST 保持 **16**，
MUST NOT 改任何 Entity / BackupPayload / FullCsv 表头。
`v0.2.146` 与 `v0.2.145` 同签名，SHALL 可直接覆盖安装；
Release body SHALL 沿用「若仍停留在 `v0.2.134`（DB 14）请勿直接跳装」提醒。
第 169 批（改表 16→17）SHALL 单独出 `v0.2.147`，MUST NOT 与本批合并发版。

**理由**：5 条反馈里 4 条是 UI / 查询层，唯一需要改表的期初起算日拆到下一批，
让零改表批次先解真机痛点，改表批次单独承担卸载重装代价。

#### Scenario: 覆盖安装

- **GIVEN** 手机装有 `v0.2.145`
- **WHEN** 直接覆盖安装 `v0.2.146`
- **THEN** 开库成功、数据不丢、DB 仍 16
- **AND** 坚果云上传步骤未跳过
