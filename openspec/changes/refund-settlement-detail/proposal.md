# refund-settlement-detail（第 147 批 · v0.2.123）

## Why

使用者场景：买车票 500 元，退票扣手续费 30、实退 470，钱退到微信零钱而非原银行卡。
核查后发现本项目已有完整退款机制（`SETTLEMENT` + `linkedRecordId` + 多次部分退款），
但有两处真实缺口：

1. `recordSettlement()` 把 `toAccountId` 写死为 `original.fromAccountId`，
   只能原路退回；到账别的账户必须先退款再补一笔 `TRANSFER`，多记一笔、对账更绕。
2. `linkedRecordId` 一直存着、`settlementTotalFor()` / `remainingSettlement()` 都在，
   但原支出只读详情页**没有渲染**关联退款，用户看不到「已退多少、还剩多少、每次退到哪」。

第 146 批答疑里把第 2 点错判为「没有多次部分退款」，本批一并更正：
多次任意金额部分退款一直支持，缺的只是可视化。

## What Changes

### 1 退款到账账户可改，默认原路

- `recordSettlement` 增加 `toAccountId: Long? = null`，null = 原支出账户。
- 退款弹窗新增一行「到账账户：xxx · 更改」，点「更改」收起 AlertDialog →
  开既有 `AccountSelectDialog`（第 83 批账户选择唯一出口）→ 选完重开弹窗，金额不丢。
- 只列**同币种、未归档**账户；Repository 内再校验一次币种，防绕过 UI。
- 主 spec 571 条「`toAccountId = 原支出账户`」显式 MODIFIED 并留痕，旧文不删。

### 2 原支出详情页「退款记录」块

- `RecordDao` 新增 `settlementLinksFor(originalId)`，一次 LEFT JOIN 带回到账账户名/尾号。
- `SettlementSummary` 单一出口组装「逐笔 rows / 已退累计 / 剩余可报」，
  UI MUST NOT 自行按行数推算。
- 只在 `EXPENSE` 且有关联退款时渲染；SETTLEMENT 自身详情页仍只读。

### 3 不改

表结构 `version 13`、`Migrations.ALL`、备份 `CURRENT 13` 与全量 CSV 格式
（`toAccountId` 是既有列，DTO 已带）、`aggregateAccountDeltas` / `LedgerEngine` /
余额重算、`StatRules.SQL_STAT_RELEVANT`、净支出 = 毛支出 − SETTLEMENT、
累计上限「已报 + 本次 ≤ 原支出」、金额恒正、SETTLEMENT 不走手工记一笔、
4 Tab、三条铁律、零新增依赖与权限。

**Q5 登记不修**：生成的 SETTLEMENT 仍 `excludeFromStats = false`，
若原支出勾了「不计入收支」，两边统计口径会打架。本批不扩范围，留待单独拍板。

## 验收（真机）

- 车票 500 → 退款 470 改到账微信零钱后，银行卡 −500 / 微信 +470 各自正确，
  统计净支出 30、收入不增加、分类沿用原分类。
- 原路退款零回归；跨币种账户不出现在选择器；同一笔连退两次后详情页逐笔与累计正确。
- 旧 SETTLEMENT 数据、旧加密备份 / 全量 CSV 包恢复零回归。
