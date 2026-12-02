# Delta spec：账单日 / 还款日选择器（第 114 批）

## MODIFIED Requirement: 账单信息组的输入方式

`BillingCycleSection` 中「出账日」与「还款日」SHALL 使用
「常驻标签 + 当前值 + ›」行 + `BottomPickerSheet` 离散选择器，
MUST NOT 使用 `OutlinedTextField` 或任何依赖 `toIntOrNull()` /
`coerceIn` 钳制用户输入的文本框。

> 修订注记：第 113 批用两个带默认值的文本输入框，导致 placeholder
> （唯一标题）永不显示、默认值删不掉、输入被拼值钳制。以本条为准。

### 出账日选择器

SHALL 列出 1~28 全部合法值，标题 SHALL 说明「每月几号」，
并注明短月份按该月最后一天出账。选中 SHALL 即时写 state。

### 还款日选择器

SHALL 先切换模式（`FIXED_DAY` 固定日期 / `AFTER_BILLING` 账单日后 N 天），
再列出对应值域（1~28 / 1~30）。固定日期模式 SHALL 明确说明：

> 数字比出账日小是正常的，会自动顺延次月，不会被拒绝。

MUST NOT 用日历式日期选择器：账单周期是每月重复规则，不是一次性日期；
日历带年月会造成语义误导。

#### Scenario: 出账 20 日、还款 9 日
- **GIVEN** `FIXED_DAY`、`repaymentValue = 9`、`billingDay = 20`
- **WHEN** 选择并保存
- **THEN** 还款日 SHALL 为次月 9 日（单测锁 `20270109`）
- **AND** UI 预览 SHALL 显示该顺延结果，不报错、不钳制

## ADDED Requirement: 标题说明与实时预览

组标题下 SHALL 有一句总说明（账单周期只影响只读视图，全局统计仍按自然月）；
「出账日」「还款日」两行 SHALL 各有常驻标签与行内 hint；
开启后 SHALL 用 `BillingCycle.periodFor` 实时预览当前周期区间与还款日。
还款日 SHALL 继续仅静态展示，MUST NOT 做后台提醒。

零改表（version 仍 10）、零改备份 DTO / CSV / 统计 SQL / 4 Tab /
`BillingCycleConfig` 数据结构 / `onConfirm` 11 参数签名。
v0.2.92 → v0.2.93 可覆盖安装；v0.2.91 及更早 MUST 卸载重装。
