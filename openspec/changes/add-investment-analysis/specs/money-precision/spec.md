# Delta for money-precision（add-investment-analysis）

## ADDED Requirements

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
