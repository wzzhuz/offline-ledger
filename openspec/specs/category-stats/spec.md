# 多级分类与统计 Specification

> **第 148 批修订（旧文保留，不删除）**：479 条「净支出 = 毛支出 − SETTLEMENT」
> 原只约束分类占比 / 预算 / 环中心；统计页与明细页其余出口仍是毛值，
> 导致同一屏「总支出 500、净支出 30、结余 −500」而账户实际只少 30。
> 第 148 批把该净额口径扩到**所有展示出口**，并收敛到
> `engine/SettlementNet` 单一真相（配纯 JVM 单测）。
> `ChartData.netSlices` 对单个分类的 `coerceAtLeast(0)` 钳制、
> `checkTotals` 一致性校验、505 条「合计一致性按净支出」、
> 预算按净支出**一律保持不变**；展示层「结余」另按
> `收入 − 毛支出 + 退款` 计算，MUST NOT 用钳制后的净支出反推。
> 既有 6 条收支聚合 SQL 与 3+3 条 SETTLEMENT 聚合 SQL 零改动。
> 旧文一字未删，以本修订说明留痕。

## Purpose

定义两级分类模型、统计口径、下钻路径，以及「多级分类不得增加记账摩擦」的约束。

---

## Requirements

### Requirement: 分类最多两级

分类 SHALL 采用 `parentId` 自关联 + `level` 字段，v1 SHALL 限制最多两级（0 / 1）。系统 MUST NOT 允许创建三级分类。

#### Scenario: 尝试建三级

- **GIVEN** 用户在「餐饮 → 食材」下再建子类
- **WHEN** 提交
- **THEN** 系统拒绝并提示最多两级
- **AND** 分类树保持两层

**理由**：三级以上会让 UI 与统计复杂度陡增，对「知道哪类支出比较多」这个目标收益极小。

---

### Requirement: 子级类型继承父级

二级分类 MUST NOT 独立存储 `type`，SHALL 从父级继承。系统 SHALL 校验二级分类的收支类型与父级一致。

#### Scenario: 类型不一致

- **GIVEN** 用户把「食材」设为收入分类
- **WHEN** 提交
- **THEN** 系统拒绝
- **AND** 「食材」仍继承「餐饮」的 EXPENSE

**理由**：避免出现「餐饮是支出、食材却是收入」这类脏数据，减少一处需要人工维护的冗余。

---

### Requirement: 流水冗余一级分类 ID

写入流水时 SHALL 由 `categoryId` 解析并冗余 `rootCategoryId`：一级分类指向自身、二级分类指向父级。流水的 `categoryId` MAY 直接指向一级分类。

#### Scenario: 记二级分类

- **GIVEN** 用户选择「餐饮 → 食材」记一笔
- **WHEN** 保存
- **THEN** `categoryId = 食材 id`
- **AND** `rootCategoryId = 餐饮 id`

#### Scenario: 只选一级

- **GIVEN** 用户直接点「餐饮」记账
- **WHEN** 保存
- **THEN** `categoryId = 餐饮 id`
- **AND** `rootCategoryId = 餐饮 id`

**理由**：冗余一列换来「按一级统计 = GROUP BY rootCategoryId」，无需递归或闭包表，也让保留「只选一级直接记」的快捷路径成为可能。

---

### Requirement: 统计走 SQL 聚合且不递归

按一级统计 SHALL 使用 `GROUP BY rootCategoryId`，按二级统计 SHALL 使用 `GROUP BY categoryId`。系统 SHALL 校验并展示「一级合计 = 二级合计 = 总支出」。环形图 SHALL 支持「按大类 / 按小类」层级切换。

#### Scenario: 合计一致性

- **GIVEN** 账本含多级分类的若干支出
- **WHEN** 生成月报
- **THEN** 一级合计、二级合计、总支出三者相等
- **AND** 不一致时给出提示而非静默显示

**理由**：合计能对得上，是「账要算得准」在统计维度的延伸；也让使用者能信任报表。

---

### Requirement: 三级下钻路径

系统 SHALL 支持「分类占比卡 → 该分类流水」的连续路径，
MUST NOT 让使用者看完图还得重新去翻账。
「按大类」口径走 `rootCategoryId` 查该大类全部流水、
「按小类」口径走 `categoryId` 查该分类流水；
「要看小类」SHALL 通过左上角「按大类 ⇄ / 按小类 ⇄」标签切换，
MUST NOT 用一级行「⌄」内联展开二级构成。
明细 SHALL 走带 `LIMIT :limit` 与 `excludeFromStats = 0` 唯一口径的参数化 SQL，
MUST NOT 全量加载、MUST NOT 新建第二套分页列表。
系统 MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入筛选状态。

**第 69 批原口径**（历史留痕）：下钻落点 SHALL 为**统计页内底部 sheet**。
**第 125 批原口径**（历史留痕）：点击行 SHALL 关闭 sheet 并调用
`openEditor(recordId)`。
**第 166 批修订**：点击行进只读「交易详情」，编辑降级为锁图标显式动作。
**第 167 批修订**：以上三条关于「页内 sheet / 关 sheet / 直接编辑」的表述
整体作废。下钻落点 SHALL 为 NavHost 路由 `stats-category-drill` 的独立页，
点扇区 / 图例 SHALL `vm.openSliceRows(...)` 后 `navigate` 到该路由；
点行 SHALL 直接 `onOpenRecord(recordId)` 打开顶层 `RecordDetailHost`，
MUST NOT `closeDrill()`、MUST NOT 关闭列表、MUST NOT 直接打开编辑器。
`DrillRow.id` SHALL 直接作为 recordId 传入，MUST NOT 新增查询、
MUST NOT 改 `LIMIT :limit` 投影、MUST NOT 逐行查库。

**理由**：第 69 批「不跳明细 Tab」针对的是跨 Tab 跳转与注入筛选状态，
不是禁止统计子路由；第 167 批新增的是统计内部导航页，三条禁令依然成立。
连续两次 MODIFIED 按「先归档第 166 批再写第 167 批」顺序落地，
避免同两条 Requirement 叠加未合并的 delta。

#### Scenario: 点扇区进独立页

- **GIVEN** 月报中「餐饮」为最大支出扇区
- **WHEN** 点扇区或图例
- **THEN** `openSliceRows` 后 `navigate("stats-category-drill")`，
      显示独立页，MUST NOT 弹出底部 sheet，MUST NOT 切到明细 Tab

#### Scenario: 点行不清列表

- **GIVEN** 独立页展示 100 条内若干行
- **WHEN** 点其中一行进交易详情再返回
- **THEN** 列表仍在、行数与滚动位置不变，
      MUST NOT 出现「返回只剩统计页」

---

### Requirement: 多级分类不得增加记账摩擦

记一笔 SHALL 保留「只选一级直接保存」的快捷路径，并 SHALL 在二级选择中把最近使用 / 常用分类置顶。系统 MUST NOT 强制用户必须选到二级才能记账。

#### Scenario: 两步记完

- **GIVEN** 用户打开记一笔、点常用一级分类、输入金额
- **WHEN** 保存
- **THEN** 流水创建成功且余额联动
- **AND** 全程无需展开二级选择器

**理由**：「时间长了就没动力」是产品生死线。多级分类是统计需求，不该让日常记账多点两下。

---

### Requirement: 分类归档不改历史统计

归档或调整分类树 SHALL NOT 改变已存在流水的 `rootCategoryId` 归属，除非显式执行带迁移策略的批量更新。

#### Scenario: 归档子类

- **GIVEN** 用户归档「零食」分类
- **WHEN** 查看历史月报
- **THEN** 历史「零食」流水仍归入「餐饮」
- **AND** 历史合计不变化

**理由**：历史记录写完即定型；分类树变动让旧账跟着漂移，会让往期报表无法复现。

---

### Requirement: 两级分类落表并校验继承

`categories` SHALL 用 `parentId` + `level` 表达最多两级，
二级分类 SHALL 从父级继承 `type`，系统 MUST NOT 允许 `level >= 2` 的记录。
写入流水时 SHALL 解析并冗余 `rootCategoryId`。

#### Scenario: 二级分类记账

- **GIVEN** 分类「餐饮」(id=1, level=0) →「食材」(id=101, level=1, parentId=1)
- **WHEN** 用户选择「食材」记一笔支出
- **THEN** `records.categoryId = 101`
- **AND** `records.rootCategoryId = 1`

#### Scenario: 只选一级

- **GIVEN** 用户直接点「餐饮」记账
- **WHEN** 保存
- **THEN** `categoryId = 1` 且 `rootCategoryId = 1`
- **AND** 无需展开二级选择器

**理由**：冗余一列换来两条最简单的 `GROUP BY`，同时保留低摩擦记账路径。

---

### Requirement: 一级与二级合计一致

系统 SHALL 提供按 `rootCategoryId`（一级）与按 `categoryId`（二级）的聚合查询，
并 SHALL 在单测中断言一级合计 = 二级合计 = 总支出。

#### Scenario: 合计校验

- **GIVEN** 若干笔分布在「餐饮 → 食材 / 正餐」与「交通 → 打车」的支出
- **WHEN** 分别按一级与二级聚合
- **THEN** 两种口径的合计相等且等于总支出
- **AND** 不一致时测试失败

**理由**：合计对得上是「账要算得准」在统计维度的延伸，也让使用者能信任报表。

---

### Requirement: 预置两级中文分类

系统 SHALL 在全新库创建时预置至少 7 个一级支出分类、3 个一级收入分类
及若干二级分类；第 30 批起**首启为零账户**，账户由资产页快捷模板创建，
MUST NOT 再预置资产账户或信用负债账户。

#### Scenario: 首次启动

- **GIVEN** 全新安装后首次创建数据库
- **WHEN** `SeedCallback.onCreate` 执行
- **THEN** `categories` 表中存在预置数据，`accounts` 表为空
- **AND** 所有二级分类的 `type` 与父级一致

**理由**：首次打开就能记账，是「记账不能变慢」的一部分；避免用户先做一轮配置才上手。

### Requirement: 记账入口解析并冗余 rootCategoryId

记一笔在保存前 SHALL 由 `CategoryTree.resolveRootId` 解析 `rootCategoryId`，
一级分类 SHALL 指向自身，二级 SHALL 指向父级。
系统 SHALL 允许 `categoryId` 直接指向一级分类。

#### Scenario: 一级直记

- **GIVEN** 用户只选一级「交通」
- **WHEN** 保存
- **THEN** `categoryId = 2` 且 `rootCategoryId = 2`

#### Scenario: 二级记账

- **GIVEN** 用户选「交通 → 打车」
- **WHEN** 保存
- **THEN** `categoryId = 202` 且 `rootCategoryId = 2`

**理由**：冗余一列换来两条最简单的 `GROUP BY`，统计阶段不必递归或闭包表。

---

### Requirement: 分类图标不做字符串映射

分类图标 SHALL 由 `CategoryIconCatalog` 的**编译期 `when(iconKey)` 常量表**
映射到随包本地 VectorDrawable，MUST NOT 在运行时用字符串反射 / 查表 / 模糊
匹配生成 `ImageVector`（活文档 T14：整份字符串→图标映射表编译失败）。
分类管理列表页、分类排序页（灰阶）、记一笔「分类 ›」与明细筛选「分类」
两个全量选择器，以及**统计页分类占比卡图例列表** SHALL 使用本地
`CategoryIconCatalog` 呈现彩色具象图标；记一笔快捷栏、明细列表行、
账户详情 SHALL 继续使用 `CategoryIcon` 的中性圆 + 分类名中文首字，
MUST NOT 受本批影响。
统计页占比图例 SHALL 复用 `CategoryGlyph`（`iconName` 为空时按预置 id 回查
`CategoryIconKeys`，覆盖安装零写库），目录或缺项表查不到的分类
SHALL 回退 `CategoryIcon` 中性圆 + 首字，页面 MUST NOT 有空白格、MUST NOT 崩溃。
图标配色 MUST 走 `CategoryIconTints`，MUST NOT 改写 `colorHex`；
统计扇区色板 MUST NOT 换成图标配色，两套管径 MUST 分离。

#### Scenario: 彩色图标进统计占比图例

- **GIVEN** 统计页占比卡处于「按小类」口径
- **WHEN** 查看图例列表
- **THEN** 预置分类显示彩色 Tabler 图标且按 id 稳定
- **AND** 环形扇区颜色与图标 tint 互不干扰

#### Scenario: 覆盖安装仍能显示

- **GIVEN** 从 v0.2.35 之前覆盖安装的用户库 `iconName` 为空串
- **WHEN** 打开统计页占比卡
- **THEN** 按预置 id 回查正常显示彩色图标
- **AND** 零写库、零改表

#### Scenario: 缺项回退

- **WHEN** 用户手工新建的分类或目录缺项出现在占比图例
- **THEN** 回退中性圆 + 中文首字，无空白格、无崩溃

#### Scenario: 其余页面零回归

- **WHEN** 打开记一笔快捷栏、明细列表行、账户详情
- **THEN** 仍是中性圆 + 中文首字，MUST NOT 出现彩色图标

### Requirement: 环形图支持一级与二级切换并落地三级下钻

统计页分类占比卡 SHALL 提供「大类 / 小类」切换，一级口径 SHALL 走
`GROUP BY rootCategoryId`，二级口径 SHALL 走 `GROUP BY categoryId`，
两者 SHALL 按金额降序展示占比与具体金额。
左上角 SHALL 为「蓝色竖条 + **纯文本**『大类』/『小类』+
**独立的可点切换图标**」三部分；文本 MUST 只写口径名，
MUST NOT 把 ⇄ 拼进文本或 `FilterChip` 里。
该独立图标 SHALL 是**半箭头**造型（上箭头只有上半个尖、下箭头只有下半个尖），
用 Canvas `drawLine` 自绘，零新增依赖 / 零资源 / 零实验性 API；
尺寸 SHALL 为 14dp 图标 / 1.2f 线宽 / `CategoryHeaderBlue` 55% 透明浅蓝灰 /
24dp 按钮盒，紧贴口径文字，MUST NOT 放大回 20dp 或用饱和蓝。

