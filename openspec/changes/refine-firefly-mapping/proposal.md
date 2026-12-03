# refine-firefly-mapping · Firefly III 导入映射补全

## 为什么

第 73 批归档后核查 `importFirefly` 链路，发现两条真问题：

1. **分类映射只有「按原名自动新建 / 不设分类」**。`FireflyCategoryChoice`
   有 `targetRoot`、`LedgerRepository` 也真的支持「复用一级」，但
   `FireflyCategoryRow` 的 `DropdownMenu` 只给了两个动作项 ——
   模型与执行层都留了口子，唯独 UI 没给入口。预制分类（「餐饮 / 早餐」）、
   别的已有一级、已有二级都选不了；FF3 的 `一级-二级` 永远按原名
   在选定一级下新建或复用，无法映射成我们已有的两级分类。
   而且按名字匹配而不是按 id，同名分类会串。
2. **账户映射到已有账户时期初语义不清晰**。原布尔开关默认关闭 →
   完全不动期初；开启时还藏了一个没写进 UI 说明的
   `targetName == name` 前置条件，改名映射（FF3「Bank A」→ 已有
   「工商银行」）会静默不覆盖。把 FF3 期初覆盖到一个已在 App 里
   手工记过账的账户，会重写 `initialBalanceCents` 这个余额真相源，
   所有历史余额整体平移、已对账余额也会变，通常不是使用者想要的。

## 改什么

- **Q1A**：分类本体改用现成的只读全量选择器 `CategorySelectDialog`
  （搜索 + 左分组导航 + 右彩色网格），按 `RecordType` 过滤、
  一级/二级都能选、**按 id 精确映射**。使用者明确要求「分类用分类选择器，
  不要下拉框一个个分类选」。`⋯` 下拉只保留「按原名自动新建 / 不设分类」
  两个动作，不含任何分类项。
- **Q2A**：期初布尔开关升级为三态 `KEEP / OVERWRITE / ADJUST`。
  「差额调整」不改写历史起点，按「FF3 期初 − 当前期初」走既有
  `BalanceAdjustmentEntity` 机制，最终余额与覆盖一致但已对账余额不变。
- **Q3A**：修掉 `targetName == name` 暗条件，改名映射同样生效，
  并在预览页明示覆盖会平移历史余额。
- 账户映射行补「当前期初 ¥X · FF3 期初 ¥Y / 无（不动）」，
  让「空账户 / 已有流水账户」一眼可判。

## 不改什么

- `CategorySelectDialog` / `CategorySelectChoice` / `CategoryDisplay` /
  `colorHex` / 统计口径 / 加密备份 DTO 一字不动（复用，不造第二套选择器）
- `AccountEntity` / `CategoryEntity` / DAO / `AppDatabase.version = 7` /
  `Migrations.ALL` 全不动 —— **映射模型只在内存，零升表**
- CSV 自有导出 / 导入的 `(name, cardLast4)` 复合匹配键不动
- FF3 幂等键 `(importSource = FIREFLY_III, sourceId = journal_id)` 不动
- 外币不折算、新建账户写死 `CNY` 的既有口径不动
- 不新增 Dependency、不申请 `INTERNET`、不改 `build.yml`

## 验收标准（由我拟）

1. 分类映射行点「选择分类」弹出全量选择器；搜索、左分组导航、彩色网格可用
2. 选择器可选到预制一级与已有二级，回填后副行显示「映射到 · 餐饮 / 早餐」
3. `⋯` 下拉只有两个动作项，MUST NOT 出现任何分类
4. 选已有二级后导入，流水 `categoryId` 为该二级 id、
   `rootCategoryId` 为其父级，MUST NOT 新建同名子类
5. 类型不一致 / 目标 id 不存在时报错并整批回滚
6. 三态可选且各有说明；账户行显示当前期初与 FF3 期初
7. `KEEP` 默认跳过；`OVERWRITE` 改名映射也生效；
   `ADJUST` 不改写 `initialBalanceCents` 且终值与覆盖一致
8. 第二次导入同一份文件，`ADJUST` MUST NOT 重复累加差额
9. 无 OPENING 行时三种策略都不处理；新建账户仍用导出值
10. 8+1 静态检查全 PASS、双 CI 全绿、v0.2.52 直接覆盖安装不丢数据

## 被否决的方案

- 把分类塞进 `DropdownMenu` 逐项列出（使用者明确否决）
- 只让选已有一级、二级仍按原名挂（Q1B，丢已有二级映射能力）
- 只修 `targetName == name` + 补 UI 说明、不加差额调整（Q2B，
  无法解决「重写历史起点」这个根本风险）
- 为差额调整新增一张表或新 DAO 查询（复用既有 `balance_adjustments`）
- 改全局主题 / 动其它页面

## 分级判定

