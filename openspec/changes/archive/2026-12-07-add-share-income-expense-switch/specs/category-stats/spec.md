# Delta for category-stats

## ADDED Requirements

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

## MODIFIED Requirements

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

---

## 第 161 批实施期勘误（v0.2.138）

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
