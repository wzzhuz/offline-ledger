# 设计：储值卡返红包由支出详情页发起

## 1. 现状核查（已读远端 `533bf66` 代码）

| 位置 | 事实 |
|---|---|
| `RecordDetailPage.kt:169–195` | 「退款记录 / 已退累计 / 剩余可报」只在 `type == EXPENSE` 时渲染，数据源 `SettlementSummary` |
| `RecordDetailPage.kt:196–214` | 「中奖返款」摘要同样只在原支出页渲染，数据源 `PrizeReturnSummary` |
| `RecordDetailPage.kt:215–231` | 两个并列 `TextButton`：「报销 / 退款」与「中奖返款」 |
| `RecordDetailPage.kt:59–60` | `walletOffset: WalletOffsetSummary?` 同组两条的合成展示 |
| `RecordDetailPage.kt:150–153` | SETTLEMENT 详情页只显示「入账账户 / 分类」，**不显示关联的原支出** |
| `RecordDao.prizeReturnFor` | `SELECT * FROM records WHERE type='INCOME' AND costRecordId=:originalId LIMIT 1` —— 复用 `costRecordId` 必被误判 |
| `RecordDao.costTotalsForCurrency` | `WHERE type='INCOME' AND costCents IS NOT NULL` —— 新 INCOME 的 `costCents` 必须为 null 才不进 `CostNet` 抵扣 |
| `LedgerRepository.recordSettlement` | 生成 `SETTLEMENT`，`excludeFromStats` 继承原支出，累计 ≤ 原金额，同币种校验 |
| `SettlementNet.netExpense` | `(grossExpense − settlement).coerceAtLeast(0)` —— 用退款记红包会把 200 冲成 180 |
| `RecordEntity` | `linkedRecordId: Long?`（SETTLEMENT）/ `costRecordId: Long?`（中奖返款）/ `paymentGroupId: String?`（UUID） |
| `AppDatabase.kt` | `version = 15`，`Migrations.ALL` 保持空数组 |
| `AppFacts.CASE_STUDIES` | 5 条（中奖返款 / 报销退款 / 刷卡金返还 / 立减金 / 余额调整） |
| `RecordDao.byId(id: Long)` | 已存在，可用于「关联记录」整行点击跳原流水 |

纯 JVM 等价实跑（单位：分，含最后花完 820）：

| 记法 | 毛支出 | 收入 | 退款 | 展示净支出 | 结余 | 净资产变动 |
|---|---|---|---|---|---|---|
| 旧 SETTLEMENT | 102000 | 0 | 2000 | **100000** | −100000 | −100000 |
| 修正后 INCOME | 102000 | **2000** | 0 | **102000** | −100000 | −100000 |

## 2. 经济口径（本批最易写错的地方，MUST 先定）

红包 20 是**商家额外送的购买力**（净资产 +20），不是「这笔油少花了 20」。

| 步骤 | 银行/付款账户 | 储值卡账户 | 统计支出 | 收入 | 结余 | 净资产 |
|---|---|---|---|---|---|---|
| ① 充值 1000（转账） | −1000 | +1000 | 0 | 0 | 0 | 0 |
| ② 加油 200（普通支出） | −1000 | **+800** | +200 | 0 | −200 | −200 |
| ③ 红包 20 充值进卡（新 INCOME） | −1000 | **+820** | +200 | **+20** | **−180** | −180 |
| ④ 后续加油 820 花完 | −1000 | **0** | **+1020** | +20 | **−1000** | −1000 |

恒等式：`支出 1020 − 收入 20 = 1000`（银行实掏）；
`净资产 −1000 = 结余 −1000`；卡侧 `+1000 −200 +20 −820 = 0`。
三个数各管一件事：支出 1020 = 总共加了多少油；收入 20 = 中石化白送的；
结余 −1000 = 自己实际掏的钱。

**MUST NOT** 把 ③ 写成 SETTLEMENT、`costCents`、或勾「不计入收支」——
三者分别会把支出冲掉、二次抵扣、或让结余与净资产差 20。

## 3. 数据模型

