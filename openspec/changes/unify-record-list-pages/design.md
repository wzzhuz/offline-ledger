# Design：单一公共列表组件 + 分页 + 三个独立页

## 1. 现状（已读 `4b642ae` 代码）

```
ui/components/RecordRowCard.kt:41   RecordRowCard(row: RecordRow)   // 只 HH:mm，无日期
ui/stats/StatsDrillScreen.kt:165    DrillRecordRow(r: DrillRow)     // 自绘 120 行，带 dateLabel
ui/assets/AccountDetailScreen.kt:452 RecordRowCard(内嵌 10 条，无 DayHeader)
ui/assets/AccountDetailScreen.kt:443 onViewAllRecords → LedgerApp:250 filterByAccount → navigate("detail")
ui/assets/BillingHistoryScreen.kt:126 recordsForBillingCycle(...) → :153 sumOf，明细不渲染
RecordDao.kt:670/675              drillDownRowsForCurrency / ...ForRootCurrency(limit: Int) 无 OFFSET
RecordDao.kt:305                  pagedFiltered 已有 LIMIT :limit OFFSET :offset（现成同构）
LedgerApp.kt:96                   MAIN_ROUTES = setOf("detail","assets","stats","settings")
LedgerApp.kt:127/286/293          statsVm 已是 Activity 作用域，两个路由共享
```

`RecordRow` 与 `DrillRow` 公共字段：`id / type / amountCents / localDate / note / categoryName / timestamp / counterparty / description / from|toAccountName / from|toAccountLast4 / discountCents / feeCents`。差异只在 `RecordRow` 多 `categoryId / rootCategoryId / from|toAccountId / yearMonth / excludeFromStats / importSource / sourceId / tagNames`，`DrillRow` 多 `categoryColorHex`。

## 2. 抽 `RecordListRow`：最小公共投影，不统一 DAO

MUST NOT 为了统一去改 22 字段的 `RecordRow` 或 18 字段的 `DrillRow`（会动明细 Tab Paging 的投影，风险外溢）。做法：

```kotlin
// ui/components/RecordListRow.kt（纯数据类 + 两个扩展转换）
data class RecordListRow(
    val id: Long, val type: String, val amountCents: Long,
    val localDate: Int, val timestamp: Long, val note: String,
    val categoryName: String?, val counterparty: String, val description: String,
    val fromAccountName: String?, val fromAccountLast4: String?,
    val toAccountName: String?, val toAccountLast4: String?,
    val discountCents: Long?, val feeCents: Long?,
    val tagNames: String? = null
)
fun RecordRow.toListRow(): RecordListRow
fun DrillRow.toListRow(): RecordListRow   // tagNames = null（DrillRow 不带标签）
```

方向是**收敛渲染**，不是合并投影：DAO 各查各的，边界处一次性转 `RecordListRow`。这与第 167 批「边界归一化 + 显式三态」同一手法，不引入哨兵、不改 SQL 结果集。

`RecordListRowCard(row, showDate: Boolean, onClick)` 为**单一渲染出口**：
- `showDate = true` → 第三行 `MonthRange.dateLabel(localDate) + " · " + HH:mm + " · " + account`（比统计页现版多带时刻，对齐对账需求）
- `showDate = false` → 保持 `HH:mm + account`（明细 Tab 由 `DayHeader` 供日期，二期迁移时接入）
- 方向箭头 / 主标题回退链 / 划线原价 / 优惠手续费标签 / 金额配色 **逐项与现有两份渲染一致**，MUST NOT 借机改视觉口径
- 无分类 MUST 显示「未分类」（第 167 批 `v0.2.145` 口径），MUST NOT 回退成「转账」

**本批接入方**：统计独立页（删 `DrillRecordRow`）、账户内嵌 10 条（删 `RecordRowCard` 直调）、账户全量页、账单周期明细页。**明细 Tab 本批零改动**，在 `design §9` 登记二期迁移。

## 3. 分页：OFFSET + COUNT(*)，数字仍全量聚合

两条下钻 SQL 签名加 `offset: Int`，WHERE 与 `excludeFromStats = 0` / `typeFilter` / `currencyCode` / `IS NULL` 分支（第 167 批）逐字保留，只把

```
ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC LIMIT :limit
```
改成
```
ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC LIMIT :limit OFFSET :offset
```

新增一条 `COUNT(*)` 只读 SQL，**WHERE 必须与两条下钻 SQL 完全一致**（含周期区间、维度、`IS NULL` 分支），`StatsViewModel` 新增 `drillTotalCount: Long` / `drillPage: Int`。`pageSize = 100` 保持现有一页体量，翻页不改它。

**硬约束**：环图切片 / 中心净支出净收入 / `checkTotals` 两套合计 / 排行卡**全部仍走原有全量聚合 SQL**，MUST NOT 改成 `limit` 结果集求和。`COUNT(*)` 只用于页脚文案，不进任何统计。

页脚形态（按拍板）：`上一页 / 第 x/y 页 · 共 N 条 / 下一页`，首页禁用「上一页」、末页禁用「下一页」。写操作后 `refreshTick` 触发 `reload()` → `reloadDrillRows()` MUST 把 `drillPage` 归 0 再查，否则留在第 3 页会看到过期数据。`PullToRefreshBox` 手势沿用 `state.loading`，零改动。

**静态契约注意**：`check_stats_merge.py:239` 与 `check_uncategorized_drill.py:84` 正面锁 `"LIMIT :limit"`，加 OFFSET 后仍含该串，不破；`check_stats_drill_page.py:55` 锁文案「最多显示 100 条，按日期倒序」，本批要换成页脚文案，实施轮同步翻转（见 §8）。

