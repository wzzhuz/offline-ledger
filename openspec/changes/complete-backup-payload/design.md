# 设计（第 134 批）

## 为什么会漏这些字段

备份 DTO 与 Room Entity 是**两套手工维护的字段表**：每加一列都要同时改
Entity、DTO、`toDto()`、`toEntity()`、`exportSnapshot()`、`importBackup()`。
第 82 批加 `iconRef` 时漏了后三处，于是「同设备覆盖导入也会丢」。
本批把 `BackupAccount` / `BackupRecord` 与 Entity 的字段差集写进静态断言，
以后再加列会直接撞红。

`BackupRecord.description` 本来有，但 `exportSnapshot()` 里 trash 是**手工构造**
`BackupRecord(...)` 而不是走 `toDto()`，漏传了 `description` 与 `deletedAt`；
`importBackup()` 又写死 `System.currentTimeMillis()`。这类「手写构造」
是字段漏带的高发区，静态脚本单独锁。

## 偏好白名单为什么要挑

`LedgerPrefs` 13 个 key 里，有些是**用户配置**（换机后期望还在），
有些是**本机安全态 / 诊断态**（不该被一份旧备份覆盖）：

| 类别 | 处理 |
|---|---|
| 文本分类规则、规则补丁、自动落库开关 | 进白名单。不进的话换机后自动记账等于配置清零 |
| 尾差阈值、默认币种、默认账户、金额遮蔽、反色、选择器布局 | 进白名单 |
| PIN hash/salt、应用锁、防截屏 | **排除**。旧备份不该改本机安全设置 |
| 自动记账诊断日志 | 排除，属于本机临时态 |
| 分期计划原始串 | 已在第 103/105 批单独备份，不重复 |
| SnapshotPrefs（tree URI / Keystore 口令密文） | 排除，另一套机制、卸载即失效 |

偏好写回放在 `importBackup` 事务**尾部**，与第 103 批分期计划同款：
DB 校验全通过才写，失败整体回滚。虚拟账本需要 `Context`，Repository 没有，
所以由 `importBackup` 返回 `BackupRestoreOutcome`，交给有 Context 的调用方写。

## 为什么图标做成可选明文伴随包，而不是塞进加密 DTO

使用者的判断：「图标是可选增强、体积不是 Tabler 矢量那种量级，
重点应该是数据」。这个判断比「什么都打包」更对：

- 主备份永远小、快、**一个文件就能换机**，数据自包含不受装饰影响。
- 图标漏拷只丢装饰，绝不拖累数据恢复。
- 明文 sidecar 不与加密数据混在一起，安全边界清楚；代价只是如实告知。

被否决方案：

| 方案 | 否决理由 |
|---|---|
| base64 内嵌进加密 payload | 图标膨胀主备份，且与「数据是重点」相反 |
| 图标文件不打包、只保留「降级 null」 | 换机要逐个重新导入，可选增强变成必做功课 |
| 图标包也加密 | 多一份口令协商 / 记住逻辑，没有新增收益 |
| 保留单文件 Uri + 二次选图标包 | 做不到「自动扫描同目录」，且多一步交互 |

## 为什么必须改「选目录」

`CreateDocument` / `OpenDocument` 返回的是**逐文件 Uri 权限**，
代码列不出同目录兄弟文件。自动快照早就有 `SnapshotPrefs.treeUri` +
`takePersistableUriPermission` + `buildChildDocumentsUriUsingTree` 的成熟先例，
手动路径改用 `OpenDocumentTree()` 即可复用同一套枚举逻辑。
这也让「同名 stem 派生」有稳定依据。

## 恢复顺序：DB 先提交，文件后落地

PNG 写 `filesDir` 不在 Room 事务里，文件系统不可回滚。
若先写文件而 DB 失败，会留下孤儿 PNG（第 111 批刚修过一次这类病）。
所以：

1. 扫描并**解码到内存**（校验都在这步做完）
2. DB 单事务全量替换 + 偏好写回
3. 事务提交成功后才把 PNG 落盘
4. 按「本机已有 ∪ 实际落盘」集合调 `retainCustomIcons` 降级悬空 `custom:`

图标写失败只汇总提示「N 张未恢复」，**不回滚账本**——数据比装饰重要。
`preset:<key>` 与 `auto` 一律不动。