新增 `giftRecordId: Long?`（不是 String：`linkedRecordId` / `costRecordId`
都是 Long 主键引用；`paymentGroupId` 才是 UUID 字符串）。
语义单一：**返红包 INCOME → 原成本支出**。
`costCents` / `costRecordId` / `costCategoryId` / `costRootCategoryId`
四列 MUST 全为 null，`discountCents` / `feeCents` MUST 为 null。

`AppDatabase.version` 15→16；沿用第 158 批实施期核查结论：项目稳定版前
**不注册 Migration**（`Migrations.ALL` 保持空数组），
故覆盖安装会开库失败，SHALL 卸载重装再导入备份，
MUST NOT 写成「可直接覆盖安装」。

`giftRecordId` 全链路清单（沿用 §7.115 教训，少一处就静默丢关联）：
`RecordEntity` → `TrashEntryEntity` → `BackupPayload`（带默认值）→
双向 Mapper（`LedgerMappers`）→ 导出构造 → 导入构造 →
`FullCsvCodec` 表头与读写 → `FullCsvPlanner` → `SeedData` 默认值 →
静态断言字段差集。加密信封结构与全量 CSV **格式语义**不变（只增一列）。
旧 15 列备份 SHALL 可导入并升级，缺失列按 null 处理。

## 4. 写路径 `recordGiftRebate`

登记进 `scripts/check_transaction_annotations.py` 的 `WRITE_METHODS`，
`db.withTransaction` 包裹、末尾 `rebuildAllBalancesInternal()`：

```
suspend fun recordGiftRebate(
    originalId: Long,
    amountCents: Long,
    atEpochMilli: Long,
    toAccountId: Long,
    categoryId: Long?, rootCategoryId: Long?,
    counterparty: String, description: String, note: String,
    tagNames: List<String>
): Long?
```

校验：`amountCents > 0`；原流水存在且 `type == EXPENSE`；
到账账户存在、未归档、与原支出同币种；MUST NOT 设「累计 ≤ 原金额」上界
（红包可大于该笔消费，例如加油 200 返 300）。
插入**恰好一条** `RecordEntity(type = INCOME, ...)`，
`toAccountId` = 使用者选的到账账户（默认原支出 `fromAccountId`），
`giftRecordId = originalId`，`timestamp` / `localDate` / `yearMonth`
由 `atEpochMilli` 派生（`LedgerClock.fromEpochMilli`）。
对方 / 描述 / 备注 / 标签默认继承原支出值、表单可改
（沿用第 150 批中奖返款页口径）。任一校验失败整体回滚。

**不做**：不生成 SETTLEMENT、不改动原支出、不写 `excludeFromStats`、
不写四列成本快照、不新增金额列、不新增 RecordType。

## 5. 统一「关联记录」反向展示

四类关联共用一套只读反查 + 整行可点（复用 `RecordDao.byId` 与
`DetailScreen` 的 `actionRow` 二级页；点击后换 `row` 而非新开路由）：

| 派生流水 | 关联列 | 反查结果 |
|---|---|---|
| `SETTLEMENT` | `linkedRecordId` | 被冲减的原支出 |
| 中奖返款 `INCOME` | `costRecordId` | 成本支出 |
| 返红包 `INCOME` | `giftRecordId` | 产生红包的原支出 |
| 权益抵扣同组两条 | `paymentGroupId` | 同组另一条 |

实现要点：
- 新增只读 DAO 按 `giftRecordId` 查原支出摘要（对方 / 金额 / 时间 / 账户），
  以及原支出页「返红包记录」列表（可多条，MUST NOT 套中奖返款的 `LIMIT 1`）
- 详情页统一区块标题「关联记录」，与既有「退款记录」「中奖返款」
  「合成三段」并列但独立，MUST NOT 混进 `SettlementSummary` /
  `PrizeReturnSummary` / `WalletOffsetSummary`
- 整行 `clickable`、触控区 ≥40dp；点进原流水后系统返回回当前详情页
  （沿用第 159 批 `BackHandler` / `actionRow` 保留口径）
