# 金额精度与净资产 Specification

## Purpose

定义金额表示、账户余额符号与净资产计算。这是全应用最容易算错钱的部分，也是「资产状况可见」这一核心诉求的数值基础。

---

## Requirements

### Requirement: 金额以整数分存储

系统 SHALL 以 `Long` 存储所有金额字段，单位为「分」（1 元 = 100 分）。Entity、Domain Model、备份 DTO 一律如此。`BigDecimal` MAY 仅用于 UI 展示与用户输入字符串的格式化转换。系统 MUST NOT 让 `Float` / `Double` 参与任何金额运算或存储。

#### Scenario: 输入分币金额

- **GIVEN** 用户在记一笔输入「0.01」
- **WHEN** 系统解析并落库
- **THEN** 该记录 `amount` 为 `1`
- **AND** 明细显示「0.01」

#### Scenario: 输入含小数的计算结果

- **GIVEN** 用户用内置计算器算「0.1 + 0.2」并记账
- **WHEN** 系统保存该笔
- **THEN** 落库金额为 `30`（0.30 元）
- **AND** 不出现 0.30000000000000004 之类浮点尾差

**理由**：整数分从根上消灭舍入类「1 分钱尾差」。剩余尾差只可能来自真实业务（手续费、漏记、汇率），交由 reconciliation 模块处理，不再混入数值精度问题。

---

### Requirement: 账户余额统一带符号

系统 SHALL 用带符号的 `balance` 表示所有账户：资产账户通常非负，负债账户欠款为负（欠款 500 元存为 `-50000`）。所有余额变动 MUST 统一写成 `balance += delta`，MUST NOT 按 `ASSET` / `LIABILITY` 分支反向处理。

#### Scenario: 信用卡消费

- **GIVEN** 信用卡账户 `balance = -50000`，用户记一笔 30 元支出
- **WHEN** 事务提交
- **THEN** `balance` 变为 `-53000`
- **AND** 净资产相应减少 3000 分

#### Scenario: 信用卡还款

- **GIVEN** 用户从储蓄卡向信用卡转账 500 元
- **WHEN** 事务提交
- **THEN** 储蓄卡 `-50000`、信用卡 `balance` 归零
- **AND** 净资产在转账前后不变

**理由**：统一带符号后，消费、还款、转账共用一套 `+delta` 逻辑，分支越少越不容易漏。v1 曾同时写「欠款存负数」和「净资产 = 总资产 − 总负债」，两者语义冲突，会凭空虚高净资产。

---

### Requirement: 净资产为余额求和

系统 SHALL 以 `净资产 = SUM(balance WHERE includeInTotal = 1)` 计算净资产。系统 MUST NOT 使用「总资产 − 总负债」作为计算式。

#### Scenario: 资产与负债并存

- **GIVEN** 资产账户合计 1000000 分，信用卡余额 -50000 分
- **WHEN** 打开资产页
- **THEN** 净资产显示 9500.00 元
- **AND** 不得显示 10500.00 元

**理由**：负债余额本身已是负数，再减一次等于取负。公式只保留一条，消除实现时的歧义。

---

### Requirement: 负债总额仅作展示

系统 MAY 以 `ABS(SUM(balance WHERE type = LIABILITY))` 展示「总负债」，但该展示值 MUST NOT 参与任何计算。可用额度 SHALL 按 `creditLimit + balance` 计算。

#### Scenario: 负债展示

- **GIVEN** 信用卡欠款 500 元、额度 20000 元
- **WHEN** 查看资产页与账户详情
- **THEN** 总负债显示 500.00 元、可用额度显示 195.00 元
- **AND** 净资产计算仍使用 -50000 分

**理由**：把「给人看的数」和「参与计算的数」分开，避免展示层的绝对值污染计算层。

---

### Requirement: Cents 基础类型

系统 SHALL 提供 `@JvmInline value class Cents(val value: Long)` 作为所有金额的
基础类型，并 SHALL 允许负值（用于账户余额与校准差额）。
输入解析 SHALL 使用 `BigDecimal.setScale(2, RoundingMode.HALF_UP)` 与
`longValueExact()`，MUST NOT 使用 `toLong()` 静默截断。

