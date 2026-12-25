# 统一记录关联层 任务清单

## 1. 关联表与注册表（DB 21）
- [x] 1.1 `record_link_groups` / `record_link_members` Entity + DAO；`groupKey` 唯一索引
- [x] 1.2 kind 注册表：5 种 kind 的 role 集合、基数、展示模板、是否参与余额/统计
- [x] 1.3 `AppDatabase` version 21，`Migrations.ALL` 仍空
- [x] 1.4 纯 JVM 单测：注册表基数校验 5 种组合

## 2. 主表收编
- [x] 2.1 删 `RecordEntity` / `TrashEntryEntity` 5 个关联列
- [x] 2.2 `RecordDao` 6 处关联查询改按关联表 JOIN + kind 分流
- [x] 2.3 `EditorEntityMerge` / `LedgerMappers` / `BocTransferMatcher` 改读关联表
- [x] 2.4 `LedgerRepository` 写路径：删除 / 回收站恢复时成员行不丢
- [x] 2.5 逐类等价性单测：`SettlementNet.balance`、`CostNet.deduction`、
      同组恰好两条、返款 LIMIT 1、SETTLEMENT 累计限额 ≤ 原金额

## 3. 迁移通道
- [x] 3.1 `FullCsvCodec` records 表头删 5 列，加 `LINK_GROUPS` / `LINK_MEMBERS`
- [x] 3.2 `FullCsvPlanner` 一处集中转换器：旧 5 列 → 组/成员；新两段直读
- [x] 3.3 `BackupPayload` 删 5 字段、加 `linkGroups` / `linkMembers`，转换器共用
- [x] 3.4 显式版本守卫：新版文件旧版拒绝读并给可读提示；新版能读旧版
- [x] 3.5 单测：旧 CSV / 旧备份导入 4 类完整还原；新 CSV / 新备份往返不丢

## 4. 既有 4 类详情页等价
- [x] 4.1 详情页按 `recordId` 查所属组、按 kind 选模板
- [x] 4.2 4 类既有文案 / 入口 / 净额展示与迁移前逐字等价
- [x] 4.3 编辑器 4 类关联入口改走关联表，删除「结算本金取该笔本金」误导文案

## 5. INVESTMENT_LOT 新能力
- [x] 5.1 注册 kind：BUY 1 条、EXIT N 条、status OPEN/CLOSED
- [x] 5.2 关联候选：时间严格更早（同日比 timestamp）、同投资账户、组未 CLOSED、
      未归档、不 firstOrNull、不自动挑、不整批拒
- [x] 5.3 「标记完全取回」开关 → `status = CLOSED`，候选立即消失
- [x] 5.4 详情页组汇总卡：累计投入 / 累计到账 / 已实现收益 / 持有天数 /
      简化年化（标注「首笔买入至末笔取回」）/ 组内角色明细
- [x] 5.5 三条守恒单测：Σ组收益 = 账户投资损益、Σprincipal = Σ投入、组卡零写库

## 6. 契约与版本
- [x] 6.1 反面锁：主表 / Trash / BackupPayload / CSV 表头不得出现 5 个旧关联字段
- [x] 6.2 注册表基数规则与 §9 边界文案进契约
- [x] 6.3 `check_transaction_annotations.py` 登记新写方法；`check_archive_state.py` 当期白名单
- [x] 6.4 `version_contract.py` / `build.gradle.kts` → v0.2.177；release body 复述 §7 步骤

## 7. 真机验收
- [ ] 7.1 按 design.md §7 完成导出双份 → 传出手机 → 卸载 → 安装 → 导入
- [ ] 7.2 逐类抽查一条旧数据（报销冲减 / 中奖返款 / 返红包 / 同笔支付 / 定期），
      月度结余与趋势与迁移前逐分一致
- [ ] 7.3 新能力：一对多关联、CLOSED 后候选消失、时间更早过滤、组卡收益与年化
- [ ] 7.4 删除→回收站恢复关联不丢；重复导入 0 写入
- [ ] 7.5 新版导出的文件旧版拒绝读（可读提示）；失败回退装回 v0.2.176 能恢复
- [ ] 7.6 详情页排版 / 关联 sheet 手感 / 候选空列表提示

## 第 198 批留痕（v0.2.177，DB 20→21，统一记录关联层）

