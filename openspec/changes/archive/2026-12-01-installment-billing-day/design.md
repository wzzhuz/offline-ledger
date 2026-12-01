# 设计：从「按月粗算」改成「按出账日」

## 1. 真机反例

11/14 消费 1380（分期 5×200 + 其他消费 380），银行每月 5 日出账，首期分期出现在 **12/5**。

v0.2.82 用 `elapsedPeriods = clamp(monthsBetween(首期月, 当前月) + 1, 0, n)`，
首期月取消费所在月 202611 → 11 月就算已出 1 期 → 未到期只 800 → 对账 -580，
但 11 月账单只有 -380。**差整整一期 200**。

## 2. 新算法（纯 JVM）

```
第 k 期出账日 = clampDay(addMonths(firstYearMonth, k-1), billingDayOfMonth)
已出期数 = count(k where 出账日 <= 今天的 localDate)
未到期 = (总期数 - 已出期数) × 每期金额
本期对账 = 账户余额 + Σ 未到期
```

- `billingDayOfMonth` 限 1~28，避开 2 月 clamp 歧义；短月份仍按该月最后一天。
- `firstYearMonth` 留空时按「消费日 > 账单日 → 次月，否则当月」推断；用户可填 YYYYMM 覆盖。
  消费日恰为账单日按当月计，可手动改。
- 结清视为全部已出，未到期归零。
- 严格不混算：计划按 `accountId` 分组，`currentLocalDate` 走 `LedgerClock`（Asia/Shanghai）。

验证：11/14 → 已出 0，未到期 1000 → 对账 -380 ✅；12/5 → 已出 1，未到期 800 → -580 ✅；
出账后还清当期 → 余额 -800 + 800 = 0 ✅；下期 1/5 → 已出 2 → -200 ✅。

## 3. 编辑态三路保存

`recordId` 是计划唯一关联键，MUST NOT 用计划 id 去找编辑目标。

| 分支 | 动作 |
|---|---|
| 新建 + 分期开启 | insertRecord → 追加一条计划 |
| 编辑 + 分期开启 | 命中则 `copy()` 原地更新（保留 id / createdAt / settled），没命中才新建 |
| 编辑 + 关开关 / 改成非 EXPENSE / 改账户 | `filterNot { recordId == editingId }`，或同步 accountId |

金额改动 MUST 同步 `amountCents` 与 `feeOrTailCents`；改账户 MUST 同步 `accountId` / `currencyCode`。
参数校验 MUST 在写流水之前完成，避免「流水已写、计划非法」的半截状态。

## 4. 2A：分期与优惠 / 标签 / 模板同构，收进 chip + sheet

主表单里整块分期区块删掉，改成支出态键盘上方第 6 枚「分期」chip，
点一下弹 `BottomPickerSheet`（复用 3A 的 scrim 分区与点空白关闭）。
理由：低频项和优惠 / 备注 / 标签 / 模板是同一类，入口形态 SHOULD 一致；
平铺或折叠在滚动表单里都会占内容区、挤压首屏。

**枚数与顺序**（`EntryChipBar` 用 `when` 三分支，收支 / 收入 / 转账互不干扰）：

| 类型 | 枚数 | 顺序 | 权重 |
|---|---|---|---|
| 支出 | 6 | 账户 → 备注 → 优惠 → **分期** → 标签 → 模板 | 1.8 / 1.4 / 1.1 / 0.9 / 0.9 / 0.9 |
| 收入 | 5 | 账户 → 备注 → 优惠 → 标签 → 模板 | 2.2 / 1.7 / 1.3 / 0.9 / 0.9 |
| 转账 | 4 | 备注 → 手续费 → 标签 → 模板 | 2.0 / 1.6 / 0.9 / 0.9 |

**360dp 空间账**：左右 padding 24dp + 6 枚间隔 5×4 = 20dp → 可用约 316dp；
总权重仍压 **7.0**，每权重 ≈ 45.1dp，最窄 0.9 ≈ 40.6dp，刚好守住
`heightIn(min = 40.dp)`。账户从 2.2 降到 1.8 让出宽度，其余按比例缩。
MUST NOT 靠缩小字号或压点击区腾空间（第 82 批教训）。

