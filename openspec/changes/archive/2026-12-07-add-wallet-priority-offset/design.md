# 设计：权益钱包优先抵扣

## 1. 经济口径（本批最易写错的地方，MUST 先定）

把「立减金 / 返现」当作**资产形态变化**，不是折扣：

| 步骤 | 信用卡账户 | 立减金账户 | 统计支出 | 净资产 |
|---|---|---|---|---|
| 车险 5000 | −5000 | 0 | +5000 | −5000 |
| 返 1000（SETTLEMENT 到账立减金） | −5000 | +1000 | −1000 → **4000** | −4000 |
| 消费 200，立减金充足 | −5000 | −200 | **+200** | −4200 |
| 消费 200，余额仅 30 | −5170 | −30 | **+200** | −4400 |

**统计支出 = 原价（全额），不是实付。** 理由：1000 的返还已经在车险那笔
通过退款净额冲掉了；花掉权益是真实开销，若这里再按「实付 170」记，
1000 会被减两次，且立减金账户少减 30 → 净资产与统计结余漂移。
这与 `ExtraAmountRules` 的「优惠」语义（实付 + 优惠 = 原价，
统计只认实付）**方向相反**，正是必须新建能力而不是复用优惠字段的根因。

**账户分别对账**：信用卡账户明细对齐银行（车险只有 `−5000` 一条，
100% 抵扣消费零流水）；立减金账户明细对齐支付宝立减金。
MUST NOT 要求「两个账户流水条数相等」—— 权益账户是账本内部资产，
不是银行账户。这与第 150 批彩票场景「两个真实银行账户逐笔相等」不同。

## 2. 数据模型：新增「同笔支付组」列

- `RecordEntity` 新增 `paymentGroupId: String? = null`（UUID 字符串，同组两条共享），
  `TrashEntryEntity` 同步；`AppDatabase.version` 14 → **15**。
  **实施期核查修正**：本项目自第 23 批起稳定版前一律**不注册 Migration**
  （`Migrations.ALL` 保持 `emptyArray()`、`MigrationContractTest.ALL.isEmpty()`
  零改动），故本批沿用既定口径：改表后覆盖安装会开库失败，
  MUST 卸载重装再导入备份，Release body MUST 写明。
- 全链路 MUST 过：`BackupPayload`（备份 DTO，新字段带默认值兼容旧备份）、
  `FullCsvCodec` 表头与读写、`FullCsvPlanner` 解析、`LedgerMappers`、
  `SeedData` 默认值、静态契约。`paymentGroupId` 是 UUID 字符串**不是外键 id**，
  CSV 原样透传即可，MUST NOT 套 `rowKey → newId` 重映射。
- **MUST NOT 复用** `linkedRecordId`（SETTLEMENT → 被冲减原支出）或
  `costRecordId`（返款 INCOME → 成本支出）。两者方向相反、
  金额含义不同；塞第三种语义会让详情页「退款记录」「中奖返款摘要」
  互相串台（第 150 批「一字段两义」教训）。
- 改名/清理/回收站：`paymentGroupId` 必须与记录一起走，删一条时同组另一条
  MUST NOT 跟着删；详情页按 groupId 查询合成展示。

## 3. 写路径

新增 `LedgerRepository.recordWalletOffset(...)`，登记进 `WRITE_METHODS`：

```
recordWalletOffset(
  originalCents,          // 账单原价（正整数分）
  walletAccountId,        // 权益账户，限 PREPAID / 未归档 / 同币种
  actualAccountId,        // 实付账户（信用卡等）
  atEpochMilli, categoryId, rootCategoryId,
  counterparty, description, note, tagNames
): Long?                  // 返回主流水 id
```

事务内：

1. 校验 `originalCents > 0`、两账户存在、同币种、权益账户未归档。
2. `walletBalance = accountDao` 当前余额真相源；
   `walletUsed = min(walletBalance, originalCents)`
   （MUST NOT 透支，MUST NOT 用 `initialBalanceCents` 代替当前余额）。
3. `actualCents = originalCents − walletUsed`。
4. **walletUsed == originalCents（100% 抵扣）**：插 **1 条** `EXPENSE`
   `amountCents = originalCents`、`fromAccountId = walletAccountId`。