改变系统行为 + 复用并联动既有只读组件 + 与活跃 change
`record-category-picker-and-root-select`（正在改分类选择器）交叉
→ **新建 change `refine-firefly-mapping`**。
不动 4 个已归档 change（含刚归档的 `polish-stats-like-yiyu`）
与其余 6 个进行中 change。


---

## 第 123 批追加：二级分类自动推断 + 账户名尾号提取

> 使用者 2026-12-03 真机后反馈，两条都是「能力有、没接上」：
> ①「从 firefly iii 导入数据分类映射有点弱，二级分类同名不会自动推断，需要手动选择」
> ②「不能从 firefly iii 账户名中提取卡号，需要导入后再手动编辑写卡号后四位」。

### 为什么改

`SettingsViewModel.readFireflyPlan` 的自动建议只查
`level == 0 && type 一致 && name == ck.root` —— `ck.child` 完全不参与，
命中也只映射到一级。更隐蔽的是 `LedgerRepository.importFirefly`
的「按原名自动新建」路径本来会按 child 名复用同名二级，但只要自动预填了
`targetCategoryId`，就直接走「按 id 精确映射」分支短路，反而**不会**再找二级。
FF3「餐饮-外卖」→ 本机「餐饮 / 外卖」，自动只落在「餐饮」，二级得手点「选择分类」。

账户侧：预览用 `existingAccounts.filter { it.name == name }` 拿 FF3 原始名做
精确等值匹配，压根没走 `AccountCsvMatch`；`isNew` 时 `importFirefly` 直接
`name = name`，`cardLast4` 留 null。且 CSV 既有正则只认括号 `(1122)`，
FF3 真实样本是**裸尾数**：`交通银行信用卡2203` / `中国银行9565` /
`中国石化加油卡-5663` / `中国银行7375`，接过来也匹配不上。

### 改什么

- **分类推断四级优先级**（清单 v5 的 100 个二级名**全部唯一**，跨父级唯一命中安全）：
  P1 一级名 == root **且**其下二级名 == child → 直接映射到该**二级 id**；
  P2 只一级命中 → 映射一级（零回归）；
  P3 一级没命中但同 type 未归档二级里 child 名全局唯一 → 映射到该二级；
  P4 都不命中 → 保持「按原名自动新建」。
  **多命中一律不猜、留手动**，沿用 `CategoryInference` 与 `resolveAccount` 的既有口径。
- **卡号解析**：新建纯 JVM `FireflyAccountName.parse()`，复用第 63/98 批
  `parseAccountCell` 的括号口径，补 FF3 特有的全角括号、裸尾数、分隔尾数；
  新增 `FireflyAccountChoice.sourceCardLast4` 承载（**不复用** `targetCardLast4`，
  那是映射目标）。匹配已有账户改按 `(纯名, last4)` 复合键消歧；
  新建账户写纯名 + `cardLast4`；预览行显示「识别尾号 xxxx」且仍可改。
- `inferAccountType` 仍吃原始名（「交通银行信用卡」剥离后仍含「信用卡」→ LIABILITY）。

### 不改什么

- ❌ 表结构 / `AppDatabase.version` / `Migrations.ALL` / 备份 DTO /
  SnapshotCodec / CSV 自有导出导入的复合匹配键 / FF3 幂等键
  `(FIREFLY_III, journal_id)` / 三态期初 / `CategorySelectDialog` / 统计口径
- ❌ 4 Tab、三条铁律、设置一级 7 张卡；零新增 Gradle 依赖 / 权限 / `INTERNET`
- ❌ 不改写既落库账户名；`plan.accountNames` 仍以原始名作 map key，
  `openingBySource` 口径一字不动
- ❌ 不按名称而非 id 映射分类（第 74 批已否决）、不把分类塞回下拉框、
  不裸尾数无边界一律提取

### 对齐结论（阶段 0 已确认，Q1–Q6 全「按推荐来」）

1. **要解决什么**：FF3 二级名能自动对上本机二级，不再逐个手动选；
   FF3 账户名里的尾号自动进 `cardLast4`，同名两卡能精确映射。
2. **范围边界**：改 `readFireflyPlan` 推断、`FireflyModels` 加字段、
   `FireflyImportScreen` 预览、`importFirefly` 新建账户、2 个纯 JVM 出口 +
   2 份单测、`check_firefly_mapping.py` 断言、主 spec 2 条 ADDED、本 change 四件套；
   不改预填之外的任何落库逻辑。
3. **关键约束**：type 隔离 + 归档过滤不放松；多命中不猜；解析只用于匹配与新建；
   零改表可直接覆盖 v0.2.101；CI 全绿不替代真机；稳定版前口径不动。
