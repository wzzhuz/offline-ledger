# 设计（第 120 批）

## 决策 1：删两行，但只删概览态

`MonthOverviewCard` 的 `showOverview` 分支原本有四行：
支出收入 / 币种说明 / timeSummary / 结余+筛选。

- 币种说明整行删除（死分支，见 proposal）。
- timeSummary 在概览态删除：标题 `displayPeriodLabel()` 已给出
  「2026-11」「2026 年」「全部记录」或自定义区间，不再重复。
- 隐藏态保留一行 timeSummary：这是自定义范围 / 统计下钻 / 全部时间
  唯一可见的「来自统计 · 当前定位 · 共 N 条命中」说明，删了会丢信息。
  筛选按钮上挪后这一行不再带按钮。

## 决策 2：标题收窄 + 筛选上挪

标题 Text 从 `Modifier.weight(1f)` 改成
`Modifier.widthIn(max = 160.dp).clickable(...)`，`textAlign=Center` 随之移除
（自适应宽度下无意义），`TextAlign` import 一并清掉。
‹ / 标题▾ / › 紧凑成一组，右侧 `Spacer(weight(1f))` 后放
`TextButton(onClick = onFilter)` 与 ⋮。

360dp 估算：48 + ≤160（实际标题约 90–110）+ 48 + 弹性 + 约 80 + 48，
在 328dp 可用宽度内成立。筛选按钮全局**恰好一处**（原来两态各一份），
标题行在两种态完全一致。

## 决策 3：三数成组但不撑大

新增 `OverviewAmount(label, cents, color, modifier)`：
`Column` 内 `labelSmall` 灰色标签 + `titleSmall` / `SemiBold` 金额，
`maxLines=1` + `TextOverflow.Ellipsis`，三块各 `weight(1f)`、
`Arrangement.spacedBy(8.dp)`，容器只加 `padding(top = 6.dp)`。

选 `titleSmall`（14sp）而非 `titleMedium`/`headline`：比原来散在两行的
默认 `bodyLarge` 更成组、有字重对比，但整块仍只占一行，符合
「突出一点、不需要特别大、避免顶部吃空间」。颜色沿用支出红 / 收入绿 /
结余按正负；三个金额都走 `formatCents`，隐藏金额同步遮蔽。

## 决策 4：契约

- 新增 `DetailOverviewCurrencyTest` 3 例，锁死「概览可见 ⇒ 无币种筛选」
  这一删除依据；若将来放开 `activeCount()==0`，测试先挂再重新评估。
- 静态脚本 30 → 31（`check_detail_overview_compact.py`），两 workflow 注册。
  脚本用精确切片断言「概览态无 timeSummary / 隐藏态仍有」、
  「筛选按钮全局恰好一处且在标题行」、「三数等分且走 formatCents」。
- 版本 0.2.98 → 0.2.99。零改表、零改备份 DTO、零改 SQL。
