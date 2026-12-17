# Delta for build-and-ci

## ADDED Requirements

### Requirement: 净额派生与表格化静态契约（第 174 批）

系统 SHALL 新增 `scripts/check_billing_net_summary.py` 并挂进 `build.yml` 与
`release.yml`，正面锁定：`BillingBreakdown.netConsumptionCents` 只读派生公式、
「本期消费净额（含分期摊入）」与简化口径说明文案、4 列表格表头与
「计入 / 仅诊断」列、`focusKey` 保留、纯 JVM 单测 `BillingNetSummaryTest`
与 2 份 delta 齐备；反面拦截：改写 `amountCents` 口径、把新数字写进统计 /
余额 / 备份 / CSV 产品格式、用「本期应还金额」指代新数字、引入 DataTable 或
第三方表格依赖、改动第 173 批导出 4 类 section。
`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` SHALL 登记第 174 批当期
`add-billing-net-summary`。既有 `check_billing_breakdown.py`、
`check_billing_period_export.py`、`check_billing_cycle.py` /
`check_billing_cutoff.py` / `check_billing_timeline.py` 与
`check_record_list_pages.py` SHALL 零改动。

**理由**：本批边界全在「纯 UI 优化 + 只读派生、不碰真相源」，若不落成可执行断言，
后续会话容易顺手把净额写进统计或导出、或复用银行「本期应还金额」命名，
踩坑清单 §1.1 已记「只靠口头提醒守不住边界」。

#### Scenario: 新脚本挂双 workflow 且既有断言仍绿

- **GIVEN** 一次 push 或一次手动 release
- **WHEN** 静态检查阶段执行
- **THEN** `check_billing_net_summary.py` 在 `build.yml` 与 `release.yml` 都被调用
- **AND** 既有 billing 与导出契约脚本全部 PASS

#### Scenario: 白名单接纳新 change

- **GIVEN** `openspec/changes/` 下存在 `add-billing-net-summary` 四件套
- **WHEN** 跑 `check_archive_state.py`
- **THEN** 该目录在 `CURRENT_ACTIVE` 中被登记为第 174 批当期
- **AND** MUST NOT 报「非当期活跃 change 未归档」，也 MUST NOT 缺 `specs/` 目录

#### Scenario: 反面断言守住只读边界

- **GIVEN** 某次实现试图改 `¥X` 口径、把净额写进 `LedgerPrefs` / 备份 DTO /
  导出 CSV 表头，或引入 DataTable 依赖
- **WHEN** 跑静态契约与单测
- **THEN** 断言 FAIL，改动 MUST NOT 进入 CI 绿灯

#### Scenario: 单测守住公式等价性

- **GIVEN** 含 INCOME、SETTLEMENT、分期摊入、其它类型与空态的构造数据
- **WHEN** 跑 `BillingNetSummaryTest`
- **THEN** `expense − income − settlement + installment` 与
  `¥X − 2×(收入+退款) − 其它` 恒等，空态为 0，`other` 不进净额，
  `totalCents` / `detailIds` 不受影响