#### Scenario: 输入分币金额

- **GIVEN** 用户输入字符串 `"0.01"`
- **WHEN** 调用 `Cents.fromYuan("0.01")`
- **THEN** 返回 `Cents(1)`
- **AND** `toYuanString()` 返回 `"0.01"`

#### Scenario: 超出 Long 范围的输入

- **GIVEN** 用户输入一个超出 `Long` 范围的巨额字符串
- **WHEN** 调用 `Cents.fromYuan(...)`
- **THEN** 抛出明确的异常
- **AND** 不静默截断为一个错误的小金额

**理由**：`Float` / `Double` 参与金额会产生 0.30000000000000004 这类尾差，
而整数分从根上消灭舍入类「1 分钱差额」。用 `longValueExact()` 是为了
让溢出显式失败，而不是把错误藏进一个看起来正常的数字。

---

### Requirement: 本地日期与年月冗余列

系统 SHALL 提供由 `timestamp` 派生 `localDate`(YYYYMMDD) 与 `yearMonth`(YYYYMM)
的统一函数，并 SHALL 固定使用 `ZoneId.of("Asia/Hong_Kong")`。
系统 MUST NOT 在 SQL 中对 `timestamp` 做函数运算来分组。

#### Scenario: UTC 与本地跨月

- **GIVEN** 时间戳 `2025-12-31T16:00:00Z`（即香港时间 2026-01-01 00:00）
- **WHEN** 调用派生函数
- **THEN** 返回 `localDate = 20260101`、`yearMonth = 202601`
- **AND** 该流水归入 2026 年 1 月而非 2025 年 12 月

**理由**：`reporting-ui` spec 要求冗余本地日期列以避免索引失效与时区串月。
把时区与派生逻辑收敛到一个函数，各页面才不会各写一套。

### Requirement: 净变动统一为 from 减 to 加

流水对账户的净变动 SHALL 统一计算为：
`fromAccountId → -amountCents`、`toAccountId → +amountCents`。
系统 MUST NOT 按 `EXPENSE` / `INCOME` / `TRANSFER` 或
`ASSET` / `LIABILITY` 分支反向处理。

#### Scenario: 信用卡消费与还款

- **GIVEN** 信用卡 `balanceCents = -50000`，储蓄卡 `balanceCents = 100000`
- **WHEN** 记一笔 30 元信用卡支出，再从储蓄卡向信用卡转账 500 元
- **THEN** 消费后信用卡为 `-53000`
- **AND** 还款后信用卡归零、储蓄卡为 `50000`、净资产前后只减少 3000 分

**理由**：统一 `+delta` 语义让消费、还款、转账共用一套逻辑，分支越少越不容易漏。

---

### Requirement: 净资产取 includeInTotal 余额求和

`LedgerEngine.netWorth()` SHALL 返回
`SUM(balanceCents WHERE includeInTotal = 1)`，
MUST NOT 使用「总资产 − 总负债」或按账户类型分别求和再相减。

#### Scenario: 排除不计入统计的账户

- **GIVEN** 资产账户 1000000 分、信用卡 -50000 分、另有一个
  `includeInTotal = false` 的账户 200000 分
- **WHEN** 计算净资产
- **THEN** 返回 950000 分
- **AND** 被排除账户不影响结果

**理由**：负债余额本身已是负数，再减一次等于取负，会凭空虚高净资产。

### Requirement: 净资产看板落地且不靠减法倒推

资产页 SHALL 以 `SUM(balanceCents WHERE includeInTotal = 1)` 展示净资产，
SHALL 分别展示总资产 `SUM(balance WHERE includeInTotal AND type = ASSET)` 与
总负债 `ABS(SUM(balance WHERE includeInTotal AND type = LIABILITY))`。
总负债 SHALL 明确标注「仅展示，不参与计算」。
系统 MUST NOT 用「总资产 − 总负债」反推净资产。

#### Scenario: 资产与负债并存

- **GIVEN** 资产账户 10000 分、信用卡 −500 分
- **WHEN** 打开资产页
- **THEN** 净资产显示 95.00 元
- **AND** 不得显示 105.00 元

#### Scenario: 排除账户不污染展示值