4. **验收标准**：FF3 样本二级唯一命中自动回填且副行显示「映射到 · 一级 / 二级」；
   多同名二级时不自动、留手动；`中国银行9565` 导入后账户名「中国银行」+
   尾号 9565，同名两卡按尾号精确落位；第二次导入仍幂等；
   静态脚本 + 双 CI 全绿 + 真机。
5. **被否决方案**：按名称映射、下拉框列分类、自动预填一级后仍硬找二级
   （两套真相）、裸尾数无边界提取（误伤 `XX2024` 这类名字）、
   为卡号改表或写 Migration、新建第二个同主题 change。

### 分级判定

**并入本 change**，不新建目录：两件事同在 FF3 导入链路、共享
`readFireflyPlan` / `FireflyModels` / `FireflyImportScreen` / `importFirefly`，
主题同源，按「不新建第二个同主题 change」收口。
本 change 仍活跃（真机 3.1–3.12 全 `[ ]`），不归档。
版本号 `0.2.102`（未占用）。


---

## 第 124 批追加：只加说明、精简文案，不改任何逻辑

**使用者原话**（2026-12-03 真机后）：「不改代码逻辑了，加一下说明，
在导入firefly iii数据页下面加一下分类映射说明。另外当前导入说明里面是大段文本，
精简凝练一下，让说明清晰简洁。大段文字会减少阅读意愿。」

背景：v0.2.102 真机发现 FF3 扁平单级分类名（如 `正餐`）推断不到
「餐饮 / 正餐」，因为 `FireflyCsvCodec` 按 `-` 拆出的 `child` 为空，
`FireflyCategoryInference` 的 P1/P3 都要求 `child.isNotBlank()`。
上一轮建议改代码补一支 P3′，使用者**明确否决**，选择「自己去调整 FF3 命名」，
只要求把规则讲清楚。

### 改什么

- **导入页（`st == null`）**：三段连写的大段说明压成
  「导入要点」4 条短行 + 新增「分类映射说明」5 条短行；
  顶部一句改成 30 字内。每条短行 ≤ 26 字，用小标题 + `· ` 短行呈现。
- **预览页**：「分类映射（N）」标题下就地加一行规则提示，
  让「推断没生效」时当场能判断原因，不用返回上一页。
- **期初三态说明 / 确认弹窗**：长句压成短句，信息量不减。
- **`docs/FireflyIII导入说明.md`**：大段散文改成表格 + 短要点；
  **订正第 123 批「绝大多数情况都能自动对上」这句误导**
  —— 它只在 FF3 写成 `一级-二级` 时成立，正是使用者踩坑的原因；
  新增「`正餐` → 不推断，按原名新建一级」一行；删掉过时的
  「`AppDatabase.version = 7` 覆盖安装会开库失败」警告，换成现行零改表口径。
- 新增纯展示 Composable `FireflyNoteBlock(title, lines)`，只做排版。

### 不改什么

- ❌ **`FireflyCategoryInference.pick()` / `FireflyCsvCodec.buildPlan()` /
  `SettingsViewModel.readFireflyPlan` / `LedgerRepository.importFirefly`
  一字不动** —— 推断规则、账户尾号解析、按 id 落位全部保持 v0.2.102 行为
- ❌ 不改任何 spec 条目（本批是文案呈现，不是行为契约）；
  delta 仍 4 条 ADDED，`check_firefly_mapping.py` 的计数断言不撞
- ❌ 表结构 / `AppDatabase.version` / 备份 DTO / 幂等键 / 三态期初 /
  `CategorySelectDialog` / 统计口径 / 4 Tab / 三条铁律；零权限、零依赖
- ❌ 不新建 change：同链路同主题，并入本活跃 change

### 分类映射说明（页面与文档统一的口径）

| FF3 `category` | 结果 |
|---|---|
| `餐饮-正餐` | 自动 → 餐饮 / 正餐（二级） |
| `餐饮` | 自动 → 餐饮（一级） |
| `正餐` | **不推断，按原名新建一级「正餐」** |
| `生活-公共交通` | 自动 → 全局唯一同名二级 |
| 重名 / 未知 | 不猜，预览里手动指定 |

分隔符只认半角 `-`；一级名须与本机逐字一致；收支各自隔离。
**结论：想自动对上二级，FF3 分类名必须写成「一级-二级」。**

### 验收

1. 导入页不再出现三段连写大段；「分类映射说明」5 条短行可读
2. 预览页分类映射区有一行就地提示
3. 期初三态说明每条 ≤ 30 字，语义与 v0.2.102 完全一致
4. 文档有「`正餐` → 不推断」表格行，且不再有 version 7 过时警告
5. 全部静态检查 + 双 CI 全绿；v0.2.102 直接覆盖安装，数据不丢

### 分级判定

**不新建 change、不改 spec**：纯文案 + 文档订正，零行为变更，
并入 `refine-firefly-mapping`。版本号 `0.2.103`。
