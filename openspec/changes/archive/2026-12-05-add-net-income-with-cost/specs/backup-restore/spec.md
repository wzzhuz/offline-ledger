# Delta for backup-restore

## ADDED Requirements

### Requirement: 本金回收字段随备份与全量 CSV 往返

`BackupPayload.BackupRecord` SHALL 增 `costCents` / `costRecordId` /
`costCategoryId` / `costRootCategoryId` 四个可空字段，
且 SHALL 带默认值，旧备份缺键时 MUST 解析为 `null`。
全量 CSV `RECORDS` 表头 SHALL 增 `costCents` / `costRowKey` /
`costCategoryKey` / `costRootKey`，MUST NOT 写入数据库 rowid；
`FullCsvPlanner` SHALL 按 `costRowKey` 重映射回 `costRecordId`，
按分类稳定键映射回 `costCategoryId` / `costRootCategoryId`，
复用 `linkedRowKey` 同一套稳定键逻辑。
自动快照 SHALL 自动带上新字段。

#### Scenario: 加密备份往返

- **GIVEN** 一笔「成本 10.00 / 到账 30.00」本金回收（含四字段）
- **WHEN** 导出加密备份 → 清数据 → 导入恢复
- **THEN** 两条流水、配对关系、成本分类与净收入 20.00 全部还原
- **AND** 余额重算后 `B −10.00 / A +30.00`

#### Scenario: 净亏损全量 CSV 包往返

- **GIVEN** 一笔「成本 10.00 / 到账 5.00」本金回收
- **WHEN** 导出全量 CSV 包 → 从 CSV 重建
- **THEN** `costRowKey` 正确重映射，`costCategoryKey` / `costRootKey` 正确还原
- **AND** 统计仍显示收入 0、支出 5.00、结余 −5.00

#### Scenario: 旧备份缺键

- **GIVEN** 一份不含 `costCents` / `costRecordId` / `costCategoryId` / `costRootCategoryId` 键的旧加密备份
- **WHEN** 用新版本导入
- **THEN** 解析成功、旧流水四字段为 null
- **AND** 旧流水的统计与余额零回归

**理由**：配对与成本分类若只存在内存里，备份往返后会丢，
下一次打开就退回「收入 30 / 支出 10」或「中奖 5 元显示负收入」。
稳定键不写 rowid，避免重建后 id 漂移造成关联错指。

---

### Requirement: 改表按稳定版前口径处理

`AppDatabase` SHALL 按 `project.md`「稳定版前的版本策略」调整版本，
`Migrations.ALL` SHALL 保持空、MUST NOT 注册迁移。
系统 SHALL 在出包说明中明确「装前先导出、卸载重装、导入重建」，
MUST NOT 声称可直接覆盖安装。

#### Scenario: 版本与装包说明

- **GIVEN** 设备上装有 v0.2.124 的测试库
- **WHEN** 直接覆盖安装 v0.2.125
- **THEN** 文档明确要求先导出再卸载重装
- **AND** 不出现「可直接升级」的错误表述

**理由**：使用者明确「稳定版前只会用测试数据，数据结构完全不需要考虑升级迁移」，
且「任何阶段 MUST NOT 以会破坏升级为由否决数据结构调整」。
如实写明装包顺序，是第 50 批 BREAKING 变更留下的交付纪律。