- **GIVEN** 另有一个 `includeInTotal = false` 的账户 20000 分
- **WHEN** 打开资产页
- **THEN** 净资产仍为 95.00 元
- **AND** 总资产 / 总负债也不含该账户

**理由**：「净资产 = SUM(balance)」与「总资产 − 总负债」在带符号余额下
只差一个负号，却是最容易算错钱的一处；三个数各自独立由 SQL 聚合，
并在单测里用排除账户证明净资产不是减法倒推出来的。

---

### Requirement: 信用账户可用额度按额加负余额计算

信用负债账户 SHALL 展示 `可用额度 = creditLimitCents + balanceCents`
（`balanceCents` 欠款为负），MUST NOT 写成 `creditLimitCents − balanceCents`。
无额度的账户 SHALL 不展示该项。

#### Scenario: 欠款 500 元、额度 20000 元

- **GIVEN** 信用卡 `creditLimitCents = 2000000`、`balanceCents = −50000`
- **WHEN** 查看账户卡
- **THEN** 可用额度显示 195.00 元
- **AND** 不显示 205.00 元

#### Scenario: 无额度

- **GIVEN** 一个 `creditLimitCents = null` 的负债账户
- **WHEN** 查看账户卡
- **THEN** 不显示可用额度行

**理由**：余额本就带符号，再减一次等于把欠款当成可用余额，凭空虚高。

### Requirement: 图表展示金额仍由整数分换算且浮点不回写

统计页所有金额的**存储、求和、比较、差额** SHALL 保持 `Long` 分，
`BigDecimal` MAY 仅用于展示格式化。系统 MAY 用 `Float` 做
「金额比例 → Canvas 绘制角度 / 归一化坐标」的几何换算，
但该结果 SHALL 只进 `DrawScope`，MUST NOT 回写任何金额、
MUST NOT 参与统计或余额计算。合计差额 SHALL 以分为单位展示。

#### Scenario: 扇区角度换算

- **GIVEN** 三个分类支出分别为 1000 / 2000 / 3000 分
- **WHEN** 计算扇区角度
- **THEN** 三个 sweepAngle 之和为 360°
- **AND** 三个金额的和仍由 `Long` 累加、不经过浮点

#### Scenario: 合计差额展示

- **GIVEN** 一级合计与总支出相差 100 分
- **WHEN** 显示警告条
- **THEN** 文案为「差额 100 分」
- **AND** 不用浮点元值做比较

**理由**：把「绝对禁止浮点数」的边界写清楚，避免后来者
误以为金额铁律被 Canvas 破了，或反过来用 Float 去累加金额。

### Requirement: 币种是标签不参与金额运算

`currencyCode` SHALL 是 ISO 4217 字符串标签，
`amountCents` SHALL 始终为 `Long` 分。
系统 MUST NOT 把不同币种的 `amountCents` 直接相加，
MUST NOT 在金额运算中引入汇率或浮点换算。

#### Scenario: 两币种流水并存

- **GIVEN** HKD 支出 3850 分与 CNY 支出 2000 分
- **WHEN** 分别查看两个币种的统计
- **THEN** 各自返回 3850 与 2000，不出现 5850 这个跨币种和
- **AND** 金额全程为 Long 分

**理由**：严格不混算是 6c-1 的核心口径；
一个虚假精确的折算总数比按币种分组列小计更糟。

### Requirement: CSV 金额只在展示层换算且币种列被忽略

CSV 导出的金额 SHALL 由 `Long` 分经 `BigDecimal` 换算成「元」两位小数；
导入 SHALL 由 `Cents.fromYuan` 把字符串转回 `Long` 分。
系统 MUST NOT 让 `Float` / `Double` 参与金额运算或解析。
导入文件的 `currencyCode` 列 SHALL 被忽略，
流水币种 MUST 从关联账户继承，
MUST NOT 因文件里的币种值与账户不一致而污染账本。

#### Scenario: 两位小数往返

- **GIVEN** 一笔 3850 分的 HKD 支出
- **WHEN** 导出再导入
- **THEN** CSV 中为 `38.50`，解析回 3850 分
- **AND** 全程无浮点参与

#### Scenario: 文件币种写错

