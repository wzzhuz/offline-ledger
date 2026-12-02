# Delta spec：资产页顶部信息层级（第 110 批）

## ADDED Requirement: 资产页顶部信息层级

资产页顶部中性卡片 SHALL 以「**左净资产 / 右总资产·总负债 / 下方总结行**」
组织：左侧 `headlineMedium` 大号净资产，右侧上下两行总资产（常规色）
与总负债（语义红 + 负号）；其下用 `ListDivider` 分隔一行账户总结
（账户数 / 已归档数 / 未到期分期金额与笔数，零值不显示）。

- SHALL 按 `currencyCode` **逐组**渲染该结构，每组自成一副左/右；
  MUST NOT 把各组 `netCents` 汇总成跨币种单一净资产总数。
- SHALL 用 `LedgerColors.CardSurface` 中性圆角卡，
  MUST NOT 使用整块高饱和蓝底。
- 所有金额 SHALL 走 `formatCents`，隐藏金额开关同步遮蔽主数字、
  两个辅助数字与未到期金额。

低频操作 SHALL 收进右上角 ⋮：含已归档 / 记一笔优先排序 / 隐藏金额。
「+ 新增」SHALL 改为内容区右下角 `FloatingActionButton`，
与底栏中央全局「记一笔」FAB 位置不重叠；头部 MUST NOT 再留
「+ 新增」文字按钮或常驻排序文字按钮。

> **修订注记**：第 59 批「身份区承载标题、账户数与含已归档 / + 新增入口」
> 与第 60 批「排序入口固定可见」两条关于**常驻位置**的约束，以本条为准；
> 能力本身（显示归档、新增账户、全部账户排序）全部保留。

#### Scenario: 单币种主数字突出
- **GIVEN** 仅有 CNY 账户，总资产 8944、总负债 89
- **WHEN** 打开资产页
- **THEN** 左侧大号显示 ¥8855.00，右侧上下两行 ¥8944.00 与 -¥89.00
- **AND** 下方一行显示账户数、已归档数与未到期分期
- **AND** 头部只有标题、账户数与一枚 ⋮，右下有新增账户 FAB

#### Scenario: 两币种不出现虚假总数
- **GIVEN** CNY 与 HKD 两组账户
- **WHEN** 打开资产页
- **THEN** 出现两副各自的左/右金额结构，各自带币种 label
- **AND** 页面不出现把两币种加在一起的单一净资产数额

#### Scenario: 隐藏金额
- **WHEN** 在 ⋮ 点「隐藏金额」
- **THEN** 净资产、总资产、总负债、未到期分期四处同时显示 ****
- **AND** 写回 `prefs.hideAmounts` 与 `AmountMask.hidden`，设置页状态一致

## ADDED Requirement: 自定义账户图标规格可查

`AppFacts.MECHANISMS` SHALL 含一条「自定义账户图标规格」，写明
预制 128×128 白圆底 PNG、导入只收透明底 PNG（建议 256–512px 正方形、
纯图形剪影、别自带圆底）、统一染中性深灰、只存本机且不进加密备份。
关于页 SHALL 通过 `AppFacts.MECHANISMS.forEach` 渲染该条。

`AccountCustomIcons` 的染灰剪影与透明底校验 SHALL 零改动（3A 仅补文档）。

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab /
自动记账逻辑，可直接覆盖 v0.2.88。
