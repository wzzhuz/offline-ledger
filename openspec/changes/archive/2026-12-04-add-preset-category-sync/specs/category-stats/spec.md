# Delta for category-stats

## ADDED Requirements

### Requirement: 补充预制分类按 id 增量补种

系统 SHALL 在「设置 → 记账配置」提供独立入口「补充预制分类」，
数据源 SHALL 为随包 `assets/default_categories.json`（读取失败 SHALL 明确报错，
MUST NOT 静默显示「无缺失」）。比对 SHALL 只按 `id`：库中已存在该 id
（无论 `isArchived` / `name` / `enabled` / `sortOrder` 被如何修改）一律算「已存在、不补」，
MUST NOT 覆盖、改回、复活或重复插入。
预览 SHALL 逐条列出缺失项并支持勾选，确认前 SHALL 二次确认；
写入 SHALL 在单个 `db.withTransaction` 内按父先子后插入。
事务内 SHALL 二次校验 id 占用：若已被占用 SHALL **跳过并提示**，
MUST NOT 改号、MUST NOT 整表替换、MUST NOT 自动在启动 / 升级时执行。

#### Scenario: 老库缺 11009

- **GIVEN** 一个已使用一段时间、缺「日常 / 家用」(11009) 的库
- **WHEN** 打开「补充预制分类」
- **THEN** 预览恰好列出 11009 一条，其余 114 行不出现
- **AND** 勾选并二次确认后，既有分类的 `id / name / enabled / sortOrder / isArchived` 全量不变
- **AND** 再打开显示「无缺失」

#### Scenario: 改名 / 归档 / 停用的预制项

- **GIVEN** 使用者把 11001「理发美容」改名、归档并停用
- **WHEN** 打开「补充预制分类」
- **THEN** 11001 不出现在缺失预览中，库中该行任何字段都不变

#### Scenario: 导入旧备份之后

- **GIVEN** 使用者导入了一份不含新预制项的加密备份
- **WHEN** 打开「补充预制分类」
- **THEN** 备份里的分类表保持整表替换结果不变，缺失项可再次勾选补回
- **AND** 页面说明明确提示「导入旧备份后请再来补一次」

**理由**：`SeedCallback.onCreate` 只对全新库生效；使用者明确要求
「后续如果变稳定版还要继续加预制分类，能力必须提前具备」。
按 id 而非按名称，是因为名称可由使用者改名。

### Requirement: 手工与导入新建分类 ID 下限

预制分类 SHALL 永久占用 `1..99999`（一级 `1..99`、二级 `父ID×1000+序号`）。
手工新建、CSV 重建、Firefly III 导入新建的分类 SHALL 统一经
`PresetCategorySync.nextManualId(maxExistingId)` 分配，结果 SHALL ≥ `100000`。
老库已有的小 id 行 SHALL 保持不动；AUTOINCREMENT 空洞 MUST NOT 回填。

#### Scenario: 新建手工分类不侵占预制段

- **GIVEN** 库中最大分类 id 为 34004
- **WHEN** 手工新建一个分类
- **THEN** 新 id 为 100000（不是 34005）
- **AND** 之后新增预制项 11009 不会与之冲突

#### Scenario: 已越过下限的库

- **GIVEN** 库中最大分类 id 为 100137
- **WHEN** 再手工新建一个分类
- **THEN** 新 id 为 100138，单调不重复

**理由**：仅靠「占用则跳过」无法处理导过旧备份、手工 id 落在预制段的历史库，
必须从源头把两段分开。

### Requirement: 账户模板不参与补种

`AccountTemplates.ALL` 是编译期只读清单、不入库，随 APK 升级即为最新，
系统 SHALL NOT 提供账户模板的「和现有数据库对比 / 一键导入」入口，
MUST NOT 自动创建账户（会凭空增加账户并污染净资产）。

#### Scenario: 模板清单扩容

- **GIVEN** 新版 APK 的 `AccountTemplates.ALL` 新增若干银行
- **WHEN** 老用户覆盖安装后打开资产页快捷模板
- **THEN** 新模板直接可选，由使用者自行点选创建账户
- **AND** 库中账户数量不变

## MODIFIED Requirements

### Requirement: 分类导入必须整表替换（完整替换文本）

备份覆盖导入路径（`importBackup` / 快照恢复）SHALL 先清空 `categories`
再按父先子后整表插回，MUST NOT 按 id 增量合并、MUST NOT 按名称重映射、
MUST NOT 只恢复流水而丢弃分类表。备份文件是「分类表 + 表内引用」自洽闭环，
整表搬运与具体 id 数值无关。
「补充预制分类」是**独立显式入口**，不属于备份覆盖导入：
它 SHALL 按 id 只补缺失行，MUST NOT 清空 `categories`、MUST NOT 覆盖已存在行。

#### Scenario: 旧备份导入新版

- **GIVEN** 使用者持有一份不含新预制项的加密备份
- **WHEN** 在 v0.2.100 上恢复该备份
- **THEN** 关联不错乱（备份内 id 自洽）
- **AND** 旧分类表整体覆盖新清单，新版预制分类**不会自动生效**
- **AND** 装包说明 MUST 写明「导入旧备份后到「补充预制分类」再补一次」

**理由**：原句「任何分类导入路径」会把新增的显式补种入口一并禁掉；
收窄为备份覆盖路径后，两种语义各自的边界才清楚。

