# 技术设计（第 150 批）

## 1 现状核查（本地 `offline-ledger` HEAD `acb5bdc`）

- 四列已落地：`RecordEntity` / `TrashEntryEntity` / `BackupRecord` /
  `LedgerMappers` / `FullCsvCodec` / `FullCsvPlanner` 全链路带
  `costCents / costRecordId / costCategoryId / costRootCategoryId`；DB version 14。
- `CostRecoveryScreen.kt` 用 `DropdownMenu` 自糊账户 / 分类，缺对方 / 描述 /
  备注 / 标签；`LedgerApp` 有 `cost-recovery` 路由；`RecordEditorDialog`
  与 `SettingsPages` 各有一个入口。
- `insertNetIncomeWithCost` 同事务写两条，成本支出硬编码
  `excludeFromStats = true` —— **没中奖时统计丢失 10 元**，是必须修的 bug。
- `RecordDetailPage` 已有「报销 / 退款」`onSettle` 与第 147 批退款摘要；
  `DetailScreen` 用 `AlertDialog` + `AccountSelectDialog` 互斥模态壳。
- 现成组件：`AccountSelectDialog`（`ui/components/AccountSelectSheet.kt`）、
  `CategorySelectDialog`（`ui/components/CategorySelectSheet.kt`）、
  `TagPickerDialog`、`DateTimeRow`、`Cents.fromYuan`。

## 2 数据库架构：保留四列，把定义写清楚（回答使用者第 4 点）

**结论：零改表、零新增列、零新增 RecordType，DB version 保持 14。**
推翻的是交互层，数据层不动 —— 但不等于「可以省事收敛字段」。

| 字段 | 所在行 | 定义（唯一语义） | 约束 |
|---|---|---|---|
| `costCents` | 返款 INCOME | 关联成本支出的金额**快照** | 恒正 Long 分；MUST 可 > `amountCents` |
| `costRecordId` | 返款 INCOME | 指向成本 EXPENSE 的 id，用于溯源与跳详情 | **仅溯源，MUST NOT 参与金额运算** |
| `costCategoryId` / `costRootCategoryId` | 返款 INCOME | 成本支出的分类快照，净支出按它归类 | 快照，不随原支出后续编辑而变 |
| `linkedRecordId` | SETTLEMENT | 指向**被冲减**的原支出 | 返款 INCOME MUST 保持 `null` |

**为什么 MUST NOT 复用 `linkedRecordId`**：SETTLEMENT 是「银行退了一笔钱、
冲减原支出」，方向是支出侧抵扣；返款 INCOME 是「银行入了一笔钱、
关联原成本」，方向是收入侧。两者语义相反。若复用，统计层要靠
`type` 二次分派猜方向，删除 / 恢复 / 备份重建都容易串味。这正是上一版
`design.md` 第 2 节已经论证过的结论，本批继续遵守。

**为什么用快照而不是 JOIN 原支出**：
1. 顶层与分类维度的净结果都能单表 `SUM` 派生，零 JOIN；
2. 原支出被删进回收站后，返款流水仍自洽；
3. 银行流水已发生，历史金额不随用户后来编辑原支出而变 —— 原支出被编辑 /
   删除 MUST NOT 回写返款四列。

**成本支出口径修正（本批核心 bug fix）**：成本 EXPENSE 就是记一笔原页面
写出的普通支出，`excludeFromStats` 由用户在该页决定（默认 `false`）。
App MUST NOT 硬编码 `true`。因此它正常进入 `totalExpense` 与分类聚合，
统计公式必须相应调整（见第 4 节）。

**v0.2.125 遗留数据**：附一条幂等修复，覆盖安装启动时执行：

```sql
UPDATE records SET excludeFromStats = 0
WHERE type = 'EXPENSE' AND excludeFromStats = 1
  AND id IN (SELECT costRecordId FROM records
             WHERE type = 'INCOME' AND costRecordId IS NOT NULL)
```

只碰「确实被返款关联过的成本支出」，不误伤用户主动排除的其它流水；
重复执行零变化。使用者刚看到新包、大概率无旧数据，有也安全。

## 3 写路径

删除 `insertNetIncomeWithCost`，新增：

```kotlin
suspend fun recordPrizeReturn(
    originalId: Long,
    incomeCents: Long,            // 到账毛额，如 30.00
    toAccountId: Long,
    atEpochMilli: Long,
    incomeCategoryId: Long?,
    counterparty: String,         // 默认继承原支出，可改
    description: String,
    note: String,
    tagNames: List<String>
): Long? = db.withTransaction { ... }
```

