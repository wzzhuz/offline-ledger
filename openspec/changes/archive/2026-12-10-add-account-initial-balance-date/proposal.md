# 账户期初余额起算日：让「不是从 0 开始记账」可追溯

**Change ID**：`add-account-initial-balance-date`
**批次**：第 169 批
**版本**：计划 `v0.2.147`，**改表 DB 16→17**
**前置**：第 168 批 `unify-record-list-pages`（`v0.2.146`，零改表）先落地并出包
**拆批理由**：5 条反馈里 4 条属 UI / 查询层，唯独本条要动 Entity 与备份格式，
单独出包承担卸载重装代价，不拖住零改表批次

## Why

使用者真机反馈：**「我们不是从资产 0 就开始记账，初始余额应该有一个匹配的日期，
这样才能追溯」**。核查 `AccountEntity` 确认只有 `initialBalanceCents: Long = 0L`，
没有任何日期列；`LedgerEngine.computeBalances` 是
`initialBalanceCents + 全部流水增量 + 调整`，期初是**静态手工值**，
不带起算日就说不清「这个余额是哪一天的快照」。

**字段语义先钉死**：要的是**期初余额的起算业务日**，不是「账户创建时刻」，
也不是「上次核对动作时刻」（`lastReconciledAt: Long?` 是事件时间，两类语义）。

### 日期 vs 完整时间戳：已做对比，结论是 `Int?`

| 维度 | `initialBalanceDate: Int?`（yyyyMMdd，采用） | 完整时间戳 `Long?` |
|---|---|---|
| 与现有口径 | 与 `localDate` / `yearMonth` / `MonthRange.dateLabel` / `recordsForBillingCycle(from: Int, to: Int)` 同型，可直接比较 | SQL 无 Java 时区，每次要在 Kotlin 侧算 `startOfDay(zoneId)` 再传参，或新开一套按 timestamp 比较的分支 |
| 时区稳定性 | 本地日历日，跨设备 / 系统时区变更 / 备份恢复不漂移 | 绝对时刻，显示成哪天由 `LedgerClock.zoneId` 决定，同一备份换时区可能显示成前一天 |
| 语义精度 | 正好是「日初快照」 | 精确到毫秒但无业务含义，还会引出「当天早于此刻的交易算不算在期初之后」的未定义问题 |
| 余额引擎 | 引擎根本不按时刻截断，日期精度完全够 | 多出的精度引擎不用，属伪精度 |
| UI / 输入 | 复用现成 `LedgerDatePicker` | 还要挂 `TimePickerDialog`，第 157 批刚修过 picker 层级问题 |
| 备份 / CSV | `20261201` 人眼可读 | 13 位数字，CSV 里核不出来 |
| 未来扩展 | 真要精确到时刻时**追加可空时刻列**即可，不污染现有 40 处比较 | 一开始就锁死绝对时刻，想回日历日口径反而要迁移 |

完整时间戳的优点如实登记：绝对时刻无歧义；若期初来自银行导出的「某时刻余额」可原样保留；
与 `RecordEntity.timestamp` / `lastReconciledAt` 类型一致。**缺点在现行模型下不成立**——
`BillingHistoryScreen:124–131` 是「先按 `localDate` 粗筛、再按 `timestamp` 精筛」，
账户期初根本不参与那套判断；照着已有 `Long?` 选类型会把两类时间混成一类。

## 五项对齐结论

① **要解决什么**：账户期初余额带一个可空起算日，可追溯「从哪天开始记」；展示、编辑、备份、CSV、恢复全链路不丢；旧文件缺列不报错。

② **改什么 / 不改什么**：改 `AccountEntity`（+1 可空列）、`AppDatabase.version = 17`、账户编辑表单、账户详情展示、`BackupPayload` / `LedgerMappers` / `FullCsvCodec` 表头 / `FullCsvPlanner` / `LedgerRepository` 建账户签名 / `SeedData`、约 **27 个**静态脚本的 DB 白名单、新增守护脚本、版本 `v0.2.147`。**不改** `LedgerEngine.computeBalances` 算法、`balanceCents` 重建逻辑、任何收支统计 SQL、`SettlementNet` / `CostNet`、第 168 批公共列表组件、明细 Tab、备份与 CSV **格式语义**（只加可空列）、4 Tab、零新增依赖权限。

③ **关键约束**：`initialBalanceDate: Int?` 用 `yyyyMMdd` 与 `localDate` 同格式；`null` = 未指定（旧数据 / 旧备份 / 旧 CSV 一律兼容）；金额恒正 Long 分零改动；稳定版前 MUST NOT 注册 Migration（`Migrations.ALL` 保持空、`MigrationContractTest.ALL.isEmpty()` 零改动）；装前 MUST 导出加密备份、**卸载重装再导入**，覆盖安装会开库失败。

④ **验收**：新建账户可设起算日并展示「期初 ¥X · 起算日 YYYY-MM-DD」；不设时显示「未指定」且余额计算不变；旧备份（无该列）导入后该字段为 null 且其它字段逐项一致；全量 CSV 往返不丢；`AppFacts` / 案例零回归；从 `v0.2.146` 卸载重装导入后冷启动正常。

⑤ **被否决方案**：完整时间戳 `Long?`（引入第二套时间口径，理由见上）；复用 `lastReconciledAt`（语义是核对动作时刻，混字段）；塞进 `name` / `note`（不可查询、不可备份、不可校验）；非空带默认值（旧数据无法表达「未指定」，且会伪造一个日期）；为可空列注册 Migration（项目稳定版前零注册口径，第 163 批实施期已勘误过一次）。
