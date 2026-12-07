# 任务：第 161 批

## 1. 状态与 UI

- [x] 1.1 `StatsViewModel` 增 `ShareDimension` 枚举与 `StatsUiState.shareDimension`（默认 EXPENSE）
- [x] 1.2 `setShareDimension()` 只改维度并关掉已打开的下钻 sheet，`sliceLevel` / 周期 / 币种 / `trendMetric` 不重置
- [x] 1.3 `CategoryShareCard` 右上角「分类管理 ›」换成单枚「支出 ⇌」/「收入 ⇌」chip
- [x] 1.4 删 `CategoryShareCard` / `StatsScreen` 的 `onOpenCategories` 参数与 `LedgerApp` 传参
- [x] 1.5 Navigation 路由 `categories` 与设置页「分类管理」一级卡保留，不新增第二个入口
- [x] 1.6 不写 prefs、不持久化维度，冷启动回默认支出

## 2. 收入侧聚合

- [x] 2.1 `RecordDao` 增 4 条收入分类只读 SQL（月 / 区间 × 大类 / 小类），条件与支出侧同构
- [x] 2.2 既有 6 条收支聚合 SQL、`StatRules.SQL_STAT_RELEVANT`、`ChartData.netSlices` 零改动
- [x] 2.3 `StatsViewModel` 产出 `incomeRootSlices` / `incomeChildSlices`，复用 `costRoot` / `costChild` 各减一次
- [x] 2.4 收入中心走既有 `CostNet.incomeDisplay(...)`，MUST NOT 把 SETTLEMENT 抵扣减到收入侧
- [x] 2.5 两套切片各跑一次 `ChartData.checkTotals`，无「合计不一致」警告

## 3. 图表与下钻

- [x] 3.1 `DonutChart` 增 `amountColor` 参数（默认 `ExpenseRed`），收入侧传 `IncomeGreen`
- [x] 3.2 `centerLabel` / `totalCents` 由调用方按维度传「净支出」/「净收入」与对应合计
- [x] 3.3 图例分母用对应维度合计，环外指示线 / 扇区取色 / `colorHex` / `applyReverseColors` 零改动
- [x] 3.4 `drillDownRowsForCurrency` / `drillDownRowsForRootCurrency` 加 `typeFilter`，SQL 改 `r.type = :typeFilter`
- [x] 3.5 `openSliceRows` / `openCategory` 调用点全部同步传 `shareDimension.type`，`LIMIT 100` 与页内 sheet 零改动
- [x] 3.6 收款方 / 账户折叠卡、趋势卡、小结卡、预算、周期 / 币种切换保持支出侧既有 state，不串数据

## 4. 静态契约整体翻转

- [x] 4.1 `check_stats_merge.py` 正面锚点换成 `ShareDimension` / 单枚 chip / 两套切片；反面锚点换成残留「分类管理 ›」、`onOpenCategories`、硬编码 `centerLabel = "净支出"`、下钻旧 `IN`、两枚 Tab / 蓝底 Tab
- [x] 4.2 新增 `check_share_dimension.py`，挂 `.github/workflows/build.yml` 与 `release.yml`
- [x] 4.3 正面锁 4 条收入 DAO / 默认支出 / `incomeDisplay` 中心 / 绿色金额 / 收入下钻单类型
- [x] 4.4 反面拦「收入切片复用支出查询」「收入侧减 SETTLEMENT」「`typeFilter` 缺失」「改既有 6 条 SQL」
- [x] 4.5 `check_archive_state.py` 白名单登记本 change 为第 161 批当期
- [x] 4.6 全量 `scripts/check_*.py` 零失败

## 5. 主 spec 与回归

> 5.1 / 5.2 / 5.3 属 **归档轮**（`my-app-workflow` 阶段 5「把 delta 合并回 specs」），
> 与 design §4、reporting-ui delta REMOVED 段口径一致；实施轮不动主 spec，
> 避免「changes/ 描述将发生、specs/ 描述现在」被提前改写。

- [x] 5.1（归档轮）`category-stats` 两条含「MUST NOT 右上支出 ⇌」的
       Requirement 按 delta MODIFIED 改写，并追加「第 161 批修订」留痕
- [x] 5.2（归档轮）`reporting-ui` 主 spec「分类占比卡提供分类管理短跳转」
       按 delta REMOVED 删除整条 Requirement 与两个 Scenario
- [x] 5.3（归档轮）`check_stats_merge.py` 第 10 节主 spec 标题清单同步移除该条
- [x] 5.4 纯 JVM 单测覆盖：收入切片抵扣 / 钳制 / 两套合计 / 维度枚举切换
- [x] 5.5 零改表：`AppDatabase.version = 15`、`Migrations.ALL` 零改动；
       备份 DTO / 全量 CSV 格式零改动（本批不碰）

## 6. 发版

- [x] 6.1 `defaultVersionName` / `version_contract.py` → `0.2.138`
- [x] 6.2 push CI `47741775317` success（静态检查 / 单测 / Debug / Release lintVital 全绿）
- [x] 6.3 release `47750920616` success，tag `v0.2.138` 已建、坚果云 step success（指标制品 `nsfalse`，未跳过）
- [x] 6.4 Release body 已写「从 DB 14 的 `v0.2.134` 跳装会开库失败，需先装 `v0.2.135`+ 或卸载重装再导入」
- [x] 6.5 按 `a9a17e6` 用 Trees API 逐文件比对 1004 个 blob 全一致；回填轮再按新 sha 复核

## 7. 真机验收（留白）

- [ ] 7.1 默认显示支出切片与「净支出」，点一次切到收入显示「净收入」与绿色金额，再点切回
- [ ] 7.2 chip 与左上角「大类 / 小类」标题不挤、点区够大
- [ ] 7.3 换月份 / 年 / 多年 / 币种 / 大类小类后维度保持，冷启动回默认支出
- [ ] 7.4 收入侧点扇区下钻只列该分类收入流水；支出侧只列支出
- [ ] 7.5 设置页仍可进分类管理；统计页右上角不再出现「分类管理 ›」
- [ ] 7.6 深色模式 / 红绿反转下收入绿色金额对比度可读
- [ ] 7.7 `v0.2.137` 上覆盖安装数据不丢、冷启动正常

## 8. 不做（如实登记）

- 收入侧「收款方 / 账户」排行切换 → 超出本批，两张卡仍是支出侧只读
- 维度写 prefs 持久化 → 使用者选「冷启动回默认支出」
- 把分类管理挪进 ⋮ 菜单 → 使用者选「统计页直接删」
- 蓝底 `StatsHeader` /「分析 / 概览」双 Tab → 第 69/70 批已否决，不借本批回潮
- 改 `SettlementNet` / `CostNet` / 6 条收支聚合 SQL / 表结构 / 备份格式 → 全部零改动
- 5 个活跃 change（含 157 / 158 两批未归档）→ 本批不动


## 9. 归档（2026-12-07，第 162 批）

- [x] 9.1 使用者「157 / 158 / 161 可以归档」，按第 140/150/151 批口径做**组级确认**
      （非逐条点验）；本文件随 change 移入 `archive/2026-12-07-*`
- [x] 9.2 7 项真机清单（§7）保持 `[ ]`：`v0.2.138` 装到手机后的 chip 手感、
      深色反转对比度、收入下钻等仍待使用者持续观察，CI 全绿不替代真机
- [x] 9.3 delta 逐条合入 6 个主 spec；REMOVED 标题从 reporting-ui 删除；
      `check_stats_merge.py` 第 10 节标题清单与锚点同步翻转