- 单事务插**恰好一条** `INCOME`，末尾 `rebuildAllBalancesInternal()`。
- 校验：原支出存在且 `type == EXPENSE`、到账 > 0、到账账户存在、
  到账账户币种 == 原支出币种；`incomeCents` 无上界（中奖可远大于成本）。
- 任一校验失败整体回滚、账本零变化。
- 四列由原支出自动带出：`costCents = original.amountCents`、
  `costRecordId = originalId`、`costCategoryId = original.categoryId`、
  `costRootCategoryId = original.rootCategoryId`。
- `linkedRecordId = null`；MUST NOT 生成 SETTLEMENT / TRANSFER / 第三条流水。
- `setRecordTags` 绑定可改后的标签，与既有写入同一事务口径。
- 同一原支出只允许一条返款：新 DAO `prizeReturnFor(originalId)` 查
  `costRecordId = :originalId AND type='INCOME'`，已存在则 UI 提示并跳查看。
- 登记进 `check_transaction_annotations.py` 的 `WRITE_METHODS`。

## 4 统计公式修正（成本已进毛支出，MUST NOT 重复减）

**旧（v0.2.125）**：成本被排除 → `totalExpense` 不含 10，所以结余要
再减一次 `costCents` 才对；没中奖时 `totalExpense = 0`，统计 0/0/0（错）。

**新（v0.2.126）**：成本已在 `totalExpense` 里，两笔流水都进了账，
`SettlementNet.balance(totalIncome, totalExpense, settleTotal)` **天然就是
正确结余**，MUST NOT 再减成本。推导一个统一量：

```
deduction(gross, cost) = min(gross, cost)   // 中奖款先冲抵掉的本金
```

- `incomeDisplay  = totalIncome − deduction(gross, cost)`
- `expenseDisplay = netExpenseBase − deduction(gross, cost)`
- `balance       = SettlementNet.balance(totalIncome, totalExpense, settleTotal)`
  （删除 `CostNet.balance`，不再减成本）

恒等式 `incomeDisplay − expenseDisplay == balance`（无退款时）逐场景验证：

| 场景 | totalIncome | totalExpense | deduction | 收入 | 支出 | 结余 |
|---|---|---|---|---|---|---|
| 没中奖 | 0 | 10 | 0 | 0 | 10 | −10 |
| 中奖 30 | 30 | 10 | 10 | 20 | 0 | +20 |
| 中奖 10 | 10 | 10 | 10 | 0 | 0 | 0 |
| 中奖 5 | 5 | 10 | 5 | 0 | 5 | −5 |

`CostNet` 收敛为 `netIncome` / `netExpense` / `deduction` / `incomeDisplay` /
`expenseDisplay` 五个纯 JVM 函数；`SettlementNet` 与既有 6 条收支聚合 SQL、
3+3 条 SETTLEMENT 聚合 SQL、`StatRules` 零改动。

**分类维度必须同步**（否则成本支出会在饼图里重复计一次）：
`CostCategoryRow` 已返回 `grossCents`（到账毛额）与 `costCents`（成本毛额），
按成本分类归集后：

```
slice(cat) = (grossExpense(cat) − settlement(cat) − deduction(cat)).coerceAtLeast(0)
deduction(cat) = Σ min(grossCents, costCents)   按 costCategoryId 分组
```

> **公式勘误（实施时修正）**：proposal / 初版 design 曾写成
> `+ netExpense(cat)`，那会把中奖 5 / 成本 10 算成 10（正确是 5）。
> 因为成本支出**已经**在 `grossExpense(cat)` 里，「减得不够」留下的
> 余数本身就是净亏损，MUST NOT 再加一次 `netExpense`。
> 实现里把成本抵扣与退款抵扣合并成一张表交给 `ChartData.netSlices`
> 从毛支出里扣，语义与顶层 `expenseDisplay` 完全一致。

因为 `costCents` 是成本支出的金额快照、`costCategoryId` 是它的分类，
`deduction(cat)` 恰好等于「该分类下被返款覆盖掉的那部分成本支出」，
**无需 JOIN 反查成本 EXPENSE** —— 这是四列快照设计的直接收益。

预算 `BudgetScope.ROOT / CATEGORY` 的 spent、日均、排行分母、
顶部大数字按 `expenseDisplay`（钳制 >= 0）；**趋势日线 / 月线 / 年线
MUST 用不钳制的 `expensePoint`**，沿用第 148 批 `netPoint` 口径 ——
跨月时 t2 月支出点位为负表示净退回，累计才恒等于「到账 − 成本」，
净结余线也才能显示 +到账。MUST NOT 留一处旧口径。
（CI 实测：`cross month cumulative` 单测曾因钳制失败，据此修正。）

## 5 交互层

