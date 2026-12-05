# 技术设计（第 147 批）

## 1 现状与根因

| 位置 | 现状 |
|---|---|
| `LedgerRepository.recordSettlement` | 3 参数；`toAccountId = original.fromAccountId` 写死；`fromAccountId = null` |
| `RecordDao` | 有 `settlementTotalFor(id)` 累计、**没有**按 `linkedRecordId` 列明细的 query |
| `DetailViewModel` | 有 `remainingSettlement` / `settle(id, cents)`，无摘要组装 |
| `DetailScreen` | 退款 `AlertDialog` 只有金额输入框 + 错误行 |
| `RecordDetailPage` | 只读详情页按 type 渲染基本字段，**不读** `linkedRecordId` |
| 主 spec 571 条 | 白纸黑字「`toAccountId = 原支出账户`」 |

主 spec 646 条写死「SETTLEMENT SHALL 复制原支出流水币种」。若允许任意到账账户，
选到跨币种账户会与这条打架 → 本批**不改 646 条**，改为「只列同币种账户 + Repository 二次校验」。

## 2 改动点

### 2.1 Repository（单事务内校验）

```
targetAccountId = toAccountId ?: original.fromAccountId ?: return null
targetAccount  = accountDao.byId(targetAccountId) ?: return null
if (targetAccount.currencyCode != original.currencyCode) return null
...
toAccountId = targetAccountId
```

仍然 `withResolvedRoot → insert → rebuildAllBalancesInternal`，
`db.withTransaction` 与末尾重算一行未动。跨币种、账户不存在、累计超额全部
`return@withTransaction null`，账本不变。

### 2.2 DAO（零改表）

新增 `SettlementLinkRow(id, amountCents, timestamp, toAccountName, toAccountLast4)`
与 `settlementLinksFor(originalId)`：`WHERE type='SETTLEMENT' AND linkedRecordId=:originalId`
`ORDER BY timestamp DESC, id DESC`，LEFT JOIN accounts 取 `name` / `cardLast4`。
与 `settlementTotalFor` 同口径（不过滤 `excludeFromStats`）。

### 2.3 ViewModel

`SettlementSummary(rows, settledCents, remainingCents)` 由
`settlementSummary(id)` 一次组装；`settle` 增加 `toAccountId: Long? = null`。
累计取 `rows.sumOf`，剩余 = 原支出 − 累计 `coerceAtLeast(0L)`，与既有
`remainingSettlement` 同结果但不再两条独立 SQL 各算一次。

### 2.4 UI（模态壳不嵌套模态壳）

- `DetailScreen` 顶层新增 `settleToAccountId` 与 `showSettleAccountPicker` 两个 state。
  金额 state 本来就在 composable 顶层，所以「关 AlertDialog → 开 sheet → 选完重开」
  不会丢已输入的 470.00。
- 账户候选：`accounts.filter { !isArchived && currencyCode == 原支出账户币种 }`；
  原账户查不到币种时不过滤，Repository 仍兜底。
- `AccountSelectDialog` 是第 83 批定的唯一通用出口，MUST NOT 写第二份账户下拉。
  最初实现把 `ModalBottomSheet` 直接叠在 `AlertDialog` 里，两层 window 抢焦点、
  键盘收不掉，故改为「关 → 开 → 重开」。
- 详情页用 `produceState(null, target.id, refreshTick)` 取摘要，
  `refreshTick` 变化触发重查，确认退款后重新打开详情即见最新累计。
- `RecordDetailPage` 新增可选参数 `settlementSummary`（带默认值，其它调用点零改动）。

## 3 关键约束

- 默认仍原路：不点「更改」时行为与 v0.2.122 完全一致。
- 取消 / 关闭 / 确认成功都要清空 `settleToAccountId` 与 `showSettleAccountPicker`，
  否则下一笔退款会沿用上一笔账户。
- 跨币种拒绝 MUST 在事务内，错误文案合并进既有「报销失败」一行，不新增弹窗。
- 零改表、零 Migration、零备份格式变化、零新增依赖与权限。
- 静态断言锁「Repository 允许传入到账账户」而非锁旧字面量——第 141 批归档时
  登记的「活跃期 vs 归档期语义相反」同类坑，第一版断言正是锁死了
  `toAccountId = original.fromAccountId` 造出自撞，已翻转。

## 4 被否决方案

| 方案 | 原因 |
|---|---|
| 保持写死到账账户、只补关联视图 | 用户场景（退到微信零钱）仍要补一笔 TRANSFER |
| 允许任意币种账户、currencyCode 跟随新账户 | 要翻转主 spec 646 条，且「复制原支出币种」是统计口径的一部分 |
| 退款弹窗整体改底部 sheet | 现成 AlertDialog + 金额键盘已稳定，改动面大 |
| 把 `AccountSelectDialog` 嵌进 AlertDialog | 两层模态抢焦点，真机键盘收不掉 |
| 顺手修「原支出排除 / SETTLEMENT 计入」口径打架 | 范围扩散，Q5 明确本批登记不修 |

## 5 已知遗留（登记，不修）

- 生成的 SETTLEMENT 仍 `excludeFromStats = false`；原支出勾「不计入收支」时两边口径不一致。
- 到账账户若原支出账户已归档：候选列表不含它，但 `settleToAccountId` 仍指向它，
  Repository 允许（归档账户仍可收款），显示会走「—」。低频边界，本批不处理。
