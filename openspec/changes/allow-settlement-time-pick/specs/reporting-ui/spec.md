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

---

## 第 159 批真机修复修订（v0.2.136）

使用者真机发现两处回归，均为实现偏离、不是新功能，随本批修正：

1. **时间弹窗在下层、选不了时间**：时间 picker 分支在重组里立即执行
   `showSettleTimePicker = false`，使 `AlertDialog` 当帧重新出现，
   盖住随后同步 `.show()` 的 `android.app.TimePickerDialog`。
   改为 `LaunchedEffect(Unit)` 只 show 一次、平台 dialog 的
   `setOnDismissListener` 里才复位；日期 picker 是 Compose
   `DatePickerDialog`，本身不受影响。
2. **点入口回到列表页 / 系统手势返回退出 App**：两个入口都执行了
   `actionRow = null`，详情页让位回列表、且详情页自带的 `BackHandler`
   随之消失；中奖返款是普通全屏 Composable（非路由、非 Dialog），
   没有任何返回消费者，系统 back 直接收掉 Activity。

现行口径（与上方 Requirement 冲突时以本节为准）：

- 点「报销 / 退款」/「中奖返款」SHALL **保留 `actionRow`**，
  详情页留在底层，弹窗 / 全屏页盖在其上；关闭后回到详情页，
  MUST NOT 退回明细列表页。
- `prizeReturnRow != null` 与 `settleTarget != null` 两个二级态 SHALL
  各自挂 `BackHandler`；系统手势返回 MUST 先关这一层，
  MUST NOT 退出 App。退款态的 BackHandler 在 picker 展开时
  SHALL 只关 picker，未展开时才关整个弹窗。
- 退款成功 / 返款保存 SHALL `detailRevision++`，三个摘要
  `produceState` 的 key MUST 含 `detailRevision`，否则保留详情页后
  「已退累计 / 剩余可报」不会刷新。
- 退款弹窗的关闭 SHALL 走单一出口 `closeSettle()`，
  系统返回 / 取消 / 保存成功共用，MUST NOT 再有第二份清理代码。

`check_settlement_time.py` 正面锁上述锚点、反面主动拦
「分支里立即复位 state」与「两个入口仍置 `actionRow = null`」。
