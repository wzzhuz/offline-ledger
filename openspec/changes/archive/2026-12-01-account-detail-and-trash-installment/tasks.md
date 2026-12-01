# Tasks

- [x] 1A 标签改 `BottomPickerSheet` + 即时写 state +「不设置 / 清空」
- [x] 编辑态统一隐藏模板 chip；主 spec / 静态脚本锁定
- [x] 2C `LedgerPrefs.installmentTrashRaw`；`InstallmentTrash` 四个纯 JVM 出口
- [x] 2C `deleteRecord` / `restoreRecord` / `purgeTrashRecord` / `deleteAccountIfUnused` / `importBackup` / `snapshot` 全链路
- [x] 2C `BackupPayload.installmentTrashPlans` + `BackupCounts` + `BackupSchema.CURRENT = 8`
- [x] 2C `TrashViewModel.purge` 改走 Repository 事务
- [x] JVM 单测：搬移 / 重复删 / 恢复 / purge / 物理删账户
- [x] 3A 新增 `AccountDetailScreen` 独立页 + `account-detail/{accountId}` route；删除旧弹窗文件
- [x] 3A 资产页短按整卡直达、撤掉卡片 ⋮ 与 7 项菜单、砍上移下移
- [x] 3A `EditAccountDialog` 改 public；编辑 / 删除 / 对账 / 归档收进详情页 ⋮
- [x] 4A 内嵌最近 200 条 +「查看全部流水」走 `DetailFilterLauncher` 唯一出口
- [x] 主 spec MODIFIED 4 条 + ADDED 1 条；归档四件套；project.md / 活文档 §7.85；静态脚本
- [ ] 真机：编辑态无模板 chip、标签底部 sheet 点空白不丢输入
- [ ] 真机：删分期消费后对账不虚高，回收站恢复与备份恢复后计划原样回来
- [ ] 真机：短按进详情 / 系统返回 / 长按拖动三者共存
- [ ] 真机：详情页 ⋮ 五项可用、查看全部流水筛选正确
