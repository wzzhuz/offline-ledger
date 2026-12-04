# backup-restore delta（第 134 批）

## ADDED Requirements

### Requirement: 备份 DTO 覆盖账户图标关联与回收站全字段

`BackupAccount` SHALL 携带 `iconRef`，`LedgerMappers` 双向映射 MUST 覆盖它；
`BackupRecord` SHALL 携带 `deletedAt`，回收站导出 MUST 同时带上 `description`
与 `deletedAt`，导入 MUST 优先使用原删除时间。
全部新字段 SHALL 带默认值，v12 及更早备份缺键 SHALL 按
「无关联 / 恢复时刻 / 空描述」兼容。

##### Scenario: 预制图标关联往返

- **GIVEN** 账户显式关联 `preset:<key>`
- **WHEN** 导出加密备份再覆盖恢复
- **THEN** `iconRef` 不变，改名也不退回按名自动推断

##### Scenario: 回收站删除时间往返

- **GIVEN** 一条带描述、12 月 1 日删除的回收站流水
- **WHEN** 导出再恢复
- **THEN** 描述仍在，删除时间仍为 12 月 1 日，MUST NOT 变成恢复时刻

### Requirement: 用户配置类偏好随备份往返且安全类偏好不被覆盖

备份 SHALL 携带 `BackupPreferences` 白名单 9 项，
导入 SHALL 在 `importBackup` 事务尾部写回；`defaultAccountId` SHALL 校验
账户存在性，指向已删账户时归零。
PIN hash / salt、应用锁、防截屏、自动记账诊断日志、快照记住的口令、
已单独备份的分期计划原始串 MUST NOT 进入该对象，MUST NOT 被旧备份覆盖。
v12 及更早备份缺该对象时 SHALL 保持本机现状。

##### Scenario: 换机后自动记账配置不丢

- **GIVEN** 配好文本分类规则并关闭自动落库
- **WHEN** 导出到文件夹、新机恢复
- **THEN** 规则与开关保持，自动记账不回默认基线

### Requirement: 虚拟账本定义随备份往返（翻转第 91 批）

备份 SHALL 携带 `BackupVirtualBooks`（`VirtualBookCodec` 原始串 +
`excludeByDefault`），恢复 SHALL 写回 `VirtualBookStore`。
第 91 批「定义不进备份 DTO、换机需按原名重建」的书面结论正式翻转。
v12 及更早备份缺键时 SHALL 保持本机现状。

##### Scenario: 换机不用重建视图

- **GIVEN** 两个虚拟账本、关掉「默认不计入收支」
- **WHEN** 导出再恢复
- **THEN** 视图列表与开关原样回来，流水标签仍按原名聚合

### Requirement: 导出与恢复改为选目录且图标为可选明文伴随包

手动「导出 / 恢复」SHALL 使用 `OpenDocumentTree`（目录 Uri）。
主备份 `offline-ledger-backup.olbk` SHALL 仍是口令加密单文件、数据自包含。
同目录 `*.icons.zip` SHALL 为**可选、明文、不加密**的自定义图标伴随包，
包名 SHALL 从主备份的实际 `COLUMN_DISPLAY_NAME` 派生。
本机无自定义图标时 SHALL 不生成该包。

恢复 SHALL 先扫描同目录图标包：有则解码到内存，无 / 损坏 / 恶意包
SHALL 忽略并提示，MUST NOT 阻断数据恢复。
DB 单事务提交成功后 SHALL 才把 PNG 写进 `filesDir`，再按实际落盘集合
把悬空 `custom:` 引用降级为 `null`；`preset:` 与 `auto` MUST NOT 被改动。
`IconPackCodec` SHALL 拒绝路径穿越、非法文件名、条目 / 单文件超限、
非 PNG 内容与 manifest 不一致。

自动快照 SHALL 使用同一套同 stem 图标包规则，清理旧快照时 SHALL 同步删除
孤立或过期的图标包。

##### Scenario: 只拷数据文件也能换机

- **GIVEN** 目录里只有 `.olbk`，没有 `.icons.zip`
- **WHEN** 从该目录恢复
- **THEN** 账户 / 流水 / 配置 / 虚拟账本全部恢复
- **AND** 缺失的自定义图标关联降级为自动推断，恢复成功并有汇总提示

##### Scenario: 图标包损坏不阻断数据

- **GIVEN** 同目录 `.icons.zip` 被截断或含路径穿越条目
- **WHEN** 从该目录恢复
- **THEN** 数据照常恢复，图标包被忽略，原账本不被半途改动

##### Scenario: DB 失败不留孤儿 PNG

- **GIVEN** 备份解密失败或外键校验不通过
- **WHEN** 触发恢复
- **THEN** 整事务回滚，`filesDir/account-icons/` 不新增任何文件

### Requirement: 备份格式版本升至 13 且信封四头不动

`BackupSchema.CURRENT` SHALL 升到 13，`MIN_SUPPORTED` SHALL 保持 1。
信封四项头部字段与 `SecureBackupCodec` 编解码 MUST NOT 改变。
本版本是**备份格式版本**，与 Room `AppDatabase.version = 13` 互相独立；
本批 MUST NOT 改表结构、MUST NOT 注册 Migration。

