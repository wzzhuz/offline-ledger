# 设计：中行流水导入与期初余额自动前移

## 1. 输入契约

App 只吃**使用者本机离线转出的 UTF-8 文本**（CSV 或 TSV，带 BOM 可）。
不读加密 PDF、不接收查看密码。理由见 §9 方案 ①。

### 中行「交易流水明细清单」列（按列名定位，顺序无关）

| 中行列 | 用途 |
|---|---|
| 记账日期 / 记账时间 | `date`（YYYY-MM-DD）；时间并入派生幂等键 |
| 币别 | 人民币 → `CNY`；非 CNY 整批提示（不做汇率折算） |
| 金额 | 恒正、去千分位、元两位小数 → `Long` 分 |
| 余额 | **交易后余额**，逐行余额链自检 + 反推交易前余额 |
| 交易名称 | 方向兜底（含「支出/转出/借」→ EXPENSE；「收入/转入/存入/贷」→ INCOME） |
| 渠道 / 网点名称 / 附言 | 拼进 `note` |
| 对方账户名 / 对方卡号·账号 / 对方开户行 | `counterparty`；`**` / `----` 读空 |

页眉可供交叉校验：`交易区间`、`行数`、`借方发生数`、`贷方发生数`、`页数`。
多页重复表头与末页 `END` 行 MUST 跳过；`----` / `**` MUST 读空串。

### 映射到既有 16 列 `CsvRow`

`date / type / amount / account / categoryRoot / category / note / currencyCode /
counterparty / importSource=BOC / sourceId=<派生> / description / cardLast4 /
discount="" / fee="" / tags=""`。

`account` 与 `cardLast4` MUST 来自预览里使用者选中的本机账户，
按 `(name, cardLast4)` 复合匹配；同名多卡未指定尾号 MUST 报错整批拒，MUST NOT `firstOrNull`。

## 2. 方向判定与三道自检

1. **余额链**（主）：`diff = balance_i − balance_{i−1}`；
   `|diff|` MUST 等于金额列分制值；diff<0 → EXPENSE，diff>0 → INCOME。
   首行无前序余额时用「交易名称」兜底，并反推 `prev = balance_1 ∓ amount_1`。
2. **汇总**（辅）：支出合计 MUST = 借方发生数，收入合计 MUST = 贷方发生数，
   数据行数 MUST = 行数。
3. **起点**（辅）：`B₀ = B − Δ_R` MUST 等于首行反推的 `prev`。

任一道不自洽 → 整批拒绝、账本零改动，错误带页号 / 行号。

**理由**：中行金额列不带正负号，只靠交易名称会被「转账支出 / 转账收入」等文案骗；
余额是自校验字段（pdfplumber 官方 bank-statement recipe 同款思路）。

## 3. 核心公式与事务

```
Δ_R = Σ(收入分) − Σ(支出分)        # 该账户、该批次
B₀  = B − Δ_R                      # B = 当前 initialBalanceCents
D₀  = 导入区间最早交易日（yyyyMMdd）
```

导入后账面 = `B₀ + Δ_R + 原有流水 + 校准` = `B + 原有流水 + 校准`，逐分不变。

```
db.withTransaction {
  更新 accounts.initialBalanceCents / initialBalanceDate
  → 逐行 recordDao.insert(withResolvedRoot(...)) + bindTags
  → rebuildAllBalancesInternal()
}
```

- MUST NOT 直接写 `balanceCents`（可重建缓存）。
- MUST NOT 拆成两个事务；任一行非法 / 账户歧义 / 校验失败 → 整体回滚。
- 沿用 `importRecords` 的去重与 `findImportCandidates` 疑似匹配，不新开写余额分支。

**样例验算**：B=888.88 元（起算日 2016-05-06），唯一支出 9999.99 元
→ Δ_R=−9999.99 → B₀=10888.87 元，D₀=2016-05-05；
导入后 10888.87 − 9999.99 = 888.88 ✅

## 4. 幂等与重叠

- 派生键：`BOC|<cardLast4>|YYYYMMDDHHmmss|<amountCents>|<balanceCents>|<交易名称>`。
  中行无稳定流水号，靠组合键；`importSource="BOC"` 进 `(importSource, sourceId)` 唯一键。
- 重复导入同一份 → `countByImportSource` 命中，`written=0`，期初 MUST NOT 再改一次。
- 与已有流水重叠 → 复用「金额 + 账户 + ±1 天」疑似匹配，预览逐笔勾选「跳过 / 仍导入」，
  MUST NOT 自动合并或删除。

## 5. 与起算日 delta 的边界

`add-account-initial-balance-date` 归档后，`specs/ledger-transactions` 会有
「起算日 MUST NOT 参与运算」「系统 MUST NOT 因起算日晚于已有最早流水而拦截或自动修正」。
本 change 用一份 **MODIFIED** 写完整文本，只加一个例外：

> 仅「导入中行流水」在**预览二次确认后**的单事务内，SHALL 显式改写
> `initialBalanceCents` 与 `initialBalanceDate`；
> 后台、冷启动、其它导入路径、按日期切段算法 MUST NOT 改写。

