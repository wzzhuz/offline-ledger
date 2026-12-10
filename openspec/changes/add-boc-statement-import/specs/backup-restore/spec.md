## ADDED Requirements

### Requirement: 中行流水文本解析器

系统 SHALL 提供纯 JVM 的 `BocStatementCodec`，读取使用者本机离线转出的 UTF-8 CSV / TSV 文本（可带 BOM），**按列名定位、顺序无关**；MUST NOT 读取加密 PDF，MUST NOT 接收查看密码。

解析 SHALL 识别中行「交易流水明细清单」12 列（记账日期 / 记账时间 / 币别 / 金额 / 余额 / 交易名称 / 渠道 / 网点名称 / 附言 / 对方账户名 / 对方卡号·账号 / 对方开户行）与页眉（交易区间 / 行数 / 借方发生数 / 贷方发生数 / 页数）；多页重复表头与末页 `END` 行 SHALL 跳过；`----` / `**` 脱敏占位 SHALL 读空串。解析结果 SHALL 映射为既有 16 列 `CsvRow` 模板，MUST NOT 新增列、MUST NOT 改动 `CsvCodec.HEADER` / `FireflyCsvCodec` / `FullCsvCodec` / `BackupPayload` 的格式语义。

**理由**：PDF 解密与转文本由使用者在本机完成，App 只吃文本即可零新增依赖；复用既有 16 列模板避免第二套写路径。

#### Scenario: 多页重复表头
- **GIVEN** 一份 3 页转出的文本，每页重复 12 列表头、末页带 `END`
- **WHEN** 解析
- **THEN** 表头行与 `END` 不计入数据行，行数与页眉「行数」一致

#### Scenario: 旧格式零回归
- **GIVEN** 既有自有 16 列 CSV 导入、Firefly III `transactions.csv`、加密备份、全量 CSV 包
- **WHEN** 走各自入口
- **THEN** 行为与本 change 前逐项一致，MUST NOT 被中行解析器拦截

### Requirement: 前移后的期初与起算日随全链路备份往返

「导入中行流水」改写的 `initialBalanceCents` 与 `initialBalanceDate` SHALL 沿用既有 `BackupPayload.BackupAccount` 映射、`FullCsvCodec` 的 accounts 表头与 `LedgerMappers` 双向转换，随加密备份 `.olbk`、自动快照、全量 CSV 包往返不丢；格式语义 SHALL 零改动、SHALL NOT 新增列。查看密码、PDF 原文、中间文本 SHALL NOT 进入任何备份 / 快照 / CSV / 导出 DTO。

**理由**：改的是既有字段的值，不是新字段；备份格式若为此改表头，会破坏旧文件兼容与稳定版前的往返契约。

#### Scenario: 往返不丢
- **GIVEN** 导入后账户期初 1088887 分、起算日 20160505
- **WHEN** 导出加密备份 → 卸载重装 → 导入恢复，或导出全量 CSV 包 → 重建
- **THEN** 两处值逐字符 / 逐分一致，其它字段零改动

#### Scenario: 旧文件兼容
- **GIVEN** 无中行导入历史的旧加密备份 / 旧全量 CSV 包
- **WHEN** 恢复
- **THEN** 成功且 `initialBalanceDate` 按既有 `null` 兼容规则处理，MUST NOT 抛缺列异常


## ADDED Requirements

### Requirement: 中行 BOC 去重跨 records 与 trash

BOC 导入的重复检测（`bocDuplicateCount` 与 `importBocStatement` 的逐行查重）SHALL 改为在
`records UNION ALL trash` 上按 `(importSource, sourceId)` 计数，MUST NOT 只查 `records`。
配对移入回收站的那笔 SHALL 仍能被识别为「已导入」；彻底清除回收站后该键方才失效，
此边界 SHALL 写入 `docs/中行流水转CSV操作说明.md`。

本 Requirement SHALL 零改表实现：DB 仍 17、`Migrations.ALL` 仍空，
`BackupPayload` / `FullCsvCodec` 表头 / 加密备份信封语义 MUST NOT 改动。

**理由**： pairing 把其中一笔从 `records` 物理移入 `trash`，旧的
`countByImportSource` 只查 `records` 会让被删侧 CSV 被误判「未导入」；
多数情况第三道起点自检仍会整批拒（`b₀ ≠ opening`），但在「该文件净变动恰为 0」边界下
会重插被删那一笔。改为跨表计数消除误判与边界重插。

#### Scenario: 配对后重复导入被删侧 CSV
- **GIVEN** A→B 已配成 `TRANSFER`，B 侧原 `INCOME` 在 trash 中
- **WHEN** 再次选择 `B1888_2025.csv` 导入
- **THEN** 跨表去重计数 = 行数 → 直接提示「这份中行流水已全部导入过」，账本零改动，
  MUST NOT 重插、MUST NOT 二次改写期初

#### Scenario: 彻底清除回收站后
- **GIVEN** 使用者对 B 侧那条执行「彻底清除」
- **WHEN** 再次导入同一份 CSV
- **THEN** 去重键失效，按新数据处理；操作说明 SHALL 已提示该边界
