# 账单周期金额构成分解与银行应还额差额归因

**Change ID**：`add-billing-amount-breakdown`
**批次**：第 172 批
**版本**：计划 `v0.2.151`（实施轮升，四件套轮不动版本号；由 `scripts/version_contract.py` 单一确认真相）
**状态**：四件套待过目。业务代码一行未动；未推远端、未归档、未出包。
**前置**：`unify-record-list-pages`（第 168 批，已发版收口）提供账单周期逐笔独立页与公共渲染出口；`add-boc-statement-import`（第 170/171 批，v0.2.150）已发版。
**归属**：新开 change，不并入任何活跃 change（理由见 `design.md` §2）。

## Why

使用者真机反馈：**信用卡按账单周期查看的金额与银行「本期应还金额」对不上，
但流水一条条比对没有发现缺失**。记录太多，App 里手工一笔笔加总不现实。

核查确认这不是缺记录，而是**两个量不是同一个东西 + App 只给了一个压扁的数字**：

1. 银行「本期应还金额」是账户结算量：上期应还 − 已还 + 本期消费 − 退款
   + 利息/年费/手续费 + 分期当期 ± 取现等。
2. App 账单周期金额（`BillingHistoryViewModel.load`）是**本期消费流水的单向合计**：
   `¥X = Σ amountCents + 分期摊入`，其中
   - 集合：`recordsForBillingCycle` 按 `localDate BETWEEN` 粗筛，再由
     `period.contains` 半开时间区间精筛（日切 / 规则时间线 / 过渡期覆盖只决定「算哪一期」）
   - 排除：`type != TRANSFER`、`id !in excluded`（挂分期计划的全额 EXPENSE）
   - 不过滤：`excludeFromStats`、币种、其余 type
   - 金额列：`amountCents` 恒正、是**实付**；原价 = `amountCents + discountCents` 不参与聚合
   - 分期：`installmentCentsInRange` 只算 `!settled`，而 `excludedRecordIds` 不过滤 `settled`
3. 结果只压成 `¥X` 一个数字：逐笔页顶部仅「本期合计 ¥X · N 笔 · 含分期 ¥Y」，
   静态契约只锁「排除 TRANSFER」「不过滤 excludeFromStats」「分期摊入/剔除」，
   **没有任何一条守卫符号方向或分解可核对**，差额在 CI 里永远不会暴露。

另有一处名词坑：本仓第 129 批把「账单金额（原价）」定义为单笔
`amountCents + discountCents`，与信用卡账单的「本期应还金额」不是一回事
（活文档 §7.110）。本 change 的 UI 措辞 MUST 显式区分，不得复用该词指代银行数字。

## 对齐结论（阶段 0，2026-12-16 使用者确认五项 + 自动归因 + 新开 + 输入不落盘）

| # | 项 | 结论 |
|---|---|---|
| ① | 要解决什么 | 不手算就能定位「银行本期应还 vs App 账单周期金额」的差额落在哪一层 |
| ② | 改什么 / 不改什么 | 见下「范围」两节 |
| ③ | 关键约束 | 三条铁律；账单周期只影响本只读视图；归因器纯 JVM 放 `core/billing/`，与 `BillingCycle` / `SettlementNet` 同构；成因候选 MUST NOT 自动改账；改 UI 前必读活文档；改完同步 spec 并挂新静态契约 + 白名单登记；沙盒无 Android SDK，走 GitHub + Actions |
| ④ | 验收标准 | 见下「验收标准」 |
| ⑤ | 被否决的方案及原因 | 结论：所有「改金额口径去凑银行」「把银行额落库」「导出 CSV 手算」均被否决；逐条理由见 `design.md`「考虑过的其他方案」 |

### 范围：改什么

- 新增纯 JVM `core/billing/BillingAmountBreakdown.kt`：**只读分解器 + 差额归因器**，
  输入当期粗筛实体、`BillingPeriod`、分期计划与页面内银行应还额，输出构成分解、
  恒等式校验与 Δ 成因候选。
- `BillingPeriodRecordsScreen` 顶部把单行合计升级为可展开「金额构成」诊断卡：
  分解行可点开看对应 id 列表；提供「填入银行本期应还额」输入，只读展示 Δ 与候选成因。
- 银行应还额**只存在页面内 `remember` 临时状态**，不落盘、不进 `LedgerPrefs` /
  Room / 备份 DTO / CSV，不参与余额与统计。
