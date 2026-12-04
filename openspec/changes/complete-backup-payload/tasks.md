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
> **第 134 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 5.1 设一个预制图标关联 → 导出到文件夹 → 恢复 → 关联仍在
> - [x] 5.2 回收站一笔带描述的流水 → 往返 → 描述与删除时间不变
> - [x] 5.3 配一组文本分类规则 / 改尾差阈值 → 往返 → 配置仍在
> - [x] 5.4 建两个虚拟账本 → 往返 → 定义与「默认不计入」仍在
> - [x] 5.5 导入一张自定义 PNG → 导出 → 同目录生成 `.icons.zip`（明文）
> - [x] 5.6 只拷 `.olbk` 到新目录恢复 → 数据完整、custom 关联降级、无报错
> - [x] 5.7 删掉 / 损坏 `.icons.zip` 后恢复 → 不阻断数据，有降级提示
> - [x] 5.8 v12 旧备份导入 → 偏好与虚拟账本保持本机现状、零回归
> - [x] 5.9 自动快照生成图标包、清理旧快照时同步删包
>
> 历史真机项按约定全部不动：v0.2.112 四项 / v0.2.111 七项 /
> v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项。
>
> **第 134 批实测编号（已回填）**：实现 `6d3f8939`（55 文件 / 9 新增）→
> push CI `47235834295` 全绿（单次提交、无修复）→ release `47236523999` 全绿 →
> tag `v0.2.113` / 附件 `offline-ledger-v0.2.113-release-6d3f8939.apk`
> 3,739,280 B / 坚果云 success。**零改表，v0.2.112 可直接覆盖**。


---

## 第 135 批追加任务（v0.2.114）：多份备份选择

- [x] 6.1 `BackupCandidate`（名字 / Uri / 大小 / 修改时间 / 是否带图标包）+ `listBackups()`
- [x] 6.2 `backupUriByName()` 精确取名，删除第 134 批 `findBackup` 静默挑选
- [x] 6.3 `SettingsViewModel.scanBackups / pickBackup / clearBackupScan / cancelBackupChoice / currentSelectedBackupName`
- [x] 6.4 `SettingsPages` 0 份提示（含「去自动快照」）/ 1 份直进 / ≥2 份 `BackupChoiceDialog`
- [x] 6.5 `BackupPasswordDialog` 加 `targetName`，IMPORT 显示「将恢复：xxx」
- [x] 6.6 `importFrom` 接选中名；`restore` 结果补「恢复自 xxx」；快照恢复同款
- [x] 6.7 `check_complete_backup_payload.py` 加第 135 批断言、翻转 `findBackup` 断言
- [x] 6.8 delta / 主 spec / `project.md` / 活文档 §7.116；版本号 `0.2.113 → 0.2.114`
- [x] 6.9 零改表：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 / 导出覆盖语义不动

> **第 135 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 7.1 目录 0 份 → 提示准确，点「去自动快照」能跳到快照页
> - [x] 7.2 目录 1 份 → 不弹清单直接进密码框，且显示「将恢复：xxx.olbk」
> - [x] 7.3 目录 2 份 → 弹清单、按修改时间倒序、大小/时间/图标包标注正确
> - [x] 7.4 选旧档恢复 → 数据确是旧档，结果摘要「恢复自」与选择一致
> - [x] 7.5 取消选择 / 关闭弹窗 → 账本零改动
> - [x] 7.6 选中档有配套图标包时关联恢复、无包时降级
> - [x] 7.7 v13 旧档导入零回归
>
> 历史真机项按约定全部不动：第 134 批九项 / v0.2.112 四项 /
> v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项。


> **第 135 批实测编号（已回填）**：实现 `339f6fba`（38 文件）→
> push CI `47242776270` 全绿（**单次提交、无修复**）→
> release `47243636346` 全绿 → tag `v0.2.114` /
> 附件 `offline-ledger-v0.2.114-release-339f6fba.apk` 3,739,280 B /
> 坚果云 success。**零改表，v0.2.113 可直接覆盖**。
>
> 实现期两处修正（本地自查阶段修掉）：①新静态断言引号拼接写错 →
> 改单引号包裹 + `py_compile` 验证；②`py_compile` 生成的 `.pyc`
> 被全量快照误推到远端 → 回填 commit 已删除。CI 本身一次全绿。