- **GIVEN** 一行导入数据账户为 HKD 账户但 `currencyCode` 列写 CNY
- **WHEN** 导入
- **THEN** 流水币种为 HKD（继承账户）
- **AND** 不产生跨币种流水

**理由**：金额铁律不因新增明文格式破例；
币种是账户属性，外部文件不该有权改写，
否则一行笔误就能让统计口径错好几个月。

### Requirement: 默认币种与默认时区按使用者所在地

新装应用的默认币种 SHALL 为 `CNY`，默认时区 SHALL 为 `Asia/Shanghai`。
默认币种 SHALL 可在设置页修改且只影响新建账户。
历史 spec 与备份兼容测试中出现的 `HKD` / `Asia/Hong_Kong`
SHALL 只作为多币种测试示例或历史默认值，MUST NOT 被当作现行默认。

#### Scenario: 全新安装

- **GIVEN** 设备在中国大陆、全新安装
- **WHEN** 查看四个预置账户
- **THEN** 币种均为 CNY
- **AND** `LedgerClock.zoneId` 为 `Asia/Shanghai`

#### Scenario: 日期分组不变

- **GIVEN** 时间戳 `2025-12-31T16:00:00Z`
- **WHEN** 派生本地日期
- **THEN** 仍是 `20260101` / `202601`（两地同为 UTC+8、均无夏令时）

**理由**：v2 设计期按「用户在香港」的错误假设写死 HKD / Asia/Hong_Kong；
使用者实际在江苏南京。改时区只修语义，不动任何已录日期。

---

### Requirement: 图表刻度仅为展示换算
竖轴刻度 SHALL 由 `ChartData.yAxisLabels` 用 `BigDecimal` 把整数分格式化为元字符串，
MUST NOT 回写任何金额、MUST NOT 参与统计求和、MUST NOT 引入浮点金额运算。

**理由**：图表加数值刻度后仍要守住「金额存储与比较一律 Long 分」的铁律。

#### Scenario: 刻度不回写
- **GIVEN** 最大支出 100000 分
- **WHEN** 生成竖轴刻度
- **THEN** 返回 5 个元字符串且账本金额一分不变


---
## 第 141 批归档补入（2026-12-04）

> 本节由 17 个活跃 change 的 delta 归档合入。**主 spec 原有的 Requirement 全部保留、零覆盖**：同名条目普遍含更晚批次的修订段落，
> 用 delta 整块替换会把旧正文写回去。以下仅补入「主 spec 既无同名标题、正文特征句也未出现」的原创需求。
> 每条标注来源 change；完整 delta 原文见 `openspec/changes/archive/2026-12-04-<change>/specs/`。

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 附加金额沿用整数分且不引入浮点
`discountCents` / `feeCents` SHALL 为 `Long` 分（可空），
与 `amountCents` 同一精度体系。系统 MUST NOT 让 `Float` / `Double`
参与附加金额的存储、求和、比较或校验；原价推导 SHALL 为整数加法。
CSV 导出 SHALL 由 `Long` 分经 `BigDecimal` 换算成元两位小数，
导入 SHALL 经 `Cents.fromYuan` 转回分。

#### Scenario: 分币优惠

- **GIVEN** 优惠 0.30 元
- **WHEN** 落库并导出 CSV
- **THEN** `discountCents=30`、CSV 为 `0.30`，往返不产生尾差

#### Scenario: 原价不带第二真相源

- **WHEN** 编辑一条带优惠的流水
- **THEN** 原价输入框由 `amount + discount` 推导回填
- **AND** 保存时只写 `amountCents` 与 `discountCents`，MUST NOT 写原价列


#### Scenario: 优惠大于实付不产生第二真相源（第 129 批）

- **GIVEN** 实付 5.00、优惠 10.00
- **WHEN** 保存并回读
- **THEN** `amountCents=500`、`discountCents=1000` 两列各自独立，
  账单金额 1500 由整数加法推导，MUST NOT 落第三列
- **AND** 所有求和仍只取 `amountCents`，优惠不参与统计

---


## 第 149 批历史留痕（已由第 150 批推翻，不作当前行为）

