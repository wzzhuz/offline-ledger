# Design：按账单周期查看导出本期核对 CSV

## 1. 现状（已读 v0.2.151 代码）

```
ui/assets/BillingPeriodRecordsScreen.kt（第 172 批后 238 行）
  :60   val state by vm.state.collectAsState()
  :61   val row = state.rows.find { it.period.yearMonth == yearMonth }
  :64   val ids = row?.detailIds ?: emptyList()
  :65   val details by produceState(... dao.recordRowsByIds(ids))
  :71   val breakdown = row?.breakdown
  :72   val appCents = row?.amountCents ?: 0L
  :73   val bankCents = remember(bankText) { parseYuanToCents(bankText) }
  :74   val candidates = ... BillingGapAttributor.attribute(...)
  :104  LazyColumn(weight(1f)) { item{合计} item{金额构成} ... items(shown) }
ui/assets/BillingHistoryScreen.kt
  :75  BillingHistoryRow(period, amountCents, recordCount, installmentCents,
                        shiftedToNext, detailIds, breakdown)
  :125 periodsFromTimeline(cfg, timeline, currentYm, 24)
  :131 records = coarse.filter { type != TRANSFER && id !in excluded && period.contains(...) }
  :155 amountCents = records.sumOf { it.amountCents } + installment
core/billing/BillingAmountBreakdown.kt（第 172 批）
  BillingBreakdown(lines, totalCents, detailIds, currencyCounts, discountSumCents, ...)
  BillingBreakdownLine(key, label, amountCents, ids, countsInTotal)
  BillingBreakdownRecord(id, type, amountCents, localDate, timestamp,
                         excludeFromStats, currencyCode, discountCents)
data/local/dao/RecordDao.kt:39  RecordRow 22 字段（**不带 currencyCode**）
backup/csv/CsvCodec.kt:17  HEADER 16 列（含 currencyCode），:24 BOM，:34 export()
ui/settings/SettingsPages.kt:198  CreateDocument("application/zip") + SAF
ui/settings/SettingsViewModel.kt:1289  exportFullCsvTo → openOutputStream(uri).use { out.write(bytes) }
openspec/specs/backup-restore/spec.md:102  「CSV 格式约定」：UTF-8 BOM / 元两位小数 / currencyCode 列
scripts/check_billing_breakdown.py / check_full_csv.py / check_archive_state.py
```

**支点**：逐笔页已同时持有 `row`（含 `period` / `breakdown` / `detailIds` /
`amountCents` / `installmentCents`）与 `details`（逐笔行）、`bankText`（临时输入）。
导出所需信息**全在这一屏的内存里**，不需要新查询、新路由、新参数。

## 2. 入口位置：就在「按周期查看的流水页」

使用者问「是不是放在按周期查看的流水页里比较好，还是有其他更好位置」。
**推荐放在 `BillingPeriodRecordsScreen` 诊断卡内一行「导出本期核对 CSV」**，理由：

| 候选 | 判断 |
|---|---|
| **逐笔页 `BillingPeriodRecordsScreen`（推荐）** | 使用者看着哪一期就导哪一期，正好是「导出对应期数」；该页已持有全部所需数据，写出即「把当前屏幕所依据的数据倒出来」，语义最贴；改动面只有一页 + 一个纯 JVM 编码器 + 一个契约脚本；不碰历史账单列表，不撞第 168 批 §9「内联展开已否决」 |
| `BillingHistoryScreen` 整期卡加 ⋮ / 长按 | 列表页只有 `detailIds`，没有 `breakdown` 与逐笔行，要重查库；且要先选期、交互绕；列表内联动作已被 §9 否决过 |
| 设置页「数据与备份」 | 离场景远，要选账户 + 期数，参数多；使用者已明确要挂在「按账单周期查看」（第 172 批 design §9 同款否决） |
| 新增独立导出页 / 路由 | 为一行按钮新增一个页面与路由，与第 168 批「避免架构腐化」相悖 |

