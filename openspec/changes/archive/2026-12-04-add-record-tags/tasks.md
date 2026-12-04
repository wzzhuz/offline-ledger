# 任务 · add-record-tags（v0.2.54）

## 阶段 0：对齐（本批已完成）

- [x] 0.1 核查标签在代码 / 文档 / 数据往返中的现状
- [x] 0.2 联网核查一羽 / Firefly III / 随手记 / 鲨鱼记账的标签与多标签支持
- [x] 0.3 五项对齐结论经使用者「按你拟的」放行（Q1A / Q2A / Q3A / Q4A / Q5A）
- [x] 0.4 四件套 + 第 10 个静态脚本落本地、自查全绿
- [x] 0.5 **推送门禁**：已回显并获确认，四件套推至 `01fe4e2a6b54`：目标仓库与文件清单回显，等使用者点头

## 阶段 1：数据层（已完成）

- [x] 1.1 新增 `TagEntity` / `RecordTagCrossRef` / `TagDao`（含批量取、整体替换、统计聚合）
- [x] 1.2 `AppDatabase version = 8`、entities 与 `tagDao()`；`Migrations.ALL` 保持空
- [x] 1.3 `SeedCallback.onCreate` 追加 3 条预置标签；`SeedData.categories` 零改动
- [x] 1.4 `TrashEntryEntity` 加 `tagNames`；`toTrash` / `toRecord` 同步
- [x] 1.5 `deleteRecord` 存快照、`restoreRecord` 重绑

## 阶段 2：四条往返（已完成）

- [x] 2.1 备份 DTO 加 `BackupTag` / `BackupRecord.tagNames`；Exporter / Snapshot / importBackup 同步
- [x] 2.2 `CsvRow.tags` + `CsvCodec` HEADER / export / parseImport / parseRebuild / detectFormat
- [x] 2.3 `exportCsvRows` / `importCsvRows` / CSV 重建落标签
- [x] 2.4 `FireflyEntry.tags` 透传 + `importFirefly` 落标签；`note` 不再含标签串
- [x] 2.5 更新 `docs/FireflyIII导入说明.md` 与 Firefly 预览页「不会导入标签系统」文案

## 阶段 3：UI 与统计（已完成）

- [x] 3.1 `EditorState.tagNames` / `load` 回填 / `save` 写关联 + 多选弹层
- [x] 3.2 `FilterValues` / `RecordFilter` / `pagedFiltered` 的 EXISTS 子查询 + 筛选面板
- [x] 3.3 `RecordRow.tagNames` + 明细行 / 详情页 / 下钻 sheet 的 chips
- [x] 3.4 `TagDao.tagStats` + 统计页标签卡（不给百分比 + 明示口径）
- [x] 3.5 `TagManagerScreen` + `composable("tags")` + 设置页入口 + ViewModel CRUD

## 阶段 4：验证与交付（已完成）

- [x] 4.1 10 个静态检查全 PASS、双 CI 全绿
- [x] 4.2 版本号 → `0.2.54`，出包，tag / Release / digest 核对
- [x] 4.3 实测回填（活文档 §7.57 / project.md），归档校验保持 `[ ]`

## 真机待验（第 140 批已回填 `[x]`）

- [x] 5.1 记一笔多选、编辑回填、改名后历史同步、不产生重复标签
- [x] 5.2 标签管理页增删改排归档、预置 3 个标签只在全新安装出现
- [x] 5.3 明细按标签筛选、行内 / 详情 / 下钻 chips 不挤压金额
- [x] 5.4 统计标签卡条形与金额笔数一致、无百分比、口径说明可见
- [x] 5.5 备份往返 / CSV 往返 / Firefly 导入 / 回收站恢复四条链路标签不丢
- [x] 5.6 CSV `tags` 列与逗号禁用校验、旧文件缺列兼容
- [x] 5.7 **`version 8` 覆盖安装确实开库失败**；卸载重装 + 导入备份后数据完整
- [x] 5.8 分类仍互斥、转账仍无分类、预制分类逐字段零回归
- [x] 5.9 §8 第 45–74 批既有真机待验项整体继承

## 实测结果（2026-11-25）

- push CI `45644673082` 全绿；出包 CI `45646127262` 全绿；tag `v0.2.54 → fda2826a9053`
- APK `offline-ledger-v0.2.54-release-fda2826a.apk` / 3,496,216 B /
  SHA256 `b3df463720d39f9d46a5b90ade25de84fed404a66ac0b82b365e1023c8010e46`
- 三轮失败：可空 `formatCents` / 漏 Hilt `provideTagDao` / 单测 HEADER 15→16 与 `dropLast(2)`
- 诊断 `build.yml` 逐字节恢复、comment 删除 204；Release body 追加升表警示
- §8 真机待验项已于第 140 批整体回填 `[x]`（尤其 5.7 覆盖安装开库失败 + 卸载重装后导入备份完整）



---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **9 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
- **C 5.4 专项**：复验确认「当前周期、当前币种下没有带标签的流水时 `TagRankCard` 整卡不渲染」是既有设计（`StatsScreen.kt` 的 `if (rows.isEmpty()) return`）；记一笔带未归档标签的 EXPENSE 后卡片正常出现（标题「标签」+ 口径说明 + 金额 / 笔数 / 相对条形、无百分比）。按使用者确认验收通过。
- **下轮归档待办**：把「无带标签流水时 SHALL 不渲染标签卡」写进 `category-stats` 主 spec，消除「契约说有、零数据时可发现性为零」的漂移；本轮不动 Requirement。
