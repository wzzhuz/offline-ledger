# 明细顶部概览（第 120 批）

## Requirement: 概览区不显示冗余说明

月概览可见时 SHALL 不渲染币种说明行与时间说明行。
`showMonthOverview()` 仍 SHALL 要求 `activeCount() == 0`；
因 `currencyCode` 计入 `activeCount()`，概览可见时币种筛选必为空，
「当前币种」分支 MUST NOT 被当作有效信息依赖。

隐藏态 SHALL 保留一行 `RecordFilter.timeSummary()`，用于承载
「来自统计」「当前定位」「共 N 条命中」「起止区间」等标题之外的补充；
该行 MUST NOT 再带筛选按钮。

## Requirement: 标题收窄与筛选上挪

标题 `periodTitle ▾` SHALL 为自适应宽度并设上限（160dp），MUST NOT 再以
`weight(1f)` 撑满中间区域。‹ / 标题▾ / › 紧凑成组，右侧 SHALL 用
`Spacer(weight(1f))` 撑开后放筛选按钮与 ⋮。
筛选按钮 SHALL 全局恰好一处，且在概览显示 / 隐藏两态的标题行位置一致。

## Requirement: 三数成组且不吃空间

支出 / 收入 / 结余 SHALL 排成一行三等分的小块：
`labelSmall` 标签 + `titleSmall` / `SemiBold` 金额，MUST NOT 使用
`titleMedium` 及以上字号。三个金额 SHALL 统一走 `formatCents`，
隐藏金额时同步遮蔽。整块 SHOULD 只占一行高度。

## 边界

- `RecordFilter.timeSummary()` / `showMonthOverview()` 等纯 JVM 口径零改动。
- 零改表（version 12）、零改备份 DTO（CURRENT 11）、零改统计页 SQL。