## zip 安全

`IconPackCodec.decode` 拒绝路径穿越 / 未知目录 / 非法文件名 / 条目过多 /
单文件过大 / 非 PNG 头 / manifest 版本不符 / 清单与文件不一致。
调用方 `runCatching` 后返回 null，**MUST NOT 中断数据恢复**。
`java.util.zip` 是 JDK 自带，纯 JVM 单测直接覆盖恶意包。

## 第 91 批翻转留痕

`VirtualBookStore.kt` 原注释「不进备份 DTO，换机需按原名重建」、
`VirtualBookSettingsScreen` 与 `AppFacts` 的「虚拟账本定义也不进备份」
全部逐处改写，不是悄悄改。v12 及更早备份缺 `virtualBooks` 键时
保持本机现状，向后兼容不破。


---

## 第 134 批交付结果（12.4）

实现提交 `6d3f8939`（55 文件、9 新增），push CI `47235834295` 全绿
（**单次提交、无修复**），release `47236523999` 全绿，tag `v0.2.113`，
附件 3,739,280 B，坚果云 success。

**两处实现期修正都在本地自查阶段完成，没浪费 CI**：

| # | 现象 | 处理 |
|---|---|---|
| 1 | 全量静态检查首跑 8 个 FAIL：备份 `CURRENT 12 → 13` 后，8 个脚本各自硬编码的允许集合与图标「不进加密备份」旧文案断言集体撞红 | 逐一放行 13 / 换新断言串，含未挂载脚本全量全绿。与第 132 批「改表前先全局搜版本断言」同一类，本批是**只升备份格式版本、零改表**，反而更容易漏搜 |
| 2 | 一处 `E()` 替换 old 只取了一行，把 `exportSnapshot()` 的 trash 段写出**三行重复残留**（多一个 `)` 与 `}`） | 本地括号自查报 `braces 279 / 280` → 精确扫描定位到 539–541 行 → 删除残留 → 全 Kotlin 文件括号自查 `BAD = 0`。**若直接推，CI 会红一行编译错** |

第 2 条正好是活文档 §7.115 写的坑：备份 DTO 的手工构造段改动面窄但相邻行密，
替换锚点 MUST 取到完整闭合结构，改完 MUST 跑一次全量括号平衡自查。
第 133 批沉淀的「推前本地模拟」本批升级成「推前本地模拟 + 结构自查」。

**没重蹈的旧坑**：没往 workflow 插错缩进（复用相邻行的缩进字符串）、
没往已有 `.kt` 尾部追加 `@Test`（新测试是独立文件）、
没新增 Gradle 依赖（`java.util.zip` 是 JDK 自带）、
没注册 Migration（稳定版前 ALL 仍空）。


---

## 第 135 批设计（12.4）：恢复是全量替换，MUST NOT 静默挑档

### 翻转留痕

第 134 批 `findBackup` 的「固定名一票否决 + 字典序倒序取第一个」正式翻转：

| 旧规则的问题 | 具体 |
|---|---|
| 字典序 ≠ 时间序 | 中文名、`(1)`、随意命名完全不可靠，代码也没查 `COLUMN_LAST_MODIFIED` |
| 固定名一票否决 | 目录里只要留着一份三个月前的 `offline-ledger-backup.olbk`，更新的档永远选不中 |
| 与项目口径打架 | 分类推断「多命中不猜」、账户解析「同名多条报歧义」，恢复却偷偷挑一个 |

保留的只有「选目录」能力本身；第 134 批 P0/P1/P2-B 的所有数据契约一字未动。

### 三分支的取舍

- **0 份**不假装能恢复：`.ledgerbak` 是自动快照，有独立列表页，
  Q3 明确否决「把快照混进数据备份入口」（一名两态），只给出口按钮。
- **1 份**零打扰：不为了「让用户看见」多加一次点击。但**必须显示文件名**——
  静默的风险不在「没得选」，在「不知道自己恢复了什么」。
- **≥2 份**才弹清单：LazyColumn 紧凑行，沿用快照页 `SnapshotWriter.list()`
  的「列清单 → 点选 → 确认」范式，不发明新交互。

### 排序

