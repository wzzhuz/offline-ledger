# full-csv-roundtrip（第 142 批 · v0.2.119）

## Why

使用者对比后发现：Firefly III 导出的 CSV 自带账户 / 分类 / 期初 / 转账 / 标签，
导入基本不用大调整；而本 App 的自有「导出 CSV」只是 `records` 表的 16 列流水投影，
账户定义、期初余额、模板、预算、分类树全都不带。这不是格式不能，而是当初把
自有 CSV 定位成「Excel 核对产物」时没往前多走一步。

由此把「清库重建 = 低成本紧凑化」重新变成一条可走的路：**CSV 不带 id，
天然跨世代兼容**，不需要 ledgerEpoch；旧加密备份仍可整表恢复回旧体系，两套编号互不混用。

## What Changes

### 单文件明文 ZIP（Q1=C）

- 一个 `.ledgercsv.zip`，内部 `manifest.txt` + 8 张按表分的 CSV；拷一个文件即可，
  零目录权限摩擦、零漏拷。多文件目录会重现第 138 批刚修掉的逐层退；
  单文件多段 CSV 要重写解析状态机且 Excel 没法看。
- `java.util.zip` 是 JDK 自带，照抄 `IconPackCodec` 的安全口径：
  条目白名单 / 禁止路径穿越 / 条目数与单表大小上限 / manifest 行数校验。
- 包内所有跨表引用用**稳定名 + rowKey**，不带任何数据库 rowid。

### 携带范围（Q2 推荐）

- 带：账户（含 `initialBalanceCents`）、分类（含 `presetId` / 启用 / 归档 / 排序）、
  标签定义、流水全集（含 TRANSFER / SETTLEMENT、精确 `timestamp`、币种、
  `excludeFromStats`、`linkedRecordId`、优惠 / 手续费、来源幂等键）、预算、模板、
  周期规则、商户别名。
- **不带**：规则组与定义（`definitionJson` 内嵌旧 id，重建后会静默误命中，
  手工在 UI 重选会自动写入新 id，更安全）、回收站、余额调整、分期计划、
  虚拟账本、偏好、自定义图标 PNG。`manifest.notIncluded` 明列。

### 重建

`FullCsvPlanner` 把稳定名行翻成既有 `BackupFile`，整条复用 `importBackup` 的
「单事务全量替换 + defer_foreign_keys + 父先子后 + foreign_key_check + 重算余额」，
不新开第二套写库路径。分配：账户 / 标签 / 流水 / 预算 / 模板 / 周期规则各自从 1 连续；
分类预制行沿用清单固定 `presetId`（保住 `isPresetCategoryId` 语义），
手工行从 `MANUAL_CATEGORY_ID_FLOOR` 起连续。重建前清 `sqlite_sequence`，
让新库主表 id 从 1 连续；`prefs.defaultAccountId` 归零避免指向新账户。

## 边界与翻转

- 第 511–515 行「MUST NOT 引导清库后用 CSV 重建」**仍适用于旧 16 列 CSV**；
  本批新增的是另一条全量包入口，显式修订口径而非悄悄改掉旧契约。
- 旧 8~16 列 CSV、`CsvCodec.HEADER`、导入账单 / 从 CSV 重建 / Firefly III 全部零回归。
- 零改表：`AppDatabase.version` / `Migrations.ALL` / 备份 `CURRENT 13` /
  加密编解码 / 统计与余额真相源 / 4 Tab / 三条铁律全部不动，零新增依赖与权限。


---

## 第 143 批追加（v0.2.120）：三处收口

使用者真机确认全量 CSV 包「已验证，暂未发现问题」，并提出三问，拍板：

1. **rowKey / key**：确认只是包内句柄、旧 id 一律忽略不写回；**顺序令牌小修不做**（零收益，纯外观）。
2. **旧 16 列 CSV 全部移除**：没有从旧 CSV 重建的诉求、不考虑兼容；旧导出只有日期没有精确时间，用于 Excel 核对也不好用；新全量包更齐全且同样可核对。**维护两套不如只保留一套**。删除产品侧「导出 CSV / 从 CSV 重建」入口、`parseRebuild`、`CsvRebuildResolver`、`rebuildFromOwnCsv`、`CsvRebuildOutcome` 及相关单测与静态断言。`CsvCodec.export` 保留为「导入账单」模板样本生成器（8 个既有单测依赖），但 MUST NOT 再暴露到 UI。
3. **加密备份 / 自动快照也收成单文件容器**：使用者指出「打包成一个文件、图标不想要可以自己从压缩包删掉、也没有目录多次回退」——这比第 134 批的同目录伴随包更彻底。按推荐做，并加**「导出时包含自定义图标」开关（默认开）**；全量 CSV 包也读同一开关、把图标放成可删的 `icons.zip` 条目。

### 本批净删

选目录、逐层退、目录里多份选哪份、`BackupFolderPrefs`、`BackupFolderShortcut`、`BackupChoiceDialog`、图标伴随包读写与清理 = 第 134/135/138 批一整套补丁。

### 零改表

`AppDatabase.version 13` / `Migrations.ALL` / 备份 `CURRENT 13` / 信封四头 / `SecureBackupCodec` 密文口径 / 统计与余额真相源 / 4 Tab / 三条铁律全部不动，零新增依赖与权限。v0.2.119 可直接覆盖。
