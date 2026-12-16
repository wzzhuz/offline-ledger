# Design：账单周期金额构成分解与银行应还额差额归因

## 1. 现状（已读 `7cb0297` 代码）

```
ui/assets/BillingHistoryScreen.kt:101-164  BillingHistoryViewModel.load()
  :120  excluded = BillingCycle.excludedRecordIds(plans, accountId)   // 不过滤 settled
  :125  periodsFromTimeline(cfg, timeline, currentYm, count = 24)
  :128  coarse = recordDao.recordsForBillingCycle(accountId, queryFromLocalDate, toLocalDate)
  :131  records = coarse.filter { type != TRANSFER && id !in excluded && period.contains(...) }
  :136  shifted = coarse.filter { ... && period.isShiftedToNext(...) }
  :150  installment = BillingCycle.installmentCentsInRange(plans, accountId, from, to)
  :155  amountCents = records.sumOf { it.amountCents } + installment
  :159  detailIds = records.map { it.id }
  :161  .filter { amountCents > 0 || recordCount > 0 || shiftedToNext.isNotEmpty() }
ui/assets/BillingPeriodRecordsScreen.kt:50-100  逐笔页
  :54   row = state.rows.find { period.yearMonth == yearMonth }
  :58   ids = row?.detailIds ?: emptyList()
  :59-61 details = dao.recordRowsByIds(ids)
  :74   Text("本期合计 ¥X · details.size 笔 · 含分期 ¥Y")
core/billing/BillingCycle.kt:284-299  installmentCentsInRange(!settled) / excludedRecordIds
core/billing/BillingCycleTimeline.kt  规则时间线，控制字符编解码，纯 JVM
data/local/entity/RecordEntity.kt:36-37  amountCents 恒正实付（Long 分）
scripts/check_billing_cycle.py:96-102  只锁「排除 TRANSFER」「不过滤 excludeFromStats」「分期」
scripts/check_archive_state.py:53-61  CURRENT_ACTIVE 5 个当期白名单
core/prefs/LedgerPrefs.kt  SharedPreferences，不进 Room / 备份 DTO
```

公共列表组件 `RecordListRowCard` / `RecordListRow`、`detailIds` 精筛集合、
`period.contains` 半开区间、24 期卡片是本 change 的**既有支点**，全部零改动。

## 2. 为什么新开 change，不并入活跃 change

| 候选 | 关联度 | 结论 |
|---|---|---|
| `unify-record-list-pages`（第 168 批） | 中低：它是逐笔页 / 公共渲染 / 路由的创建者，共用一页 | **不并入**：其 Why 是「列表能力散在 4 处、两套投影、分页」，收口渲染与分页；本批落在聚合层与展示层的「金额口径可解释」。它已发版收口（tasks 实施轮勾完，§11 回填 v0.2.148 真机回归修正发版留痕），§9 是「二期登记（本批 MUST NOT 做）」。往已完成并出包的 change 追加需求会把 design 从历史快照变成持续维护的活文档（踩坑清单 §4.3） |
| `add-boc-statement-import`（第 170/171 批） | 低：中行导入 / 内部转账配对 | 不并入：该批特例「对齐 A 并入」发生时它仍进行中未发版且同属一批，本批不适用 |
| 其余 3 个活跃 change | 无：退款 / 统计年月浮层 / 净额口径 | 不并入 |

新需求自带一套独立产物（纯 JVM 归因器、输入项、两份 delta、新静态契约、白名单登记），
独立四件套更干净。

## 3. 纯 JVM 分解器：不改金额真相源，只把 `¥X` 摊开

新增 `core/billing/BillingAmountBreakdown.kt`（与 `BillingCycle` 同包，纯 JVM、
零 Android / Room / JSON 依赖，沿用控制字符编解码同款克制）：

