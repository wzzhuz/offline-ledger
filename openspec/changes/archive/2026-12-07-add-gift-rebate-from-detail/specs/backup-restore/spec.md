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


### Requirement: 加密备份与全量 CSV 的四类关联字段完整性

加密备份 `.ledgerbak` SHALL 在 `records` 与 `trash` 两侧携带
`linkedRecordId` / `costCents` / `costRecordId` / `costCategoryId` /
`costRootCategoryId` / `paymentGroupId` / `giftRecordId` / `currencyCode`，
恢复后关联 id SHALL 原值保留；旧 15 列备份缺键 SHALL 按 null 兼容。

全量 CSV SHALL 在 `records` 表头与导出行携带 `linkedRowKey` /
`costRowKey` / `giftRowKey` / `paymentGroupId`，
`FullCsvPlanner` SHALL 按 `rowIds` 把三个 RowKey 重映射到恢复后的新 id，
MUST NOT 把旧 id 硬写回去。

以下两项 SHALL 作为**已知边界**登记，本批 MUST NOT 改动 CSV 格式语义：
① 全量 CSV `tables` 不导出回收站，恢复后回收站为空（加密备份才含 trash）；
② `recordKeys` 只含有效流水，关联的原支出已进回收站时三个 RowKey 判空，
CSV 恢复后该关联丢失，加密备份不受影响。

**理由**：使用者要求核查「备份和全量 CSV 导出、恢复当前信息是否全的」。
核查远端 `8051fde` 后加密备份全链路齐全，CSV 四类关联也齐全；
两个边界是既有设计（非缺陷），改动格式语义会牵动 Planner / 表头 /
旧 CSV 兼容，收益低。编辑态丢关联（见 ledger-transactions delta）是
另一条链路的因，导出前若已丢，备份里本来就没有关联。

#### Scenario: 四类关联加密备份往返

- **GIVEN** 库里同时有退款 SETTLEMENT、中奖返款 INCOME、
      返红包 INCOME、同组两条 EXPENSE，以及一条在回收站的派生流水
- **WHEN** 导出加密备份并在另一设备恢复
- **THEN** 四类关联逐项不变，回收站里的关联也不丢

#### Scenario: 全量 CSV 重映射

- **GIVEN** 全量 CSV 含 `giftRowKey` 指向某条原支出
- **WHEN** 解包重建
- **THEN** `giftRecordId` 指向恢复后该原支出的新 id，
      MUST NOT 保留导出前的旧 id

#### Scenario: 已知边界不扩需求

- **GIVEN** 全量 CSV 包
- **WHEN** 解包后查看回收站
- **THEN** 回收站为空（登记为既有边界），MUST NOT 为此新增 trash 表
