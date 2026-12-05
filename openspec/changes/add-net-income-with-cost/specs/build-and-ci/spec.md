# Delta for build-and-ci

## ADDED Requirements

### Requirement: 新写方法与净结果单测纳入静态契约

`scripts/check_transaction_annotations.py` 的 `WRITE_METHODS` SHALL 增
`insertNetIncomeWithCost`，并 SHALL 校验其 `db.withTransaction` 包裹与末尾重算。
系统 SHALL 新增纯 JVM `CostNetTest`，覆盖 30/10 净收入、10/10 零收入、
5/10 净亏损、普通收入 + 净亏损、非法金额拒绝、跨月累计、结余恒等式；
SHALL 新增写方法、分类统计与备份往返单测。
新增静态断言 SHALL 锁「到账 < 成本放行」并 SHALL 主动拦截
`require(incomeCents >= costCents)` / 「到账需不小于成本」等旧边界字面串，
MUST NOT 把已废弃边界锁成契约。
新增静态断言 SHALL 挂 `build.yml` / `release.yml` 双 workflow，
`check_archive_state.py` 白名单 SHALL 加本 change。
`defaultVersionName` 与 `EXPECTED_VERSION` SHALL 同步 `0.2.125`。

#### Scenario: 写方法漏事务包裹

- **GIVEN** 有人删掉新写方法的 `db.withTransaction`
- **WHEN** CI 跑静态检查
- **THEN** 检查失败并使 job 失败
- **AND** 不产出一个「流水已记但余额未变」的版本

#### Scenario: 旧边界被改回来

- **GIVEN** 有人把写方法改回 `require(incomeCents >= costCents)`
- **WHEN** CI 跑新增静态断言
- **THEN** 检查失败并使 job 失败
- **AND** 不产出一个「中奖 5 元无法保存」的版本

#### Scenario: 关于页转义被破坏

- **GIVEN** 用脚本拼接 Kotlin 源码使 `\n` 变成真实换行
- **WHEN** 跑 `check_kotlin_strings.py` 与 `check_about_and_launcher.py`
- **THEN** 检查失败
- **AND** 不产出一个编译期报 `Expecting a top level declaration` 的版本

#### Scenario: 版本单一真相

- **GIVEN** `defaultVersionName` 改为 `0.2.125`
- **WHEN** 跑版本契约检查
- **THEN** `EXPECTED_VERSION` 与之一致，检查通过

**理由**：踩坑清单 §1.1 的转义坑犯过两次，靠脚本而非口头提醒；
§4.6「声称完成但代码不在」要求推送后用 API 校验；
第 141 批登记过「活跃期 vs 归档期语义相反」的断言自撞坑，
本批边界刚从「拒绝净亏损」翻转为「放行净亏损」，
静态断言 MUST 锁新语义而不是锁旧字面量。
