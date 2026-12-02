# 明细筛选 · 时间模式与候选（第 118 批）

## Requirement: 时间模式为独立显式维度

明细列表的时间模式 SHALL 为「按月 / 全部 / 范围」三态之一，由用户显式
选择，MUST NOT 由其它筛选条件的数量隐式裁决。切换模式 SHALL 保留全部
已设的账户 / 分类 / 标签 / 金额 / 币种等条件。

- 场景：已设账户筛选且未选时间范围，用户选「当前月」
  → 列表 SHALL 按当前月区间过滤，账户条件仍生效。
- 场景：已设账户筛选，用户选「全部」
  → `effectiveFromDate()` / `effectiveToDate()` SHALL 均为 null。
- 场景：切「按月 / 全部」时存在自定义范围
  → 范围 SHALL 被清除，`periodDisplayName` 清空，granularity 回到 MONTH。
- 场景：清除某个非时间筛选条件
  → 时间模式 SHALL 保持不变。

## Requirement: 顶部标题与列表时间口径一致

`displayPeriodLabel()` SHALL 按模式给出如实文案：全部 → 「全部记录」、
范围 → 起止区间（整年闭区间仍出「YYYY 年」）、按月 → 「YYYY-MM」。
全部时间态左右箭头 SHALL 标明仅作定位。顶部 SHALL 提供「按月 / 全部」
切换入口，且在月概览显示与隐藏两态都可见。

## Requirement: 筛选候选持续刷新且归档账户可查历史

账户 / 分类 / 交易对方候选 SHALL 由 Room Flow 持续观察，恢复加密备份、
新建账户或导入流水后无需重启即可在筛选面板选到。筛选的账户选择器
SHALL 包含归档账户并带「（已归档）」角标；该角标 MUST NOT 影响记一笔、
模板、文本草稿等其它账户选择器调用方。

## 边界

- `showMonthOverview()` 仍要求 `activeCount() == 0`：按月 + 其它筛选时
  MUST NOT 显示不带筛选的整月支出 / 收入 / 结余。
- 零改表（version 12）、零改备份 DTO（CURRENT 11）、零改统计页 SQL。
