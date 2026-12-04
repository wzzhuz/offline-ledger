# 技术设计：add-preset-category-sync

## 现状

| 路径 | 行为 |
|---|---|
| `SeedCallback.onCreate` | 只在**全新库**执行；读 `assets/default_categories.json`，`SeedCatalog.insertStatements` 逐行 INSERT；顺带种 3 个预置标签 |
| `LedgerRepository.createCategory` | `validateCategory` 后 `categoryDao.insert(c)`，id 由 `@PrimaryKey(autoGenerate=true)` 从 `sqlite_sequence` 历史 max+1 分配（第 51 批 design 算得 34005 起，但**没有下限机制**） |
| CSV 重建 / Firefly III 导入 | 两处直接 `categoryDao.insert(CategoryEntity(...))` 自动建分类，同样无下限 |
| `importBackup` | `categoryDao.clear()` → 父先子后整表插回，带显式 id；旧备份手工分类 id 可能落在 1502 起（第 90 批 design §3 已登记） |
| `category-stats` spec | 写死「任何分类导入路径 MUST NOT 按 id 增量合并」；删除弹窗写「恢复标准清单需全新安装且不导入旧备份」 |
| 第 51 批 design | 方案 C「加恢复缺失预制分类按钮」被否决，理由「要定义『改名过的算不算缺』，本轮范围外」 |

**根因**：改清单只影响全新库；老库没有任何「把新行补进去」的入口。
`AppDatabase.version` 稳定版前冻结、`Migrations.ALL` 为空，所以这不是升表问题，
补一行种子数据的成本远低于写 Migration。

## 方案

### 1. 纯 JVM 出口 `core/PresetCategorySync.kt`

```text
PresetCategoryRow(id, name, type, parentId, level, iconName, sortOrder, enabled)
PresetCategorySync.MANUAL_CATEGORY_ID_FLOOR = 100000
PresetCategorySync.PRESET_ID_CEILING       = 99999
nextManualId(maxExistingId) = max(maxExistingId + 1, 100000)
missing(preset, existingIds)              // 按 id，命中即已存在；父先子后排序
partition(chosen, occupiedIds)            // 事务内二次校验，占用则跳过并提示
```

零 Context、零 DI、零表结构变更，可直接写 JVM 单测（与 `CategoryDeletionPolicy` 同构）。
`SeedData.isPresetCategoryId` 仍是「清单 id 集合」比对、不解析数值段位，不违反「ID 无语义」。

### 2. 落库走账本唯一写入口

- `CategoryDao` 新增 `SELECT COALESCE(MAX(id), 0) FROM categories` → `maxId()`。
- `LedgerRepository` 新增私有 `insertManualCategory(c)`：
  `PresetCategorySync.nextManualId(categoryDao.maxId())` 后 `c.copy(id=...)` 插入。
  `createCategory` 与 CSV / Firefly 两处自动建分类统一改走它。
  手工段与预制段从此不重叠，老库已有小 id 行一个不动，AUTOINCREMENT 空洞仍不回填。
- `missingPresetCategories(rows)`：只读，按 id 取差集。
- `importPresetCategories(rows)`：`db.withTransaction` 内先取全量 id 集合 →
  `partition` → 父先子后插入 → 返回 `PresetSyncOutcome(inserted, skippedIds)`。
  备份覆盖导入 `importBackup` 一字不改，仍是整表替换。

### 3. 入口与交互

- 新增 `ui/settings/PresetCategorySyncScreen.kt`（Screen + 独立 ViewModel），
  `ledgerFactory` 注入 `LedgerRepository` 与 `Context`（读 assets）。
- 「记账配置」页「分类管理」卡下方新增 `SettingGroupCard("补充预制分类", ...) { onOpen("preset-sync") }`；
  设置一级 7 张卡不变（第 96 / 108 批层级契约由 `check_settings_menu.py` 守住）。
