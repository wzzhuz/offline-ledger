# 设计 · Firefly III 导入映射补全（第 74 批 / v0.2.53）

## 1. 分层与零升表

```
FireflyImportScreen (Compose)
  ├─ 分类映射行 → CategorySelectDialog(既有只读组件，零改动)
  │                  └─ onSelect(CategorySelectChoice{categoryId, displayLabel, level})
  ├─ 期初策略行  → FilterChip × 3 (FireflyOpeningPolicy)
  └─ 账户映射行  → 现有 accountBaseLabel + 新增期初两值回显
        ↓ 内存态
FireflyCategoryChoice(+targetCategoryId/+targetDisplayName)
FireflyMapping(openingPolicy: FireflyOpeningPolicy)
        ↓ 单事务
LedgerRepository.importFirefly
  ├─ 分类：按 id 命中 → (rootId, childId?) 直接进 categoryIds
  └─ 期初：KEEP / OVERWRITE / ADJUST(→ balance_adjustments)
```

映射模型是纯内存态（`FireflyModels.kt` 全是 data class / enum），
**不碰 Room Entity、不升 `version = 7`、不注册 Migration**。
所以 v0.2.52 可直接覆盖安装，数据不丢。

## 2. Q1A：为什么用 `CategorySelectDialog` 而不是扩展下拉

`CategorySelectDialog`（第 56–58 批）已经是记一笔「分类 ›」与明细筛选
「分类」共用的只读组件：

- `categories: List<CategoryEntity>` / `type: RecordType?` /
  `selectedId: Long?` / `allowAll: Boolean` / `title` /
  `onSelect: (CategorySelectChoice) -> Unit` / `onDismiss`
- 内部已按 `!isArchived && (type == null || it.type == type)` 过滤，
  搜索跨组平铺，左分组导航 + 右 4 列彩色图标网格
- `choose(c)` 返回 `CategorySelectChoice(c.id, rootId, c.name, displayLabel, c.level)`
  —— **id 与拼父级的显示名都有**，正好对应本批的两个新字段

复用它的三个好处：① 分类数量再多也不挤（下拉会变成上百项长列表）；
② 与活跃 change `record-category-picker-and-root-select` 共用同一个组件，
   不会造出第二套选择器；③ 零新增依赖、零写库路径。

`allowAll = false`：左导航首项「全部一级」只切分组、不触发 `onSelect`，
因此选择器返回的 `categoryId` 恒非 null。`⋯` 下拉保留两个动作项
（「按原名自动新建」「不设分类」），**不含任何分类** —— 这正是使用者
「不要下拉框一个个分类选」的边界。

### 执行层按 id 而不是按名字

```kotlin
val selectedId = choice?.targetCategoryId
if (selectedId != null) {
    val hit = existingCategories.firstOrNull { it.id == selectedId && !it.isArchived }
        ?: throw IllegalArgumentException(...)
    require(hit.type == type) { "分类映射类型不一致" }
    val rootId = if (hit.level == 0) hit.id else (hit.parentId ?: hit.id)
    categoryIds[ck.key()] = Pair(rootId, if (hit.level == 1) hit.id else null)
    return@forEach                       // 不再走按原名建树
}
```

`Pair(rootId, childIdOrNull)` 与既有写流水语句
`categoryId = pair?.second ?: pair?.first` 完全兼容：
选一级时 `second = null` 落到 root；选二级时 `second = childId`。
`withResolvedRoot()` 仍会在写库前重算 `rootCategoryId`，双保险。

未选 id 时保留旧路径（`targetRoot` 覆写 rootName + 按名字复用/新建子类），
即「按原名自动新建」。`SettingsViewModel` 的同名一级自动预填也改成按 id
写入 `targetCategoryId`，默认行为等价但不再按名字匹配。

## 3. Q2A：三态期初与「重写历史起点」的风险

`initialBalanceCents` 是余额真相源，`rebuildAllBalancesInternal()` 按
「期初 + 全部流水增量 + adjustments」算 `balanceCents`。因此：