**第 161 批修订**：卡片右上角 SHALL 提供单枚「支出 ⇌」/「收入 ⇌」切换 chip，
默认支出；切换维度 SHALL 换用对应维度的切片与中心合计，
MUST NOT 重置大类 / 小类口径、周期或币种。
MUST NOT 用两枚并列 Tab、蓝底 `StatsHeader` 或「分析 / 概览」双 Tab；
MUST NOT 在「大类」口径下提供一级行「⌄」内联展开二级。
分类占比卡 SHALL 只承载分类维度，收款方 / 账户 MUST 拆回独立默认折叠卡，
MUST NOT 混进本卡、MUST NOT 用维度 chip 在本卡内切换。
环形图与图例列表 SHALL 在这张卡内同时可见、共享**当前维度**的同一份切片数据，
MUST NOT 出现两个不一致的合计；MUST NOT 用互斥切换 chip 让两者二选一。
排行 SHALL 由图例列表承担，每一条 SHALL 由带唯一统计口径的只读 SQL 聚合得出。
点击一级扇区 / 图例行 SHALL 按 `rootCategoryId` 查该大类下全部流水，
点击二级扇区 / 图例行 SHALL 按 `categoryId` 查该分类流水，
两者 SHALL 以**统计页内底部 sheet** 按明细页行样式展示，
MUST NOT 跳明细 Tab、MUST NOT 向 `DetailViewModel` 注入状态；
下钻 SHALL 按当前维度只查对应 `type`（见本批 ADDED）。
扇区点击与图例整行点击（触摸区 ≥40dp）SHALL 共用同一个回调；
「分类管理 ›」入口 SHALL 删除（功能收归设置页一级卡）。
环中心 SHALL 按维度写「净支出 ¥X」或「净收入 ¥Y」，
MUST NOT 再硬编码「净支出」。
环外指示线 SHALL 由**径向短线 + 严格水平折线 + 端点小圆点**组成，
折点沿各扇区自身中点角径向延伸，同侧标签按 y 排序并下推错开，
末端标注「分类名 百分比」，颜色与该扇区一致。
既有 6 条收支聚合 SQL、`ChartData.netSlices`、`colorHex`、
「分类支出占比按净支出计算」与「分类维度按 deduction 抵扣」
MUST NOT 改动。

**理由**：第 70 批「不加回右上支出 ⇌」是当时的范围收窄；使用者
2026-12-07 显式提出收支切换后，右上控件与环中心文案 MUST 一起翻转，
半箭头口径图标 / 指示线 / 页内下钻等已验证能力 MUST 原样保留。

#### Scenario: 维度切换不破坏口径切换

- **GIVEN** 停在「大类」+ 收入维度
- **WHEN** 点左上角半箭头切到「小类」
- **THEN** 仍停在收入维度，环与图例按 `categoryId` 重算
- **AND** 右上角仍显示「收入 ⇌」

#### Scenario: 右上角只有一个切换控件

- **GIVEN** 分类占比卡
- **WHEN** 查看标题行
- **THEN** 左上角是半箭头口径图标、右上角是单枚「支出 ⇌」/「收入 ⇌」chip
- **AND** 没有「分类管理 ›」、没有两枚 Tab、没有蓝底身份区

### Requirement: 合计一致性在 UI 与单测双保险

系统 SHALL 校验「一级合计 = 二级合计 = 总支出」，
不一致时 SHALL 在统计页显示警告条与差额（单位分），MUST NOT 静默显示图表。
校验逻辑 SHALL 为纯 JVM 函数并 SHALL 有对应单元测试。

#### Scenario: 合计一致

- **GIVEN** 若干笔分布在「餐饮 → 食材 / 正餐」与「交通 → 打车」的支出
- **WHEN** 生成月报
- **THEN** 三个口径合计相等
- **AND** 不显示警告条

#### Scenario: 合计不一致

- **GIVEN** 一级合计与总支出相差 100 分
- **WHEN** 生成月报
- **THEN** 显示红色警告条与「差额 100 分」
- **AND** 单测中该构造使断言失败

**理由**：合计能对得上是「账要算得准」在统计维度的延伸；
统计口径写错不会崩溃、只会算错数，必须靠 UI 提示 + 单测两条线拦住。

---

### Requirement: 下钻明细复用组合筛选且不全量加载

`DrillRow` 新增字段 SHALL 全部带默认值，旧调用点零改动可编译；
新增字段 MUST NOT 改写统计口径或 `SUM(amountCents)` 结果。
`DetailViewModel` 的三个 `filterBy*` 方法 SHALL 保留不删，
但统计侧 MUST NOT 再触发它们。
分类占比卡的扇区与**图例** SHALL 都能触发同一份下钻。

**第 125 批原口径**（历史留痕）：行点击 SHALL 只走
`openEditor(recordId)`，复用明细页、账户详情页、虚拟账本页共用的
同一条编辑路径。
**第 166 批修订**：行点击 SHALL 走 `onOpenRecord(recordId)`，
复用四处入口共用的同一个顶层 `RecordDetailHost`。
**第 167 批修订**：以上「共用编辑器 / 共用详情页」表述继续有效，
但**取数宿主**由 `StatsScreen` 内部 `viewModel()` 提升为
`LedgerApp` 的 Activity 作用域 `statsVm`，统计页与独立页共享同一实例；
MUST NOT 在两个路由各建一个 `StatsViewModel`、MUST NOT 把状态塞进路由参数、
MUST NOT 在新页重跑 `openSliceRows` / 两条 `LIMIT 100` SQL。
`StatsScreen` SHALL 通过参数接收 `vm: StatsViewModel` 与
`onOpenDrill: () -> Unit`，MUST NOT 再内部创建 VM、
MUST NOT 再以 `state.drillCategoryId != null` 挂载任何页内 sheet。
编辑仍由详情页锁图标触发，四处 MUST NOT 各自再留一套详情页或直接打开编辑器。

**理由**：VM 提升是「列表状态在返回后仍在」的唯一干净实现；
若路由带全参数、新页自建 VM，7 个状态会分裂成两份真相源，
与项目「单一真相」口径冲突。两条 SQL 与投影零改动，统计结果不受影响。

#### Scenario: 两个路由共享同一 VM

- **GIVEN** `composable("stats")` 与 `composable("stats-category-drill")`
- **WHEN** 检查两处调用
- **THEN** 都接收同一个 `statsVm`，独立页 SHALL NOT 再调 `viewModel(`
- **AND** `drillDownRowsForCurrency` / `drillDownRowsForRootCurrency`
      两条 SQL 与 `LIMIT 100` 口径零改动

---

### Requirement: 分类管理复用预留字段且禁止物理删除

设置页 SHALL 提供两级分类管理，支持新增一级 / 二级、改名、排序与归档。
系统 MUST NOT 物理删除任何分类（尤其已有流水的分类），
归档 SHALL 只置 `isArchived` 且不改任何历史流水的 `rootCategoryId`。
新增分类 SHALL 校验 `level ∈ {0,1}`、二级的 `parentId` 非空且父级为一级，
子级 SHALL 从父级继承 `type`。

#### Scenario: 归档一个已有流水的子类

- **GIVEN** 「零食」下有 200 笔历史流水
- **WHEN** 在分类管理里归档「零食」
- **THEN** `isArchived = 1`，分类仍存在于库中
- **AND** 历史月报「零食」仍归入「餐饮」，合计不变

#### Scenario: 拒绝三级分类

- **GIVEN** 用户在「食材」下再建子类
- **WHEN** 提交
- **THEN** 拒绝并提示最多两级
- **AND** 分类树保持两层

#### Scenario: 类型继承校验

- **GIVEN** 用户在支出大类「餐饮」下建一个收入子类
- **WHEN** 提交
- **THEN** 拒绝并提示类型须与父级一致

**理由**：`CategoryEntity` 在阶段 1 就预留了 `isArchived` / `sortOrder`，
本阶段直接启用，零 Migration；物理删除有流水的分类会产生孤儿流水，
是 `project.md` 永久不做项。

---

### Requirement: 新增分类写方法全部走事务并登记清单

阶段 5 新增的 `createCategory` / `renameCategory` / `archiveCategory` /
`reorderCategories` SHALL 全部包在 `db.withTransaction` 内，
SHALL 登记进 `check_transaction_annotations.py` 的 `WRITE_METHODS`（13 → 17）。
排序变更 SHALL 在事务末尾调用 `rebuildAllBalancesInternal()` 兜底。

#### Scenario: 忘记登记

- **GIVEN** 有人新增一个分类写方法却没扩 `WRITE_METHODS`
- **WHEN** CI 执行静态检查
- **THEN** 评审或检查发现清单与方法数不一致
- **AND** 不产出一个「新方法绕开事务」的版本

**理由**：硬编码清单最典型的失效方式是「加了新方法忘了登记」；
阶段 3 已为此扩过一次清单，本阶段沿用同一规则。

### Requirement: 分类支出占比按净支出计算

系统 SHALL 在环形图、一级 / 二级下钻与合计一致性校验中使用
**净支出 = 毛支出 − SETTLEMENT 合计**，按分类 id 对齐相减。
既有 6 条收支聚合 SQL 与 `StatRules.SQL_STAT_RELEVANT` MUST NOT 改动。
净切片中金额 `<= 0` 的分类 SHALL 不绘制扇区。

#### Scenario: 餐饮垫付后报销

- **GIVEN** 餐饮支出 38.50 元，随后报销收回 38.50 元
- **WHEN** 查看月度支出分类占比
- **THEN** 餐饮净支出为 0 且不出现在环形图
- **AND** 概览仍显示毛支出 38.50 元与「已报销 38.50 元」

#### Scenario: 报销多于支出被钳制

- **GIVEN** 某分类净支出计算结果为负
- **WHEN** 生成切片
- **THEN** 该分类不绘制，其余分类占比不受影响
- **AND** 不出现负金额扇区

**理由**：随手记当年主打「退款功能，从此支出收入不再虚高」；
只有净支出才能回答「哪类支出比较多」这个原始诉求。

---

### Requirement: 合计一致性校验扩为净支出口径

`ChartData.checkTotals` SHALL 接收净支出合计，
并校验「一级净支出合计 = 二级净支出合计 = 总净支出」。
不一致时 UI SHALL 显示警告条，单测 MUST 覆盖。

#### Scenario: 一二级与总额一致

- **GIVEN** 一级 / 二级各记若干笔且含报销
- **WHEN** 打开统计页
- **THEN** 三个口径全部相等、不显示警告

#### Scenario: 不一致

- **GIVEN** 人为构造不一致的聚合结果
- **WHEN** 计算 TotalsCheck
- **THEN** `consistent = false` 且 UI 显示警告条
- **AND** 不静默显示错误占比

**理由**：阶段 4 的合计校验精神是「账要能对得上」；
引入报销后校验口径必须同步升级，否则会变成假的绿灯。

---

### Requirement: 预算进度条使用 SQL 聚合消耗且只在应用内标记超支

系统 SHALL 提供 `TOTAL` / `ROOT` / `CATEGORY` 三种预算范围，
消耗 MUST 来自 SQL 聚合（毛支出减报销），
MUST NOT 用已加载的分页数据求和。
超支 SHALL 以统计页进度条与文字标记呈现，
MUST NOT 发送通知栏提醒或申请 `POST_NOTIFICATIONS`。

#### Scenario: 餐饮预算超支

- **GIVEN** 餐饮月预算 1000 元，当月净支出 1200 元
- **WHEN** 打开统计页
- **THEN** 显示「已用 1200 / 限额 1000，超支 200 元」并标红
- **AND** 消耗值来自范围聚合查询，不随列表滚动变化

#### Scenario: 未超支

- **GIVEN** 预算 1000 元、净支出 800 元
- **WHEN** 打开统计页
- **THEN** 显示剩余 200 元与进度条，不标红

**理由**：分页只加载一屏，用它求和会随滚动跳变；
通知权限与零新增权限基线冲突，超支标记放在 App 内已足够。

### Requirement: 按币种统计走独立查询且既有聚合 SQL 不改

系统 SHALL 提供带 `currencyCode = :currencyCode` 的
`...ForCurrency` 聚合查询覆盖收支概览、一级 / 二级占比、
月度趋势、年度趋势、下钻与 SETTLEMENT 合计。
这些查询 SHALL 全部带 `excludeFromStats = 0`，
MUST 纳入 `check_stat_rules.py` marker 清单。
既有 12 条聚合 SQL 与 `StatRules.SQL_STAT_RELEVANT` MUST NOT 改动。

#### Scenario: HKD 占比不含 CNY

- **GIVEN** 餐饮分类下同时有 HKD 与 CNY 支出
- **WHEN** 统计页选 HKD 查看一级占比
- **THEN** 餐饮金额只含 HKD 流水

#### Scenario: 新查询漏口径

- **GIVEN** 某条 `...ForCurrency` 查询未带 `excludeFromStats = 0`
- **WHEN** 执行 `check_stat_rules.py`
- **THEN** 检查失败并指出该查询

**理由**：沿用 6b 验证过的「既有聚合 SQL 零改动 + 新增独立查询」思路；
`aggregateAccountDeltas` 若被误加币种条件会直接算错账户余额，
隔离是最稳的做法。

### Requirement: 明细筛选复用唯一统计口径且不改既有聚合 SQL

明细页的 `pagedFiltered` 与 `dailyTotals` SHALL 继续带
`excludeFromStats = 0` 且 `type IN ('EXPENSE','INCOME')`，
加币种条件后 MUST 保持这两条口径不变。
6c-1 的 13 条 `...ForCurrency` 统计查询与 `StatRules.SQL_STAT_RELEVANT`
MUST NOT 改动。
明细页与统计页在相同月份、相同币种下的支出合计 SHALL 一致。

#### Scenario: 两页合计一致

- **GIVEN** 2026 年 11 月 HKD 支出合计 123456 分
- **WHEN** 明细页与统计页都切到该月 HKD
- **THEN** 两处支出合计均为 123456 分

#### Scenario: 不计入统计的流水

- **GIVEN** 一条 `excludeFromStats = true` 的流水
- **WHEN** 明细页按币种筛选
- **THEN** 该流水不出现在日合计中
- **AND** 统计页也不计入

**理由**：口径一致性靠「复用同一条常量 + 不改既有 SQL」保证，
比在 Kotlin 层做减法或另写一份聚合可靠；
这也是 6b / 6c-1 连续验证过的隔离思路。

