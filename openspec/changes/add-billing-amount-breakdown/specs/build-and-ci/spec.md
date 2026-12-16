# Delta for build-and-ci

## ADDED Requirements

### Requirement: 账单分解静态契约与活跃白名单（第 172 批）

系统 SHALL 新增 `scripts/check_billing_breakdown.py` 并挂进 `build.yml` 与
`release.yml`，正面锁定：分解器位于 `core/billing/` 且为纯 JVM、分解恒等式、
候选只读、分解行不进统计；反面拦截：把 TRANSFER 加回账单金额、改写
`amountCents` 语义、把银行应还额写进 Preferences / 备份 DTO、按 `yearMonth BETWEEN`
重算区间、任何自动改账写路径。`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE`
SHALL 登记第 172 批当期 `add-billing-amount-breakdown`，使新目录不被判为
「非当期活跃 change 未归档」。新增纯 JVM 单测 `BillingBreakdownTest` SHALL 覆盖
恒等式、各 Δ 形态、已结清分期剔除、退款 / 优惠 / 临界 / 转账各落独立行、
空态与币种标签不参与运算。既有 `check_billing_cycle.py`、
`check_billing_cutoff.py`、`check_billing_timeline.py` 与 `check_record_list_pages.py`
SHALL 零改动。

**理由**：上一条事故里「只给一个压扁的数字」之所以长期没暴露，正是因为静态契约只锁
「排除 TRANSFER」「不过滤 excludeFromStats」「分期摊入/剔除」，没有任何一条守卫符号方向
或分解可核对；新能力必须落成可执行断言，不能只靠口头提醒（踩坑清单 §1.1）。

#### Scenario: 新脚本挂双 workflow

- **GIVEN** 一次 push 或一次手动 release
- **WHEN** 静态检查阶段执行
- **THEN** `check_billing_breakdown.py` 在 `build.yml` 与 `release.yml` 都被调用
- **AND** 既有三个 billing 契约脚本与 `check_billing_cycle.py` 的既有断言仍 PASS

#### Scenario: 白名单接纳新 change

- **GIVEN** `openspec/changes/` 下存在 `add-billing-amount-breakdown` 四件套
- **WHEN** 跑 `check_archive_state.py`
- **THEN** 该目录在 `CURRENT_ACTIVE` 中被登记为第 172 批当期
- **AND** MUST NOT 报「非当期活跃 change 未归档」，也 MUST NOT 缺 `specs/` 目录

#### Scenario: 反面断言守住边界

- **GIVEN** 某次实现试图把还款 TRANSFER 加进 `¥X`、或把银行应还额写进 `LedgerPrefs`
- **WHEN** 跑静态契约与单测
- **THEN** 断言 FAIL，改动 MUST NOT 进入 CI 绿灯

#### Scenario: 单测守住恒等式

- **GIVEN** 含支出、退款、分期、优惠、临界笔、转账与多币种标签的构造数据
- **WHEN** 跑 `BillingBreakdownTest`
- **THEN** 分解各行加总等于 `¥X`、子项集合互不重叠、各 Δ 形态命中预期候选
- **AND** 币种标签只作构成提示，不参与金额运算