`COLUMN_LAST_MODIFIED` 倒序，同值再按文件名倒序；**所有行都取不到时间时**
整表退回文件名倒序（避免全 0 时按插入顺序乱排）。SAF provider 不保证给时间，
这个兜底是必须的。

### 状态放 ViewModel 的理由

`selectedBackupName` 放 `SettingsState` 而不是 Composable 的 `remember`：
密码弹窗 `onConfirm` 是回调，捕获 composition 里的 `state` 可能过期。
读 `vm.currentSelectedBackupName()`（直接取 `_state.value`）才稳。
1 份时由 `scanBackups` 自动确定，≥2 份时由 `pickBackup` 写入，
取消/关闭由 `cancelBackupChoice` 清干净，三条路径最终都收敛到同一个字段。

### 没改的东西（也是刻意）

- **导出仍是同名覆盖**。改成时间戳留历史会翻转语义、要定保留策略与清理
  规则，范围大一圈；写进文档说明「要历史请用自动快照（保留 7 份）」即可。
- **不动 workflow**。新断言加进已挂双流程的 `check_complete_backup_payload.py`，
  不插新行，避开第 131 批的 YAML 缩进事故。
- **不动 `CURRENT`**：清单选择是 UI 层决策，备份格式一字未变，v13 旧档照常导入。


---

## 第 135 批交付结果（12.4）

实现 `339f6fba`（38 文件），push CI `47242776270` 全绿（**单次提交、无修复**），
release `47243636346` 全绿，tag `v0.2.114`，附件 3,739,280 B，坚果云 success。

| # | 实现期修正（本地自查阶段） | 处理 |
|---|---|---|
| 1 | 新增静态断言 `"append(" 恢复自 ")..."` 引号拼接成裸双引号，全量静态检查报 `SyntaxError` | 改单引号包裹，`py_compile` 后含未挂载脚本全量全绿 |
| 2 | `py_compile` 落盘 `.pyc`，被全量快照推送带进实现 commit（多一个 `added` 二进制） | 回填 commit 删除；以后本地语法自查改用不落盘的 `compile(open(p).read(), p, 'exec')` |

**结构自查照旧全过**：全 Kotlin 文件括号平衡 `BAD = 0`、
残留引用扫描（`findBackup` / `extrasTreeUri` / 旧 `importFrom` 与 `restore` 签名）
全部 clean。第 134 批沉淀的「推前本地模拟 + 结构自查」本批再加一条
「**自查命令不要产生会被推送的新文件**」。

**本批没改 workflow 行**：新断言加进已挂双流程的
`check_complete_backup_payload.py` 并翻转 `findBackup` 断言，
正是为了避开第 131 批的 YAML 缩进事故。


---

## 第 138 批设计：记住目录 / 落到那层 / 跳过选择器

### 新 `BackupFolderPrefs`

`backup/folder/BackupFolderPrefs.kt`：独立 SharedPreferences
`offline_ledger_backup_folder`，只存 `tree_uri` + `tree_label`。
`save()` 里 `takePersistableUriPermission(READ or WRITE)`，再查
`COLUMN_DISPLAY_NAME` 取一次目录名（用
`buildDocumentUriUsingTree(treeUri, getTreeDocumentId(treeUri))`，比直接查
tree Uri 可靠）。
`current()` 用 `contentResolver.persistedUriPermissions` 逐项比对 Uri 字符串，
要求读写权限都在，否则返回 `null`——**绝不返回半可用 Uri**。
`stale()` = 存过但权限失效，供 UI 提示重选。

**MUST NOT 进加密备份 payload**：Uri 权限是本机授权，换机后本就失效，
带过去只会指向一个没有权限的路径。与 `SnapshotPrefs.treeUri`
是两个独立偏好（快照是自动写、备份是手动选），刻意不复用。

### `SettingsPages` 三处改动

1. 两个 launcher 回调里 `BackupFolderPrefs.save(context, uri)` 并刷新
   `lastFolder`；卡片点击改成
   `launch(BackupFolderPrefs.initialUri(context))`。
   `OpenDocumentTree()` 的 `launch(Uri?)` 入参就是 `EXTRA_INITIAL_URI`，
   minSdk 26 原生支持，不需要新依赖。
