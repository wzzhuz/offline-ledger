# 设计决策（第 115 批）

## 1. 为什么一行 4 个要用短名

`AccountType` 四个显示名是「资产账户 / 信用负债 / 充值 / 储值卡 / 投资理财」。
360dp 屏减掉页面 12dp×2 与卡片 12dp×2 的 padding，可用约 312dp；
四枚 chip 加 6dp×3 间距后每枚约 73dp。「充值 / 储值卡」约 8 个字符、
`bodyMedium` 下远超 73dp，必 ellipsis；即便缩到 `labelSmall` 也很勉强。

所以表单内用 2 字短名 + `maxLines = 1`，并在组下补一行 `labelSmall`
全称图例。**MUST NOT 改 `displayName()`**：资产页分组头、
记一笔账户选择器、CSV 都依赖全称，改一处会连锁一串。
短名只是 `AccountType` 的一个 `private` 扩展函数，作用域锁在 `AssetsScreen.kt`。

## 2. 为什么抽组件而不是复制粘贴对齐

两页字段本来就该一样，但第 109 批只对齐了壳，之后每加一个字段
（卡种、数字键盘、账单周期）都要改两遍，必然漂移。
抽成 `AccountTypeChips` / `CardKindChips` / `AccountBalanceFields`
三份 `private` composable，两页各调一次：
- 视觉一致性由代码结构保证，不靠人记
- `check_account_form_parity.py` 静态断言「两页各调用一次、组件唯一定义、
  MUST NOT 内联复制」，以后谁再复制一份会直接挂 CI

## 3. 余额「挤在一起」到底是什么

新建页的滚动 `Column` 没有 `verticalArrangement`，两个 `OutlinedTextField`
依次裸铺、间距 0；编辑页把它们放进 `CardSurface` 卡片的
`Column(spacedBy(8.dp))`，有 8dp 间距 + 12dp 内边距。
所以不是「字号太大」或「高度不够」，是**容器差异**。
共用组件只负责两个输入框本身，卡片与间距由调用方显式包裹，
并在静态脚本里对两页分别断言 `spacedBy(8.dp)` + `RoundedCornerShape(16.dp)`，
防止以后有人把卡片去掉又变回贴在一起。

## 4. 「一行 4 个」在 360dp 的真机风险

2 字短名 + `maxLines = 1` 理论成立，但 `FilterChip` 自身有内部 padding，
且选中态会多一个勾选图标占位。真机 MUST 验「储值」「理财」不截字；
若仍截，退路是把间距从 6dp 降到 4dp，**MUST NOT 退回两行**
（那正是使用者要消掉的空白）。

## 5. 静态脚本怎么防复发

新增第 26 个脚本 `check_account_form_parity.py`，两处 workflow 都挂：
- 共用组件唯一定义、MUST NOT 出现在任一表单函数体内
- 两页各调用一次三个组件
- MUST NOT 残留 `AccountType.entries.chunked(2)`
- 短名四个齐全、全称图例存在、`displayName()` 全称未被改
- 两页余额组 MUST 有卡片 + `spacedBy(8.dp)`
- 新建页余额区 MUST NOT 再内联 `OutlinedTextField`
- `Decimal` ×2 / 新建页卡号 `Number`

同时把 `check_account_edit_form.py` 里「编辑页切片必须含 Decimal 键盘、
weight 数 ≥5」改成「编辑页 MUST 调用共用组件」——
键盘与均分已上移到组件里，继续扫切片会误报，语义也该跟着变。
