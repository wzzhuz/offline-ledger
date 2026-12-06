# Delta for ledger-transactions

## ADDED Requirements

### Requirement: 权益钱包优先抵扣且同笔支付组独立成列

系统 SHALL 新增 `recordWalletOffset` 写方法，支持从「充值 / 储值卡」
（PREPAID）权益账户优先抵扣一笔 EXPENSE：

- `walletUsed = min(权益账户当前余额, 账单原价)`，权益账户 MUST NOT 透支
- `walletUsed == 原价`（100% 抵扣）：SHALL 只插 **1 条** `EXPENSE`，
  `amountCents = 原价`，`fromAccountId = 权益账户`
- 否则：SHALL 插 **2 条** `EXPENSE`，权益条 `walletUsed`、实付条
  `原价 − walletUsed`，分别挂权益账户与实付账户
- 两条 SHALL 共享新增列 `paymentGroupId`（UUID 字符串）、同一时间、
  分类、对方、描述、备注与标签；同事务、失败全回滚、末尾重算余额

`paymentGroupId` SHALL 是独立新列，MUST NOT 复用 `linkedRecordId`
（SETTLEMENT → 被冲减原支出）或 `costRecordId`（返款 INCOME → 成本支出）。
账户 SHALL 校验存在、未归档、与实付账户同币种。
本批 `AppDatabase.version` SHALL 14→15；按项目稳定版前既定口径
**不注册 Migration**（实施期核查修正），覆盖安装需卸载重装再导入备份。

**理由**：使用者明确「立减金充足时 100% 优先、最后一笔才混合」，
且「返的立减金是我们的钱，换了个账户」。一个字段两种方向相反的关联
会让详情页「退款记录」与「中奖返款摘要」串台（第 150 批教训）。

#### Scenario: 100% 抵扣

- **GIVEN** 立减金账户余额 1000，一笔消费原价 200
- **WHEN** 选「用立减金抵扣」并保存
- **THEN** 只插 1 条 EXPENSE 200 挂立减金账户，余额变 800
- **AND** 信用卡账户无新增流水，与银行存款侧零流水一致

#### Scenario: 最后一笔混合

- **GIVEN** 立减金账户余额 30，一笔消费原价 200
- **WHEN** 选「用立减金抵扣」并保存
- **THEN** 插 2 条 EXPENSE：30 挂立减金、170 挂信用卡，共享 `paymentGroupId`
- **AND** 银行 `−170` 与信用卡账户逐笔对齐，立减金余额归 0

#### Scenario: 余额为 0 或跨币种

- **GIVEN** 权益账户余额为 0、已归档或与实付账户币种不同
- **WHEN** 发起抵扣
- **THEN** 明确拒绝、账本不变、MUST NOT 生成透支流水

---

### Requirement: 账户分别逐笔对账

信用卡 / 银行类账户 SHALL 与银行流水逐笔一致；权益账户 SHALL 与
支付宝立减金明细逐笔一致。MUST NOT 要求两类账户流水条数相等 ——
100% 权益抵扣时银行侧本就没有流水，账本也不在该账户生成记录。

**理由**：第 150 批彩票场景是「两个真实银行账户逐笔相等」，
本批一个账户是账本内部权益账户，强行凑条数会凭空造流水。

#### Scenario: 车险全流程

- **GIVEN** 车险信用卡支出 5000，返立减金 1000
- **WHEN** 用既有「报销 / 退款」入口填 1000、到账改选立减金账户
- **THEN** 信用卡明细仅 `−5000` 一条、立减金账户 `+1000` 一条
- **AND** 统计车险开销 4000（第 148 批退款净额口径）