起算日仍是纯标注，不进 `LedgerEngine` / 统计 SQL / `SettlementNet` / `CostNet` / 账单周期。

## 6. 对账锚点

默认复用 FF3「覆盖」口径：真相源改写后锚点后账面余额随 `rebuildAllBalancesInternal()` 变化，
预览 MUST 显式提示「已对账余额将随起点前移变化」。
MUST NOT 自动生成 `BalanceAdjustment`、MUST NOT 写虚拟支出、MUST NOT 改锚点两列本身。
使用者若在实施前拍板「差额调整」，以 MODIFIED 收口。

## 7. 备份 / 隐私

- 改写的期初与起算日沿用既有 `BackupPayload.BackupAccount` / `FullCsvCodec` accounts 表头 /
  `LedgerMappers` 双向转换，**格式语义零改动、不新增列**；加密备份 / 自动快照 / 全量 CSV 包往返不丢。
- 查看密码、PDF 原文、中间文本文件 MUST NOT 进 App、Room、备份、CSV、日志、SharedPreferences。
- 零 `INTERNET`、零新增 Gradle 依赖、零新增 `uses-permission`、零权限申请。

## 8. 静态契约

新增 `scripts/check_boc_import.py`，挂 `build.yml` 与 `release.yml`：

- **正面**：`BocStatementCodec` 纯 JVM、`withTransaction` 单事务、末尾 `rebuildAllBalancesInternal()`、
  `importSource="BOC"`、预览含 B₀ / D₀ / Δ_R / 校验摘要、`version = 17`、`Migrations.ALL` 空、
  双 workflow 挂载、纯 JVM 单测覆盖样例与三道自检。
- **反面**：起算日进 `LedgerEngine` / 统计 SQL、`balanceCents` 被直接写、生成 `BalanceAdjustment`、
  引 PDF 库 / `INTERNET`、密码落盘、改 `FullCsvCodec` 表头、`firstOrNull` 账户匹配、
  注册 Migration、`check_*.py` 的 DB 白名单漏翻 17。

## 9. 考虑过的其他方案

| 方案 | 结论 | 原因 |
|---|---|---|
| ① App 内直接读加密 PDF + 输查看密码 | ❌ 否决（对齐 1A） | 要引 PDF 解析库 + 密码 UI；密码进 App 边界复杂；敏感数据的解密留在使用者本机离线完成，App 只吃文本 |
| ② 本地转文本后 App 解析 | ✅ 采用 | 零新增依赖、复用 `CsvCodec` 引号状态机与 16 列模板、密码不进 App |
| ③ 直接用首行交易前余额覆盖期初 | ❌ 否决（对齐 2B） | 少一道交叉校验；PDF 缺页 / 漏行会静默写错真相源 |
| ④ Δ 反推 B₀ + 余额链/汇总交叉校验 | ✅ 采用（对齐 2A） | 三道自检任一失败整批拒，逐分可证 |
| ⑤ 复用 FF3 三态由预览选 | ⏸ 本批不做 | 三态是 FF3 迁移语义；本批只做「前移」一种，避免一个入口两种语义（活文档 §7.18） |
| ⑥ 转账类生成 `TRANSFER` 双账户 | ⏸ 本批不做（对齐 3A） | 对方账户在样例中脱敏、无稳定对手账户，扩模板代价大；本批统一 EXPENSE/INCOME，预览可改分类 |
| ⑦ 全部字段留手动指定 | ❌ 否决（对齐 3C） | 违背「记账不能变慢」，批量补历史不该逐笔手填 |
| ⑧ 起算日取用户填的区间起始日 | ❌ 否决（对齐 4B） | 区间末日 / 无交易区间会写伪日期；取最早交易日可证 |
| ⑨ 静默自动改期初、无预览 | ❌ 否决 | 违反「账要算得准」；FF3 三态经验已证伪 |
| ⑩ 余额校准 / 虚拟支出补差 | ❌ 否决 | 在 `project.md` 永久不做清单，且掩盖真相源 |
| ⑪ 让 `initialBalanceDate` 参与运算、按日期切段 | ❌ 否决 | 与现行 delta 冲突，引入第二套时间口径 |
| ⑫ 直接改 `balanceCents` | ❌ 否决 | 可重建缓存，不是真相源 |
| ⑬ 在线解锁 / 在线转 CSV | ❌ 否决 | 触「数据是你的」红线 |
| ⑭ 并入 `add-account-initial-balance-date` 一起收口 | ❌ 否决（对齐 5B） | 该 change 已发版、tasks 带留痕；混在一起会让归档与发版边界糊掉 |

## 10. 真机未验（留白，组级确认由使用者给）

日期 / 金额在预览里不挤、SAF 选择器能选中转出的文本、多页 PDF 转文本后表头重复是否跳净、
`**` / `----` 脱敏占位、锚点账户提示可读性、导入后资产页与统计页零回归。
CI 全绿 MUST NOT 替代真机观感。