```kotlin
data class BillingBreakdown(
    val expenseCents: Long,        // EXPENSE 实付合计
    val incomeCents: Long,         // INCOME（返红包等）
    val settlementCents: Long,     // SETTLEMENT（退款）
    val otherCents: Long,          // 其余非 TRANSFER type，防御用
    val installmentCents: Long,    // 分期摊入（复用 installmentCentsInRange）
    val transferCents: Long,       // 被排除的还款 TRANSFER，仅诊断、不进金额
    val excludedIds: List<Long>,   // 被剔除的分期全额 EXPENSE（含 settled 标记）
    val shiftedIds: List<Long>,    // 日切临界笔（沿用 isShiftedToNext）
    val statExcludedCount: Int,    // excludeFromStats 笔数（只读提示）
    val currencyCounts: Map<String, Int>, // 币种标签构成，不参与金额运算
    val discountSumCents: Long,    // Σ discountCents，供归因「实付 vs 原价」
    val lineIds: Map<String, List<Long>>  // 各分解行 id 集合，可点开
)
```

**唯一口径**：`expense + income + settlement + other + installment == 卡片 ¥X`。
分解器 MUST 复用 `load()` 已有的 `coarse` / `period.contains` / `excluded` / `plans`，
MUST NOT 另写一套区间判定、MUST NOT 改 `sumOf` 表达式、MUST NOT 全表加载
（沿用 `recordsForBillingCycle` 的 `localDate BETWEEN` 粗筛 + Kotlin 精筛）。

`BillingHistoryRow` 增带 `breakdown: BillingBreakdown`（由 `load()` 顺手组装，
一次性算好，逐笔页只读消费）；`amountCents` 与 `detailIds` 语义一字不动。
**已结清分期**：`excludedRecordIds` 仍不过滤 `settled`（零改动），但
`excludedIds` 行显式标注「已结清，不摊入」，使「这笔从账单整体消失」可见而非静默。

## 4. 差额归因：候选是提示，不是结论

```kotlin
object BillingGapAttributor {
    fun attribute(b: BillingBreakdown, appCents: Long, bankDueCents: Long?): List<GapCandidate>
}
```

Δ = `bankDueCents − appCents`，纯算术 + 形态匹配，输出**只读候选列表**，
每条给「可能原因 / 对应分解行 / 量级」，措辞 MUST 用「可能」，MUST NOT 自动改账：

| Δ 形态 | 候选 |
|---|---|
| ≈ `income + settlement` 的 2 倍量级 | 退款方向：App 正加、银行冲减 |
| ≈ `installmentCents` 或每期金额整数倍 | 分期摊入口径 / 已结清剔除 |
| ≈ `discountSumCents` | 实付 vs 原价（App 用实付列） |
| ≈ 某笔临界金额 | 日切归期（`cutoffHour` 未启用或填错） |
| ≈ `transferCents` | 还款 / 上期结转：银行结算量含还款，App 排除 TRANSFER |
| 整齐费用值且 App 无对应流水 | 银行侧利息 / 年费 / 手续费 / 上期应还结转 |
| 多期同向且规则变更月之后 | 规则时间线 `currentFromYm` / `segments` 填错 |
| `currencyCounts` 多币种 | 币种标签混算提示（项目「永久不做」候选，仅提示不折算） |

**硬边界**：银行「本期应还」含上期未还与还款，App 是本期消费合计，二者**恒不必相等**；
归因器 MUST NOT 声称「应相等」，MUST NOT 把差额写成校准或生成任何写路径。
首屏文案明说「本页只读，不改账本；银行应还额与账单周期消费合计不是同一个量」。

## 5. 逐笔页诊断 UI（改动面只有一页）

`BillingPeriodRecordsScreen` 顶部 `Text` 升级为可展开「金额构成」卡：

- 分解行：支出实付 / 收入·退款 / 分期摊入 / 其它 / 被剔除的全额 / 被排除的还款（仅诊断）/
  日切临界笔 / 台账笔数 / 币种构成；每行点开看对应 id 列表，
  复用 `recordRowsByIds(ids)` 按 id 取行，**MUST NOT 全表加载**、MUST NOT 按 `yearMonth BETWEEN` 重算
- 「填入银行本期应还额」输入：页面内 `remember { mutableStateOf("") }` 临时状态，
  **不落盘**（不进 `LedgerPrefs` / Room / 备份 DTO / CSV），只读展示 Δ 与候选成因