### Requirement: 模板分类与流水类型一致

模板与周期规则保存前 SHALL 校验所选分类的 `type` 与流水 `type` 一致，
不一致 SHALL 拒绝保存并给出可见错误。切换收支类型 SHALL 清空已选分类，
MUST NOT 保留一个类型不匹配的选择。

#### Scenario: 拒绝错配

- **GIVEN** 表单当前为「支出」且选了「工资」（收入一级）
- **WHEN** 点保存
- **THEN** 保存被拒绝并提示分类类型不匹配
- **AND** 账本零变化

**理由**：模板分类下拉此前没按类型过滤，会写出类型错配的流水，
污染分类统计与「一级合计 = 二级合计」校验。

---

### Requirement: 分类管理全量父级与排序

分类管理 SHALL 提供一级与二级排序，**排序作用域 SHALL 为
`(type, level, parentId)` 三元组**：一级只在同收支类型的一级之间排序，
二级只在所属一级内部排序，MUST NOT 把全部未归档分类当成一个全局数组交换相邻项。
**第 55 批整块修订（替换第 20 批表述）**：资产页账户、模板管理与分类管理
SHALL 继续共用 `sh.calvin.reorderable:reorderable:3.1.0`（Apache-2.0、
Maven Central、纯 UI 库、无运行时网络行为）；资产页账户与模板管理 SHALL 沿用
`ui/components/ReorderListSupport.kt` 的 `rememberKeyedReorder` 适配层与
`rememberReorderableLazyListState`。**分类列表页 SHALL NOT 再提供就地拖拽**，
一级顺序调整统一交给独立「分类排序」页；排序页一级与二级 SHALL 各用一套
`rememberReorderableLazyGridState`（v3.1.0 README 一等 API，原生支持
`LazyVerticalGrid` / `GridCells.Fixed(5)`），MUST NOT 再退回一维 `LazyColumn`、
MUST NOT 自写 `Modifier.pointerInput` 手势。
排序页 SHALL 为**两态互斥**：拖一级时二级区折叠 / 不渲染，
点开一级后一级区冻结、白卡内二级 5 列网格独立拖；
同一时刻 MUST 只有一个可拖容器，两套 state 的 `onMove` MUST 各管各段 `draftOrder`。
两处 MUST 用 `ReorderableItem` + 稳定 `key`（与父容器 `item(key = ...)` 一致），
一级 MUST 用 `longPressDraggableHandle`、二级 MUST 用 `draggableHandle`，
且两者 SHALL 挂在**整个格子**根 Modifier 上，MUST NOT 再画三道横线小手柄。
库 SHALL 负责拖动中让位补间、pointer pass 顺序、长按窗口与边缘滚动，
MUST NOT 再自写 `pointerInput` / `scrollable` / 实测行高阈值，
MUST NOT 使用跨应用 `dragAndDropSource/Target` 协议。
拖动中 `onMove` SHALL 只改 `draftOrder` 内存顺序，**松手 MUST NOT 写库**；
点「保存」才一次性写入显式 `sortOrder`，重开页面顺序 SHALL 保持。
资产页容器 SHALL 为 `LazyColumn`（库的边缘滚动仅支持 Lazy 容器），
MUST NOT 用 `Column + verticalScroll`；资产页账户的展示仍按 `AccountType` 分组，
落库顺序 SHALL 由 `commitAccountOrderAll` 全量写回，MUST NOT 丢项。

**本批整块修订（替换第 14–16 批 `WrapRow` 自适应 chips 表述）**：
分类列表页的二级 SHALL 以**固定列数等宽图标网格**展示，
默认 5 列、窄屏可降为 4 列，每格 `weight(1f)` 等宽、固定格高、
gutter 均匀、图标 + 单行文字（超长名 ellipsis），
末格 SHALL 固定为「添加子类」；MUST NOT 再用按文本宽度收缩的自适应 chips，
MUST NOT 把「（停用）」拼进分类名称撑破格子（停用 SHALL 用小角标表达），
MUST NOT 用 `chunked(3)` / `weight` 混搭造成行尾碎留白，
MUST NOT 用 `LazyVerticalGrid` 嵌进 `LazyColumn.item {}` 造成同方向嵌套滚动，
MUST NOT 用 `@OptIn(ExperimentalLayoutApi)` 的 `FlowRow`（T12），
MUST NOT 用卡片堆叠 / 阴影表达格子边界（第 13 批已证留白大）。
分类排序页内选中一级的二级 SHALL 为 **5 列等宽图标网格**，
由第二套 `rememberReorderableLazyGridState` 提供点按拖（库原生支持 Grid），
且 SHALL 与一级态互斥；列表页仍 SHALL 为等宽图标网格；
上移 / 下移 SHALL 在列表页二级操作弹层保留为无障碍兜底
（TalkBack 无法执行拖动手势），MUST NOT 作为主入口。

新增二级分类的父级选择 SHALL 以「分组导航 + 等宽网格 + 搜索」展示所有
未归档一级分类，MUST NOT 因下拉高度或屏幕宽度截断；
SHALL 显示当前选中的父级及其收支类型，并 SHALL 支持「继续添加」连续建二级。
分类管理 SHALL 提供「支出 / 收入」分段切换，默认支出，
切换后 MUST NOT 混排另一类型的分类，列表行 MUST NOT 重复显示「（支出）」类型后缀。
一级分类 SHALL 默认全部折叠，点击一级行 SHALL 展开 / 收起其二级分类。
SHALL 显示每个一级的二级分类数与流水笔数；一级行的笔数 SHALL 含其所有二级分类
（标注「含二级」），笔数 MUST 由一条 `GROUP BY` 只读查询得出，MUST NOT 逐行查库。
点击二级网格项 SHALL 可编辑该分类，改名 / 删除 / 上移 / 下移 / 看流水五项 MUST 全部保留；
点击一级行 ⋮ 菜单里的「看流水」SHALL 打开该分类的近期流水详情弹窗，
MUST 带 `LIMIT`、MUST NOT 全量加载，且 MUST 保留时间、金额、分类与备注。
一级行的折叠展开态 SHALL 用 `rememberSaveable` 保存，配置变更后 MUST NOT 丢失。
编辑视图 SHALL 按「名称 / 类型或父级」分组，输入框 SHALL 用 `placeholder`
与 `heightIn(min = 40.dp)`，MUST NOT 用固定 `height` 裁切占位文字。
分类管理 MUST 继续采用「顶部固定新增入口 + 惰性列表 + 编辑独立视图」结构
（第 12 批已落地）：一级列表 SHALL 保持竖排 `LazyColumn`，
MUST NOT 把 16 个一级横排塞进一屏，MUST NOT 把列表改回全量 `Column`，
MUST NOT 为增加信息而一次把全部二级平铺成独立行。
一级列表相邻项之间 SHALL 有 `ListDivider()` 细线；一级名称 SHALL 显著重于二级格
（`titleSmall + SemiBold`）；一级行右侧 SHALL 只保留一个 ⋮ 菜单，
MUST NOT 再横排 `≡` / `›` / `⋮` 三个控件。

#### Scenario: 16 个一级全可见
- **GIVEN** 系统有 16 个一级分类（支出 11 / 收入 5，第 90 批新增「日常」）
- **WHEN** 打开新增二级分类的父级网格
- **THEN** 16 个一级分类均可滚动查看与搜索，选中项高亮并显示收支类型

#### Scenario: 一级下移只换一级
- **GIVEN** 支出一级「餐饮 / 零食 / 水果」与若干二级分类
- **WHEN** 点「餐饮」下移
- **THEN** 一级顺序变为「零食 / 餐饮 / 水果」，二级与收入分类顺序完全不变

#### Scenario: 二级只在父级内排
- **GIVEN** 「餐饮」下有 8 个二级、「零食」下有 5 个二级
- **WHEN** 点「餐饮·早餐」下移
- **THEN** 只与「餐饮」下的二级换位，「零食」下的二级顺序不变

#### Scenario: 拖动中实时让位且不落库
- **GIVEN** 排序页一级「餐饮 / 零食 / 水果 / 交通」
- **WHEN** 长按「餐饮」手柄向下拖过「零食」
- **THEN** 拖动过程中「零食」立即让位、显示为「零食 / 餐饮 / 水果 / 交通」
- **AND** 松手后仅 `draftOrder` 变化，库内 `sortOrder` 不变
- **AND** 点「保存」后重进页面顺序保持

#### Scenario: 11 个二级排成等宽网格
- **GIVEN** 「居住」下有 11 个二级，含 7 字长名与若干停用项
- **WHEN** 展开「居住」
- **THEN** 二级呈 5 列等宽图标格、共 3 行，gutter 均匀、行尾无碎留白
- **AND** 长名单行省略且点开弹层可见全名，停用为小角标不撑破格子
- **AND** 末格为「添加子类」

#### Scenario: 资产页拖拽不误触滚动（第 17 批）
- **GIVEN** 资产账户超过一屏，需要滑动查看更多
- **WHEN** 长按某账户手柄上下拖动
- **THEN** 页面不随手指滚动，账户按实测行高跨行换位，松手顺序持久
- **AND** 拖到屏幕上下边缘时列表自动滚动，可继续与屏幕外账户换位

#### Scenario: 分类详情
- **GIVEN** 某分类有 300 条流水
- **WHEN** 点击该分类行
- **THEN** 弹窗显示最近若干条（带 LIMIT）流水的时间、金额与备注
- **AND** 不把 300 条全部加载进内存

**理由**：第 14 批补默认折叠与 chips，第 15 批修排序作用域真 bug，
第 16 批把四处排序收敛到同一实现并补实时让位，第 20 批换成熟库。
使用者 2026-11-23 用真机对照图指出本页观感明显弱于一羽记账，
并纠正「等宽图标网格必然留白大」的外推：留白大的根因是
`WrapRow` 按文本收缩 + 行尾留白 + 停用后缀拼进名称，不是固定列数网格。
本批按标题整块替换，MUST NOT 再追加一条 ADDED 覆盖旧文本（活文档 §5）。

---

### Requirement: 预置分类清单可替换且支持启用开关
随包 `assets/default_categories.json` SHALL 是分类清单的唯一可替换来源；更换清单 MUST NOT 需要改 Kotlin 代码。
第 52 批起 `categories.enabled` SHALL 只控制**记一笔默认快捷栏**的可见性：停用 MUST NOT 删除行、
MUST NOT 改写已有流水、**MUST NOT 从「分类 ›」全量选择器或筛选面板隐藏**（仅加「停用」角标）。
统计、排行、历史、CSV 导出与加密备份 MUST 仍读全量。

#### Scenario: 停用后不进默认快捷栏但统计仍计入
- **WHEN** 使用者停用一级「学习娱乐」（第 90 批后默认停用一级只剩它与人情社交）
- **THEN** 记一笔默认快捷栏不再出现「学习娱乐」及其二级
- **AND** 点「分类 ›」全量选择器或筛选面板仍可搜到并选中（带「停用」角标）
- **AND** 统计占比卡、排行、历史流水与该分类的既有金额保持不变

#### Scenario: 重新启用
- **WHEN** 使用分类管理再次启用该一级
- **THEN** 该一级与其二级重新出现在录入侧，历史流水归属不变

#### Scenario: 宠物与日常默认启用（第 90 批）
- **GIVEN** 全新安装且未导入旧备份
- **WHEN** 首次打开记一笔的默认快捷栏
- **THEN** 「宠物」一级与其 7 个二级、「日常」一级与其 4 个启用二级均可见
- **AND** 默认停用一级只剩「学习娱乐」与「人情社交」

### Requirement: 按 A 方案区分租房与代缴父母水电
「居住」一级 SHALL 只包含**绑在「房子」上**的成本：房租、水费、电费、燃气、物业、宽带、取暖费、房屋维修。
代父母缴纳的水电 SHALL 归到「人情社交 / 赡养·代缴水电」，MUST NOT 与租房费用混在同一一级下。
第 90 批新增「日常」一级，SHALL 收纳**绑在「人 / 生活运转」上**的周期性服务：话费、理发美容、快递邮寄、家政保洁、洗衣护理、上门维修、生活杂费、绿植鲜花；
「家具家电」SHALL 归到「购物」（买实物），MUST NOT 再挂在「居住」下。
「居住」MUST NOT 含话费、家具家电、保洁搬家；「购物 / 家居家纺」(5004) 与「购物 / 家具家电」(5009) 是两条不同二级，MUST NOT 合并。

#### Scenario: 水电两种动机分开
- **WHEN** 使用者记一笔老家父母的水电费
- **THEN** 可选「人情社交 / 赡养·代缴水电」
- **AND** 「居住 / 水费」「居住 / 电费」仍只用于自己住处

#### Scenario: 同名二级不再混淆
- **WHEN** 图表或筛选 chip 显示二级分类名
- **THEN** MUST 经 `CategoryDisplay.resolve` 带父级名，且每个一级下 MUST NOT 再设名为「其他」的二级

## 第 51 批：预制分类 v2 / ID 规则 / 删除策略

### Requirement: 预置分类 ID 分配规则且 ID 无语义

随包 `assets/default_categories.json` 的 `id` SHALL 按下列规则分配：

- 支出一级 `1..11`（第 90 批用 `11` 作「日常」，按 sortOrder 排在居住之后），收入一级 `30..34`；`12..29` / `35..99` 为一级预留段；
- 二级 `id = parentId × 1000 + 序号(1..999)`，即 `1001..99999`；
- 系统 MUST NOT 从 ID 数值解析父子关系或收支类型，树关系 SHALL 唯一由 `parentId` 表达，
  统计 SHALL 走 `records.rootCategoryId` 冗余列；
- 一级与二级 ID 段 MUST NOT 重叠（二级最小 id MUST 大于一级最大 id），
  全部 id MUST 全局唯一；
- 手工新建 / CSV 导入新建的分类 SHALL 由 `@PrimaryKey(autoGenerate = true)`
  从 `sqlite_sequence` 历史最大值 +1 分配，MUST NOT 显式指定 id；
- 预制清单与 `SeedData` fallback、测试资源副本 SHALL 逐行一致（`SeedCatalogTest` 断言）；
- `SeedData.isPresetCategoryId(id)` SHALL 由清单 id 集合生成，供删除策略使用，
  MUST NOT 靠解析数值段位判断。