| 策略 | 写什么 | 空账户 | 已有流水账户 |
|---|---|---|---|
| `KEEP`（默认） | 什么都不写 | 余额 = 原期初 | 余额 = 原期初 + 全部流水 |
| `OVERWRITE` | `initialBalanceCents = FF3期初` | 余额 = FF3期初（≈ 改余额，安全） | **全部历史余额整体平移**，已对账余额会变 |
| `ADJUST` | 一条 `BalanceAdjustmentEntity(delta)` | 同 OVERWRITE 终值 | 终值同 OVERWRITE，但 **期初保持原值、历史起点不重写** |

`delta = FF3期初 − 当前期初`。`ADJUST` 插一条
`source = "FIREFLY_OPENING"` 的调整，末尾统一重算后：

```
余额 = 原期初 + (FF3期初 − 原期初) + 流水 = FF3期初 + 流水
```

与 `OVERWRITE` 终值一致，但 `initialBalanceCents` 没变，
对账快照 / 核对基线不受影响。这正是把「覆盖」与「调整」分开的价值。

### 幂等

`OVERWRITE` 天然幂等（第二次 set 同值）。`KEEP` 什么都没做。
**`ADJUST` 不幂等**：第二次导入同一份文件时流水会被
`(FIREFLY_III, journal_id)` 全跳过，但期初段会再跑一遍，
若再插一条相同 `delta` 就会把差额累加两次。
因此插入前查 `adjustmentDao.allActive()` 中同账户同 `FIREFLY_OPENING`
的调整，已存在则不再插。代价：第一次导入后若手工改过该账户期初，
第二次导入不会重新调整 —— 如实登记为边界，比重复累加安全。

### Q3A：修掉暗条件

原代码 `if (mapping.overwriteOpeningForExisting && targetName == name)`。
`targetName == name` 要求映射目标名与 FF3 原名完全相同，
改名映射时开关开着也静默走 `openingsSkipped`。
本批 `OVERWRITE` 分支去掉该条件，并在 UI 说明里明示后果。

## 4. 预览行两值回显

`FireflyImportState` 新增 `openingBySource: Map<String, Long>`，
在 ViewModel 用与 repository **完全相同**的口径
（OPENING 行按 `sourceName` 累加 `Cents.fromYuan(...).value`）算出，
供账户行显示「当前期初 ¥X · FF3 期初 ¥Y / 无（不动）」。
当前期初从 `state.accounts` 按 `(targetName, targetCardLast4)` 复合匹配取。
不加新 DAO 查询、不改 `RecordDao`。

## 5. 明确未动

`CategorySelectDialog.kt`、`CategoryDisplay`、`AccountEntity`、
`CategoryEntity`、所有 DAO、`AppDatabase.version = 7`、`Migrations.ALL`、
`SeedData`、备份 DTO / SnapshotCodec、CSV 复合匹配键、
FF3 幂等键、统计口径、`LedgerTheme`、`build.yml`、零 `INTERNET`。


---

## 6. 第 123 批：四级分类推断（翻转第 74 批「只按 root 预填」）

### 现状与根因

`readFireflyPlan` 第 74 批把「同名一级自动预填」改成按 id，但条件是：

```kotlin
val rootHit = existingCategories.firstOrNull {
    it.level == 0 && it.type.name == ck.type && it.name == ck.root
}
```

`ck.child` 不参与。而 `importFirefly` 的按 id 分支一旦命中就
`return@forEach`，连旧路径里「按 child 名复用同名二级」都跳过了。
于是 **自动建议越准，越不会落到二级** —— 这正是使用者说的「有点弱」。

### 纯 JVM 出口

新建 `backup/csv/FireflyCategoryInference.kt`，用不依赖 Room 的
`FireflyCategoryRef(id, name, type, parentId, level)`：

| 级 | 条件 | 动作 |
|---|---|---|
| P1 | 一级名 == root 且其下二级名 == child（恰好 1 条） | 返回该**二级** |
| P2 | 一级名恰好 1 条命中 | 返回该一级（零回归） |
| P3 | 一级未命中，同 type 二级里 child 名全局恰好 1 条 | 返回该二级 |
| P4 | 其余 | 返回 null → 保持「按原名自动新建」 |

**多命中不猜**：roots > 1 直接返回 null；P1 命中多条也不返回。
清单 v5 里 100 个二级名跨父级零重复（已脚本核过），P3 的全局唯一是安全前提；
使用者手工造了重名二级时自动退回 P4，预览里仍可手动选。
`isArchived` 由 ViewModel 在取数时过滤，Ref 不带该字段。

