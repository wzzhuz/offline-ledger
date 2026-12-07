# 任务：第 158 批

> 前置：`allow-settlement-time-pick` 已出 `v0.2.134`，案例数已为 4。

## 1. 数据模型与迁移

- [x] 1.1 `RecordEntity` / `TrashEntryEntity` 新增 `paymentGroupId: String?`
- [x] 1.2 `AppDatabase.version` 14→15；按项目稳定版前既定口径**不注册 Migration**，
      `Migrations.ALL` 保持空数组（实施期核查修正：2026-12-06）
- [x] 1.3 `BackupPayload` / `FullCsvCodec` 表头与读写 / `FullCsvPlanner` 解析 /
      `LedgerMappers` 同步（UUID 字符串原样透传，非 rowKey 重映射）
- [x] 1.4 `SeedData` 默认值与 `LedgerMappers` 映射
- [x] 1.5 旧 14 列备份导入升级往返零回归

## 2. 写方法

- [x] 2.1 `LedgerRepository.recordWalletOffset(...)`，登记 `WRITE_METHODS`
- [x] 2.2 `walletUsed = min(当前余额, 原价)`，MUST NOT 透支
- [x] 2.3 100% 抵扣插 1 条；混合插 2 条共享 `paymentGroupId`
- [x] 2.4 两条共享时间 / 分类 / 对方 / 描述 / 备注 / 标签，`bindTags` 逐条
- [x] 2.5 `withTransaction` + 末尾 `rebuildAllBalancesInternal()`，失败全回滚
- [x] 2.6 纯 JVM 单测：100% / 混合 / 余额为 0 / 跨币种 / 归档 / 回滚

## 3. 记一笔入口

- [x] 3.1 EXPENSE 表单 chips 栏加「用权益账户抵扣」
- [x] 3.2 `AccountSelectDialog` 限 PREPAID / 未归档 / 同币种
- [x] 3.3 复用 `CategorySelectDialog` / `TagPickerDialog` / `DateTimeRow`
- [x] 3.4 预览显示「原价 / 立减金 / 实付」再保存，MUST NOT 静默拆两条
- [x] 3.5 静态契约反面拦 `DropdownMenu` / 新写时间组件

## 4. 详情页合成

- [x] 4.1 明细列表仍两条（对齐账户流水）
- [x] 4.2 详情页按 `paymentGroupId` 查同组，合成显示「原价 / 权益抵扣 / 实付」
- [x] 4.3 删一条时同组另一条不跟着删；回收站恢复后关联不丢

## 5. 统计与余额

- [x] 5.1 两条都是普通 EXPENSE，`StatRules` / 6 条聚合 SQL / `SettlementNet` /
      `CostNet` 零改动
- [x] 5.2 统计支出 = 原价之和；净资产 = 账户余额之和，恒等式单测覆盖
- [x] 5.3 分类占比 / 预算 / 趋势按原价归集，不新开抵扣分支

## 6. 关于页案例

- [x] 6.1 `AppFacts.CASE_STUDIES` 追加第 5 条「立减金怎么记」（9 行短句）
- [x] 6.2 `AppFactsTest` 案例数 4→5、`titles` 追加、新增短行断言
- [x] 6.3 `check_about_and_launcher.py` 案例锚点追加本条关键句
- [x] 6.4 `check_kotlin_strings.py` PASS；MUST NOT 重复改第 157 批锚点

## 7. 静态契约

- [x] 7.1 新增 `check_wallet_offset.py`，挂双 workflow
- [x] 7.2 正面锁：`paymentGroupId` 全链路、写方法、PREPAID 限定、合成详情、案例
- [x] 7.3 反面拦：复用 `linkedRecordId` / `costRecordId` 做支付组、
      透支、按实付记统计、`DropdownMenu`、改统计 SQL、漏改 `AppDatabase.version`
- [x] 7.4 全量 `scripts/check_*.py` 零失败

## 8. 发版

- [x] 8.1 `defaultVersionName` / `version_contract.py` → `0.2.135`
- [x] 8.2 Release body 写明「改表，装前导出备份、覆盖安装失败需卸载重装再导入」
- [x] 8.3 push CI 静态检查 / 单测 / Debug / Release lintVital 全绿
- [x] 8.4 release 出 `v0.2.135` tag + 坚果云上传（step 未跳过）
- [x] 8.5 按 commit sha 用 Trees API 逐文件比对远端 blob 一致

## 9. 真机验收（留白）

- [ ] 9.1 车险：信用卡明细仅 −5000、立减金 +1000、统计车险 4000
- [ ] 9.2 100% 抵扣消费：立减金自动减、信用卡零新增流水
- [ ] 9.3 最后一笔 200 / 余额 30：拆 30+170、银行 −170 对齐、详情合成正确
- [ ] 9.4 覆盖安装 / 备份导出恢复 / 回收站恢复后关联不丢
- [ ] 9.5 案例第 5 条整行可点、字号观感

## 10. 不做（如实登记）

- 「报销 / 退款」入口改名 → 既有 UI 原词，留痕不扩需求
- 权益账户与支付宝自动同步 → 仍靠「余额调整」校准
- 跨币种 / 一钱包抵多笔 / 部分回冲 → 本批拒绝
- 场景 2 案例 → 已归第 157 批，本批不动

## 11. 实施与发版留痕（2026-12-06）

- 实现 commit `a6bba7b`：`paymentGroupId` 全链路（Entity / Trash /
  BackupPayload / FullCsvCodec / FullCsvPlanner / 恢复）、DB 14→15、
  `recordWalletOffset` 写方法（登记 `WRITE_METHODS`）、
  `WalletOffsetMath.split` 纯 JVM 单测、`WalletOffsetScreen` 独立全屏页
  （复用 `AccountSelectDialog` / `CategorySelectDialog` / `TagPickerDialog` /
  `DateTimeRow`）、详情页按 `paymentGroupId` 合成、案例第 5 条
- 静态契约 `check_wallet_offset.py` 挂双 workflow；全量 `check_*.py` 零失败
- 版本 `0.2.135`；`9f286d8` 修正 Release body 写明「改表 DB 14→15、
  装前导出备份、覆盖安装开库失败需卸载重装再导入」
- push CI `47641152917` / `47642114693` success；
  release `47642128716` success（静态 / 单测 / R8 / 建 tag / 坚果云五步全绿）
- 产物 `offline-ledger-v0.2.135-release-9f286d8e.apk`，**3.61 MiB**；
  按 commit sha 用 Trees API 逐文件比对远端 blob 一致
- 真机 §9 五项仍 `[ ]`，待使用者按组级确认回填

### 11.1 实施期核查修正（已同步进 design 与 3 份 delta）

项目自稳定版前一律**不注册 Migration**（`Migrations.ALL` 保持空数组、
`MigrationContractTest.ALL.isEmpty()` 断言零改动）。因此本批是
「version 14→15 + 卸载重装再导入备份」，**不是**「注册加列 Migration」；
四件套里写「注册 Migration」的语句已按实际改写，MUST NOT 读成漏做。
旧备份导入按 `paymentGroupId = null` 升级，往返零回归由单测守护。

## 12. 批次间依赖说明（第 159 批，v0.2.136）

使用者在验本批（`v0.2.135`）时一并反馈了详情页退款时间弹窗与返回栈
两处真机回归，根因在 `DetailScreen.kt` 的退款 / 中奖返款二级态，
**与本批权益钱包写路径无关**。修复随 `v0.2.136` 出包，
登记在 `allow-settlement-time-pick/tasks.md` §10；
本批 §9 真机五项仍留 `[ ]`，不受影响、也不提前回填。
