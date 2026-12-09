# Design：一个可空日历日列 + 全链路兼容

## 1. 字段定义

```kotlin
// data/local/entity/AccountEntity.kt（追加，位置在 initialBalanceCents 之后）
/** 第 169 批：期初余额的起算业务日 yyyyMMdd，与 RecordEntity.localDate 同格式。
 *  null = 未指定（旧数据 / 旧备份 / 旧 CSV 兼容）。
 *  MUST NOT 用完整时间戳：SQL 无 Java 时区，且账户期初不参与账单日 timestamp 精筛。 */
@ColumnInfo(name = "initialBalanceDate") val initialBalanceDate: Int? = null
```

- 类型 `Int?`、**可空**、默认 `null`
- 不建索引（账户表体量极小，且本批无按日期查账户的需求）
- `AppDatabase.version = 17`，`@Database` 的 `entities` 不变
- **`Migrations.ALL` 保持空**：项目稳定版前一律不注册 Migration，第 163 批实施期勘误已把「注册 Migration」改成「version + 卸载重装」。`MigrationContractTest.ALL.isEmpty()` 断言零改动。

## 2. 语义边界（MUST 写进 KDoc，防以后误用）

- 这是**日历日**，不是绝对时刻；展示一律 `MonthRange.dateLabel(...)` 同族格式化
- **不参与任何余额运算**：`LedgerEngine.computeBalances` 仍是
  `initialBalanceCents + deltasFrom(records) + adjustments`，零改动
- **不参与账单周期判断**：`BillingCycle.periodsFromTimeline` / `period.contains`
  只认 `RecordEntity.localDate` 与 `timestamp`
- **不是** `lastReconciledAt`（事件时刻）、**不是** 账户创建时刻、`cardLast4` 之类的展示字段
- 允许「起算日晚于已有最早流水」：这是使用者手工填的业务标注，MUST NOT 自动校验或拦截

## 3. 全链路落点（实施轮逐文件过）

| 文件 | 改动 |
|---|---|
| `data/local/entity/AccountEntity.kt` | 加列 + KDoc |
| `data/local/AppDatabase.kt` | `version = 17` |
| `data/model/LedgerData.kt`（`LedgerAccount`） | 加 `initialBalanceDate: Int?` |
| `data/local/LedgerMappers.kt` | `toEntity` / `toDto` 两处加字段（:58 / :78 现成对称点） |
| `backup/dto/BackupPayload.kt`（`BackupAccount`） | 加可空字段 |
| `backup/csv/FullCsvCodec.kt` | accounts 表头加 `initialBalanceDate`，缺列读空串 |
| `backup/csv/FullCsvPlanner.kt` | `longOrNull("initialBalanceDate")`，空串 → null |
| `data/repository/LedgerRepository.kt` | 建 / 改账户签名加参数（:772 / :783 附近），`initialBalanceCents` 原样 |
| `data/local/SeedData.kt` | INSERT 列清单补默认值，MUST NOT 伪造日期 |
| `ui/assets/AssetsScreen.kt` / `AssetsViewModel.kt` | 表单加日期选择（复用 `LedgerDatePicker`），`initialBalanceDate` 传下去 |
| `ui/assets/AccountDetailScreen.kt` | 展示「期初 ¥X · 起算日 YYYY-MM-DD」；null 显示「起算日未指定」 |
| `ui/settings/FireflyImportScreen.kt` | 导入映射保持 null，MUST NOT 从导入数据猜日期 |

**CSV 兼容是硬约束**：旧 CSV 表头没有该列 → `FullCsvPlanner` 读成 `null`，
MUST NOT 因缺列整份导入失败；新 CSV 有该列但为空 → 同样 `null`。
加密备份 `BackupPayload` 用可空字段，旧 payload 反序列化缺键 → `null`。

## 4. UI 形态（最小）