- `RecordDetailPage` 增 `onPrizeReturn: (() -> Unit)?`，与 `onSettle` **并列**
  两个 `TextButton`；仅 `type == EXPENSE && 无返款` 时可见。
- 详情页增「中奖返款」摘要（到账毛额 / 其中本金 / 净结果），与第 147 批
  「退款记录」区块并列但独立，MUST NOT 混进 `SettlementSummary`。
- 返款用**独立全屏页** `PrizeReturnScreen`（`SettingsPageTopBar` 二级页壳），
  不用 `AlertDialog`：字段多，`AlertDialog` 塞不下且嵌套选择器会重演第 147 批
  「模态壳不嵌套」的坑。
- 组件白名单（MUST 全部复用，静态契约逐项锁）：
  `AccountSelectDialog` / `CategorySelectDialog` / `TagPickerDialog` /
  `DateTimeRow` / `OutlinedTextField` / `Cents.fromYuan`。
  **MUST NOT 出现 `DropdownMenu` 作为账户或分类选择器。**
- 对方 / 描述 / 备注 / 标签用原支出值预填，可改；`onSaved` 后回明细并刷新。
- 删除：`CostRecoveryScreen.kt`、`cost-recovery` 路由、记一笔按钮、
  记账配置卡、AppFacts 旧条目文案改写（条目名也改成「中奖返款怎么记」）。

## 6 备份 / CSV

四列已在 v0.2.125 落地，`BackupRecord` / `LedgerMappers` /
`FullCsvCodec` / `FullCsvPlanner` / 删除恢复映射**零改动**。
本批只补一个回归单测：带四列的返款流水经备份重建后关联与净结果不丢。

## 7 静态契约

`check_cost_recovery.py` → 改名 `check_prize_return.py`（旧名对应被推翻的
页面概念，留着会混淆），断言整体翻转：

- 正面：并列入口、独立页、`AccountSelectDialog(` / `CategorySelectDialog(` /
  `TagPickerDialog(` / `DateTimeRow(`、对方/描述/备注字段、`recordPrizeReturn`、
  `linkedRecordId` 不出现在写方法、`deduction(`、四列仍在、双 workflow 挂载
- 反面：**MUST NOT 有** `CostRecoveryScreen` / `cost-recovery` 路由 /
  `DropdownMenu` / `insertNetIncomeWithCost` / `excludeFromStats = true` 在写方法 /
  `CostNet.balance` / 旧边界 `require(incomeCents >= costCents)`
- `check_archive_state.py` 白名单加 `add-prize-return-from-detail`

## 8 版本与装包

- `defaultVersionName` → `0.2.126`，`version_contract.EXPECTED_VERSION` 同步；
  其余 29 个脚本零硬编码版本号的口径不变。
- **零改表 → 可直接覆盖安装**，与历次 debug 包同签名。
  Release body 撤掉 v0.2.125 那句「必须卸载重装」，改为「本批零改表，
  可直接覆盖安装；装前仍建议导出备份」。
- 双 workflow 静态检查 + 单测 + Debug + lintVital 全绿后手动触发 release，
  打 `v0.2.126` tag、传坚果云 `/my-apps/offline-ledger-releases/`。

## 9 考虑过的其他方案

| 方案 | 为何否决 |
|---|---|
| 保留双录页、只把下拉换成现成选择器 | 没中奖仍要双录；成本仍被硬编码排除，统计 bug 还在 |
| 用 `RecordEditorDialog` 编辑态承载返款 | 编辑态语义是「改现有流水」，不知道成本关联；预填逻辑会污染记一笔原页面 |
| 返款用 `AlertDialog`（照抄报销/退款） | 字段多塞不下；与选择器嵌套，重演第 147 批模态坑 |
| 复用 `linkedRecordId` 收敛四列 | 使用者第 4 点否决；SETTLEMENT 与返款方向相反，统计要猜 type |
| 只存 `costRecordId`、金额实时 JOIN | 原支出删进回收站后关联断裂；跨月 / 分类聚合要 JOIN，口径更难守 |
| 填净额 20 而非毛额 30 | 账户余额 +20 对不上银行 A 账 +30；使用者第 1 点选毛额 |
| 单独入账 `SETTLEMENT` 冲减 | 银行没有退款流水，A 账会凭空多 +10 |

## 10 已知遗留（登记，不修）

- 返款 INCOME 的详情页暂不显示「可跳成本支出」入口，四列已够溯源，
  留到使用者真机提了再做。
- `excludeFromStats = true` 的成本支出（用户主动排除）不参与净结果抵扣，
  与第 148 批 SETTLEMENT 继承原支出口径一致；暂不展开组合场景。