chip 固定显示「分期」，已启用时右上角 6dp 小圆点，MUST NOT 把
「3 期 × 200」拼进 label（会 ellipsis）。完整值只在 sheet 里看与改。
编辑态也显示这枚 chip（问题 1 的入口）；切到收入 / 转账时若 sheet 开着
MUST 关掉，否则切回支出会立刻弹出，且参数会残留在非支出类型上。

sheet 内：启用开关 + 四个输入框 + 说明 + 编辑态「标记结清」+「不设置 / 清空」。
四个输入框：`KeyboardType.Decimal`（每期金额）、`Number`（总期数 / 首期出账月 / 每月账单日）。
MUST NOT 复用主金额的自绘 `CalculatorKeypad`，它绑的是 `state.amountExpr`。
所有字段经 `vm.setXxx` 即时写 state，关闭 MUST NOT 回滚（3A 的前提）。

## 5. 3A：点空白关闭与误触分析

`BottomPickerSheet` 原实现是 `Dialog(usePlatformDefaultWidth=false)` + `Box(fillMaxSize)`，
整块屏幕都是 Dialog 内容区 → 系统不发 `ACTION_OUTSIDE` → 只能按返回手势。

改成 `Column` 分区：scrim `weight(1f).clickable(indication = null)` 在上，Surface 在下，
兄弟节点不重叠。**MUST NOT** 给全屏 Box 垫 clickable：Material3 `Surface` 不带
`pointerInput`，点击会穿透到下层，点 sheet 内容也会关。

| 风险 | 结论 |
|---|---|
| 误关面板 | 会，但代价很小：备注 / 优惠 / 模板 / 账户全部即时写 VM state，关闭不回滚 |
| 以为没保存 | chip 小圆点 + 保留「完成」+ 优惠加「不设置 / 清空」，不弹确认框 |
| 下滑误触 | `clickable` 只在 ACTION_UP 触发，滑动会取消 |
| 破坏性操作 | 结清 / 删除 MUST NOT 走 scrim，仍走显式按钮 |

## 6. 多笔分期显示

卡片只给合计 + 笔数：`已扣未到期 5 期（共 8 期 / 2 笔）`，不逐笔铺开（否则行高失控）。
账户详情逐笔列：已出 k 期 / 剩余 j 期 / 未到期金额 / 首期出账日 / 每月账单日 / 差额，
并给「编辑」→ `onDismiss()` + `openEditor(recordId)`，复用问题 1 的编辑态。
多笔时分期块 `heightIn(max = 180.dp)` 独立滚动，不把下方流水列表挤出屏幕。

## 7. 备份兼容

`billingDayOfMonth: Int = 1` 带默认值 → v6 备份缺键按每月 1 日解析。
`InstallmentCodec` 从 11 段扩到 12 段，旧串缺第 12 段按 1 兼容。
`BackupSchema.CURRENT = 7`、`MIN_SUPPORTED = 1`。

## 8. 真机待验（留 `[ ]`）

- [ ] 编辑 3 期改每期金额 / 账单日后，资产页对账金额立刻变化且计划不重复
- [ ] 支出态 360dp 窄屏恰好 6 枚 chips、每枚 ≥40dp 不截字；收入 5 枚 / 转账 4 枚零回归
- [ ] 点「分期」chip 弹 sheet，主表单无平铺区块；已启用时 chip 右上角小圆点、文字仍为「分期」
- [ ] 每期金额 / 期数 / 首期月 / 账单日四个框弹数字键盘
- [ ] 点优惠 / 模板 / 分期 sheet 上部空白能关，已输入内容仍在；「不设置 / 清空」可用
- [ ] 支出切到收入 / 转账再切回，分期 sheet MUST NOT 自动弹出
- [ ] 11/14 消费 + 每月 5 日出账时，11 月对账 -380、12/5 后 -580
- [ ] 卡片写「已扣未到期 2 期（共 3 期）」；两笔分期显示「/ 2 笔」且详情可逐笔编辑
- [ ] 导出加密备份 → 卸载重装 → 恢复，账单日与首期月原样回来
