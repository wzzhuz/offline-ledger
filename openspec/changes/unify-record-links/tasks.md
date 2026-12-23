# 统一记录关联层 任务清单

## 1. 关联表与注册表（DB 21）
- [ ] 1.1 `record_link_groups` / `record_link_members` Entity + DAO；`groupKey` 唯一索引
- [ ] 1.2 kind 注册表：5 种 kind 的 role 集合、基数、展示模板、是否参与余额/统计
- [ ] 1.3 `AppDatabase` version 21，`Migrations.ALL` 仍空
- [ ] 1.4 纯 JVM 单测：注册表基数校验 5 种组合

## 2. 主表收编
- [ ] 2.1 删 `RecordEntity` / `TrashEntryEntity` 5 个关联列
- [ ] 2.2 `RecordDao` 6 处关联查询改按关联表 JOIN + kind 分流
- [ ] 2.3 `EditorEntityMerge` / `LedgerMappers` / `BocTransferMatcher` 改读关联表
- [ ] 2.4 `LedgerRepository` 写路径：删除 / 回收站恢复时成员行不丢
- [ ] 2.5 逐类等价性单测：`SettlementNet.balance`、`CostNet.deduction`、
      同组恰好两条、返款 LIMIT 1、SETTLEMENT 累计限额 ≤ 原金额

## 3. 迁移通道
- [ ] 3.1 `FullCsvCodec` records 表头删 5 列，加 `LINK_GROUPS` / `LINK_MEMBERS`
- [ ] 3.2 `FullCsvPlanner` 一处集中转换器：旧 5 列 → 组/成员；新两段直读
- [ ] 3.3 `BackupPayload` 删 5 字段、加 `linkGroups` / `linkMembers`，转换器共用
- [ ] 3.4 显式版本守卫：新版文件旧版拒绝读并给可读提示；新版能读旧版
- [ ] 3.5 单测：旧 CSV / 旧备份导入 4 类完整还原；新 CSV / 新备份往返不丢

## 4. 既有 4 类详情页等价
- [ ] 4.1 详情页按 `recordId` 查所属组、按 kind 选模板
- [ ] 4.2 4 类既有文案 / 入口 / 净额展示与迁移前逐字等价
- [ ] 4.3 编辑器 4 类关联入口改走关联表，删除「结算本金取该笔本金」误导文案

## 5. INVESTMENT_LOT 新能力
- [ ] 5.1 注册 kind：BUY 1 条、EXIT N 条、status OPEN/CLOSED
- [ ] 5.2 关联候选：时间严格更早（同日比 timestamp）、同投资账户、组未 CLOSED、
      未归档、不 firstOrNull、不自动挑、不整批拒
- [ ] 5.3 「标记完全取回」开关 → `status = CLOSED`，候选立即消失
- [ ] 5.4 详情页组汇总卡：累计投入 / 累计到账 / 已实现收益 / 持有天数 /
      简化年化（标注「首笔买入至末笔取回」）/ 组内角色明细
- [ ] 5.5 三条守恒单测：Σ组收益 = 账户投资损益、Σprincipal = Σ投入、组卡零写库

## 6. 契约与版本
- [ ] 6.1 反面锁：主表 / Trash / BackupPayload / CSV 表头不得出现 5 个旧关联字段
- [ ] 6.2 注册表基数规则与 §9 边界文案进契约
- [ ] 6.3 `check_transaction_annotations.py` 登记新写方法；`check_archive_state.py` 当期白名单
- [ ] 6.4 `version_contract.py` / `build.gradle.kts` → v0.2.177；release body 复述 §7 步骤

## 7. 真机验收
- [ ] 7.1 按 design.md §7 完成导出双份 → 传出手机 → 卸载 → 安装 → 导入
- [ ] 7.2 逐类抽查一条旧数据（报销冲减 / 中奖返款 / 返红包 / 同笔支付 / 定期），
      月度结余与趋势与迁移前逐分一致
- [ ] 7.3 新能力：一对多关联、CLOSED 后候选消失、时间更早过滤、组卡收益与年化
- [ ] 7.4 删除→回收站恢复关联不丢；重复导入 0 写入
- [ ] 7.5 新版导出的文件旧版拒绝读（可读提示）；失败回退装回 v0.2.176 能恢复
- [ ] 7.6 详情页排版 / 关联 sheet 手感 / 候选空列表提示
