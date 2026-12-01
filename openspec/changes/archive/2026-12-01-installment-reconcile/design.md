# 设计：分期对账是「改显示」，不是「改账」

## 1. 恒等式

设全额记账后信用卡余额 `B`（负数），计划 p 的每期金额 `c`、总期数 `n`、
首期月 `m0`，当前月 `m`：

```
已出期数 e = clamp(monthsBetween(m0, m) + 1, 0, n)
未到期 U(p) = (n - e) × c        （settled 时为 0）
本期对账 = B + Σ U(p)
```

真机例子：B = -1380，c = 200，n = 5，e = 1 → U = 800 → 对账 = -580（等于银行账单）。
还完当期账单后 B = -800；下月 e = 2 → U = 600 → 对账 = -200。
逐期还款让 B 少负，时间推进让 U 同步减少，差值恒等于当期应还。

## 2. 为什么不动余额 / 统计

`LedgerEngine.netWorth = SUM(accounts.balance WHERE includeInTotal)`，
`account.balanceCents` 是唯一进净资产的通道。全额 EXPENSE 让净资产一次性
正确体现负债；还款 TRANSFER 的 `from -amount / to +amount` 让净资产恒定。
若改余额字段去凑银行账单，净资产就错了；若逐期 EXPENSE，还清时累计 -1380，
方向反了。

因此第二行**只读、不写流水、不进统计与预算**。建立月支出仍是那笔 1380，
全局统计口径零回归。「每月摊 200」的视图需要新增「只进统计不改余额」的流水类型，
本批不做。

## 3. 被否决方案

| 方案 | 否决理由 |
|---|---|
| 逐期 EXPENSE 200 | 净资产每月再减 200，还清时累计 -1380，轨迹反向 |
| 一次性全额 + 勾「不计入」 | 净资产对但全局支出 / 预算 12 个月都查不到这笔 |
| 双账户（信用卡 + 分期待出账） | 每期两步 TRANSFER，复杂；用户明确「太复杂了」 |
| 虚拟账本 / 标签装未到期 | 不在 `SUM(accounts.balance)` 里，净资产虚高 |
| 周期规则 | `RecurringRuleEntity` 无总期数，第 6 个月仍生成 EXPENSE，重复减净资产 |
| 新建真负债账户 | 以「余额字段必须等于账单」为隐含前提，实际只需多显示一行 |

礼金与分期的分界：人情债不一定用现金还，不进净资产 → 视图够用；
信用卡分期是法律负债 → 必须全额确认净资产。但两者都**不需要**搬数据进容器。

## 4. 存储与备份（1B）

- 计划 `InstallmentCodec` 控制字符分隔，存 `LedgerPrefs.installmentPlansRaw`。
- `BackupPayload.installmentPlans: List<BackupInstallmentPlan> = emptyList()`，
  全部字段带默认值 → v1~v5 旧备份缺键解析为空列表。
- `BackupSchema.CURRENT = 6`、`MIN_SUPPORTED = 1`。
- `LedgerRepository.exportSnapshot()` 把计划写进快照；`importBackup()` 在
  `db.withTransaction` 块末尾（FK 校验 + `rebuildAllBalancesInternal()` 通过之后）
  整体写回 prefs。卸载重装 → 恢复加密备份 → 分期计划原样回来，无需重录。
- Hilt 新增 `provideLedgerPrefs` 绑定，否则重现第 91 批 MissingBinding。

## 5. 3B 差额

`feeOrTailCents = amountCents - perPeriodCents × totalPeriods`，可正可负，
只作展示。MUST NOT 复用 `RecordEntity.feeCents`：`ExtraAmountRules.validate`
写死手续费只归 TRANSFER，支出挂不上；也不为本需求改 `ExtraAmountRules`。

## 6. 边界

- 计划只在新建 EXPENSE 时创建；编辑态 `isEditing = true` 不重复建计划。
- 分期区块校验：每期金额 > 0、期数 2~60；参数非法 MUST 在写流水之前拦住。
- 「标记结清」把 `settled = true`，未到期归零；不做自动结清，避免误判提前还款。
- `formatCents` 是隐藏金额唯一出口，两行 MUST 同步遮蔽。
- 严格不混算：计划自带 `currencyCode`，显示按 `accountId` 对齐，不跨账户累加。
- CSV 不含计划（用户已确认 CSV 不作备份主力）；仅加密备份往返。

## 7. 真机待验（留 `[ ]`）

- [ ] 建立月资产页显示 -1380 / -580 两行
- [ ] 逐月还款后对账金额等于银行账单，无需手算
- [ ] 5 期走完或标记结清后两数归零
- [ ] 隐藏金额开关同时遮蔽两行
- [ ] 导出加密备份 → 卸载重装 → 恢复，分期计划无需重设
- [ ] 月度支出 / 预算仍按一次性 EXPENSE 计入，无逐期摊薄
