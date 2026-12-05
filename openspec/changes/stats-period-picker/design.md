# 设计（第 145 批）

## 1 现状与根因

- `YearMonthPickerDialog.kt`：第 41 批公共浮层，`Dialog` + `Surface` +
  `chunked(4)` 年份网格 / `chunked(3)` 月份网格，参数 `initial / monthCounts /
  onYearShown / onDismiss / onConfirm / disableEmptyMonths / yearMode`。
  `yearMode=true` 时默认展开年份网格、点年直接 `onConfirm(y*100+1)` 并关闭
  （第 119 批为明细页按年粒度加的）。
- `StatsScreen.kt:133-145`：标题行 `统计 / ◀ / 时间标题 / ▶ / 币种小字 / ⋮`，
  时间标题是纯 `Text`，`vm.shift(-1/1)` 只能相邻移动。
- `StatsViewModel.kt`：`shiftMonth` / `shiftYear` / `setMode` / `openYear`，
  **没有**「一次跳到指定年月且保持 mode」的入口。
- `StatsUiState.drillRange = StatsDrillRange.of(mode, yearMonth, year)`：
  `MONTH` 用 `yearMonth`，`YEAR / MULTI_YEAR` 只用 `year`。

## 2 改动点（4 处，总改动很小）

### 2.1 `StatsViewModel` 新增 `selectPeriod`

```kotlin
/** 第 145 批：统计页时间标题点选年月；保持当前 mode，不清币种。 */
fun selectPeriod(yearMonth: Int) {
    val s = _state.value
    _state.value = if (s.mode == StatsMode.MONTH) {
        s.copy(yearMonth = yearMonth, year = yearMonth / 100, drillRootId = null)
    } else {
        // YEAR / MULTI_YEAR 只改 year：不动 yearMonth，
        // 避免下钻明细页时默认月份被悄悄改成 y*100+1。
        s.copy(year = yearMonth / 100, drillRootId = null)
    }
    reload()
}
```

刻意不用 `openYear()`：它 `copy(mode = StatsMode.YEAR)`，会把多年视图静默改成年视图。
`drillRootId` 清空与 `shiftMonth` / `setMode` 口径一致，避免残留下钻态。

### 2.2 `StatsScreen` 标题 `Text` 变入口

保留 `Text` 形态（不动 `titleMedium` 视觉），追加 `▾`、圆角 `clip`、
`clickable { showPeriodPicker = true }` 与 `semantics { contentDescription =
"选择统计周期" }`。不换 `TextButton`：后者带 M3 内边距与最小触摸区，会把
第 126 批好不容易压平的标题行撑高。

### 2.3 浮层调用

```kotlin
if (showPeriodPicker) {
    YearMonthPickerDialog(
        initial = if (state.mode == StatsMode.MONTH) state.yearMonth
                  else state.year * 100 + 1,
        monthCounts = emptyMap(),
        onYearShown = {},
        onDismiss = { showPeriodPicker = false },
        onConfirm = { vm.selectPeriod(it); showPeriodPicker = false },
        disableEmptyMonths = false,
        yearMode = state.mode != StatsMode.MONTH
    )
}
```

`monthCounts` 空 → 每格显示 `—`，但 `disableEmptyMonths=false` 保证全部可点
（`YearMonthPickerDialog` 第 120 行 `enabled = yearMode || !disableEmptyMonths || n > 0`）。
这是本批**不新增 DAO 查询**的关键，别误把 `disableEmptyMonths` 跟着明细页传 true。

### 2.4 静态契约

新建 `check_stats_period_picker.py`，挂 build / release 双 workflow：

- `StatsScreen.kt` MUST 含 `YearMonthPickerDialog(` / `showPeriodPicker` /
  `vm.selectPeriod(it)` / `yearMode = state.mode != StatsMode.MONTH` /
  `monthCounts = emptyMap()`
- MUST 仍含 `vm.shift(-1)` / `vm.shift(1)`（◀▶ 保留）、
  `PeriodSwitcher(state, vm)` / `CurrencySwitcher(state, vm)`（旧锚点不回归）
- `StatsViewModel.kt` MUST 含 `fun selectPeriod(yearMonth: Int)` 与
  `s.mode == StatsMode.MONTH` 分支，且 MUST NOT 在 `selectPeriod` 里出现
  `mode = StatsMode.YEAR`
- 全仓 `YearMonthPickerDialog` 使用点 MUST 恰为 4 处（含统计页），
  MUST NOT 出现第二个 `*MonthPicker*.kt` 文件
- delta / 主 spec 契约文字在案；`gradle_matches()` 接入单一真相