CreateDocument 用 `ActivityResultContracts.CreateDocument("text/csv")`，
文件名 `offline-ledger-billing-<YYYYMM>.csv`（ASCII，第 168 批 recipe §9）。
写出沿用 `SettingsViewModel.exportFullCsvTo` 同款
`contentResolver.openOutputStream(uri)?.use { out.write(bytes) }`，
失败给明确提示、不崩溃、账本零写入。

## 3. 归属：新开第 173 批，不并入第 172 批

第 172 批虽仍活跃未归档，但**已发版收口**（v0.2.151 出包 + 坚果云 +
`project.md` / 活文档 / 真机清单三处发版留痕，tasks 实施与发版项全勾）。
往已发版的 change 里追加新能力并再发一版，会让「第 172 批 = v0.2.151」的留痕
失去意义，也让 design 从历史快照变成持续维护的活文档（踩坑清单 §4.3）。
本批自带独立产物（新编码器、新入口、新单测、新静态契约、3 份 delta、新版本），
新开更干净。与第 172 批的关系是**消费它的 `BillingBreakdown` 与诊断卡数据**，
不是扩写它的 proposal。

## 4. 纯 JVM 编码器：唯一编码出口

新增 `core/billing/BillingPeriodExportCodec.kt`（纯 JVM，零 Android / Room / JSON 依赖，
与 `BillingAmountBreakdown` / `BillingTimelineCodec` 同构）。

输入模型自带值类，避开 `RecordRow`（Room 投影、且缺 `currencyCode`）：

```kotlin
data class BillingExportRecord(
    val id: Long, val localDate: Int, val timestamp: Long, val type: String,
    val amountCents: Long, val currencyCode: String,
    val discountCents: Long?, val feeCents: Long?,
    val fromAccount: String, val toAccount: String,
    val counterparty: String, val description: String, val note: String,
    val excludeFromStats: Boolean, val rowKind: String
)
data class BillingExportInstallment(
    val planId: String, val recordId: Long, val periodIndex: Int,
    val billingDate: Int, val perPeriodCents: Long, val settled: Boolean
)
data class BillingExportModel(
    val accountId: Long, val accountName: String,
    val period: BillingPeriod, val breakdown: BillingBreakdown,
    val appAmountCents: Long, val recordCount: Int,
    val installmentCents: Long, val bankDueCents: Long?,
    val records: List<BillingExportRecord>,
    val installments: List<BillingExportInstallment>,
    val exportedAtEpochMilli: Long
)
```

**CSV 形状**：单文件、UTF-8 BOM、`\r\n`、固定表头、`section` 列区分 4 类行。
本期元信息在**每行重复**（一期几十~几百行，冗余可接受），任何一行都能独立看出
区间与日切，沙盒侧按行过滤即可，不必先找 META 段。

```
section,yearMonth,fromDate,toDate,queryFromDate,cutoffHour,ruleLabel,dueDate,
overridden,appAmountYuan,recordCount,installmentYuan,bankDueYuan,deltaYuan,
key,value,id,localDate,timestamp,type,amountYuan,discountYuan,feeYuan,
currencyCode,fromAccount,toAccount,counterparty,description,note,
excludeFromStats,rowKind,ids,label,planId,recordId,periodIndex,billingDate,
settled,countsInTotal
```

| section | 每行内容 |
|---|---|
| `META` | `key` / `value` 一行一项：accountName、accountId、exportedAt、¥X、笔数、分期摊入、银行应还额（若填）、Δ、分解加总、恒等式校验结果、币种构成、规则标注、日切 |
| `RECORD` | 一条 `BillingExportRecord` 全字段 + `rowKind` |
| `INSTALLMENT` | 一条 `BillingExportInstallment` 全字段 |
| `BREAKDOWN` | 一条 `BillingBreakdownLine` 的 key / label / amountYuan / ids / countsInTotal |

**金额**：全部走 `Cents.toYuanString()` 同款两位小数（元），`currencyCode` 列恒非空
（`RecordRow` 无此列，由 `BillingBreakdown` 的 `currencyByRecordId` 补，见 §5）。
`escape()` 自理逗号 / 双引号 / 换行（双引号包裹 + `""` 转义），
**MUST NOT 改 `CsvCodec.HEADER`（16 列）与 `CsvCodec.export()`**。

