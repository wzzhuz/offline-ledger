# 设计决策（第 113 批）

## 1. 为什么 1B 改表但仍不注册 Migration

项目从 version 2 起就是「测试期卸载重装」：升版本只为让 Room 明确拒绝
旧库，避免 identity 校验在 TableInfo 不一致处隐晦崩溃；`Migrations.ALL`
保持 `emptyArray()`，`MigrationContractTest.ALL.isEmpty()` 是预期断言。
使用者本轮明确「当前还在测试阶段，接受删除重装」，所以沿用既定口径：
`AccountEntity` 真加 5 列、`version 9 → 10`，但**不写 Migration**。
写一段 `ALTER TABLE` 反而会破坏「ALL 为空」这条契约，且用户不会走升级路径。

配置仍 MUST 进加密备份：删重装后恢复备份要拿回出账日 / 还款日，
否则「重装之后还得重新设置」又会出现。备份 DTO 与 Room 表分离，
`BackupSchema.CURRENT` 升 9、5 个字段全带默认值，旧备份零破坏。

## 2. 周期口径为什么用 LocalDate 而不是 YYYYMMDD 整数加减

「上月出账日 + 1 天」「本月出账日 − 1 天」在 D=1、短月 clamp、
跨年时整数加减全都会错。`java.time.LocalDate.plusDays` 一行解决，
`YearMonth.lengthOfMonth()` 负责 clamp。纯 JVM，JVM 单测可直接跑。

「出账日算在本期」开关定义：
- true：`prev.plusDays(1) .. current`（D=1 → 11/02..12/01，对上截图）
- false：`prev .. current.minusDays(1)`（出账日当天归下期）

还款日两种模式：`AFTER_BILLING` = 出账日 + N 天；`FIXED_DAY` =
同月 clamp(value)，若早于出账日则顺延次月。只展示，不推送。

## 3. 3A 是「只读摊薄」，不新增流水类型

第 105 批曾判定「每期 200 进支出做不到，除非新增只进统计不改余额的
流水类型」。本批用另一条路达成同样的**可见性**：账单周期是只读视图，
把全额 EXPENSE 从聚合里剔除、按出账日把每期金额算进视图即可。
`RecordType`、余额引擎、统计 SQL 一个字节不动。

代价要写明：清理已完成分期计划后，那笔全额 EXPENSE 会重新出现在
建立期账单里（历史账单数值变化）。这是「不再关注」的语义，不是回归。

`excludeFromStats` MUST NOT 过滤：勾了不计入的流水仍在余额里，
漏掉就和银行对不上。这与统计页口径不同，已在 DAO 注释写明。

## 4. 为什么网络信用账户零特判

`AccountTemplates` 里花呗 / 京东白条 / 美团月付 / 抖音月付
全部是 `AccountType.LIABILITY`（「网络信用」组）。编辑表单按
`type == LIABILITY` 显示账单信息组，四个自动获得同一套配置。
模板不预填出账日——各家不同，由使用者按实际账单填。

## 5. 4A 命名

「对账」在本项目已经是 `ReconcileDialog` 的余额校准（写
`lastReconciledAt` + `balance_adjustments`）。一羽的「对账模式」是
展示口径。若照搬名字，⋮ 里会出现两个「对账」。
新功能统一叫「账单周期 / 历史账单 / 按账单周期查看」，
`AppFacts` 机制速查里明说两者不是一回事。

## 6. 展示形态（2A）

不照搬一羽「⋮ 开关把整个详情页切成账单视图」：我们现在详情页已经
是第 106 批的账户概括页（汇总卡 / 分期 / 校准 / 流水四模块），
整页切换会丢掉这些信息。改为：汇总卡补一行「账单周期 + 还款日」
摘要与「按账单周期查看 ›」，独立 `billing-history/{accountId}` 页
按年月列金额（对齐图一），顶部一张当前周期卡。
图一的「没有更多啦」也照做。
