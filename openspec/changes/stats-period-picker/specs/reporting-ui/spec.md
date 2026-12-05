# reporting-ui delta（第 145 批）

## ADDED Requirements

### Requirement: 统计页时间标题 SHALL 复用年月选择浮层

统计页标题行的时间标题 SHALL 可点开 `ui/components/YearMonthPickerDialog`，
允许一次跳转到任意年份 / 月份，MUST NOT 只提供 `◀ / ▶` 相邻移动。
系统 MUST NOT 为统计页新建第二个年月选择组件或复制 picker 源码；
`YearMonthPickerDialog` 的既有参数与明细页 / 记一笔 / 筛选面板三处调用
MUST NOT 被改动。

统计页 SHALL 按当前 mode 传参：

- `MONTH`：`yearMode=false` / `disableEmptyMonths=false` / `monthCounts=emptyMap()`
- `YEAR` 与 `MULTI_YEAR`：`yearMode=true`（年份网格点年直接确认并关闭）

统计页 `◀ / ▶` SHALL 保留（相邻周期快速切换），
`PeriodSwitcher(state, vm)` / `CurrencySwitcher(state, vm)` 调用 MUST NOT 改名或移除。

##### Scenario: 月度一次跳到任意年月

- **GIVEN** 统计页处于月度视图
- **WHEN** 点时间标题，在浮层点年份标题展开年份网格并选目标年与目标月
- **THEN** 标题更新为 `MonthRange.label(目标年月)`，全部卡片按该月重查
- **AND** mode 仍为「月度」，币种选择不变，`◀ / ▶` 仍可相邻切换

##### Scenario: 年度与多年只换年不改 mode

- **GIVEN** 统计页处于年度或多年视图
- **WHEN** 点时间标题并在默认展开的年份网格中点某年
- **THEN** 浮层直接关闭，`year` 更新且区间随之平移
- **AND** mode 仍为原来的「年度 / 多年」，MUST NOT 静默切回「年度」
- **AND** `yearMonth` 保持原值，下钻明细页的默认月份 MUST NOT 漂移

##### Scenario: 空月可选且不新增计数查询

- **GIVEN** 当前年某些月份没有任何流水
- **WHEN** 打开统计页年月浮层
- **THEN** 空月显示 `—` 但仍可点选（MUST NOT 灰显）
- **AND** 本能力 MUST NOT 引入按月计数 DAO 查询或改变币种口径

##### Scenario: 三处既有 picker 零回归

- **GIVEN** 明细页月份条 / 记一笔日期 / 筛选面板起止日期
- **WHEN** 统计页接入浮层后分别打开
- **THEN** 三处行为与第 125 批之前一致
- **AND** 全仓 `YearMonthPickerDialog` 使用点恰为 4 处

---

### Requirement: 统计页周期跳转 SHALL 保持 mode 与下钻语义

`StatsViewModel` SHALL 提供 `selectPeriod(yearMonth: Int)`：
`MONTH` 时更新 `yearMonth` 与 `year`；`YEAR / MULTI_YEAR` 时**只**更新 `year`，
MUST NOT 改 `yearMonth`。两种情形 SHALL 清空 `drillRootId` 并 `reload()`，
MUST NOT 调用 `openYear()`（它会把 mode 强制改为 `YEAR`）。

`StatsDrillRange.of(mode, yearMonth, year)` 与 `range(s)` SHALL 保持单一出口，
本能力 MUST NOT 新增区间换算或改动任何聚合口径。

##### Scenario: 选周期后下钻周期一致

- **GIVEN** 年度视图选到目标年后点开一级分类下钻
- **WHEN** 查看下钻区间
- **THEN** 区间为该年 1 月至 12 月，由 `StatsDrillRange` 单一出口计算
- **AND** 图表 / 卡片 / 预算 / 资产趋势仍按当前币种且不跨币种聚合


---

## 第 146 批追加 Requirements

### Requirement: 多年视图跨度 SHALL 可自定义（第 146 批）

统计页 `MULTI_YEAR` SHALL 允许设定 2–15 年（默认 5），
⋮ 菜单仅在多年视图显示 `3 / 5 / 10 / 15` 预设 + 「自定义…」数字输入。
年数 SHALL 收敛到 `StatsUiState.multiYearCount` 单一真相，
`StatsDrillRange.of` 为区间唯一出口；折线 / 年均除数 / 标题 / 横屏标题 /
洞察卡分母 MUST 全部同步，MUST NOT 出现静默错账。
年数为页面内查看态，MUST NOT 进偏好 / 备份 / 快照，MUST NOT 升 `CURRENT`。

##### Scenario: 预设档全链路同步

- **GIVEN** 多年视图
- **WHEN** 选「10 年」
- **THEN** 标题、折线点数、年均除数、洞察卡分母、全部卡片区间同步为 10
- **AND** mode / 币种 / ◀▶ / 点年下钻不变

##### Scenario: 自定义与非法输入

- **GIVEN** 点「自定义…」
- **WHEN** 输入 7 → 跨度 7 且「自定义…」带 ✓；输入 1 / 20 / 字母
- **THEN** 「应用」不可用并提示范围，MUST NOT 静默 coerce 越界值

##### Scenario: 单一出口防错账

- **GIVEN** 调用 `StatsDrillRange.of` 传入越界年数
- **THEN** 单一出口 coerce 到 2–15，全仓 MUST NOT 残留 `year - 4`

---

### Requirement: 第 145 批真机验收回填

按使用者「其他没问题」组级确认，5.1–5.7 回填 `[x]`，注明非逐条点验。
本批新真机项见 `tasks.md` 第 6 节。