`rowKind` 取值（由 UI 层按既有集合判定，MUST NOT 另写区间判定）：

| 值 | 来源 |
|---|---|
| `IN_PERIOD` | `row.detailIds` |
| `SHIFTED_NEXT` | `breakdown.shiftedIds` |
| `EXCLUDED_INSTALLMENT` | `breakdown.excludedIds` |
| `TRANSFER_EXCLUDED` | `breakdown.line(KEY_TRANSFER)?.ids` |

四集合互不重叠（第 172 批单测已守），并集 = 当期粗筛命中集；
导出只按 id 打标，**MUST NOT 按 `yearMonth BETWEEN` 重算、MUST NOT 全表加载**。

## 5. `currencyCode` 从哪来（唯一一处扩展）

`RecordRow` 不带币种，但 `backup-restore`「CSV 格式约定」要求 `currencyCode` 列，
且多币种混算是排查线索之一。解法：给第 172 批 `BillingBreakdown` 增带

```kotlin
val currencyByRecordId: Map<Long, String>
```

由 `BillingAmountBreakdown.build()` 从已有的 `coarse`（`BillingBreakdownRecord`
本就带 `currencyCode`）顺手组装；**不改 `amountCents` / `detailIds` / `lines` 任何语义**，
不改诊断卡显示，不改 `excludedRecordIds` 行为。UI 层组装 `BillingExportRecord` 时
按 id 查这个 map，缺失兜底 `LedgerCurrency.DEFAULT`。

这是对第 172 批唯一一处**纯数据字段扩展**（不是行为变更），
契约脚本 `check_billing_breakdown.py` 的既有正面锚点一字不动仍能 PASS。

## 6. 导出内容为什么这样定

目的是「把流水给沙盒，用真实银行账单复算」。因此导出必须同时给：

1. **银行侧对照锚点**：本期应还额（若诊断卡填了）、Δ、区间起止、日切、规则标注、
   还款日 —— 用来确认「银行这一期到底是哪一段」。
2. **App 侧归期判定**：每笔的 `rowKind`，用来找「银行算进本期但 App 没算」或反之。
3. **金额合成链**：逐笔实付/优惠/手续费 + 分期摊入逐期 + 分解行 + `¥X`
   —— 用来判断差在「区间」「摊入」「符号」还是「口径」。
4. **可核对性**：分解加总与 `¥X` 的恒等式校验结果随文件带出，
   沙盒侧一眼能看出 App 自己是否自洽。

**银行应还额与 Δ** 仅在使用者主动导出时随文件带出；它是第 172 批的页面内
`remember` 临时状态，导出动作不改变「不落盘」结论（文件由使用者自己掌控去向），
MUST NOT 因此写进 `LedgerPrefs` / Room / 备份 DTO。

## 7. 真实数据到手后怎么算（会话侧，不写进 App）

使用者会把导出 CSV 与银行账单一起上传会话。沙盒侧复算路径：

```
银行本期应还 = 上期应还 − 已还 + 本期消费 − 退款 + 利息/年费/手续费 + 分期当期
App ¥X     = 本期消费合计(实付) + 分期摊入
```

按 `RECORD` 行与银行逐笔对齐（日期 + 金额 + 方向），逐个排除：

- 归期错位：某笔银行在本期、App 在 `SHIFTED_NEXT` 或邻期 → 日切 / 区间 / 规则段
- 摊入错位：分期期号 / 每期金额 / 出账日 → `installmentCentsInRange`
- 方向错位：退款 `SETTLEMENT` / 返红包 `INCOME` 被正加、银行冲减
- 金额列：实付 vs 原价（`discountCents`）、转账手续费
- 银行侧量：上期应还结转、已还、费用类，App 本就没有对应流水
- 恒等式不成立 → App 自己的分解有 bug（第 172 批回归）

