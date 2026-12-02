# 设计决策（第 116 批）

## 1. 为什么不直接写死 23 点

使用者原话「具体时间银行未说明」。不同银行、甚至同一银行不同卡种
日切时刻可能不同；还有银行根本不按时刻切，就是账单日整天下期
（那种关掉「出账日算在本期」开关即可）。写死一个值会让另一批账户系统性差一笔，
且无法自查。所以做成**每账户可配、默认不启用**，并明说「拿一笔晚间交易实测」。

## 2. 半开区间与 `billingDayIncluded` 的关系

`billingDayIncluded` 可看成日切时刻的两个特例：
h=24（次日 00:00）等价于「整天本期」，h=0 等价于「整天下期」。
本批配置域取 0~23，且**只在 `billingDayIncluded = true` 时生效**——
若账单日整个白天都已归下期，再按小时切没有意义。
UI 在这一开关关闭时隐藏日切行，`periodFor` 里用
`config.cutoffHour?.takeIf { config.billingDayIncluded }` 忽略，双保险。

区间取**半开** `[上期账单日 h:00, 本期账单日 h:00)`，正好让
「账单日 h:00 整点」唯一归下期，不重不漏。

## 3. 为什么不改 SQL / 不加索引

`records` 只有 `Index(localDate,id)`，`timestamp` 无索引。
若写成 `WHERE timestamp BETWEEN ...` 会全表扫且无法复用现有索引。
做法是把粗筛起点从 `fromLocalDate` 改成 `queryFromLocalDate`
（启用日切时 = 上期账单日，比显示区间多一天），
SQL 仍 `localDate BETWEEN`，命中现有索引；
多取的那一天在 Kotlin 侧用 `timestamp` 半开区间精筛掉。
个人账本几千行，多取一天的代价可忽略。

`BillingCycle.kt` 是纯 JVM 模块，`epochMillis` 用 `java.time` +
`LedgerClock.zoneId`，不引 Android、不重复写死时区。

## 4. 分期为什么不动

`installmentCentsInRange` 按 `periodBillingDate` 推算每期出账日，
没有真实交易时刻；银行的「分期入账日切」也无从得知。
若让它跟随日切，第 103 批那条
`|本期账单| = |余额 + 未到期| = |reconcileCents|` 恒等式会破，
而那正是不用手算扣未到期的基础。故保持按日期摊入，写进 spec 明说。

## 5. 手动补记的时间精度边界

`RecordEditorViewModel` 改日期是 `timestamp + days * 86_400_000L`，
**保留原来的时分秒**。所以手动把一笔改到账单日、时间却是「打开编辑器那一刻」时，
启用日切后会按录入时刻切分，未必等于真实交易时刻。编辑器可改到分钟，
临界笔建议顺手调准；自动记账从原文提取的是秒级时间，最准。
CSV / Firefly 导入若只带日期、时刻补 00:00，永远落在日切之前 → 归本期，
偏安全方向。这些写进关于页与活文档，不伪装成「全自动精确」。

## 6. 边界可见性为什么是可点开列表，不是一句计数

「本期金额和银行差一笔」时，只给数字仍要自己去翻流水。
`isShiftedToNext` 把账单日当天、到达日切之后的笔单独收集，
历史账单页顶部卡给「已计入下期 N 笔（点开核对）」，
展开列时间 / 对方 / 金额。调 h 时能立刻看出该选 22 还是 23。

## 7. 静态断言

新增第 27 个脚本 `check_billing_cutoff.py`，两个 workflow 都挂：
Config / Period / contains / isShiftedToNext / epochMillis、
1A 默认 null 与 0..23 值域、2A 改表 version 11 + 备份 CURRENT 10 +
Mapper 双向 + DAO SQL 与 VM 落列、3A 粗筛起点与点开列表、
半开区间 `>=` / `<`、分期不跟随日切、MUST NOT 写死 22/23 为默认值、
未启用日切零回归、卸载重装提示。
`check_billing_cycle.py` 里 version / CURRENT / 版本号三处旧常量同步修订。