- 沿用 `state.rows` / `detailIds` / `RecordListRowCard(showDate = true)` / `LazyColumn(weight(1f))`，
  公共组件、分页、24 期卡片、路由全部零改动
- 文案区分第 129 批「账单金额（原价）」与银行「本期应还金额」，MUST NOT 复用该词

**为什么输入不落盘**：诊断输入不是账本真相源。持久化会跨设备丢、还多一份真相
（活文档 §7.98「一个字段别留两份真相」）；且 `LedgerPrefs` 不进备份 DTO，
落盘反而造成「有值但导入后没值」的错觉。

## 6. 静态契约与白名单（实施轮）

| 脚本 | 改动 |
|---|---|
| 新增 `check_billing_breakdown.py` | 挂 `build.yml` / `release.yml`：正面锁纯 JVM 分解器、恒等式、候选只读、分解行不进统计；反面拦「把 TRANSFER 加回金额」「改 `amountCents` 语义」「银行额写进 Preferences / 备份」「按 yearMonth 重算」「自动改账」 |
| `check_archive_state.py` | `CURRENT_ACTIVE` 登记第 172 批当期（四件套轮已做，随四件套同推） |
| 既有 3 个 billing 脚本 | 零改动（本批不碰周期生成 / 日切 / 时间线） |
| `check_billing_cycle.py` | 零改动（「排除 TRANSFER」「不过滤 excludeFromStats」断言原样保留） |

新增纯 JVM 单测 `BillingBreakdownTest`：恒等式、各 Δ 形态、已结清分期剔除、
退款/优惠/临界/转账各落独立行、空态、币种标签不参与运算。

## 7. 与 §9「账单周期内联展开（已否决）」的边界

第 168 批否决的是**在历史账单列表里内联展开逐笔**（半屏拉扯、周期多时列表更长）。
本批的分解卡在**逐笔页顶部**、沿用第 168 批已落地的独立页与精筛集合，
既不内联展开列表、也不新增路由。design 显式登记此边界，避免静态契约或后续会话误读。

## 8. 零改表与兼容

DB 仍 17，`AppDatabase` / `Migrations.ALL` / Entity / 备份信封四项头部 /
`BackupPayload` / 全量 CSV 一行不动。计划 `v0.2.151`，同签名，
从 `v0.2.150` 可直接覆盖安装；DB 14 跳装提醒沿用既有 Release body。

## 9. 考虑过的其他方案（被否决）

| 方案 | 否决原因 |
|---|---|
| 改 `sumOf` 口径 / 把还款 TRANSFER 加回账单去凑银行应还额 | 撞唯一统计口径与「只读视图」边界；还款双算、口径分裂（活文档 §7.123 归档别用 delta 覆盖主 spec 同类风险） |
| 把银行应还额落库或写进 `BalanceAdjustment` | 引入第二套真相源、掩盖真相源；校准是给尾差用的不是给补历史或凑差额用的 |
| 导出全量 CSV 手算差额 | 正是使用者要避免的「一笔笔加总要累死」 |
| 并入 `unify-record-list-pages` | 见 §2：主题不同、已发版收口、产物独立 |
| 连明细 Tab / 公共列表组件一起改 | 为统一而炸现有页面（第 168 批 design §6 同款否决） |
| 账单周期列表内联展开分解 | 第 168 批 §9 已否决，见 §7 |

## 10. 真机留白（沙盒验不了）

诊断卡展开/收起与逐笔列表手势是否抢、输入键盘与 `LazyColumn` 滚动、
分解行点开后的返回栈、360dp 窄屏金额与候选文案不截断、退出页面后输入不残留，
出包后由使用者真机看。**CI 全绿不替代真机观感**。

## 11. 二期登记（本批 MUST NOT 做）

- 把分解口径推广到账户全量页 / 统计下钻页
- 自动识别银行短信 / 账单文件里的应还额（涉及输入面与隐私边界，另开 change）
- 修 `excludedRecordIds` 不过滤 `settled` 的既有行为（本批只使其可见，不改行为）
