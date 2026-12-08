# 分类流水改独立导航页：修「详情返回直接回统计页」

**Change ID**：`stats-category-drill-as-page`
**批次**：第 167 批
**版本**：计划 `v0.2.143`，零改表（DB 16）
**前置**：第 166 批已于本轮归档（`v0.2.142`）；第 69 / 125 / 161 / 165 / 166 批均已归档

## Why

使用者真机反馈（`v0.2.142`）：统计页分类 TOP 点某分类 → 流水列表 →
点具体交易进「交易详情」→ **按返回直接回统计页，不回分类流水列表**。
同类 App 一羽从统计分类 TOP 跳流水列表也是独立页。

核查确认根因是**两层叠加，不是框架 bug**：

1. `StatsDrillSheet` 是 `ModalBottomSheet`，**不在 NavHost 返回栈里**。
   第 69 批把它定成「页内底部 sheet 唯一落点」，主 spec 明写
   「MUST NOT 跳明细 Tab」，所以从设计之初就没有「返回回列表」这一层。
2. 点行时主动把状态清了 —— `DrillRecordRow` 的 onClick 是
   `onDismiss(); onOpenRecord(id)`，而 `onDismiss()` → `vm.closeDrill()`
   把 `drillCategoryId` / `drillRows` / `drillChildren` 全清空
   （第 125 批「点击 SHALL 先 `closeDrill()` 再开」）。
   所以即便详情页关了，列表数据也没了，只剩统计页。

顶层 `RecordDetailHost`（第 166 批）关闭时只置 `detailRecordId = null`、
不碰 NavHost，而 NavHost 一直停在 `stats` → 直接回统计页。
**它没做错**：恰恰是这套新架构让「改成独立页」变顺——只要把列表换成
NavHost 路由页，关详情后 NavHost 仍停在列表页，返回栈天然变成
`统计 → 分类流水 → 详情`。

**顺带查出一个主 spec 内部口径打架**：`category-stats` 第 1215 条正文
还留着「每行 SHALL 可点 → 关 sheet → `openEditor(recordId)`（第 125 批）」，
而第 166 批已把另外两条改成「先详情再编辑」。这条本批一并订正。

## 五项对齐结论

① **要解决什么**：分类流水列表成为有返回栈的独立页；从详情返回先回列表，
再返回才回统计页；点行不再清掉列表数据。

② **改什么 / 不改什么**
- **改**：新建 `ui/stats/StatsDrillScreen.kt`（Scaffold + 返回箭头 +
  `{分类名} · 流水` + 同一份 `DrillRecordRow`），删 `DrillDownDialog.kt` 的
  `ModalBottomSheet` 壳；`StatsViewModel` 提升到 `LedgerApp` 的 Activity 作用域；
  `StatsScreen` 增加 `vm` / `onOpenDrill` 参数、删内部 viewModel 与 sheet 挂载；
  新增 NavHost 路由 `stats-category-drill`；点行 MUST NOT `closeDrill()`；
  主 spec 与静态契约按 §5 清单整体翻转；版本 `0.2.143`。
- **不改**：`StatsViewModel` 七条状态与 `openSliceRows` /
  `drillDownRowsForCurrency` / `drillDownRowsForRootCurrency` 两条
  `LIMIT 100` SQL、`DrillRow` 投影、第 161 批收支维度与按维度只查对应 `type`、
  第 166 批 `RecordDetailHost` 与四处入口、`RecordDetailPage.kt`、
  `SettlementNet` / `CostNet` / 6 条聚合 SQL、`StatRules`、4 Tab 骨架、
  `MAIN_ROUTES` 其余四项、表结构（DB 16）、备份 DTO / 全量 CSV、
  3 个既有活跃 change、零新增依赖 / 权限 / drawable / INTERNET。
