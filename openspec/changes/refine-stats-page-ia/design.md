# 统计页 IA 收口 · 设计（第 125 批）

## 1. 顶部：为什么是「一行 + ⋮」而不是「折叠」

明细页第 119 批已经给了答案：周期 chip 是**低频配置**（进页面选一次就不动），
时间左右切换才是**高频操作**。把低频的收进 ⋮、高频的留在标题行，
是唯一同时满足「收一收」和「不增加点击成本」的分法。

使用者提的是「把月度/年度/多年、币种等按钮收到右上角菜单里面」，
「大标题统计、时间选择器、菜单按钮放一行」。所以：

```
统计   ◀ 2026年11月 ▶            CNY   ⋮
```

- `Text(text = "统计"` 保留（静态断言锁定单一真相，且第 69 批撤回蓝底块后
  「白底标题」是书面契约），字号从 `headlineMedium` 降到 `titleLarge`，
  一行里不再顶高。
- `◀ / ▶` 从 `TextButton` 换成 `IconButton`（48dp 触摸区），
  时间文本 `widthIn(max = 150.dp)` + `TextOverflow.Ellipsis`，
  防「近 5 年 · 至 2026」在 360dp 挤掉右侧。
- **`PeriodSwitcher(state, vm)` / `CurrencySwitcher(state, vm)` 函数名与调用串一字不动**，
  只把函数体从「常驻一整行 `FilterChip`」换成 `DropdownMenuItem` 组。
  这是为了不撞 `check_stats_merge.py` 的硬断言，也避免另起两套真相。
- 菜单**点完不自动收起**：切周期后 ✓ 即时重组，使用者可以连着再切币种。
  若每次点完收起，反而多两次展开。
- 底部「ⓘ 统计口径与资产推算说明」收进菜单第三组。
  **弹窗本身与口径全文一字未删** —— 删的是常驻入口，不是能力。

### Q1：删掉「当前币种：X · 不跨币种汇总」后会不会不知道在看哪个币种

不会，留了三重：标题行极小 `CNY` 灰字（不点菜单就可见）、
菜单里当前币种 ✓、⋮ 里的口径全文。但 `reporting-ui` 的
「统计页提供币种切换且不跨币种聚合」原本写死「页面 SHALL 标注
『当前币种：X · 不跨币种汇总』」，必须 MODIFIED，否则文档与代码打架。

## 2. 总结卡：8 层字号怎么压成 3 级

原结构（从上到下）：`labelMedium` 周期·币种 → 32sp 大数字 →
`bodySmall` 总支出·N笔 → `AmountRow` 收入/结余 → 进度条 →
`bodyMedium` 日均 + `labelSmall` 怎么算 → `bodySmall` 已报销/净支出 →
`labelMedium` 预算标题 + `bodySmall` 预算项。

小标题和金额穿插，视线要来回跳。改法：

| 区 | 内容 | 唯一字号 |
|---|---|---|
| 主区 | 小标题「总支出」、笔数 | `bodySmall` 中性灰 |
| 主区 | 大数字 `-3100.00 元` | `AmountDisplay` 32sp |
| 两格 | 标签「收入」「结余」 | `bodySmall` 中性灰 |
| 两格 | `+5000.00` / `1900.00` | `AmountRow` 16sp |
| 进度 | 一羽式红条 | 不变 |
| 细线 | 1dp `Neutral @ 0.10` | — |
| 脚注 | 均值 / 怎么算 / 已报销·净支出 / 预算标题 / 预算项 | 全部 `bodySmall` 灰 |

删掉的只有首行 `period · CNY`（与顶部时间选择器、币种标签重复）。
**均值可解释弹窗、笔数、净支出、进度条、预算项一条没删**，只是统一了字号。

### Q4：负号加在哪

`formatCents` 是纯数字（遮蔽态返回 `****`），全局改它会误伤
分类占比、图例、账户余额等正数口径。所以新增纯 JVM helper：

```kotlin
private fun signedTotalText(cents: Long, sign: String): String =
    if (AmountMask.hidden) formatCents(cents) else sign + formatCents(cents)
```

只用在总结卡总支出 `-`、收入 `+`、趋势气泡支出 `-`。
结余是 `收入 − 支出` 的净额，`Cents.toYuanString()` 对负数自带 `-`，不加前缀，
否则会出现 `--1900.00`。净支出（正数聚合）不加符号。

## 3. 趋势卡：标题与 ⛶ 同行

`ChartZoomButton` 原本孤零零挂在卡片最底（在两行摘要之后），
既不好找也占一行。上移到标题行需要 `shownValues / labels / signed`，
而这三个值在原代码里定义在标题之后。**解法是把标题行与 chip 行整体下移到
`series` 计算之后、`LineChart` 之前** —— 前面全是纯 JVM 派生、不渲染，
UI 顺序仍是「标题 → chips → 图 → 气泡 → 摘要」，零逻辑改动、零重算。

标题从「每日收支趋势 / 年度收支趋势 / 近 5 年收支趋势」压成 **「趋势」**：
周期粒度已经在顶部选择器里，卡片再写一遍是纯重复；压成 2 字后
360dp 下 `趋势 + ⛶ 横屏放大` 有余量。**横屏全屏页的 title 参数保持完整**
（`每日支出趋势` / `年度收支趋势（2026）` / `近 5 年净结余趋势`），
那是脱离页面上下文后的独立标题，不能一起简化。

4 枚指标 chip 保持第二行，不挤进标题行 —— 4 枚 × ~56dp 加标题必截字。