> `add-net-income-with-cost` 的一次性双录页、成本支出 `excludeFromStats = true`、
> `CostNet.balance` 减成本、v0.2.125 卸载重装、`check_cost_recovery.py` 均已作废，
> 详见 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`。
> 仍有效的只有数据层：四列快照、DB version 14、备份与全量 CSV 四列兼容，
> 这些已由第 150 批下述正式 Requirement 继承并重新定义。

## 第 150 批归档合并：中奖返款（add-prize-return-from-detail）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`。

### Requirement: 净结果由 deduction 单一量派生且结余不再减成本

系统 SHALL 定义纯 JVM 单一真相：

```
deduction(gross, cost) = min(gross, cost)   // 中奖款先冲抵掉的本金
incomeDisplay  = totalIncome − deduction(costIncomeGross, costCents)
expenseDisplay = netExpenseBase − deduction(costIncomeGross, costCents)
balance        = SettlementNet.balance(totalIncome, totalExpense, settleTotal)
```

其中 `netExpenseBase` SHALL 已包含成本支出（本批成本支出是普通支出，
正常进入 `totalExpense`）。系统 MUST NOT 再对结余减一次 `costCents`
—— 那会把同一笔成本扣两遍。系统 MUST NOT 使用
`(totalIncome − costCents).coerceAtLeast(0)` 之类的写法，
那会把账本里其它普通收入一起吃掉。

`SettlementNet`、既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL
与 `StatRules` SHALL 零改动。账户余额真相源 SHALL 仍是 `SUM(amountCents)`。

**理由**：v0.2.125 因成本被排除而在结余里额外减成本；本批成本已进毛支出，
两笔流水都入账，`SettlementNet.balance` 天然就是正确现金流。把抵扣收敛成
`min(到账, 成本)` 后，收入与支出展示值对称、可单测、不会口径漂移。

#### Scenario: 四场景恒等式

- **GIVEN** 无退款、无其它收入
- **WHEN** 依次输入「没中奖」「中奖 30」「中奖 10」「中奖 5」（成本均 10）
- **THEN** 收入 / 支出 / 结余依次为 `0/10/−10`、`20/0/+20`、`0/0/0`、`0/5/−5`
- **AND** 每个场景都满足 `incomeDisplay − expenseDisplay == balance`

#### Scenario: 普通收入不被净亏损吃掉

- **GIVEN** 另有普通收入 100.00，同时存在成本 10.00 / 中奖 5.00
- **WHEN** 计算展示值
- **THEN** 收入 100.00 / 支出 5.00 / 结余 95.00，MUST NOT 算成收入 95.00

#### Scenario: 跨月累计等于到账减成本

- **GIVEN** t1 月只有成本支出 10.00，t2 月才中奖 30.00
- **WHEN** 按「全部」区间统计
- **THEN** 净结果 +20.00，MUST NOT 因为跨月而把 t1 的 10.00 重复计为支出

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：结余等于第 148 批结余减成本（第 149 批留痕）。

---

## 第 154/155/156 批归档合并（截图 OCR 能力，主线封存）

> 本批完整 OCR 实现已存分支 `archive/screenshot-ocr-full`；
> 以下为 **main 封存后的现行契约**，不是完整 OCR 的现行行为。


### Requirement: 主线封存不引入任何 OCR 金额路径且整数分口径零改动

金额恒正 Long 分、`ExtraAmountRules` 整数分算术与
`TextIntakeInspector` 解析 SHALL 零改动。主线不打包 OCR 实现，
MUST NOT 为 OCR 新增金额正则、MUST NOT 放宽 `MONEY_LINE`、
MUST NOT 用浮点运算、MUST NOT 猜值补齐 OCR 候选。
启用能力时识别结果仍 SHALL 只到预填草稿、金额由人在数字键盘确认。

**理由**：封存不降低「账要算得准」；OCR 金额差错率（小数点 / 负号丢失）
是当初定「仅草稿」的核心依据，接口保留时护栏 MUST NOT 退化。

#### Scenario: 封存态金额链路

- **GIVEN** 主线封存版分享一张截图或一段文本
- **WHEN** 走金额解析
- **THEN** 整数分口径与 v0.2.130 逐字一致，无 OCR 专用分支


---

## 第 157/158/161 批归档合并