- 账户编辑表单「期初余额」下方一行「起算日」，点开复用 `LedgerDatePicker`，
  **不挂 `TimePickerDialog`**（第 157 批 picker 层级修复不扩面）
- 可清空：不设时 `null`，表单显示「未指定」
- 账户详情页在期初余额那行补「 · 起算日 YYYY-MM-DD」，不改变现有卡片布局
- 不新增关于页案例（避免动 `AppFacts.CASE_STUDIES` 单一真相与案例数断言）

## 5. 改表与安装口径

`v0.2.147` 相对 `v0.2.146` **改表 16→17**，同签名但：
- 装前 MUST 导出加密备份
- **卸载重装再导入**，覆盖安装会开库失败
- 从 `v0.2.134`（DB 14）跳装同样失败
- Release body 写明，MUST NOT 沿用「可直接覆盖安装」（第 163 批已踩过一次）

## 6. 静态契约：实测 27 个脚本白名单整体翻转

比第 163 批 design §8 的「12 个」多，是因为 164 / 165 / 166 / 167 批又新增了
守护脚本。实施轮 MUST 逐个过，漏一个第一次推送就假红：

**A 类 · 范围集合加 17（18 个）**
`check_account_detail_ia.py` / `check_auto_snapshot_schedule.py` /
`check_balance_adjustment.py` / `check_billing_cutoff.py` /
`check_billing_cycle.py`（含 `EXPECTED_VERSION` 常量） /
`check_billing_timeline.py` / `check_complete_backup_payload.py` /
`check_custom_icon_reuse.py` / `check_extra_amount.py` /
`check_filter_chips.py` / `check_firefly_mapping.py` / `check_installment.py` /
`check_prize_return.py` / `check_record_layout.py` / `check_record_tags.py` /
`check_settings_tag_ia.py` / `check_stats_merge.py` / `check_virtual_books.py`

**B 类 · 正面锁 `version = 16` 改放行 17（7 个）**
`check_editor_preserves_links.py` / `check_modal_sheet_dismiss.py` /
`check_record_detail_entry.py` / `check_stats_drill_page.py` /
`check_uncategorized_drill.py` / `check_wallet_offset.py` /
`check_gift_rebate.py`（另有反面「残留 version = 15」→ 改拦 16）

**C 类 · 反面拦 `version = 17` 改拦 18（2 个）**
`check_screenshot_ocr.py` / `check_settlement_time.py`

**注意误报**：`check_category_entry_refine.py` / `check_docs_consistency.py` /
`check_preset_category_sync.py` 里的 `version != 7` 是**分类清单版本**，不是 DB，
MUST NOT 改。

新增 `scripts/check_initial_balance_date.py` 挂双 workflow：

- **正面**：`initialBalanceDate: Int?` 在 Entity / `LedgerAccount` / `BackupPayload` /
  `FullCsvCodec` 表头 / `FullCsvPlanner` / `LedgerMappers` 两处 / Repository 签名 /
  表单 / 详情页全链路；`version = 17`；`Migrations.ALL` 仍空
- **反面**：`Long?` / `Instant` / `TimePickerDialog` / 非空默认值 /
  注册 Migration / 改 `LedgerEngine.computeBalances` / 把起算日写进统计 SQL /
  复用 `lastReconciledAt` / 旧 CSV 缺列直接抛异常

`check_version_single_source.py` 保持「其它脚本零 `0.2.x` 字面量」；
`check_archive_state.py` 白名单登记本批当期（四件套轮已做）。

## 7. 两批顺序

第 168 批（零改表 `v0.2.146`）先实现、出包、回填；第 169 批再改表出 `v0.2.147`。
MUST NOT 把两批合成一个包：改表批次要卸载重装，零改表批次本可顺滑覆盖。

## 8. 真机留白

日期选择器在账户表单里的位置与字号、卸载重装导入后起算日是否还在、
旧备份（无该列）导入后的展示文案，沙盒验不了。CI 全绿不替代真机观感。
