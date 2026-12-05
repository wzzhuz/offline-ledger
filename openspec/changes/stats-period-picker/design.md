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
