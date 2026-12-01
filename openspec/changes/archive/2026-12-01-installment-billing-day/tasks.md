# Tasks

- [x] `InstallmentPlan` 加 `billingDayOfMonth`；Codec 扩 12 段并兼容旧 11 段
- [x] `InstallmentMath` 改按出账日：addMonths / clampDay / periodBillingDate / inferFirstYearMonth / remainingPeriods
- [x] `BackupInstallmentPlan` 加字段；`BackupSchema.CURRENT` 6 → 7，MIN_SUPPORTED 保持 1
- [x] 记一笔编辑态按 recordId 回填；save 三路（新建 / 原地更新 / 删除）
- [x] 分期区块默认折叠一行；四个输入框走数字键盘；编辑态「标记结清」
- [x] `BottomPickerSheet` Column 分区 + 点空白关闭；优惠 sheet 加「不设置 / 清空」
- [x] `AssetsViewModel` 按 localDate 推算 + `InstallmentAccountSummary`（剩余期数 / 笔数）
- [x] 资产卡片写「已扣未到期 N 期（共 M 期 / P 笔）」
- [x] 账户详情逐笔列已出 / 剩余 / 首期出账日 / 账单日，接 `openEditor` 编辑入口
- [x] JVM 单测：账单日错位、逐期对账、跨年短月、结清、多笔、差额、旧 11 段兼容
- [x] `scripts/check_installment.py` 扩展断言；版本号 0.2.83 四处同步
- [x] 主 spec MODIFIED 三条 + 低摩擦补 scrim 约束；project.md / 活文档 §7.84 同步
- [ ] 真机：编辑 3 期后对账金额变化且计划不重复；四个框弹数字键盘
- [ ] 真机：点优惠 / 模板 sheet 上部空白能关且输入不丢
- [ ] 真机：11/14 消费 + 每月 5 日出账时 11 月对账 -380、12/5 后 -580
- [ ] 真机：多笔分期卡片显示「/ 2 笔」、详情逐笔可编辑
- [ ] 真机：加密备份卸载重装恢复后账单日与首期月原样回来
