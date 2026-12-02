# 第 117 批：账单规则时间线（银行中途调整账单日 / 还款日）

## 使用者场景（v0.2.95）

> 还有一种场景，账单日和还款日做过调整，从某个日期开始账单日和还款日变了，这种怎么处理？

## 先认账：当前不只是「缺字段」，是历史口径就错了

`BillingCycle.history()` = `(0 until 24).map { periodFor(config, 当前月 - it) }`，
把**当前一份 config 回推 24 期**。于是哪怕银行从没改过，只要修正过一次填写错误，
全部历史期的区间与还款日都会跟着变。银行真改过账单日，历史期就系统性对不上。

拆开看两种变更：**还款日**只改 `dueLabel`、不影响金额；**账单日**改的是
周期区间，`from/to` 一变，落进这一期的流水就变。真正要补的是规则的时间维度。

银行通知里的「自 9/10 起」是**变更生效日**，不是周期边界；变更当月往往出现
拉长 / 缩短甚至合并一期，各银行规则不同、推不出来。所以分两层：
按账单月分段的规则时间线 + 逐期区间覆盖兜底。

## 拍板 1A / 2A / 3A

1. **1A 规则时间线（按账单月分段）+ 跨段连续生成 + 逐期区间覆盖兜底**。
   正序生成 24 期，本期 `from` 恒 = 上一期实际 `to + 1`——**不是**各段自己
   `periodFor` 出来的 from，否则换规则那个月会有一段没人管（漏记）或两段重叠。
2. **2A 改表 1 列**：`accounts.billingCycleTimelineRaw`（BillingTimelineCodec
   序列化），`version 11 → 12`；`BackupAccount` 加同名带默认值字段，
   `CURRENT 10 → 11`，`MIN_SUPPORTED` 仍 1，旧备份缺键 = 无时间线（等价现状）。
   现有 6 列**仍当前段唯一真相源**，编辑账户表单 11 参数签名零改动。
3. **3A 独立「账单规则变更」管理页**，显式添加、**MUST NOT 自动封存**。

## 实现口径

- 纯 JVM `BillingCycleTimeline.kt`：`BillingSegment` / `BillingPeriodOverride` /
  `BillingTimeline` + 控制字符编解码（与 VirtualBookCodec / InstallmentCodec 同款，
  零新增依赖）。`normalize()` 按生效月升序、同月去重、剔除非法年月 / 日期 / config。
- `BillingCycle.configFor(timeline, current, ym)`：`ym >= currentFromYm` 用当前
  6 列；否则取 `effectiveFromYm <= ym` 的最后一段；早于所有段用第一段。
- `BillingCycle.periodsFromTimeline(...)` 正序生成后反转成 newest first，
  每期带 `ruleLabel`（旧规则 / 当前规则 / 过渡期）与 `overridden` 标记。
  **无时间线时与 `history()` 逐期逐字段相等**（单测 assertEquals 整个 list）。
- 覆盖期**忽略日切**（纯日期口径），避免「日期边界」与「时刻半开区间」互相矛盾；
  只改 `from/to`，**MUST NOT 改金额**。
- 分期摊入仍按最终 `from..to` 日期区间，过渡期拉长可能一次摊进 2 期，
  不自动拆；`|本期账单| = |全额余额 + 未到期|` 恒等式只对常规期成立。
- 时间线走**独立 DAO 路径** `updateBillingTimeline`，MUST NOT 并进
  `updateAccountMeta`——否则编辑账户表单会被迫加参数，且每次改账户名都会冲掉时间线。
- 历史账单页：副行标 `ruleLabel`；相邻期不连续时给红字提示 + 一键进管理页。

## 不改什么

余额引擎、全局统计 / 预算 / 趋势 SQL（仍按自然月）、CSV、自动记账、
虚拟账本、`ReconcileDialog`、4 Tab、账单周期 6 列原有语义、
`onConfirm` 11 参数签名、`BillingCycleSection` 函数签名、共用账户表单组件。
零新增依赖 / 权限 / `INTERNET`。

## 兼容

`version = 12` 且不注册 Migration → **v0.2.95 覆盖安装会开库失败**，
MUST 先导出加密备份 → 卸载 → 装新版 → 恢复备份（时间线随备份走，不用重填）。