> 归档日期 2026-12-07。第 157 批（退款可指定时间 + 刷卡金返还案例）、
> 第 158 批（权益钱包优先抵扣 + 立减金案例，改表 14→15）、
> 第 161 批（分类占比卡收支切换，零改表）的 delta 已逐条合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 修订留痕见
> `openspec/changes/archive/2026-12-07-*`。同名 MODIFIED 已在上方整块替换；
> REMOVED「分类占比卡提供分类管理短跳转」已从 reporting-ui 删除。

### Requirement: 权益抵扣按原价计支出且净资产自洽

权益抵扣生成的所有 `EXPENSE` 金额 SHALL 之和 = **账单原价**，
MUST NOT 按「实付金额」记账，MUST NOT 复用 `ExtraAmountRules` 的
「优惠」字段（其语义是 `amountCents = 实付`、优惠只推导原价）。
`amountCents` SHALL 恒正 Long 分，MUST NOT 用浮点，
MUST NOT 为权益抵扣新增金额正则或第二套金额列。

**理由**：1000 的返还已在车险那笔通过 SETTLEMENT 把统计支出从 5000
冲到 4000；花掉权益是真实开销，若再按实付记，1000 会被减两次，
且权益账户少减的那部分会让净资产与统计结余漂移。

#### Scenario: 三步恒等式

- **GIVEN** 车险支出 5000 → 返立减金 1000 → 一笔 100% 权益抵扣消费 200
- **WHEN** 依次按既有「报销 / 退款」与新入口记账
- **THEN** 统计支出 = 5000 − 1000 + 200 = 4200
- **AND** 账户余额和 = 信用卡 −5000 + 立减金 800 = −4200
- **AND** 统计结余 −4200 等于净资产，误差 0 分

#### Scenario: 与优惠字段不混用

- **GIVEN** 一笔用了权益抵扣的消费
- **WHEN** 查看 `discountCents`
- **THEN** 为 null，MUST NOT 把立减金金额写进「优惠」列

---

### Requirement: 收支切换的金额展示仍由整数分换算

分类占比卡在支出 / 收入两个维度间切换时，环中心、图例金额、百分比、
指示线标注与合计一致性警告 SHALL 全部由 `Long` 整数分换算，
MUST NOT 引入 `Float` / `Double` 参与金额计算，
MUST NOT 因切换维度改写 `amountCents` 或任何流水字段。
收入侧中心 SHALL 直接取既有 `CostNet.incomeDisplay(...)` 的 `Long` 结果，
收入切片 SHALL 按 `ChartData.netSlices` 钳制 `>= 0`，
支出侧 SHALL 继续走 `CostNet.expenseDisplay(SettlementNet.netExpense(...))`；
两个维度 SHALL 各跑一次 `ChartData.checkTotals(roots, children, total)`，
MUST NOT 把两套合计相加、相减或跨维度取分母。
`SettlementNet` / `CostNet` / `ExtraAmountRules` MUST NOT 改动。

**理由**：三条铁律里「账要算得准」要求全局唯一统计口径；
新增收入维度是**新增一份只读展示**，不是新增一套金额算法，
否则「切一下收入，账本数字变了」是最危险的回归。

#### Scenario: 切换不改写金额

- **GIVEN** 当月支出 169.00、收入 800.00
- **WHEN** 在支出 / 收入维度之间来回切换 3 次
- **THEN** 中心分别为 169.00 与 800.00，逐次一致，流水 `amountCents` 零变化
- **AND** 两套 `checkTotals` 都不报「合计不一致」

#### Scenario: 收入抵扣钳制不出负数

- **GIVEN** 某收入分类 `income(cat) = 500` 分、`deduction(cat) = 800` 分
- **WHEN** 生成收入切片
- **THEN** 该分类不绘制扇区，MUST NOT 出现 −300 分环段
- **AND** 其余分类百分比按中心合计重算

---

---

## 第 163/164 批归档合并

