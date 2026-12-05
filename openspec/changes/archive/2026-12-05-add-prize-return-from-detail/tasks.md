# 任务（第 150 批 · v0.2.126）

> 阶段 0 五项对齐结论与使用者 4 点确认已完成；步骤 1 判定「需要建 change」。
> **实施尚未开始**，逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 五项对齐结论经使用者确认（含填毛额 / 并列 / 默认继承可改 / 架构定义清晰）
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [x] 0.4 四件套经使用者确认后，推送前回显目标仓库与本地源目录并等确认
- [x] 0.5 推送后用 GitHub API 列远端目录逐文件比对

## 1 撤掉交互层（v0.2.125 双录页）

- [x] 1.1 删除 `ui/record/CostRecoveryScreen.kt`
- [x] 1.2 删除 `LedgerApp` 的 `cost-recovery` 路由、`RecordEditorDialog` 的 `onOpenCostRecovery` 与按钮
- [x] 1.3 删除 `SettingsPages` 的「本金回收」卡
- [x] 1.4 删除 Repository 的 `insertNetIncomeWithCost`，`WRITE_METHODS` 换成 `recordPrizeReturn`
- [x] 1.5 `check_settings_menu.py` / `check_about_and_launcher.py` 旧断言同步清理

## 2 数据层：零改表，口径修正

- [x] 2.1 四列、DB version 14、`BackupRecord`、CSV 表头、Mappers 全部零改动，写进 design 留痕
- [x] 2.2 字段语义注释补全：四列为返款 INCOME 专用快照；`linkedRecordId` 为 SETTLEMENT 专用
- [x] 2.3 成本支出 MUST NOT 硬编码 `excludeFromStats = true`（回归断言锁死）
- [x] 2.4 幂等修复 SQL：`costRecordId` 指向的成本 EXPENSE 重置 `excludeFromStats = 0`
- [x] 2.5 新增 DAO `prizeReturnFor(originalId)`：同一原支出仅允许一条返款

## 3 写路径

- [x] 3.1 `recordPrizeReturn(...)` 单事务插恰好一条 INCOME，末尾 `rebuildAllBalancesInternal()`
- [x] 3.2 校验：原支出存在且 EXPENSE、到账 > 0、账户存在、同币种；失败整体回滚
- [x] 3.3 到账无上界（可远大于成本）、到账 < 成本放行
- [x] 3.4 四列由原支出自动带出；`linkedRecordId = null`；MUST NOT 生成 SETTLEMENT / 第三条流水
- [x] 3.5 对方 / 描述 / 备注 / 标签默认继承原支出、可改；标签走 `setRecordTags`

## 4 统计公式修正

- [x] 4.1 `CostNet` 收敛为 `netIncome` / `netExpense` / `deduction` / `incomeDisplay` / `expenseDisplay`；删除 `balance`
- [x] 4.2 `expenseDisplay = netExpenseBase − deduction`；`incomeDisplay = totalIncome − deduction`
- [x] 4.3 结余直接用 `SettlementNet.balance(...)`，MUST NOT 再减成本
- [x] 4.4 分类切片 / 预算 ROOT·CATEGORY / 日均 / 排行分母按 `deduction(cat)` 同步修正，成本不重复计
- [x] 4.5 日线 / 月线 / 年线收入与支出线按同一公式替换
- [x] 4.6 `CostNetTest` 补「没中奖」场景 + 四场景恒等式断言；`SettlementNet` 零改动

## 5 交互层

- [x] 5.1 `RecordDetailPage` 增 `onPrizeReturn`，与「报销 / 退款」并列两个 TextButton
- [x] 5.2 仅 `EXPENSE && 无返款` 显示；已存在返款时提示并跳查看
- [x] 5.3 新增独立全屏页 `PrizeReturnScreen`（`SettingsPageTopBar` 壳），MUST NOT 用 AlertDialog
- [x] 5.4 账户用 `AccountSelectDialog`、收入分类用 `CategorySelectDialog`、标签用 `TagPickerDialog`、时间用 `DateTimeRow`
- [x] 5.5 对方 / 描述 / 备注 / 标签预填原支出值且可改；MUST NOT 出现 `DropdownMenu`
- [x] 5.6 到账填毛额；MUST NOT 提供净额输入框、MUST NOT 拒绝到账 < 成本
- [x] 5.7 详情页增「中奖返款」摘要（到账毛额 / 其中本金 / 净结果），与退款摘要独立

## 6 关于页与文案

- [x] 6.1 `AppFacts.MECHANISMS` 改为「中奖返款怎么记」：先记一笔支出、中奖进详情点入口、没中奖不用管
- [x] 6.2 转义 `\n` 拆 6~8 行、每行 ≤28 字；`AppFactsTest` 断言同步
- [x] 6.3 MUST NOT 承载 `deduction` / 四列 / 快照等设计口径

## 7 备份与全量 CSV 往返

- [x] 7.1 零改动；补回归单测：带四列的返款流水备份重建后关联与净结果不丢
- [x] 7.2 删除→恢复四列不丢（既有映射，补断言）

## 8 静态契约与版本

- [x] 8.1 `check_cost_recovery.py` 改名 `check_prize_return.py`，断言整体翻转（正/反清单见 design 第 7 节）
- [x] 8.2 `check_archive_state.py` 白名单加 `add-prize-return-from-detail`
- [x] 8.3 双 workflow 挂载改名后脚本；本地全量 `scripts/check_*.py` 零失败
- [x] 8.4 `defaultVersionName` 与 `version_contract.EXPECTED_VERSION` → `0.2.126`
- [x] 8.5 主 spec 六个模块补第 150 批修订留痕；活文档 §7.123 登记「实现偏离 spec」教训

## 9 文档与发版

- [x] 9.1 `openspec/project.md` 登记第 150 批；真机验收清单加 5 条
- [x] 9.2 Release body 撤掉「必须卸载重装」，改为「零改表可直接覆盖安装」
- [x] 9.3 push CI 全绿：首次 run 47507762003 两个单测失败（跨月钳制 / CSV presetId），
       已修；run 47508390273 conclusion=success（静态检查 / 单测 / Debug / Release lintVital）
- [x] 9.4 release run 47509006667 success；tag `v0.2.126`；附件
       `offline-ledger-v0.2.126-release-4d9435b2.apk`；坚果云 step success、
       metrics 制品名 `nsfalse` 未跳过；Release body 已写明「零改表可直接覆盖安装」
- [x] 9.5 实测编号回填（不出包、不升版本）


---

## 归档回填（2026-12-05）

- [x] 使用者组级确认归档（口径同第 140 批：**组级确认，非逐条点验**；
      未逐条回报 8 项真机结果，装到手机后的观感仍由使用者持续观察）
- [x] 6 份 delta 的 **11 条 ADDED Requirement / 21 个 Scenario** 逐条合入 `openspec/specs/` 对应模块
- [x] 第 149 批留痕改写为「历史留痕（已推翻）」；本批 **5 条 REMOVED 契约不进主 spec**
- [x] change 移入 `openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`
- [x] `check_archive_state.py` 白名单移除两项，并新增「主 spec MUST 已合入」断言
- [x] 实测编号：push CI `47508390273` / release `47509006667` 全绿，tag `v0.2.126`，
      坚果云 step success（`nsfalse` 未跳过）；本轮**不出包、不升版本、不改代码**
