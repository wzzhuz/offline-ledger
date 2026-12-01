# Tasks

- [x] 新增纯 JVM `InstallmentPlan` / `InstallmentCodec` / `InstallmentMath`（对账恒等式、已出期数按当前年月推算）
- [x] `BackupPayload` 加 `BackupInstallmentPlan` 与 `installmentPlans`（全字段默认值）
- [x] `BackupSchema.CURRENT` 5 → 6，`MIN_SUPPORTED` 保持 1；`BackupCounts` 登记条数
- [x] `BackupExporter.encode` 写出分期计划
- [x] `LedgerPrefs.installmentPlansRaw`；`DatabaseModule.provideLedgerPrefs`
- [x] `LedgerRepository.exportSnapshot` 带出计划；`importBackup` 事务末尾写回 prefs
- [x] 记一笔表单新增分期区块（仅新建 EXPENSE），VM 落库前校验、保存后登记计划
- [x] 3B 差额字段 `feeOrTailCents` 显式留存，不拦保存、不改统计
- [x] `AssetsViewModel` 计算 `unbilledByAccount`；资产页卡片显示第二行对账金额
- [x] 账户详情弹窗显示对账行、分期列表与「标记结清」
- [x] JVM 单测：5 期逐月恒等式、跨年、结清、编解码脏行、差额留存
- [x] `scripts/check_installment.py` + build.yml / release.yml 注册；版本号 0.2.82
- [x] 主 spec 合并 3 条 Requirement；project.md / 活文档 §7.83 同步
- [ ] 真机：建立月 -1380 / -580 两行；逐月对账；结清归零；隐藏金额同步遮蔽
- [ ] 真机：导出加密备份 → 卸载重装 → 恢复，分期计划无需重设
- [ ] 真机：月度支出 / 预算仍按一次性 EXPENSE 计入，零回归