`check_archive_state.py` 的 `CURRENT_ACTIVE` 从「活跃 0」翻成
`{"stats-period-picker": "第 145 批当期"}`，NAMES 的 18 个历史归档不动。

## 3 实现期风险（沿用历批教训）

- workflow 插行用 **10 空格**缩进，本地 `yaml.safe_load` 双文件验证
  （第 131 批 YAML 解析失败、第 143 批脚本缩进都栽过）
- 不往已有 `.kt` 尾部追加 `@Test`（第 130 批 top-level @Test 事故）
- 不用 `py_compile` 落盘 `.pyc`（第 135 批误推），语法自查用不落盘方式
- `check_kotlin_strings.py` 对引号敏感，新增字符串只用普通双引号

## 4 验收

见 `tasks.md` 第 5 节真机项；静态断言 + 单测 + 双 CI 全绿后出包。


---

## 第 146 批：多年跨度可自定义（追加）

### 根因：不是缺功能，是参数被写死 6 处

`ChartData.fillYearlySeries(endYear, years, rows)` 的 `years` 第 23 批就是参数，
但调用方一路写死 5，而且只改折线会出**静默错账**：

| 位置 | 写死内容 | 后果 |
|---|---|---|
| `StatsDrillRange.kt` | `year - 4` | 决定**全部卡片**的查询区间 |
| `StatsViewModel` | `year - 4..year` / `fillYearlySeries(...,5,...)` | 折线点数 |
| `StatsViewModel` | `units = 5` | 年均除数 |
| `StatsScreen` ×3 | 标题 / 横屏标题 / 分母文案 | 显示 |

「图上有 10 年、卡片仍按 5 年算」不报错、不崩，正是契约卫生最该防的那类病。

### 解法：收敛成单一真相

`StatsUiState.multiYearCount: Int = 5` → `drillRange` getter 传给
`StatsDrillRange.of(mode, yearMonth, year, multiYearCount)`（**第 44 批单一出口**）。
折线 / `fillYearlySeries` / 年均除数 / 三处文案全部读同一字段，改一处全对。
`of` 再 `coerceIn(2, 15)` 防御一次，默认参数 `= 5` 让第 44 批 4 个旧单测零改动通过。

### 自由输入为什么用独立 AlertDialog

菜单内嵌 `OutlinedTextField` 焦点不稳、抽屉会被撑成长条，且 ⋮ 菜单是
`DropdownMenu` 不是 ColumnScope 之外的稳定容器。改成菜单只放 4 档预设 +
「自定义…」一项，点开独立 `AlertDialog`：数字键盘、`filter { isDigit() }.take(2)`、
`2–15` 范围校验、**非法时「应用」置灰 + supportingText 提示**。
VM 的 `coerceIn` 只作越界防御，UI 不把 `20` 静默变成 `15`。

`PeriodSwitcher(state, vm)` 签名**刻意不改**——`check_stats_merge.py` 锁着这个
精确字面量；状态与 Dialog 都放在函数内部，调用点零变化。

### 页面内 state，不进备份

年数是「查看态」，与统计周期 / 币种选择同类。MUST NOT 写 `LedgerPrefs`、
MUST NOT 进 `BackupPreferences` / 全量 CSV 包 / 快照，备份 `CURRENT` 不动。
重启回默认 5 年。切到月度/年度时「跨度」段隐藏，切回保留上次选值
（同一次页面会话内）。

### 上限 15 的依据

`LineChart` 是 `points.size <= 15` 才画圆点；X 轴标签 >3 个时只显示
首/中/尾（`labelEvery`），但点气泡与「查看该年」仍能定位具体年份。
2 是「多年」语义下限。超 15 不拦会变成纯线、可读性明显下降。

### 登记但本批不修

- `TagRankCard` 的 `MULTI_YEAR -> 0 to 999999` 是全量区间，本来就与 5 年不一致，
  属第 141 批归档时登记的遗留，改它会扩到标签统计口径，单独一批再定
- `check_stats_merge.py:227` 锁的是第 125 批删掉的完整旧字面量
  `"近 5 年收支趋势"`，新标题用拼接写法，不撞断言

### 实现期沿用历批教训

- 3 个新 `@Test` 写在 class 闭合括号内（第 130 批 top-level @Test 事故）
- 不新增 workflow 插行（扩展既有脚本，避开第 131 批 YAML 缩进事故）
- 不用 `py_compile` 落盘 `.pyc`（第 135 批误推）；AST 解析自查
- 全量静态含未挂载脚本本地先跑一遍再推
