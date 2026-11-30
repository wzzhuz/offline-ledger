# 设计

## 决策 1：`localDate` 第一键保留，补 `timestamp DESC` 第二键

用户质疑「timestamp 已含日期，为何先按 localDate」。核查 `LedgerClock`：
`localDate` 确实是由 `timestamp` 经固定 `Asia/Shanghai` 派生的**冗余列**
（源码注释原文）。逻辑上 `ORDER BY timestamp DESC, id DESC` 完全等价。

保留第一键的三个工程理由（非逻辑必需）：

1. `@Entity` 有 `Index(["localDate","id"])`，注释明写「避免对 timestamp 做
   SQL 函数运算导致索引失效」。三级排序能命中索引前缀做倒序扫描。
2. 列表按 `localDate` 渲染日期头；导入路径用另一套换算
   `RecurringSchedule.toEpochMilli(ld)`，历史数据若分叉，按 localDate 优先
   能保证组头与组内同口径，不会出现「11/26 的记录排进 11/27 组」。
3. 零成本保险。

**真正的缺陷是第二键用 `id DESC`**（录入顺序），不是第一键冗余。
`id` 降级为第三键，仅作同秒 tie-breaker（保证 LazyColumn key 稳定）。

按日分组统计（只列日期头、`GROUP BY localDate` 的查询）不改，
它们不需要时间粒度。

## 决策 2：秒级显示按 `importSource` 分流，不新增字段

`RecordEntity.timestamp` 毫秒 Long，`importSource` 已有。
`RecordTimeText.detail(timestamp, withSeconds)` 纯 JVM，UI 只传
`row.importSource.isNotBlank()`。手动笔 `HH:mm`，自动记账 / CSV / Firefly
`HH:mm:ss`。列表副标题（`DetailScreen`）仍 `HH:mm`——密集列表补秒会挤压
主标题，且核对凭证是在详情页做的事。

## 决策 3：只读详情按类型整块渲染，编辑态不动

按 `RecordType` 四个分支渲染账户/分类，不逐字段判空留 `—`。
通用字段（对方/描述/备注）改为「有值才显示」。
附加金额三行也按类型收紧（优惠仅 EXPENSE、手续费仅 TRANSFER）。

**关键边界**：隐藏规则 MUST NOT 带进 `RecordEditorDialog`。用户可能在编辑态
把 EXPENSE 改成 TRANSFER，若复制只读页的分支会丢账户选择器。
本批只改 `ui/detail/RecordDetailPage.kt`。

## 考虑过的其他方案

| 方案 | 否决理由 |
|---|---|
| 只改首页明细列表 | 账户/分类/标签明细顺序会和首页打架 |
| 去掉 localDate 只按 `timestamp DESC` | 丢索引前缀；分组口径可能错位（见决策 1） |
| 全站一律显示到秒 | 手动笔的秒是假精度 |
| 逐字段判空、保留标签显 `—` | 噪声仍在，用户明确要求「不涉及的隐藏」 |
| 隐藏规则带进编辑态 | 改类型后字段出不来 |
| 给 `RecordEntity` 加 `hasSecondPrecision` 列 | 改表 + 备份 DTO，无必要 |

## 顺带修正

`LedgerDate.yearMonth` 注释原写「按 Asia/Hong_Kong 计算」，代码用的是
`Asia/Shanghai`（同一 zoneId）。两者 UTC+8 一致故未暴露，修正注释避免误导。