- 纯只读展示，MUST NOT 改任何统计 / 余额 / 写路径

## 6. 关于页第 6 条案例（§7.114 口径）

标题：**储值卡返红包怎么记**

```
例：储值卡充 1000，加油花 200\n
返 20 红包再充进卡，可用 820\n
进加油那笔详情页\n
点「返红包 / 赠送」填 20\n
到账选储值卡，时间选充值时刻\n
· 卡侧 4 条逐笔对得上\n
· 卡用完后统计支出 1020\n
· 收入 20，结余 −1000
```

8 行、每行 ≤28 字、转义 `\n`、具体数字 1000/200/20/820/1020；
「详情页」「返红包 / 赠送」「到账」「时间」「统计」逐词与 UI 对齐；
MUST NOT 承载 `giftRecordId` / `costCents` / 「新增购买力」等设计口径，
MUST NOT 混入 `MECHANISMS` 或 `FAQS`。
关于页四块结构、整行可点、`bodyLarge`、`AppFacts.resolve()` 零改动。
同步：`AppFactsTest` 案例数 `assertEquals(5 → 6)` 与短行断言、
`check_about_and_launcher.py` 案例锚点清单追加关键句、
`check_wallet_offset.py` 的案例数断言 5→6。

## 7. 入口与表单

支出详情页「报销 / 退款」「中奖返款」下方并列第 3 个 `TextButton`
「返红包 / 赠送」；沿用第 150/159 批口径：保留 `actionRow`、
二级态挂 `BackHandler`、关闭回详情页不退出 App、成功后 `detailRevision++`。
表单是独立全屏页（二级页壳），MUST NOT 用 `AlertDialog` 嵌套模态壳；
账户用 `AccountSelectDialog`、收入分类用 `CategorySelectDialog`、
标签用 `TagPickerDialog`、时间用 `DateTimeRow` + `LedgerDatePicker` +
`android.app.TimePickerDialog`、金额用 `Cents.fromYuan`；
MUST NOT 出现 `DropdownMenu` / 下拉框，MUST NOT 另写时间组件或时区逻辑。
金额填**毛额** 20，MUST NOT 提供净额输入框。

## 8. 静态契约整体翻转

新增 `scripts/check_gift_rebate.py` 挂 `build.yml` 与 `release.yml`：

- **正面**：`giftRecordId` 全链路、`recordGiftRebate` 登记 `WRITE_METHODS`、
  `costCents` 恒 null、`AppDatabase.version = 16`、入口名、
  四类关联反查、案例第 6 条、`AppFactsTest` 案例数 6、纯 JVM 单测
- **反面**：生成 SETTLEMENT、写 `costCents`、复用 `costRecordId` /
  `linkedRecordId` / `paymentGroupId`、`DropdownMenu`、改 `SettlementNet` /
  `CostNet` / 6 条收支聚合 SQL、案例回 `MECHANISMS`、残留 `version = 15`

**12 个 DB version 白名单/断言翻转清单**（实施轮 MUST 逐个过）：

| 脚本 | 现状 | 改成 |
|---|---|---|
| `check_auto_snapshot_schedule.py` | `13/14/15` | 放行 `16` |
| `check_balance_adjustment.py` | `13/14/15` | 放行 `16` |
| `check_complete_backup_payload.py` | `13/14/15` | 放行 `16` |
| `check_custom_icon_reuse.py` | `14/15` | 放行 `16` |
| `check_extra_amount.py` | `7~15` | `7~16` |
| `check_firefly_mapping.py` | `7~15` | `7~16` |
| `check_prize_return.py` | `14/15` | 放行 `16` |
| `check_settings_tag_ia.py` | `13/14/15` | 放行 `16` |
| `check_stats_merge.py` | `7~15` | `7~16` |
| `check_wallet_offset.py` | `MUST 15` + 案例数 5 | `MUST 16` + 案例数 6 |
| `check_screenshot_ocr.py` | 反面拦 `version = 16` | 改拦 `version = 17` |
| `check_settlement_time.py` | 反面拦 `version = 16` | 改拦 `version = 17` |