### Requirement: AUTOINCREMENT 空洞不回填且删除策略可恢复（完整替换文本）

系统 MUST NOT 回填 AUTOINCREMENT 因物理删除留下的 rowid 空洞；回填会让旧备份、
残留引用或归档行里的旧 id 被新分类顶上，造成静默关联错乱。
分类删除 SHALL 由 `CategoryDeletionPolicy.shouldArchive(linkedRecordCount, isPreset)` 判定：
有流水或属于预制清单的分类 MUST NOT 物理删，SHALL 统一转 `isArchived = 1`；
仅「手工新建且无流水」才可物理删。分类管理删除确认弹窗 SHALL 明确提示
「预制分类删除后不会自动补回，可到「记账配置 → 补充预制分类」按 id 检查并补回」。

#### Scenario: 误删预制分类

- **GIVEN** 使用者误点删除一个无流水的预制二级分类
- **WHEN** `deleteCategory` 执行
- **THEN** 该行转归档、id 与父子关系保留
- **AND** 「已归档」区显示「一级 / 二级」全名，点「恢复」即可回到录入侧

#### Scenario: 归档的预制项不会被补种复活

- **GIVEN** 一个已归档的预制分类
- **WHEN** 打开「补充预制分类」
- **THEN** 该 id 算已存在、不出现在缺失预览，归档状态不变

**理由**：第 51 批写「没有恢复默认分类入口」，第 121 批已落地显式补种入口，
理由是「MUST NOT 自动执行」而不是「不存在入口」，文案与理由必须同步。


---

## 第 122 批追加：可选字段同步（Q2=B）

## ADDED Requirements

### Requirement: 补充预制分类支持可选字段同步

「补充预制分类」SHALL 在按 id 比对后分两组预览：
**缺失项**（库中无该 id，可插入）与**字段不一致项**（库中已有该 id，
但 `name` / `iconKey` / `enabled` 与随包清单不同，可更新）。
两组 SHALL 各自逐条勾选，写入前 SHALL 二次确认，并在单个 `db.withTransaction` 内完成。
字段更新 SHALL 只写 `name` / `iconName` / `enabled` 三列，
MUST NOT 改 `id` / `type` / `parentId` / `level` / `isArchived` / `sortOrder` / `colorHex`，
MUST NOT 复活归档项、MUST NOT 覆盖使用者主动调整过的排序。
事务内 SHALL 二次校验 id：缺失项被占用则跳过并提示，已存在项被物理删除则跳过并提示。
数据源 SHALL 仍为随包 `assets/default_categories.json`，读取失败 SHALL 明确报错。

#### Scenario: 老库 3001 仍叫「加油充电」

- **GIVEN** 覆盖安装的老库里 `3001` 名为「加油充电」、`3007..3009` 为停用
- **WHEN** 打开「补充预制分类」
- **THEN** 「缺失项」组列出 `3010 车载用品`；「字段不一致」组列出 `3001`（改名）与
  `3002..3009`（图标 / 启用态顺延后不同）
- **AND** 全部勾选并二次确认后，`3001` 名为「加油」、养车 10 个二级全启用
- **AND** 任何分类的 `isArchived` / `sortOrder` / `type` / `parentId` 都不变
- **AND** 既有流水的 `categoryId` / `rootCategoryId` 全量不变

#### Scenario: 使用者主动归档的预制项

- **GIVEN** 使用者把某预制分类归档并改了排序
- **WHEN** 字段同步执行
- **THEN** 该行 `isArchived` 仍为 1、`sortOrder` 保持使用者设的值
- **AND** 只有清单定义字段被同步，且需使用者先勾选

**理由**：第 121 批「已存在一律不补」能安全加行，但无法处理清单改名 / 拆分 /
改启用态；Q2=B 把补种扩成「补种 + 可选字段同步」，仍坚持显式勾选与二次确认。

## MODIFIED Requirements

### Requirement: 补充预制分类按 id 增量补种（完整替换文本）

系统 SHALL 在「设置 → 记账配置」提供独立入口「补充预制分类」，
数据源 SHALL 为随包 `assets/default_categories.json`（读取失败 SHALL 明确报错）。
比对 SHALL 只按 `id`；写入 SHALL 在单个 `db.withTransaction` 内完成。
**第 122 批起**：库中已存在该 id 时 SHALL 进入「字段不一致」候选组，
由使用者逐条勾选后只同步 `name` / `iconName` / `enabled`（见本批 ADDED Requirement）；
MUST NOT 覆盖 `isArchived` / `sortOrder` / `type` / `parentId` / `level` / `colorHex`。
预览 SHALL 分两组并各自勾选，确认前 SHALL 二次确认；
缺失项写入 SHALL 按父先子后插入，事务内二次校验 id 占用，占用则跳过并提示，
MUST NOT 改号、MUST NOT 整表替换、MUST NOT 自动在启动 / 升级时执行。

#### Scenario: 老库缺 11009

- **GIVEN** 一个已使用一段时间、缺「日常 / 家用」(11009) 的库
- **WHEN** 打开「补充预制分类」
- **THEN** 「缺失项」预览列出 11009 一条，其余不出现
- **AND** 勾选并二次确认后，既有分类的 `id / isArchived / sortOrder` 全量不变
- **AND** 再打开「补充预制分类」显示「无缺失」

**理由**：Q2=B 之后「已存在不补」收窄为「已存在不重复插入、但可显式同步字段」。
