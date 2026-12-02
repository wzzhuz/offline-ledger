# 第 109 批：编辑账户表单优化

## 为什么

`AssetsScreen.kt` 里两个同域表单用了两套壳：第 59 批把「添加资产账户」升级成
近全屏分组表单（`AssetFormSectionTitle` 蓝色竖条 + `CardSurface` 圆角卡 +
`verticalScroll` + 底部固定 52dp 保存），而「编辑账户」仍是第 3 批的
`AlertDialog`：13 个控件全塞进一个**没有滚动**的 `Column`。

具体挤压源：名称 / 卡号后四位 / 4 枚类型 chip（2×2 行宽参差）/ 3 枚卡种 chip
（窄屏挤）/ 期初余额 / 信用额度（条件）/ 币种 TextButton + 10 项 DropdownMenu /
计入净资产 Switch / 一条孤零零 Divider / 图标预览 + 「预置 / 导入 PNG / 自动」
三个按钮挤一行 / 展开后 180dp 预置图标网格 / 导入错误 / 两行灰色说明 / errorText。
键盘弹起或网格展开时下半段会被挤没，且没有任何分组标题与卡片边界。

## 做什么（1A / 2A / 3A）

- **1A 近全屏 Dialog，对齐「添加资产账户」**：同款 TopBar、同款
  `verticalScroll` 内容区、同款底部固定 52dp 保存。
- **2A 五组**：账户信息 / 账户类型 / 卡种 / 余额与币种 / 账户图标，
  复用 `AssetFormSectionTitle` 与 `CardSurface` 圆角卡。
- **3A 两处保存**：TopBar 与底部各一枚，与新建页逐字一致；取消并入
  TopBar 返回箭头与系统返回键（原 AlertDialog 的 dismissButton 不再单独存在）。

无争议配套：币种 10 项 DropdownMenu 改成「当前值 + ›」行 + 复用
`BottomPickerSheet`（点上部空白关闭、即时写 state）；预置图标网格默认收起
且去掉内层 180dp 滚动（避免与全页滚动抢手势）；卡号 / 期初 / 信用额度补
数字键盘；类型与卡种 chip 按 `weight(1f)` 均分。

## 不做什么

不改 `onConfirm` 9 参数签名、`AssetsViewModel.editAccount`、资产页与账户详情页
两个调用点；不改独立页路由（本次没提层级问题）；不改表结构（version 仍 9）、
备份 DTO、CSV、统计 SQL、4 Tab、自动记账逻辑；零新增依赖 / 权限 / `INTERNET`。