另：`check_archive_state.py` 当期白名单登记本 change（四件套轮已做）；
`check_kotlin_strings.py` 转义换行检查；`check_version_single_source.py`
保持「其它脚本零 `0.2.x` 字面量」。

## 9. 改表代价与安装口径

`v0.2.139` Release body SHALL 写明「本批改表（DB 15→16），装前 MUST 先
导出加密备份；覆盖安装开库失败时卸载重装再导入」，
MUST NOT 沿用「可直接覆盖安装」。
从 `v0.2.134`（DB 14）跳装同样失败，沿用第 161 批既有提醒。
包仍用仓库内 debug 密钥签名，勿对外分发。

## 10. 已知遗留（如实登记）

- **红包发放但未充值进卡不记**：卡余额没变，账本无流水；
  使用者若要单独看「红包剩多少」需另建临时 PREPAID 账户并自行两步记账
- **入口语义标签**：新增「返红包 / 赠送」贴切，但旧「报销 / 退款」
  在车险立减金 / 刷卡金返还等场景仍会显示「剩余可报」，
  本批不改旧文案，避免动 3 个活跃 change
- **跨月归集**：红包按 `atEpochMilli` 的到账月进收入，
  与原支出月可能不同；累计恒等式不受影响，分月靠明细与账户余额对账
- **多笔红包**：同一原支出允许多条返红包（MUST NOT 套中奖返款的
  「同一笔只允许一条」）；原支出页「返红包记录」按时间列全部
- **同组两条的反向展示**：`paymentGroupId` 是 UUID 字符串非外键 id，
  反查按 `WHERE paymentGroupId = :gid AND id != :self`，
  MUST NOT 套 `RecordDao.byId`


## 11. 实施期核查修正（2026-12-07，与上文冲突时以本节为准）

**11.1 §4.4 核查不实：DB version 白名单实际是 20 个脚本，不是 12 个。**
`§8` 表按 `grep "version = 15"` 的列式结果只列了 12 个，但全量检查又挂了
8 个用 `("version = %d," % v) in db for v in (...)` 元组写法的脚本：
`check_account_detail_ia.py` / `check_billing_cutoff.py` /
`check_billing_cycle.py` / `check_billing_timeline.py` /
`check_filter_chips.py` / `check_record_layout.py` /
`check_record_tags.py` / `check_virtual_books.py`。
20 个已逐个放行 `16`；`check_billing_timeline.py` 的 `CURRENT`（备份格式）
允许范围保持 11~15，本批不改备份信封版本，MUST NOT 混淆两者。

**11.2 全量 CSV 列名定为 `giftRowKey`。**
`giftRecordId` 是 `Long` 外键（不是 UUID 字符串），必须与 `linkedRowKey` /
`costRowKey` 同构走 `rowIds[...]` 重映射：导出写原支出 rowKey，
导入按 rowKey 换回新分配的 id。`§3` 的「原样透传」和 `backup-restore`
delta 里「MUST NOT 被 rowKey 重映射误改」的语义是
**关联关系正确保留**，不是字面量 id 不变。静态契约锁
`"giftRowKey"` 与 `rowIds[r["giftRowKey"]]`。

**11.3 顺带修掉第 158 批的两处静默丢关联。**
`BackupRecord.toEntity()` 末尾漏了 `paymentGroupId = paymentGroupId`；
`exportSnapshot` 手写 trash `BackupRecord(...)` 同样漏了。
加密备份导出→恢复后同组两条会散成互不相识的流水。
本批在两处一并补 `paymentGroupId` 与新列 `giftRecordId`，
不改信封结构与 CSV 格式语义。

**11.4 写方法签名收敛。**
实现统一为与 `recordPrizeReturn` 同构的
`recordGiftRebate(originalId, giftCents, toAccountId, atEpochMilli,
incomeCategoryId, counterparty, description, note, tagNames)`；
`§4` 草拟的 `amountCents` / `categoryId` / `rootCategoryId` 不采用
（`rootCategoryId` 由 `withResolvedRoot` 解析）。校验收敛到纯 JVM
`engine/GiftRebateRules.validate(...)`，6 条分支 + 恒等式由
`GiftRebateRulesTest` 覆盖；Repository 只调用护栏、不再内联判断。

