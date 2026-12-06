# Delta for reporting-ui

## ADDED Requirements

### Requirement: 退款对话框提供日期与时间选择

原支出详情页的「报销 / 退款」`AlertDialog` SHALL 在「到账账户」下方
提供 `DateTimeRow`，可分别选日期与时刻，默认当前时刻、可点「今天」复位。
实现 SHALL 复用 `PrizeReturnScreen` 现成的 `DateTimeRow` /
`LedgerDatePicker` / `TimePickerDialog` 与时区换算（`LedgerClock.zoneId`），
MUST NOT 另写一套时间组件或时区逻辑，MUST NOT 使用下拉框。

账户选择器与日期 / 时间 picker SHALL 与 `AlertDialog` **互斥**：
任一 picker 展开时先收起对话框、选完再重开；
`settleAmount` / `settleToAccountId` / `settleTimestamp` SHALL 置于顶层
composable state，切换时 MUST NOT 丢失。沿用第 147 批「模态壳不嵌套」口径。

**理由**：中奖返款页已验证过这套组合；退款是 `AlertDialog`，
不按互斥壳处理会出现嵌套模态壳、金额丢失或点区失效。

#### Scenario: 选完时间金额不丢

- **GIVEN** 退款对话框已填 0.18、到账账户已改成另一张卡
- **WHEN** 点日期 picker 选 12-01、再点时间 picker 选 12:14
- **THEN** 对话框重开后金额仍 0.18、到账账户仍是那张卡
- **AND** 显示 12-01 12:14

#### Scenario: 不嵌套模态壳

- **GIVEN** 退款对话框展开
- **WHEN** 点日期或时间
- **THEN** 先收起 `AlertDialog` 再展示单个 picker，MUST NOT 同时存在两层 dialog

---

### Requirement: 关于页案例新增「刷卡金返还怎么记」

`AppFacts.CASE_STUDIES` SHALL 由 3 条增至 4 条，新增标题
「刷卡金返还怎么记」，内容 SHALL 含具体数字 18 / 0.18 / 17.82、
「应还款直接少了」「报销 / 退款」「到账」「明细」「统计」等 UI 原词。
案例 SHALL 按 §7.114 用转义 `\n` 拆 6~9 行、每行 ≤28 字，
MUST NOT 承载设计口径（阈值 / 字段名 / 快照），
MUST NOT 混入 `MECHANISMS` 或 `FAQS`。
关于页四块结构、整行可点、详情页 `bodyLarge` 与 `AppFacts.resolve()`
单一出口 SHALL 零改动。

**理由**：使用者真机确认「应还款直接减少」，这类小额多次返还
容易被误当成「只是额度未入账」而记错；案例把事实前提写清，
与「中奖返款」「报销 / 退款」两条形成可区分的三种返还场景。

#### Scenario: 案例整行可点进新页

- **GIVEN** 打开关于 → 案例
- **WHEN** 点「刷卡金返还怎么记」整行
- **THEN** 进入 `about-detail` 新页，正文 7 行短句、`bodyLarge` 字号
- **AND** 返回后四块标题不变

#### Scenario: 旧案例零回归

- **GIVEN** 关于页案例区
- **WHEN** 点「中奖返款怎么记」「报销 / 退款怎么记」「余额调整怎么用」
- **THEN** 三条仍逐字可点开，内容零改动
