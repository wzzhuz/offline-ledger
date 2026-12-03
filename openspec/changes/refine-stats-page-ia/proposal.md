# 统计页 IA 收口（第 125 批）

## 为什么改

使用者真机反馈 7 点，本质是同一件事：**统计页把「说明」和「控件」都摊在页面上，
重点被稀释**。顶部 4 行（标题 / 周期 chips / 币种 chips / 币种说明）、
总结卡 8 层字号穿插、趋势卡 3 处口径说明，全是「字内容太多，重点不突出」。
上轮在 FF3 导入页已经定过同一条约束：「大段文字会减少阅读意愿」。

明细页第 119 / 120 批已经走过一遍：把月/年 chip、按月/全部 chip、
虚拟账本入口收进右上角 ⋮，删掉「时间行与标题重复」「币种行是死分支」两行，
顶部压成一行。统计页照抄这个形态，理由现成、零新增范式。

另外第 7 点是能力缺口：分类占比卡点开的下钻 sheet 里，每行
`DrillRecordRow` 只是 `Row`、没有 `clickable`，看完流水想改一笔还得回明细页翻。
账户页 / 虚拟账本页早已用 `openEditor(recordId)` 做到「点行即编辑」，统计页没有理由例外。

## 改什么

1. **顶部收成 1 行**：`统计` + `◀ 周期 ▶` + `CNY` 灰字 + ⋮。
   ⋮ 内三组：周期（月度 / 年度 / 多年，✓ 当前）、币种（✓ 当前）、
   「统计口径与资产推算说明」。底部 ⓘ 常驻行删除，弹窗内容一字不动。
2. **删冗余说明**：`当前币种：X · 不跨币种汇总` 整行删；
   趋势卡「仅当前币种，不跨币种混算…」「笔数为含收入…」两行删；
   净结余态只留一句「净结余＝收入 − 支出，可为负」。
3. **总结卡重排**：删首行 `period · CNY`；改成
   「小标题 → 大数字 → 收入/结余两格等宽 → 进度条 → 细线 → 脚注区」。
   全卡只剩 3 级字号（32 / 16 / bodySmall），均值、预算、进度条全部保留。
4. **支出带负号**：总支出 `-`、收入 `+`、趋势气泡支出 `-`；
   结余为净额不加前缀；遮蔽态不泄密。
5. **趋势卡**：标题简化「趋势」，`⛶ 横屏放大` 从卡底上移到标题行右侧；
   4 枚 chip 保持第二行。横屏页标题仍带完整粒度。
6. **下钻行可点**：点行 → `closeDrill()` → `openEditor(r.id)`，
   与明细页 / 账户页 / 虚拟账本页同一条编辑路径。
7. `reporting-ui` 4 条 MODIFIED + `category-stats` 2 条 MODIFIED，
   主 spec 同步追加「第 125 批修订」段落；`check_stats_merge.py` 加防回归断言。

## 明确不改

- ❌ 统计口径 `type IN ('EXPENSE','INCOME') AND excludeFromStats = 0`
- ❌ `drillDownRows*` SQL / `LIMIT 100` / `DrillRow` 投影 / `openSliceRows`
- ❌ `ChartData.netSlices`、合计一致性警告、环图径向折点、三级下钻范围
- ❌ 跳明细 Tab、向 `DetailViewModel` 注入筛选状态、sheet 内「去明细」按钮
- ❌ 4 Tab、表结构、`AppDatabase.version = 12`、`Migrations.ALL`、备份 DTO
- ❌ `CategorySelectDialog`、`AmountMask` 语义、红绿语义与反转开关
- ❌ 零新增 Gradle 依赖 / 权限 / `INTERNET`；零改表，可直接覆盖 v0.2.103

## 分级判定

**新建 1 个 change `refine-stats-page-ia`**：现有 12 个活跃 change 无统计页主题，
归档的 `polish-stats-like-yiyu` 是第 69/70 批旧 delta，不该往里塞新批次；
7 点全部落在 `StatsScreen.kt` 同一屏，拆两个 change 会两层 delta 打架。
版本号 `0.2.104`。