**11.5 详情页返回栈契约翻转。**
`DetailScreen` 的 `BackHandler(enabled = true, onBack = closeDetail)`
改成 lambda 形式并引入 `relatedStack`：点关联记录时压栈换 `actionRow`，
系统返回先弹回上一个详情页，栈空才 `closeDetail()`。
`check_settlement_time.py` 原锁「恰好 3 个 produceState 挂 detailRevision」
与旧 BackHandler 字面量，本批翻转为「4 个 produceState +
`BackHandler(enabled = true)` + `relatedStack`」。
第 159 批「手势返回不退出 App」的有效性不受影响。

**11.6 关联记录点击路径。**
新增 `RecordDao.recordRowById(id)`，列与 `pagedFiltered` 主列表 SQL
逐项同构（含 `tagNames` 子查询），MUST NOT 手工拼装 `RecordRow`
导致账户名 / 分类名丢失。点击由 `DetailViewModel.rowById` 取回后换
`actionRow` + 压 `relatedStack`，不新开 NavHost 路由。


## 11. 实施期勘误（2026-12-07，v0.2.139）

### 11.1 全量 CSV 用 `giftRowKey` 重映射，不是原样透传

`giftRecordId` 是 **Long 外键 id**，与 `linkedRecordId` 同构，
与 `paymentGroupId`（UUID 字符串）不同。全量 CSV 导入会重新分配流水 id，
直接把旧 id 写回去会指向错误流水。实现按既有 `linkedRowKey` 同构处理：

```
FullCsvCodec.SCHEMAS["records"] 表尾: ..., "paymentGroupId", "giftRowKey"
FullCsvPlanner: giftRecordId = if (r["giftRowKey"].isNullOrBlank()) null
                              else rowIds[r["giftRowKey"]]
```

加密备份 DTO 仍用 `giftRecordId` 原值（DTO 保留原 id），两条链路各自正确。
`backup-restore` delta Scenario 的「原样透传、MUST NOT 套 rowKey 重映射」
语义应读作「CSV 层按 rowKey 重映射到新 id，MUST NOT 把旧 id 硬写回去」；
归档合并时以本节为准，MUST NOT 被读成实现偏离。

### 11.2 顺带修复第 158 批 `BackupRecord.toEntity()` 漏带 `paymentGroupId`

实施期核对备份链路时发现 `LedgerMappers.BackupRecord.toEntity()` 未映射
`paymentGroupId`（`toDto()` / `toTrash()` / `toRecord()` 都有）。
加密备份导出 → 恢复后同笔支付组关联会静默丢失。
本批补齐该行并加代码注释留痕，属既有 bug 修正，不改任何统计口径。

### 11.3 双 workflow 挂载缩进

`check_gift_rebate.py` 首次挂 `.github/workflows/build.yml` / `release.yml`
时比相邻 `python3 scripts/...` 行少 2 空格，YAML 解析失败 →
两个 run（`47789822279` / `47789819925`）无 jobs 直接 failure。
`59535e90` 对齐缩进后 `47791093773` / `47793063402` / `47793098506` 全绿。
这是 workflow 语法错误，不是业务代码或静态契约的问题。

### 11.4 反向展示的实现落点

统一「关联记录」区块在 `RecordDetailPage`，`DetailViewModel` 产出
四类关联的只读摘要；按 id 取回完整明细行复用
`RecordDao.byIdForDetailRow`（列与 `pagedFiltered` 主列表 SQL 同构，
含 `tagNames` 子查询，MUST NOT 手工拼 `RecordRow` 丢账户名 / 分类名）。
`paymentGroupId` 反查用既有 `recordsByPaymentGroup(groupId)` 排除自身，
不套 `byId`。原支出侧「返红包记录」用 `giftRebateLinksFor(originalId)`
返回列表（可多条），MUST NOT 套中奖返款的 `LIMIT 1`。


## 12. 真机回归修正（第 164 批，v0.2.140）：编辑派生流水丢关联

