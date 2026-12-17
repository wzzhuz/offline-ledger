# Design：账单周期诊断卡表格化 + 本期消费净额

## 1. 现状（已读 v0.2.152 代码）

```
ui/assets/BillingPeriodRecordsScreen.kt:176-280  诊断卡
  :179 Text("本页只读，不改账本；银行本期应还额与账单周期消费合计不是同一个量。")
  :184 val equal = breakdown.totalCents == appCents
  :192 breakdown.lines.forEach { line -> Text(line.label + " ¥..." + " · N 笔" + ...) }
  :208 Text("台账标记 ... · 币种构成 ...")
  :214 OutlinedTextField(bankText, "填入银行本期应还额（元）")
  :222 Δ 与 candidates.forEach { Text(...) }
  :242 「▸ 导出本期核对 CSV（供会话侧复算）」+ SAF 写出
core/billing/BillingAmountBreakdown.kt
  :45  BillingBreakdown(expenseCents, incomeCents, settlementCents, otherCents,
        installmentCents, transferCents, excludedIds, shiftedIds, statExcludedCount,
        currencyCounts, discountSumCents, lines, currencyByRecordId)
  :62  val totalCents get() = lines.filter { it.countsInTotal }.sumOf { it.amountCents }
  :66  val detailIds get() = ...
  :184 refundDouble = 2L * (b.incomeCents + b.settlementCents)
core/billing/BillingPeriodExportCodec.kt（第 173 批，4 类 section，本批零改动）
app/build.gradle.kts  Compose BOM 2026.06.00 / material3，无 DataTable 依赖
```

## 2. 归属：新开第 174 批

第 172 批（v0.2.151）与第 173 批（v0.2.152）**都已发版收口**（出包 + 坚果云 +
`project.md` / 活文档 / 真机清单三处发版留痕，tasks 实施与发版项全勾）。
往已发版的 change 里追加新需求会让「第 N 批 = vN」的留痕失去意义，
也让 design 从历史快照变成持续维护的活文档（踩坑清单 §4.3）。
本批自带独立产物（派生字段、表格 UI、新单测、新静态契约、2 份 delta、新版本），
新开更干净。与第 172 批的关系是**消费 `BillingBreakdown`**，与第 173 批是**同页共存**，
不是扩写它们的 proposal。

## 3. 根因登记（使用者手工核算，MUST NOT 据此改口径）

```
还上一期账单时转入金额转多了
  → 银行在转入当天把多出部分直接归还「本期已出账单」
  → 银行「按账单周期查看」的金额变小
```

使用者明确「这种复杂场景暂时不考虑，考虑这种场景，实现太复杂了」。
覆盖它要建模还款溢缴、冲减归期、银行结算顺序，属于银行侧结算行为；
App 把还款 TRANSFER 排除在账单周期之外本身没错。
**结论**：`¥X` 口径、周期生成、时间线、日切、余额算法、唯一统计口径全部零改动；
本批只优化「按账单周期查看」新增那一块信息的呈现。
此结论 MUST 回填活文档 §7.165，免得下次会话从头猜一遍（踩坑清单 §4.3 / §4.4）。

## 4. 新数字：纯 JVM 只读派生，不是第四个真相源

`BillingBreakdown` 增带：

```kotlin
/**
 * 第 174 批：本期消费净额（含分期摊入），简化口径只读派生，
 * 不含上期应还 / 已还 / 利息年费手续费，MUST NOT 与银行「本期应还金额」混同。
 * = 支出实付 − (收入 + 退款) + 分期摊入
 * ≡ totalCents − 2×(收入+退款) − 其它
 */
val netConsumptionCents: Long
    get() = expenseCents - incomeCents - settlementCents + installmentCents
```

**为什么放分解器**：纯 JVM 可单测、与 `totalCents` / `detailIds` 同为派生 getter、
单一出口，不在 UI 里散着算；不改 `lines` / `build()` 的分区判定，
不改 `BillingGapAttributor` 与候选文案，不改导出的 4 类 section 结构。

**等价性**（`totalCents = expense + income + settlement + other + installment`）：

```
total − 2×(income+settlement) − other
  = expense + income + settlement + other + installment − 2income − 2settlement − other
  = expense − income − settlement + installment  ✓
```

`amountCents` 恒正实付列，原价 = `amountCents + discountCents` 不参与；
`otherCents` 是未知 type 的防御行（正常为 0），不进净额、仍在表中独立可核对。
`INCOME`（返红包等落到信用卡）与 `SETTLEMENT`（退款）在银行侧都是冲减项，
一起减 —— 这正好把第 172 批「退款方向：差额约为退款合计 2 倍」候选直接算出来显示。

**硬边界**：`netConsumptionCents` MUST NOT 进统计 SQL / `LedgerEngine` 余额算法 /
加密备份 DTO / `CsvCodec` 16 列 / 全量 CSV 包 / 第 173 批核对 CSV 的表头或 section；
MUST NOT 写 `LedgerPrefs`、MUST NOT 落盘、MUST NOT 自动改账。
它是**展示用的第三个只读量**（另两个是 `¥X` 与页面内银行应还额）。

## 5. 命名：避开「本期应还金额」一词两义

银行那一栏叫「本期应还金额」（整期结算量，含上期结转 / 已还 / 费用），
第 129 批又把「账单金额（原价）」定义为单笔 `amountCents + discountCents`
（活文档 §7.110 / §7.164 同类坑）。新数字按使用者「按推荐来」定为：

> **本期消费净额（含分期摊入）**
> 不含上期应还 / 已还 / 利息年费手续费；与银行「本期应还金额」不是同一个量