**理由**：DTO 新增的是全部带默认值的可选字段，旧备份解析不受影响；
信封一旦改动会破坏 v1 起的所有兼容测试。


---

## 第 135 批 delta：目录里多份备份 MUST 由用户选择

### Requirement: 恢复前 MUST 列出目录备份并让用户明确选择

从文件夹恢复时，系统 SHALL 先列出该目录全部 `.olbk` 备份：

- **0 个**：SHALL 明确提示「没有找到 .olbk；自动快照是 .ledgerbak」，
  并 SHALL 提供前往自动快照页的出口；MUST NOT 把 `.ledgerbak` 混入本入口。
- **1 个**：SHALL 直接进入口令确认（零新增步骤），但口令弹窗
  SHALL 显示「将恢复：文件名」。
- **≥2 个**：SHALL 弹选择清单，每行含文件名 / 大小 / 修改时间 /
  是否带配套图标包，按 `COLUMN_LAST_MODIFIED` 倒序；provider 不提供时间时
  SHALL 退回文件名倒序。MUST NOT 静默选固定名、MUST NOT 按字典序默认取第一个。

选中后 SHALL 精确按该名字取文件与派生图标包；恢复结果 SHALL 写明
「恢复自 文件名」。取消选择 SHALL NOT 触发任何写操作。

第 134 批 `findBackup` 的「固定名一票否决 + 字典序倒序取第一个」正式翻转。

##### Scenario: 两份备份选旧档

- **GIVEN** 目录里有 `offline-ledger-backup.olbk`（旧）与 `备份-12月.olbk`（新），
  两者各有配套图标包
- **WHEN** 点「从文件夹恢复」并选中 `offline-ledger-backup.olbk`
- **THEN** 弹窗显示「将恢复：offline-ledger-backup.olbk」
- **AND** 恢复的是旧档数据、用的是旧档派生的图标包
- **AND** 结果摘要写明「恢复自 offline-ledger-backup.olbk」

##### Scenario: 目录里没有数据备份

- **GIVEN** 目录里只有自动快照 `.ledgerbak`
- **WHEN** 点「从文件夹恢复」
- **THEN** 提示去自动快照页，账本零改动，MUST NOT 报「解密失败」之类误导性错误

### 不变契约（留痕）

导出 SHALL 仍是同名覆盖 `offline-ledger-backup.olbk`，
**MUST NOT** 改成时间戳留历史（要历史请用自动快照，保留 7 份）。
备份 `CURRENT` SHALL 保持 13、信封四头与加密编解码 SHALL 不改、
表结构 SHALL 不改。本批是 UI 层决策，不是备份格式变更。


---

## 第 138 批追加：目录选择摩擦收口

### Requirement: 备份目录记住与快捷复用

「数据与备份」页 SHALL 把用户上次选定的文件夹 tree Uri 经
`takePersistableUriPermission` 持久化为本机偏好，
SHALL 以该 Uri 作为 `EXTRA_INITIAL_URI` 传给 `OpenDocumentTree.launch()`，
并 SHALL 在「导出加密备份」与「从文件夹恢复」两张卡下各提供一行
「上次目录：名称 · 直接用此目录 · 更换」快捷入口。
点「直接用此目录」时 SHALL 完全不打开系统 DocumentsUI：
导出直接进口令框，恢复直接扫描目录并进入既有 0 / 1 / ≥2 份清单分支。
口令框 SHALL 显示目标文件夹名。
持久化权限失效时 SHALL 显示提示并回退到从根起步，MUST NOT 崩溃、
MUST NOT 返回半可用 Uri。
该偏好 MUST NOT 进加密备份 payload，MUST NOT 与自动快照目录偏好混用。
恢复的「我明白将全量替换现有全部数据」二次确认勾选 SHALL 零回归。

#### Scenario: 常规导出不进系统选择器

- **GIVEN** 用户已选过一次目录并成功导出
- **WHEN** 重启 App 后点「直接用此目录导出」，输口令确认
- **THEN** 全程在 App 内完成，导出结果与原路径一致
- **AND** 中途按返回只退回设置页，不写任何数据、不弹系统目录树

#### Scenario: 更换目录落到上次那层

- **GIVEN** 上次目录是坚果云的三层子目录
- **WHEN** 点「更换」打开系统选择器
- **THEN** 选择器直接定位到该子目录，放弃时最多退 1~2 层
- **AND** 重新选完后偏好被更新，不残留旧 Uri

#### Scenario: 快照页同步收口

- **GIVEN** 自动快照已设置过目录
- **WHEN** 再点「更换快照目录」
- **THEN** 同样以 `SnapshotPrefs.initialUri` 落到上次授权的目录
- **AND** 与备份目录是两条独立偏好，互不影响

**理由**：系统 DocumentsUI 的返回行为不可由应用改变，唯一可行的解法是
减少进入它的次数。第 134 批引入选目录时未回头处理这一摩擦，
第 137 批换卡片也没动 launcher，故本批一次性收口。
