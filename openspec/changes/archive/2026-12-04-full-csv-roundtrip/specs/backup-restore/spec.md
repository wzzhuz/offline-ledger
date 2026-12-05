# backup-restore delta（第 142 批）

## ADDED Requirements

### Requirement: 全量 CSV 包导出与清库重建

系统 SHALL 提供与旧 16 列 CSV 独立的「全量 CSV 包」入口：单文件明文 ZIP，
内部 `manifest.txt` + `accounts / categories / tags / records / budgets /
templates / recurring_rules / aliases` 8 张 CSV。
包内跨表引用 SHALL 只用稳定名与包内 `rowKey`，MUST NOT 携带数据库 rowid。
导出 SHALL 带账户 `initialBalanceCents`、分类 `presetId`、流水精确 `timestamp` /
`currencyCode` / `excludeFromStats` / `linkedRecordId` / `discountCents` /
`feeCents` / `importSource` / `sourceId` / `TRANSFER` 与 `SETTLEMENT`。

第 511–515 行「MUST NOT 引导清库后用 CSV 重建」**仍适用于旧 16 列 CSV**；
本 Requirement 只对全量包路径生效，是对该书面口径的显式修订，旧文保留留痕。

##### Scenario: 导出包是单文件且自描述

- **GIVEN** 账本含同名两卡、预制与手工分类、转账、模板、预算
- **WHEN** 点「导出全量 CSV 包」
- **THEN** 得到一个 `.ledgercsv.zip`，manifest 的 `format` / `version` / 各表行数与实际一致
- **AND** 缺表、表头缺列、行数不符、非法条目名的包 MUST 整包拒绝，MUST NOT 部分写入

##### Scenario: 清库后重建且编号紧凑

- **GIVEN** 系统清除数据后全新库
- **WHEN** 二次确认「将全量替换现有全部数据」并重建
- **THEN** 单事务全量替换、末尾重算余额；账户 / 标签 / 流水 / 预算 / 模板 / 周期规则 id 从 1 连续
- **AND** 预制分类沿用清单固定 `presetId`，手工分类从 100000 起连续
- **AND** `linkedRecordId` 按 `rowKey` 映射，转账双账户、精确时间、币种、标签全部还原
- **AND** 不迁移规则组 / 定义、回收站、余额调整、分期计划、虚拟账本、偏好、自定义图标，manifest 明列

##### Scenario: 旧 CSV 与旧备份零回归

- **WHEN** 用旧 16 列 CSV 走「从 CSV 重建」，或恢复旧加密备份
- **THEN** 两者行为与第 142 批前完全一致；旧备份恢复回旧编号体系，与全量包新体系互不混用

### Requirement: 规则定义 MUST NOT 随全量 CSV 包迁移

`RuleDefinition.definitionJson` 内嵌分类 / 账户旧 id，原地换号会静默误命中；
规则组与定义 SHALL 不进包，重建后由使用者在 UI 重配（重选即写入新 id）。
预算 / 模板 / 周期规则 SHALL 随包往返。

##### Scenario: 重建后规则不静默命中

- **WHEN** 全量包重建完成
- **THEN** 规则列表为空且结果摘要提示手工补；MUST NOT 出现「规则还在但条件指向别的分类」的静默态


---

## 第 143 批 delta：单文件备份容器与旧 CSV 移除

### Requirement: 导出与恢复 SHALL 使用单文件容器

`BackupContainerCodec` SHALL 把 `SecureBackupCodec` 密文原样装进
`data.olbk`，把可选图标装进 `icons.zip`，与 `manifest.txt` 打成**一个 ZIP**。
文件名仍为 `.olbk` / `.ledgerbak`；解码器 SHALL 嗅探 ZIP magic，
非 ZIP 一律按存量裸密文兼容。系统 SHALL 使用 `CreateDocument` /
`OpenDocument` 单文件契约，MUST NOT 再选目录、列目录里多份备份、或持久化目录权限。
自动快照 SHALL 写同一容器，文件名 / tree 目录 / 保留 7 份 / 原子写不变。

##### Scenario: 图标可选增强

- **GIVEN** 使用者关闭「导出时包含自定义图标」或在桌面手工删除 `icons.zip`
- **WHEN** 恢复该备份
- **THEN** 数据照常恢复，`custom:` 关联降级；MUST NOT 因缺图标整包拒绝

### Requirement: 设置页 SHALL 提供导出图标开关

开关 SHALL 默认开，且 SHALL 同时作用于加密备份、自动快照、全量 CSV 包三类导出。
图标在容器内 MUST 保持明文，导出结果 MUST 如实告知。

### Requirement: 旧 16 列 CSV 产品能力 SHALL 移除

「导出 CSV」/「从 CSV 重建」入口、`parseRebuild`、`CsvRebuildResolver`、
`rebuildFromOwnCsv` SHALL 删除，且 MUST NOT 考虑旧文件兼容。
`CsvCodec.HEADER`（16 列）作为「导入账单」模板保留；
读到旧自有 CSV 时 SHALL 明确提示改用全量 CSV 包，MUST NOT 静默当第三方账单导入。
