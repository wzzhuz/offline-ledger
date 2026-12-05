# ledger-transactions delta（第 147 批）

## MODIFIED Requirements

### Requirement: SETTLEMENT 作为独立流水类型且余额联动复用既有算法

`toAccountId` SHALL 为**退款到账账户**：默认取原支出 `fromAccountId`（原路退回），
使用者可在退款弹窗改为其它账户。系统 MUST 校验到账账户存在且币种与原支出
`currencyCode` 一致，不一致 MUST 拒绝且不写入任何流水。
`fromAccountId = null`、`linkedRecordId = 原流水 id`、
金额恒为正整数分、以及「MUST NOT 修改 `aggregateAccountDeltas` /
`LedgerEngine` / `rebuildAllBalancesInternal()`」保持不变。

> 第 147 批显式翻转：旧 Requirement 写死「`toAccountId = 原支出账户`」，
> 主 spec 已加修订说明留痕，旧文不删除。

##### Scenario: 到账账户改为其它账户

- **GIVEN** 银行卡支付 500 元车票支出，微信零钱与银行卡同为 CNY
- **WHEN** 发起 470 元退款并把到账账户改为微信零钱
- **THEN** 生成 SETTLEMENT 470，`toAccountId` = 微信零钱
- **AND** 银行卡 −500 / 微信 +470，净支出 30、收入不增加

##### Scenario: 跨币种到账账户被拒

- **GIVEN** 原支出 CNY，账本存在 HKD 账户
- **WHEN** 选该账户或绕过 UI 直接传其 id
- **THEN** 拒绝写入、余额不变；账户选择器 MUST NOT 列出它

### Requirement: linkedRecordId 支持明细展示成对关系

原支出的只读详情页 SHALL 逐笔展示关联退款（金额 / 时间 / 到账账户），
并显示「已退累计」与「剩余可报」。三者 MUST 来自同一查询组装，
MUST NOT 由 UI 按行数推算。SETTLEMENT 自身详情页 MUST 保持只读。

##### Scenario: 多次部分退款逐笔可见

- **GIVEN** 一笔 100 元支出，先后退款 30 与 70
- **WHEN** 打开原支出详情页
- **THEN** 逐笔列出两行，「已退累计 100」「剩余可报 0」
- **AND** 净支出 0、收入不增加

## ADDED Requirements

### Requirement: 退款到账账户选择复用唯一账户选择器

退款弹窗的「更改」SHALL 复用 `ui/components/AccountSelectDialog`，
MUST NOT 新建第二份账户下拉或复制选择器源码。
账户候选 MUST 过滤为同币种、未归档账户；
模态壳 MUST NOT 嵌套（选账户时先收起 `AlertDialog`，选完重开且金额 state 不丢）。

##### Scenario: 选账户不丢已输入金额

- **GIVEN** 退款弹窗已填 470.00
- **WHEN** 点「更改」选完到账账户返回
- **THEN** 金额仍为 470.00，确认后按新到账账户写入