- **不翻的三条老禁令**：MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel`
  注入筛选、MUST NOT 加「去明细」按钮 —— 跳的是统计子页，不是明细 Tab。

③ **关键约束**：`StatsViewModel` MUST 提升到 Activity 作用域并由两个路由共享
同一实例（MUST NOT 把 7 个状态塞进路由串、MUST NOT 新页自建 VM 重查一次）；
新路由 MUST NOT 进 `MAIN_ROUTES`（底部 4 Tab 与中央记账按钮随之隐藏）；
点行 MUST NOT `closeDrill()`、`drillRows` SHALL 原样保留；
独立页 `BackHandler` SHALL 消费一次返回并同时 `closeDrill()` + `popBackStack()`；
详情页 `BackHandler` 因注册更晚 MUST 优先消费返回（第 166 批结构天然保证）；
`DrillRecordRow` 行样式 SHALL 逐项零改动；零改表可直接覆盖安装。

④ **验收（可测）**：点扇区进独立页、无底部 Tab 与中央记账按钮；
点行进「交易详情」；返回 → 回分类流水列表且行数 / 滚动位置 / 100 条数据仍在；
再返回 → 回统计页且周期 / 币种 / 收支维度 / 大类小类不变；
收入维度下钻只列 INCOME；旧备份 / CSV 往返、覆盖安装冷启动零回归；
本地全量 `check_*.py` 零失败、push CI 与 release 全绿、坚果云上传未跳过。

⑤ **被否决方案**
- **B 路由带全参数、新页自建 VM 重查一次**：要把周期 / 币种 / 维度 /
  大类小类 7 个状态塞进路由串，且 SQL 重跑一遍，状态与真相源分裂
- **C 保留 sheet、只记住状态、关详情后重开**：假独立页；半屏与遮罩问题
  还在（第 165 批刚修），返回栈仍没有「列表」这一层
- 自造 `BackHandler` 把 sheet 撑成页：与 scrim / `LazyColumn` 嵌套滚动抢事件
- 直接跳明细 Tab 并注入筛选：翻第 69 批 Q6A 彻底解耦口径

## 代价：刚归档的第 165 批要被收窄（如实登记）

第 165 批（`v0.2.141`）才把「全仓所有 `ModalBottomSheet` MUST 跳过半屏」
写成通用 Requirement + 遍历式脚本，统计页是 2 个调用点之一。
删掉它之后全仓只剩 `AccountSelectSheet` 1 个 —— **通用契约本身不废**
（仍锁账户选择器），但 `check_modal_sheet_dismiss.py` 的「≥2 个调用点」断言、
提示文案，以及 `reporting-ui` 第 165 批归档章节里两个统计页 Scenario
都要改写为历史留痕。这是刚归档就收窄口径，不包装成「顺带优化」。

**受影响契约共 12 处**（`design.md §5` 逐个列清）：
`category-stats` 3 条 Requirement（1 REMOVED + 1 ADDED + 2 MODIFIED）、
`reporting-ui` 1 条 MODIFIED、`build-and-ci` 1 条 ADDED、
7 个静态脚本锚点（含 `check_archive_state.py` 2i 的归档轮处理）、
新增 1 个守护脚本挂双 workflow。

## 限制与风险

- `StatsViewModel` 提升后，统计页与独立页共享实例；`viewModel()` 按类型区分，
  与 `DetailViewModel` 不冲突，但 MUST 在 CI 真编译里验证
- 真机上「关详情回列表」「再返回回统计页」「列表滚动位置是否保留」，
  沙盒验不了，必须装到手机看
- 从 `v0.2.134`（DB 14）跳装 `v0.2.143` 仍会开库失败，
  Release body 沿用既有提醒；本批零改表（DB 16）

---

## 归档合并（2026-12-08）

> 使用者 `v0.2.145` 真机「验证了，没发现问题」+「可以归档」后执行。
> 本目录自 `openspec/changes/stats-category-drill-as-page/` 移入，
> 成为 2026-12-07 第 **7** 个归档 change；`v0.2.143` / `v0.2.144` / `v0.2.145`
> 三次发版留痕、边界归一化与类型链整翻勘误（design §11 / §11.6）全部保留。

- **7 条 ADDED** 合入 `category-stats`(2) / `reporting-ui`(3) / `build-and-ci`(2)
  的 `## 第 167 批归档合并` 新章节
- **3 条 MODIFIED 原位整块替换**：`category-stats`「三级下钻路径」
  「下钻明细复用组合筛选且不全量加载」、`reporting-ui`
  「全仓模态底部弹层 MUST 跳过半屏态」（第 167 批收窄适用范围）
- **1 条 REMOVED 不进主 spec**：`category-stats`
  「分类流水页内底部 sheet 按明细行渲染」整块删除
- **第 165 批契约收窄**：`reporting-ui` 第 165 批章节追加收窄附注，
  两个描述 `v0.2.141` 当时行为的 Scenario 列为历史留痕；
  `check_modal_sheet_dismiss.py` 的 `>= 2` 已在 `v0.2.143` 放宽为 `>= 1`，
  遍历式断言结构保留，当前唯一模态调用点为 `AccountSelectSheet.kt`
- `check_archive_state.py`：白名单移除本 change、`ARCHIVED_20261207` 增至 7 项、
  2i 断言由「页内 sheet 补充锚点」翻成「REMOVED 标题不残留 + 收窄附注」、
  2k 由「四件套存在」翻成「主 spec MUST 已合入第 167 批」10 条锚点
- 真机清单按**组级确认**回填（同 140/150/151/157-158-161/163-164/165/166 批口径，
  非逐条点验）；第 166 批另 8 项、第 167 批原 8 项仍留白，未包装成逐条点验
- 归档后活跃 change 仅 3 个：`stats-period-picker` / `refund-settlement-detail` /
  `unify-settlement-net-display`
- 本轮**不出包、不升版本、不改业务代码**，坚果云最新仍是 `v0.2.145`