#### Scenario: 加一级与二级不撞号

- **GIVEN** 未来新增一个一级分类与某父下新增多个二级分类
- **WHEN** 按规则取预留段与父段内空位
- **THEN** 新 id 与现有 id 不重复、父子段不重叠
- **AND** 无需改表结构、无需 Migration、无需重刷历史 `rootCategoryId`

**理由**：旧方案是隐式约定（一级 1..15 收支混编、二级 父×100+序号），每父最多 99 个二级，
父 1 加到第 101 个会撞上父 2 的第 1 个。第 51 批把规则显式化，ID 彻底无语义，
换来对查询效率零影响（主键 B-tree 比较、HashMap 查找、GROUP BY 均与 ID 数值无关）。

### Requirement: AUTOINCREMENT 空洞不回填且删除策略可恢复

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

#### Scenario: 外部导入产生大量不合理分类

- **GIVEN** 从 CSV / Firefly III 导入的分类大多已挂流水
- **WHEN** 使用者批量删除整理
- **THEN** 这些行按既有规则转归档而非物理删，几乎不产生 ID 空洞
- **AND** 归档列表的累积为已知且可接受的限制，MUST NOT 为「整理干净」改写历史归属

**理由**：`SeedCallback.onCreate` 只在全新库跑一次，`Migrations.ALL` 为空；
第 121 批起「补充预制分类」提供显式补种入口，但 MUST NOT 自动执行，
以免复活使用者主动归档 / 停用 / 改名的分类。`restoreCategory` 对已物理删的行影响 0 行且不报错。
AUTOINCREMENT「永不重用」正是「备份里 categoryId 引用不破」的保证。

### Requirement: 分类导入必须整表替换

备份覆盖导入路径（`importBackup` / 快照恢复）SHALL 先清空 `categories` 再按父先子后整表插回，
MUST NOT 按 id 增量合并、MUST NOT 按名称重映射、MUST NOT 只恢复流水而丢弃分类表。
备份文件是「分类表 + 表内引用」自洽闭环，整表搬运与具体 id 数值无关。
「补充预制分类」是**独立显式入口**，不属于备份覆盖导入：它 SHALL 按 id 只补缺失行，
MUST NOT 清空 `categories`、MUST NOT 覆盖已存在行（见本文件第 121 批 Requirement）。

#### Scenario: 旧备份导入新版

- **GIVEN** 使用者持有第 50 批及更早版本的加密备份
- **WHEN** 在 v0.2.34 全新安装后导入该备份
- **THEN** 关联不错乱（备份内 id 自洽）
- **AND** 但旧分类表整体覆盖新清单，新版预制分类**不会生效**
- **AND** 装包说明 MUST 写明「导入旧备份后到「补充预制分类」再补一次」

## 第 52 批：停用语义收窄

### Requirement: 停用分类在全量选择器中仍可选

编辑一条引用了停用分类的历史流水时，`RecordEditorViewModel` SHALL 提供**全量**分类数据源，
MUST NOT 在查询层 `filter { it.enabled }` 把停用项从数据源里删掉。
记一笔默认快捷栏 SHALL 由纯 JVM 出口 `CategoryQuickCandidates.visibleRoots / visibleChildren`
只列启用且未归档项，但**当前选中项所属一级与该二级 MUST 追加**，避免「一排候选没一个亮」。
筛选面板的三处分类选项 SHALL 同样去掉 `enabled` 过滤，仅以「（停用）」角标区分。

#### Scenario: 编辑停用分类的历史流水

- **GIVEN** 一条流水引用了停用的「居住 / 话费」
- **WHEN** 打开编辑流水
- **THEN** 快捷栏出现「居住」一级且「话费」chip 为选中态
- **AND** 保存成功，历史 `categoryId` / `rootCategoryId` 不被改写

#### Scenario: 全量选择器不含归档项

- **GIVEN** 库里存在已归档分类
- **WHEN** 打开「分类 ›」全量选择器
- **THEN** 归档项不出现（归档 = 不再新选）
- **AND** 归档项仍可经快捷栏「当前选中项」兜底显示，统计口径不变

**理由**：第 51 批把 59 个扩展项设为 `enabled=false`，原语义「录入侧不可见」让它们在
`load()` 的数据源里就不存在，「更多分类」也就无从可选。语义收窄后，停用回归「默认不占快捷栏、
按需可选」的本意，且统计 / 历史 / 导出读全量的既有铁律不变。

---

### Requirement: 分类管理列表页采用一羽式布局

**第 79 批归档修订**：分类管理列表页 SHALL 采用中性卡片 TopBar（返回 / 标题 / 右上「排序」入口 + ⋮ 菜单），
「支出 / 收入」分段 SHALL 坐进标题栏下部，MUST NOT 再作为列表内独立 `FilterChip` 行。
首屏 MUST NOT 常驻整段灰色说明文字；「最多两级 / 笔数含二级 / 删除转归档」
三条 SHALL 收进 ⋮ →「使用说明」并在删除确认弹窗保留。
一级行 SHALL 为「彩色图标 + 名称 + 二级数角标 + 单 ⋮ 菜单」，
MUST NOT 重复显示「（支出）」类型后缀，MUST NOT 横排 `≡` / `›` / `⋮` 三个控件。
页面底部 SHALL 有固定胶囊容器承载「已归档（N）」与「停用项管理」两个入口，
以及蓝色大 `+` FAB 作为主新增入口；新增入口 SHALL 在列表滚动时保持可见。
系统 MUST NOT 提供「系统分类 / 分类扩展包」一键安装入口，
MUST NOT 因此改动 `assets/default_categories.json` 的 ID 规则或备份整表替换语义。

#### Scenario: 首屏层级
- **GIVEN** 打开分类管理页，支出下有 10 个一级
- **WHEN** 查看首屏
- **THEN** 中性卡片 TopBar 与支出 / 收入 Tab 可见、无常驻说明灰字
- **AND** 底部大 `+` FAB 固定可见，滚动到列表末行仍不被遮挡

#### Scenario: 底部入口不越界
- **GIVEN** 库里有已归档分类与 59 个停用扩展项
- **WHEN** 点底部胶囊的两个入口
- **THEN** 分别进入已归档恢复与停用项管理，均复用已有数据路径
- **AND** 预置清单 ID 与备份整表替换语义不变

**理由**：图 1 与图 2 的差距是六处叠加（顶栏层级、一级信息锚点、二级网格、
常驻说明、拇指区主操作、停用态），不是单点样式问题；
借组织方式与入口位置，不借连接能力（活文档 §7.3）。

---

---

### Requirement: 独立分类排序页与临时顺序

系统 SHALL 提供独立的「分类排序」全屏页（Navigation 路由），
由分类列表页右上「排序」入口进入，MUST NOT 新增第 5 个底部 Tab。
排序页 SHALL 按一羽记账图 3 **1:1** 组织：一级横排为 5 列图标、选中项带主色 12% 透明底与主色字（第 79 批，MUST NOT 用整块蓝底）；
选中一级的二级 SHALL 收进**插在一级 5 列区中间**的圆角白卡
（选中一级所在行之后、其余一级行之前），白卡内为 5 列等宽图标格，
且 SHALL 以灰阶单色显示，MUST NOT 在排序页保留彩色
（彩色只在分类列表页与全量选择器）。白卡 MUST NOT 退化为上下兄弟容器。
页面 SHALL 提供「保存」与「放弃」，MUST NOT 再常驻拖动说明文字或三道横线手柄；
可拖性由整格手势与底色分区表达（使用者第 4 轮 Q2A）。

排序页 SHALL 为**两态互斥**，这是使用者观察到的「一羽拖一级时二级折叠」：
一级态 SHALL 只渲染 5 列一级 `LazyVerticalGrid`，二级区 SHALL 折叠 / 不渲染，
容器内 MUST NOT 有 span item 或 section header；
点某个一级 SHALL 进入二级态，一级区 SHALL 改为**非惰性** 5 列 Row 静态展示并冻结不可拖；
**长按任意一级格 SHALL 立即自动收起二级区回到一级态**，
MUST NOT 要求点「收起，排一级」按钮（使用者第 4 轮 Q1A）。
圆角白卡 SHALL 插在选中一级所在行之后、其余一级行之前，
白卡内二级 SHALL 为第二套 `LazyVerticalGrid(GridCells.Fixed(5))` 可独立拖。

一级与二级 SHALL 各用一套 `rememberReorderableLazyGridState`
（`sh.calvin.reorderable:3.1.0` README 一等 API，原生支持 `LazyVerticalGrid`），
MUST NOT 用 `rememberReorderableLazyListState` 的一维 `LazyColumn`，
MUST NOT 自写 `Modifier.pointerInput` / `detectDragGestures*` 手势，
MUST NOT 为此新增任何第三方依赖。两套 state SHALL 状态隔离、互不干涉：
各自 `onMove` SHALL 只改自己那一段 `draftOrder`，
一个容器的拖动 MUST NOT 触发另一个容器的 `onMove`；
同一时刻 MUST 只有一个可拖容器，MUST NOT 让两个惰性网格嵌套。

库 README 的两条约束 SHALL 遵守：`onMove` MUST 在返回前同步更新列表，
否则拖动项闪烁；容器内若插入任何非拖 item，
`from.index` / `to.index` MUST 按 README「Section Headers and Footers」示例减偏移。
两态切换 MUST NOT 丢失任一层 `draftOrder`。

排序页 SHALL 维护 `draftOrder` 临时顺序状态，与已落库 `sortOrder` **完全分离**：
拖动 SHALL 只改 draft 内存状态，MUST NOT 逐次写库；
点「保存」SHALL 一次性按 `(type, level, parentId)` 三元组写回显式 `sortOrder`，
重开页面顺序 SHALL 保持；返回 / 放弃且存在未保存改动时 SHALL 明示「放弃修改」，
MUST NOT 静默写库，MUST NOT 让库内顺序发生任何变化。
状态写入 SHALL 用 `_state.update { }` 原子更新，
MUST NOT 用 `_state.value = _state.value.copy(...)` 散写（活文档 §7.11）。
保存 SHALL 由纯 JVM `CategoryManagementRules.rebuildOrder` 按三元组一次性重建
全量 id 顺序并写回，MUST NOT 丢项、MUST NOT 混入另一收支类型或另一父级；
既有 `commitRootOrder` / `commitChildOrder` / `moveCategory` SHALL 保留供列表页
上移 / 下移无障碍兜底使用。一级与二级拖动手柄 SHALL 挂在**整个格子**上，
短按展开与长按拖动 SHALL 共享 `MutableInteractionSource` 共存
（v3.1.0 README「Use with Card」段明确支持的写法），
`ReorderableItem` 的 key SHALL 与父容器 `item(key = ...)` 完全一致。

排序页白卡 SHALL 只出现在二级态，且外层一级区 MUST 为非惰性
`Column + Row(weight(1f))`，MUST NOT 用 `GridItemSpan` 常驻一级网格、
MUST NOT 用第二个惰性网格嵌进另一个惰性网格（同方向嵌套滚动 + 高度不确定）。
二级网格 SHALL 限高并自身滚动，外层 Column MUST NOT 再滚动。
上移 / 下移 SHALL 以每格 `semantics.customActions` 保留作 TalkBack 兜底
（5 列小格 MUST NOT 再堆按钮），只列可行方向、复用 `moveDraft*ByIndex`。

**第 4 轮交互优化（使用者 Q1A / Q2A / Q3A）**：二级态外层 5 列 Row 的最后一行
不足 5 个时 SHALL 以 `weight(1f)` 空占位补齐，MUST NOT 让剩余格子被拉宽导致列不对齐。
白卡内二级网格为 `GridCells.Fixed(5)`，最后一排留白但格宽恒定，MUST NOT 改自适应列。
白卡 SHALL 用主色 12% 透明底标注二级区域（第 79 批）、二级格仍为白底圆角；
MUST NOT 再用「点按小手柄拖动排序」之类小字重复提示，
MUST NOT 在页面顶部或底部常驻拖动说明文字，只保留分组标题与「保存 / 放弃」。
二级态静态一级格为触发「长按自动收起」MAY 用
`Modifier.pointerInput { detectTapGestures(onLongPress = …) }`——
这仅是一个状态切换触发器，不涉及坐标换算、让位补间或索引，
MUST NOT 与「MUST NOT 自写排序拖动手势」混为一谈。

**已降级的风险**：上一版登记的「自实现手势 pointer pass 竞争」
「`GridItemSpan` 与一级拖动索引错位」「回退到上移 / 下移按钮」三项，
因改用库原生 Grid API 且两态无 span item 而不再成立，
MUST NOT 继续列进真机待验清单；CI 全绿仍 MUST NOT 替代真机观感验收。

#### Scenario: 试排可放弃
- **GIVEN** 在排序页拖动了一级与二级、尚未点保存
- **WHEN** 按返回并选择放弃
- **THEN** 库内 `sortOrder` 零变化，重进列表页顺序与进入前完全一致

#### Scenario: 保存按三元组落库
- **GIVEN** 调整了支出一级顺序与「餐饮」下二级顺序
- **WHEN** 点「保存」并重进页面
- **THEN** 一级只在支出一级之间换位、二级只在「餐饮」内部换位
- **AND** 收入分类与另一父级的二级顺序完全不变

#### Scenario: 拖一级时二级折叠

- **GIVEN** 分类排序页处于一级态
- **WHEN** 长按某个一级**格子**开始拖动、跨行换位
- **THEN** 全程二级区不渲染，容器内无 span item、无索引偏移
- **AND** 让位动画与边缘滚动由 `reorderable` 提供，只改一级段 `draftOrder`

#### Scenario: 两级拖拽互不干涉

- **GIVEN** 点某个一级进入二级态
- **WHEN** 在白卡内拖动二级 5 列图标格
- **THEN** 一级区冻结不可拖，一级 `draftOrder` 零变化
- **AND** 只有该父级下二级段 `draftOrder` 改变，另一父级与收入分类不受影响
- **AND** 两态来回切换后两层 `draftOrder` 均不丢失

#### Scenario: 长按一级自动收起二级