显示名由 ViewModel 拼：二级 → `父级名 / 二级名`，一级 → 裸名，
写进 `targetDisplayName` 供副行回显；`targetCategoryId` 仍是唯一真相源。

### 考虑过的其他方案

| 方案 | 为什么没选 |
|---|---|
| 在 `readFireflyPlan` 里直接写筛选逻辑 | 有 DAO 依赖，纯 JVM 单测测不了；第 122 批刚吃过「顶层 @Test」的亏 |
| 自动预填一级后仍让 repository 按 child 名找二级 | 两套真相，且「按 id 精确映射」契约被破坏 |
| 按名称而非 id 映射 | 第 74 批 Q1A 已否决，同名会串 |
| 把所有分类塞回 `DropdownMenu` | 使用者第 74 批明确否决 |
| 二级名多命中时取第一条 | 违反 `CategoryInference` / `resolveAccount` 既有「不猜」口径 |

**翻转留痕**：第 74 批 design §2 写「同名一级自动预填也改成按 id，
默认行为等价但不再按名字匹配」——本批把「同名」从一级扩到两级。
否决理由没过期，是**范围**变了；写清留痕，避免半年后有人照旧表再收窄回去。

## 7. 第 123 批：FF3 账户名尾号解析与复合匹配

### 样本（来自 `FireflyCsvCodecTest` 真实行）

| FF3 账户名 | 解析结果 | 现状 |
|---|---|---|
| `交通银行信用卡2203` | `交通银行信用卡` / `2203` | 全名入库、无卡号 |
| `中国银行9565` | `中国银行` / `9565` | 同上 |
| `中国银行7375` | `中国银行` / `7375` | 同上 |
| `中国石化加油卡-5663` | `中国石化加油卡` / `5663` | 同上 |
| `支付宝花呗` / `美团月付` | 无尾号 | 保持原名 |

`AccountCsvMatch.parseAccountCell` 的正则只认 `^(.*?)\s*\((\d{4})\)$`
（半角括号 + 可选空格），裸尾数与 `-尾数` 全漏。

### 纯 JVM 出口

新建 `backup/csv/FireflyAccountName.kt`，三段顺序：

1. **复用既有 CSV 口径** `parseAccountCell(raw, null)`：
   半角括号 / 展示名后缀（`工商银行 (1122)`）→ `(纯名, last4)`；
2. **补全角括号** `（1122）` / `(1122)` 无空格变体；
3. **补裸尾数与分隔尾数** `^(.*?)[\s\-—_]*(\d{4})$`：
   末尾恰好 4 位数字，分隔符可为空格 / `-` / `—` / `_` 或直接连接。

边界（防止把年份 / 编号误判成卡号）：

- 纯名 MUST 长度 ≥ 2 且至少含一个非数字字符，MUST NOT 是纯数字；
- 末尾非 4 位数字（如 `我的卡 (12)`）一律不提取，原名原样保留；
- 全名是纯数字时不提取；
- **已知边界**：`XX2024` 这类名字会被识别成 `XX` / `2024`。
  预览行会显示「识别尾号 2024」，使用者可在下拉里改回新建或映射到别的账户，
  不是不可恢复；不为此加「必须含银行/卡字样」的白名单，避免误伤
  `CMB1234` 之类合法命名。

### 落位

```
FireflyAccountChoice(+sourceCardLast4)   ← 预览可改，不覆盖 targetCardLast4
readFireflyPlan:
  parsed = FireflyAccountName.parse(name)
  resolveAccount(AccountRef(id,name,cardLast4) 列表,
                 ParsedAccount(parsed.pureName, parsed.cardLast4))
    → Unique 才自动映射；Missing / Ambiguous 保持 isNew
importFirefly 新建分支:
  AccountEntity(name = parsed.pureName, cardLast4 = parsed.cardLast4, ...)
```

复用 `resolveAccount` 而不是另写一套，直接继承第 98 批的
「卡种词归一 + `(name, cardLast4)` 复合键 + 同名多条报歧义」口径：
FF3「交通银行信用卡2203」对上本机「交通银行 / 2203」时，
`stripCardKind` 会把前者剥成「交通银行」，last4 一致 → Unique。