- 方案（使用者确认）：5 个旧关联字段全收编（投资类型当前无关联数据，`linkedInvestmentId` 直接删、不迁移）；主表零关联列，改 `record_link_groups` / `record_link_members` 两表 + 纯 JVM kind 注册表；CSV 与加密备份双通道导出/导入，导入器一处集中转换旧 5 列；DB 21 一次卸载重装；导入预览不加关联入口，全部导完后再在详情页关联；只展示时间更早且未标记完全取回的买入行；组卡展示累计投入 / 到账 / 收益 / 持有天数 / 简化年化。
- 落地：① 两表 + `RecordLinkDao` + `RecordLinkRegistry`（5 种 kind 的 role 基数 / 展示模板 / 边界注释）；② 主表 / Trash / BackupRecord 删 5 列，6 处 DAO 关联查询改 JOIN + kind 分流，`EditorEntityMerge` / `LedgerMappers` / `BocTransferMatcher` / `SeedCallback` 同步；③ 4 类写路径改 `attachToLinkGroup` / `createPaymentSplitGroup`，导入导出补 `linkGroups` / `linkMembers`；④ `FullCsvCodec` VERSION=2 加两段表与旧包兼容，`FullCsvPlanner.buildLinks` 集中转换；`BackupSchema.CURRENT` 15 版本守卫；⑤ `InvestmentLotMath` 组卡 + 3 个纯 JVM 场景，详情页组卡与「关联买入」「标记完全取回」入口；⑥ `check_record_links.py` 新契约 + 13 个既有契约正面锁迁移 + WRITE_METHODS / 双 workflow / v0.2.177 同步。
- 修复链（每推一次等编译）：`281c3b0` KSP MissingType（新 Entity 未注册进 `@Database`）→ `4f666c1` 补注册 + 加密备份导出漏关联层 + 旧 CSV 额外列保留 → `becb706` LedgerMappers 删列遗留 4 处逗号 → `19735ff` 详情页宿主补 import → `50b6174` 单测口径同步（旧包转换器真覆盖）→ `4697494` 版本守卫漏掉 VERSION=1 旧包。`编译与校验` run 全绿（静态契约 / 单测 / Debug / Release lintVital / 签名核对 / 制品上传）。
- 发版 run `51244434487` 全步骤 success，含「上传到坚果云」；指标制品 `offline-ledger-metrics-v0.2.177-p-m-nsfalse` 证明真实上传。
- 坚果云：`/my-apps/offline-ledger-releases/offline-ledger-v0.2.177-release-46974943.apk`；SHA256 `69384c17449b42094185289cc97f131b17462037da0e4a66d37ac4de2ee3897e`（Release notes 校验信息）。
- 数值验证（与 `InvestmentLotMath` / 转换器等价的独立 Python 复现 4 组）：① 一笔买入 3 笔取回（投入 100000.00 / 到账 101000.00）→ 收益 **+1000.00**、持有 365 天、简化年化 1.00%；② 使用者实际数据（投入 500000.00 / 到账 500654.16）→ 收益 **+654.16**、持有 999 天、年化 0.048%，与成本池口径同源；③ 真实亏损清算 → 收益 −8000.00、年化 −8.00%，可展示；④ 旧 5 列集中转换器：报销冲减 / 中奖返款 / 返红包 / 同笔支付 → 4 组 9 成员（2 / 2 / 3 / 2），成员角色与基数规则一致。
- 真机待验：见 `docs/真机验收待确认清单.md` 第 198 批；CI 全绿不替代真机，尤其 4 类旧数据迁移后月度结余 / 趋势逐分一致这一条。

## 第 199 批补充留痕（v0.2.179，关联入口冷启动修复）

- 使用者真机反馈「定期的操作关联关系入口在哪，没找到」：候选查询只认已入组的 BUY，而第一组只能由该入口创建，形成冷启动死锁。
- 修复：候选改从 `records` 出发 LEFT JOIN 关联表（未入组买入行可建第一组）、`LinkBuyCandidateRow.groupId/groupKey` 可空、ViewModel 传 `selfId` 排除自身、候选为空给只读提示；`check_record_links.py` 加正反面锁，`v0.2.179` 版本与 release body 同步。
- 实现提交 `b19dee4` → push CI 全绿；发版 run `51717919704` success 含坚果云；SHA256 `3e2c08cb1a9c8f8d83b30760a118ac9858404d9e44ae0d5b6a4b1ca952945a53`。
- 入口：明细 → 点开「投资·收回」流水 → 详情页「关联买入（N 笔候选）」；第 7 组真机验收项仍留 `[ ]`，补充清单见 `docs/真机验收待确认清单.md` 第 199 批补充。
