# 设计决策（第 114 批）

## 1. 为什么不用日历式日期选择器

使用者问「是不是可以用日期选择器」，方向对（避免手输），但日历控件
语义不匹配：它返回「2026-12-09」这样一个**一次性日期**，
而账单周期需要的是「每月 9 日」这条**重复规则**。

若硬用日历，还得处理：选出来的年份月份要不要存？跨月还款怎么表达？
短月份（2 月没有 30 日）要不要禁用？——每多一条解释就多一处误解。
离散的 1~28 / 1~30 chip 网格把值域直接摊开，一眼看到全部合法值，
比在日历上翻月更符合「选规则」而不是「选日子」。

复用 `BottomPickerSheet` 还有两个现成好处：点上部空白关闭（第 104 批
3A 修过穿透 bug）、选中即时写 state 关闭不回滚，与币种选择器、
分期设置、标签选择完全一致，不引入新的交互语言。

## 2. 「删不掉默认值」是受控文本框的经典陷阱

`value` 由 state 直接 `toString()` 渲染，`onValueChange` 却在解析失败时
**不更新 state** —— 空串被静默吞掉，UI 立刻回弹到旧值。
同类写法在本项目其他输入框也存在，但那些是「必填金额」，
回弹尚可接受；账单日是「有确定默认值的选择项」，回弹就变成删不掉。

修法不是给文本框补 `if (v.isEmpty()) ...` 分支，而是**换控件类型**：
选择项本来就不该让用户删到空态。顺带把「输 9 变成 89 被钳到 30」
这条隐式 `coerceIn` 也一并去掉——钳制只在切模式时做一次
（`AFTER_BILLING` 的 30 切到 `FIXED_DAY` 压到 28），不再作用于用户输入。

## 3. 标题说明为什么用「常驻标签 + 行内 hint」而不是 placeholder

placeholder 只在空值时显示，而这两个字段永远有值，等于永远没有标题。
新方案每行左侧常驻「出账日 / 还款日」、右侧当前值、下面一行小字 hint，
与「余额与币种」组里币种行的「当前值 + ›」是同一套视觉语言。
组标题下再补一句总说明，底部用 `BillingCycle.periodFor` 实时预览
「本期 11/02–12/01 · 还款日 12/09」，把四个配置项的效果当场回显，
不用保存后再去历史账单页看。

## 4. 计算逻辑零改动的理由

`FIXED_DAY` 的顺延次月逻辑在 `BillingCycle.periodFor` 里本来就正确：

```kotlin
val sameMonth = billingDate(yearMonth, config.repaymentValue)
if (sameMonth.isBefore(current))
    billingDate(InstallmentMath.addMonths(yearMonth, 1), config.repaymentValue)
```

使用者担心的「数字比出账日小会被拒」是**文案缺失造成的误解**，不是 bug。
本批只补 UI 说明与一个回归单测（出账 20 / 还款 9 → 次月 9 日），
不动纯 JVM 引擎，避免把一次 UI 修正扩散成算法变更。

## 5. 静态脚本怎么防复发

`check_billing_cycle.py` 取 `BillingCycleSection` 函数体切片，断言：
- MUST NOT 出现 `OutlinedTextField` / `toIntOrNull()`
- MUST 有 ≥2 个 `BottomPickerSheet`
- MUST 有 `label = "出账日"` / `label = "还款日"` 常驻标签
- MUST 有「数字比出账日小是正常的」说明
- MUST 有 `1..28` / `1..max` 全值域与实时周期预览

切片而不是全文件断言，是为了不误伤同文件里期初余额、卡号后四位
等确实该用文本框的字段。
