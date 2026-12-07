# Delta for reporting-ui

## ADDED Requirements

### Requirement: 支出详情页并列第三入口且表单复用现成组件

支出详情页 SHALL 在「报销 / 退款」「中奖返款」旁并列提供第 3 个
`TextButton`「返红包 / 赠送」，三者 SHALL 是独立按钮，
MUST NOT 合并成同一个选择器。入口 SHALL 仅在 `type == EXPENSE` 时可见。

表单 SHALL 是独立全屏页（二级页壳），MUST NOT 用 `AlertDialog` 嵌套模态壳；
账户 MUST 用 `AccountSelectDialog`、收入分类 MUST 用
`CategorySelectDialog`、标签 MUST 用 `TagPickerDialog`、
到账时间 MUST 复用 `DateTimeRow` + `LedgerDatePicker` +
`android.app.TimePickerDialog`、金额 MUST 用 `Cents.fromYuan`。
系统 MUST NOT 出现 `DropdownMenu` 实现的账户或分类选择器，
MUST NOT 另写时间组件或时区逻辑。

表单 SHALL 提供交易对方 / 描述 / 备注 / 标签输入框并默认继承原支出值。
金额 SHALL 填**毛额**，系统 MUST NOT 提供净额输入框。
点击入口 SHALL 保留 `actionRow`、二级态挂 `BackHandler`、
关闭后回详情页 MUST NOT 退回明细列表页或退出 App；
保存成功 SHALL `detailRevision++` 让摘要刷新
（沿用第 150/159 批口径）。

**理由**：第 151 批真机已验证下拉框手感差、缺对方输入框；
第 159 批已修过「时间弹窗在下层」「手势返回退出 App」两处回归。
现成选择器与返回栈契约是既有稳定资产，新入口 MUST NOT 再走样。

#### Scenario: 填完毛额不丢值

- **GIVEN** 返红包页已填 20、到账账户改成储值卡、时间选 12-06 21:00
- **WHEN** 点日期 picker 再点时间 picker
- **THEN** 金额与账户不丢，显示 12-06 21:00，保存生成一条 INCOME

#### Scenario: 手势返回不退出 App

- **GIVEN** 返红包全屏页已打开
- **WHEN** 用系统手势返回
- **THEN** 回到支出详情页（非明细列表页、非桌面）
- **AND** 三个入口仍可再次点击

---

### Requirement: 四类关联记录整行可点跳原流水

详情页 SHALL 提供统一「关联记录」只读区块，覆盖 SETTLEMENT
（`linkedRecordId`）/ 中奖返款 INCOME（`costRecordId`）/
返红包 INCOME（`giftRecordId`）/ 权益抵扣同组两条
（`paymentGroupId`，按 gid 且排除自身）四类。
每条 SHALL 整行 `clickable`、触控区 ≥40dp，点击 SHALL 换当前 `row`
而不新开路由，系统返回 SHALL 回当前详情页。
区块 SHALL 与「退款记录」「中奖返款」「合成三段」并列独立，
MUST NOT 混进 `SettlementSummary` / `PrizeReturnSummary` /
`WalletOffsetSummary`；字号沿用 `bodyLarge`。

原支出详情页 SHALL 另显示「返红包记录」正向摘要，
按时间列出全部关联 INCOME，MUST NOT 套 `LIMIT 1`。

**理由**：使用者真机反馈「报销/退款产生的流水里不展示关联的是哪笔流水，
只有支出的那条流水可以看到有退款记录」。
四类关联是同一缺陷的四个面，统一区块避免四套交互。

#### Scenario: 从退款流水反查

- **GIVEN** 一条 SETTLEMENT 100
- **WHEN** 打开它的详情页
- **THEN** 「关联记录」显示原支出 100 的对方 / 时间 / 账户，整行可点
- **AND** 点入后系统返回回到退款详情页

#### Scenario: 同组两条反查

- **GIVEN** 一笔 200 的混合抵扣（30 权益 + 170 实付）共享 `paymentGroupId`
- **WHEN** 打开任一条详情
- **THEN** 「关联记录」显示同组另一条，MUST NOT 显示自身

---

### Requirement: 关于页案例新增「储值卡返红包怎么记」

`AppFacts.CASE_STUDIES` SHALL 由 5 条增至 6 条，新增标题
「储值卡返红包怎么记」，内容 SHALL 含具体数字
1000 / 200 / 20 / 820 / 1020，以及「详情页」「返红包 / 赠送」
「到账」「时间」「统计」「收入」「结余」等 UI 原词。
案例 SHALL 按 §7.114 用转义 `\n` 拆 6~9 行、每行 ≤28 字，
MUST NOT 承载 `giftRecordId` / `costCents` / 「新增购买力」等设计口径，
MUST NOT 混入 `MECHANISMS` 或 `FAQS`。

关于页四块结构、整行可点、详情页 `bodyLarge` 与
`AppFacts.resolve()` 单一出口 SHALL 零改动。
`AppFactsTest` SHALL 把案例数断言由 5 改为 6 并加短行断言；
`check_about_and_launcher.py` 案例锚点列表 SHALL 追加关键句；
`check_wallet_offset.py` 案例数断言 SHALL 同步 5→6。

**理由**：关于页现有「立减金怎么记」「刷卡金返还怎么记」都在教用
「报销 / 退款」，而储值卡红包恰好方向相反，不补举例极易照抄错；
用一组具体数字比抽象定义好懂（§7.114）。

#### Scenario: 六条案例均可点开

- **GIVEN** 打开关于 → 案例（6 条）
- **WHEN** 逐条整行点击
- **THEN** 均进入 `about-detail` 新页，`bodyLarge` 字号，返回后四块不变

#### Scenario: 旧案例零回归

- **GIVEN** 关于页案例区
- **WHEN** 点前 5 条
- **THEN** 内容逐字不变，仍整行可点
