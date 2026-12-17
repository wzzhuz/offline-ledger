# Delta for reporting-ui

## ADDED Requirements

### Requirement: 账单周期诊断卡提供本期消费净额（第 174 批，简化口径只读）

账单周期某期逐笔页的「金额构成」诊断卡 SHALL 增带一个只读数字
「本期消费净额（含分期摊入）」，其计算公式 SHALL 为
`支出实付 − (收入 INCOME + 退款 SETTLEMENT) + 分期摊入`，
等价于 `¥X − 2×(收入+退款) − 其它`。该数字 SHALL 由 `BillingBreakdown` 的
纯 JVM 只读派生字段 `netConsumptionCents` 提供，MUST NOT 另行在 UI 散算、
MUST NOT 改动 `lines` / `totalCents` / `detailIds` / `build()` 分区判定 /
`BillingGapAttributor` 候选文案。页面 SHALL 标注
「不含上期应还 / 已还 / 利息年费手续费；与银行『本期应还金额』不是同一个量」，
MUST NOT 用「本期应还金额」指代该数字。该数字是展示用的第三个只读量，
MUST NOT 进统计 SQL / `LedgerEngine` 余额算法 / 加密备份 DTO /
`CsvCodec` 16 列 / 全量 CSV 包 / 第 173 批核对 CSV 的表头或 section，
MUST NOT 写 `LedgerPrefs`、MUST NOT 落盘、MUST NOT 自动改账。

**理由**：使用者公式「实际支付 − 退款 + 分期摊入」在「不考虑上期结转 / 已还 / 费用」
前提下成立；`¥X` 把 INCOME / SETTLEMENT 按正数加进去，净额正好把第 172 批
「退款方向：差额约为退款合计 2 倍」候选直接算出来显示，不是新发明口径。
银行那一栏也叫「本期应还金额」（整期结算量），同名不同义是活文档 §7.110 / §7.164
记过的坑，必须显式区分。

#### Scenario: 净额与分解行可互相验算

- **GIVEN** 某期含支出、INCOME 返红包、SETTLEMENT 退款、分期摊入与优惠
- **WHEN** 展开诊断卡
- **THEN** 净额等于 `支出实付 − (收入+退款) + 分期摊入`，亦等于
  `¥X − 2×(收入+退款) − 其它`，且 `¥X` 与分解恒等式校验结果零改动

#### Scenario: 命名与边界说明

- **GIVEN** 诊断卡与「填入银行本期应还额（元）」输入同时出现
- **WHEN** 阅读页面文案
- **THEN** 出现「本期消费净额（含分期摊入）」与
  「不含上期应还 / 已还 / 利息年费手续费」
- **AND** MUST NOT 用「本期应还金额」指代该数字，账本零写入

#### Scenario: 空态与其它类型

- **GIVEN** 空期或含未知非转账类型的防御行
- **WHEN** 计算净额
- **THEN** 空期为 0，`otherCents` 不进净额但仍在表中独立可核对

---

### Requirement: 账单周期诊断卡分解行改为 4 列表格（第 174 批）

「金额构成」诊断卡内的 `BillingBreakdownLine` 列表 SHALL 由连续 `Text` 改为
自绘 4 列表格（项目 / 金额 / 笔数 / 计入），用 `Row` + `Modifier.weight` 实现，
项目名 `maxLines = 2`，金额列 SHALL 沿用 `formatCents` 单一出口（元两位小数）。
诊断行（`countsInTotal = false`）SHALL 以 Neutral 色并在「计入」列标「仅诊断」；
行点击 SHALL 沿用第 172 批 `focusKey` 按 `line.key` 筛对应 id 列表。
恒等式行、台账/币种行、银行应还额输入、Δ 与成因候选、第 173 批导出入口
SHALL 全部保留原位置与行为。系统 MUST NOT 为此引入 DataTable 或任何第三方依赖，
MUST NOT 改动 `LazyColumn(weight(1f))` 结构、路由、公共 `RecordListRowCard`、
24 期历史账单卡片、明细 Tab 与唯一统计口径。

**理由**：第 172 批诊断卡是 `breakdown.lines.forEach { Text(...) }` 一大坨连续文本
+ 若干说明行，不便阅读；Material3 无稳定 DataTable，自绘 `Row` + `weight` 够用，
纯 UI 改动不动任何数据（第 168 批「避免架构腐化」同款取舍）。

#### Scenario: 表格列对齐与诊断行标记

- **GIVEN** 展开含计入行与诊断行的诊断卡
- **WHEN** 看 4 列表格
- **THEN** 每行项目 / 金额 / 笔数 / 计入齐全且列对齐，
  诊断行 Neutral 色并标「仅诊断」，金额与 `¥X` 同款两位小数

#### Scenario: 行点击零回归

- **GIVEN** 表格中某计入行或诊断行含 id
- **WHEN** 点击该行并看「← 返回全部逐笔」
- **THEN** 仍按 `focusKey` 筛出对应 id 列表，返回入口与第 172 批行为一致

#### Scenario: 既有能力零回归

- **GIVEN** 装上新包
- **WHEN** 使用银行应还额输入、Δ 候选、导出本期核对 CSV、24 期卡片与既有三类导出
- **THEN** 全部零回归，导出 CSV 仍是 4 类 section / 固定表头 / `currencyCode` 列
- **AND** 依赖清单零新增，`LazyColumn` 与路由结构一字未动