> 归档日期 2026-12-07。第 163 批（储值卡返红包 `giftRecordId` 独立成列 +
> 四类关联反向展示 + 关于页第 6 条案例，改表 15→16）、
> 第 164 批（真机回归修正：编辑派生流水不再抹掉 8 列关联，
> 零改表）的 delta 已逐条合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / 实施期勘误见
> `openspec/changes/archive/2026-12-07-add-gift-rebate-from-detail/`。
>
> **版本留痕按批次**：第 163 批首版 `v0.2.139`（改表 15→16，装前导出、
> 卸载重装再导入）；第 164 批 `v0.2.140`（零改表，从 `v0.2.139`
> 可直接覆盖安装）。两条版本 Requirement 原样保留作历史快照，
> **现行版本与安装口径**以 `scripts/version_contract.py` 与
> `.github/workflows/release.yml` 单一真相为准。
> 真机 `v0.2.139` 8 项 / `v0.2.140` 8 项按使用者「可以归档」做
> **组级确认**回填，非逐条点验（同第 140/150/151 批口径）。

### Requirement: 返红包作为新增购买力计入收入且支出侧不冲减

返红包生成的 `INCOME` SHALL 按 `amountCents` 全额计入收入，
既有的 `EXPENSE` 原支出 SHALL 按 `amountCents` 全额计入支出，
`SettlementNet.netExpense` / `SettlementNet.balance` /
`CostNet.incomeDisplay` / 6 条收支聚合 SQL / `StatRules.SQL_STAT_RELEVANT`
SHALL 全部零改动。系统 MUST NOT 为返红包新增抵扣表、展示层减法、
JOIN 或第二套金额列。

恒等式 SHALL 成立（`SettlementNet` / `CostNet` 等价算法）：
`统计支出 = Σ EXPENSE`、`收入 = Σ INCOME`、
`结余 = 收入 − 支出`、`结余 = 净资产变动`、误差 0 分。

**理由**：红包是商家额外送的购买力（净资产 +20），不是「这笔油少花了 20」。
用 SETTLEMENT 会把 200 冲成 180，卡花完时统计支出变 1000 而非 1020；
勾「不计入收支」或走「余额调整」则账户 +20 但报表不认，
结余与净资产差 20，违反唯一统计口径。

#### Scenario: 卡花完后的三个数

- **GIVEN** 充值 1000（转账）、加油 200、红包 20、后续加油 820
- **WHEN** 查看统计页
- **THEN** 支出 1020 / 收入 20 / 结余 −1000
- **AND** 账户余额和 −1000 等于结余，误差 0 分

#### Scenario: 分类占比不重复抵扣

- **GIVEN** 两笔加油支出 200 与 820 归同一分类，另有返红包 INCOME 20
- **WHEN** 查看分类占比（支出维度）
- **THEN** 该分类显示 1020，MUST NOT 显示 1000 或 1040

### Requirement: 返红包 INCOME 的 costCents MUST 恒为 null

`recordGiftRebate` 写出的 INCOME SHALL 令 `costCents = null`，
从而 `RecordDao.costTotalsForCurrency` 的
`WHERE type='INCOME' AND costCents IS NOT NULL` 不会把它纳入
`CostNet.deduction`；原支出 200 一分不减。
`ExtraAmountRules` 的「优惠」字段语义（`amountCents` = 实付、
优惠只推导原价）SHALL 零改动，且 MUST NOT 被用于表达红包金额。

**理由**：中奖返款 INCOME 带 `costCents` 快照，
`deduction = min(到账毛额, 成本)` 会从收入侧与支出侧各减一次；
红包若也写 `costCents`，200 会被二次冲减，1020 又变回 1000。

#### Scenario: 不进中奖返款抵扣

- **GIVEN** 一笔消费 18 元的中奖返款 0.18 与一笔加油红包 20 同月
- **WHEN** 查看收入维度统计
- **THEN** 收入侧只按中奖返款的 `deduction` 抵扣一次，
      红包 20 全额计入收入，MUST NOT 被 `CostNet` 减掉

#### Scenario: 优惠字段不混用

- **GIVEN** 一条返红包 INCOME
- **WHEN** 查看 `discountCents` 与 `costCents`
- **THEN** 均为 null，MUST NOT 把 20 写进「优惠」列

---

## 第 199 批归档合并（投资分析层，DB 21→22）

