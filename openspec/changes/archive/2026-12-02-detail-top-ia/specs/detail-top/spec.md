# 明细顶部 · 时间模式与控件层级（第 119 批）

## Requirement: 左右箭头按当前粒度步进

明细顶部左右箭头 SHALL 按当前粒度切换：按月一次换一月，按年一次换一年。
`RecordFilter.switchStep()` SHALL 为唯一步长出口（MONTH=1 / YEAR=12）。
全部时间态箭头仅作定位，SHALL 在语义上标明。

- 场景：按年、2026 年、点左箭头 → 标题 SHALL 为「2025 年」，
  列表区间 SHALL 为 `20250101 ~ 20251231`。
- 场景：按年点标题 ▾ → SHALL 打开年份网格，点任意年直接跳转并关闭，
  MUST NOT 受「空月不可点」限制。

## Requirement: 时间模式为单一三态

明细时间模式 SHALL 只有「按月 / 按年 / 全部」三态，由右上角 ⋮ 单选，
`RecordFilter.timeMode()` SHALL 为单选态唯一派生出口；自定义起止范围
不属于三态（返回 null，菜单三项不勾并给说明）。

切换 SHALL 走 `withTimeMode()` 纯函数：清掉自定义范围与下钻周期名、
保留全部其它筛选条件、递增 revision。**切「全部」MUST 保留 granularity**
（切回按年不被打回按月）。`timeSummary()` SHALL 明写「按月 / 按年」。

## Requirement: 顶部控件收进 ⋮

标题行 SHALL 只含 ‹ / 标题▾ / › / ⋮ 四个可点元素，MUST NOT 再常驻
「月 / 年」chip 或「按月 / 全部」chip。⋮ SHALL 复用项目同款
`IconButton(MoreVert) + DropdownMenu`，收进时间模式三态、虚拟账本菜单项、
清空筛选。虚拟账本 SHALL 以可平铺菜单项形态接入，MUST NOT 菜单套菜单。
筛选条件 chips 行 SHALL 保留逐枚独立 ✕，「清空」收进 ⋮。

## 边界

- 月概览仍要求 `activeCount() == 0`，按年 + 筛选时 MUST NOT 显示错口径数字。
- 显式范围 / 统计下钻态点箭头沿用 `relocateToMonth()` 既有换范围语义。
- 零改表（version 12）、零改备份 DTO（CURRENT 11）、零改统计页 SQL。