5. **否则（混合）**：插 **2 条** `EXPENSE` ——
   权益条 `walletUsed` 挂权益账户、实付条 `actualCents` 挂实付账户，
   两条共享同一个 `paymentGroupId`、同一时间 / 分类 / 对方 / 描述 / 备注 / 标签。
6. `bindTags` 逐条绑定；`rebuildAllBalancesInternal()`；任一校验失败整体回滚。

两条都是**普通 EXPENSE**，因此 `StatRules` / 6 条收支聚合 SQL /
`SettlementNet` / `CostNet` / 分类切片 / 预算 / 趋势 **全部零改动**，
统计自然等于原价之和。MUST NOT 为权益抵扣新开统计分支。

## 4. UI

- 记一笔 EXPENSE 表单新增「用权益账户抵扣」入口，放在「优惠 / 分期 /
  标签 / 模板」同族 chips 栏（第 128 批来源排布口径），
  点开用现成 `AccountSelectDialog` 选 PREPAID 账户；
  **MUST NOT 用下拉框**（第 151 批真机吐槽过）。
- 账户列表限定 `AccountType.PREPAID`、未归档、与实付账户同币种。
- `CategorySelectDialog` / `TagPickerDialog` / `DateTimeRow` 全部复用现成件；
  分类、对方、描述、备注、标签两条流水共享一份输入。
- 预览 MUST 明确显示「原价 200 / 立减金 30 / 实付 170」再让保存，
  MUST NOT 静默拆两条。
- 明细列表仍显示两条（对齐账户流水）；**详情页**按 `paymentGroupId`
  合成显示「原价 / 权益抵扣 / 实付」，与单条详情共用 `bodyLarge` 字号。

## 5. 关于页案例（§7.114）

`CASE_STUDIES` 第 5 条（index 4），标题「立减金怎么记」：

```
例：车险 5000，返立减金 1000
先建「充值 / 储值卡」账户
车险支出 5000，信用卡
点「报销 / 退款」填 1000
到账选立减金账户
· 统计车险开销 4000
· 信用卡明细只有一笔
消费时选「用立减金抵扣」
· 余额逐笔自动减，不用手调
```

9 行、每行 ≤28 字、转义 `\n`；含 5000 / 1000 / 4000 具体数字；
「充值 / 储值卡」「报销 / 退款」「到账」「统计」「明细」「用立减金抵扣」
与 UI / 账户类型逐词对齐。MUST NOT 写「原价」「paymentGroupId」等设计口径。

**分工边界**：第 157 批已把案例数 3→4 并追加「刷卡金返还怎么记」。
本批只在其上追加第 5 条，把 `AppFactsTest` 与
`check_about_and_launcher.py` 的断言 4→5，
MUST NOT 重复改第 157 批的锚点。

## 6. 不改的东西

`ExtraAmountRules`（优惠仍是实付口径）、`recordSettlement` /
`recordPrizeReturn`、中奖返款四列快照、`SettlementNet` / `CostNet` /
`StatRules`、`aggregateAccountDeltas` 余额真相源逻辑、备份信封结构、
全量 CSV **格式语义**（只加一列）、关于页四块与路由、4 Tab、
零新增 Gradle 依赖与权限。

## 7. 版本与发版

`v0.2.135`。**改表**：装前 MUST 先导出加密备份；覆盖安装开库失败时
按「卸载重装再导入」处理，Release body MUST 写明，
MUST NOT 沿用「可直接覆盖安装」。
出包后按 commit sha 用 Trees API 逐文件比对远端 blob 一致。

## 8. 限制与遗留

- 立减金 1000 仍使用「报销 / 退款」入口（既有 UI 原词），
  语义是返现权益而非退款；详情页会常驻「剩余可报 4000」。
  本批不改文案（避免动 3 个活跃 change 与既有契约），
  **登记为已知语义瑕疵**，后续若要专用入口需另开 change。
- 权益账户余额来自账本自身；支付宝若额外发放/过期/回收，
  仍需「余额调整」校准一次，本批不做自动同步。
- 不支持一个权益账户同时抵多笔、不支持跨币种、不支持部分退款式回冲。
- 真机上 chips 栏是否挤、合成详情页字号、权益账户建立流程，沙盒验不了。