- 流程：**检查缺失 → 惰性列表逐条勾选 → 按钮触发二次确认 AlertDialog → 单事务写入 → 结果提示**。
- 名称刻意不叫「导入」：「数据与备份」已有账单导入 / Firefly III / 从 CSV 重建，
  一个入口两种语义比没有入口更糟（活文档 §7.18），且补种是增量插行、备份是整表替换，语义相反。
- 成功后 `DataRefreshBus.notifyChanged()`，明细 / 统计候选立即重查。

### 4. 边界与提示文案

- 比对**只按 id**：`isArchived` / `name` / `enabled` / `sortOrder` 被改过都算已存在、不补。
- 事务内 id 被占用 → 跳过并在结果里列出 id，MUST NOT 改号、MUST NOT 覆盖。
- 页面明确提示：「导入旧加密备份后请再来补一次（备份会整表覆盖分类表）」。
- 读取 assets 失败时 SHALL 显示错误，MUST NOT 静默显示「无缺失」。
- 账户模板不入库，不做同步；页面不提供任何账户创建动作。

## 考虑过的其他方案

| 方案 | 优点 | 为什么没选 |
|---|---|---|
| 整表替换恢复标准清单 | 实现最简 | 会清空用户自定义分类与全部改名 / 排序，违反「数据是你的」 |
| 按名称比对 | 不依赖 id 数值 | 用户改一次名就重复插入一条，且无法区分「改名的预制」与「手工同名」 |
| `onCreate` 之外冷启动自动补种 | 用户零操作 | 第 51 批已否决：会复活使用者主动归档 / 停用的分类；且每次启动写库违反「记账不能变慢」 |
| 为覆盖安装写一次性 Migration | 无需用户点 | 稳定版前 `version` 冻结、`Migrations.ALL` 为空；且 Migration 无条件执行，同样会覆盖用户意图 |
| 账户模板也做「和现有数据库对比」并一键创建 | 看起来对称 | `AccountTemplates.ALL` 编译期只读、不入库，没有可比对象；自动建账户会凭空增加账户并污染净资产 |
| 一键全导（不给勾选） | 少一步 | 使用者明确要「预览缺失清单 + 逐条勾选 + 二次确认」；且勾选项是「不覆盖用户意图」的最后一道人工闸 |
| **方案 C「恢复缺失预制分类」按钮（第 51 批曾否决）** | —— | **本批显式翻转解禁**。当年否决理由是「要定义『改名过的算不算缺』，本轮范围外」；本批用「按 id 比对 + 已存在不补」回答了它：改名过的 id 仍命中 → 算已存在 → 不补、不覆盖、不复活。留痕以免半年后照旧表再否决一次 |
| 按 id 占用时另分配新 id | 不丢这条预制 | 使用者明确选「跳过并提示」；改号会让清单 id 与库 id 失去契约，后续补种永远认为它缺失 |

## 取舍

**牺牲**：老用户需要主动点一次；不做冷启动自动同步。
**换取**：用户意图（改名 / 停用 / 归档 / 排序）零覆盖，零改表、零 Migration、
零新增依赖，且稳定版之后仍能继续加预制分类。

## 风险

1. **旧备份整表覆盖**：`importBackup` 会把备份里的分类表整体写回，之前补的项可能消失。
   缓解：页面与装包说明明确写「导入后请再来补一次」；本 change 不改备份闭环。
2. **并发占用**：预览后、确认前另一处写入占了同一个 id。
   缓解：事务内二次 `byId/all()` 校验，`partition` 跳过并列出 id。
3. **ID 下限与老库小 id 共存**：老库里已有的 `34005` 等行保持不动；只有今后新建才 ≥ 100000。
   缓解：`nextManualId` 取 `max(max+1, floor)`，单调不重复；单测覆盖两种起点。
4. **两层 delta 打架**：`restructure-preset-categories` 与本 change 都动 `category-stats/spec.md`。
   缓解：按 Requirement 标题分别 MODIFIED / ADDED，归档合并时 MUST NOT 整块覆盖。
