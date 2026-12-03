# Delta for reporting-ui（第 122 批）

## MODIFIED Requirements

### Requirement: 记一笔保持低摩擦（完整替换文本）

记一笔 SHALL 记忆默认账户、上次分类与上次使用时间。系统 SHALL 提供三栏 Tab
（支出 / 收入 / 转账）、**键盘上方分类 chip 入口**（第 122 批起，
首屏 MUST NOT 再有分类表单行或横向快捷栏）、内置计算器键盘、账户胶囊、
日期时间、备注与「不计入收支」开关。底部选择器 SHALL 支持点击上部空白关闭；
scrim 与内容区 SHALL 为不重叠的兄弟节点；选择器字段 SHALL 即时写入编辑状态。
标签 SHALL 与其余入口同构为底部工作表。
编辑态 MUST NOT 渲染「模板」chip。

#### Scenario: 日常记一笔

- **GIVEN** 用户点中央 `+`、金额由键盘输入、分类由历史推断预填
- **WHEN** 保存
- **THEN** 流水创建且余额联动
- **AND** 无需每次重选账户与分类
- **AND** 首屏无分类表单行

### Requirement: 两级分类快选不得增加记账摩擦（完整替换文本）

分类选择 SHALL 由「键盘上方分类 chip」打开 `CategorySelectDialog`
（第 122 批起，首屏 MUST NOT 再有横向快捷栏）。
`CategoryInference.pick()` 与自动记账文本规则 SHALL 预填分类；
未预填时使用者 SHALL 在弹层内点一级即**立即按一级记**
（`categoryId` 指向该一级自身），或点二级细分。
系统 MUST NOT 显示「就按xx记」之类的二次确认按钮，
MUST NOT 要求额外点击才能按一级保存，MUST NOT 强制用户选到二级，
MUST NOT 提供三级及以上层级。第 52 批「点一级展开二级 chips / 再点收起」的
首屏快捷栏交互随本批 UI 承载删除而作废，
ViewModel 的 `selectRoot` / `selectCategory` SHALL 保留。

#### Scenario: 分类未预填时

- **GIVEN** 分类未被历史推断预填
- **WHEN** 点分类 chip → 选一级 → 输入金额 → 保存
- **THEN** 完成记账且点选次数不超过改造前
- **AND** `categoryId = rootCategoryId = 一级 id`

### Requirement: 记一笔采用统一表单网格与有上限的快捷区（完整替换文本）

「记一笔」SHALL 保留固定 52dp 标签列与细分割线。
支出 / 收入态账户与模板 SHALL 由键盘上方 chip 直达底部 sheet；
转账态账户 SHALL 以两张首屏卡片常驻。
分类 SHALL 不再占首屏表单行（第 122 批）；
低摩擦由「历史推断预填 + 分类 chip 一步打开全量选择器」承担。
金额 SHALL 单独大字号展示。账户选择面板 SHALL 展示品牌图标与卡种。

#### Scenario: 首屏不再有分类行

- **GIVEN** 打开记一笔（支出）
- **WHEN** 查看滚动表单区
- **THEN** 无「分类」标签行、无横向快捷栏
- **AND** 金额 / 日期 / 对方 / 描述仍在原位

### Requirement: 记一笔低频项由键盘上方芯片直达（完整替换文本）

「记一笔」SHALL 在数字键盘上方提供**固定两行非等宽 chips**
（第 122 批，由单行 7 枚挤 316dp 改为两行；第 104 批 2A 的单行枚数口径作废）。
枚数 SHALL 随类型变化，行内各自按权重分配：

- **支出 新建 7 / 编辑 6**：第 1 行 账户(1.8) → 分类(1.4) → 备注(1.4)；
  第 2 行 优惠(1.1) → 分期(0.9) → 标签(0.9) → 模板(0.9)。
- **收入 新建 6 / 编辑 5**：第 1 行 账户(2.2) → 分类(1.6) → 备注(1.7)；
  第 2 行 优惠(1.3) → 标签(0.9) → 模板(0.9)。
- **转账 新建 4 / 编辑 3**：第 1 行 备注(2.0) → 手续费(1.6)；
  第 2 行 标签(0.9) → 模板(0.9)。MUST NOT 出现账户或分类 chip。

