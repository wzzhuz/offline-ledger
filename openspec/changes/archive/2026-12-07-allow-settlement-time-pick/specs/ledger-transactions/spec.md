# Delta for ledger-transactions

## ADDED Requirements

### Requirement: 报销 / 退款流水时间 MUST 可由调用方指定

`SETTLEMENT` 流水的 `timestamp` / `localDate` / `yearMonth` SHALL 由
调用方传入的 `atEpochMilli` 派生，MUST NOT 固定为写入时刻。
`DetailViewModel.settle()` SHALL 暴露 `atEpochMilli` 参数（默认当前时刻，
保持既有调用兼容），退款对话框 SHALL 显式传入使用者选中的日期与时间。
既有校验 SHALL 零改动：累计退款 ≤ 原支出 `amountCents`、
到账账户与原支出同币种、`linkedRecordId` 指向原支出、
继承原支出 `excludeFromStats`、金额恒正 Long 分、单事务末尾重算余额。

**理由**：信用卡刷卡金返还等场景在银行账单里是带确切时分的独立流水，
写死当前时刻会让账本明细与银行逐笔对不上；`recordSettlement` 早已支持
任意时间，只是 UI 层没接出来，属真 bug 而非新口径。

#### Scenario: 选历史时间对齐银行流水

- **GIVEN** 一笔消费 18 元，银行 2026-12-01 12:14 有一条 `-¥0.18` 刷卡金返还
- **WHEN** 进该支出详情页点「报销 / 退款」填 0.18、日期时间选 12-01 12:14
- **THEN** 生成 SETTLEMENT 的 `timestamp` / `localDate` 与 12-01 12:14 一致
- **AND** 明细页显示该时间，统计支出 `18 − 0.18 = 17.82`

#### Scenario: 跨月归集按到账月

- **GIVEN** 原支出在 11 月、退款实际发生在 12 月
- **WHEN** 退款时间选 12 月某日
- **THEN** 退款按 12 月归集，与第 148 批「退款发生月体现」口径一致
- **AND** 累计口径仍为净支出 17.82

#### Scenario: 既有限额校验不被放宽

- **GIVEN** 原支出 100、已退 100
- **WHEN** 再填任意时间发起退款
- **THEN** Repository 返回 null、账本不变、不新增流水

## MODIFIED Requirements

### Requirement: 报销 / 退款净额展示（第 148 批）

统计支出 SHALL 继续按 `SettlementNet` 以退款净额展示，
收入不增加，结余与净资产自洽。本批**只增时间可选**，
`SettlementNet`、既有 6 条收支聚合 SQL、3+3 条 SETTLEMENT 聚合 SQL、
`StatRules.SQL_STAT_RELEVANT`、`CostNet` SHALL 全部零改动。

**理由**：时间字段只影响归集与明细展示，MUST NOT 借机改统计公式。

#### Scenario: 净额零回归

- **GIVEN** 垫付 100、报销到账 60、退款时间选任意历史时刻
- **WHEN** 查看统计页
- **THEN** 支出 40 / 收入不变 / 结余 −40，与第 148 批逐字一致

---

## 第 159 批真机修复修订（v0.2.136）

`recordSettlement` 的 `atEpochMilli` 写库路径零改动；
本批只修 UI 层「时间选不了」与「返回栈」两处回归，
时间参数 MUST 仍由调用方显式传入且真正落库，MUST NOT 借修复退回
`System.currentTimeMillis()`。详见 `reporting-ui` delta 的同名章节。