- **GIVEN** 处于二级态、白卡已展开「餐饮」的二级
- **WHEN** 长按任意一级格（含非选中一级）
- **THEN** 二级区立即收起并回到一级态，MUST NOT 出现「收起，排一级」按钮
- **AND** 两层 `draftOrder` 均不丢失；再长按一次即可开始一级拖动

#### Scenario: 末行不足 5 列仍对齐

- **GIVEN** 一级数为 13 个（末行 3 个）、二级数为 11 个
- **WHEN** 展开某级进入二级态
- **THEN** 一级区末行 3 格仍各占 1/5 宽、右侧 2 格为空占位，与其他行列线对齐
- **AND** 白卡内二级最后一排格子宽度与前排一致，不被拉宽

#### Scenario: 无手柄与无重复提示

- **GIVEN** 一级态与二级态
- **WHEN** 查看页面
- **THEN** 页面上 MUST NOT 出现三道横线「≡」手柄、MUST NOT 出现「长按拖动一级，点按拖动二级」
  或「点按小手柄拖动排序」等说明文字
- **AND** 二级区靠浅色底 + 白格区分，一级格与二级格整格均可直接拖动

**理由**：现网是「列表里就地拖 + 松手即落库」，既易误触也无法反悔；
一羽的独立页 + 保存/放弃是更稳的组织方式。临时顺序与落库值分离同时
消除「一个字段同时表达试排与最终顺序」的语义混用（踩坑清单 3.4）。

---

---

### Requirement: 分类选择页采用分组导航与等宽网格版式

系统 SHALL 提供「分类选择」页，借用一羽「添加二级分类」页的版式：
顶部上下文（父级与收支类型）+ 名称输入 + 左侧分组导航 + 右侧等宽图标网格 +
顶部搜索 +「继续添加」。从列表页展开区末位「添加子类」进入时，
父级与收支类型 SHALL **预先带入**并在标题写明「添加到 〈父级〉› 〈收支类型〉」，
MUST NOT 要求用户重新选择层级与搜索父级。
同一版式 SHALL 可用于「停用项管理」批量挑选停用扩展项。

「继续添加」保存后 SHALL 只清空名称并保留父级、收支类型与输入焦点，
每次保存 SHALL 走独立事务，MUST NOT 攒批写入、MUST NOT 丢失已填上下文。
系统 SHALL 校验同父级下二级名称不重复，冲突时 SHALL 就地提示且 MUST NOT 写库。
本页 SHALL 只借版式：MUST NOT 改成「从预设分类库挑一个分类加进来」，
MUST NOT 改动 `assets/default_categories.json` 的 ID 规则、
启用 / 停用语义或备份整表替换语义。
输入框 SHALL 用 `placeholder` 与 `heightIn(min = 40.dp)`，
MUST NOT 用固定 `height`、MUST NOT 用浮动 `label`。

#### Scenario: 从餐饮行添加子类
- **GIVEN** 展开「支出 / 餐饮」并点末位「添加子类」
- **WHEN** 选择页打开
- **THEN** 父级「餐饮」与「支出」已预填，左侧导航停在餐饮，顶部搜索可用
- **AND** 输入「夜宵」保存后可直接继续输入下一个名称

#### Scenario: 同父级重名被拒
- **GIVEN** 「餐饮」下已有「正餐」
- **WHEN** 在选择页再次提交「正餐」
- **THEN** 就地提示重名、分类树不变、无新行写入

**理由**：预置清单 v3 有 98 个二级、53 个停用扩展项，逐条新建是高频路径；
父级预填 + 连续添加把「选层级 → 搜父级 → 保存 → 重来」压缩为一次进入连续输入。
使用者选的是「借版式做选择页」（A），不是改数据语义（B）。

---

---

### Requirement: 分类管理彩色图标目录与缺项兜底

分类管理列表页、分类排序页（灰阶）、两个全量选择器与
**统计页分类占比卡图例** SHALL 共用同一份 `CategoryIconCatalog`
编译期常量表；目录 SHALL 来自 Tabler Icons v3.34.0（MIT，pin 版本），
本地 VectorDrawable，零新增 Gradle 依赖、零运行时网络。
用户手工新建分类的 id 不在预置表内，SHALL 回退中性圆 + 中文首字。
目录或缺项表查不到的分类 SHALL 回退中性圆 + 首字，页面 MUST NOT 有空白格、
MUST NOT 崩溃。配色 MUST 走 `CategoryIconTints` 并按领域分组、同组同色，
MUST NOT 逐图标随机上色；`colorHex` MUST NOT 被改写，
统计扇区色板 MUST NOT 改为图标配色。
放行彩色图标 MUST 补一份图标数据；MUST NOT 复制一羽的视觉资产。
记一笔快捷栏 / 明细列表行 / 账户详情的分类标识 SHALL 仍是中性圆 + 首字。

#### Scenario: 预置分类按 id 回查

- **GIVEN** 全新安装或覆盖安装（老库 `iconName` 空串）
- **WHEN** 打开统计页占比卡
- **THEN** 预置分类按 id 回查目录正常显示彩色图标

#### Scenario: 自定义分类回退

- **WHEN** 用户手工新建分类出现在占比图例
- **THEN** 该格显示中性圆 + 首字，页面无空白格、无崩溃

#### Scenario: 配色不串味

- **WHEN** 同一分类同时出现在彩色图例与环形扇区
- **THEN** 图标 tint 与扇区色各自独立，`colorHex` 未被改写

#### Scenario: 其余页面零回归

- **WHEN** 打开记一笔快捷栏 / 明细列表行 / 账户详情
- **THEN** 分类标识仍是中性圆 + 首字

### Requirement: 记一笔与筛选复用分类网格选择组件

系统 SHALL 提供一份**只读**共享分类选择组件 `CategorySelectSheet`，
版式与「分类选择」页一致（顶部搜索 + 左侧一级分组导航 + 右侧 **4 列**等宽彩色图标网格），
但 MUST NOT 含名称输入框、MUST NOT 含「继续添加」/ 保存按钮、
MUST NOT 暴露任何写库路径。记一笔 `FormRow("分类")` 的全量选择器
与明细筛选面板 `PickRow("分类")` 的全量单选弹层 SHALL 复用**同一**组件，
MUST NOT 各写一份网格实现。

组件 SHALL 按收支类型过滤分类；数据源 MUST NOT 用 `filter { it.enabled }`
把停用项删掉，未归档的停用一级 / 二级 SHALL 全部可见可搜并带「停用」角标，
归档项 SHALL 不进选择器（沿用基线「停用分类在全量选择器中仍可选」）。
搜索命中 SHALL 跨组平铺。**网格 tile 与搜索结果的显示名 SHALL 一律用裸名**，
MUST NOT 拼父级前缀——左侧分组导航已表明父级，拼成「餐饮 / …」会把 5 列格单行省略成
只见一级名（使用者第 4 轮第 5 条 / Q3A）。选中后**回填筛选侧的 `displayName`
MUST 仍经 `CategoryDisplay` 拼成「一级 / 二级」**，MUST NOT 改动第 29 批由
统计占比图例、扇区下钻、筛选面板、明细筛选 chip 四处共用的显示名契约。
跨组搜索时不同父级下的同名二级 MAY 显示不出归属，这是 Q3A 明确接受的代价。

点任一项 SHALL **立即选中并关闭弹层**，MUST NOT 加二次确认；
记一笔侧 SHALL 回填 `categoryId` / `rootCategoryId` 并保持快捷栏当前选中项兜底，
筛选侧 SHALL 回填 `rootId` / `categoryId` 与只读展示名，
并保留既有「全部分类」清空项与一级 / 二级层级区分（共享组件 SHALL 用显式 `level` 字段分派，
MUST NOT 再拼 `r:` / `c:` 字符串前缀）。
固定高度的弹层 MUST NOT 撑高筛选面板本体，面板行网格仍 SHALL 遵守
「筛选面板统一网格与紧凑输入框」。

「分类选择」页（添加子类 / 父级预填 / 继续添加 / 同父级重名校验）
SHALL 保持原功能不变，MUST NOT 因抽取共享组件而丢失写路径。

**第 5 轮选择器密度优化（v0.2.38 装机反馈，1A / 2B）**：共享组件右侧网格 SHALL
为 **4 列**等宽格（`columns = 4`），MUST NOT 用 5 列——5 列时左侧 96dp 导航列
挤压后每格文字区仅约 37.6dp，4 个中文字名被单行省略成 2 字（使用者实测）。
左侧导航 SHALL 宽 80dp、与网格间距 SHALL 4dp、
Dialog 外层与内容层 padding SHALL 各 8dp（收窄累计非内容宽度），
使右侧实得约 244dp、每格文字区约 57dp，4 字名 SHALL 完整可见。
**范围锁定**：只改 `CategorySelectSheet.kt` 这一份只读组件；
分类管理列表页（`CategoryManagerDialog.kt` 传 `columns = 5`）、
分类排序页（两套 `GridCells.Fixed(5)`）、原「分类选择」页（本就是 4 列）、
共用 `CategoryIconGrid` / `CategoryTileCell` 的格高与行距 SHALL 一律零改动
（组件为三页共用，格高全局改会外溢，2B 明确不含紧凑格高）。
7 字长名（如「赡养·代缴水电」）在 57dp 下 SHALL 仍单行省略，
MUST NOT 换行撑高格子、MUST NOT 改共用格高；点格仍 SHALL 立即选中并关闭。

#### Scenario: 二级裸名显示但回填仍带父级

- **GIVEN** 筛选面板打开分类选择器，左侧选中「餐饮」分组
- **WHEN** 查看右侧网格、点「外卖」格
- **THEN** 网格格显示裸名「外卖」，MUST NOT 显示「餐饮 / 外卖」或被单行省略成「餐饮 / …」
- **AND** 筛选 chip 的 `displayName` 仍为「餐饮 / 外卖」，与统计 / 明细口径一致
- **AND** 搜索结果里的二级同样显示裸名

#### Scenario: 4 列下四字名完整可见

- **GIVEN** 360dp 屏打开记一笔「分类 ›」，左侧选中「餐饮」分组
- **WHEN** 查看右侧二级网格
- **THEN** 网格为 4 列等宽格，每格文字区约 57dp，「外卖早点」一类 4 字名完整可见，
  MUST NOT 被单行省略成 2 字
- **AND** 一级格与二级格仍同处首行（`gridCells` 只补末行空位），无整行空白断层
- **AND** 分类管理列表页与排序页仍是 5 列，格高与行距与 v0.2.38 完全一致
- **AND** 7 字长名仍单行省略，格子高度不撑高

#### Scenario: 记一笔从网格选停用项

- **GIVEN** 新记一笔，默认快捷栏只有启用一级
- **WHEN** 点「分类 ›」→ 搜索「话费」→ 点「居住 / 话费（停用）」
- **THEN** 弹层立即关闭、无二次确认，`categoryId = 4007`、`rootCategoryId = 4`
- **AND** 快捷栏临时显示「居住」一级与选中的「话费」，保存成功
- **AND** 网格中「话费」显示彩色图标、「停用」角标可见

#### Scenario: 筛选面板选分类并回填

- **GIVEN** 明细页筛选面板，库内含停用项与归档项
- **WHEN** 点「分类」行 → 在共享网格里选「餐饮 / 正餐」→ 应用并再次打开面板
- **THEN** `rootId` / `categoryId` 正确回填、只读展示名为「餐饮 / 正餐」
- **AND** 归档项未出现、分类条件未被静默清空、面板高度不随选项数增长

#### Scenario: 只读且添加子类零回归

- **GIVEN** 两处选择器与分类选择页
- **WHEN** 分别打开
- **THEN** 两处选择器无名称输入框、无「继续添加」/ 保存按钮、无任何写库路径
- **AND** 从列表页「餐饮」行点「添加子类」仍可父级预填、连续添加、重名被拒

**理由**：使用者 2026-11-23 装机体验 v0.2.36 后反馈
「添加子类页面可以作为记一笔里面还有筛选里面分类选择页面的样式，
只是把添加的输入框和按钮去除，应该比原来的分类选择好」；
记一笔原「分组 chips + 搜索」与筛选原「竖排单选列表」都不如分组导航 + 等宽网格。
抽取只读变体而非改造原页，是为了满足使用者第 3 问「保留」——
新增子类 / 连续添加属高频写路径，MUST NOT 被顺手删掉。

### Requirement: 分类占比卡采用一羽式图例列表、灰色长条与环外指示线

统计页 SHALL 用**单张**「分类占比」卡同时承载环形图与分类排行，
MUST NOT 再挂载独立的「分类排行」卡，也 MUST NOT 把收款方 / 账户混进本卡。
卡片左上角 SHALL 为「蓝色竖条 + 纯文本『大类』/『小类』+ 独立切换图标按钮」；
标题右侧 SHALL 为**单枚**「支出 ⇌」/「收入 ⇌」切换 chip（第 161 批），
MUST NOT 出现 `FilterChip` 式口径标签、维度 chip、一级行「⌄」、
「分类管理 ›」或两枚并列 Tab。
环与图例列表 SHALL 同时可见，允许纵向滚动。
环中心 SHALL 按当前维度写「净支出 ¥X」（取 `state.netExpenseCents`）
或「净收入 ¥Y」（取 `CostNet.incomeDisplay(...)`），
图例金额色 SHALL 相应为 `ExpenseRed` / `IncomeGreen`，
`applyReverseColors` 反转开关 MUST NOT 改动。
环形图 SHALL 为每个扇区绘制**环外指示线**：从扇区外缘按中点角引出径向短线，
再折成严格水平线到卡片左 / 右边缘，端点画小圆点，末端用普通 Compose `Text`
标注「分类名 百分比」，颜色 SHALL 与扇区一致；
折点 `knee = (cx + (outer+lead)*cos(mid), cy + (outer+lead)*sin(mid))`，
x 沿环外缘弧分布，MUST NOT 把折点 x 固定在同一竖线；
同侧标签 SHALL 按 y 排序并下推错开，MUST NOT 互相重叠、MUST NOT 盖住环；
百分比分母 SHALL 是当前维度的中心合计，MUST NOT 跨维度取数。

**理由**：环、图例、指示线标签必须共享同一份当前维度切片，
否则第 69 批「环与排行两个合计」的老问题会以「支出环 + 收入图例」形式回归。

