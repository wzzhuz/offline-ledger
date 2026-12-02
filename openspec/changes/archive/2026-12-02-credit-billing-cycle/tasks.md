# 任务（第 113 批）

- [x] 1B **改表**：`AccountEntity` 加 5 列、`AppDatabase version 9 → 10`（ALL 仍空）
- [x] `BackupAccount` 加 5 字段、`BackupSchema.CURRENT 8 → 9`、LedgerMappers 双向
- [x] `AccountDao.updateAccountMeta` UPDATE 写 5 列；`RecordDao.recordsForBillingCycle`
- [x] `LedgerRepository.updateAccountMeta` / `AssetsViewModel.add|editAccount` 透传配置
- [x] 纯 JVM `core/billing/BillingCycle`（周期 / 还款日 / 分期摊入 / 剔除 ids）
- [x] 新建页与编辑页共用 `BillingCycleSection`（仅 LIABILITY），含四个配置项
- [x] 详情页汇总卡账单周期摘要 + ⋮「历史账单」；独立 `BillingHistoryScreen` + route
- [x] 4A 命名收口：`AppFacts` 机制速查说明与余额校准的区别
- [x] JVM 单测 `BillingCycleTest`（截图口径 / 短月 / 还款日两模式 / 5 期摊入 / 恒等式）
- [x] 静态脚本 24 → 25（新增 `check_billing_cycle.py`），两个 workflow 注册
- [x] 版本 0.2.91 → 0.2.92；四件套 / project.md / 活文档 §7.93
- [ ] 真机：卸载重装后恢复加密备份，出账日 / 还款日不丢
- [ ] 真机：新建「花呗」能看到账单信息组；D=1 显示 11/02–12/01、还款日 12/09
- [ ] 真机：3 笔 −55/−55/−22 的 12 月账单页金额 ¥132.00，与银行一致
- [ ] 真机：5 期分期每期只出 200，不冒出全额；全额 EXPENSE 被剔除
- [ ] 真机：⋮「对账」仍是余额校准；全局统计 / 预算仍按自然月
- [ ] 真机：隐藏金额时两处金额同步遮蔽；360dp 六组表单不截字
