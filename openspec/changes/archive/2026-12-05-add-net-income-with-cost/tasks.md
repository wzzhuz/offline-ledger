# 任务（第 149 批 · v0.2.125）

> 本清单在阶段 0 五项对齐结论与步骤 1 判定确认后新建，**实施尚未开始**。
> 逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 产出五项对齐结论并经使用者确认（含「允许零收入」与「允许净亏损」修订）
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [x] 0.4 四件套经使用者确认后，推送前回显目标仓库与本地源目录并等确认
- [x] 0.5 推送后用 GitHub API 列远端目录逐文件比对 blob sha

## 1 数据模型（改表）

- [x] 1.1 `RecordEntity` 增 `costCents: Long?` / `costRecordId: Long?` / `costCategoryId: Long?` / `costRootCategoryId: Long?`，写清字段语义注释
- [x] 1.2 `TrashEntryEntity` 同步四列，删除 / 恢复不丢
- [x] 1.3 `AppDatabase.version` 按稳定版前口径重置；`Migrations.ALL` 保持空、`SeedData` 列清单核对
- [x] 1.4 MUST NOT 复用 `linkedRecordId`；静态断言锁「INCOME 不带 linkedRecordId 语义」
- [x] 1.5 `costCents` MUST NOT 加 `<= amountCents` 约束；净亏损场景 `costCents > amountCents` 合法

## 2 写路径

- [x] 2.1 `LedgerRepository` 新增 `insertNetIncomeWithCost(...)`，登记进 `WRITE_METHODS`
- [x] 2.2 单事务内写恰好 2 条流水（成本 EXPENSE + 到账 INCOME），末尾 `rebuildAllBalancesInternal()`
- [x] 2.3 校验：成本 > 0、到账 > 0、两账户同币种、账户存在、成本分类 / 收入分类有效
- [x] 2.4 到账 < 成本 MUST 放行；到账 / 成本 ≤ 0、跨币种、账户不存在 MUST 整体回滚、账本零变化
- [x] 2.5 成本支出 `excludeFromStats = true`；MUST NOT 生成 SETTLEMENT / TRANSFER / 第三条流水
- [x] 2.6 两条流水各自 `timestamp` / 账户 / 金额与输入逐笔一致，走 `withResolvedRoot` 与币种继承
- [x] 2.7 INCOME 行写入 `costCents` / `costRecordId` / `costCategoryId` / `costRootCategoryId`

## 3 统计与展示净额

- [x] 3.1 新增纯 JVM `engine/CostNet.kt`：`costNetIncome` / `costNetExpense` / `incomeDisplay` / `expenseDisplay` / `balance`，MUST NOT 改写 `SettlementNet`
- [x] 3.2 新增只读成本聚合（月 / 日 / 区间 / 按币种），同时返回 `costIncomeGrossCents` 与 `costCents`，全部带 `type='INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0`
- [x] 3.3 新增按 `costCategoryId` / `costRootCategoryId` 归集 `costNetExpense` 的只读分类聚合
- [x] 3.4 既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、`StatRules` 零改动
- [x] 3.5 明细页顶部收入 / 支出 / 结余 / 日头统一走净额
- [x] 3.6 统计页总收入 / 总支出 / 日均 / 进度条 / 排行分母 / 趋势收入线 / 支出线 / 净结余线统一走净额
- [x] 3.7 分类占比 / 预算 / 下钻明细零回归；净支出 5 元按成本分类进入支出侧
- [x] 3.8 MUST NOT 用 `totalIncome − totalCost` 直接钳到 0（会把普通收入也吃掉）
- [x] 3.9 跨月按到账月 t2 归集，累计恒等于 `到账 − 成本`，写进 spec 理由

## 4 记一笔入口

- [x] 4.1 新增「本金回收」入口，一屏填 付款账户 / 成本 / 成本时间 / 成本分类 / 收款账户 / 到账 / 到账时间 / 收入分类
- [x] 4.2 净结果由系统派生，MUST NOT 提供净额输入框，MUST NOT 拒绝到账 < 成本
- [x] 4.3 双时间选择器复用既有日历，两个账户选择器复用 `AccountSelectDialog` 唯一出口
- [x] 4.4 成本分类用支出分类选择器，收入分类用收入分类选择器，MUST NOT 混用一套选择器
- [x] 4.5 入口名 MUST NOT 写成「彩票中奖」；默认路径仍 ≤3 次交互（铁律 3）
- [x] 4.6 收入详情页展示「其中本金 X / 净收入 Y」或「其中本金 X / 净支出 Y」，并可跳对应成本流水

## 5 关于页举例

- [x] 5.1 `AppFacts.MECHANISMS` 增「本金回收怎么记」，10 / 30 / 20 具体数字 + 零收入 + 中奖 5 记支出 5
- [x] 5.2 转义 `\n` 拆 7 行、每行 ≤28 字；词与 UI 逐词对齐
- [x] 5.3 MUST NOT 承载 `costCents` / 阈值 / 备份兼容等设计口径（§7.114）
- [x] 5.4 跑 `scripts/check_kotlin_strings.py`；`check_about_and_launcher.py` 与 `AppFactsTest` 补条目断言

