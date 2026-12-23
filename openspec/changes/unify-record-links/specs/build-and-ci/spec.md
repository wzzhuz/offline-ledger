# build-and-ci delta（unify-record-links）

## ADDED Requirements

### Requirement: 主表零关联列的反面契约锁
静态契约 SHALL 断言 `RecordEntity`、`TrashEntryEntity`、`BackupPayload`、
`FullCsvCodec` 表头中不得出现 5 个旧关联字段。

**理由**：把「主表零冗余、后续只改关联表」固化为守护，防后续图省事又加一列。

**Scenario: 反面触发**
- GIVEN 有人给 `RecordEntity` 加回 `linkedRecordId` 之类的列
- WHEN 运行校验
- THEN 报「主表 MUST NOT 保留关联列」并失败

### Requirement: 注册表与基数边界进契约
契约 SHALL 断言 5 种 kind 的 role / 基数登记完整，并断言「基数规则属注册表、
触及净额模型不属关联层」的边界文案存在。

**理由**：后续调整基数规则时防止误判改动范围。

**Scenario: 新增 kind**
- GIVEN 注册表新增第 6 种 kind
- WHEN 运行校验
- THEN MUST 校验通过且主表结构未变

### Requirement: 迁移步骤与装包口径同步发版
`version_contract.py` / `build.gradle.kts` SHALL 同步 v0.2.177；
Release body SHALL 复述「导出全量 CSV + 加密备份各一份 → 传出手机 → 卸载 →
安装 → 导入 → 逐类抽查」并写明 DB 20→21 覆盖安装会开库失败。

**理由**：`Migrations.ALL` 仍空，装前不导出并传出手机会丢数据。

**Scenario: 发版检查**
- GIVEN 触发发版
- WHEN 生成 Release body
- THEN MUST 含上述 6 步与 DB 21 重装口径

### Requirement: 新写方法登记
关联层的写路径 SHALL 登记进 `WRITE_METHODS` 并被 `db.withTransaction` 包裹。

**理由**：单事务是项目一贯纪律，关联组与成员必须同批写入或回滚。

**Scenario: 关联写入失败**
- GIVEN 一次关联操作同时写组与成员
- WHEN 成员写入失败
- THEN MUST 组行一起回滚，账本零改动