### 12.1 现状核查（已读远端 `8051fde` 代码）

`RecordEditorViewModel.save()` 第 639 行编辑态**全新构造**
`RecordEntity(...)`，只传 18 个字段；`Repository.updateRecord()` 第 346 行是
`recordDao.update(withResolvedRoot(record))`，Room 全字段覆盖写回。
用正则比对 `RecordEntity` 25 个字段与构造体，漏掉 **8 列**：

| 漏列 | 后果 |
|---|---|
| `giftRecordId` | 返红包 INCOME 关联消失（使用者真机发现）；原支出页「返红包记录」与派生侧「关联记录」都没了 |
| `linkedRecordId` | 退款 SETTLEMENT 关联消失：原支出页「已退累计 / 剩余可报」归零，`settlementTotalFor` 累计限额可被绕过反复退款；统计净额不受影响（SQL 按 `type` 聚合） |
| `costCents` / `costRecordId` / `costCategoryId` / `costRootCategoryId` | 中奖返款 INCOME 四列快照丢失：`costTotalsForCurrency` 按 `costCents IS NOT NULL` 聚合 → **`CostNet` 净收入/净支出统计漂移**；`prizeReturnFor` 查不到 → 同一原支出可再发起一次返款；中奖返款摘要消失 |
| `paymentGroupId` | 权益抵扣同组两条散开，详情页「合成三段」消失（统计不变，两条都是普通 EXPENSE） |
| `currencyCode` | 非 CNY 流水编辑后被重置为 `CNY`，按币种聚合串数据 |

这是**同型 bug 的漏网**：第 128 批修过一次，注释原话「否则『只改分类、
直接保存』会把它们整行写成 null」，但只把 `importSource` / `sourceId`
两列回填进 `EditorState`，没覆盖关联列。
`Repository.applyBulkTargets()` 第 362 行反而写对了（`entity.copy(...)`）。

### 12.2 修法：`existing.copy()` 单一出口

- 编辑态（`editingId != null`）先 `val existing = recordDao.byId(editingId)
  ?: return "流水不存在"`，再基于 `existing.copy(可编辑字段…)` 生成 entity；
  新建态仍走 `RecordEntity(...)` 构造，第 128 批来源归一化逻辑零改动
- 抽纯 JVM `core/record/EditorEntityMerge.kt`：
  `fun applyEditable(existing: RecordEntity, patch: EditablePatch): RecordEntity`
  内部就是 `existing.copy(...)`；抽出只为让纯 JVM 单测能真测「8 列不变」，
  不引入第二套写路径、不改 `updateRecord`
- `EditablePatch` 只含 18 个可编辑字段（含 `normalizedSource` 两列），
  **8 列关联 MUST NOT 进 patch**：它们由 `existing` 原样带过来
- `withResolvedRoot` / `setRecordTags` / 分期计划原地更新逻辑全部零改动；
  `Repository.updateRecord` 零改动
- **MUST NOT** 把 8 列塞进 `EditorState` 逐个回填：每加一列要改
  `EditorState` / `load()` / `save()` 三处，正是这次漏的根因

### 12.3 已丢数据不自动恢复

8 列都是**唯一指向原流水**的字段，丢了之后没有可靠线索反推；按时间+金额
相似度猜测会违反铁律 2「账要算得准」。本批只修代码防今后再丢，
真机上已编辑过的那笔由使用者重录（使用者第 2 项拍板「只修代码、真机重录」），
MUST NOT 顺带做「手动补关联」入口。

### 12.4 备份 / 全量 CSV 核查结论（使用者第 2 问）

**加密备份 `.ledgerbak`：信息全的** ✓
`exportSnapshot()` 的 records 走 `toDto()`、trash 手工构造逐列带齐
（四类关联 + `currencyCode` 全在）；`importBackup()` 走 `toEntity()` +
`toTrash()`，关联 id 原值保留，不因 id 重分配而断；第 158 批漏带的
`paymentGroupId` 已于第 163 批补齐。

