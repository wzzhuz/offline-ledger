# design（第 142 批）

## 决策 1：为什么是单文件 ZIP 而不是多段 CSV / 多文件目录

| 方案 | 判断 |
|---|---|
| 单文件多段 .csv | 解析状态机要重写，一张 sheet 混多套表头，人眼没法看 |
| 多文件目录 | 必须选目录，逐层退摩擦原样回来；漏拷一张即部分恢复 |
| **单文件 ZIP（采用）** | 拷一个文件；内部按表分 CSV 复用逐表解析；manifest 可做完整性校验；`java.util.zip` 零新增依赖 |

ZIP 不加密，只是容器，解压后全是明文 CSV。安全校验与 `IconPackCodec` 同构。

## 决策 2：为什么规则不随包迁移

`RuleDefinition.conditions[].categoryId` / `accountId`、`actions[].categoryId` /
`accountId`、迁移映射的 `fromCategoryId` / `toCategoryId` 全是旧 id，且序列化成
一个 `definitionJson` 字符串。compact 后必须递归解析 JSON → 按稳定名映射 → 重序列化；
只换表层 `groupId` 漏掉内部，规则不会报错、不会崩，只是**静默不命中或误命中**——
正是 `category-stats` 第 806 条 Requirement 警告的病。手工在 UI 重选分类 / 账户
会自动写入新 id，天然免疫。预算 / 模板 / 周期规则字段扁平、映射可复用，边际成本低，带上。

## 决策 3：复用 importBackup 而不是新写事务

`importBackup` 已含 `PRAGMA defer_foreign_keys=ON`、清空前断开 `categories.parentId`
自引用、父先子后拓扑插入、提交前 `PRAGMA foreign_key_check`、末尾
`rebuildAllBalancesInternal()` 与偏好写回。全量包 → `BackupFile` 只做翻译，
避免第二套写库路径出现两套真相。

代价：`importBackup` 会按空 payload 清掉回收站 / 余额调整 / 分期计划 / 规则组，
与本包「不迁移这些」一致，manifest 明列。`prefs.defaultAccountId` 在事务外归零。

## 决策 4：预制分类 id 不能一起压平

`SeedData.isPresetCategoryId(id)` 按清单固定 id 集合判定；若把所有分类压成 1..N，
手工分类会落进预制段，删除策略与「补充预制分类按 id 比对」全部错乱。
故包里 `categories.csv` 带 `presetId`（随 APK 内置清单的稳定业务键，不是 rowid），
Planner 对预制行沿用该值，手工行从 100000 起连续。这保留了「预制段天然稀疏」的设计，
主表其余部分仍紧凑。

## 决策 5：不需要 ledgerEpoch

第 142 批之前的「单事务重映射 + 重置 sequence + epoch」是为**原位换号且保住旧备份**
设计的。本方案把编号体系换成了「CSV 里根本没有 id」：旧加密备份整表恢复回旧体系、
自洽；全量包重建得到新体系、自洽；两者不会混用。代价是用户纪律——恢复一次旧档，
紧凑化即白做。文案与 manifest 明确写出。

## 已知边界（登记，不改代码）

- 覆盖恢复（未清库）时本机虚拟账本定义 / 偏好里可能残留旧账户 id；系统清库场景没有此问题。
- 差额 0 的「账实相符」锚点、余额调整记录无快照可迁，重建后为空且锚点归零，余额真相源自洽。
- `linkedRecordId` 只保留包内仍存在的关联，指向包外行的引用丢弃（避免悬空）。


## 实现期自查（本地，未浪费 CI）

全量静态首跑 **2 个 FAIL**，都在本地修完，push CI / release 均单次全绿、零修复：

1. `check_kotlin_strings.py` 把 Kotlin 字符字面量 `'"'` 里的双引号当未闭合字符串（5 行误报）。
   照 `CsvCodec.QUOTE_CODE = 0x22` 的既有口径改成 `it.code == QUOTE_CODE` / `QUOTE.toString()`，
   顺带把 `${mf["version"]}` 这种模板内嵌引号提成局部变量，避免括号平衡工具误判。
2. `check_archive_state.py` 第 141 批写死「活跃 change 必须为 0」。归档之后新开批次当然会
   新建活跃 change，把 0 当永久断言会把正常开发判成回归——正是第 141 批 design 登记的
   「活跃期 vs 归档期语义相反」教训。改为「只允许当期白名单批次且四件套齐，历史 17 个回流仍报错」。

另：`check_version_single_source.py` 拦下了守护脚本注释里顺手写的版本号字面量，
再次验证第 139 批 P3-a 的单一真相确实在生效。