#### Scenario: 收入维度图例与中心同色同源

- **GIVEN** 已切到收入维度
- **WHEN** 查看环与图例列表
- **THEN** 中心「净收入 ¥Y」、图例金额为绿色、百分比之和为 100%
- **AND** 指示线标签颜色与各自扇区一致，分母为 Y 而非支出合计

## 第 90 批：预制分类清单 v3

### Requirement: 清单 v3 收口「居住 / 日常 / 购物」边界

随包 `assets/default_categories.json` SHALL 为 version 7、116 行（一级 16 / 二级 100，
启用 66 / 停用 50），支出一级 11 个、收入一级 5 个。（第 122 批起）
第 121 批在「日常」(11) 下新增二级「家用」(11009, `enabled=true`, `sortOrder=9`)：
语义 SHALL 为「转给配偶、用于家庭开支、资金已离开本账本」，记账时 SHALL 记 `EXPENSE`
并计入「日常」一级与「家用」二级统计，`TRANSFER` 口径 MUST NOT 改动。
「家用」与 `SeedCallback.onCreate` 预置的 `tags` 同名项分属两张表，互不冲突。
该二级 SHALL 复用现有 Tabler iconKey `heart-handshake`，MUST NOT 新增 drawable。
`SeedData.categories` fallback 与 `app/src/test/resources/default_categories.json`
SHALL 与之逐行一致（`SeedCatalogTest` 断言）。

新增一级「日常」(id=11, sortOrder=5) SHALL 默认启用，其下 8 个二级落在 `11001..11008`：
理发美容 / 话费 / 快递邮寄 / 家政保洁（启用），
洗衣护理 / 上门维修 / 生活杂费 / 绿植鲜花（停用扩展）。
「话费」从 `4007` 迁入 `11002`，「保洁搬家」从 `4011` 迁入 `11004` 并改名「家政保洁」；
两条旧 id MUST NOT 再出现在清单中，MUST NOT 靠改 parentId 保留旧 id
（二级 id MUST 落在 `父ID×1000+序号` 段）。

「家具家电」从 `4009` 迁入 `5009` 并归「购物」，SHALL 默认启用；
原 `5004`「家居」SHALL 改名「家居家纺」，两条并存，MUST NOT 合并或同名。
「医疗 / 商业保险」(6009) 作为停用扩展补齐。

「宠物」(8) 与其 7 个二级 SHALL 由默认停用改为**默认启用**；
默认停用一级只剩「学习娱乐」(7) 与「人情社交」(9)。

迁入 / 新增分类 SHALL 复用现有 Tabler 图标 key；确无对应时 SHALL 新增同一版本
（Tabler Icons outline v3.34.0 / MIT）的 outline drawable，并同步
`CategoryIconCatalog` / `CategoryIconTints` / `CategoryIconKeys` / `assets/NOTICE`。
第 90 批共新增 `scissors`（理发美容）与 `flower`（绿植鲜花）两个，合计 92 个 drawable。
每个预置 id SHALL 能在 `CategoryIconKeys` 回查到 key 且该 key 有配色。

#### Scenario: 全新安装后的默认快捷栏

- **GIVEN** 全新安装（未导入 v0.2.68 及更早的加密备份）
- **WHEN** 首次打开记一笔
- **THEN** 默认可见支出一级含「日常」「宠物」，不含「学习娱乐」「人情社交」
- **AND** 「日常」下可见理发美容 / 话费 / 快递邮寄 / 家政保洁 / 家用
- **AND** 「购物」下可见「家具家电」与「家居家纺」两条不同二级
- **AND** 「居住」不再出现话费 / 家具家电 / 保洁搬家

#### Scenario: 覆盖安装与旧备份

- **GIVEN** 从 v0.2.68 直接覆盖安装
- **THEN** 清单 v4 MUST NOT 自动生效（`SeedCallback.onCreate` 只对全新库执行）
- **AND** 使用者 SHALL 到「设置 → 记账配置 → 补充预制分类」按 id 补回缺失项，MUST NOT 再要求卸载重装
- **AND** 装包说明 MUST 明确「导入旧加密备份后请再来补一次，备份会整表覆盖分类表」
- **AND** 旧备份里 `categoryId=4007 / 4009 / 4011` 的流水在 v3 库中无对应行，恢复可能失败，MUST 登记为已知限制

**理由**：第 51 批 v2 把话费、家具家电、保洁搬家挂在「居住」下，与既有 Requirement
「居住只含租房/自住成本」自相矛盾；本次按「房子 / 人 / 实物」三段收口，并把
「宠物」从停用改启用、补齐理发等最易漏记的日常生活服务。


## 第 121 批：补充预制分类 / 手工分类 ID 下限

### Requirement: 补充预制分类按 id 增量补种

系统 SHALL 在「设置 → 记账配置」提供独立入口「补充预制分类」，
其数据源 SHALL 为随包 `assets/default_categories.json`（读不到时 SHALL 明确报错，MUST NOT 静默显示「无缺失」）。
比对 SHALL 只按 `id`：库中已存在该 id（无论 `isArchived` / `name` / `enabled` / `sortOrder` 被如何修改）
一律算「已存在、不补」，MUST NOT 覆盖、改回、复活或重复插入。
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

**理由**：`SeedCallback.onCreate` 只对全新库生效，历史上每次加预制分类都要求卸载重装；
使用者明确要求「后续如果变稳定版还要继续加预制分类，能力必须提前具备」。
按 id 比对而非按名称，是因为名称可由使用者改名；「已存在不补」是保住使用者主动调整的意图。

### Requirement: 手工与导入新建分类 ID 下限

预制分类 SHALL 永久占用 `1..99999`（一级 `1..99`、二级 `父ID×1000+序号`）。
手工新建、CSV 重建、Firefly III 导入新建的分类 SHALL 统一经
`PresetCategorySync.nextManualId(maxExistingId)` 分配，
结果 SHALL ≥ `MANUAL_CATEGORY_ID_FLOOR = 100000`。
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

**理由**：预制段与手工段不重叠后，「按 id 比对、占用则跳过并提示」才有源头保障；
仅靠跳过无法处理导过旧备份、手工 id 落在 1xxxxx 段的历史库。

### Requirement: 账户模板不参与补种

`AccountTemplates.ALL` 是编译期只读清单、不入库，随 APK 升级即为最新，
系统 SHALL NOT 提供账户模板的「和现有数据库对比 / 一键导入」入口，
MUST NOT 自动创建账户（会凭空增加账户并污染净资产）。

#### Scenario: 模板清单扩容

- **GIVEN** 新版 APK 的 `AccountTemplates.ALL` 新增若干银行
- **WHEN** 老用户覆盖安装后打开资产页快捷模板
- **THEN** 新模板直接可选，由使用者自行点选创建账户
- **AND** 库中账户数量不变


## 第 122 批：养车「加油 / 充电」拆分与全启用

### Requirement: 养车下加油与充电为两个独立二级且整组默认启用

「养车」(3) 下 SHALL 不再存在名为「加油充电」的二级，
SHALL 为「加油」(3001, `iconKey=gas-station`) 与「充电」(3002, `iconKey=bolt`) 两项，
按拆分后的顺序整体顺延到 `3001..3010` 共 10 个二级，全部 `enabled=true`。
`bolt` SHALL 复用现有 Tabler key（与「居住 / 电费」4003 同图标），
MUST NOT 新增 drawable、MUST NOT 改动 `assets/NOTICE` 的 92 个计数。
每个二级 id SHALL 仍在 `父ID×1000+序号` 段，三处清单 + `SeedData` fallback +
`CategoryIconKeys` SHALL 逐行一致。

#### Scenario: 全新库记一笔加油与充电

- **GIVEN** 全新安装（未导入旧加密备份）
- **WHEN** 打开记一笔 → 「分类」chip → 全量选择器 → 养车组
- **THEN** 可见「加油」与「充电」两格，都无「停用」红点
- **AND** 不存在「加油充电」

#### Scenario: 养车整组启用

- **GIVEN** 清单 v5
- **WHEN** 统计养车一级下的二级
- **THEN** 10 个全部 `enabled=true`（年检上牌 / 违章罚款 / 车载用品 由停用改启用）
- **AND** 其它一级的启用态一字不变

**理由**：油车与电车补能是两种不同场景，混在一格里无法分别统计；
使用者明确「所有二级全启用」，稳定版前清单可整体重排，无需为旧 id 留兼容位。

### Requirement: 补充预制分类支持可选字段同步（第 122 批 Q2=B）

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
- **THEN** 「缺失项」组列出 `3010 车载用品`；「字段不一致」组列出 `3001`（改名为加油）、
  `3002..3009`（图标 / 启用态顺延后不同）
- **AND** 全部勾选并二次确认后，`3001` 名为「加油」、养车 10 个二级全启用
- **AND** 任何分类的 `isArchived` / `sortOrder` / `type` / `parentId` 都不变
- **AND** 既有流水的 `categoryId` / `rootCategoryId` 全量不变

#### Scenario: 使用者主动归档的预制项

- **GIVEN** 使用者把某预制分类归档并改了排序
- **WHEN** 字段同步执行
- **THEN** 该行 `isArchived` 仍为 1、`sortOrder` 保持使用者设的值
- **AND** 只有清单定义字段被同步，且需使用者先勾选

**理由**：第 121 批「已存在一律不补」能安全加行，但无法处理清单改名 / 拆分 / 改启用态。
Q2=B 把「补种」扩成「补种 + 可选字段同步」，仍坚持显式勾选、二次确认、
不覆盖用户意图；Q3 允许本轮 id 重排，是因为当前仍是测试数据、卸载重装验收，
但稳定版后不能靠清库，故能力必须提前具备。

### Requirement: 分类入口降级为键盘上方 chip 且 chips 固定两行

「记一笔」MUST NOT 再在滚动表单区渲染「分类」表单行与横向 `CategoryStrip` 快捷栏
（第 52 批决策在本批显式翻转：自动记账与 `CategoryInference.pick()` 已把分类预填，
分类成为低频操作，而横向快捷栏无彩色图标、一屏只露几个，不如全量选择器）。
分类 SHALL 作为键盘上方 **第 1 行 chip** 的入口，点开既有 `AllCategoriesDialog`
（`CategorySelectDialog`），选中立即回填并关闭；转账态 MUST NOT 出现分类 chip。
chips SHALL 为**固定两行**、位于滚动表单区之外：
第 1 行放主字段（账户 / 分类 / 备注），第 2 行放低频项（优惠 / 分期 / 标签 / 模板）。
每枚 SHALL 仍 >=40dp 点击区、`heightIn(min = 40.dp)`、`RoundedCornerShape(12.dp)`。
分类 chip 的标识 SHALL 沿用中性圆 + 中文首字，MUST NOT 用彩色 Tabler。
`CategoryQuickCandidates` 纯 JVM 出口与 `selectRoot` / `selectCategory` SHALL 保留，
ViewModel 仍用它取默认一级与历史推断结果；删掉的只是首屏 UI 承载。

#### Scenario: 分类未预填时仍能两步内完成

- **GIVEN** 记一笔默认支出态、分类未被历史推断预填
- **WHEN** 点「分类」chip → 选一级 → 输入金额 → 保存
- **THEN** 完成记账，且点选次数不超过改造前
- **AND** 首屏不再出现「分类」表单行与横向快捷栏

#### Scenario: 两行 chips 不截字

- **GIVEN** 360dp 窄屏、账户名较长、已选分类
- **WHEN** 查看键盘上方
- **THEN** 两行 chips 各自铺满，账户 chip 与分类 chip 都不被截断
- **AND** 数字键盘与保存按钮仍在屏内

**理由**：删掉首屏分类行省下的高度大于两行 chips 增加的高度，
顺带治了第 82 批「chip 被截成只剩备注」的老问题。

### Requirement: 分类选择器里一级分类用浅底加粗区分

`CategorySelectDialog` 右侧网格中，一级分类 SHALL 用**极浅底色 + 名称 SemiBold/主色**
与二级区分；MUST NOT 用整圈边框（4 列每格约 57dp，「全部一级」视图下 16 格全是框等于没区分），
MUST NOT 用角标（`TopEnd` 已被停用红点占用），MUST NOT 拼父级前缀（第 57 批 Q3A 裸名口径）。
实现 SHALL 由 `CategoryTile.isRoot` 默认 `false` 的可选标志承载，
只有 `CategorySelectSheet.tileOf()` 传 `c.level == 0`；
`CategoryIconGrid` 的其余 3 个调用点（分类管理页 / 分类选择页 / 排序页）
SHALL 因默认值保持零回归。搜索结果一级 / 二级混排时 SHALL 同样生效。

#### Scenario: 全部一级视图

- **GIVEN** 打开分类选择器且未点左侧任一分组
- **WHEN** 查看右侧网格
- **THEN** 16 个一级格全部浅底加粗，语义为「这一屏都是一级」

#### Scenario: 选中某组

- **GIVEN** 左侧选中「养车」
- **WHEN** 查看右侧网格
- **THEN** 第一格「养车」浅底加粗（表示可直接按一级记），其后 10 个二级为常规样式
- **AND** 页面给出「浅底为一级」的一次性说明

**理由**：右侧在「全部一级」与「选中某组」两种状态下都会出现一级，
`CategoryTile` 原本没有 level 字段，一级与二级渲染完全一致；
用最轻的视觉权重就能分层，不动共享网格的默认行为。


---
## 第 141 批归档补入（2026-12-04）

> 本节由 17 个活跃 change 的 delta 归档合入。**主 spec 原有的 Requirement 全部保留、零覆盖**：同名条目普遍含更晚批次的修订段落，
> 用 delta 整块替换会把旧正文写回去。以下仅补入「主 spec 既无同名标题、正文特征句也未出现」的原创需求。
> 每条标注来源 change；完整 delta 原文见 `openspec/changes/archive/2026-12-04-<change>/specs/`。

