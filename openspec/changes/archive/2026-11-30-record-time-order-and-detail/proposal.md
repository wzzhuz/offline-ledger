# 第 99 批：明细严格时间倒序、详情秒级时间、按类型渲染字段

## 为什么

1. 用户反馈首页明细「跨天倒序、同日正序」：`RecordDao` 全部按
   `ORDER BY localDate DESC, id DESC`，`id` 是自增录入顺序，不是时间。
   同类 App 均严格按时间倒序，核对账单时「刚发生的一笔在最上面」最省事。
2. `timestamp` 毫秒存了秒级信息（支付宝原文给到秒），但详情页只显示
   `HH:mm`，与支付凭证对不上；手动笔的秒没有业务含义，不能一刀切补秒。
3. 只读详情平铺「支出 / 转出账户」「收入 / 转入账户」两行，支出笔也留一行
   `-`，不适用字段噪声大。

## 范围

- 改 9 处 `ORDER BY`（首页/账户/分类/标签/对方筛选等全部按日分组列表）
- 新增 `core/RecordTimeText` 纯 JVM 工具 + 3 个单测
- 重构 `RecordDetailPage` 按类型整块渲染
- 新增 `scripts/check_record_order.py` 并注册 build.yml
- 主 spec 两条 Requirement + 4 个 Scenario；版本号 0.2.77 → 0.2.78

## 不改

表结构（version 仍 9）、备份 DTO、CSV 列格式、时间选择器、
`RecordEditorDialog` 编辑态、自动记账抽取逻辑、列表副标题（仍 HH:mm）、
虚拟账本、无障碍搁置结论。

## 分级

需求变更（详情信息架构）+ 修 bug（排序语义）混合 → 新建 change，
走完四件套 → 实现 → delta 合并主 spec → 归档 → 出包。零改表，
可直接覆盖 v0.2.77。
