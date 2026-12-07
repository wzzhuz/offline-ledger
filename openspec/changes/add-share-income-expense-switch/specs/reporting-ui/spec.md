# Delta for reporting-ui

## ADDED Requirements

### Requirement: 分类占比卡提供支出与收入切换

统计页分类占比卡 SHALL 在标题右侧提供**单枚**可点 chip，在
「支出 / 收入」两个维度间切换，默认 SHALL 为支出。停在支出维度时
文案 SHALL 为「支出 ⇌」，停在收入维度时 SHALL 为「收入 ⇌」；
点击 SHALL 只切到另一维度，MUST NOT 重置月份 / 年 / 多年周期、
币种、大类 / 小类口径或趋势指标，MUST NOT 写 prefs 持久化
（冷启动 SHALL 回默认支出），并 SHALL 关掉已展开的下钻 sheet。

chip 选中态 SHALL 用 `LedgerColors.ExpenseRed` / `LedgerColors.IncomeGreen`
浅底；`applyReverseColors` 反转开关与全局配色板 MUST NOT 改动。
MUST NOT 使用两枚并列 Tab、蓝底 `StatsHeader`、「分析 / 概览」双 Tab
或 `DropdownMenu`；MUST NOT 新增第二个「分类管理」入口。
左上角「蓝色竖条 + 纯文本大类 / 小类 + 独立半箭头图标」SHALL 保留，
与右上角 chip 是两个独立维度，互不重置。

**理由**：使用者 2026-12-07 真机对照一羽后明确「分类管理在这边用处不大、
使用率低，换成收入和支出切换，默认支出」。第 70 批「不加回右上支出 ⇌」
是当时范围收窄，不是永久禁令；本批由使用者显式提出后翻转。

#### Scenario: 默认支出并一次切到收入

- **GIVEN** 首次打开统计页，当月有支出与收入流水
- **WHEN** 查看分类占比卡
- **THEN** 右上角显示「支出 ⇌」，环中心为「净支出 ¥X」，图例为支出分类
- **AND** 点一次后显示「收入 ⇌」、环中心「净收入 ¥Y」、图例为收入分类且金额为绿色

#### Scenario: 换周期不重置维度

- **GIVEN** 已切到收入维度、大类口径、指定币种
- **WHEN** 切到另一个月份 / 年 / 多年，再切小类口径
- **THEN** 仍停在收入维度、口径与币种不变，饼图按新周期重算
- **AND** 冷启动后回到默认支出

### Requirement: 分类管理入口收归设置页

统计页分类占比卡 SHALL NOT 再提供「分类管理 ›」短跳转；
`StatsScreen` 与 `CategoryShareCard` 的 `onOpenCategories` 参数、
`LedgerApp` 的对应传参 SHALL 删除。分类管理功能 SHALL 继续由
设置页既有「分类管理」一级卡进入，Navigation 路由 `categories` SHALL 保留，
MUST NOT 删路由、MUST NOT 新增入口层级、MUST NOT 改成 ⋮ 菜单项。

**理由**：设置页已有同名一级卡，统计页这条短跳转使用率低且占右上角位置；
删的是重复入口，不是功能。

#### Scenario: 功能不丢

- **GIVEN** 统计页已无「分类管理 ›」
- **WHEN** 从设置 →「分类管理」进入
- **THEN** 两级分类列表 / 新增 / 改名 / 排序 / 归档仍可用，返回后底部仍是 4 个 Tab

---

## REMOVED Requirements

### Requirement: 分类占比卡提供分类管理短跳转

**删除原因**：使用者真机判定该入口使用率低，右上角改作「支出 / 收入」切换；
分类管理功能由设置页一级卡承担，不需要第二个入口。
归档时 SHALL 从 `openspec/specs/reporting-ui/spec.md` 删除本条
及其两个 Scenario，并同步移除 `check_stats_merge.py` 第 10 节标题清单中的
同名条目，MUST NOT 留下「SHALL 提供」与「SHALL NOT 提供」并存的矛盾规格。
