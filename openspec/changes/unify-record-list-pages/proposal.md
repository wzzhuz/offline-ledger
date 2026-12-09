# 流水列表公共化：账户对账、按年翻页、账单周期明细

**Change ID**：`unify-record-list-pages`
**批次**：第 168 批
**版本**：计划 `v0.2.146`，零改表（DB 16）
**前置**：第 167 批已归档（`4b642ae`，`v0.2.145`）；活跃 change 3 个本批不动
**后续**：第 169 批 `add-account-initial-balance-date`（改表 16→17）单独出包

## Why

使用者一段时间真机后提了 5 条，核查确认**不是 5 个 bug，是同一个架构缺口露出的 5 个面**：「流水列表」能力散在 4 处、两套 DAO 投影、两套渲染、只有明细 Tab 有分页。

1. **账户流水没日期**：`RecordRowCard` 只显示 `HH:mm + 账户`（:47–50 / :136–141）。明细页有 `DayHeader` 按 `localDate` 分组（:208–229），行里只需时间；账户详情内嵌 10 条复用它却**没有分组头** → 日期整个丢了。统计独立页的 `DrillRecordRow` 反而带 `MonthRange.dateLabel`（:238）。
2. **分类 TOP 按年看不到全部**：`drillDownRowsForCurrency(... limit: Int ...)` 只有 `LIMIT` **无 OFFSET**（`RecordDao.kt:670–676`）；同文件 `pagedFiltered` 早就是 `LIMIT :limit OFFSET :offset`（:305），照抄即可。
3. 账户期初余额无起算日 → **拆到第 169 批**（改表，单独出包）。
4. **查看全部跳明细 Tab**：`onViewAllRecords` → `detailVm.filterByAccount` → `navigate("detail")`（`LedgerApp.kt:250–253`），与第 167 批刚做的独立页方向相反。
5. **账单周期看不到逐笔**：`BillingHistoryScreen` 只有每期汇总卡；`recordsForBillingCycle` **查了明细但只 `sumOf`**（:126–153），且周期区间带 `billingCutoffHour` / 时间线覆盖，不是整月。

**架构缺口坐实**：`RecordRow`（22 字段）与 `DrillRow`（18 字段）高度重叠却各自独立；`RecordRowCard` 与 `DrillRecordRow` 重复约 120 行渲染。第 106 批刚把 `RecordRowCard` 抽成「单一渲染出口」，第 167 批又在统计独立页自绘了一套——这正是第 167 批「避免架构腐化」问过之后最该收口的一处扩散。

## 五项对齐结论

① **要解决什么**：账户流水显示日期便于对账、按年下钻可翻到 100 条以后、账户全量流水与明细 Tab 解耦、账单周期某期可看逐笔、并把这些列表收口到单一公共组件。

② **改什么 / 不改什么**：改 `ui/components/RecordListPage`（新）、`StatsDrillScreen`、`AccountDetailScreen`、`BillingHistoryScreen`、`LedgerApp` 路由、`RecordDao` 两条下钻 SQL 加 `OFFSET` 与一条 `COUNT(*)`、静态契约、版本 `v0.2.146`。**不改**统计口径与 6 条收支聚合 SQL / `StatRules` / `SettlementNet` / `CostNet`、第 167 批返回栈与 `refreshTick` 刷新机制、明细 Tab 的 Paging3 与复杂筛选 / DayHeader / 撤销 / 批量编辑、表结构（DB 16）、备份与 CSV 格式语义、4 Tab 骨架、零新增依赖权限。

③ **关键约束**：金额恒正 Long 分；分页 MUST 只影响列表，环图切片与中心合计 MUST 仍全量聚合，MUST NOT 用分页结果算统计；账单周期区间 MUST 沿用 `BillingCycleTimeline` 现有口径（含 `billingCutoffHour` 的 timestamp 半开区间精筛），MUST NOT 按自然月重算；独立页 MUST NOT 进入 `MAIN_ROUTES`；明细 Tab 本批 MUST 零改动（二期迁移登记）。

④ **验收**：账户内嵌 10 条与全量页每行显示日期；按年下钻能翻到 101 条以后且页脚显示「第 x/y 页 · 共 N 条」；账户「查看全部」关闭后回账户页而非明细 Tab；账单周期点整期卡能看到该期逐笔、合计与卡上金额一致；统计环图与两套合计零回归；旧备份 / CSV 往返零回归；从 `v0.2.145` 可直接覆盖安装。

⑤ **被否决方案**：给每条独立页各补一份日期渲染（继续扩散两套渲染）；把 `DrillRow` 硬塞进 `RecordRowCard`（两套投影不统一）；`LIMIT 100` 直接改成 `LIMIT 9999`（全量加载，撞既有「MUST NOT 全量加载」禁令）；连明细 Tab 一起重写（Paging3 + 复杂筛选最重的一块，为统一而炸现有页面）；账单周期卡片内联展开（半屏拉扯、周期多时列表更长）。
