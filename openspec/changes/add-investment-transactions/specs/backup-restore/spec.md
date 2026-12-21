# Delta for backup-restore

## ADDED Requirements

### Requirement: DB 18 与两列备份兼容

`AppDatabase.version` SHALL 升到 **18**，`Migrations.ALL` SHALL 保持空（稳定版前既定口径），`fallbackToDestructiveMigration` MUST NOT 注册；覆盖安装旧库 SHALL 开库失败，装包口径 MUST 为「装前导出加密备份 → 卸载 → 安装 → 导入重建」，Release body MUST 写明。`BackupSchema.CURRENT` SHALL 同步升版，`BackupPayload` 的 `BackupAccount` SHALL 加 `settlementTail4`、`BackupRecord` SHALL 加 `principalCents`，`LedgerMappers` 双向转换 SHALL 同步；旧备份缺键 SHALL 按 null 兼容（`gain = 0`、无结算尾 4），历史流水、分类、账户零回归。加密备份信封四项头部字段、导入重算与 `rebuildAllBalancesInternal()` 单一权威写入路径 MUST NOT 改动。

#### Scenario: 新字段往返
- **GIVEN** 一条带 `principalCents` 的 INVESTMENT 流水与一个带 `settlementTail4` 的投资账户
- **WHEN** 导出加密备份、卸载重装后导入
- **THEN** 两字段原值恢复，余额重算结果与导出前逐分相同，损益聚合仍为 `amount − principal`
- **AND** 自动快照与全量 CSV 包往返不丢

#### Scenario: 旧备份缺键
- **GIVEN** 一份不含两字段的旧加密备份
- **WHEN** 导入到 DB 18
- **THEN** 两字段按 null 处理，旧流水 gain 为 0，账本余额与历史统计零回归
- **AND** 不因缺键整批拒绝

**理由**：`project.md` 明写「任何阶段 MUST NOT 以会破坏升级 / 要写 Migration / 旧备份读不了为由否决数据结构调整」，改表合规；但该批仍落在稳定版前「测试数据、卸载重装」口径，必须如实写清装包顺序。

### Requirement: 全量 CSV 表头加两列且旧 CSV 兼容

`FullCsvCodec` 的 accounts 表头 SHALL 加 `settlementTail4`，records / trash 表头 SHALL 加 `principalCents`；导出必带、导入缺列 SHALL 按空串 / null 兼容（沿用 16 列模板与后续增列的既有做法）。`FullCsvPlanner` 重建 SHALL 把两列带入 `RecordEntity` / `AccountEntity`，并复用 `importBackup` 外层 `withTransaction` 与末尾重算；MUST NOT 新开写余额分支，MUST NOT 改变 ZIP 容器形态或图标可选伴随包语义。

#### Scenario: 缺列旧 CSV
- **GIVEN** 一份不含 `principalCents` / `settlementTail4` 列的旧全量 CSV 包
- **WHEN** 重建账本
- **THEN** 两列按空值处理，流水与账户条数、余额、统计零回归
- **AND** 不出现列数不匹配导致整包拒

#### Scenario: 新包导出含两列
- **GIVEN** 本机含 INVESTMENT 流水与投资账户
- **WHEN** 导出全量 CSV 包
- **THEN** 对应表头与各行带上本金 / 结算尾 4，重建后损益与识别能力可还原

**理由**：全量 CSV 是明文自描述容器，增列向后兼容已有成熟做法；把两列纳入往返，避免「备份能恢复、CSV 重建丢属性」的两份真相。
