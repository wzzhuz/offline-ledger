# 第 157 批：报销 / 退款可指定时间 + 刷卡金返还案例

> change-id：`allow-settlement-time-pick`
> 状态：**已实现并出包**（v0.2.134 / `8b5d515`）；push CI 与 release 全绿，APK 已上传坚果云。
> 真机逐项验收仍留 `[ ]`，按组级确认口径回填；本 change 尚未归档。

## Why

使用者真机发现两件事：

1. **退款时间被写死**：信用卡「唯您尊享 1% 抵扣通用刷卡金」在账单里有独立流水
   （`-¥0.18 / 已入账 / 交易模式 刷卡金返还`），使用者确认**应还款直接减少**，
   因此正确的记法是从对应消费的详情页点「报销 / 退款」填 0.18、到账选同一张卡。
   但 `DetailViewModel.settle()` 传的是 `System.currentTimeMillis()`，退款对话框
   也只有「金额 + 到账账户」两个控件，生成的 SETTLEMENT 时间永远是当前时刻，
   **与银行那条独立流水的时间对不上**。这是真 bug，不是使用方式问题。
   `LedgerRepository.recordSettlement` 的签名里早就有 `atEpochMilli`，
   只是 UI 层没接出来。
2. **案例缺位**：关于页 `AppFacts.CASE_STUDIES` 现有 3 条（中奖返款 / 报销退款 /
   余额调整），没有「刷卡金返还」这种小额多次、应还款直接减少的场景。

本批只做两件小事：把退款时间接成可选日期+时间、补一条案例。
不改统计口径、不改写库路径、不改表。

## 使用者拍板（2026-12-06）

| # | 结论 |
|---|---|
| 场景 2 事实 | 应还款**直接减少** 0.18 → 记 SETTLEMENT 成立 |
| 退款时间 | 参考中奖返款，可选日期和时间 |
| change 拆分 | 拆两个：本批小修先出，权益钱包（C 方案）单独四件套 |
| 案例 | 场景 2 随本批加；场景 1（立减金）随 C 批加，**两条都进关于页** |
| 版本 | `v0.2.134`，零改表可直接覆盖安装 |

## 五项对齐结论

### 1 要解决什么

退款流水时间 MUST 能对齐银行独立流水；「1% 刷卡金返还」有可照抄的案例。

### 2 改什么 / 不改什么

**改**：退款对话框加时间选择（复用现成 `DateTimeRow` / `LedgerDatePicker` /
`TimePickerDialog`）；`DetailViewModel.settle()` 接 `atEpochMilli`；
`AppFacts.CASE_STUDIES` +1 条；`check_about_and_launcher.py` 案例锚点；
`AppFactsTest` 案例数与标题列表；静态契约；版本 `0.2.134`。
**不改**：`recordSettlement` 签名与写库逻辑、`SettlementNet` / `CostNet`、
既有 6 条收支聚合 SQL、`ExtraAmountRules`、中奖返款时间组件与四列快照、
关于页四块结构 / 整行可点 / 详情页、备份与全量 CSV 格式、表结构、
3 个活跃 change。

### 3 关键约束

金额恒正 Long 分；退款累计 MUST ≤ 原支出、到账账户同币种（既有 Repository 校验，
MUST NOT 因加时间而放宽）；时间默认当前时刻、可改日期与时间、MUST 传进写库
（MUST NOT 只在 UI 显示不落库）；案例按 §7.114 —— 具体数字、转义 `\n` 拆
6~9 行、每行 ≤28 字、词与 UI 逐词对齐、`AppFacts` 单一真相、跑
`check_kotlin_strings.py`；零改表可直接覆盖安装。

### 4 验收标准（可测）

- 退款对话框出现日期与时间选择，选 2026-12-01 12:14 后 SETTLEMENT 的
  `localDate` / `timestamp` 与之一致，明细页显示该时间
- 「已退累计 / 剩余可报」、到账账户可改、同币种拒绝、超额拒绝零回归
- 案例第 4 条「刷卡金返还怎么记」整行可点进新页，7 行短句、每行 ≤28 字
- `AppFactsTest` 案例数 3→4 且标题列表同步；`check_about_and_launcher.py` PASS
- 静态契约检出「settle 仍写死 `System.currentTimeMillis()`」即 FAIL
- 旧加密备份与全量 CSV 往返零回归；push CI 与 release 全绿

### 5 被否决方案

- 退款时间自动取原支出时间：银行退款发生在后，跨月时统计归集会错
- 只让改日期不让改时间：银行独立流水带时分，逐笔对账仍差一截
- 新写一个时间组件：`PrizeReturnScreen` 已有现成组合，重复造轮子会漂移
- 把案例塞进 MECHANISMS：第 151 批已明确案例独立成块

## 限制与风险

退款对话框是 `AlertDialog`，日期 / 时间 picker MUST 沿用第 147 批
「先收起 AlertDialog、选完再重开」的互斥壳，金额 state 放顶层不丢；
MUST NOT 嵌套模态壳。真机上 picker 手感、案例新页字号，沙盒验不了。
