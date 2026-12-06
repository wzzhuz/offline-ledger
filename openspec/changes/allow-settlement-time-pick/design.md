# 设计：退款可指定时间 + 刷卡金返还案例

## 1. 现状核查（已读远端代码）

- `LedgerRepository.recordSettlement(originalId, amountCents, atEpochMilli, toAccountId)`
  **已支持**任意时间，`LedgerClock.fromEpochMilli` 派生 `localDate` / `yearMonth`。
- `DetailViewModel.settle(id, amountCents, toAccountId)` 第 441 行写死
  `System.currentTimeMillis()` —— 唯一的失真点。
- `DetailScreen.kt` 316~396 行退款 `AlertDialog` 只有「金额」+「到账账户/更改」，
  账户选择器走 `showSettleAccountPicker` 互斥收起再重开（第 147 批口径）。
- `PrizeReturnScreen.kt` 142~149 行用 `DateTimeRow`，236~259 行用
  `LedgerDatePicker` + `android.app.TimePickerDialog`，
  `timestamp` 由 `Instant.ofEpochMilli` / `LedgerClock.zoneId` 换算。

结论：**Repository 与统计一行不用改**，只补 UI 与 ViewModel 传参。

## 2. 方案

### 2.1 ViewModel

```kotlin
suspend fun settle(
    id: Long, amountCents: Long,
    toAccountId: Long? = null,
    atEpochMilli: Long = System.currentTimeMillis()
): Boolean {
    val newId = repository.recordSettlement(id, amountCents, atEpochMilli, toAccountId)
    ...
}
```

默认参数保留既有调用兼容；UI 必须显式传入选中的 `settleTimestamp`。
静态契约 MUST 主动拦「调用点仍传 `System.currentTimeMillis()`」。

### 2.2 退款对话框

顶层新增三个 state：`settleTimestamp`（默认 `System.currentTimeMillis()`）、
`showSettleDatePicker`、`showSettleTimePicker`。
`AlertDialog` 的 `text = Column` 里在「到账账户」下方加 `DateTimeRow`，
参数与中奖返款页逐词一致：`localDate` / `timeLabel` / `isToday` /
`onPick` / `onPickTime` / `onToday`。

**互斥壳（关键）**：`showSettleAccountPicker || showSettleDatePicker ||
showSettleTimePicker` 任一为 true 时收起 `AlertDialog`，选完再重开；
四个 state 都在顶层，`settleAmount` / `settleToAccountId` /
`settleTimestamp` 不丢。沿用第 147 批「模态壳不嵌套」教训，
MUST NOT 在 AlertDialog 内直接弹第二个 dialog。

日期确认与时刻确认的换算 MUST 与 `PrizeReturnScreen` 同构
（`LedgerClock.zoneId`，日期用 UTC 取 `toLocalDate` 再按当前时分合成），
MUST NOT 另写一套时区逻辑。

### 2.3 案例（§7.114）

标题「刷卡金返还怎么记」，作为 `CASE_STUDIES` 第 4 条（index 3）：

```
例：消费 18 元，返刷卡金 0.18
记一笔正常记支出 18
应还款直接少了 0.18
进这笔详情页点「报销 / 退款」
填 0.18，到账选同一张卡
· 明细 2 条，和银行逐笔对
· 统计支出 17.82，收入不增加
```

7 行、每行 ≤28 字、转义 `\n`、含具体数字 18 / 0.18 / 17.82；
「报销 / 退款」「到账」「明细」「统计」与 UI 逐词对齐；
含「应还款直接少了」把事实前提写清，避免被误读成「额度未入账」。

`AppFactsTest.mechanismsEmbedPriority()` 的 `assertEquals(3, CASE_STUDIES.size)`
→ `4`；`caseStudiesAreIndependentAndConcrete()` 的 `titles` 列表追加本条，
并新增一条 `creditCardRebateCaseIsShortAndConcrete()`；
`check_about_and_launcher.py` 案例锚点列表追加本条关键句。

### 2.4 案例分工（与 C 批的边界）

使用者要求「两种场景都补充到关于页使用案例」。按**功能先于文案**拆分：

| 场景 | 案例标题 | 归属 change | 理由 |
|---|---|---|---|
| 场景 2 刷卡金返还 | 刷卡金返还怎么记 | **本批** | 功能已存在（SETTLEMENT），可立即写准 |
| 场景 1 立减金权益 | 立减金怎么记 | `add-wallet-priority-offset` | 入口「用立减金抵扣」尚未实现，先写案例会让文案指向不存在的 UI，违反「词与 UI 逐词对齐」 |

最终 `CASE_STUDIES` 3 → 4（本批）→ 5（C 批）。C 批实现时本批已出
`v0.2.134`，故 C 的任务清单 MUST NOT 重复改本批的案例锚点，
只在其上追加第 5 条并把断言 4→5。

## 3. 不改的东西

`recordSettlement` 签名与事务、`SETTLEMENT` 继承原支出 `excludeFromStats` /
`linkedRecordId` / 币种、`SettlementNet` 净额、3+3 条聚合 SQL、
`StatRules`、`CostNet`、中奖返款四列快照、备份 DTO / 全量 CSV、
`AppDatabase.version = 14`、关于页四块与详情页路由、零新增依赖与权限。

## 4. 版本与发版

`v0.2.134`，`defaultVersionName` 与 `scripts/version_contract.py` 同步；
零改表、同签名，可直接覆盖安装（装前仍建议导出备份）。
release workflow 出 tag + 坚果云上传，按 commit sha 用 Trees API 逐文件比对。

## 5. 限制

真机上 `DateTimeRow` 在窄屏 `AlertDialog` 里会不会挤、日期/时间 picker
返回后金额是否真的不丢、案例新页字号观感，沙盒验不了，得装到手机看。
CI 全绿不替代真机。
