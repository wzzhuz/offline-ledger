# Delta for reporting-ui

## ADDED Requirements

### Requirement: 返款入口并列且表单 MUST 复用现成组件

支出详情页 SHALL 提供与「报销 / 退款」**并列**的「中奖返款」入口，
两者 MUST 是两个独立 `TextButton`，MUST NOT 合并成同一个选择器。
入口 SHALL 仅在 `type == EXPENSE` 且尚无返款流水时可见。

返款表单 SHALL 是独立全屏页（二级页壳），MUST NOT 用 `AlertDialog`；
账户 MUST 用 `AccountSelectDialog`、收入分类 MUST 用 `CategorySelectDialog`、
标签 MUST 用 `TagPickerDialog`、到账时间 MUST 复用 `DateTimeRow`、
金额 MUST 用 `Cents.fromYuan`。
系统 MUST NOT 出现以 `DropdownMenu` 实现的账户或分类选择器。

表单 SHALL 提供交易对方 / 描述 / 备注 / 标签输入框并默认继承原支出值。
到账金额 SHALL 填**毛额**；系统 MUST NOT 提供净额输入框。

**理由**：v0.2.125 用 `DropdownMenu` 自糊选择器、缺字段，真机验证难用。
上一批 `tasks.md` 4.3 / 4.4 其实已写明要复用现成组件，是**实现偏离了 spec**；
本批把这两条升级为机器可检契约，避免再次口头约定、落码走样。
字段多，`AlertDialog` 塞不下且与选择器嵌套，会重演第 147 批「模态壳不嵌套」的坑。

#### Scenario: 两个入口并列

- **GIVEN** 打开一笔尚无返款的支出详情
- **WHEN** 看详情页底部操作区
- **THEN** 同时出现「报销 / 退款」与「中奖返款」两个并列按钮，文案各自独立

#### Scenario: 选择器是现成组件

- **GIVEN** 打开「中奖返款」页
- **WHEN** 点账户或分类
- **THEN** 弹出既有底部 sheet 选择器（含搜索 / 归档角标），MUST NOT 是下拉菜单

#### Scenario: 字段预填且可改

- **GIVEN** 原支出带对方「体彩 3201 网点」与标签「彩票」
- **WHEN** 打开返款页
- **THEN** 对方与标签已预填，改后按改后值落库，原支出不变

---

### Requirement: 关于页举例随新流程改写

`AppFacts.MECHANISMS` SHALL 提供「中奖返款怎么记」条目，用具体数字讲清
「先记一笔支出 → 中奖了进详情点入口 → 没中奖不用管」，并保留
「中奖 10 零收入 / 中奖 5 记支出 5」两个边界。
举例 MUST 拆 6~8 行短句、每行 ≤28 字，MUST NOT 承载 `deduction`、
四列、快照等设计口径。

**理由**：关于页是使用者自查入口，流程变了文案不跟着变会误导。

#### Scenario: 举例与 UI 逐词对齐

- **GIVEN** 打开设置 → 关于 → 机制速查
- **WHEN** 展开「中奖返款怎么记」
- **THEN** 文案描述的路径与真机「记一笔 → 详情页并列入口」一致

## REMOVED Requirements

### Requirement: 记一笔新增「本金回收」入口（第 149 批）

移除原因：一次性双录页被整体推翻。记一笔原页面 MUST 保持零改动，
不再有「本金回收」按钮；记账配置二级页也不再有该卡。
`CostRecoveryScreen` 与 `cost-recovery` 路由一并删除。
