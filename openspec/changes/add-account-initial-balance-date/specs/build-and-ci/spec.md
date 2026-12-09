## ADDED Requirements

### Requirement: 期初余额起算日静态契约与 DB 白名单整体翻转

新增 `scripts/check_initial_balance_date.py` SHALL 挂
`build.yml` 与 `release.yml` 双 workflow：

- **正面**：`initialBalanceDate: Int?` 在 Entity / `LedgerAccount` / `BackupPayload` /
  `FullCsvCodec` / `FullCsvPlanner` / `LedgerMappers` 两处 / Repository 签名 /
  表单 / 详情页全链路；`version = 17`；`Migrations.ALL` 仍空；旧 CSV 缺列读 `null`
- **反面**：`Long?` / `Instant` / `TimePickerDialog` / 非空默认值 / 注册 Migration /
  改 `LedgerEngine.computeBalances` / 起算日进统计 SQL / 复用 `lastReconciledAt` /
  旧 CSV 缺列抛异常 / 残留 `version = 16`

**实测 27 个脚本 DB 白名单 SHALL 整体翻转**（比第 163 批 12 个多，
因 164–167 批新增守护脚本）：

- **A 类 18 个**范围集合加 `17`：`check_account_detail_ia` /
  `check_auto_snapshot_schedule` / `check_balance_adjustment` /
  `check_billing_cutoff` / `check_billing_cycle`（含 `EXPECTED_VERSION`） /
  `check_billing_timeline` / `check_complete_backup_payload` /
  `check_custom_icon_reuse` / `check_extra_amount` / `check_filter_chips` /
  `check_firefly_mapping` / `check_installment` / `check_prize_return` /
  `check_record_layout` / `check_record_tags` / `check_settings_tag_ia` /
  `check_stats_merge` / `check_virtual_books`
- **B 类 7 个**正面锁 `version = 16` → 放行 17：
  `check_editor_preserves_links` / `check_modal_sheet_dismiss` /
  `check_record_detail_entry` / `check_stats_drill_page` /
  `check_uncategorized_drill` / `check_wallet_offset` / `check_gift_rebate`
  （后者另有反面「残留 version = 15」→ 改拦 16）
- **C 类 2 个**反面拦 `version = 17` → 改拦 18：
  `check_screenshot_ocr` / `check_settlement_time`

`check_category_entry_refine.py` / `check_docs_consistency.py` /
`check_preset_category_sync.py` 的 `version != 7` 是**分类清单版本**，
MUST NOT 被误改。`check_version_single_source.py` 保持
「其它脚本零 `0.2.x` 字面量」。

**理由**：改表批次最常见的假红就是漏翻一个历史 DB 白名单；
第 163 批列过 12 个，之后四批又新增守护，实施前 MUST 按实测清单逐个过。

#### Scenario: 漏翻一个脚本即假红

- **GIVEN** 只改了 `AppDatabase.version = 17`，某脚本仍只放行到 16
- **WHEN** 跑全量 `check_*.py`
- **THEN** 该脚本返回非 0 且指出文件名，MUST NOT 靠放宽断言蒙混过关

---

### Requirement: 期初余额起算日独立改表发版

本批 SHALL 升 `versionName = 0.2.147`，**独立出包**，
MUST NOT 与第 168 批 `v0.2.146` 合并发版。
Release body SHALL 写明「装前 MUST 导出加密备份、**卸载重装再导入**，
覆盖安装会开库失败；从 `v0.2.134`（DB 14）跳装同样失败」，
MUST NOT 沿用「可直接覆盖安装」（第 163 批已踩过一次）。

**理由**：5 条反馈里 4 条零改表可顺滑覆盖，唯独本条要动 Entity 与备份格式；
拆包让零改表批次先解真机痛点，改表批次单独承担卸载重装代价。

#### Scenario: 发版顺序

- **GIVEN** 第 168 批 `v0.2.146` 已出包并回填
- **WHEN** 触发第 169 批 release
- **THEN** 产出 `v0.2.147` 且 tag / 坚果云上传成功
- **AND** Release body 含卸载重装提醒，不含「可直接覆盖安装」
