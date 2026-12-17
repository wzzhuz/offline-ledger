# 账单周期诊断卡表格化 + 本期消费净额（简化口径）

**Change ID**：`add-billing-net-summary`
**批次**：第 174 批
**版本**：计划 `v0.2.153`（实施轮升，四件套轮不动版本号；由 `scripts/version_contract.py` 单一确认真相）
**状态**：四件套待过目。业务代码一行未动；未推远端、未归档、未出包。
**前置**：第 172 批 `add-billing-amount-breakdown`（v0.2.151 已发版）提供诊断卡与 `BillingBreakdown`；第 173 批 `add-billing-period-export`（v0.2.152 已发版）提供本期核对 CSV 导出。
**归属**：新开 change，不并入第 172/173 批（理由见 `design.md` §2）。

## Why

### 先记结论：对不上银行的根因已查明，不是 App 的 bug

使用者手工核算定位：**还上一期账单时转入金额转多了，银行把多出的部分在转入当天直接归还了本期已出账单**，于是银行「按账单周期查看」的金额变小。这属于银行侧结算行为（还款溢缴冲减本期已出账单），App 把还款 TRANSFER 排除在账单周期之外本身没错。

覆盖该场景要引入还款溢缴、冲减归期等整套结算模型，**使用者明确「这种复杂场景暂时不考虑，实现太复杂了」**。
本批 MUST NOT 改 `¥X` 口径、周期生成、时间线、日切、余额算法、唯一统计口径；
第 172/173 批的诊断与取证通道保留有效，只是这次排查用不上了。

### 本批要解决的

`BillingPeriodRecordsScreen` 诊断卡（第 172 批）是 `breakdown.lines.forEach { Text(...) }`
一串连续文本 + 台账/币种两行 + 输入框 + 归因候选列表，全挤在一个 `Column` 里：
**一大坨文本，不便阅读**，且想直接看到一个「扣掉退款后」的本期数字，而不是自己拿分解行加减。

使用者提出公式 **「实际支付 − 退款 + 分期摊入」**，核查确认在「不考虑上期结转 / 已还 / 费用」前提下成立：

```
本期消费净额（含分期摊入）
  = 支出实付 − (收入 INCOME + 退款 SETTLEMENT) + 分期摊入
  ≡ ¥X − 2×(收入+退款) − 其它
```

`amountCents` 恒正、是实付列（原价 = `amountCents + discountCents`），而 `¥X` 把
INCOME / SETTLEMENT 都按**正数**加进去；这个新数字正好把第 172 批归因器里
「退款方向：差额约为退款合计 2 倍」候选**直接算出来显示**，不是新发明口径。
`INCOME`（返红包等落到信用卡）在银行侧同样是冲减项，推荐一起减，并在表里单列。

⚠️ **命名坑**：银行那一栏也叫「本期应还金额」，同名不同义
（活文档 §7.110「名词先映射到具体列」/ §7.164「账单金额一词两义」）。
新数字按推荐命名 **「本期消费净额（含分期摊入）」**，并标注
「不含上期应还 / 已还 / 利息年费手续费；与银行『本期应还金额』不是同一个量」。

**表格化**：Material3 无稳定 DataTable，也不该为此引依赖；
用 `Row` + 固定权重自绘 4 列「项目 / 金额 / 笔数 / 计入」，诊断行灰色，
行点击沿用现有 `focusKey` 筛 id 列表。纯 UI 改动，不动任何数据。

## 对齐结论（阶段 0，使用者 2026-12-17「做。按推荐来。」确认）

| # | 项 | 结论 |
|---|---|---|
| ① | 要解决什么 | 诊断卡一大坨文本不好读，且想直接看到「扣掉退款后」的本期数字 |
| ② | 改什么 / 不改什么 | 见下「范围」两节 |
| ③ | 关键约束 | 三条铁律；新数字是**第三个只读量**，MUST NOT 进统计 SQL / 余额算法 / 备份 / CSV 产品格式 / 导出结构；命名 MUST 避开银行「本期应还金额」；自绘表格零新增依赖、零新增权限、零 `INTERNET`；改 UI 前必读活文档；改完同步 spec + 挂静态契约 + 白名单登记第 174 批；沙盒无 Android SDK，走 GitHub + Actions |
| ④ | 验收标准 | 见下「验收标准」 |
| ⑤ | 被否决的方案及原因 | 结论：所有「改 `¥X` 去等于新数字」「把银行完整应还公式搬进 App」「引 DataTable 依赖」「把新数字写进余额或统计」「回退导出功能」均被否决；逐条理由见 `design.md` §9 |

### 范围：改什么

- `core/billing/BillingAmountBreakdown.kt` 的 `BillingBreakdown` 增带**纯 JVM 只读派生字段**
  `netConsumptionCents`（`expenseCents − incomeCents − settlementCents + installmentCents`，
  等价于 `¥X − 2×(收入+退款) − 其它`）；不改 `lines` / `totalCents` / `detailIds` /
  `currencyByRecordId` 任何语义，不改 `BillingGapAttributor` 与 `build()` 的分区判定。