### Requirement: 分析层金额恒正分制与派生收益口径
分析表内所有金额字段 SHALL 为恒正 `Long` 分（`remainingCents` / `buyAmountCents` /
`clearAmountCents` / `feeCents` / `markValueCents`）；
`knotGain`、`realizedGain`、`unrealizedGain`、`stockGainTotal`、`impliedCash` 及三种年化收益率
SHALL 只派生、MUST NOT 落库列，可正可负。
`knotGain(T) = remainingCents − netIn(T)`；`realizedGain = clearAmountCents − buyAmountCents − feeCents`；
`unrealizedGain = markValueCents − buyAmountCents − feeCents`；
`impliedCash = remainingCents − Σ未清仓市值`。

#### Scenario: 负收益派生
- **GIVEN** 买入 10000000 分、清仓 9200000 分、手续费 0
- **WHEN** 查看派生收益
- **THEN** 显示 −8000.00，两表内无任何负金额列，主账本余额不变

#### Scenario: 隐含现金诊断
- **GIVEN** 打结点剩余 5000000 分、未清仓市值合计 4200000 分
- **WHEN** 计算隐含现金
- **THEN** 显示 8000.00（800000 分）；若为负或超 `netIn(T)` 则给诊断提示，不写库

**理由**：沿用 `InvestmentGain` / `SettlementNet` / `CostNet`「展示层派生、单一真相」先例；
金额恒正 `Long` 分是项目编码约定，派生量落列会制造第二真相源。

---

### Requirement: 年化比率计算边界
收益率 / 年化计算 MAY 使用 `Double` 或 `BigDecimal` 求比率与迭代，
但 MUST NOT 参与任何金额运算、MUST NOT 参与余额与统计聚合、MUST NOT 落库。
简化单利年化 SHALL 为 `(收益 / 投入) × 365 / 持有天数`，且 MUST 与第 198 批
`INVESTMENT_LOT` 组卡「简化年化（首笔买入至末笔取回）」同名同公式同标注；
CAGR 为 `(终值/初值)^(365/天数) − 1`；XIRR 按现金流序列折现和为零求解，
分母 ≤ 0、天数 ≤ 0、初值或终值 ≤ 0、迭代不收敛时 SHALL 标「不适用」而不猜值。

#### Scenario: 同名同公式
- **GIVEN** 与第 198 批组卡相同的一组投入 / 到账 / 起止日期
- **WHEN** 分别计算组卡简化年化与分析层简化年化
- **THEN** 两者数值与标注文案逐字一致

#### Scenario: 比率不进金额链
- **GIVEN** 任何年化计算过程
- **WHEN** 检查写入路径与聚合 SQL
- **THEN** 无 `Double` 金额、`SUM(balance)` 与 12 条既有聚合 SQL 不含分析层比率

**理由**：使用者要「多种计算方式」，但口径差异不能渗进账本真相源；同名同公式防同屏两个数。

---

### Requirement: netIn 只读汇总归户口径
`netIn(T)` SHALL 为「截止打结点时刻、该证券账户累计转入 − 累计转出」的只读汇总，
按账户侧 JOIN 归户（沿用 `investmentGainByAccount` 已验证写法），
只认已落库主流水（含 `TRANSFER` 与 `INVESTMENT` 两侧实际搬运），
MUST NOT 读分析表、MUST NOT 读 `trash`、MUST NOT 修改 `StatRules.SQL_STAT_RELEVANT` 或
`aggregateAccountDeltas`；结果为 `Long` 分，同一验证会话内只算一次。

#### Scenario: 双侧搬运归户
- **GIVEN** 资金账户→证券账户转入 10000000 分与证券账户→资金账户转出 2000000 分，均在 T 之前
- **WHEN** 计算 `netIn(T)`
- **THEN** 结果为 8000000 分，活期卡侧金额 MUST NOT 被归进证券账户

#### Scenario: 只读不改账
- **GIVEN** 任一次交叉验证或年化计算
- **WHEN** 检查 `ledger-transactions` / `category-stats` 与余额算法两处实现
- **THEN** 两者零改动，`principalCents` 与成本池结果不受影响

**理由**：使用者明确「证券账户转入和转出流水已有」；重建一份现金流会破坏「银行 N 笔 = 账本 N 笔」对账便利，
并违反全局唯一统计口径。