<!-- 归档来源: restructure-preset-categories -->
### Requirement: 清单 v4 新增「日常 / 家用」为默认启用二级
随包 `assets/default_categories.json` SHALL 为 version 6、115 行
（一级 16 / 二级 99，启用 62 / 停用 53），
并在「日常」(11) 下含 `id=11009`、`name=家用`、`type=EXPENSE`、`level=1`、
`enabled=true`、`sortOrder=9`、`iconKey=heart-handshake` 一行。
该行 SHALL 复用现有 Tabler key，MUST NOT 新增 drawable 或改动一级清单。
「家用」语义 SHALL 为「转给配偶、用于家庭开支、资金已离开本账本」，
记账 SHALL 用 `EXPENSE`，`TRANSFER` 口径 MUST NOT 改动。

#### Scenario: 记一笔家庭开支

- **GIVEN** 使用者转给配偶一笔钱用于家庭开支，资金已不在本账本账户内
- **WHEN** 记一笔选「日常 / 家用」并保存
- **THEN** 该流水 `type=EXPENSE`、`categoryId=11009`、`rootCategoryId=11`
- **AND** 月报一级「日常」与二级「家用」的支出合计均包含该金额

#### Scenario: 不与预置标签冲突

- **GIVEN** `SeedCallback.onCreate` 已预置 `tags` 行「家用」
- **WHEN** 清单 v4 种入 `categories` 行「家用」
- **THEN** 两行分属不同表、互不覆盖，标签与分类各自可独立归档 / 停用

**理由**：预制清单没有能表达「转出即家庭开支终点」的分类；
`TRANSFER` 会被唯一统计口径排除，与「也是用于家庭开支」矛盾。

---

<!-- 归档来源: add-record-tags -->
### Requirement: 统计页提供标签维度且不硬算百分比
统计页 SHALL 提供标签维度，按当前周期与当前币种聚合每个标签的
**命中金额与笔数**，SHALL 用相对条形体现大小，
MUST NOT 硬算百分比或把标签金额加总成一个「总支出」
（一笔可挂多个标签，合计会超过总支出，给了反而误导）。
卡片 SHALL 明示「一笔可含多个标签，合计可能大于总支出」。
`TagDao.tagStats` SHALL 走 `record_tags` 关联聚合，
MUST NOT 修改既有 `SUM(amountCents)` 分类 / 收款方 / 账户聚合 SQL，
MUST NOT 跨币种混算、MUST NOT 改变净支出切片口径。
标签维度 SHALL 与分类占比卡彼此独立，MUST NOT 把两者合并到同一容器。

#### Scenario: 多标签合计不误导

- **GIVEN** 本月总支出 ¥1000，其中一笔 ¥200 同时挂「家用」与「给老婆」
- **WHEN** 查看标签维度
- **THEN** 两行各自显示命中金额与笔数、相对条形
- **AND** 页面无百分比、无「标签合计 = 总支出」的表述

#### Scenario: 与分类口径独立

- **WHEN** 切换标签维度的选中项
- **THEN** 分类占比卡的数字与扇区 MUST NOT 跟着变化

#### Scenario: 按当前币种

- **GIVEN** 账本含 CNY 与 HKD 流水
- **WHEN** 币种切到 CNY
- **THEN** 标签命中金额只统计 CNY，MUST NOT 混算

---


### Requirement: 标签维度在无命中流水时不渲染（第 141 批）

统计页标签卡 SHALL 仅在「当前周期 + 当前币种」存在至少一条带**未归档标签**
且参与统计的流水时渲染；查询为空时 SHALL 整卡不渲染，
MUST NOT 显示空白卡片、零值行或「暂无数据」占位。
标签维度 SHALL 与分类占比卡彼此独立，切换标签 MUST NOT 影响扇区数字。

#### Scenario: 当期没有任何带标签流水

- **GIVEN** 本月 CNY 有 20 笔流水，全部未挂标签
- **WHEN** 打开统计页
- **THEN** 页面不出现「标签」卡片，其余卡片与汇总数字零变化

#### Scenario: 补记一笔带标签流水后

- **GIVEN** 同上账本
- **WHEN** 记一笔 EXPENSE 并挂一个未归档标签
- **THEN** 「对方」卡下方出现「标签」卡，显示命中金额、笔数与相对条形
- **AND** 无百分比、无「标签合计 = 总支出」表述

**理由**：第 140 批真机验收 C 5.4 曾把「零数据整卡不渲染」误判为功能缺失。
实现是 `TagRankCard` 的 `if (rows.isEmpty()) return`；
把触发条件写成明示契约，消除「spec 说有、零数据可发现性为零」的漂移。

<!-- 归档来源: restructure-preset-categories -->
### Requirement: 预置两级中文分类（v3）
随包 `assets/default_categories.json` SHALL 为 version 5 / 114 行
（一级 16 = 支出 11 + 收入 5，二级 98，启用 61 / 停用 53）。
新增支出一级「日常」(id=11, sortOrder=5) SHALL 默认启用；
「居住」SHALL 只含绑在房子上的成本，话费 / 家具家电 / 保洁搬家 MUST NOT 再挂其下；
「家具家电」(5009) SHALL 归「购物」；「宠物」(8) 与其 7 个二级 SHALL 默认启用。
搬迁 MUST 换新 id 到新父段（`父ID×1000+序号`），旧 id `4007 / 4009 / 4011`
MUST NOT 留在清单或 `CategoryIconKeys` 中。
默认停用一级 SHALL 只剩「学习娱乐」(7) 与「人情社交」(9)。

#### Scenario: 全新安装后的默认快捷栏

- **GIVEN** 全新安装且不导入旧备份
- **WHEN** 首次打开记一笔
- **THEN** 「日常」「宠物」可见，「学习娱乐」「人情社交」不可见
- **AND** 「购物」下「家具家电」与「家居家纺」是两条不同二级
- **AND** 「居住」下不再有话费 / 家具家电 / 保洁搬家

**理由**：v2 的「居住」边界与主 spec 自相矛盾；本次按「房子 / 人 / 实物」三段收口，
并把宠物从停用改启用、补齐理发等最易漏记的日常生活服务。
完整条款以 `openspec/specs/category-stats/spec.md`「第 90 批：预制分类清单 v3」为准。


---

## 第 121 批追加：清单 v4 计数与「日常 / 家用」

---


## 第 149 批历史留痕（已由第 150 批推翻，不作当前行为）

> `add-net-income-with-cost` 的一次性双录页、成本支出 `excludeFromStats = true`、
> `CostNet.balance` 减成本、v0.2.125 卸载重装、`check_cost_recovery.py` 均已作废，
> 详见 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`。
> 仍有效的只有数据层：四列快照、DB version 14、备份与全量 CSV 四列兼容，
> 这些已由第 150 批下述正式 Requirement 继承并重新定义。

## 第 150 批归档合并：中奖返款（add-prize-return-from-detail）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`。

### Requirement: 分类维度按 deduction 抵扣，成本支出不重复计

成本支出 SHALL 正常进入既有 `expenseByCategory` / `expenseByRoot` 聚合。
为避免它被计两次，系统 SHALL 按成本分类对返款流水做分组抵扣：

```
slice(cat) = (grossExpense(cat) − settlement(cat) − deduction(cat)).coerceAtLeast(0)
deduction(cat) = Σ min(grossCents, costCents)  按 costCategoryId 分组
```

> **公式勘误（实施时修正）**：初版 delta 曾多写一项 `+ netExpense(cat)`，
> 会把中奖 5 / 成本 10 算成支出 10（正确是 5）。成本支出已在
> `grossExpense(cat)` 里，减得不够留下的余数即净亏损，MUST NOT 重复加项。

`grossCents` / `costCents` SHALL 来自既有 `CostCategoryRow` 只读聚合。
因为 `costCents` 是成本支出的金额快照、`costCategoryId` 是它的分类，
`deduction(cat)` 恰好等于「该分类下被返款覆盖掉的那部分成本支出」，
系统 MUST NOT 额外 JOIN 反查成本 `EXPENSE` 行，MUST NOT 把成本再单独加项。

预算 `BudgetScope.ROOT` / `CATEGORY` 的 spent、日均、排行分母、
日线 / 月线 / 年线的收入线与支出线 SHALL 全部按同一公式替换，
MUST NOT 残留任何一处旧口径。

**理由**：第 149 批成本被排除，分类聚合天然不含它；本批成本回归普通支出后，
若只改顶层公式不改分类公式，饼图会把 10 元成本与 0 元净支出同时算进去。
四列快照设计让这个抵扣能单表完成，是本批「架构合理」的直接收益。

#### Scenario: 中奖 30 分类切片归零

- **GIVEN** 成本支出 10.00 落在分类 X，中奖 30.00
- **WHEN** 查看分类占比 / 一级排行 / 预算 X 消耗
- **THEN** 分类 X 的净支出为 0，MUST NOT 仍显示 10.00

#### Scenario: 中奖 5 净支出落在成本分类

- **GIVEN** 成本支出 10.00 落在分类 X，中奖 5.00
- **WHEN** 查看分类占比 / 预算 X 消耗
- **THEN** 分类 X 显示净支出 5.00，且该 5.00 归在**成本分类**而非收入分类

#### Scenario: 没中奖分类切片照常

- **GIVEN** 成本支出 10.00 落在分类 X，无返款流水
- **WHEN** 查看分类占比
- **THEN** 分类 X 显示 10.00，MUST NOT 因返款聚合为空而被清零


---

## 第 157/158/161 批归档合并

> 归档日期 2026-12-07。第 157 批（退款可指定时间 + 刷卡金返还案例）、
> 第 158 批（权益钱包优先抵扣 + 立减金案例，改表 14→15）、
> 第 161 批（分类占比卡收支切换，零改表）的 delta 已逐条合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 修订留痕见
> `openspec/changes/archive/2026-12-07-*`。同名 MODIFIED 已在上方整块替换；
> REMOVED「分类占比卡提供分类管理短跳转」已从 reporting-ui 删除。

### Requirement: 权益抵扣两条按原价归集且不新开统计分支

同 `paymentGroupId` 的两条 `EXPENSE` SHALL 各自作为普通支出进入
既有 6 条收支聚合 SQL、分类占比、预算与趋势，
合计等于账单原价。`StatRules.SQL_STAT_RELEVANT`、`SettlementNet`、
`CostNet`、`aggregateAccountDeltas` SHALL 全部零改动，
MUST NOT 为权益抵扣新增抵扣表、JOIN 或展示层减法。

**理由**：两条本来就是普通支出，统计天然自洽；
再开一条「权益抵扣」聚合路径会与第 148 批刚收敛的单一真相重复。

#### Scenario: 分类占比

- **GIVEN** 一笔原价 200 的混合抵扣（30 权益 + 170 实付）归「餐饮」
- **WHEN** 查看分类占比
- **THEN** 「餐饮」显示 200，MUST NOT 显示 170 或 400（重复计）

#### Scenario: 跨月归集

- **GIVEN** 权益抵扣发生在与车险返现不同的月份
- **WHEN** 查看月报
- **THEN** 按两条流水各自 `localDate` 归集，累计仍等于原价之和

---

### Requirement: 收入分类占比按净收入计算

当分类占比卡切到收入维度时，系统 SHALL 用**收入侧**只读聚合生成切片：
`slice_inc(cat) = (income(cat) − deduction(cat)).coerceAtLeast(0)`，
其中 `income(cat)` 来自新增的按 `rootCategoryId` / `categoryId` 分组的
INCOME 查询，`deduction(cat) = Σ min(grossCents, costCents)`
按 `costRootCategoryId` / `costCategoryId` 分组，复用既有
`costByCategoryForCurrency` 产出的 `CostCategoryRow`。
环中心 SHALL 为 `CostNet.incomeDisplay(totalIncome, costTotals.grossCents,
costTotals.costCents)` 导出的「净收入 ¥Y」，图例分母 SHALL 是同一个值。

SETTLEMENT 抵扣 MUST NOT 减到收入侧（退款只冲减支出）；
收入切片 MUST NOT 复用支出侧 `expenseByRootForCurrency` 等查询，
MUST NOT 按支出比例分摊收入，`<= 0` 的切片 SHALL 不绘制扇区。
新增 4 条收入 DAO SHALL 带 `type = 'INCOME' AND excludeFromStats = 0
AND currencyCode = :currencyCode`、按 `yearMonth` 过滤（月 / 区间同构）、
`ORDER BY totalCents DESC`；既有 6 条收支聚合 SQL、
`StatRules.SQL_STAT_RELEVANT`、`ChartData.netSlices` MUST NOT 改动。
收入侧 SHALL 独立跑一次 `ChartData.checkTotals(roots, children, total)`，
MUST NOT 与支出切片在同一张环里混用。

**理由**：只换 chip 文案而不补收入聚合会得到「切到收入、饼图仍是支出数字」；
净收入按中奖返款本金抵扣各减一次才与中心自洽，沿用第 150 批单一真相。

#### Scenario: 工资与中奖返款同月

- **GIVEN** 当月工资收入 800.00、买彩票成本 10.00、中奖到账 30.00
- **WHEN** 切到收入维度查看分类占比
- **THEN** 中心为净收入 820.00，工资分类 800.00、中奖净收入分类 20.00
- **AND** 图例金额之和等于中心，MUST NOT 出现 830.00 或把 10.00 成本算进收入

#### Scenario: 报销抵扣不进收入侧

- **GIVEN** 某月餐饮支出 100.00、报销 100.00、工资收入 800.00
- **WHEN** 分别在支出 / 收入维度查看占比
- **THEN** 支出侧餐饮净支出 0 不绘制；收入侧仍为工资 800.00
- **AND** 收入侧 MUST NOT 因 SETTLEMENT 100.00 变成 700.00

---

### Requirement: 分类下钻按收支维度收口

`drillDownRowsForCurrency` 与 `drillDownRowsForRootCurrency` SHALL 各增加
`typeFilter: String` 参数，SQL SHALL 用 `r.type = :typeFilter`，
MUST NOT 再使用 `IN ('EXPENSE','INCOME')`。
`openSliceRows` / `openCategory` SHALL 按 `shareDimension.type` 传
`"EXPENSE"` 或 `"INCOME"`；收入维度点扇区 / 图例 SHALL 只列该分类的
INCOME 流水，支出维度 SHALL 只列该分类的 EXPENSE 流水。
`LIMIT :limit`、`excludeFromStats = 0`、`StatsDrillSheet` 页内底部 sheet、
明细行样式、`DrillRow` 投影 MUST 全部保留，MUST NOT 跳明细 Tab 或
向 `DetailViewModel` 注入状态；切换维度 SHALL 关掉已展开的 sheet。

