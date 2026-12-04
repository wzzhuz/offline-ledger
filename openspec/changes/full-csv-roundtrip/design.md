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
