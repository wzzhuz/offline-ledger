# 第 116 批：账单日日切时刻

## 使用者真机反馈（v0.2.94）

> 银行账单周期有这样一种情况，账单日最后一天如果是时间比较晚的交易，
> 比如 22 点、23 点之后（具体时间银行未说明），会算到下一个周期，
> 这种应该怎么处理，按当前方案和银行账单存在差异。

## 根因：当前只按 `localDate` 整天切

`RecordDao.recordsForBillingCycle` 是 `WHERE localDate BETWEEN :from AND :to`，
`BillingPeriod` 只有 `fromLocalDate / toLocalDate`（Int），没有时刻概念。
`billingDayIncluded` 布尔只能表达「账单日整天算本期」或「整天算下期」。
于是 12/01 23:30 那笔被算进 12 月账单，银行放进 1 月账单：
**本期多一笔、下期少一笔，24 期加总不变**。

银行未公布具体日切小时，所以本批 **MUST NOT 替使用者猜 22 或 23 点**。

## 拍板 1A / 2A / 3A

1. **1A 默认关闭 + 每账户可配 0~23 小时**，不猜银行时间；用一笔账单日晚间
   交易实测落在哪期再回填。`billingDayIncluded=false`（整天下期）时日切无意义，
   UI 不显示、计算忽略。
2. **2A 改表**：`accounts` 加 `billingCutoffHour: Int?`，`version 10 → 11`；
   `BackupAccount` 加同名字段，`CURRENT 9 → 10`（默认值 null，
   `MIN_SUPPORTED` 仍 1，旧备份缺键按不启用兼容）。沿用 1B「测试期接受卸载重装」，
   `Migrations.ALL` 仍空。
3. **3A 边界可见性**：历史账单页当前周期卡显示「已计入下期 N 笔」，
   可点开看时间 / 对方 / 金额，调参时能直接核对。

## 实现口径

- `BillingCycleConfig.cutoffHour: Int?`，`isValid()` 校验 null 或 0..23。
- `BillingPeriod` 加 `queryFromLocalDate` / `fromEpochMilli` / `toEpochMilli` /
  `cutoffHour`；`contains(localDate, timestamp)` 与 `isShiftedToNext(...)` 纯 JVM。
- 启用日切后用**半开时间区间** `[上期账单日 h:00, 本期账单日 h:00)`：
  D=1、h=23、12 月账单，12/01 22:10 归 12 月、12/01 23:30 归 1 月。
  显示区间仍是 `11/02–12/01`，与银行副标题同形。
- DAO 粗筛起点改 `queryFromLocalDate`（往前多取账单日当天），
  **仍走 `Index(localDate,id)`，不新增索引、不改 SQL 结构**；
  Kotlin 侧按 `timestamp` 精筛。`epochMillis` 固定 `LedgerClock.zoneId`
  （Asia/Shanghai），纯 JVM、不引 Android。
- **分期摊入不跟随日切**：`installmentCentsInRange` 仍按日期区间，
  分期每期没有真实交易时刻，`|本期账单| = |余额 + 未到期|` 恒等式不变。
- 未启用日切时 `contains()` 与旧版逐字等价（只比 `localDate`），零回归。

## 不改什么

余额引擎、全局统计 / 预算 / 趋势 SQL（仍按自然月）、CSV、自动记账、
虚拟账本、`ReconcileDialog`、4 Tab、账单周期 5 列原有语义、
`onConfirm` 11 参数签名、`displayName()`、共用账户表单组件。
零新增依赖 / 权限 / `INTERNET`。

## 兼容

`version = 11` 且不注册 Migration → **v0.2.94 覆盖安装会开库失败**，
MUST 先导出加密备份 → 卸载 → 装新版 → 恢复备份（配置随备份走，无需重填）。