- `BillingPeriodRecordsScreen` 诊断卡：
  - 分解行由连续 `Text` 改为自绘 4 列表格（项目 / 金额 / 笔数 / 计入），
    诊断行灰色、点击沿用 `focusKey` 筛 id 列表
  - 表头下新增一行「本期消费净额（含分期摊入）¥…」，标注简化口径与「不是银行本期应还额」
  - 表格恒等式行、台账/币种行、银行应还额输入、Δ 与候选、导出入口全部保留
- 新增纯 JVM 单测 `BillingNetSummaryTest` 与静态契约
  `scripts/check_billing_net_summary.py`，挂 `build.yml` / `release.yml`；
  `check_archive_state.py` 白名单登记第 174 批当期。
- 回填活文档 §7.165（根因结论 + 命名坑 + 表格化取舍）、`openspec/project.md` 发版留痕、
  `docs/真机验收待确认清单.md` 第 174 批真机项。
- 版本 `v0.2.153`（实施轮），零改表（DB 17），从 `v0.2.152` 可直接覆盖安装。

### 范围：不改什么（硬边界）

- **不改 `¥X` 金额口径**：`Σ amountCents + 分期摊入` 与
  `BillingHistoryViewModel.load()` 的 `amountCents` / `detailIds` 语义零改动；
  不改全局统计与唯一统计口径、6 条收支聚合 SQL / `StatRules` / `SettlementNet` / `CostNet`。
- 不改 `BillingCycle` / `BillingCycleTimeline` 的周期生成、日切半开区间、规则时间线、
  过渡期覆盖、`period.contains` / `isShiftedToNext`；不改第 172 批归因器行为与候选文案。
- 不改第 173 批导出功能与 `BillingPeriodExportCodec` 的结构（4 类 section / 固定表头 /
  `rowKind` 四集合）；导出 CSV **不带新数字**（保持第 173 批结构零回归）。
- 不改公共 `RecordListRowCard` / `RecordListRow` / `RecordDao` 投影 / 分页 /
  明细 Tab / 24 期历史账单卡片 / 路由 / 4 Tab 骨架。
- 不改旧 `CsvCodec.HEADER`（16 列）、全量 CSV 包 8 表口径与「不含分期计划」断言、
  加密备份信封四项头部、备份 DTO、全量 CSV 重建、账单导入、FF3 导入。
- 不改表结构（`AppDatabase.version = 17`、`Migrations.ALL` 仍空）、
  `LedgerEngine` 唯一余额算法；零新增 Gradle 依赖、零新增权限、零 `INTERNET`。
- **不**为银行侧「还款溢缴冲减本期已出账单」建模（使用者明确暂不考虑）、
  **不**把银行完整应还公式搬进 App、**不**自动改账、**不**回退已发版的导出功能。

## 验收标准（可测）

- **GIVEN** 任一期的诊断卡，**WHEN** 展开，**THEN** 4 列表格列对齐、
  每行项目/金额/笔数/计入齐全，诊断行以 Neutral 色且标注「仅诊断」，
  点击计入行或诊断行仍按 `focusKey` 筛对应 id 列表。
- **GIVEN** 分解数据，**WHEN** 计算 `netConsumptionCents`，
  **THEN** 恒等于 `expenseCents − incomeCents − settlementCents + installmentCents`，
  亦恒等于 `totalCents − 2×(income+settlement) − other`；
  `¥X` / `detailIds` / `lines` 一字未动，分解恒等式校验仍成立。
- **GIVEN** 页面文案，**WHEN** 阅读，**THEN** 出现「本期消费净额（含分期摊入）」、
  「不含上期应还 / 已还 / 利息年费手续费」，且 MUST NOT 用「本期应还金额」指代该数字；
  INCOME 与 SETTLEMENT 方向在表中可核对。
- **GIVEN** 银行应还额输入、Δ 候选与导出入口，**WHEN** 使用，**THEN** 行为零回归；
  导出 CSV 结构仍是 4 类 section、固定表头、`currencyCode` 列。
- **GIVEN** 24 期卡片、诊断卡、既有三类导出、旧备份 / 全量 CSV 往返，
  **WHEN** 装新包，**THEN** 零回归；从 `v0.2.152` 可直接覆盖安装。
- **GIVEN** 真机 360dp 窄屏，**WHEN** 展开表格，**THEN** 4 列不截断不重叠
  （此项真机留白，CI 全绿不替代真机观感）。

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— 新增本期消费净额只读行与表格化 Requirement（ADDED）
- `specs/build-and-ci/` —— 新增派生字段单测与静态契约 Requirement（ADDED）

**触及的文档**：`docs/页面优化经验与避坑指南.md`、`openspec/project.md`、
`scripts/check_archive_state.py`、`docs/真机验收待确认清单.md`。

**是否需要重新安装包**：否（零改表、同签名，直接覆盖安装）。
**是否会丢数据**：否。
**行为变化**：账单周期逐笔页诊断卡多一个只读计算行并改为表格；账本金额真相源零改动。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：

- [x] 不违反三条铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

**补充说明**：新数字是分解数据的只读派生，不产生第二套真相源、不写任何持久化介质，
符合「账要算得准」；纯 UI 自绘表格零新增依赖、零权限、零上传，符合「数据是你的」；
只读页面零新增写路径，不影响记账摩擦。使用者已明确复杂结算场景暂不考虑，
本批不绕过 `project.md` 的任何约束。
