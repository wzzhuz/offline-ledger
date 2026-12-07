# Delta for backup-restore

## ADDED Requirements

### Requirement: giftRecordId 随全链路备份往返且改表 15→16

`giftRecordId` SHALL 进入 `RecordEntity` / `TrashEntryEntity` /
`BackupPayload`（带默认值）/ 双向 Mapper / 导出构造 / 导入构造 /
`FullCsvCodec` 表头与读写 / `FullCsvPlanner` / `SeedData` 默认值 /
静态断言字段差集。关联 SHALL 在导出 → 恢复后不丢，
回收站删除 → 恢复后关联 SHALL 不出现半组残影。
旧 15 列备份 SHALL 可导入并升级，缺失列按 null 处理，旧流水零回归。

本批 `AppDatabase.version` SHALL 15→16。沿用第 158 批实施期核查结论：
项目稳定版前一律**不注册 Migration**（`Migrations.ALL` 保持空数组），
故覆盖安装会开库失败，SHALL 卸载重装再导入备份，
MUST NOT 写成「可直接覆盖安装」。
加密信封结构与全量 CSV **格式语义** SHALL 不变（只增一列），
`.icons.zip`、余额调整、标签、模板、规则覆盖层 SHALL 零回归。

**理由**：改表是使用者明确接受的代价；关联列若漏进任一环节
（尤其 `exportSnapshot` 里手工构造的 trash DTO，§7.115 高发区），
恢复后「关联记录」会静默丢失，且同设备覆盖导入也会丢。

#### Scenario: 加密备份往返

- **GIVEN** 一笔加油支出 200 与一条返红包 INCOME 20 带 `giftRecordId`
- **WHEN** 导出加密备份并在另一设备恢复
- **THEN** 关联不变，两条详情页均显示「关联记录」
- **AND** 统计仍为支出 1020 / 收入 20 / 结余 −1000

#### Scenario: 旧版本备份升级

- **GIVEN** `v0.2.138` 导出的 15 列备份
- **WHEN** 在 `v0.2.139` 导入
- **THEN** `giftRecordId` 为 null，全部旧流水逐项一致

#### Scenario: 全量 CSV 往返

- **GIVEN** 全量 CSV 含 `giftRecordId` 列
- **WHEN** 导出再导入
- **THEN** 关联 id 原样保留，MUST NOT 被 rowKey 重映射误改
