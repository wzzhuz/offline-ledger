# Delta spec：新建/编辑账户页共用字段组件（第 115 批）

## MODIFIED Requirement: 账户类型 SHALL 一行 4 个均分

`AssetsScreen.kt` SHALL 提供**唯一**的 `AccountTypeChips` composable，
`AddAccountDialog` 与 `EditAccountDialog` SHALL 各调用一次。
MUST NOT 在任一表单函数体内内联复制 chip 渲染逻辑；
MUST NOT 再用 `AccountType.entries.chunked(2)` 分两行。

一行 4 枚 SHALL 用 `Modifier.weight(1f)` 均分，`label` SHALL
`maxLines = 1`；表单内 SHALL 用 2 字短名（资产 / 信用 / 储值 / 理财）
并在下方给出全称图例，避免 360dp 截断。
`AccountType.displayName()` SHALL 保持全称不变，分组头与账户选择器继续引用。

> 修订注记：第 59 / 109 批为两行 2 枚，且新建页 chip 无 weight 导致
> 右侧大片空白、编辑页被 weight 撑得过大。以本条为准。

## ADDED Requirement: 两页 SHALL 共用卡种与余额字段

`CardKindChips` SHALL 唯一定义、两页各调用一次，三枚 `weight(1f)` 均分。

`AccountBalanceFields` SHALL 唯一定义，包含期初余额与信用额度两个
`OutlinedTextField`，两者 SHALL 走 `KeyboardType.Decimal`。
调用方 SHALL 用 `CardSurface` 圆角卡 + `verticalArrangement =
Arrangement.spacedBy(8.dp)` 包裹；两页 SHALL 都如此包裹。

> 修订注记：新建页曾把两个输入框裸铺在无间距的滚动 Column 里，
> 视觉上「挤在一起」；编辑页已包卡片。以本条为准。

#### Scenario: 切到信用负债
- **WHEN** 任一页把账户类型选为 `LIABILITY`
- **THEN** 信用额度输入框 SHALL 出现
- **AND** 与期初余额之间 SHALL 保持 8dp 间距
- **AND** 账单信息组 SHALL 正常显示（第 113 批行为零回归）

## 不变约束

`onConfirm` 11 参数签名、`AssetsViewModel.addAccount` / `editAccount`、
`AccountType` 枚举、5 列账单周期改表、备份 `CURRENT = 9`、
账单周期选择器、历史账单页、分期摊入、4 Tab、自动记账零改动。
零改表（version 仍 10）、零改备份 DTO / CSV / 统计 SQL、
零新增依赖 / 权限 / `INTERNET`。
v0.2.93 → v0.2.94 可覆盖安装；v0.2.91 及更早 MUST 卸载重装。