`plan.accountNames` 仍以**原始名**作 `accountIds` / `openingBySource` 的 key，
`inferAccountType(name)` 仍吃原始名，两条口径一字不动。
`FireflyImportScreen` 账户行在副行加「识别尾号 xxxx」小字，
不改变下拉项与三态期初的任何既有交互。

### 考虑过的其他方案

| 方案 | 为什么没选 |
|---|---|
| 只把 CSV 的 `parseAccountCell` 接过来 | 裸尾数 / `-尾数` 全漏，等于没修 |
| 扩 `CARD_SUFFIX` 正则让它同时吃裸尾数 | 会改变自有 CSV 与支付宝账单的匹配语义，第 98 批零回归被破坏 |
| 新建账户保留原名、只补 `cardLast4` | 展示会变成「中国银行9565 (9565)」，重复且难看 |
| 把尾号写进 `targetCardLast4` | 那是映射目标的卡号，源尾号是另一件事，会污染下拉选择 |
| 为卡号升表 / 写 Migration | `cardLast4` 列自第 30 批就在，零改表即可 |

## 8. 静态检查口径翻转（第 74 批脚本）

`check_firefly_mapping.py` 原有两条断言在第 123 批会撞红：

1. `len(titles) != 2` → delta 由 2 条 ADDED 增至 **4 条**；
2. `if r["t"] in base_titles: 报错「ADDED 与基线标题冲突」` ——
   第 74 批假设 delta **不合并**回主 spec，而第 122 批起工作流已改为
   delta 同批合并回主 spec（单一真相源）。该断言对旧 2 条仍成立、
   对新 2 条会误报，故改为「新 2 条 MUST 已在主 spec」的正向断言。

同时新增：两个纯 JVM 文件存在、`resolveAccount` / `sourceCardLast4` /
`FireflyCategoryInference.pick` / `识别尾号` / 新建账户写 `cardLast4`
等结构断言，以及 `defaultVersionName = "0.2.102"`。

## 9. 明确未动（第 123 批）

`AppDatabase.version = 12`、`Migrations.ALL`、`AccountEntity` / `CategoryEntity`、
所有 DAO、`CategorySelectDialog`、`CategoryDisplay`、备份 DTO /
SnapshotCodec / CsvCodec、FF3 幂等键、三态期初、统计口径、
`build.yml` 步骤、4 Tab、三条铁律、零 `INTERNET`。


**补充（实现期）**：核查发现第 74 批虽新建了 `check_firefly_mapping.py`，
但 `build.yml` / `release.yml` 都未调用它 —— 本批把脚本接进两个 workflow，
并加一条「双 CI 接入」防回归断言。在此之前该脚本只在本地跑，
CI 全绿并不代表它的断言真的执行过。


## 10. 第 123 批实现期：CI 诊断增强与三处编译修复

**诊断**：`build.yml` / `release.yml` 单测 step 失败时把 Gradle 错误行输出为
`::error::` annotation（job log 端点在沙盒 403，annotation 可从 API 读到）。
门禁语义与 `${PIPESTATUS[0]}` 退出码不变。

**三处编译修复**（业务逻辑零改动）：

1. `FireflyCategoryInference` 的 P1 原写 `it.parentId in rootIds`：
   `Long?` 传给 `Set<Long>.contains(Long)` 在 Kotlin 不编译，
   改为局部 `val pid` 判空后 `rootIds.contains(pid)`；
2. 两份新单测统一改非 nullable `assertEquals`，避免 JUnit 重载歧义；
3. **真正根因**：`importFirefly` 新建账户处把
   `val parsed = FireflyAccountName.parse(name)` 写进了
   `accountDao.insert(` 的实参位置 —— Kotlin 不允许在函数实参区声明 `val`。
   移到 `val id = accountDao.insert(` 之前即通过。

`check_firefly_mapping.py` 已加三条防复发断言：
`rootIds.contains(pid)` 存在、无 `parentId in rootIds`、
`val parsed` 声明 MUST 在 `insert` 之前且不在实参区。


## 11. 第 124 批：说明的呈现形式也是产品决策

使用者否决了「改代码补 P3′」，选择自己去调整 FF3 命名，只要求
「加一下说明」+「大段文本精简凝练，大段文字会减少阅读意愿」。
这句话值得当成约束记下来，不是客套话。

### 原来为什么劝退

