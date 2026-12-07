# Delta for backup-restore

## ADDED Requirements

### Requirement: 同笔支付组列随全链路备份往返

`paymentGroupId` SHALL 进入 `RecordEntity` / `TrashEntryEntity` /
`BackupPayload` / 全量 CSV 表头与读写 / `FullCsvPlanner` rowKey 重映射 /
恢复链路。同组两条的关联 SHALL 在导出 → 恢复后不丢，
恢复后详情页仍能合成展示。旧 14 列备份 SHALL 可导入并升级，
缺失列按 null 处理，旧流水零回归。

本批 `AppDatabase.version` SHALL 14→15。实施期核查修正：项目自稳定版前
一律**不注册 Migration**（`Migrations.ALL` 保持空数组），
故覆盖安装会开库失败，SHALL 卸载重装再导入备份，
MUST NOT 写成「可直接覆盖安装」。`paymentGroupId` 是 UUID 字符串、
不是外键 id，全量 CSV SHALL 原样透传，MUST NOT 套 rowKey 重映射。
加密信封结构与全量 CSV **格式语义** SHALL 不变（只增一列），
`.icons.zip`、余额调整、标签、模板、规则覆盖层 SHALL 零回归。

**理由**：改表是使用者明确接受的代价；关联列若漏进任一环节，
恢复后「一笔消费」会散成两条互不相识的流水。

#### Scenario: 备份往返

- **GIVEN** 一笔 30+170 混合抵扣，两条共享 `paymentGroupId`
- **WHEN** 导出加密备份并在另一设备恢复
- **THEN** 两条关联不变，详情页仍合成显示 200 / 30 / 170

#### Scenario: 旧版本备份升级

- **GIVEN** `v0.2.134` 导出的 14 列备份
- **WHEN** 在 `v0.2.135` 导入
- **THEN** `paymentGroupId` 为 null，全部旧流水逐项一致

#### Scenario: 回收站往返

- **GIVEN** 同组两条中的一条被删进回收站后恢复
- **WHEN** 打开详情
- **THEN** 合成关系恢复，MUST NOT 出现半组残影