MUST NOT 再用 `weight(1f)` 等分。**360dp 窄屏空间账（两行后）**：
每行左右 padding 24dp；第 1 行 3 枚间隔 8dp → 可用约 328dp；
第 2 行 4 枚间隔 12dp → 可用约 324dp；两行各自算权重，
最窄 0.9 仍远超 40dp 点击区，MUST NOT 再出现「截成只剩备注」。
删掉首屏分类行省下的高度 SHALL 大于两行 chips 增加的高度，
数字键盘与保存按钮 MUST NOT 被挤出屏外。
每枚 SHALL 用 `heightIn(min = 40.dp)`、`RoundedCornerShape(12.dp)`、`labelMedium`；
模板 / 备注 / 优惠 / 分期 / 标签的 label 固定口径与右上角 6dp 小圆点 SHALL 不变。
**分类 chip 点一下 SHALL 直接打开 `AllCategoriesDialog`**，选中即回填关闭，
MUST NOT 新增第三层入口；其标识 SHALL 沿用中性圆 + 中文首字。
chips 两行 SHALL 位于滚动表单区之外、与键盘同属固定底部区。
各 sheet 关闭后 SHALL 保留金额 / 分类 / 账户 / 收款方 / 描述 / 保存按钮的全部状态。

#### Scenario: 两行 chips 不截字

- **GIVEN** 360dp 窄屏、账户名较长、已选分类
- **WHEN** 查看键盘上方
- **THEN** 两行各自铺满，账户 chip 与分类 chip 都不被截断
- **AND** 数字键盘与保存按钮仍在屏内

### Requirement: 分类全量选择器采用分组 chips 且不用下拉框（完整替换文本）

记一笔「分类」chip、明细筛选「分类」、Firefly 导入分类映射、
模板与周期规则表单的「分类」行 SHALL 复用同一份只读 `CategorySelectDialog`，
采用**顶部搜索 + 左侧一级分组导航 + 右侧 4 列等宽彩色图标网格**版式。
四处入口 SHALL 保持「立即选中 + 无输入框 / 无保存按钮 / 无写库路径」。
`CategorySelectDialog` 本体（`columns = 4` / `allowAll`）SHALL 零改动，
仅 `CategoryTile` 允许新增默认关闭的 `isRoot` 标志用于一级浅底加粗（第 122 批）。
彩色图标配色 MUST 走 `CategoryIconTints`，`colorHex` MUST NOT 被改写；
记一笔分类 chip 的标识 SHALL 仍是中性圆 + 中文首字。

#### Scenario: 一级可辨

- **GIVEN** 打开分类选择器且未点左侧任一分组
- **WHEN** 查看右侧网格
- **THEN** 16 个一级格全部浅底加粗
- **AND** 页面给出「浅底为一级」的一次性说明

## ADDED Requirements

### Requirement: 分类入口层级与两行 chips 的单一真相

「记一笔」MUST NOT 再渲染 `FormRow("分类")` / `CategoryStrip`；
分类 SHALL 是键盘上方第 1 行 chip；chips SHALL 固定两行。
`AllCategoriesDialog` / `CategorySelectDialog` 的只读契约 SHALL 一字不变。
`CategoryQuickCandidates` 纯 JVM 出口与 `selectRoot` / `selectCategory` SHALL 保留。
`CategoryIconGrid` 的其余 3 个调用点 SHALL 因 `isRoot` 默认 `false` 零回归。

#### Scenario: 第 52 批翻转留痕

- **GIVEN** `record-category-picker-and-root-select` change 仍活跃
- **WHEN** 查阅其 design / tasks
- **THEN** 可见第 122 批显式翻转记录
- **AND** 7.1–7.10 真机验收项按新 UI 重写

**理由**：决策依赖的前提（分类是高频操作）变了，必须写清翻转。


## ADDED Requirements（第 128 批：来源字段）

### Requirement: 编辑流水保留来源且第二排提供来源 chip

系统 SHALL 在编辑态完整回填并原样写回 `importSource` / `sourceId`，
MUST NOT 因只改分类 / 补描述而抹成 `null`。键盘上方**第二排** SHALL 新增
「来源」chip 与对应 `BottomPickerSheet`，内含来源名与交易编号两个可编辑输入框；
第一行（账户 / 分类 / 备注）SHALL 保持不变。
两者一空一非空 SHALL 拦截；两者皆有值 SHALL 预检复合唯一键，
编辑态 MUST 排除当前 `recordId`。MUST NOT 新增表字段 / Migration /
存储整段原文。

#### Scenario: 改分类后来源仍在

- **GIVEN** 一笔自动记账落库的流水
- **WHEN** 用普通「编辑流水」改分类后保存
- **THEN** 详情页「来源 · 编号」仍可见，CSV 导出仍带两列