选文件页一次性堆了三段 `bodySmall` 连写：第一段讲四类交易怎么落、
第二段讲标签与不导入项、第三段讲外币与对账行；每段 60–90 字，
行距 8dp、无小标题、无视觉分段。扫一眼全是灰字，自然会跳过。
期初三态说明也是 60–100 字的长句，切 chip 时读不完就划走了。

### 改法

- **短行 + 小标题**：新增 `FireflyNoteBlock(title, lines)`，
  标题用 `labelLarge` + `Primary` 色，每行 `· ` 前缀 + `labelSmall` +
  3dp 顶距。每条 ≤ 26 字，一行一个事实，不写复合句。
- **分两块**：「导入要点」讲交易落法（4 条），「分类映射说明」讲命名规则（5 条）。
  使用者要改 FF3 命名，只需要看第二块；不用再从交易规则里捞。
- **就地提示**：预览页「分类映射（N）」标题下加一行
  「命名「一级-二级」才自动对上二级；单名不推断。可逐条改。」
  —— 使用者就是在这一屏发现推断没生效的，提示 MUST 放在这一屏，
  而不是只放在选文件页让人返回去查。
- **信息量不减**：压缩的是句式，不是内容。四类交易落法、不导入项、
  外币口径、三态期初的「整体平移 / 已对账余额」风险，一条都没删。

### 文档订正比精简更重要

第 123 批我写的文档里有一句「清单自带分类的二级名互不重复，所以绝大多数
情况都能自动对上」——**这句是错的**：它隐含了「FF3 分类写成 `一级-二级`」
这个前提，而使用者的真实数据全是扁平单级名。正是这句让人以为不用改命名。
本批换成表格，把 `正餐 → 不推断，按原名新建一级` 明写进去。

同时删掉第 22 批遗留的「`AppDatabase.version = 7` 且未注册 Migration，
覆盖安装会开库失败，不要覆盖安装」警告。它既过时又长，
且与第 123 批「零改表可直接覆盖」自相矛盾，换成两句现行口径。

### 考虑过的其他方案

| 方案 | 为什么没选 |
|---|---|
| 把规则写进 `⋯` 下拉菜单 | 那个下拉按第 74 批契约只有两个动作项，加文案会破坏静态断言 |
| 用 `AlertDialog` 弹「分类映射说明」 | 多一次点击，且使用者在预览页才发现问题时回不去 |
| 折叠「展开看规则」 | 默认收起 = 等于没有；使用者明确要「加在下面」常驻可见 |
| 顺手修 P3′ 让 `正餐` 也能推断 | **使用者明确否决**，本批 MUST NOT 碰推断逻辑 |
| 新增一张设置卡放说明 | 说明只对导入这一屏有用，放设置页是错位 |

### 明确未动（第 124 批）

`FireflyCategoryInference` / `FireflyCsvCodec` / `FireflyAccountName` /
`SettingsViewModel.readFireflyPlan` / `LedgerRepository.importFirefly` /
所有 Entity / DAO / `AppDatabase.version = 12` / `Migrations.ALL` /
备份 DTO / 幂等键 / 统计口径 / `CategorySelectDialog` / 4 Tab / 三条铁律。
`FireflyNoteBlock` 是纯 `@Composable` 展示函数，无状态、无 ViewModel 依赖。


## 12. 第 124 批交付结果

单次提交 `2d1830e9`（28 文件、零新增文件），push CI `47048367956` 全绿，
release `47049316442` 全绿，tag `v0.2.103`，附件 3,722,896 B，坚果云 success。
无编译失败、无回滚、无逻辑改动。第 123 批那次「连挂三次单测」的教训在这批没复现：
插入新 Composable 前先核了文件末尾结构与括号平衡，且 `FireflyNoteBlock`
只依赖 `Column` / `Text` / `MaterialTheme` / `LedgerColors`，全部是文件里已有的 import。

**一处实现期小坑**：批量把版本号 `0.2.102 → 0.2.103` 时，
`check_firefly_mapping.py` 里刚写的断言字符串
`"分类映射规则（v0.2.102 起）"` 也被替换成了 0.2.103，导致脚本自己判红。
已把断言改成不含版本号的 `"分类映射规则（"`。
以后写静态断言时，业务描述里**不要带版本号**。