## 第 143 批设计：单文件容器与「一个开关管三类导出」

### 决策 6：容器而不是伴随包

`BackupContainerCodec` 把 `data.olbk`（**原密文逐字节不变**）、可选 `icons.zip`（明文）、`manifest.txt` 装进一个 ZIP。文件名仍是 `.olbk` / `.ledgerbak`，解码器嗅探 `PK\x03\x04`：非 ZIP 一律当存量裸密文 → 坚果云与快照目录的旧文件零兼容成本。

- 密文不重新加密、不套第二层格式，`SecureBackupCodec` 一行不动。
- `icons.zip` 复用 `IconPackCodec`（文件名白名单 / PNG 头 / 大小上限）。
- manifest 的 `icons=<n>` **只作提示、不强制校验**：使用者在桌面手工删掉 `icons.zip` 后仍能恢复数据（这正是使用者要的「图标可选增强」）。
- 自动快照同名同目录、保留 7 份、`.tmp → 回读校验 → rename` 原子写全部不动，只把写进去的 bytes 从密文换成容器。

### 决策 7：为什么这是第三次翻转 spec 324 条

第 134 批 单文件 → 目录（为了同目录图标包）；第 138 批 目录细化（记住上次目录 + 快捷行）；本批 目录 → 单文件容器。旧文一字保留，追加第 143 批章节写清「前两次的前提是图标必须与主文件并列；把图标作为容器内条目后，前提消失」。五批翻三次恰好说明容器选错了，一次性定死比继续打补丁更防腐化。

### 决策 8：旧 CSV 删到哪一层

`CsvCodec.HEADER`（16 列）其实是「导入账单」的模板表头，`parseImport` / `findImportCandidates` / 8 个既有单测都靠它。删除的是**产品侧自有导出与回灌能力**，不是模板本身：

| 删 | 留 |
|---|---|
| `exportCsvTo` / `readCsvPlan(rebuild=true)` / `confirmCsvImport` 的 rebuild 分支 | `parseImport` / `detectFormat` / `HEADER` |
| `parseRebuild` / `CsvRebuildResolver` / `CsvRebuildOutcome` / `rebuildFromOwnCsv` | `CsvRow` / `CsvParseResult` / `ImportCandidate` |
| 两张设置页卡片与说明文案 | `CsvCodec.export`（仅模板样本与单测） |

读旧 16 列文件时给出明确提示「v0.2.120 起不再提供回灌，请改用全量 CSV 包」，不静默当成第三方账单。

### 决策 9：一个开关，三处读

`LedgerPrefs.includeIconsInExport`（默认 true）被加密备份导出、自动快照、全量 CSV 包导出共同读取。不进 `BackupPreferences` 白名单，避免动备份 `CURRENT`；它是「本机导出偏好」，恢复旧备份时不该被覆盖。

### 实现期自查（本地，未浪费 CI）

- `IconPackCodec.iconsNameFor` 保留给旧伴随包兼容测试用，生产路径已不再调用（避免改动既有单测）。
- `BackupPasswordDialog.folderLabel` 参数保留但调用方不再传（默认 null），避免改动弹窗其它 UI。


## 第 143 批实现期自查（CI 暴露，本地无 Android SDK）

首推 `cde2428f` 的 `:app:compileDebugKotlin` 报 4 条 `e:`，均由本批改动引入，
本地只能跑静态脚本 / YAML / 括号启发式，编译必须靠 CI：

1. `SnapshotWriter.kt` **重复 import `LedgerPrefs`**：原文件已有该 import（captureExtras
   要用），替换 `IconPackCodec` import 时又加了一行 → `Conflicting import ... is ambiguous`。
   改 import 前 MUST 先看该文件是否已有同名 import。
2. `confirmFullCsvRebuild()` 函数体新增 `installIcons(context, ...)` /
   `localIconIds(context)`，但签名没带 `context` → 编译器把 `context` 当成协程属性，
   报 `Function invocation 'context(...)' expected`（2 处）。**改了函数体要同步改签名与所有调用点**。
3. 全量静态脚本生成的 `scripts/__pycache__/version_contract.cpython-312.pyc` 被
   `push_commit.py` 当新增文件推上远端（第 135 批同款坑）。已用显式删除白名单清掉；
   此后自查统一带 `PYTHONDONTWRITEBYTECODE=1`，并在推送前 `find -name '*.pyc' -delete`。

三条都写进活文档：编译错误只能靠 CI 暴露时，先把「签名 / import / 调用点」三处对齐自查一遍，
再推。