**全量 CSV：关联列本身全的**，表头 / 导出行 / `FullCsvPlanner` 解析四类关联
齐备，`costRowKey` / `linkedRowKey` / `giftRowKey` 都按 `rowIds` 重映射到新 id。
两个**已知边界**按使用者第 3 项拍板只登记、不动格式语义：

1. CSV `tables` 只有 8 张表、**不导出回收站**（既有设计，加密备份才有 trash）；
   CSV 恢复后回收站为空
2. `recordKeys` 只含有效流水，若关联的原支出**已进回收站**，导出时三个
   RowKey 判空输出 `""` → CSV 恢复后该关联丢；加密备份不受影响

另：若派生流水在导出前已被编辑（12.1 的 bug），备份里本来就没有关联——
这是编辑 bug 的后果，不是备份链路缺陷。

### 12.5 静态契约与兼容清单

新增 `scripts/check_editor_preserves_links.py` 挂 `build.yml` / `release.yml`：

- **正面**：`EditorEntityMerge.applyEditable`、`existing.copy(`、
  `recordDao.byId(editingId)`、8 列关联名出现在 merge 语义注释 / 单测断言里、
  纯 JVM `EditorEntityMergeTest` 存在、`version_contract.py` 为 `0.2.140`
- **反面**：编辑分支残留 `val entity = RecordEntity(`、
  `EditorState` 里出现 8 列关联字段、`updateRecord` 被改成按列 patch、
  CSV 表头删掉三个 RowKey

**实施时 MUST 逐个复核的既有锚点**（6 个脚本读 ViewModel）：

| 脚本 | 锚点 | 兼容写法 |
|---|---|---|
| `check_record_source.py` | `importSource = normalizedSource.importSource` / `countByImportSourceExcept(...)` | 两行原样保留在 patch 构造处 |
| `check_extra_amount.py` | `discountCents = discountCents, feeCents = feeCents`（Mapper ≥4 处） | 不动 Mapper |
| `check_installment.py` | `plans.filterNot { it.recordId == editingId }`、禁 `&& editingId == null` | 分期段零改动 |
| `check_prize_return.py` | Repository 写段 `RecordEntity(` 计数 1 | 不动 Repository |
| `check_text_intake.py` | 草稿态 `importSource` / `discountCents` 锚点 | 不动草稿链路 |
| `check_virtual_books.py` | 只读 ViewModel 存在性 | 无冲突 |

### 12.6 版本与安装口径

`v0.2.140`，**零改表**（DB 仍 16）、同签名，从 `v0.2.139` 可直接覆盖安装；
从 `v0.2.134`（DB 14）跳装仍会开库失败，沿用第 163 批提醒。
Release body MUST NOT 写成「改表 / 卸载重装」。
第 163 批 delta 里「版本升 `0.2.139`」是首版留痕，本修正出 `0.2.140`；
归档合并时两条按批次留痕，现行版本以 `version_contract.py` 单一真相为准。

### 12.7 真机验收（留白，见 `docs/真机验收待确认清单.md` 第 164 批）

改返红包 / 退款 / 中奖返款 / 同组两条 / 非 CNY 流水的分类或时间后，
关联、摘要、统计、币种均不变；编辑修复后重新导出加密备份与全量 CSV，
恢复关联仍在；覆盖安装冷启动正常。


### 12.8 实施期勘误：smart cast 与契约锚点

首次 push CI 挂在 `compileDebugKotlin`：
`RecordEditorViewModel.kt` 的 `editingId` 是 `var`（可变属性），
Kotlin 在 `if (editingId != null)` 分支里**不做 smart cast**，
`recordDao.byId(editingId)` 报
「Smart cast to 'Long' is impossible, because 'editingId' is a mutable
property that could be mutated concurrently」。
改为显式 `recordDao.byId(editingId!!)`（分支内已判非空，安全）；
`check_editor_preserves_links.py` 的正面锚点相应由
`recordDao.byId(editingId)` 放宽为 `recordDao.byId(editingId`，
兼容 `!!` 写法。`tasks §12.2` 的 `recordDao.byId(editingId)` 描述
按本勘误读作「显式非空断言取回原实体」。
