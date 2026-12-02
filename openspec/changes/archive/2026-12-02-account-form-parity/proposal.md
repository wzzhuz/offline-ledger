# 第 115 批：新建/编辑账户页字段一致性

## 使用者真机反馈（v0.2.93）

> 1、新建账户页面账户类型现在一行两个选项，2 行，右侧空白地方大，
>    是否用一行。编辑的用框撑大，同样现象。
> 2、新建账户页面和编辑账户页面存在差异。新建账户页面，余额和额度
>    两个输入框挤在一起，编辑页面就没这个问题。

## 根因：第 109 批只统一了「壳」

第 109 批把编辑页从 `AlertDialog` 改成与新建页同构的近全屏分组表单，
统一了 Dialog / `AssetFormSectionTitle` / 两处保存 / `verticalScroll`。
但**内部字段仍是两份手写代码**，于是逐处漂移：

| 字段 | 新建页 | 编辑页 |
|---|---|---|
| 账户类型 | `entries.chunked(2)` 两行，chip **无 weight** → 右侧空白一大片 | 同两行，chip `weight(1f)` → 被撑得又大又空 |
| 卡种 | 三枚 chip **无 weight** | 三枚 weight 均分 |
| 期初余额 / 信用额度 | 两个 `OutlinedTextField` **裸铺**，无卡片、无 `spacedBy` → 挤在一起 | 包在 `CardSurface` 圆角卡 + `spacedBy(8.dp)` 里 |
| 金额 / 卡号键盘 | 全键盘 | `Decimal` / `Number` 数字键盘 |

## 改法：抽三份共用组件，两页 MUST 调同一处

1. `AccountTypeChips`：**一行 4 个** `weight(1f)` 均分，消除右侧空白、少一行。
   360dp 下每枚约 72dp，全称「充值 / 储值卡」必截断，故表单内用 2 字短名
   （资产 / 信用 / 储值 / 理财），并在下方给一行全称图例。
   `AccountType.displayName()` **零改动**，分组头与账户选择器继续用全称。
2. `CardKindChips`：三枚 weight 均分，两页一致。
3. `AccountBalanceFields`：期初余额 + 信用额度两个输入框，均走 `Decimal` 键盘；
   调用方 MUST 用 `CardSurface` + `spacedBy(8.dp)` 包住。两页都照此包裹，
   新建页不再「挤在一起」。顺带给新建页卡号后四位补 `Number` 键盘。

## 不改什么

`onConfirm` 11 参数签名、`AssetsViewModel.addAccount` / `editAccount`、
账户类型枚举与 `displayName()`、5 列账单周期改表、备份 DTO / `CURRENT = 9`、
账单周期选择器、历史账单页、分期摊入、4 Tab、自动记账，全部零改动。
本批只重写 `AssetsScreen.kt` 里两个表单的字段渲染，零改表（version 仍 10）、
零新增依赖 / 权限 / `INTERNET`。

## 兼容

沿用 1B 口径：v0.2.91 及更早覆盖安装会开库失败，MUST 卸载重装；
**v0.2.93 → v0.2.94 可覆盖安装**。