**理由**：既有下钻是混类型查询，切到收入后会把同分类支出也列出来，
与环上「净收入」口径不一致；按维度收口才让「点图例看得到的」与
「环上算的」是同一批流水。

#### Scenario: 收入扇区下钻不夹带支出

- **GIVEN** 分类「工资」当月有收入 800.00、另有同分类支出 12.00
- **WHEN** 在收入维度点「工资」扇区
- **THEN** 页内 sheet 只列 800.00 那条 INCOME，MUST NOT 出现 12.00 支出

---

### 归档附注 · 第 161 批 · 第 161 批实施期勘误（v0.2.138）

上方「收入分类占比按净收入计算」里
「`deduction(cat)` 按 `costCategoryId` / `costRootCategoryId` 分组、
复用既有 `CostCategoryRow`」**作废**，现行口径如下：

返款 INCOME 行同时带**收入分类**（`categoryId` / `rootCategoryId`，返款页所选）
与**成本支出分类快照**（`costCategoryId` / `costRootCategoryId`）。
收入维度 SHALL 按 `GROUP BY categoryId, rootCategoryId` 的
`incomeCostByCategoryForCurrency` 聚合带成本 INCOME 行，
`deduction(cat) = Σ min(grossCents, costCents)` 按 INCOME 自身分类分组；
抵扣规则 SHALL 收口到纯 JVM `engine/ShareSlicePolicy.incomeDeductions(rows, byRoot)`，
`StatsViewModel` SHALL 只做 DAO 行到纯 JVM 行的映射。
`costByCategoryForCurrency`（按成本分类分组）仍只服务支出侧，
MUST NOT 减到收入侧，否则抵扣挂错分类、中心与切片合计必然不一致。

收入侧 DAO SHALL 为 5 条：4 条收入分类聚合（月 / 区间 × 大类 / 小类）
+ 1 条按收入分类的带成本聚合。右上角切换 SHALL 用自绘胶囊 chip，
MUST NOT 用 M3 `FilterChip`（与左上角「大类 / 小类」口径标签的既有禁令冲突）。

---

---

## 第 163/164 批归档合并

> 归档日期 2026-12-07。第 163 批（储值卡返红包 `giftRecordId` 独立成列 +
> 四类关联反向展示 + 关于页第 6 条案例，改表 15→16）、
> 第 164 批（真机回归修正：编辑派生流水不再抹掉 8 列关联，
> 零改表）的 delta 已逐条合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / 实施期勘误见
> `openspec/changes/archive/2026-12-07-add-gift-rebate-from-detail/`。
>
> **版本留痕按批次**：第 163 批首版 `v0.2.139`（改表 15→16，装前导出、
> 卸载重装再导入）；第 164 批 `v0.2.140`（零改表，从 `v0.2.139`
> 可直接覆盖安装）。两条版本 Requirement 原样保留作历史快照，
> **现行版本与安装口径**以 `scripts/version_contract.py` 与
> `.github/workflows/release.yml` 单一真相为准。
> 真机 `v0.2.139` 8 项 / `v0.2.140` 8 项按使用者「可以归档」做
> **组级确认**回填，非逐条点验（同第 140/150/151 批口径）。

### Requirement: 返红包场景统计支出等于原价之和且结余与净资产自洽

返红包生成的 `INCOME` SHALL 作为普通收入进入既有 6 条收支聚合 SQL、
`totalIncomeCents` 与收入侧分类切片；
原 `EXPENSE` SHALL 作为普通支出进入支出侧分类切片、预算与趋势。
系统 MUST NOT 为返红包新增分类抵扣、跨类型 JOIN 或展示层减法，
`ChartData.netSlices` / `SettlementNet` / `CostNet` /
`ShareSlicePolicy` / `aggregateAccountDeltas` SHALL 全部零改动。

**理由**：两条本来就是普通流水，统计天然自洽；
再开一条「红包抵扣」聚合路径会与第 148/150/161 批刚收敛的
单一真相重复，且容易把支出侧 200 再减一次。

#### Scenario: 支出维度分类占比

- **GIVEN** 加油支出 200 与 820 归「交通」，返红包 INCOME 20 归「其他收入」
- **WHEN** 查看支出维度分类占比
- **THEN** 「交通」显示 1020，环中心「净支出」与切片合计一致
- **AND** 两套 `ChartData.checkTotals` 均无「合计不一致」警告

#### Scenario: 收入维度分类占比

- **GIVEN** 同上
- **WHEN** 切到收入维度
- **THEN** 「其他收入」显示 20、环中心「净收入 20」、金额为绿色
- **AND** 下钻只列该分类的 INCOME 流水，不夹带支出

#### Scenario: 跨月归集

- **GIVEN** 加油支出在 11 月、红包充值进卡在 12 月
- **WHEN** 查看 11 月与 12 月月报
- **THEN** 支出按 11 月、收入按 12 月各自 `localDate` 归集
- **AND** 累计口径仍为支出 1020 / 收入 20 / 结余 −1000

## 第 167 批归档合并

> 归档日期 2026-12-07。第 167 批（`v0.2.143` 分类流水独立页 / `v0.2.144`
> 写操作后刷新 / `v0.2.145` 未分类扇区可点开，三次均零改表 DB 16）
> 的 ADDED / MODIFIED / REMOVED delta 已合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / 类型链整翻勘误见
> `openspec/changes/archive/2026-12-07-stats-category-drill-as-page/`。
> 真机清单按使用者「验证了，没发现问题」做**组级确认**回填
> （同第 140/150/151/157-158-161/163-164/165/166 批口径，非逐条点验）；
> 第 166 批另 8 项、第 167 批原 8 项留白，未包装成逐条点验。
> 第 165 批「全仓模态弹层跳过半屏」通用契约在本批**收窄适用范围**：
> 统计页分类下钻已改独立导航页，当前唯一模态调用点为账户选择器；
> `check_modal_sheet_dismiss.py` 数量断言由 `>= 2` 放宽为 `>= 1`，
> 遍历式逐个断言结构保留。
> 本批含 `v0.2.145` 架构口径修正：未分类 MUST 走
> 「边界归一化 + 显式三态」，MUST NOT 把 Room 隐式兜底的 0 升格成常量。

### Requirement: 分类流水独立页按明细行渲染

统计页分类占比卡点扇区 / 图例 SHALL 通过
`navController.navigate("stats-category-drill")` 打开**独立全屏页**
`ui/stats/StatsDrillScreen.kt`，MUST NOT 再用 `ModalBottomSheet` /
`AlertDialog` / `Dialog` 承载分类流水，MUST NOT 跳明细 Tab。
`stats-category-drill` SHALL NOT 出现在 `MAIN_ROUTES` 中，
因此底部 4 Tab 与中央记账按钮 SHALL 自动隐藏（沿用第 4 批二级页口径）。

`StatsViewModel` SHALL 提升到 `LedgerApp` 的 Activity 作用域，
`composable("stats")` 与 `composable("stats-category-drill")` SHALL 共享
**同一实例**；MUST NOT 把周期 / 币种 / 收支维度 / 大类小类 7 个状态塞进路由串，
MUST NOT 在新页自建 `StatsViewModel` 重查一次。
`drillRows` SHALL 原样保留，`openSliceRows(categoryId, isRoot, displayName)`
与两条 `LIMIT 100` SQL、`DrillRow` 投影、第 161 批「按维度只查对应 `type`」
全部零改动。

独立页 SHALL 有返回箭头与 `{分类名} · 流水` 标题、
「最多显示 100 条，按日期倒序」副标题、`rememberLazyListState()`、
空态「该范围内没有符合条件的流水」。
每行 `DrillRecordRow` SHALL 逐项零改动沿用：
30dp 方向箭头圆（← / → / ⇄ / ↩）、描述 → 收款方 → 分类的主标题回退链、
「分类 · 收款方 · 备注」副行、经 `accountLabel` 组合的带卡号账户名、
红 / 绿金额与 `signedAmount`、划线原价与蓝 / 灰「优惠 / 手续费」标签、
`MonthRange.dateLabel` 日期、行高 ≥60dp，MUST NOT 用卡片堆叠与阴影。

**点行 SHALL 直接 `onOpenRecord(id)`，MUST NOT 调 `onDismiss()` /
`closeDrill()`**（翻转第 125 / 166 批口径）；
`closeDrill()` SHALL 只在独立页返回 / 切周期时调用。
独立页 SHALL 挂 `BackHandler { vm.closeDrill(); onBack() }` 消费一次系统返回；
第 166 批 `RecordDetailHost` 的 `BackHandler` 因注册更晚 SHALL 优先消费，
于是返回栈为 `统计 → 分类流水 → 交易详情`：
从详情返回 SHALL 回分类流水列表且行数 / 滚动位置 / 数据仍在，
再返回 SHALL 回统计页且周期 / 币种 / 收支维度 / 大类小类不变。
MUST NOT 向 `DetailViewModel` 注入筛选状态，MUST NOT 加「去明细」按钮。

**理由**：`ModalBottomSheet` 不是 NavHost destination，天然没有「返回回列表」
这一层；只记住状态、关详情后重开是假独立页，半屏与遮罩问题还在。
把列表提升为路由页后，第 166 批顶层详情页的返回栈自然补上中间一层，
且不需要改详情页任何代码。行样式整块搬移而非重写，避免统计口径与视觉回归。

#### Scenario: 三级返回栈

- **GIVEN** 统计页点「餐饮」扇区进入独立流水页，点其中一行进交易详情
- **WHEN** 按一次系统返回
- **THEN** 回到「餐饮 · 流水」独立页，`drillRows` 仍在、`LazyColumn` 滚动位置保留
- **WHEN** 再按一次系统返回
- **THEN** 回到统计页，周期 / 币种 / 收支维度 / 大类小类状态不变，
      MUST NOT 出现「直接回统计页」或落到明细 Tab

#### Scenario: 独立页形态与行样式

- **GIVEN** 独立流水页打开
- **WHEN** 查看壳与行
- **THEN** 无 `ModalBottomSheet`、无遮罩、无底部 4 Tab 与中央记账按钮；
      标题「{分类名} · 流水」，每行仍是原 `DrillRecordRow` 全部要素
- **AND** 收入维度下钻只列 `INCOME`，第 161 批口径零回归

---

---

### Requirement: 无分类流水在分类占比与下钻中 MUST 以 nullable 贯通

`RecordEntity.categoryId` / `rootCategoryId` SHALL 保持可空（无分类流水存 `NULL`），
MUST NOT 为了消除歧义而把无分类流水硬塞进一个默认分类。
`CategoryTotalRow.categoryId` 是非空 `Long` 投影，Room 对 `GROUP BY categoryId`
的 `NULL` 组经 `Cursor.getLong()` 兜成 `0`；该 `0` SHALL 只在
`core/CategoryRef.fromRowId()` 这**唯一边界归一化出口**被还原成 `null`，
MUST NOT 在切片 / 抵扣表 / 下钻 / UI 任何一处再出现「未分类 = 0」常量或 `?: 0L`。

DAO → ViewModel 边界 SHALL 通过 `toCategorySums()` / `toCategorySumMap()`
把全部收支、退款、成本聚合行统一转成 `Long?` 键；
`ChartSlice.id`、`ChartData.netSlices` 的 `settlements`、
`ShareSlicePolicy.incomeDeductions` 返回值 SHALL 同为 `Long?` 键，
无分类抵扣 MUST 按 `settlements[s.id]` 命中，MUST NOT 静默丢失导致合计漂移。

下钻目标 SHALL 由 `ui/stats/DrillTarget` 显式三态表达：
`None`（未打开）/ `Category(id)`（具体分类）/ `Uncategorized`（无分类）。
`StatsUiState` MUST NOT 再用一个 `drillCategoryId: Long?` 同时兼任
「未打开」与「未分类」（一字段两义）。下钻 SQL 参数 SHALL 为 `Long?`：
`drillDownRowsForCurrency` / `drillDownRowsForRootCurrency` MUST 含
`(:cid IS NULL AND r.categoryId IS NULL) OR r.categoryId = :cid` 分支
（大类侧同理），MUST NOT 用 `= 0` 查真实 `NULL` 数据；
`LIMIT :limit`、`excludeFromStats = 0`、`r.type = :typeFilter`、
`currencyCode = :currencyCode` 全部 SHALL 保持零改动。

点扇区 / 图例时 `StatsScreen.openAt()` SHALL 把 `sl.id == null` 当作合法的
「未分类」目标传入 `vm.openSliceRows`，MUST NOT 用 `val id = sl.id ?: return` 吞掉。
`reloadDrillRows()` SHALL 用穷尽 `when` 处理三态，`None` 直接返回、
`Uncategorized` 传 `null`，MUST NOT 另起一套刷新机制。

**理由**：使用者真机发现「未分类」扇区点进去是空列表，但库里确有一条无分类流水。
根因是投影层把 `NULL` 隐式兜成 `0`，而下钻 SQL 写死 `= :categoryId` 查 `0`。
把 `0` 升格成常量（哨兵方案）会让以后每个新消费方都得记得特判，
正是第 128/164/165 批「同一概念多处漏改」的腐化路径。
边界归一化 + 显式三态让编译器替我们找漏，且不碰 6 条收支聚合 SQL 敏感区。

#### Scenario: 未分类扇区能点开并列出流水

- **GIVEN** 当前币种当月有且仅有一条 `categoryId IS NULL` 的支出流水
- **WHEN** 点分类占比卡的「未分类」扇区或图例行
- **THEN** 进入独立流水页并列出该 1 条流水，MUST NOT 是空列表
- **AND** `drillTarget == DrillTarget.Uncategorized`，
      下钻 SQL 走 `IS NULL` 分支，MUST NOT 走 `= 0`

#### Scenario: 写操作刷新后仍未分类数据

- **GIVEN** 独立流水页正显示「未分类」的 1 条流水
- **WHEN** 编辑该流水保存，或下拉刷新
- **THEN** `reloadDrillRows()` 穷尽三态后仍传 `null`，流水仍在列表里
- **AND** 有分类的下钻、两套合计校验、统计数字 MUST 逐项零回归

---
