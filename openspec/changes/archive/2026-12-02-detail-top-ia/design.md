# 设计（第 119 批）

## 决策 1：步长下沉到纯 JVM

`RecordFilter.switchStep()` 返回 MONTH=1 / YEAR=12；
`DetailViewModel.switchMonth(delta)` 改成
`locateMonth(MonthRange.shift(f.displayYearMonth(), delta * f.switchStep()))`。
无范围态下 `relocateToMonth` 只写回 `yearMonth`，`periodBounds()` 按 YEAR
重算 → 标题「2025 年」与列表整年区间同步变化。箭头 `contentDescription`
按粒度拼「上一月 / 上一年」，全部态加「定位到」前缀。

`YearMonthPickerDialog` 加默认 `false` 的 `yearMode`：明细页按年时传 true，
`showYears` 初始展开年份网格、点年直接 `onConfirm(y*100+1)` 并让调用方关闭；
年份网格不受 `disableEmptyMonths` 限制，「回到本月」改「回到今年」。
记一笔 / 筛选面板两个调用点零影响。

## 决策 2：三态合并，切换逻辑下沉

新增 `DetailTimeMode { MONTH, YEAR, ALL }`。`RecordFilter.timeMode()` 是 ⋮
单选态的唯一派生出口（自定义起止范围返回 null，三项都不勾并给提示）。
`withTimeMode(mode)` 是切换的唯一纯函数出口：清掉范围与下钻周期名、
保留全部其它筛选条件、递增 revision；**ALL 保留 granularity**，
MONTH / YEAR 显式设粒度。VM `setTimeMode(mode)` 只调它一行。

这样「切全部 → 切按年」不会被打回按月；`timeSummary()` 的窄视图文案改成
「时间：按月 2026-11」「时间：按年 2026 年」，不再让第二行 chip 与标题行
chip 各说半句话。

## 决策 3：⋮ 收口，虚拟账本改菜单项形态

`MonthOverviewCard` 标题行从 6 控件降到 4：‹ / 标题▾ / › / ⋮。
⋮ 用资产页同款 `IconButton(Icons.Filled.MoreVert) + DropdownMenu`，内含：

- 小标题「时间模式」+ 三枚 `DropdownMenuItem`（`✓` 作 leadingIcon 占位）
- 自定义范围时一行说明「选任一模式会清除起止日期」
- 分隔线 + 「虚拟账本」小标题 + 菜单项
- 分隔线 + 「清空筛选」（`activeFilterCount > 0` 才启用）

原 `VirtualBookSwitcher`（图标按钮 + 自带 DropdownMenu）保留；新增
`VirtualBookSwitcherMenuItems` 输出可直接平铺的 `DropdownMenuItem`，
`LedgerApp` 换接这个形态 —— 避免「菜单套菜单」。参数名 `virtualBookEntry`
保留（既有静态脚本锁字面串），语义改为菜单内容并在注释里写明。

第二行两种态都只留 timeSummary / 结余 + 筛选按钮；筛选条件 chips 行的
「清空」TextButton 删除。

## 决策 4：契约

静态脚本 29 → 30（`check_detail_top_ia.py`），两 workflow 注册；
上批 `check_detail_time_mode.py` 的箭头与 chip 断言同步到新形态。
新增 6 例纯 JVM 单测（`DetailTopIaTest`）。版本 0.2.97 → 0.2.98，
关于页「机制速查」的明细时间模式条目改写。零改表、零改备份 DTO。