## 6 备份与全量 CSV 往返

- [x] 6.1 `BackupPayload.BackupRecord` 加四字段（带默认值，旧备份缺键解析为 null）
- [x] 6.2 全量 CSV `RECORDS` 表头加 `costCents` / `costRowKey` / `costCategoryKey` / `costRootKey`，MUST NOT 写 rowid
- [x] 6.3 `FullCsvPlanner` 按 `costRowKey` 重映射回 `costRecordId`，按分类稳定键映射 `costCategoryId` / `costRootCategoryId`
- [x] 6.4 加密备份 / 自动快照 / 全量 CSV 包往返后配对、分类与净结果零回归（含净亏损 10/5）
- [x] 6.5 旧备份 / 旧 CSV 包导入零回归

## 7 单测与静态契约

- [x] 7.1 `CostNetTest` 纯 JVM 单测：30/10、10/10、5/10、普通收入 + 净亏损、跨月累计、结余恒等式
- [x] 7.2 写方法单测：2 条流水字段逐笔一致、到账 < 成本放行、非法金额拒绝、事务回滚、同币种拒绝、口径过滤
- [x] 7.3 分类统计单测：净支出 5 元按成本分类进入分类占比 / 预算，净收入 20 元按收入分类
- [x] 7.4 备份 / CSV 往返单测覆盖新字段（含旧包缺键）
- [x] 7.5 全量静态脚本本地自查（含未挂载脚本），`check_archive_state.py` 白名单加本 change
- [x] 7.6 新增静态断言锁「到账 < 成本放行」，MUST NOT 锁死 `require(income >= cost)` 旧边界
- [x] 7.7 `defaultVersionName` 与 `EXPECTED_VERSION` 同步 `0.2.125`（P3-a 单一真相）
- [x] 7.8 新增静态检查挂 `build.yml` / `release.yml` 双 workflow

## 8 不改清单（守护）

- [x] 8.1 零改 `StatRules.SQL_STAT_RELEVANT` / 6 条收支聚合 SQL / `aggregateAccountDeltas` / `LedgerEngine` / 余额重算
- [x] 8.2 零改 `SettlementNet` / SETTLEMENT 生成链路 / 第 147、148 批行为
- [x] 8.3 零改 4 Tab、三条铁律、零新增依赖 / 权限 / `INTERNET`
- [x] 8.4 3 个进行中 change（`refund-settlement-detail` / `unify-settlement-net-display` / `stats-period-picker`）零改动
- [x] 8.5 主 spec 同步：delta 合并回 `openspec/specs/` 时旧文不删、以修订说明留痕

## 9 真机验收（留 `[ ]`，由使用者确认）

- [ ] 9.1 与银行 App 逐笔核对 t1 / B / 10 与 t2 / A / 30 两条流水，账户余额 `B −10 / A +30`
- [ ] 9.2 30 元到账：明细页与统计页显示「收入 20 / 支出 0 / 结余 +20」，无 10 元支出
- [ ] 9.3 10 元到账零收入场景：两条流水仍在、`B −10 / A +10`、收入 0 / 支出 0 / 结余 0
- [ ] 9.4 5 元到账净亏损场景：两条流水仍在、`B −10 / A +5`、收入 0 / 支出 5 / 结余 −5
- [ ] 9.5 净支出 5 元按成本分类进入分类占比 / 预算；普通收入不被吃掉
- [ ] 9.6 双时间选择器、两账户选择器、两类分类选择器、收入详情页净结果展示、关于页举例观感
- [ ] 9.7 成本 / 到账 ≤ 0 被拒且不写库；跨币种账户不出现在选择器
- [ ] 9.8 旧备份 / 全量 CSV 包恢复零回归；稳定版前卸载重装流程可走通
- [ ] 9.9 跨月场景累计仍等于 `到账 − 成本`

## 10 出包

- [x] 10.1 push CI 全绿（静态检查 / 单测 / Debug / Release lintVital）：run 47502256449 success
- [x] 10.2 release 全绿：run 47502853071 success；tag `v0.2.125`；附件 `offline-ledger-v0.2.125-release-e1213a7d.apk`；坚果云 step success、metrics 制品名 `nsfalse` 未跳过
- [x] 10.3 实测编号回填（不出包、不升版本）；Release body 与 release.yml 均已写明「改表需卸载重装」，并撤掉「可直接覆盖安装」的误导句


---

## 归档回填（第 150 批 · 2026-12-05）

- [x] 使用者确认「可以归档」；本 change 移入 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`
- [x] **delta 不合入主 spec**：一次性双录页、成本支出 `excludeFromStats = true`、
      `CostNet.balance`、v0.2.125 卸载重装、`check_cost_recovery.py` 均已由第 150 批推翻
- [x] 仍有效的数据层（四列快照 / DB version 14 / 备份与全量 CSV 四列兼容）由
      `add-prize-return-from-detail` 的正式 Requirement 继承并重新定义
- [x] 主 spec 6 个模块的第 149 批留痕改写成「历史留痕（已推翻）」，消除规格腐烂
- [x] 本轮只归档与合并 spec：不出包、不升版本、不改代码
