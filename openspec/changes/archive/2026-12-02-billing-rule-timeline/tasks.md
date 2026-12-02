# 任务（第 117 批 · 账单规则时间线）

- [x] 核查：`BillingCycle.history` 把当前 config 回推 24 期，历史口径本身就错
- [x] 1A：纯 JVM `BillingCycleTimeline.kt`（段 / 覆盖 / 控制字符编解码 / normalize）
- [x] 1A：`configFor` 按账单月选段；早于所有段用第一段；无时间线恒返回当前
- [x] 1A：`periodsFromTimeline` 正序生成，本期 from = 上期实际 to + 1，锚点往前推一期
- [x] 1A：`BillingPeriod` 加 `ruleLabel` / `overridden`；覆盖期忽略日切、只改区间
- [x] 1A：`isContinuous` 断裂检测，历史账单页红字提示 + 一键进管理页
- [x] 2A：AccountEntity 加列、version 12、BackupAccount + CURRENT 11、Mapper 双向
- [x] 2A：独立 DAO `updateBillingTimeline` + Repository `setBillingTimeline`，
      编辑账户 11 参数签名 / `BillingCycleSection` 签名零改动
- [x] 3A：独立「账单规则变更」管理页（历史段 / 当前段生效月 / 逐期覆盖）、
      显式添加、MUST NOT 自动封存
- [x] 3A：详情页 ⋮ 入口、`billing-rules/{accountId}` route、编辑页静态说明
- [x] AppFacts 增「账单规则变更」机制条目
- [x] JVM 单测 8 例（选段 / 零回归全字段相等 / 过渡期 / 24 期连续 / 每笔恰好一期 /
      还款日不改区间 / 覆盖只改日期 / 日切叠加 / codec 脏数据）
- [x] 新增第 28 个静态脚本 `check_billing_timeline.py`，两 workflow 注册；
      历史脚本 version / CURRENT 断言放宽并加修订注记
- [x] 版本 0.2.95 → 0.2.96；四件套 / project.md / 活文档 §7.97
- [x] 首轮 CI 单测失败 2 例并修复：`isYearMonth` / `isLocalDate` 年份下界写成
      1970..2200，把项目通用的 `190001` 初始段哨兵过滤掉，导致 normalize / 编解码
      往返后初始段丢失。下界对齐到 1900..2200（与 InstallmentPlan、
      明细筛选、RecordEditorViewModel 同口径）；`999999` 等脏值仍被拒。
      新增静态断言锁住下界，临时诊断步骤已从 build.yml 清理，无残留。

- [ ] 真机：无时间线时历史账单与 v0.2.95 逐期一致
- [ ] 真机：原 1 日 / 自 2026-09 账单起 12 日，8 月仍 7/02–8/01、
      9 月显示 8/02–9/12 且标「当前规则 · 12 日」
- [ ] 真机：逐期覆盖后相邻期仍连续、金额不变
- [ ] 真机：卸载重装恢复加密备份后时间线不丢
- [ ] 真机：360dp 下管理页三个 sheet 不截字；账单周期选择器零回归
