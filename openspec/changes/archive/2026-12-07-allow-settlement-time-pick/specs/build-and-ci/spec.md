# Delta for build-and-ci

## ADDED Requirements

### Requirement: 退款时间静态契约与案例断言

`check_settlement_time.py` SHALL 挂 `.github/workflows/build.yml` 与
`release.yml` 双 workflow，正面 MUST 锁：
`DetailViewModel.settle` 的 `atEpochMilli` 形参、
退款对话框内 `DateTimeRow`、调用点显式传 `settleTimestamp`、
`AppFacts.CASE_STUDIES` 第 4 条标题与关键数字、
`AppFactsTest` 案例数 4 与新断言、`check_about_and_launcher.py` 锚点。
反面 MUST 主动拦：调用点残留 `System.currentTimeMillis()`、
退款对话框内嵌套第二层 dialog、案例回到 `MECHANISMS`、
`recordSettlement` 签名被改、`AppDatabase.version` 被改。

`check_about_and_launcher.py` 案例锚点列表 SHALL 追加本批关键句；
`AppFactsTest` 的 `assertEquals(3, AppFacts.CASE_STUDIES.size)` SHALL 改 4，
`titles` 列表 SHALL 追加「刷卡金返还怎么记」。
`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」。

**理由**：第 150/152 批教训 —— 边界翻转时旧口径要同时进反面断言，
否则「UI 加了时间但 ViewModel 仍写死」不会被 CI 拦下。

#### Scenario: 写死时间被拦下

- **GIVEN** 有人把调用点改回 `System.currentTimeMillis()`
- **WHEN** 跑 `check_settlement_time.py`
- **THEN** 返回非 0 并指出具体残留锚点

#### Scenario: 全量检查

- **GIVEN** 四件套与实现落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本升 0.2.134 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.134`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。本批零改表（DB version 14），
Release body SHALL 沿用「可直接覆盖安装、装前仍建议先导出备份」，
MUST NOT 写「必须卸载重装」。
release workflow SHALL 产出 `v0.2.134` tag 与坚果云上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

**理由**：本批零改表、同签名，覆盖安装不应丢数据；时间字段进了流水表，
必须靠真机与逐文件比对确认「只加可选时间、不改既有行为」。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.134`，坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致