UI MUST NOT 用「本期应还金额」指代该数字；输入框标签仍叫「填入银行本期应还额（元）」，
两者在页面上同时出现且语义显式区分。

## 6. 表格化：自绘 4 列，零新增依赖

Material3 无稳定 `DataTable`，项目依赖清单也没有；引入第三方表格库违反
「零新增依赖」既定边界且收益极小。用 `Row` + `Modifier.weight` 自绘：

```
Row(fillMaxWidth) { 表头：项目(0.42) / 金额(0.26) / 笔数(0.14) / 计入(0.18) }
HorizontalDivider（可选）
breakdown.lines.forEach { line ->
    Row(fillMaxWidth, clickable(enabled=line.ids.isNotEmpty()) { focusKey = line.key }) {
        Text(line.label, weight(.42), maxLines=2)
        Text("¥" + formatCents(line.amountCents), weight(.26))
        Text(line.ids.size.toString() + " 笔", weight(.14))
        Text(if (line.countsInTotal) "计入" else "仅诊断", weight(.18),
             color = if (countsInTotal) OnSurface else Neutral)
    }
}
```

- 金额列沿用 `formatCents` 单一出口（元两位小数），与 `¥X` 同款
- 诊断行 Neutral 色 +「仅诊断」，点击沿用第 172 批 `focusKey` 筛 id 列表（零回归）
- 台账 / 币种、恒等式行、输入框、Δ 候选、导出入口**全部保留原位置**，
  只把 `breakdown.lines.forEach { Text }` 这一段换成表格
- 360dp 窄屏靠 `weight` 分配、项目名 `maxLines = 2`，不动 `LazyColumn(weight(1f))` 结构
- 表格仍是 `LazyColumn` 的一个 `item`，不引入新组件文件、不改公共 `RecordListRowCard`

## 7. 静态契约与白名单（实施轮）

| 脚本 | 改动 |
|---|---|
| 新增 `check_billing_net_summary.py` | 挂 `build.yml` / `release.yml`：正面锁 `netConsumptionCents` 派生公式、命名文案、4 列表头、诊断行颜色/计入列、`focusKey` 保留、单测、2 份 delta；反面拦「改 `¥X` 口径」「把新数字写进统计/余额/备份/CSV」「用『本期应还金额』指代新数字」「引 DataTable 依赖」「动导出 4 类 section」 |
| `check_archive_state.py` | `CURRENT_ACTIVE` 登记第 174 批当期（四件套轮已做，随四件套同推） |
| `check_billing_breakdown.py` / `check_billing_period_export.py` / `check_record_list_pages.py` / 3 个 billing 脚本 | 零改动（既有正面锚点一字不动仍 PASS） |

新增纯 JVM 单测 `BillingNetSummaryTest`：公式恒等、等价式、
空态为 0、有 INCOME/SETTLEMENT 时变小、`otherCents` 不进净额、
`totalCents` / `detailIds` 不受影响、与第 172 批单测数据互不冲突。

## 8. 零改表与兼容

DB 仍 17，`AppDatabase` / `Migrations.ALL` / Entity / 备份信封四项头部 /
`BackupPayload` / 全量 CSV 一行不动。计划 `v0.2.153`，同签名，
从 `v0.2.152` 可直接覆盖安装；DB 14 跳装提醒沿用既有 Release body。

## 9. 考虑过的其他方案（被否决）

| 方案 | 否决原因 |
|---|---|
| 为「还款溢缴冲减本期已出账单」建模去对齐银行 | 使用者明确暂不考虑、实现太复杂；属银行侧结算行为，App 排除 TRANSFER 没错 |
| 改 `¥X` 去等于新数字 / 把银行完整应还公式搬进 App | 撞唯一统计口径与「只读视图」边界；且引入上期结转 / 已还 / 费用整套模型 |
| 新数字命名「本期应还金额」 | 与银行同名不同义（§7.110 / §7.164），半年后必然又猜一遍 |
| 只减 SETTLEMENT 不减 INCOME | 返红包等落到信用卡在银行侧也是冲减项，方向会再次错 |
| 引 Material3 DataTable / 第三方表格库 | 零新增依赖边界；自绘 `Row` + `weight` 够用且可控 |
| 把新数字写进导出 CSV 或全量 CSV 包 | 撞第 173 批固定表头与 4 类 section 契约；本批是展示优化不是取证扩展 |
| 回退已发版的第 173 批导出功能 | 使用者「按推荐来」= 保留；只读零改表，留着以后跨期错位还能取证 |
| 并入第 172 或 173 批 change | 见 §2：均已发版收口 |
| 另建独立「净额页」/ 路由 | 为一行计算新增页面，与第 168 批「避免架构腐化」相悖 |

## 10. 真机留白（沙盒验不了）

360dp 窄屏 4 列不截断不重叠、长项目名 `maxLines = 2` 的手感、
表格行点击区与输入键盘 / 列表滚动是否抢手势、诊断行灰色在深色模式下的对比度、
展开后整卡高度与逐笔列表的比例，出包后由使用者真机看。**CI 全绿不替代真机观感**。

## 11. 二期登记（本批 MUST NOT 做）

- 银行侧「还款溢缴冲减本期已出账单」的完整结算模型（使用者明确暂不考虑）
- 把净额推广到历史账单卡片 / 统计页 / 导出 CSV
- 把归因候选按新数字重排或自动收敛掉「退款方向」候选
- 修 `excludedRecordIds` 不过滤 `settled` 的既有行为（第 172 批只使其可见）
