# Delta for build-and-ci

## ADDED Requirements

### Requirement: 账单周期导出静态契约与活跃白名单（第 173 批）

系统 SHALL 新增 `scripts/check_billing_period_export.py` 并挂进 `build.yml` 与
`release.yml`，正面锁定：纯 JVM 编码器位于 `core/billing/`、固定表头含 `currencyCode` 列、
4 类 section、SAF 入口在逐笔页诊断卡内、分解恒等式、`rowKind` 四集合按既有集合打标、
纯 JVM 单测 `BillingPeriodExportCodecTest` 与 3 份 delta 齐备；反面拦截：
改写 `amountCents` 口径、按 `yearMonth BETWEEN` 重算、落盘或写账、
把导出塞进设置页、改动 `CsvCodec.HEADER`、给全量 CSV 包加分期计划。
`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` SHALL 登记第 173 批当期
`add-billing-period-export`，使新目录不被判为「非当期活跃 change 未归档」。
既有 `check_billing_breakdown.py`、`check_full_csv.py`、
`check_billing_cycle.py` / `check_billing_cutoff.py` / `check_billing_timeline.py`
与 `check_record_list_pages.py` SHALL 零改动。

**理由**：本批边界全在「只读导出、不碰真相源」，若不落成可执行断言，
后续会话很容易顺手改 `¥X` 口径或扩全量 CSV 包来凑银行数字
（踩坑清单 §1.1：只靠口头提醒守不住边界）。

#### Scenario: 新脚本挂双 workflow 且既有断言仍绿

- **GIVEN** 一次 push 或一次手动 release
- **WHEN** 静态检查阶段执行
- **THEN** `check_billing_period_export.py` 在 `build.yml` 与 `release.yml` 都被调用
- **AND** 既有 billing 与 full_csv 契约脚本全部 PASS

#### Scenario: 白名单接纳新 change

- **GIVEN** `openspec/changes/` 下存在 `add-billing-period-export` 四件套
- **WHEN** 跑 `check_archive_state.py`
- **THEN** 该目录在 `CURRENT_ACTIVE` 中被登记为第 173 批当期
- **AND** MUST NOT 报「非当期活跃 change 未归档」，也 MUST NOT 缺 `specs/` 目录

#### Scenario: 反面断言守住只读边界

- **GIVEN** 某次实现试图改 `¥X` 口径、按 yearMonth 重算归期、
  把银行应还额写进 `LedgerPrefs`，或给全量 CSV 包加分期计划表
- **WHEN** 跑静态契约与单测
- **THEN** 断言 FAIL，改动 MUST NOT 进入 CI 绿灯

#### Scenario: 单测守住 CSV 可解析性

- **GIVEN** 含逗号、双引号、换行文本、多币种标签、临界笔与被剔除分期的导出模型
- **WHEN** 跑 `BillingPeriodExportCodecTest`
- **THEN** BOM / 表头 / 元两位小数 / `currencyCode` 非空 / 4 类 section /
  转义 / 空态 / 恒等式 / rowKind 四集合互不重叠全部通过
