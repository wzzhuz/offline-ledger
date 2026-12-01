# 分期账单日精确推算 / 编辑态可改 / 点空白关闭

## Why

v0.2.82 上线后五条真机反馈：

1. 历史交易编辑看不到分期设置，创建后未结束的分期不能改。
2. 每期金额 / 期数弹出系统全键盘，不是数字键盘。
3. 分期摊在主表单挤压首屏；优惠 / 模板 sheet 点进来不想设置时，只能按系统返回手势退出。
4. 一笔 3 期分期，资产页只写「本期对账 xxx 元 · 不含未到期分期」，看不出剩余 2 期；多笔分期也看不出构成。
5. 分期入账日和银行账单日不是一个日期 —— 根因是按**月份**粗算已出期数，账单日与消费日错开时会差整整一期。

## What Changes

- `InstallmentPlan` 增 `billingDayOfMonth`（1~28）与可改的 `firstYearMonth`；
  `InstallmentMath` 改按「第 k 期出账日 <= 今天」逐期比较，新增 `addMonths` /
  `clampDay` / `periodBillingDate` / `inferFirstYearMonth` / `remainingPeriods`。
- 记一笔编辑态按 `recordId` 回填并原地更新计划；关开关 / 改类型 / 改账户同步删除。
- 分期区块保持主表单内（2B），默认折叠成一行；四个输入框走数字键盘。
- `BottomPickerSheet` 用 Column 分区实现点上部空白关闭（3A），字段即时写 state、关闭不回滚；优惠 sheet 加「不设置 / 清空」。
- 资产卡片写「已扣未到期 N 期（共 M 期 / P 笔）」；账户详情逐笔列已出 / 剩余 / 未到期金额 / 首期出账日 / 每月账单日，并接 `openEditor` 跳到那笔流水。
- `BackupInstallmentPlan` 加 `billingDayOfMonth: Int = 1`；`BackupSchema.CURRENT` 6 → 7，`MIN_SUPPORTED` 保持 1。

## Capabilities

- `reporting-ui`：MODIFIED 三条分期 Requirement + 「记一笔保持低摩擦」补点空白关闭约束。

## Impact

零改表（Room version 仍 9）、零改余额引擎 / 统计 SQL / CSV、零新增依赖 / 权限 / `INTERNET`。
可直接覆盖 v0.2.82。v6 备份缺 `billingDayOfMonth` 按每月 1 日解析；v1~v5 缺整个计划列表解析为空。
旧计划升级后按日重算，显示可能与 v0.2.82 差 1 期，属口径纠正（数据仍测试期、允许重装）。
