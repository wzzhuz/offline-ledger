# Delta for build-and-ci

## ADDED Requirements

### Requirement: 静态契约随边界翻转并锁死实现偏离

`check_cost_recovery.py` SHALL 改名为 `check_prize_return.py`（旧名对应被
推翻的页面概念），断言整体翻转，双 workflow MUST 挂载新名脚本。

正面锚点 SHALL 包含：并列入口、`PrizeReturnScreen`、`AccountSelectDialog(` /
`CategorySelectDialog(` / `TagPickerDialog(` / `DateTimeRow(`、对方 / 描述 /
备注字段、`recordPrizeReturn`、`deduction(`、四列仍在、幂等修复 SQL。

反面锚点 SHALL 主动拦截：`CostRecoveryScreen`、`cost-recovery` 路由、
`DropdownMenu`、`insertNetIncomeWithCost`、写方法里的
`excludeFromStats = true`、`CostNet.balance`、旧边界
`require(incomeCents >= costCents)`、**写方法里的 `linkedRecordId`**。

**理由**：第 149 批的教训是「spec 写了复用现成组件，实现却用了下拉框」。
静态契约必须锁结构而非锁文案，且边界翻转时 MUST 把旧口径一并列入反面断言，
MUST NOT 把旧边界锁成永久规则。

**理由**：第 149 批的真实教训是「spec 写了复用现成组件，实现却用了下拉框」，
静态契约必须锁结构而非锁文案；边界翻转时旧口径要同时进反面断言。

#### Scenario: 下拉框回归被拦下

- **GIVEN** 有人把返款页账户选择器改回 `DropdownMenu`
- **WHEN** 跑 `check_prize_return.py`
- **THEN** 返回非 0 并指出「MUST NOT 出现 DropdownMenu 作为账户或分类选择器」

---

### Requirement: 版本单一真相升到 0.2.126

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.126`，
其余 29 个脚本 MUST NOT 出现 `0.2.x` 字面量。
`check_archive_state.py` 白名单 SHALL 同时登记
`add-net-income-with-cost` 与 `add-prize-return-from-detail` 两个当期 change。

系统 SHALL 保证本地 `scripts/check_*.py` 全量零失败、push CI（静态检查 /
单测 / Debug / Release lintVital）全绿、release 全绿并产出
`v0.2.126` tag 与坚果云 `/my-apps/offline-ledger-releases/` 上传。

**理由**：版本号单一真相是第 139 批固化下来的口径，每批只改两处；
新 change 未登记白名单会让 `check_archive_state.py` 在推四件套当天就把 CI 染红。

#### Scenario: 发版前全绿

- **GIVEN** 实现提交推到 main
- **WHEN** push CI 与手动 release workflow 跑完
- **THEN** 两者 conclusion 均为 success，坚果云 step 未跳过

## REMOVED Requirements

### Requirement: check_cost_recovery.py 锁双录页结构（第 149 批）

移除原因：双录页整体作废，脚本名与断言均对应被推翻的交互层，
改名并重写为 `check_prize_return.py`，MUST NOT 保留旧断言。