---

## 第 138 批任务（v0.2.117）

- [x] 3.1 新建 `BackupFolderPrefs`：`save` / `current` / `initialUri` / `stale`，含 `takePersistableUriPermission` 与 `persistedUriPermissions` 校验
- [x] 3.2 两个 `OpenDocumentTree` launcher 回调里持久化目录、刷新 `lastFolder`
- [x] 3.3 两张卡点击改 `launch(BackupFolderPrefs.initialUri(context))`，不再写死 `null`
- [x] 3.4 新增 `BackupFolderShortcut` 行：上次目录名 + 直接用此目录 + 更换（两处，导出 / 恢复各一）
- [x] 3.5 `folderStale` 提示：权限失效时回退从根起步、不崩
- [x] 3.6 `BackupPasswordDialog` 加 `folderLabel`，两模式显示目标文件夹名
- [x] 3.7 `SnapshotPrefs.initialUri` + 快照页 tree launcher 同步收口
- [x] 3.8 主 spec 第 324 条 Requirement 正文修正 + 2 个 Scenario（正式翻转第 134 批漂移）
- [x] 3.9 `check_complete_backup_payload.py` 的 `launch(null)` 断言翻转并留痕
- [x] 3.10 新 `check_backup_folder_shortcut.py` 挂 build / release 双 workflow（严格 10 空格 + 本地 `yaml.safe_load` 验证）
- [x] 3.11 四件套追加段 / 主 spec / `project.md` / 活文档 §7.120 / 版本号 `0.2.116 → 0.2.117`
- [x] 3.12 零改表：`AppDatabase.version 13`、备份 `CURRENT 13`、信封四头、payload、加密编解码、统计口径、既有 route 全部不动

> **第 138 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 4.1 选过一次目录 → 重启 App → 再点「导出加密备份」，系统选择器直接落到该子目录
> - [x] 4.2 点「直接用此目录导出」不弹系统界面、口令框显示目标文件夹名、按一次返回退回设置页
> - [x] 4.3 点「直接用此目录恢复」不弹系统界面，0 / 1 / ≥2 份三种分支与既有行为一致
> - [x] 4.4 恢复的「我明白将全量替换」二次确认勾选仍在，取消不写任何数据
> - [x] 4.5 「更换」打开选择器时定位到上次那层，放弃最多退 1~2 层
> - [x] 4.6 系统设置里撤销目录授权后，页面显示失效提示、卡片点击从根起步、不崩
> - [x] 4.7 快照页「更换快照目录」同样落到上次授权目录，与备份目录互不覆盖
> - [x] 4.8 v0.2.116 备份 / CSV / 自动快照零回归
>
> 历史真机项按约定全部不动：第 137 批九项 / 第 136 批七项 / 第 135 批七项 /
> 第 134 批九项 / v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 /
> v0.2.109 六项 / 第 128 批五项。


> **第 138 批实测编号（已回填）**：实现 `cb88cfc8`（41 文件 / 2 新增）
> → push CI 全绿（**单次提交、无修复**）→ release `47273437574` 全绿
> （含坚果云 step 21 success）→ tag `v0.2.117` / 附件
> `offline-ledger-v0.2.117-release-cb88cfc8.apk` 3,755,664 B。
> **零改表，v0.2.116 可直接覆盖**。
>
> 实现期只修了一处静态脚本误报：新脚本误把 `SnapshotPrefs` 当成必须含
> `FLAG_GRANT_READ_URI_PERMISSION`（实际权限在
> `SnapshotSettingsScreen.setTree()` 里 take），改成校验
> `p.isReadPermission && p.isWritePermission`。CI 本身一次全绿。


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **24 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