### Q6：删了哪两行、留了哪一行

| 原文 | 处理 | 理由 |
|---|---|---|
| `仅当前币种，不跨币种混算；点击数据点看具体金额` | 删 | 币种已在标题行 / 菜单；点数值是图表本身的能力，不必写 |
| `笔数为含收入的总流水笔数；按当前币种，不跨币种混算` | 删 | 「按当前币种」重复；笔数口径归 ⋮ 口径说明 |
| `净结余＝收入 − 支出，可为负；0 线在中间，仅当前币种、不混算` | 压成「净结余＝收入 − 支出，可为负」 | 计算定义不可省，但「0 线 / 仅当前币种」是冗余 |
| `点某年的数据点可回到该年的年度视图` | 留 | 这是**操作指引**，不是口径说明 |

与上轮 FF3 导入页同一条原则：**删的是重复与口径，不是信息；
说明要放在用户主动点开的地方，不常驻页面上稀释重点。**

## 4. 下钻行可点：第 69 批 Q6A 的边界必须写清

`category-stats` 的「三级下钻路径」「下钻明细复用组合筛选」写着
「MUST NOT 跳明细 Tab、MUST NOT 向 DetailViewModel 注入筛选状态、
MUST NOT 在 sheet 内提供『去明细』按钮」，第 69 批 design 里还有
「Q6A 彻底解耦」四个字。后来人很容易把它误读成「下钻行不许点」。

本批在两条 spec 里显式澄清：**禁止的是「跳 Tab + 注入筛选状态」这套跨页耦合，
不是「打开单条记录编辑器」**。实现走项目里已经存在三次的同一条路径：

```
明细页 DetailScreen  → onEdit(id)      → LedgerApp.openEditor(id)
账户页 AccountDetail → onEditRecord(id)→ LedgerApp.openEditor(id)
虚拟账本 VirtualBook → onEditRecord(id)→ LedgerApp.openEditor(id)
统计页 StatsDrillSheet → onEditRecord(id) → LedgerApp.openEditor(id)   ← 本批
```

`StatsScreen` 加一个 `onEditRecord: (Long) -> Unit` 回调传给 sheet，
`DrillRecordRow` 加 `.clickable { onClick(r.id) }`，点击先 `onDismiss()`
（默认实现是 `vm.closeDrill()`）再 `onEditRecord(id)`。
`DrillRow.id` 就是 recordId，零新增查询、零改 SQL、零改 `LIMIT 100`。

**MUST NOT 加「明细」「查看该大类全部流水 ›」按钮**：
`check_stats_merge.py` 把 `Text("明细")` 列为禁用串，而且按钮会让
「只读 sheet」变成「又一个跨页入口」，正是 Q6A 要避免的。

## 5. 考虑过的其他方案

| 方案 | 为什么没选 |
|---|---|
| 把说明折进「展开看规则」 | 默认收起 = 等于没有，第 124 批已否决 |
| 下钻跳明细 Tab / 注入 `DetailViewModel` | 第 69 批 Q6A 已否决 |
| 下钻先开 `RecordDetailPage` 再点编辑 | 多一次点击；账户页现成路径是直接开编辑器 |
| 4 枚趋势 chip 也挤进标题行 | 360dp 必截字 |
| 删掉 ⓘ 口径弹窗本身 | 改收进菜单，不丢能力 |
| 给「净支出」也加负号 | 它是正数聚合口径，加了是错的 |
| 菜单点完自动收起 | 连着切周期 + 币种要多展开两次；✓ 即时重组反馈更好 |
| 改 `formatCents` 全局加符号 | 会误伤分类占比 / 图例 / 账户余额等正数口径 |

## 6. 明确未动（第 125 批）

`StatsViewModel` / `RecordDao` / `DrillRow` / `ChartData` / `StatsLegend` /
`DonutChart` / `LineChart` / `ChartFullscreenActivity` / `InsightData` /
`AppDatabase.version = 12` / `Migrations.ALL` / 备份 DTO / 幂等键 /
统计口径 / `CategorySelectDialog` / `AmountMask` / `LedgerType` /
红绿语义与 `applyReverseColors` / 4 Tab / 三条铁律。


## 7. 第 125 批交付结果

单次提交 `8be08d5b`（34 文件、新增 5 文件），push CI `47054570471` 全绿，
release `47055271046` 全绿，tag `v0.2.104`，附件 3,722,900 B，坚果云 success。
无编译失败、无回滚、无二次修复。

**实现期两处值得记的**：

1. **「标题行要用 shownValues，但它在标题之后才定义」**。
   没有把数据计算提前重排一大段，而是把「标题行 + chip 行」整体下移到
   `series` 之后、`LineChart` 之前 —— Composable 里前面的 `val` 全是纯 JVM
   派生、不渲染，UI 顺序完全不变。比搬动 90 行计算代码安全得多。
2. **`PeriodSwitcher` / `CurrencySwitcher` 不改名、不加参数**。
   `check_stats_merge.py` 用精确串 `PeriodSwitcher(state, vm)` 锁单一真相；
   菜单点完不自动收起，所以也不需要传 `onDismiss` 闭包，
   两参数原样保住断言。菜单内 ✓ 随重组即时更新，连切周期+币种反而更顺。

**版本号批量替换没再踩第 124 批的坑**：只对
`app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/*.py` 做替换，
`.md` 里的历史附件名（`offline-ledger-v0.2.103-release-...apk`）一律不动，
新写的业务文案也不带版本号断言字符串。
