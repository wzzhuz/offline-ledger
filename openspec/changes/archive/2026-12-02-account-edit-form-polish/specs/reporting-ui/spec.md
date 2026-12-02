# Delta spec：编辑账户表单（第 109 批）

## MODIFIED Requirement: 账户编辑表单与添加账户同构

`EditAccountDialog` SHALL 与同文件 `AddAccountDialog` 采用同一套壳：
近全屏 `Dialog(usePlatformDefaultWidth = false)` + `Surface(fillMaxSize)`、
`CardSurface` 标题行（返回 / 标题 / 保存）、全页 `verticalScroll` 内容区、
底部固定 52dp「保存」。MUST NOT 再用 `AlertDialog` 小弹窗或无滚动 `Column`。

内容 SHALL 按五组渲染，复用 `AssetFormSectionTitle` 与
`LedgerColors.CardSurface` 圆角卡：账户信息 / 账户类型 / 卡种（可选）/
余额与币种 / 账户图标。

- 账户类型与卡种 chip SHALL 按 `Modifier.weight(1f)` 均分，窄屏不挤压。
- 卡号后四位 SHALL 用 `KeyboardType.Number`；期初余额与信用额度
  SHALL 用 `KeyboardType.Decimal`。
- 币种 SHALL 为「当前值 + ›」整行入口，点开复用 `BottomPickerSheet`
  列出 `LedgerCurrency.SUPPORTED`；选中即时写 state，
  点上部空白关闭 MUST NOT 回滚；MUST NOT 再用内联 `DropdownMenu`。
- 预置图标网格 SHALL 默认收起，展开后由外层全页滚动带，
  MUST NOT 再带 180dp 内层 `verticalScroll`。
- 顶部标题行与底部固定区 SHALL 各有一处「保存」（共两处）；
  取消并入返回箭头与系统返回键。

#### Scenario: 窄屏编辑信用卡不丢字段
- **GIVEN** 360dp 设备，账户详情页 ⋮ → 编辑账户
- **WHEN** 键盘弹起、展开预置图标网格、再收起
- **THEN** 五组字段均可滚到、信用额度可见、底部保存始终固定
- **AND** 币种 sheet 点空白关闭后仍显示已选值，系统返回键先关 sheet 再关表单

## ADDED Requirement: 契约零改动

`onConfirm` 9 参数签名、`AssetsViewModel.editAccount`、资产页与账户详情页
两个 `EditAccountDialog` 调用点 SHALL 逐字不变；`EditAccountDialog` 函数名
与详情页 ⋮ 的 `Text("编辑账户")` 字面串 SHALL 保留（既有静态脚本依赖）。

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab / 自动记账逻辑，
可直接覆盖 v0.2.87。
