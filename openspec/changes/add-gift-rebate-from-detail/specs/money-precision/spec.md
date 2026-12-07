# Delta for money-precision

## ADDED Requirements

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

---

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