5. **CI 全绿不替代真机**：R8 包启动、入口可见性、勾选手感、补种后统计是否立即刷新，
   沙盒无法验证，列进 `tasks.md` 真机验收。


---

## 6. 第 122 批：Q2=B 字段同步（第 121 批「已存在不补」的边界收窄）

**第 121 批原记录**：「按 id 比对：命中即算已存在、不补，
无论 `isArchived` / `name` / `enabled` / `sortOrder` 被如何修改，
MUST NOT 覆盖、改回、复活或重复插入」。

**本批结论：保留骨架，收窄边界**。
「不覆盖」的边界从**整行**收窄到「除三个清单定义字段外的所有字段」：

```
PresetCategorySync.diff(preset, existing): PresetSyncDiff
  missing  = preset 中 id 不在 existingIds 的行（父先子后排序）
  outdated = preset 中 id 命中，且 name / iconName / enabled 任一不同的行
             只比较这三个字段；isArchived / sortOrder / type / parentId /
             level / colorHex 一律不参与比较、更不参与写入
```

`importPresetCategories(missing, outdated)` 在单个 `db.withTransaction` 内：

1. `missing` 用既有 `partition` 二次校验 id 占用，占用则跳过并列出 id；
2. `outdated` 按 id 二次查行，行已不存在（被物理删）则跳过并列出 id；
   存在则 `categoryDao.update(current.copy(name = ..., iconName = ..., enabled = ...))`；
3. 返回 `PresetSyncOutcome(inserted, updated, skippedIds)`。

**UI**：`PresetSyncUiState` 增加 `outdated: List<PresetCategoryRow>` 与
`checkedOutdatedIds: Set<Long>`；页面分「缺失项（可补入）」「字段不一致（可同步）」
两段，各自全选 / 逐条勾选；二次确认弹窗分两行写清将补入 N 条、同步 M 条；
结果提示同步条数与跳过 id。说明文案明确「只同步名称 / 图标 / 启用态，
不动归档 / 排序 / 收支类型 / 父子关系」。

**仍然保留的约束**（不是全盘推翻）：
- 不自动执行，`onCreate` 之外零写库；
- 不复活归档、不覆盖排序、不改 `type` / `parentId`；
- 缺失项 id 被占用仍跳过并提示，MUST NOT 改号；
- `importBackup` 整表替换口径一字不动，恢复后需再来补一次；
- 账户模板不参与。

**考虑过的其他方案**

| 方案 | 为什么没选 |
|---|---|
| A 只管全新库，老库手动改名 / 启用 | 违背「稳定版后继续加预制分类，能力必须提前具备」 |
| C 定向 `UPDATE` 无条件覆盖 | 会抹掉使用者主动改名 / 停用 / 排序，违反「数据是你的」 |
| 按名称比对 | 一改名就重复插入（第 121 批已否决） |
| 同步全部字段（含 sortOrder / enabled / iconName / name） | 会把使用者排序改回清单默认，等于覆盖用户意图 |
| 冷启动自动 diff 并写入 | 每次启动写库，且用户无法逐条确认 |
| 为兼容旧 id 只追加 3010、不重排 | Q3 明确 id 可重排；且老库旧名仍留着没解决 |

**留痕理由**：第 51 批以「改名过的算不算缺」否决方案 C，
第 121 批用「按 id 比对」翻转；本批再把「已存在不补」的一半翻转。
三次都写进 design，避免有人照着旧表再否决一次。

## 7. 风险

1. **历史流水引用**：字段同步只改 `categories` 三列，不碰 `records`，
   `categoryId` / `rootCategoryId` 全量不变；单测与静态脚本锁住这一点。
2. **并发占用 / 物理删除**：预览后被别处写入占了 id、或行被删。
   缓解：事务内二次校验，跳过并列出 id。
3. **备份恢复回退**：`importBackup` 整表替换会把旧名写回。
   缓解：页面与装包说明明确「导入后请再来补一次」，本 change 不改备份闭环。
4. **深色 / 窄屏下两组预览可读性**：真机验收项覆盖，CI 不替代。