2. 两张卡下各插一行 `BackupFolderShortcut`：「上次目录：xxx」+
   「直接用此目录导出 / 恢复」+「更换」。**直接用**完全不进系统界面：
   导出直接 `passwordMode = EXPORT`，恢复直接 `vm.scanBackups(...)` 走
   既有 0 / 1 / ≥2 分支。恢复原本的二次确认勾选仍在
   `BackupPasswordDialog` 里，不跳过。
   首次使用（`lastFolder == null`）整行不显示，卡片点击 `launch(null)`
   从根起步，与旧行为一致。
3. `BackupPasswordDialog` 加 `folderLabel: String?`，两种模式都在标题下
   显示「目标文件夹：xxx」。跳过系统选择器时用户仍能确认写到哪 / 读到哪。

权限失效时 `folderStale` 显示一行小灰字，卡片自然从根起步，不崩。

### 快照页同步收口

`SnapshotPrefs` 加 `initialUri(c)`（同样的 `persistedUriPermissions` 校验），
`SnapshotSettingsScreen` 的 tree launcher 改成
`launch(SnapshotPrefs.initialUri(context))`。快照页 `setTree()` 本来就
`takePersistableUriPermission`，本批只补「落回那一层」，两处不看齐会造成
「备份页记住了、快照页每次还从根起步」的新不一致。

### 两层书面漂移修正

| 位置 | 旧结论 | 本批处理 |
|---|---|---|
| 主 spec 第 324 条 Requirement 正文 | 「导出 SHALL 通过 `CreateDocument`、导入通过 `OpenDocument`」 | 第 134 批实现翻转时只在末尾加修订说明、**没改正文**。本批正式改写正文 + 加 2 个 Scenario，否则归档会把旧契约写回主 spec |
| `check_complete_backup_payload.py` | 断言 `exportLauncher.launch(null)` / `importLauncher.launch(null)` 必须存在 | 翻转成「MUST NOT 再写死 launch(null)」，改查 `BackupFolderPrefs.initialUri` / `save` / `stale` / 快捷入口，并留痕 |

这与第 137 批处理「活跃 delta 撞同一 Requirement」是同一套做法：
**当场修订活跃结论 + 留痕，新能力用新标题 ADDED**，不让两层 delta 打架。

### 考虑过的其他方案

| 方案 | 否决理由 |
|---|---|
| 拦截系统返回键 / 在系统界面上盖取消按钮 | DocumentsUI 不是我们的 Activity，做不到 |
| 改回单文件 `CreateDocument` / `OpenDocument` | 推翻图标伴随包 + 同目录扫描 + 多份备份清单 |
| 自建 App 内目录浏览页 | 首次授权仍必须走系统选择器，范围大收益小 |
| 把 tree Uri 塞进加密备份 payload | 换机后权限本就失效，只会留下死路径 |
| 复用 `SnapshotPrefs` 的 treeUri | 快照是自动写、备份是手动选，两个独立偏好混用会互相覆盖 |


---

## 第 138 批交付结果（12.4）

实现 `cb88cfc8`（41 文件 / 2 新增），push CI 全绿（**单次提交、无修复**），
release `47273437574` 全绿，tag `v0.2.117`，附件 3,755,664 B，
坚果云上传 success。

三个编译风险点都一次通过：

- `BackupFolderPrefs` 用 `DocumentsContract.buildDocumentUriUsingTree` 取
  目录显示名，整段包在 `runCatching` 里，provider 不给名字时回退「上次目录」
- `SettingsPages` 跨包引 `BackupFolderPrefs.Folder` 作 composable 参数类型，
  `onUse` / `onChange` 的 lambda 参数类型推断正常
- `BackupPasswordDialog` 加的是带默认值的参数，唯一调用点显式传入，
  没有第二处调用被破坏

唯一一处实现期修正是**静态脚本误报**（不是业务代码问题）：新脚本误以为
`SnapshotPrefs` 必须含 `FLAG_GRANT_READ_URI_PERMISSION`，实际该常量只在
`SnapshotSettingsScreen.setTree()` 的 `takePersistableUriPermission` 里出现；
改成校验 `persistedUriPermissions` 的读写标志后全绿。
教训写进活文档 §7.120：**写静态断言前先确认能力落在哪一层**，
别按「看起来应该在一起」猜。