## 4. 账户全量流水独立页

新增 NavHost 路由 `account-records/{accountId}`，不在 `MAIN_ROUTES`（底部 Tab / FAB 自动隐藏，与 `stats-category-drill` 同构）。

- `AccountDetailScreen.onViewAllRecords` 回调语义改为 `onOpenAllRecords(accountId)`，`LedgerApp` 里 `navigate("account-records/$id")`
- **MUST NOT** 再调 `detailVm.filterByAccount`、**MUST NOT** `navigate("detail")`
- 新页用 `recordDao.accountRecordsPaged(accountId, limit, offset)`（照 `accountRecords` 现有 SQL 加 `OFFSET`，投影仍 `RecordRow`）+ `COUNT(*)`，与下钻共用§3 的页脚
- 关闭后 NavHost pop 回 `account-detail/{id}`，**不回明细 Tab**；返回栈 `资产 → 账户详情 → 全量流水 → 交易详情`，`RecordDetailHost` 顶层不变
- 账户内嵌最近 10 条仍保留（速览），只把行组件换成 `RecordListRowCard(showDate = true)` 解决「没日期」

## 5. 账单周期某期明细

`BillingHistoryScreen` 的整期卡片加 `clickable { onOpenPeriod(period) }`，路由 `billing-period-records/{accountId}?from={fromLocalDate}&to={toLocalDate}`。

**区间口径是这里最容易写错的地方**：MUST 直接复用 `BillingCycle.periodsFromTimeline` 产出的 `period`（`queryFromLocalDate` / `fromLocalDate` / `toLocalDate` / `contains(localDate, timestamp)` / `isShiftedToNext`），**MUST NOT** 按 `yearMonth BETWEEN` 重算。实现上把 `period` 对象放进 Activity 作用域的共享持有者（与 `statsVm` 同构，但不塞路由串序列化），新页调用现成的 `recordsForBillingCycle(accountId, period.queryFromLocalDate, period.toLocalDate)` 再用 `period.contains(...)` 精筛，逐笔金额合计与卡片 `amountCents` 必须相等（分期摊入单独一行显示，不混进流水）。

`billingCutoffHour` 导致的「日切后归入下期」由 `period.contains` 自动处理；卡片已有的 `shiftedToNext` 列表本批不动。

## 6. 为什么不把明细 Tab 一起重写

明细 Tab 绑着 Paging3、`DetailFilter` 复杂筛选、`DayHeader` 日合计、撤销与批量编辑，是全仓最重的一块。第 164 批刚修过编辑保留 8 列关联，第 161 批收支维度也压在同一 VM。本批只让公共组件**服务 3 个只读/半只读独立页 + 账户内嵌速览**，明细 Tab 保持零改动，`design §9` 登记二期迁移条件（公共组件稳定跑过一个版本、真机无回归后再迁）。这比「为统一而统一」更符合单一真相逐步收敛。

## 7. 零改表与兼容

DB 仍 16，`AppDatabase` / Entity / BackupPayload / FullCsv 一行不动。`v0.2.146` 同签名，从 `v0.2.145` 可直接覆盖安装；从 `v0.2.134`（DB 14）跳装仍会开库失败，Release body 沿用既有提醒。

## 8. 静态契约（实施轮逐个过）

| 脚本 | 改动 |
|---|---|
| `check_stats_drill_page.py` | 「最多显示 100 条」文案锚点 → 页脚「第 x/y 页 · 共 N 条」+ `OFFSET :offset`；**`:53` / `:101` 的 `DrillRecordRow` 正面锚点 MUST 翻成 `RecordListRowCard`**（删自绘行后不翻会假红）；新增正面锁 `account-records` / `billing-period-records` |
| `check_stats_merge.py` §5/§9b / `:191` | 统计下钻正面加 `LIMIT :limit OFFSET :offset` / `COUNT(*)`；`LIMIT :limit` 单串断言保留；**`:191` 的 `DrillRecordRow` 锚点 MUST 同步翻成 `RecordListRowCard`** |
| `check_uncategorized_drill.py` | 正面加 OFFSET，**「无哨兵」反面断言一字不动**（第 167 批架构口径不能被本批稀释） |
| `check_account_detail_ia.py` | 正面加 `onOpenAllRecords` / `account-records`；反面拦 `filterByAccount` 残留在 `LedgerApp` 的查看全部分支 |
| `check_billing_cycle.py` / `check_billing_timeline.py` / `check_billing_cutoff.py` | 加「整期卡可点 + `period.contains` 精筛」反面拦「按 yearMonth 重算」 |
| 新增 `check_record_list_pages.py` | 挂双 workflow：正面锁单一 `RecordListRowCard` 渲染出口、`showDate` 参数、三处接入、页脚与 COUNT、明细 Tab 零改动；反面拦「独立页各自自绘行」「分页结果进统计聚合」「`LIMIT 9999`」「跳明细 Tab」 |

`check_version_single_source.py` 保持其它脚本零 `0.2.x` 字面量；`check_archive_state.py` 白名单登记本批当期（四件套轮已做）。

## 9. 二期登记（本批 MUST NOT 做）

- 明细 Tab 迁到 `RecordListRowCard(showDate = false)` + `DayHeader` 保持
- 两套 DAO 投影合并成一个（需动 Paging 源，另开 change）
- 账单周期内联展开（已否决）
- 第 169 批期初余额起算日改表，本批不碰

## 10. 真机留白

页脚点击区是否够大、账单周期跨月区间的日期显示、账户全量页关闭后的返回栈手感、`PullToRefreshBox` 与分页同时存在时手势是否抢，沙盒验不了，出包后真机看。CI 全绿不替代真机观感。
