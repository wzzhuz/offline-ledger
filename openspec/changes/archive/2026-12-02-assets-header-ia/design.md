# 设计决策（第 110 批）

## 1. 借层级，不借配色与口径

一羽那张图有效的是**信息密度排序**：一个大号主数字、两个辅助数字、
一行总结、低频操作全藏起来。把这三件事搬过来即可，视觉资产与计算口径
都不动：

| 一羽 | 本批 |
|---|---|
| 整块高饱和蓝底 | `LedgerColors.CardSurface` 中性圆角卡（守主 spec 1958） |
| 单一净资产大数 | 逐币种一组，每组左/右结构（守「不跨币种汇总」） |
| 右上角图表按钮 | 不新增入口；年度资产趋势本就在统计页年度视图 |

## 2. 左右结构的具体口径

```
CNY · 净资产                     总资产  ¥8,944.00
¥8,855.00 (headlineMedium)      总负债  -¥89.00
```

- 左侧 `Column(weight(1f))` + label + `formatCents(g.netCents)`
- 右侧 `Column(Alignment.End)` 两行，`assetsCents` 常规色、
  `liabilitiesCents` 语义红 + 负号（正绝对值口径不变，负号纯展示）
- 每组之间 `padding(vertical=4.dp)`；多币种时自然纵向排开，
  **MUST NOT** `sumOf { it.netCents }`

## 3. 总结行只用现成字段

`state.accounts` 数归档数、`state.unbilledByAccount.values.sum()`、
`state.installmentSummaryByAccount.values.sumOf { it.planCount }`。
零新增 DAO 聚合、零月度流入流出（4A 上一轮已定）。
账户数必显，已归档 / 未到期分期为零时不啰嗦。
全部金额走 `formatCents`，隐藏金额开关一次遮蔽三个数字与未到期金额。

## 4. 隐藏金额是全局状态，别维护第二份布尔

`AmountMask.hidden` 是 `mutableStateOf`，设置页切换时会写它。
资产页直接读它（Compose 自动订阅），⋮ 点击时同时写
`prefs.hideAmounts` 和 `AmountMask.hidden`，**不**用 `remember { mutableStateOf(...) }`
另存一份——否则从设置页切完再回资产页，菜单 label 会漂。

## 5. 两枚 FAB 不冲突

`LedgerApp` 底栏中央那枚是全局「记一笔」（`NavigationBar` 的 null slot）。
本批 FAB 挂在 `AssetsScreen` 自己的 `Box` 里 `Alignment.BottomEnd`，
在内容区右下；一个中央、一个右下，位置与语义都不重叠。
`AssetHeader` 的 `onAdd` 参数直接删掉，调用点改 FAB，
避免留一个没人调的回调。

## 6. 规格单一真相（3A）

图标规格此前只散在 `AccountCustomIcons.kt` 注释、编辑页小字与上一轮
聊天答复里，关于页没有。本批加进 `AppFacts.MECHANISMS` 一条，
关于页 `AppFacts.MECHANISMS.forEach` 自动带出；静态脚本逐字断言
「128×128 / 透明底 PNG / 中性深灰 / 不进加密备份」都在，
并守住 `GLYPH_R` 与 `require(transparent > 0)` 没被改——
3A 是**补文档**，不是改导入行为。

## 7. 规格修订

主 spec 第 1518 行 Requirement 写「身份区承载页面标题、账户数与
『含已归档』/『+ 新增』入口」、第 1680 行写排序入口「固定可见」。
本批把这两项收进 ⋮ / 改 FAB，属于层级重排而非撤销能力；
追加一条新 Requirement「资产页顶部信息层级（第 110 批）」并注明
「上述两条关于常驻位置的约束以本条为准」，不直接改写历史正文，
避免依赖旧字面串的静态脚本误挂。

## 8. 静态脚本 21 → 22

`check_assets_header_ia.py` 守：左右布局 / 逐币种不合并 / 中性卡 /
总结行位置 / formatCents 四处 / ⋮ 三项 / 右下 FAB / 全局记一笔零回归 /
AppFacts 图标规格 / 染灰与透明底校验未改 / 版本 0.2.89。
