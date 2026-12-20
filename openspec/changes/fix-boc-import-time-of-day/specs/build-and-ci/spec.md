## ADDED Requirements

### Requirement: 中行导入时间写入口径 MUST 有静态契约与纯 JVM 单测守护

`check_boc_import_time.py` MUST 挂 `build.yml` 与 `release.yml`，
断言 `BocStatementCodec` 含 `timestamps` / `LedgerClock` / `atTime`，
`importBocStatement` 方法体含 `timestamps[i]` 与 size 校验、
**不含** `toEpochMilli(ld)`，`SettingsViewModel` 传入过滤后的时间列表，
`CsvCodec.HEADER` 仍 16 列、`RecurringSchedule.toEpochMilli` 定义不变。
`BocStatementCodecTest` MUST 含「同日两笔不同时间还原」「缺列 notices」
「非法时间整批拒」用例。

理由：症状是「导入成功、金额全对、只有时间错」，三道自检与 CI 既有断言都不会报，
只能靠结构断言防回归；时间换算是纯 JVM，单测可覆盖。

#### Scenario: 退回 12:00 即 CI 失败
- **GIVEN** 有人把 `importBocStatement` 的 timestamp 改回 `toEpochMilli(ld)`
- **WHEN** push 触发编译与校验
- **THEN** 静态检查失败，构建不通过

#### Scenario: 时间单测守住真实值
- **GIVEN** 纯 JVM 单测构造 `01:11:35` 与 `19:08:52` 两行
- **WHEN** 解析并还原成 Asia/Shanghai 本地时间
- **THEN** 分别等于 01:11:35 与 19:08:52，且两值不相等