- 新增纯 JVM 单测 `BillingBreakdownTest` 与静态契约 `scripts/check_billing_breakdown.py`，
  挂 `build.yml` / `release.yml`；`check_archive_state.py` 白名单登记第 172 批当期。
- 版本 `v0.2.151`（实施轮），零改表（DB 17），从 `v0.2.150` 可直接覆盖安装。

### 范围：不改什么（硬边界）

- **不改 `sumOf` 金额口径**：`BillingHistoryViewModel.load` 的 `¥X` 计算与 24 期卡片零改动；
  不改全局统计与唯一统计口径 `type IN ('EXPENSE','INCOME') AND excludeFromStats = 0`、
  6 条收支聚合 SQL / `StatRules` / `SettlementNet` / `CostNet`。
- 不改 `BillingCycle` / `BillingCycleTimeline` / `BillingCycleConfig` 的周期生成、
  日切半开区间、规则时间线、过渡期覆盖；`period.contains` 与 `isShiftedToNext` 语义零改动。
- 不改公共 `RecordListRowCard` / `RecordListRow` / 分页组件 / `RecordListFooter`、
  明细 Tab Paging3、`account-records` 独立页、`detailIds` 精筛集合来源。
- 不改表结构（`AppDatabase.version = 17`、`Migrations.ALL` 仍空）、备份信封四项头部、
  `BackupPayload` / `BackupAccount` 格式语义、全量 CSV 与 FF3 导入、4 Tab 骨架、
  `LedgerEngine` 唯一余额算法；零新增 Gradle 依赖、零新增权限、零 `INTERNET`。
- 不改时间线自动封存口径；不把成因候选做成自动改账入口；不生成 `BalanceAdjustment`、
  不写虚拟支出、不改 `balanceCents` 缓存本身。
- **不做** `unify-record-list-pages` §9 已否决的「账单周期内联展开」（本方案在逐笔页顶部，
  不在历史账单列表内联展开，详见 `design.md` §7）。

## 验收标准（可测）

- **GIVEN** 任意一期账单，**WHEN** 展开「金额构成」，**THEN** 各分解行加总恒等于
  卡片 `¥X`，且各子项 id 集合互不重叠、并集 = 当期命中集（沿用 `detailIds` 精筛口径）。
- **GIVEN** 页面内填入银行本期应还额，**WHEN** 展示 Δ 与成因候选，
  **THEN** 账本零写入（Room / prefs / 备份 / CSV 全部不动），候选措辞为「可能」而非结论。
- **GIVEN** 有已结清分期计划，**WHEN** 分解，**THEN** 被剔除的全额 EXPENSE 以独立行
  显式标出，MUST NOT 凭空消失也 MUST NOT 计入 `¥X`。
- **GIVEN** 有退款 `SETTLEMENT` / 返红包 `INCOME` / 优惠 `discountCents` / 日切临界笔 /
  还款 `TRANSFER`，**WHEN** 看分解与归因，**THEN** 各自落在独立可核对行，转账行仅诊断展示
  不进金额，退款方向不被静默取正。
- **GIVEN** 旧加密备份 / 全量 CSV 往返与 24 期历史账单卡片，**WHEN** 装新包，
  **THEN** 零回归；从 `v0.2.150` 可直接覆盖安装。
- **GIVEN** 真机打开某期逐笔页，**WHEN** 不用计算器，**THEN** 能读出差额构成与候选成因；
  银行应还额输入在退出页面后不残留。

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— 新增只读分解与差额归因两条 Requirement（ADDED）
- `specs/build-and-ci/` —— 新增静态契约与白名单 Requirement（ADDED）

**触及的文档**：`docs/页面优化经验与避坑指南.md`（实施轮回填本批经验）、
`openspec/project.md`（实施轮发版留痕）、`scripts/check_archive_state.py`（白名单）。

**是否需要重新安装包**：否（零改表、同签名，直接覆盖安装）。
**是否会丢数据**：否。
**行为变化**：账单周期逐笔页多一层只读诊断；账本金额真相源零改动。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：

- [x] 不违反三条铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

**补充说明**：银行应还额是使用者手输的诊断输入，不上传、不落盘、不进任何账本真相源，
符合「数据是你的」；分解恒等式与纯 JVM 单测守「账要算得准」；只读页面零新增写路径，
不影响记账摩擦。本 change 同时补上「只读视图的可核对性」，是对第 129 批术语澄清与
活文档 §7.110「名词先映射到具体列」的兑现。
