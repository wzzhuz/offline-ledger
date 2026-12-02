# 设计决策（第 109 批）

## 1. 同域表单 MUST 同壳

「添加」与「编辑」是同一个表单的两种初始状态，却在 106 个版本里积累了
两套实现。本批不引入新组件：直接复用同文件已有的 `AssetFormSectionTitle`
（`private`，同文件可调用）和 `LedgerColors.CardSurface` + `RoundedCornerShape(16.dp)`
容器写法，逐块对齐新建页。基线 `AddAccountDialog` 一字不改，静态脚本
`check_account_edit_form.py` 断言其标题字面串仍在，防止以后有人"顺手统一"
把两边都改坏。

## 2. 为什么是五组而不是三组

| 组 | 字段 | 理由 |
|---|---|---|
| 账户信息 | 图标预览 + 名称 + 卡号后四位 | 身份字段，图标预览跟着名称实时变 |
| 账户类型 | 4 枚 chip | 改类型会触发信用额度条件显示，独立成组便于定位 |
| 卡种（可选） | 3 枚 chip | 与账户类型正交（ASSET 也能是信用卡？不是，但 UI 上是两个独立维度） |
| 余额与币种 | 期初 / 信用额度 / 币种 / 计入净资产 | 四个都是「钱与口径」，一张卡装完 |
| 账户图标 | 预览 + 三按钮 + 展开网格 + 说明 | 低频、展开后最长，单独成组且默认收起 |

三组粗分会把「类型 + 卡种 + 余额」压回一整块，又变成旧弹窗的密度。

## 3. 币种为什么换 BottomPickerSheet

原实现是 `TextButton` + `DropdownMenu`，10 个币种浮在按钮下方，与
设置页 `SettingGroupCard`、记一笔六个入口的视觉语言不一致。改成
「币种  CNY ›」整行 `clickable` → `BottomPickerSheet`（`ui/record` 包，
第 104 批已去掉 `private` 供跨包复用）：

- 点上部空白可关，不必按系统返回手势
- 点某一项**即时**写 `currency` state 并关闭，符合第 104 批 3A「关闭 MUST NOT 回滚」
- 两个 `Dialog` 并列调用（不是嵌套在 Dialog content lambda 内），
  系统返回键先关 sheet、再关全屏表单，验收时真机确认

## 4. 预置图标网格：默认收起 + 去掉内层滚动

旧实现一点「预置」就吃 180dp 且自带 `verticalScroll`，在 AlertDialog 里
是唯一滚动尚可忍；换到全页 `verticalScroll` 后就成了嵌套同向滚动，
手势会抢。本批展开网格自然铺开（最多 6 行），由外层全页滚动统一带，
`showPreset` 初始 `false`，收起时只占一行三枚按钮。

## 5. 数字键盘与 chip 均分

卡号后四位 `KeyboardType.Number`，期初余额 / 信用额度 `KeyboardType.Decimal`
（与第 104 批分期两个输入框同款）。`OutlinedTextField` 走系统全键盘时
输金额还要手动切，属实打实的操作摩擦。

类型 4 枚按 `chunked(2)` 两行、每枚 `Modifier.weight(1f)`，不足两枚补
`Spacer(weight(1f))`；卡种 3 枚同样均分。旧实现 `Row` 内 chip 按内容宽度排，
两行参差、窄屏第三枚被挤。

## 6. 契约与边界

- `onConfirm(name, type, initial, limit, currency, include, last4, cardKind, iconRef)`
  逐字不动；`editAccount` 与两个调用点（资产页 ⋮ / 账户详情页 ⋮）零改动。
- `EditAccountDialog` 函数名与详情页 ⋮ 的 `Text("编辑账户")` 字面串保留：
  `check_installment.py` 对此有断言。
- 从详情页 ⋮ 点「编辑」现在会盖住详情页而不是浮在其上；返回后详情页仍在，
  调用点 `vm.load(accountId)` 照常刷新。系统返回键从「关弹窗」变成「关全屏表单」，
  与新建账户一致。
- `AlertDialog` / `DropdownMenu` / `DropdownMenuItem` 三个 import 暂时保留
  （unused 仅 warning），不扩大本批改动面。
- 静态脚本 20 → 21，新增 `check_account_edit_form.py` 守同壳、五组、两处保存、
  币种 sheet、数字键盘、chip 均分、网格收起、契约零改动。