**判定分叉**：若问题是「区间/归期/摊入实现与规格不符」→ 修 bug 恢复原本行为，
不建 change；若结论是「按账单周期查看应改显示『实际对应期应还』」
→ 改变系统行为、撞唯一统计口径与只读视图边界，另建 change 由使用者拍板。
本批不预设结论。

## 8. 静态契约与白名单（实施轮）

| 脚本 | 改动 |
|---|---|
| 新增 `check_billing_period_export.py` | 挂 `build.yml` / `release.yml`：正面锁纯 JVM 编码器、固定表头、`currencyCode` 列、4 类 section、SAF 入口在逐笔页、恒等式、单测、3 份 delta；反面拦「改 `amountCents` 口径」「按 yearMonth 重算」「落盘/写账」「塞进设置页」「改 `CsvCodec.HEADER`」「全量 CSV 包加分期计划」 |
| `check_archive_state.py` | `CURRENT_ACTIVE` 登记第 173 批当期（四件套轮已做，随四件套同推） |
| `check_billing_breakdown.py` / `check_full_csv.py` / 3 个 billing 脚本 | 零改动 |

新增纯 JVM 单测 `BillingPeriodExportCodecTest`：BOM / 表头 / 元两位小数 /
`currencyCode` 非空 / 4 类 section / 恒等式 / 空态 / 逗号引号换行转义 /
`rowKind` 四集合互不重叠 / 银行应还额可选 / 不改 `CsvCodec.HEADER`。

## 9. 考虑过的其他方案（被否决）

| 方案 | 否决原因 |
|---|---|
| 改 `¥X` 口径或把还款 TRANSFER 加回去凑银行应还额 | 使用者已认可「银行应还含非本期项是对的」；撞唯一统计口径与只读视图边界，且本批任务只是取证 |
| 把银行账单导进 App 做对账 / 在 App 内解析银行账单 | 范围膨胀、引入输入面与第三方数据格式；算应在沙盒侧，App 不该吃银行文件 |
| 扩全量 CSV 包带上分期计划与周期口径 | 撞 `check_full_csv.py`「8 表 / 规则不迁移 / 不含分期计划」既有断言与 `backup-restore` 主 spec |
| 复用 `CsvCodec.export()` 16 列 | 第 143 批明确 SHALL NOT 再暴露到 UI；且 16 列无区间/日切/归期/摊入字段 |
| 导出塞进设置页「数据与备份」 | 使用者明确要挂在「按账单周期查看」；设置页要选账户+期数、交互绕 |
| 并入第 172 批 change | 见 §3：已发版收口，新能力产物独立 |
| 导出全部 24 期一份 CSV | 使用者明确「导出对应期数」；一期一份更好与银行账单逐期对照 |
| 导出 zip / 多文件 | 使用者选「格式按推荐」= UTF-8 BOM 单文件 CSV 走 SAF，与现有导出同款 |
| 账单周期列表内联展开导出 | 第 168 批 §9 已否决，见 §2 |

## 10. 零改表与兼容

DB 仍 17，`AppDatabase` / `Migrations.ALL` / Entity / 备份信封四项头部 /
`BackupPayload` / 全量 CSV 一行不动。计划 `v0.2.152`，同签名，
从 `v0.2.151` 可直接覆盖安装；DB 14 跳装提醒沿用既有 Release body。

## 11. 真机留白（沙盒验不了）

SAF 选位置与文件名回显、导出后 CSV 在手机上打开是否乱码（BOM）、
诊断卡内按钮与输入键盘 / 列表滚动是否抢手势、360dp 窄屏按钮文案不截断、
取消 SAF 后的提示，出包后由使用者真机看。**CI 全绿不替代真机观感**。

## 12. 二期登记（本批 MUST NOT 做）

- 按真实数据结论修正账单周期口径或归期实现（另开或按 bug 直接修）
- 把导出推广到历史账单列表的「导出全部期」
- 自动识别银行账单文件并生成对照报告（涉及输入面与隐私边界，另开 change）
- 修 `excludedRecordIds` 不过滤 `settled` 的既有行为（第 172 批只使其可见，本批只导出）
