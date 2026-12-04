# 任务（第 134 批 · v0.2.113）

## P0 数据补齐

- [x] 1.1 `BackupAccount.iconRef` / `BackupRecord.deletedAt` 带默认值
- [x] 1.2 `LedgerMappers` Account 双向 iconRef
- [x] 1.3 trash 导出补 `description` / `deletedAt`；导入保留原删除时间
- [x] 1.4 `BackupPreferences` 9 项白名单；`importBackup` 事务尾部写回；默认账户 id 校验存在性
- [x] 1.5 `BackupSchema.CURRENT 12 → 13`，`MIN_SUPPORTED` 仍 1；`BackupExporter` 透传
- [x] 1.6 `retainCustomIcons` + `AccountDao.clearIconRef`（只清 `custom:`，不动 `preset:`）

## P1 虚拟账本

- [x] 2.1 `BackupVirtualBooks` 携带 `VirtualBookCodec` 原始串 + `excludeByDefault`
- [x] 2.2 `BackupFolderIo.captureExtras` / `applyExtras`（Repository 不碰 Context）
- [x] 2.3 翻转 `VirtualBookStore` 注释 / `VirtualBookSettingsScreen` / `AppFacts` 机制条目与 FAQ

## P2-B 目录化 + 可选图标包

- [x] 3.1 `IconPackCodec`（纯 JVM zip + manifest + 安全校验 + 同名派生）
- [x] 3.2 `BackupFolderIo`（SAF 目录枚举 / 复用同名 / 实际显示名 / 图标读写 / 恢复协调）
- [x] 3.3 `SettingsPages` 改 `OpenDocumentTree()`；按钮与页面说明同步
- [x] 3.4 `SettingsViewModel.exportTo` / `importFrom` 改目录语义
- [x] 3.5 `BackupPasswordDialog` 如实告知「图标包明文不加密」
- [x] 3.6 自动快照写图标包 + `prune` 同步清理孤立包 + 恢复走同一协调器
- [x] 3.7 `AccountCustomIcons` / `AccountIconManageScreen` 文案同步

## 交付

- [x] 4.1 `IconPackCodecTest` 6 个纯 JVM 单测（往返 / 同名派生 / 路径穿越 / 非 PNG / 缺 manifest / 恶意 entry）
- [x] 4.2 新增 `check_complete_backup_payload.py` 挂进 build / release 双 workflow
- [x] 4.3 `backup-restore` 主 spec 加 Requirement；四件套 / `project.md` / 活文档 §7.115
- [x] 4.4 版本号 `0.2.112 → 0.2.113`（23 个脚本断言串全局同步）
- [x] 4.5 零改表：DB `version 13` / `Migrations.ALL` / 备份信封四头 / CSV 列不动

> **装包口径**：零改表，v0.2.112 可直接覆盖；更早版本覆盖仍因 `version 13`
> 开库失败（第 132 批改表），按「还是测试数据」口径卸载重装最干净。
>
> **第 134 批真机待验（全部 `[ ]`）**：
> - [ ] 5.1 设一个预制图标关联 → 导出到文件夹 → 恢复 → 关联仍在
> - [ ] 5.2 回收站一笔带描述的流水 → 往返 → 描述与删除时间不变
> - [ ] 5.3 配一组文本分类规则 / 改尾差阈值 → 往返 → 配置仍在
> - [ ] 5.4 建两个虚拟账本 → 往返 → 定义与「默认不计入」仍在
> - [ ] 5.5 导入一张自定义 PNG → 导出 → 同目录生成 `.icons.zip`（明文）
> - [ ] 5.6 只拷 `.olbk` 到新目录恢复 → 数据完整、custom 关联降级、无报错
> - [ ] 5.7 删掉 / 损坏 `.icons.zip` 后恢复 → 不阻断数据，有降级提示
> - [ ] 5.8 v12 旧备份导入 → 偏好与虚拟账本保持本机现状、零回归
> - [ ] 5.9 自动快照生成图标包、清理旧快照时同步删包
>
> 历史真机项按约定全部不动：v0.2.112 四项 / v0.2.111 七项 /
> v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项。
>
> **第 134 批实测编号（已回填）**：实现 `6d3f8939`（55 文件 / 9 新增）→
> push CI `47235834295` 全绿（单次提交、无修复）→ release `47236523999` 全绿 →
> tag `v0.2.113` / 附件 `offline-ledger-v0.2.113-release-6d3f8939.apk`
> 3,739,280 B / 坚果云 success。**零改表，v0.2.112 可直接覆盖**。
