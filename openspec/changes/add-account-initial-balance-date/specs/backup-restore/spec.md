## ADDED Requirements

### Requirement: 期初余额起算日随全链路备份往返且旧文件缺列兼容

`initialBalanceDate` SHALL 出现在 `BackupPayload.BackupAccount`、
`LedgerMappers` 的 `toEntity` / `toDto` 两处、
`FullCsvCodec` 的 accounts 表头、`FullCsvPlanner` 的解析、
`LedgerRepository` 建 / 改账户签名与 `SeedData` INSERT 列清单，
MUST NOT 在任何一环被丢成 0 或伪造日期。

**旧文件兼容是硬约束**：旧加密备份缺该键 SHALL 反序列化为 `null`；
旧全量 CSV 表头缺该列或该列为空 SHALL 读成 `null`，
MUST NOT 因缺列导致整份导入失败，MUST NOT 改动其它字段的往返结果。
全量 CSV 表头 SHALL 只**追加一个可空列**，MUST NOT 改变既有列的顺序与语义
（备份 / CSV 格式语义零改动）。

**理由**：改表批次必须能安全卸载重装再导入；若旧备份读不进来或把
「未指定」写成 0（会被显示成 1970-01-01 之类的伪日期），追溯能力反而变成脏数据。

#### Scenario: 旧备份导入

- **GIVEN** 一份 `v0.2.146` 导出的加密备份（无 `initialBalanceDate`）
- **WHEN** 在 `v0.2.147` 卸载重装后导入
- **THEN** 所有账户该字段为 `null`，其它字段逐项一致，冷启动正常
- **AND** 新导出后再导入，显式设置的起算日不丢

#### Scenario: 旧 CSV 缺列

- **GIVEN** 一份无 `initialBalanceDate` 表头的全量 CSV
- **WHEN** 导入
- **THEN** 成功且该字段为 `null`，MUST NOT 抛缺列异常
- **AND** 新 CSV 往返后显式日期逐字符一致
