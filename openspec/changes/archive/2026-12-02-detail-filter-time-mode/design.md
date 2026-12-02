# 设计（第 118 批）

## 决策 1：时间模式显式三态，不由条件数量裁决

`RecordFilter.resolveAllMonths(requested)` 保留函数名（兼容既有调用与静态
契约），语义收成**恒等**。`applyFilter` 直接把面板的 `allMonths` 写进
`_filter`，不再二次 `copy`。`clearField` 清账户/分类等条件时保留
`this.allMonths`；只有显式清 RANGE 时回落到按月，避免静默切全部。
字段默认值改成 `false`，与 `currentMonth()` 工厂、清空、首次进入一致，
消除两份真相。

三态表达沿用既有字段，**不新增枚举、不改 SQL**：

| 模式 | allMonths | from/to | effective* |
|---|---|---|---|
| 按月 | false | null | `periodBounds()` 封闭区间 |
| 全部 | true | null | 全 null |
| 范围 | false | 有值 | 原值，另一端不设限 |

`displayPeriodLabel()` 改成三态单一出口：全部 → 「全部记录」、
范围 → 区间（整年范围仍出「2026 年」）、按月 → 「2026-11」。
`displayGranularity()` 已能识别整年闭区间，直接复用。

`relocateToMonth()` 在按月态（无范围）只改 `yearMonth`，`periodBounds()`
随之重算 → **顶部 ‹ › 真按月过滤**；在全部态仍只定位。旧实现不需要改，
只要不再被隐式翻成全部，这条能力就自然回来了。

## 决策 2：顶部切换入口

`MonthOverviewCard` 新增 `allMonths` / `onTimeMode`，两枚紧凑
`FilterChip`「按月」「全部」放在 timeSummary 行（概览显示与隐藏两态都有），
不挤标题行已有的 ‹ / ▾ / 月·年 / 虚拟账本。全部态箭头
`contentDescription` 改「定位到上一个月 / 下一个月」，语义不再误导。

`DetailViewModel.setTimeMode(all)` 清掉范围与 `periodDisplayName`、
把 granularity 归回 MONTH、**保留全部其它筛选条件**并递增 revision。

## 决策 3：候选持续观察 + 归档可查历史

`AccountDao.observeAccounts()` 已有 Flow；`CategoryDao.observeAll()`、
`RecordDao.observeAllCounterparties()` 为新增 Flow（同一条 SQL，零改表）。
`DetailViewModel.init` 三条 `collect` 替换一次性查询，恢复备份 / 新建 /
导入后无需重启即可选到。

筛选面板账户选项与 picker 去掉 `!isArchived` 过滤；通用
`AccountSelectDialog` 增加**默认 false** 的 `showArchivedBadge`，仅明细
筛选传 true，`AccountTile` 在名称后追加「（已归档）」。记一笔 / 模板 /
文本草稿等其它调用方零影响。分类与币种选项同步放开归档。

## 决策 4：清范围回按月

`DateRangeRow` 的「清除」原来置 `allMonths = true`，静默切到全部。
现在置 `false` + `timePresetKey = "month"`，与「初始 / 清空仍按月」一致。
面板说明文字按四种预设分别给一句，并明写「时间模式独立于其它筛选条件，
不会被自动改写」。

## 契约与回归

- 静态脚本 28 → 29（`check_detail_time_mode.py`），build.yml / release.yml
  两边注册。
- 新增 `DetailTimeModeTest` 6 例；同步修订 4 份旧单测中依赖
  「由条件数量裁决」的断言（`DetailScopeTest` / `RecordFilterTest` /
  `FilterChipClearTest` 注释、`DetailOverviewVisibilityTest` 注释）。
- 版本 0.2.96 → 0.2.97；所有版本断言脚本同步。
- 零改表、零改备份 DTO、零新增依赖 / 权限 / `INTERNET`。
