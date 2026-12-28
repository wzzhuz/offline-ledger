# 页面、性能与范围 Specification

> **第 148 批修订（旧文保留，不删除）**：本 spec 326 条等把月度概览 / 总结卡的
> 「总支出」「结余」定义为毛值，1408/1436 把净结余写成「收入 − 支出」
> 而支出未扣退款，543/552 要求「同时看到毛支出、已报销、净支出」却只在脚注
> 给了两数。第 148 批统一为：**统计页「总支出」大数字、结余、进度条、日均、
> 收款方/账户排行分母、趋势卡支出线与净结余线，以及明细页顶部三数与日头，
> SHALL 全部按退款净额**；口径收敛到 `engine/SettlementNet` 单一出口
> （展示支出 = `netExpense(毛, 退款)` 钳制 >= 0；结余 =
> `balance(收入, 毛, 退款) = 收入 − 毛 + 退款`，**MUST NOT** 写成
> `收入 − netExpense`，否则跨月纯退款月抹平现金净流入；趋势点位 =
> `netPoint(毛, 退款)` 不钳制）。脚注 SHALL 显示三数
> 「毛支出 X · 已退 Y · 净支出 Z」。跨月退款按发生期冲减，不回溯改写历史月份。
> 既有收支聚合 SQL、`StatRules.SQL_STAT_RELEVANT` 与分类切片钳制零改动。
> 543 条「两行」与实现「一行」的漂移也随本批改为三数一行并留痕。
> 旧结论一字未删，以本修订说明留痕。

## Purpose

定义页面结构、低摩擦交互、万级数据下的性能口径与 v1 范围边界。

---

## Requirements

### Requirement: 四 Tab 加中央记账按钮

底部导航 SHALL 为 4 个 Tab：明细 / 资产 / 统计 / 设置；
中央 SHALL 有一个 `+` 按钮触发「记一笔」。该按钮 SHALL **内嵌在底部导航栏内部**
（不悬浮于内容区之上），MUST NOT 遮挡任何列表内容。
设置 MUST NOT 作为第 5 个 Tab。

#### Scenario: 导航结构

- **GIVEN** 用户打开应用
- **WHEN** 查看底部导航
- **THEN** 恰好 4 个 Tab 与中央 `+`
- **AND** 设置从 Tab 进入，不额外占一格

#### Scenario: 列表末尾不被遮挡

- **GIVEN** 明细页滚动到最早一条流水
- **WHEN** 查看屏幕底部
- **THEN** 最后一条完整可见
- **AND** 中央 `+` 位于底栏区域内，不覆盖内容

**理由**：`FabPosition.Center` 的悬浮 FAB 会压在 `innerPadding` 之外的列表上，
使用者真机反馈「常驻会挡住内容显示」。改为底栏内嵌后仍是 4 Tab + 中央入口，
结构不变、零遮挡。

---

### Requirement: 记一笔保持低摩擦

记一笔 SHALL 记忆默认账户、上次分类与上次使用时间。系统 SHALL 提供三栏 Tab（支出 / 收入 / 转账）、**键盘上方分类 chip 入口**（第 122 批起，首屏 MUST NOT 再有分类表单行或横向快捷栏）、内置计算器键盘、账户胶囊、日期时间、备注与「不计入收支」开关。

底部选择器 SHALL 支持点击上部空白关闭，MUST NOT 要求用户按系统返回手势。
scrim 与内容区 SHALL 为不重叠的兄弟节点，MUST NOT 因点击穿透导致「点内容也关掉」。
选择器字段 SHALL 即时写入编辑状态，关闭 MUST NOT 回滚已输入内容；优惠 / 手续费
选择器 SHALL 另提供「不设置 / 清空」入口。

第 105 批 1A：**标签 MUST 与其余五个入口同构，统一为底部工作表**
（Modal Bottom Sheet，项目内称「一羽式底部 sheet」），MUST NOT 再用居中
`AlertDialog`。换壳 MUST 同时把提交时机改成即时写 state：原「点确定才提交」
与点空白关闭冲突，会把刚选的标签全丢。标签 sheet SHALL 含「完成」与
「不设置 / 清空」，勾选 / 新建 / 清空每次都即时写回编辑状态。

第 105 批：**编辑态 MUST NOT 渲染「模板」chip**。模板只是预填草稿、不关联
历史流水，编辑态那枚 chip 点了什么都不弹，是死入口。隐藏后编辑态 chips
为支出 5 枚 / 收入 4 枚 / 转账 3 枚，点击区比新建态更宽，MUST NOT 缩字号。

#### Scenario: 日常记一笔

- **GIVEN** 用户点中央 `+`、点常用分类、输入金额
- **WHEN** 保存
- **THEN** 流水创建且余额联动
- **AND** 无需每次重选账户与分类

**理由**：「随手记，时间长了没动力」是原始背景里最真实的痛点，任何新增功能都不得让这条路径变长。

---

### Requirement: 明细分页且禁止全量内存分组

明细 SHALL 使用 `Paging 3` 分页（每页 50–100 条）与按 `localDate` 范围的 SQL 过滤，MUST NOT 一次性 `getAll()` 后在 Kotlin 内按日期分组。列表 SHALL 使用 `LazyColumn` 只渲染可见项。

#### Scenario: 5 万条切月

- **GIVEN** 账本含 5 万条流水
- **WHEN** 左右切换月份
- **THEN** 首屏 < 200ms 返回
- **AND** 内存不随总记录数线性增长

**理由**：行数本身不是瓶颈，几万个对象 inflate 才是。已记录过「分页后统计用已加载数」的同类坑。

---

### Requirement: 统计一律走 SQL 聚合

月度概览、分类占比、年度趋势 SHALL 由 SQL `GROUP BY` 返回聚合结果，数据库 SHALL 只向 UI 返回十几行结果。年度趋势 SHALL 为 12 行 × 收入/支出。

#### Scenario: 打开年报

- **GIVEN** 账本含 5 年流水
- **WHEN** 切换到年度视图
- **THEN** 聚合在 300ms 内完成
- **AND** UI 收到 12 行数据而非数万条记录

**理由**：每次进统计页都全量扫描重算，是万级数据下最明显的卡顿来源。

---

### Requirement: 冗余本地日期列

流水 SHALL 冗余 `localDate`（`YYYYMMDD`）与 `yearMonth`（`YYYYMM`），按设备本地时区计算。系统 MUST NOT 在 SQL 中对 `timestamp` 做函数运算来分组。v1 默认时区 SHALL 为 `Asia/Hong_Kong`、默认币种 `HKD`。

#### Scenario: 系统时间变更

- **GIVEN** 用户更改设备时区或系统时间
- **WHEN** 查看历史月报
- **THEN** 历史流水仍归在原自然月
- **AND** 不出现日期串月

**理由**：对 `timestamp` 做函数会让索引失效；冗余列同时解决索引与时区口径两个问题。

---

### Requirement: 中文语境配色

明细金额 SHALL 用「红 = 支出 / 赤字，绿 = 收入」，或 SHALL 提供配色开关。

#### Scenario: 查看明细

- **GIVEN** 用户打开明细页
- **WHEN** 浏览列表
- **THEN** 支出为红色、收入为绿色
- **AND** 与中文记账习惯一致

**理由**：v1 写成「支出绿色、收入红色」，与中文语境习惯相反。

---

### Requirement: v1 范围收敛

v1 SHALL 只包含：4 Tab + 记一笔 + 资产与对账 + 月/年报表 + 加密 JSON 备份 + 无网络权限。模板/周期账、快捷方式与小组件、预算、退款报销、多币种、CSV、账单导入 SHALL 列入 v1.1 清单，MUST NOT 在 v1 中悄悄加入。

#### Scenario: 范围蔓延

- **GIVEN** 有人提议 v1 顺手做预算提醒
- **WHEN** 提交 change
- **THEN** 评审发现属于 v1.1 清单
- **AND** 需先显式更新 `project.md` 的「已确认不做」

**理由**：范围蔓延是个人项目烂尾的首要原因；「已确认不做」清单就是防它悄悄回来的闸门。

---

### Requirement: 性能验收基线

系统 SHALL 以一次性生成的 5 万条假数据做性能自测，在中低端机上满足：冷启动到明细首屏 < 1s、切月 < 200ms、年报聚合 < 300ms、分页滚动无掉帧。

#### Scenario: 性能自测

- **GIVEN** 灌入 5 万条测试数据
- **WHEN** 逐项测量
- **THEN** 四项指标全部达标
- **AND** 未达标项回到数据层优化而非降低口径

**理由**：10 年个人账本约 2–5 万条，不提前定基线，性能问题只会在用了几年后才暴露。

---

### Requirement: 记一笔计算器全程整数精度

记一笔金额输入 SHALL 为**纯数字键盘**（`0-9`、`.`、`⌫`、`C`），
MUST NOT 提供 `+ - × ÷ ( ) =` 等运算符或括号。
用户输入字符串 SHALL 仅经 `Cents.fromYuan` 用 `BigDecimal` 转成整数分，
MUST NOT 让 `Float` / `Double` 参与任何金额计算或存储。
引擎里的 `Calculator` 求值器 MAY 保留供其它路径使用，
但「记一笔」MUST NOT 再把表达式交给它。

#### Scenario: 只输数字

- **GIVEN** 用户打开记一笔
- **WHEN** 查看金额键盘
- **THEN** 只有数字、小数点、退格与清空键
- **AND** 输入「38.50」保存后落库 3850 分

#### Scenario: 无浮点尾差

- **GIVEN** 用户输入「0.01」
- **WHEN** 系统解析并落库
- **THEN** 金额为 1 分，全程无浮点类型

**理由**：使用者真机反馈「输入金额都不需要加减乘除括号」。最初规格书
「方便多件商品合并算账」的假设被实测推翻；金额铁律仍要在最靠近输入处生效，
只是输入形态收敛为纯数字。

---

### Requirement: 两级分类快选不得增加记账摩擦

分类选择 SHALL 由「键盘上方分类 chip」打开 `CategorySelectDialog`（第 122 批起，
首屏 MUST NOT 再有横向快捷栏）。`CategoryInference.pick()` 与自动记账文本规则
SHALL 预填分类；未预填时使用者 SHALL 在弹层内点一级即**立即按一级记**
（`categoryId` 指向该一级自身），或点二级细分。系统 MUST NOT 显示「就按xx记」之类的二次确认按钮，
MUST NOT 要求额外点击才能按一级保存，MUST NOT 强制用户选到二级，
MUST NOT 提供三级及以上层级。第 52 批「点一级展开二级 chips / 再点收起」的
首屏快捷栏交互随本批 UI 承载删除而作废，ViewModel 的 `selectRoot` / `selectCategory` 保留。

#### Scenario: 只选一级

- **GIVEN** 用户点中央 `+`、点一级「餐饮」、输入金额
- **WHEN** 直接保存
- **THEN** ≤ 3 次交互完成记账，界面不出现任何「就按一级记」确认按钮
- **AND** `categoryId = 1` 且 `rootCategoryId = 1`

#### Scenario: 选错二级后改按一级

- **GIVEN** 用户展开「餐饮」并点了「聚餐」
- **WHEN** 再点一次「餐饮」一级
- **THEN** `categoryId` 回到 1，二级栏收起，保存即按一级记账

#### Scenario: 选到二级

- **GIVEN** 用户点「餐饮」后展开二级并选「食材」
- **WHEN** 保存
- **THEN** `categoryId = 101` 且 `rootCategoryId = 1`
- **AND** 二级 chips 中最近使用项排在前面

**理由**：两级分类是使用者明确要求的能力，但「时间长了没动力」同样是原始背景，
多级分类不能把点两下变成点四下。

---

### Requirement: PagingData 独立于 UiState

明细 ViewModel SHALL 把 `PagingData` 作为独立的 `Flow` 属性，
MUST NOT 包装进 `UiState` data class。Pager 的 `Flow` SHALL 一次性创建于
ViewModel（非 Composable 重组内），SHALL 调用 `cachedIn(viewModelScope)`，
列表 SHALL 提供基于 `id` 的稳定 `itemKey`。

#### Scenario: 筛选面板开关不跳回顶部

- **GIVEN** 用户滚动到明细列表中部
- **WHEN** 打开或关闭筛选面板（只改变 UiState）
- **THEN** 列表滚动位置保持不变
- **AND** 不重新加载首屏

#### Scenario: 写操作后刷新

- **GIVEN** 用户保存一笔新流水
- **WHEN** `RecordFilter.revision` 递增
- **THEN** `flatMapLatest` 重建 Pager 并刷新列表
- **AND** 新流水出现在正确的日期分组中

**理由**：把 `PagingData` 塞进 UiState 是 Paging 3 已知反模式，
任何状态变化都会让列表弹回顶部；`revision` 比手工持有 PagingSource
引用去 `invalidate()` 少一条容易漏的路径。

---

### Requirement: 按日合计由 SQL 单独聚合

日期头显示的当日支出 / 收入 SHALL 由一条 `GROUP BY localDate` 的 SQL 返回
（每月最多 31 行），MUST NOT 用已加载的分页数据求和。

#### Scenario: 滚动不改动日期头

- **GIVEN** 某月有 300 笔流水，首屏只加载 60 条
- **WHEN** 用户向下滚动继续加载
- **THEN** 顶部各日期头的当日合计保持不变
- **AND** 数值等于该日全部流水的聚合结果

**理由**：用已加载数求和会随滚动跳变，正是 `project.md` 明确禁止的
`records.size` 类错误。

---

### Requirement: 四 Tab 骨架一次成型

系统 SHALL 保持恰好 4 个底部 Tab（明细 / 资产 / 统计 / 设置）与中央 `+` FAB。
资产页 SHALL 展示真实净资产看板、总资产 / 总负债、账户分组与对账入口；
统计页 SHALL 展示月 / 年报表（收支对比概览、分类占比环形图、月度趋势折线
与年度收支双折线），并 SHALL 支持一级 / 二级分类切换与下钻明细；
设置页 SHALL 收纳备份、安全、偏好、分类管理、健康检查与回收站。
系统 MUST NOT 因某阶段内容为空而隐藏 Tab、临时把设置移到第 5 格，
也 MUST NOT 把核对视图做成第 5 个 Tab（核对视图 SHALL 为资产页内 Dialog）。
系统 SHALL 保持 4 Tab 结构稳定，后续阶段新增内容 MUST NOT 改变导航格数。

#### Scenario: 打开资产页

- **GIVEN** 应用已记入若干流水与账户
- **WHEN** 点底部「资产」
- **THEN** 显示净资产、总资产、总负债与账户分组
- **AND** 每个账户有「详情」与「对账」入口
- **AND** 底部导航仍是 4 个 Tab

#### Scenario: 打开统计页

- **GIVEN** 应用已记入若干流水与分类
- **WHEN** 点底部「统计」
- **THEN** 显示月 / 年切换、收支概览、分类占比环形图与趋势曲线
- **AND** 可切换一级 / 二级口径并下钻到明细
- **AND** 底部导航仍是 4 个 Tab

#### Scenario: 后续阶段不改导航

- **GIVEN** 后续在设置页新增设置项
- **WHEN** 打开应用
- **THEN** 底部仍是 4 个 Tab
- **AND** 新功能收纳进已有页面，不新增导航格

**理由**：这是同一条 Requirement 的**第三次 MODIFIED**。
阶段 3 修掉资产页占位、阶段 4 修掉统计页占位，
但阶段 4 的替换文本里 Scenario 仍写「**GIVEN** 阶段 5 增加备份与应用锁设置」，
违反了本 change 自己抽象出的规则「正文与 Scenario 都不能绑定阶段号」。
本次把该 GIVEN 改成不含阶段版本号的长期表述，并补齐设置页的长期行为描述。
**这是最后一次为这条 Requirement 做 MODIFIED**——之后再无过程状态可修。

---

### Requirement: 中文语境配色落地

明细列表 SHALL 用红色显示支出、绿色显示收入，转账 SHALL 用中性色；
月度概览的结余为负时 SHALL 同样用红色。

#### Scenario: 浏览明细

- **GIVEN** 明细含一笔支出、一笔收入、一笔转账
- **WHEN** 查看金额文本
- **THEN** 支出红、收入绿、转账中性
- **AND** 与中文记账习惯一致

**理由**：v1 原稿写成「支出绿色、收入红色」与中文语境相反，
`reporting-ui` spec 已收口，本阶段落地。

### Requirement: 统计页落地月年切换与三种图表

统计页 SHALL 提供月度 / 年度 / 多年切换与周期左右切换，SHALL 展示所选周期的
总收入 / 总支出 / 结余（结余为负用红色）。月度视图 SHALL 展示当月每日支出折线，
年度视图 SHALL 展示 1–12 月收入 vs 支出双折线，并 SHALL 展示按当前币种累计推算的
资产余额趋势（MUST NOT 跨币种混算）。
**第 69 批撤回第 68 批的蓝底身份区与「分析 / 概览」双 Tab**：统计页 SHALL 以
原有白底「统计」标题 + 既有月度 / 年度 / 多年周期切换 + 币种切换为顶部，
MUST NOT 新增蓝底块、MUST NOT 新增第二组 Tab、MUST NOT 改变既有周期切换能力。
统计页 SHALL 同时提供**分类占比卡**（环形图 + 一羽式图例列表，只承载分类维度）
与**收款方 / 账户默认折叠只读卡**（两者各自独立），
分类占比卡内 SHALL 同时可见环形图与其下方图例列表，两者 SHALL 共享同一份
净支出切片数据、MUST NOT 出现两个不一致的合计。
统计页 SHALL 以「白底标题 + 周期 / 币种切换 →（警告置顶）小结卡 → 趋势卡 →
分类占比卡 → 收款方 / 账户默认折叠卡 →（年度）资产卡 → 口径说明入口」的层级组织；
每张卡 SHALL 只承载一个结论、SHALL 有清晰边界，MUST NOT 让所有区块同权重平铺、
MUST NOT 让灰色口径说明常驻两行。统计页是浏览型长报表，SHALL 允许纵向滚动。
「一级合计 = 二级合计 = 总净支出」不一致时的警告 MUST 置顶显眼，
MUST NOT 为美观收掉。既有常驻点数值、竖向引导线与横屏放大页 MUST NOT 因本批回退。

**第 125 批修订（顶部收口）**：统计页顶部 SHALL 压成 **1 行**
「统计」标题 + `◀ 周期 ▶` 时间选择器 + 当前币种灰字标签 + 右上角 ⋮。
月度 / 年度 / 多年与币种切换 SHALL 收进 ⋮ 菜单的两组菜单项（当前项带 ✓），
底部「ⓘ 统计口径与资产推算说明」入口 SHALL 一并收进该菜单，
MUST NOT 再常驻 3 行 chips / 2 行说明，MUST NOT 新增第二组 Tab。
`PeriodSwitcher` / `CurrencySwitcher` 函数名与调用点 SHALL 保留
（只把实现换成菜单内容），时间左右切换 SHALL 保留在标题行。
原有 Scenario「周期切换不被改动」改为通过 ⋮ 操作，数字按新周期刷新。

#### Scenario: 月度视图

- **GIVEN** 用户选择 2026 年 11 月
- **WHEN** 查看统计页
- **THEN** 显示该月总收入 / 总支出 / 结余、每日支出折线、分类占比卡与默认折叠的收款方 / 账户卡
- **AND** 当日无支出的日子折线值为 0 而非断线
- **AND** 环形图与下方图例列表同屏可见，二者合计一致

#### Scenario: 周期切换不被改动

- **WHEN** 操作月度 / 年度 / 多年与币种切换
- **THEN** 两行控件完整可见可点，统计数字按新周期 / 币种刷新
- **AND** 顶部没有蓝底块、没有「分析 / 概览」Tab

#### Scenario: 年度视图

- **GIVEN** 用户切到 2026 年度
- **WHEN** 查看统计页
- **THEN** 显示 1–12 月收入与支出两条折线、分类占比卡与按当前币种的资产余额趋势
- **AND** 无流水的月份两条线均为 0 而非缺月

#### Scenario: 合计不一致警告

- **GIVEN** 一级 / 二级 / 总净支出三者不一致
- **WHEN** 打开统计页
- **THEN** 置顶显示警告卡与差额

#### Scenario: 不回到互斥切换

- **WHEN** 打开统计页分类占比卡
- **THEN** 环形图与图例列表同时可见
- **AND** 不存在「看环 / 看排行」二选一的切换 chip

### Requirement: 统计聚合空值补零且只返回聚合行

统计页 SHALL 由 SQL `GROUP BY` 返回聚合结果，
月度 SHALL 最多 31 行、年度 SHALL 为 12 行 × 收入 / 支出，
MUST NOT 把记录实体加载到内存后分组，MUST NOT 用 `records.size` 求和。
缺失的日期 / 月份 SHALL 在纯 JVM 数据层补 0，MUST NOT 断线或缺月。
切月 / 切年 SHALL 只重跑对应范围的聚合查询。

#### Scenario: 5 万条账本切年

- **GIVEN** 账本含 5 万条流水
- **WHEN** 切到年度视图
- **THEN** UI 收到 12 行聚合结果而非数万条记录
- **AND** 内存不随总记录数线性增长

#### Scenario: 空月补零

- **GIVEN** 2026 年 2 月没有任何流水
- **WHEN** 查看年度双折线
- **THEN** 2 月两条线均为 0
- **AND** 1 月与 3 月的连线不跨越一个缺失点

**理由**：每次进统计页全量扫描重算是万级数据下最明显的卡顿来源；
空月断线会让曲线误读，补 0 是展示正确性而非美化。

### Requirement: 设置页收纳全部设置项且不改导航

设置页 SHALL 收纳：加密备份导出与恢复、应用锁与 PIN、最近任务防泄露、
对账尾差阈值、中文语境配色反转、默认币种与默认账户、分类管理、
模板与周期记账、预算管理、账本健康自检、回收站。
设置页 SHALL 以不超过 5 组的分组列表组织这些入口，**顺序 SHALL 为
「账本 / 数据与备份 / 偏好 / 安全 / 关于」**（按使用频率，日常账本操作优先），
点组进入各自二级页，MUST NOT 把十几个 Button 与输入框堆在一屏。
新增设置项 MUST NOT 改变 4 Tab 导航格数、MUST NOT 新增第 5 个 Tab。
配色反转 SHALL 只交换支出 / 收入语义色，MUST NOT 改变中性色与品牌色，
且 SHALL 对既有页面无需逐个改写即生效（通过可观察的语义色状态）。

#### Scenario: 反转配色

- **GIVEN** 用户开启「支出 / 收入配色反转」
- **WHEN** 查看明细与统计页
- **THEN** 支出与收入颜色互换

#### Scenario: 分组顺序

- **GIVEN** 打开设置 Tab
- **WHEN** 自上而下看四张分组卡
- **THEN** 依次为「账本」「数据与备份」「偏好」「安全」，末尾为「关于」说明

**理由**：第 15 批按使用者真机反馈调整顺序；只改代码会与本条旧文本的
「数据与备份 / 安全 / 偏好 / 账本 / 关于」相反，故按标题整块 MODIFIED。

### Requirement: 记一笔提供模板快选且两步内完成

「记一笔」SHALL 通过键盘上方「模板」chip 提供模板预填，
从打开记一笔到**完成表单预填** SHALL 不超过 2 次点击，MUST NOT 弹二次编辑。
模板语义 SHALL 为**预填草稿、不直接生成流水**（与既有 `applyTemplate()` 一致；
主 spec 旧文「点一下直接生成流水并关闭」为历史腐烂，本 change 以代码为准）。
计算器键盘交互与两级分类快选 SHALL 保持不变。

#### Scenario: 两次点击预填午餐

- **GIVEN** 用户建了「午餐」模板
- **WHEN** 点「模板」chip → 点「午餐」
- **THEN** 表单按模板预填，可继续改金额后保存，MUST NOT 自动落库

---

### Requirement: 桌面快捷方式直达记一笔且不绕过应用锁

系统 SHALL 提供静态 App Shortcut，点开 SHALL 直接进入「记一笔」
而非首页。启用应用锁时，快捷方式 SHALL 仍先展示 `AppLockScreen`，
MUST NOT 提供绕过锁的路径。快捷方式 SHALL NOT 申请任何权限。

#### Scenario: 桌面直达

- **GIVEN** 长按应用图标选择「记一笔」
- **WHEN** 启动
- **THEN** 直接显示记一笔 Dialog
- **AND** 底部导航仍是 4 个 Tab

#### Scenario: 已启用应用锁

- **GIVEN** 应用锁已开启，从桌面快捷方式启动
- **WHEN** 未解锁
- **THEN** 只显示解锁界面，不渲染任何账目
- **AND** 解锁后才进入记一笔

**理由**：低摩擦不能以牺牲「数据是你的」为代价；
快捷方式是 framework 静态能力，零依赖零权限。

---

### Requirement: 模板与规则管理收纳进设置页且不改导航

设置页 SHALL 提供「模板与周期记账」入口，点击 SHALL 进入**全屏独立页面**
（Navigation 路由），MUST NOT 是内容受限的 Dialog。
页面 SHALL 提供模板 / 周期规则两个 Tab、顶部固定「+」新增入口、模板列表与编辑视图分离；
编辑视图 SHALL 完整回填既有模板的全部字段，保存后 SHALL 回列表并刷新。
模板列表 SHALL 用惰性列表承载，MUST NOT 因条目增多把新增入口推到屏幕之外。
系统 SHALL 保持恰好 4 个底部 Tab，MUST NOT 新增导航格数，
MUST NOT 把管理界面做成第 5 个 Tab。

#### Scenario: 打开管理

- **GIVEN** 在设置页
- **WHEN** 点「模板与周期记账」
- **THEN** 进入全屏独立页面，含模板与周期规则两个 Tab、顶部固定「+」入口
- **AND** 不出现 Dialog，返回后底部仍是 4 个 Tab

#### Scenario: 大量模板下新增入口固定

- **GIVEN** 已有 20 个模板与 5 条周期规则
- **WHEN** 打开模板管理页并滚动列表
- **THEN** 顶部「+」入口始终可见，无需上滑寻找新增
- **AND** 点「+」后进入编辑视图，既有模板可编辑且字段完整回填

#### Scenario: 归档模板

- **GIVEN** 一条不再使用的模板
- **WHEN** 归档
- **THEN** 从模板 chips 消失
- **AND** 已由它生成的历史流水不受影响

**理由**：阶段 6a 原文写「Dialog SHALL 提供」「THEN 弹出 Dialog」，
第 5 批已按使用者反馈升为独立全屏页，spec 停在旧行为形成规格腐烂。
本批按标题整块替换，并把第 12 批「入口固定 / 惰性列表 / 编辑独立」一并写入长期行为。
4 Tab 结构在阶段 2 已一次成型且经三次 MODIFIED 收口，仍不变。

---

### Requirement: 明细页提供报销入口且默认剩余可报金额

明细页 SHALL 对每笔 `EXPENSE` 提供「报销」按钮，
点击后 SHALL 弹出金额输入对话框，默认值 = 原金额 − 累计已报销。
确认后 SHALL 刷新列表与月度概览。

#### Scenario: 默认金额

- **GIVEN** 100 元支出已报销 30 元
- **WHEN** 点「报销」
- **THEN** 输入框默认 70 元
- **AND** 用户可直接确认，不必手算

#### Scenario: 完成后刷新

- **GIVEN** 用户确认报销
- **WHEN** 事务提交
- **THEN** 明细列表、当日合计与月度概览同步更新
- **AND** 不出现「记了但列表没变」

**理由**：成对模型必须能看到原流水；明细页天然有这个上下文，
比在「记一笔」里再塞一个历史流水选择器少两步。

---

### Requirement: 统计页与设置页收纳预算且不改导航

统计页 SHALL 展示「已报销 / 净支出」两行与预算进度区，
设置页 SHALL 提供「预算管理」入口（列表 / 新增 / 归档）。
系统 SHALL 保持恰好 4 个底部 Tab，
MUST NOT 把预算做成第 5 个 Tab 或独立页面。

#### Scenario: 概览双口径

- **GIVEN** 当月有支出与报销
- **WHEN** 打开统计页
- **THEN** 同时看到毛支出、已报销、净支出
- **AND** 页面标注「分类占比与预算按净支出计算」

#### Scenario: 预算管理

- **GIVEN** 在设置页点「预算管理」
- **WHEN** 新增一条「餐饮 1000 元」规则
- **THEN** 统计页当月立即出现该预算进度条
- **AND** 底部仍是 4 个 Tab

**理由**：4 Tab 结构经三次 MODIFIED 收口，
新功能只能收纳进已有页面，导航零返工。

### Requirement: 资产页按币种分组且移除单一净资产总数

资产页 SHALL 按 `currencyCode` 分组展示
「资产合计 / 负债合计 / 小计」，
MUST NOT 显示把所有币种加在一起的单一「净资产」总数。
账户行 SHALL 显示其币种标签。
4 个底部 Tab 结构 MUST NOT 改动。

#### Scenario: 两币种账户

- **GIVEN** 一个 HKD 账户与一个 CNY 账户
- **WHEN** 打开资产页
- **THEN** 出现 HKD / CNY 两组小计
- **AND** 页面不出现跨币种净资产总数

#### Scenario: 导航不变

- **GIVEN** 6c-1 已落地
- **WHEN** 查看底部导航
- **THEN** 仍是明细 / 资产 / 统计 / 设置 4 个 Tab

**理由**：严格不混算的可视化落点；分组小计语义诚实，
不给一个需要汇率才能成立的虚假精确总数。

---

### Requirement: 统计页提供币种切换且不跨币种聚合

统计页 SHALL 提供币种切换，默认 SHALL 选中一个具体币种，
所有图表与合计 MUST 只统计该币种，
页面 SHALL 标注「当前币种：X · 不跨币种汇总」。
记一笔 SHALL 显示所选账户币种，
跨币种转账 SHALL 在保存时给出明确错误提示。

**第 125 批修订**：删掉常驻副标题「当前币种：X · 不跨币种汇总」。
页面 SHALL 以标题行一枚极小 `CNY` 灰字标签 + ⋮ 菜单中当前币种 ✓
标注当前币种，MUST NOT 再出现整行说明文字。
统计口径（只统计该币种、MUST NOT 跨币种混算）一字不动，
口径全文仍由 ⋮ 里「统计口径与资产推算说明」弹窗承担。

#### Scenario: 切换币种

- **GIVEN** HKD 支出 38.50 与 CNY 支出 20.00
- **WHEN** 统计页切到 HKD
- **THEN** 支出合计 38.50、分类占比与趋势只含 HKD 流水
- **AND** 页面标注当前币种

#### Scenario: 跨币种转账提示

- **GIVEN** 用户选了不同币种的两个账户做转账
- **WHEN** 点保存
- **THEN** 显示「转账双方币种必须一致」
- **AND** 不写入流水

**理由**：币种切换是「哪类支出比较多」在多币种下的前提；
默认选中具体币种可避免用户不经意看到跨币种混算结果。

### Requirement: 设置页提供 CSV 导出与账单导入入口

设置页 SHALL 在「数据与备份」区提供三个入口：「导出 CSV（核对 / 重建用）」、
「导入账单（第三方账单）」、「从 CSV 重建（本 App 导出文件）」，
分别使用 SAF `CreateDocument("text/csv")` 与 `OpenDocument`。
MUST NOT 再显示「v1 不提供 CSV 导出（明文文件）」或任何
以明文风险为前提的提示。
「导入账单」SHALL 只吃支付宝 / 微信 / 银行 / Firefly III 等第三方账单；
本 App 自有导出文件 SHALL 走「从 CSV 重建」，
投错入口 SHALL 给出明确引导且 MUST NOT 改动账本。
导入前 SHALL 展示「将写入 N 条 / 跳过 M 条重复」确认；
结果或错误 SHALL 在现有 message / error 区展示，
重建里被格式跳过的行 SHALL 在结果摘要中计数说明。
4 个底部 Tab 结构 MUST NOT 改动。

#### Scenario: 导出入口
- **GIVEN** 使用者在设置页点「导出 CSV（核对 / 重建用）」
- **WHEN** 选择保存位置
- **THEN** 写出 UTF-8 BOM 的 11 列 CSV 文件
- **AND** 页面显示导出行数

#### Scenario: 投错入口
- **GIVEN** 使用者选中本 App 自己导出的 CSV
- **WHEN** 点「导入账单（第三方账单）」
- **THEN** 提示改用「从 CSV 重建」或「从加密备份恢复」，账本不改动

#### Scenario: 旧文案消失
- **GIVEN** 6c-2 已落地
- **WHEN** 查看设置页
- **THEN** 不存在「v1 不提供 CSV 导出」「明文文件，列在 v1.1」等字样

**理由**：原先「导出文件可原样导入重建」的措辞没有区分两套格式，
导致使用者按直觉点「导入账单」被行级校验拒绝。按标题整块替换，
避免 specs 同时存在「可原样导入」与「必须分流」两套相反表述。

---

### Requirement: 明细页提供可选币种筛选且与统计页口径一致

明细页 SHALL 提供币种筛选，默认 SHALL 为「全部币种」。
选中具体币种时列表与按日合计 MUST 只含该币种，
且 SHALL 与统计页同月份同币种的支出合计一致。
`pagedFiltered` 与 `dailyTotals` SHALL 通过
`(:currencyCode IS NULL OR currencyCode = :currencyCode)` 短路实现，
null 时行为 MUST NOT 改变。

#### Scenario: 选中 HKD

- **GIVEN** 同月有 HKD 与 CNY 两类流水
- **WHEN** 明细页筛选选 HKD
- **THEN** 列表与每日合计只含 HKD
- **AND** 该月 HKD 支出合计与统计页 HKD 视图一致

#### Scenario: 默认全部币种

- **GIVEN** 用户未设置币种筛选
- **WHEN** 打开明细页
- **THEN** 行为与 6c-1 一致，显示全部币种

**理由**：6c-1 明细页仍写「全部币种（按币种筛选请到统计页）」，
两页口径不一致；可选参数短路是最小改动，
且沿用既有唯一统计口径，不新开一份 SQL。

### Requirement: 记一笔布局紧凑且首屏可见备注与收款方

「记一笔」支出 / 收入态首屏 SHALL 只呈现：类型 Tab、金额、日期时间无标签副行、
分类快捷行（带 `›` 整行可点全量选择器）、收款方与描述的**无边框内联行**，
以及固定底部区的键盘上方**单行非等宽 chips**、键盘、保存按钮。
**转账态 SHALL 例外**：分类行、收款方行与联想条隐藏，
SHALL 在日期副行之后常驻**转出 / 转入两张账户卡**，其余维持不变。
账户在支出 / 收入态 SHALL 从首屏表单行移到 chips（默认账户预填、低频）；
备注与「不计入收支」、模板、标签、优惠/手续费 MUST NOT 占首屏表单区。
收款方与描述 MUST 仍在首屏可见（描述是明细主标题来源，MUST NOT 藏进面板）。
收款方联想条 SHALL 只在输入框聚焦或有内容时出现，MUST NOT 常驻。

> **第 82 批归档修订**：编辑态旧值原本要求「chips 在 label 上显示可读摘要」，
> 与「固定短标签 + 非等宽」冲突。本批改为「角标提示有值 +
> 点开 sheet 可见并修改完整值」，标题沿用历史名称（归档匹配基准）。

#### Scenario: 旧内容不因收起丢失

- **GIVEN** 编辑一条带备注、优惠、两个标签、且不计入收支的旧流水
- **WHEN** 打开编辑态
- **THEN** 备注 / 优惠 / 标签 chips 右上角显示小圆点
- **AND** 点开对应 sheet 可查看并修改全部字段，MUST NOT 让任何旧值不可修改

#### Scenario: 转账态两张账户主字段常驻

- **GIVEN** 用户切到「转账」Tab
- **WHEN** 不做任何滚动、不点任何 chip
- **THEN** 首屏直接看到「转出账户」与「转入账户」两张卡及其当前账户名
- **AND** MUST NOT 需要先打开底部 sheet 或切换分段才能看到它们

---

### Requirement: 记一笔可用日历选择任意日期

日期控件 SHALL 提供日历选择器，用户 SHALL 能一次跳到任意年月日，
MUST NOT 只能靠前一天 / 后一天按钮逐日移动。「今天」快捷入口 SHALL 保留。
日历与 `timestamp` 的换算 SHALL 经 `LedgerClock.zoneId`，避免 UTC 午夜差一天。

#### Scenario: 补记上个月的一笔

- **GIVEN** 今天是 11 月 13 日，要补记 10 月 2 日
- **WHEN** 点日期打开日历并选 10 月 2 日
- **THEN** 该流水 `localDate = 20261002`、`yearMonth = 202610`
- **AND** 不需要点 42 次「前一天」

#### Scenario: 今天快捷

- **GIVEN** 已选到历史日期
- **WHEN** 点「今天」
- **THEN** 日期回到设备今天

**理由**：逐日移动是阶段 2 的最小实现，真机补记时体验很差。

---

### Requirement: 记一笔提供收款方与常用收款方补全

「记一笔」SHALL 在首屏提供收款方**无边框内联**自由文本输入；
系统 SHALL 从既有流水 `DISTINCT` 出常用收款方，并 SHALL 在**收款方输入框正下方**
提供一条 40dp 内联联想条：输入框为空时 SHALL 显示常用、有输入时 SHALL 改为
模糊联想，两者互斥共用同一条，点一下 SHALL 填入输入框。
联想条 SHALL 仅在输入框聚焦或有内容时出现，MUST NOT 常驻首屏、
MUST NOT 塞进 chips 弹层或「更多」面板（脱离输入上下文）。
明细行 SHALL 展示收款方。收款方 MUST NOT 建成账户、MUST NOT 引入复式分录。

#### Scenario: 输入时联想同屏可见

- **GIVEN** 账本里已有「盒马」「地铁」
- **WHEN** 点收款方输入框并输入「盒」
- **THEN** 输入框正下方立刻出现「盒马」联想条，点一下填入
- **AND** 联想条与输入框同屏，MUST NOT 需要上滑或打开任何面板

#### Scenario: 未聚焦不占空间

- **GIVEN** 刚打开记一笔、收款方输入框未聚焦且为空
- **WHEN** 查看首屏
- **THEN** 收款方行下方无联想条，MUST NOT 常驻一行 40dp 区域

## ADDED Requirements

---

### Requirement: 资产页提供账户编辑且可改期初余额与币种

资产页每个账户 SHALL 提供「编辑」入口，支持修改名称、期初余额、币种、
信用额度与是否计入净资产。改动期初余额后 SHALL 走既有事务写路径
并 SHALL 触发余额重算。预置账户 MUST 同样可编辑。

#### Scenario: 给预置账户设期初余额

- **GIVEN** 全新安装后的预置「微信零钱」余额为 0
- **WHEN** 编辑并输入期初余额 1000.00
- **THEN** 该账户余额为 100000 分
- **AND** 重算后资产页分组小计与该账户一致

#### Scenario: 改币种

- **GIVEN** 预置账户币种为 CNY
- **WHEN** 编辑改为 HKD
- **THEN** 账户标签变 HKD，历史流水币种标签不自动改

**理由**：使用者反馈「默认提供的初始账户怎么设置初始余额」——此前只有
新增账户能填期初余额，且 `updateAccountMeta` 不支持，形成功能缺口。

---

### Requirement: 设置页提供默认币种与批量统一币种

设置页 SHALL 提供「默认币种」下拉，只影响**之后新建**的账户，
MUST NOT 自动改动已有账户与流水。设置页 SHALL 另提供显式按钮
「把现有账户与流水统一改为该币种」，点击后 SHALL 在同一事务内更新
accounts / records / trash 的冗余币种标签并重算。

#### Scenario: 只改默认值不动旧数据

- **GIVEN** 账本已有 3 个 CNY 账户与若干 CNY 流水
- **WHEN** 把默认币种改为 USD
- **THEN** 设置页显示 USD
- **AND** 已有 3 个账户与流水仍是 CNY
- **AND** 之后新建账户为 USD

#### Scenario: 显式批量统一

- **GIVEN** 账本混有 CNY 与 HKD
- **WHEN** 点「统一为当前默认币种」
- **THEN** 所有账户、流水与回收站条目的币种标签一致
- **AND** 金额一分不变，余额重算后净资产不变

**理由**：使用者在中国大陆，默认币种应为人民币；但自动改已有数据会改动
正在核对的账目，必须把两种意图拆成两个显式动作。

---

### Requirement: 模板分类按收支类型过滤并按一级分组

模板与周期规则表单的分类选择器 SHALL 只显示与当前选中收支类型一致、
未归档的分类；`CategorySelectDialog` 的左侧一级导航 SHALL 表达一级分组，
二级 SHALL 经 `CategoryDisplay` 以「一级 / 二级」形式标注归属
（回填筛选 chip 的 `displayLabel` 契约一字不动）。
切换收支类型时 SHALL 清空已选分类；保存前 SHALL 校验分类类型与流水类型一致。
模板列表行 SHALL 显示该模板的分类。
**第 83 批归档修订**：原文「分类下拉」「展开分类下拉」措辞已随
`DropdownSelector` 整体下线作废，改为「整行 › 入口 + 通用选择器」；
账户选择同批改通用选择器（见 ADDED「模板与周期规则复用通用…」）。

#### Scenario: 选支出不出现收入分类

- **GIVEN** 新建模板时选中「支出」
- **WHEN** 点开分类选择器
- **THEN** 只出现餐饮 / 交通 / 购物等支出分类及其二级
- **AND** 不出现工资 / 月薪 / 奖金

#### Scenario: 二级归属清晰

- **GIVEN** 「食材」是「餐饮」的二级
- **WHEN** 查看选择器当前值与列表行
- **THEN** 显示「餐饮 / 食材」而非孤立的「└ 食材」

#### Scenario: 列表可读

- **GIVEN** 已存一个模板选了「餐饮 / 食材」
- **WHEN** 打开模板管理
- **THEN** 列表行显示名称、金额与「餐饮 / 食材」

---

### Requirement: 交易对方按流水类型显示
系统 SHALL 在支出流水显示「收款方」、收入流水显示「付款方 / 来源」，
转账流水 SHALL NOT 显示交易对方字段。交易对方 MUST 是流水级自由文本，
MUST NOT 建成账户、MUST NOT 产生复式分录。

**理由**：使用者反馈「收入那边也显示收款方不正确」「新增转账也显示收款方不合理」。

#### Scenario: 收入标签
- **GIVEN** 用户在「收入」Tab 记一笔
- **WHEN** 打开记一笔界面
- **THEN** 交易对方输入框标签为「付款方 / 来源」

#### Scenario: 转账隐藏
- **GIVEN** 用户切到「转账」Tab
- **WHEN** 打开记一笔界面
- **THEN** 交易对方输入框与联想选项均不渲染

---

### Requirement: 记账时间与明细时间
系统 SHALL 允许修改流水发生时刻（时 / 分），默认当前时刻；改日期 SHALL 保留已选时刻。
明细列表每行 SHALL 显示 `HH:mm`。

**理由**：消费完过一会再记，只有日期时核对困难。

#### Scenario: 改时刻
- **GIVEN** 用户选了昨天并把时间改为 14:30
- **WHEN** 保存流水
- **THEN** `timestamp` 对应昨天 14:30（Asia/Shanghai），`localDate` 仍为昨天

---

### Requirement: 分类候选按收支类型统一过滤
系统 SHALL 保证分类网格、模板下拉、保存校验三处共用同一类型约束：
切换收支类型 SHALL 重置为对应类型的一级分类；所选分类类型与流水类型不一致 SHALL 拒绝保存。
新记一笔的默认一级与切类型重置 SHALL 只取**启用且未归档**项，MUST NOT 落到停用扩展项上。

**理由**：使用者反馈「支出里面类型可以选择收入的分类不合理」；阶段 7 只修了模板下拉，
漏了分类网格与转账 Tab，属同源漏洞。

#### Scenario: 切类型
- **GIVEN** 用户在「收入」Tab 选了「工资」
- **WHEN** 切到「支出」Tab
- **THEN** 分类自动重置为支出一级分类，「工资」不再出现在候选中

---

### Requirement: 模板作为预填草稿
系统 SHALL 把模板定义为「预填草稿」而非固定账单：模板金额 MAY 留空；
选中模板 SHALL 把分类、账户、类型、备注、交易对方与不计入收支自动填入记一笔表单，
日期时间 SHALL 取「现在」，且所有字段 SHALL 仍可自由修改。
未填金额的模板 MUST NOT 直接生成流水。
模板管理 SHALL 提供编辑、删除（二次确认）与类型选中高亮，
记一笔中的模板 chip SHALL 显示选中态。

**理由**：使用者反馈「金额每次会变，其他才大概率不变」。原实现点模板即直接写库，
与「自动填充、空的再填、还能自由调整」的预期相反。

#### Scenario: 填充后仍可改
- **GIVEN** 存在金额留空、分类为「餐饮 / 正餐」、账户为「微信」的模板
- **WHEN** 在记一笔中选中该模板
- **THEN** 表单自动带入上述字段、金额为空、时间为现在，用户输入金额并改时间后保存成功
- **AND** 该模板本身不被修改

#### Scenario: 草稿不产生 0 元流水
- **GIVEN** 金额留空的模板
- **WHEN** 任何写路径尝试由它直接生成流水
- **THEN** 系统拒绝生成，且不写入任何 0 元记录

---

### Requirement: 明细页极简网格与中性分类标识
明细列表 SHALL 使用固定四列网格（时间 / 分类·对方 / 账户 / 金额），
统一行高与细分割线，MUST NOT 用卡片堆叠与阴影；分类标识 SHALL 为中性单色圆加中文首字，
MUST NOT 按分类 `colorHex` 上色。单行的编辑、报销、删除 SHALL 收进点击后的动作菜单，
MUST NOT 作为行内按钮破坏网格对齐。

**理由**：使用者在 6.73 寸屏上反馈「交易记录页面空、第一眼不整齐；图标 6~7 种颜色不清晰」。
「空」与「乱」是同一问题：信息层级没立起来，解法是降噪 + 定网格，不是把空白塞满。

#### Scenario: 四列对齐
- **GIVEN** 明细页有若干条不同分类、不同账户的流水
- **WHEN** 打开明细页
- **THEN** 每行时间、分类、账户、金额分别落在固定列，金额右对齐，分类标识均为同一中性色
- **AND** 行内没有报销或删除按钮

#### Scenario: 行操作仍可达
- **GIVEN** 一条支出流水
- **WHEN** 点击该行
- **THEN** 出现编辑 / 报销 / 删除 / 取消动作菜单，选择后各走原有事务路径

---

### Requirement: 图表点数值常驻显示
年度与多年趋势在竖屏 MUST 用简化值（万 / k）常驻标注关键点（峰值、末点、选中点），
奇偶上下交错避免重叠；MUST NOT 12 个点全量常驻完整金额，MUST NOT 画 12 根虚线；
点按 MUST 出现图下随选更新的文字汇总与**一条**瞬时竖向引导线，MUST NOT 用
AlertDialog 遮挡图表；横屏放大页的完整数值表 MUST 保留；跨币种混算仍 MUST NOT。

#### Scenario: 年度竖屏读数值
- **WHEN** 统计页切到年度、竖屏查看趋势卡
- **THEN** 峰值 / 末点 / 选中点显示简化值且上下错开，互不重叠

#### Scenario: 点按某月
- **WHEN** 使用者点趋势图某个月的数据点
- **THEN** 该点出现一条竖向虚线，图下显示该月收入 / 支出 / 净结余，可清除选中

### Requirement: 分类管理与回收站为独立页面
分类管理与回收站 SHALL 为全屏独立页面（Navigation 路由），MUST NOT 是内容受限的小弹窗；
设置页 SHALL 重排为不超过 5 组的分组列表，点组进入各自二级页；
进入二级页时底栏 SHALL 隐藏，4 Tab 主路由结构 SHALL 不变。

**理由**：使用者反馈「设置页分类管理是一个小弹窗，显示内容有限；回收站也是一样；
设置页挺杂乱」。设置项按组进二级页才是解杂，把设置项搬进汉堡抽屉只是形似。

#### Scenario: 分类管理全屏
- **GIVEN** 16 个一级分类与 98 个二级分类
- **WHEN** 从设置页进入分类管理
- **THEN** 全屏可滚动展示全部一级与二级，搜索、排序、改名、删除、归档恢复均可用

#### Scenario: 二级页隐藏底栏
- **GIVEN** 用户在「偏好」二级页
- **WHEN** 查看屏幕
- **THEN** 底部 4 Tab 不显示，顶部有返回入口；返回后 4 Tab 恢复

---

### Requirement: 记一笔采用统一表单网格与有上限的快捷区

「记一笔」SHALL 保留固定 52dp 标签列与细分割线，同区域 MUST NOT 混用
带框输入框、无边界文本按钮与芯片作为顶层块。**支出 / 收入态**账户与模板
SHALL 不再作为首屏表单按钮或平铺快捷 chips 存在，统一由键盘上方 chip
直达底部 sheet；**转账态**账户 SHALL 以两张首屏卡片常驻，MUST NOT 再进 chips。
分类 SHALL 不再占首屏表单行（第 122 批，理由见 `category-stats` 第 122 批 Requirement）；
低摩擦由「历史推断预填 + 分类 chip 一步打开全量选择器」承担。金额 SHALL 单独大字号展示。
账户选择面板 SHALL 按「账户选择面板展示品牌图标与卡种」呈现，
MUST NOT 再是纯文字列表。
「最近收款方 / 常用账户各最多 4 个」「模板每行 3 个两行铺开」的
快捷区上限条款随第 80 批作废。

#### Scenario: 账户 chip 显示默认账户（收支态）

- **GIVEN** 默认账户为「工商银行 (1122)」且为信用卡
- **WHEN** 打开记一笔（支出）
- **THEN** 账户 chip 完整显示该账户名，点开两列弹层同名卡由「尾号 xxxx」区分
- **AND** 首屏表单区 MUST NOT 再出现「账户」行
- **AND**（第 84 批）弹层顶部 MUST NOT 出现搜索框、叉号按钮或并排分段 chip

## ADDED Requirements

---

---

### Requirement: 默认账户是记一笔与模板的账户兜底

偏好 SHALL 允许设置一个默认账户（存账户 id，不进 Room、不进备份，可清除）。
打开记一笔时 SHALL 优先预填该账户；模板未指定账户时，生成的流水 SHALL
用默认账户（未设则取第一个未归档账户）兜底，MUST NOT 产生无账户流水。

#### Scenario: 模板账户留空
- **GIVEN** 偏好里默认账户为「招行储蓄卡」，模板未填转出账户
- **WHEN** 用该模板记一笔并保存
- **THEN** 流水挂在「招行储蓄卡」上，余额按既有事务联动并重算
- **AND** 年度收入 / 分类支出口径不受影响

**理由**：模板是预填草稿，账户不该必填；但流水必须挂账户，否则资产数额失真。
默认账户同时省掉一次点选，与竞品的「默认流水账户」做法一致。

---

### Requirement: 记一笔低频项收起且输入框不撑高边框

**第 80 批归档修订**：低频项不再统一收进「更多」面板，改为各自 chip 直达。
模板、账户、标签、优惠/手续费、备注 +「不计入收支」SHALL 由键盘上方 chips
各自直接打开底部 sheet，MUST NOT 出现「更多 ›」入口或 `MorePanel` 容器，
MUST NOT 出现两个及以上并列折叠入口。每个 chip SHALL 在编辑态有值时显示
可读摘要。**第 84 批口径精确化**：本条约束的「sheet」特指
`BottomPickerSheet`（备注 / 优惠 / 标签 / 模板快选），它们 SHALL 继续用
`Dialog` + 底部对齐 `Surface` 实现，MUST NOT 引入
`ExperimentalMaterial3Api` 的 `ModalBottomSheet`；
**账户选择器不在此禁令范围内**，按第 84 批 ADDED「账户选择器采用原生底部弹层…」
走 `ModalBottomSheet`。T12 是记一笔低频项 sheet 的**局部惯例**，
MUST NOT 被误读成全仓禁令（统计页 `StatsDrillSheet` 自第 69 批起已用
`ModalBottomSheet`，且已写进 `category-stats` 主 spec）。
文本输入 SHALL 用 placeholder 而非浮动 label。
日期与时间 MUST 仍为紧随金额后的无标签可点副行（不算低频项）。

#### Scenario: 去掉中间层

- **GIVEN** 新建一笔流水
- **WHEN** 想添加优惠
- **THEN** 直接点「优惠」chip 即得输入 sheet，MUST NOT 先点「更多 ›」
- **AND** 首屏不再出现「▸ 添加优惠」与「更多（备注 · 不计入收支）」两行

#### Scenario: 编辑态 chip 带旧值

- **GIVEN** 编辑一条备注「同事聚餐 AA」、优惠 5 元、两个标签的旧流水
- **WHEN** 查看键盘上方 chips
- **THEN** 备注 / 优惠 / 标签三枚 chip 各自显示摘要，MUST NOT 显示成空白「备注 / 优惠 / 标签」而让人以为旧值丢失


---

### Requirement: 记一笔输入框紧凑且支持一键清空

交易对方、描述、备注**三个**输入框的 placeholder SHALL 与输入文字、
表单标签统一为 `bodyMedium`，SHALL NOT 使用 placeholder 默认的 `bodyLarge`。
输入框 SHALL NOT 设置固定 `height` 或 `contentPadding`：
SHALL 用 `Modifier.heightIn(min = 40.dp)` 覆盖官方
`OutlinedTextFieldDefaults.MinHeight = 56.dp` 这个无条件下限。
三个输入框 SHALL 共用同一个 `ClearFieldIcon` 出口（36dp 容器 + 18dp Icon），
在**有内容时**显示尾部清空图标，点击 SHALL 立即清空内容；
空内容时 SHALL NOT 显示清空图标；图标 SHALL NOT 把输入框撑到 48dp。
选中态 SHALL 用 chip 的填充底色表达，SHALL NOT 用 `● ` 等文字前缀。

描述与备注两个自由文本输入框 SHALL 支持多行：`singleLine = false`、
`minLines = 1`、`maxLines` 分别为 **3**（描述）与 **6**（备注），
长文本 SHALL 自动换行、可输入换行，超出可见行数后输入框内部滚动；
MUST NOT 设固定 `height`、MUST NOT 换 `BasicTextField`、
MUST NOT 用 `keyboardOptions` 拦掉输入法回车。
交易对方输入框 SHALL 保持单行不变。
两处 SHALL 通过 `supportingText` 常显字符计数并按
「自由文本多行输入的长度上限与计数」条截断与警示。

> **第 81 批归档修订**：本条原文后半段描述「『更多』展开区把备注与不计入
> 开关放在同一 `FormRow`」「『更多』入口带 ⌄/⌃ 展开指示器」「账户 › 整行点击」，
> 均为第 77 批之前形态。第 80 批撤掉「更多」层时漏改本条，造成主 spec
> 同时存在两条相反要求；本批整块删除过期段落，并把描述纳入覆盖范围。
>
> **第 84 批归档修订**：账户选择器的搜索框按使用者「账户没那么多」反馈整体下线，
> 故覆盖范围由四个输入框收为三个，删除「账户搜索 SHALL 支持按账户名筛选」
> 与四处 Scenario。同名卡改由 `accountSecondaryLabel` 的「尾号 xxxx」显示区分
> （见「筛选与统计的账户显示名与全站一致」），MUST NOT 因删搜索连带删掉 `cardLast4`。
>
> **第 200 批修订**：描述与备注由单行改多行并引入常显计数；四条紧凑护栏
> （`bodyMedium` / `heightIn(min = 40.dp)` / `ClearFieldIcon` / 无固定 `height`、
> `contentPadding`）一字未放宽，`supportingText` 占用的高度是 M3 为 supporting text
> 预留的字段间最小 20dp 空间。

#### Scenario: 三处处处可一键清空

- **GIVEN** 交易对方、描述、备注三处均已输入内容
- **WHEN** 分别点各自尾部清空图标
- **THEN** 对应内容立即为空且图标消失，无需用输入法逐字删除
- **AND** 三处 placeholder 完整显示、同为 `bodyMedium`、空态实际高度约 44dp

#### Scenario: 空内容不留白

- **GIVEN** 描述输入框为空
- **WHEN** 查看该行
- **THEN** 不显示清空图标，占位文字完整可见、下半部分不被裁切
- **AND** `supportingText` 显示 `0/200`，描述框仍是一行紧凑高度

#### Scenario: 长文本自动换行与多行输入

- **GIVEN** 在备注 sheet 输入一段不带换行的长文本，再插入一个换行
- **WHEN** 查看输入框
- **THEN** 文本按宽度自动换行、换行符产生新行，输入框随内容增高但不超过 6 行，超出后内部滚动
- **AND** 描述框同样自动换行但不超过 3 行，`ClearFieldIcon` 仍「有内容才出现」，chips 栏与收款方联想条仍同屏可达

## ADDED Requirements

---

---

### Requirement: 模板快捷区两行铺开且不横向滚动

**第 80 批归档修订**：标题沿用历史名称，实际形态已改为 chip 直达。
常用模板 SHALL 收敛为键盘上方「模板」chip + 一羽式底部 sheet，
sheet SHALL 一行一条给出名称、备注与预填金额，MUST NOT 再以每行 3 个、
两行等宽铺开，MUST NOT 经过「更多」层，MUST NOT 用居中 `AlertDialog` 纯文字列表。
点一项 SHALL 预填草稿并关闭 sheet，MUST NOT 自动落库。

#### Scenario: 两个模板两次点击完成预填

- **GIVEN** 用户有「午餐」「早餐」两个模板
- **WHEN** 点「模板」chip，再点「午餐」
- **THEN** 表单按模板预填、sheet 关闭，可继续改金额后保存
- **AND** 全过程 2 次点击，MUST NOT 出现「更多 › → 模板 › → 全部模板」三层

---

### Requirement: 记一笔各表单行高度量级一致

各表单行内容高度 SHALL 落在 **32–44dp** 区间。收款方与描述的
`OutlinedTextField` SHALL 把 `colors` 的 border 与 container 设为
`Color.Transparent`，MUST NOT 保留整圈描边；MUST NOT 改用 `BasicTextField`
或 filled 变体。一键清空图标、placeholder、`heightIn(min = 40.dp)` 与
`bodyMedium` 字号 SHALL 保持不变。一键清空图标 SHALL 用 36dp 容器 +
18dp Icon，MUST NOT 用默认 48dp 的 `IconButton` 把输入行撑高。
键盘上方 chips 与收款方联想条的每一个可点项 SHALL 用
`heightIn(min = 40.dp)` 容器承载，字号 SHALL NOT 低于 `labelMedium`；
**chips 改非等宽 `weight(...)` 后，最窄项 MUST NOT 低于 40dp 点击区，
右上角 6dp 角标 MUST NOT 成为独立点击目标或缩小可点区域。**

#### Scenario: 窄项仍一次点中

- **GIVEN** 记一笔首屏，模板 / 标签两枚窄 chip 约 41dp 宽
- **WHEN** 点其中任一枚
- **THEN** 一次点击即打开对应 sheet，SHALL NOT 误触相邻 chip 或点不中
- **AND** 可点区不低于 40dp、字号为 `labelMedium`

---

### Requirement: 筛选面板统一网格与紧凑输入框

筛选面板 SHALL 用统一的「固定 52dp 标签列 + 值 + 指示器」**单一行壳**组织全部维度，
同区域 MUST NOT 混用 filled 与 outlined 输入框；文本输入 SHALL 为**无外框输入**放进同一行壳，
行内容高度 SHALL 落在同一量级，可点区域 SHALL ≥ 40dp。选项数量较多的维度
（账户 / 一级 / 二级分类 / 标签）SHALL 通过整行点击打开既有的带搜索全量单选弹层或专用浮层，
MUST NOT 用横向滚动或多列纵向排列把面板高度做成随选项数增长。
输入 SHALL 用 `placeholder` 而非浮动 `label`，placeholder 与输入文字 SHALL 同字号；
行壳高度 SHALL 用 `heightIn(min = 40.dp)` 调整，MUST NOT 用固定 `height` 导致占位文字被裁切，
MUST NOT 用 `BasicTextField + DecorationBox` 自绘紧凑输入框，
MUST NOT 给 `String` 版 `OutlinedTextField` 加 `contentPadding` 命名参数；
焦点可见性 SHALL 由行壳底线转语义色承担，清空 SHALL 复用既有 `clearIcon`。
日期条件 SHALL 通过日期选择器点选，MUST NOT 要求用户手工输入 `YYYYMMDD`；
日期读写 SHALL 用 UTC 锚点往返，MUST NOT 因设备时区串一天。

#### Scenario: 维度一屏可见
- **GIVEN** 6.73 寸竖屏、账户 10 个以上、二级分类 20 个
- **WHEN** 打开筛选面板
- **THEN** 全部维度一屏可见、无需上滑
- **AND** 各维度左边界对齐、行高量级一致、输入框与选择行无大小落差

#### Scenario: 输入框聚焦
- **GIVEN** 用户点击金额区间 / 备注 / 交易对方输入区
- **WHEN** 进入编辑态
- **THEN** 无外框撑高、placeholder 完整不裁切、行壳底线随焦点转语义色
- **AND** 字号与网格内其他文字一致、清空图标可用

#### Scenario: 长名称与日期
- **GIVEN** 账户名为「XX银行0101」且用户要选 2026-11-16
- **WHEN** 打开账户单选弹层与日期选择器
- **THEN** 账户名完整显示、日期选中后写入的 `localDate` 与显示日期是同一天

#### Scenario: 筛选值回填
- **GIVEN** 用户已设置金额区间 20–100 元
- **WHEN** 关闭面板后再次打开并点「应用」
- **THEN** 两个输入区仍显示 20.00 / 100.00
- **AND** 金额条件不被静默清空

**理由**：第 11 批已把「固定 `height` 裁字 / 浮动 label 撑高 / 横滚 / 多列纵排」
一次性收口，但当时 `CompactField` 仍是 `OutlinedTextField`（默认 56dp 带外框），
与 40dp 纯行形成「输入框很大、账户 / 分类 / 标签选择又比较小」的残留落差，
且边框与行细线叠加。本批按使用者确认的「输入去边框 + 统一行壳」改写完整文本，
沿用已验证的 `heightIn(min)` / placeholder-only / UTC 锚点口径，
不重试 §3 T1/T3 已证伪路径（第 137 批「复用已验证的 API 形状」）。

---

### Requirement: 交易对方筛选提供输入联想

筛选面板 SHALL 提供「交易对方」条件，输入时 SHALL 从全部历史交易对方做模糊匹配并列出可选项，
MUST NOT 只列最近若干条。联想列表 SHALL 仅在输入非空时展开、每项可点区 SHALL ≥ 40dp，
空输入时 MUST NOT 占用面板高度。历史交易对方 SHALL 由一条纯只读 `DISTINCT` 查询提供，
MUST NOT 为此新增表、新增字段或把对方建成账户。
清晰筛选（含角标计数）SHALL 把交易对方计入条件数，清空筛选 SHALL 一并清除。

#### Scenario: 输入联想

- **GIVEN** 历史里有「便利蜂」「全家便利店」「好邻居」
- **WHEN** 输入「便利」
- **THEN** 列出「便利蜂」与「全家便利店」可点选
- **AND** 选中后与其他已设条件叠加生效

#### Scenario: 空输入不占高度

- **GIVEN** 用户未输入交易对方
- **WHEN** 打开筛选面板
- **THEN** 不显示历史对方列表
- **AND** 面板仍一屏可见

**理由**：交易对方是核对时最直接的定位维度；只列最近几条会漏掉较早但常用的商户。
联想复用阶段 8 已验证的 `DISTINCT` 思路，纯本地、零网络行为、零表结构变更；
把它与备注全文并列而非替代，保证两条定位路径都在。

### Requirement: 管理类页面入口固定且列表与编辑分离

分类管理、模板与周期记账、预算管理、回收站这四个管理类页面 SHALL 采用
「**顶部固定新增入口 + 惰性列表 + 编辑独立视图**」结构：
新增 / 编辑入口 SHALL 固定在 TopBar 或列表顶部，MUST NOT 因列表条目增多而下移；
列表 SHALL 用 `LazyColumn` 一类惰性容器承载，MUST NOT 全量 compose；
列表行 MUST NOT 用多个 48dp `TextButton` 横排撑高，行操作 SHALL 收进紧凑菜单；
编辑视图 SHALL 与列表状态分离，编辑既有项 SHALL 完整回填。
回收站每行 SHALL 保留时间、交易对方、分类、账户与备注信息，
MUST NOT 为压缩高度删除这些字段；右侧操作 SHALL 横排紧凑排布。
全仓选中态 SHALL 用 `FilterChip` / `selected` 容器底色表达，
MUST NOT 用 `● ` 文字前缀；管理类页面的输入框 SHALL 用 `placeholder` 而非浮动 `label`，
高度 SHALL 用 `heightIn(min)` 调整，MUST NOT 用固定 `height` 裁切占位文字。

**全站列表分割规范（第 15 批）**：明细、分类、资产、模板、预算、回收站这六类列表
SHALL 共用 `ui/components/LedgerUiParts.kt` 的 `ListDivider()` 单一来源，
1dp / `Neutral.copy(alpha = 0.10f)` / 距屏幕 16dp，MUST NOT 各页各画一遍 Box。
行高 SHALL 按信息量分档（明细 60dp / 资产 56dp / 管理页 44dp），
MUST NOT 一刀切；可点区 MUST ≥40dp。资产页账户行 SHALL 与明细页同为纯行，
MUST NOT 用 `Card` 底色 / 阴影或 1dp 间距表达边界（第 16 批修正：第 15 批只
补了分割线、没拆 Card，卡片内边距仍把内容往里收一圈，视觉量级小于明细页）。

**全站排序交互统一（第 20 批整块修订）**：分类一级、资产账户、模板 SHALL 共用
`sh.calvin.reorderable:reorderable:3.1.0`（Apache-2.0、纯 UI 库、无运行时网络行为）
与 `ui/components/ReorderListSupport.kt`；资产页 SHALL 改 `LazyColumn`，
MUST NOT 用 `Column + verticalScroll`。库 SHALL 负责拖动中 `animateItem()` 让位补间、
长按窗口、pointer pass、边缘按距离变速自动滚动；业务层 SHALL 只在 `onMove` 改内存
顺序、松手一次性落库。
**范围限定（归档补注）**：本段约束**列表页就地拖动**；独立排序页
SHALL 按「独立分类排序页与临时顺序」与「全部账户排序独立页」执行
`draftOrder` 临时顺序 + 保存 / 放弃，MUST NOT 在该页松手即落库。

**本批整块修订（替换第 16 / 20 批 `WrapRow` 自适应 chips 表述）**：
分类列表页二级 SHALL 为固定列数等宽图标网格（默认 5 列、窄屏 4 列，
`Row + weight(1f)`、固定格高、均匀 gutter、长名单行 ellipsis，
末格为「添加子类」），MUST NOT 再用按文本宽度收缩的自适应 chips，
MUST NOT 把「（停用）」拼进名称，MUST NOT 让短名行的剩余留白碎在行尾，
MUST NOT 用 `LazyVerticalGrid` 嵌进 `LazyColumn.item {}` 造成同方向嵌套滚动，
MUST NOT 用 `@OptIn(ExperimentalLayoutApi)` 的 `FlowRow`（T12），
MUST NOT 用 `Card` 底色 / 阴影表达格子边界。
分类排序页 SHALL 为两态互斥：一级态二级区折叠不渲染、
二级态白卡内为 5 列等宽图标网格，两级 SHALL 各用一套
`rememberReorderableLazyGridState`（库原生支持 Grid）、互不干涉；
列表页仍 SHALL 为等宽图标网格。排序页一级 / 二级 SHALL **整格直接拖动**，
MUST NOT 再画三道横线小手柄；二级态长按任意一级格 SHALL 自动收起二级区，
MUST NOT 设「收起，排一级」按钮；末行不足 5 列 SHALL 补 `weight(1f)` 空占位保持列对齐；
二级区 SHALL 以明显不同的浅色底标注，MUST NOT 再用小字重复拖动提示。
上移 / 下移 SHALL 在列表页二级操作弹层保留为无障碍兜底
（TalkBack 无法执行拖动手势），MUST NOT 作为主入口。
分类管理新增的排序页与分类选择页 SHALL 仍为全屏独立页（Navigation 路由），
MUST NOT 做成内容受限的小弹窗，MUST NOT 新增第 5 个底部 Tab；
排序页的 `draftOrder` 临时顺序 SHALL 与已落库 `sortOrder` 分离，
放弃 MUST NOT 写库，保存 SHALL 一次性全量写回且 MUST NOT 丢项。
分类列表页一级 SHALL 保持竖排 `LazyColumn`，MUST NOT 把 15 个一级横排塞进一屏；
底部胶囊入口与大 `+` FAB SHALL 在列表滚动时保持可见。

依赖取舍按 2026-11-17 使用者澄清：判断标准是「是否默认回传厂商且用户不可控」，
不是「依赖数量」；仍 MUST 记录坐标、许可证与传递依赖审计，仍 MUST NOT 引入
广告 / 埋点 / 崩溃上报 / 远程配置 SDK。零表结构变更。

#### Scenario: 分类增多不推走入口

- **GIVEN** 系统有 16 个一级分类与 98 个二级分类
- **WHEN** 打开分类管理页并滚动列表
- **THEN** 新增入口与大 `+` FAB 仍固定可见

#### Scenario: 六页分割线一致

- **GIVEN** 依次打开明细、分类、资产、模板、预算、回收站
- **WHEN** 查看相邻两行之间
- **THEN** 均为同一颜色 / 厚度 / 16dp 内缩的细线，无卡片贴片或无线留白

#### Scenario: 等宽网格不留碎白
- **GIVEN** 「居住」下有 11 个二级，含 7 字长名与停用项
- **WHEN** 展开「居住」
- **THEN** 二级呈 5 列等宽格、gutter 均匀、行尾无大片碎留白
- **AND** 长名单行省略、停用为小角标、末格为「添加子类」

#### Scenario: 排序页放弃不落库
- **GIVEN** 在排序页拖动过一级与二级但未保存
- **WHEN** 按返回并选择放弃
- **THEN** 库内 `sortOrder` 零变化，重进列表页顺序不变
- **AND** 底部 4 Tab 结构与进入前一致

**理由**：第 15 批把「统一网格」从「左边界 + 行高量级」补完第三半——
行与行之间的边界也要单一来源；第 12 批只同步了容器骨架，没同步分割写法。
使用者 2026-11-23 用真机对照图纠正了「等宽图标网格必然留白大」的外推：
留白来自 `WrapRow` 按文本收缩 + 行尾余量 + 停用后缀拼进名称，
不是固定列数网格本身。本批按标题整块替换，
MUST NOT 只追加 ADDED 而让两条相反要求并存（活文档 §5）。

---

### Requirement: 洞察总结卡给出可解释的均值与笔数

统计页 SHALL 在总结卡显示所选周期的总计大数字、收入 / 支出 / 结余、流水笔数，
以及日均（月度）或月均（年度）；点击均值 SHALL 显示
「总额 ÷ 周期天数 / 月数 = 均值」的计算过程。
笔数与均值 MUST 由 SQL 聚合或纯 JVM 整数运算得出，MUST NOT 加载流水实体后计数。
所选周期无流水时 SHALL 显示空状态与「切月 / 切视图」引导，
MUST NOT 清空用户已设的币种与视图条件。

**第 125 批修订（层级与符号）**：总结卡 SHALL 删掉首行
「period · 币种」小字（与顶部重复），并重排为
「小标题 → 大数字 → 收入 / 结余两格等宽 → 进度条 → 细分隔线 → 脚注区」。
全卡字号 SHALL 只剩 3 级：`AmountDisplay` / `AmountRow` / `bodySmall`，
脚注区（均值、怎么算、已报销·净支出、预算标题与预算项）SHALL 统一
`bodySmall` 中性灰，MUST NOT 再让 labelMedium / bodyMedium / labelSmall
与金额穿插。总支出大数字 SHALL 带 `-`、收入 SHALL 带 `+`，
结余为净额不加前缀；`AmountMask.hidden` 遮蔽态 SHALL 原样显示 `****`，
MUST NOT 因拼符号泄密。均值「怎么算」弹窗与预算进度条 SHALL 全部保留。

#### Scenario: 均值可解释

- **GIVEN** 某月支出总计 3100.00 元、共 12 笔、该月 31 天
- **WHEN** 点总结卡的「日均」
- **THEN** 弹出「3100.00 ÷ 31 = 100.00」的计算过程
- **AND** 分母为自然月天数，不按有流水的天数折算

#### Scenario: 空周期

- **GIVEN** 所选月份没有任何流水
- **WHEN** 打开统计页
- **THEN** 显示空状态与切到收入 / 换个月份的引导
- **AND** 当前选中币种与视图不被重置

**理由**：BeeCount 的 `BeeAnalyticsSummary` / `BeeEmptyState` 把聚合数据翻译成结论，
且让分母可解释；这比增加图表数量更能回答「这个月花得怎么样」。

---

### Requirement: 预算进度收进总结卡且不新增控件

预算进度 SHALL 收进总结卡底部（显示「已用 / 限额 / 剩余或超支」与自绘进度条），
MUST NOT 作为独立卡片再占一屏区块；消耗 MUST 继续走 SQL 聚合、单月计算，
MUST NOT 在年度视图把 12 个月累加去比「每月限额」。

#### Scenario: 预算超支

- **GIVEN** 餐饮月预算 1000 元、当月净支出 1200 元
- **WHEN** 查看总结卡
- **THEN** 进度条标红并显示超支 200 元
- **AND** 消耗来自按当前月与当前币种的 SQL 聚合

**理由**：第 13 批把预算从「中段独立卡」收进大卡，保持总结卡自洽，不改变既有口径；
第 14 批统计页改为允许滚动，此约束的理由不再是「省一屏区块」，而是避免同一结论散落两处。

### Requirement: Firefly III 迁移二级页

设置 → 数据与备份 SHALL 提供「导入 Firefly III 导出（CSV）」入口，
点击 SHALL 进入独立二级页（不改变 4 Tab 骨架）。
该页 SHALL 通过 `OpenDocument` 由使用者选择文件，MUST NOT 申请存储或网络权限。
页面 SHALL 在选文件前用中文说明支持的字段、四类交易的落法、
拆分交易与外币处理、以及不会导入的附属对象。
解析后 SHALL 显示映射预览（账户与分类逐项可改）与汇总报告，
SHALL 提供「覆盖已有账户的期初余额」开关且默认关闭，
确认写入前 SHALL 二次确认。
结果 SHALL 报告写入 / 跳过 / 新建账户 / 新建分类 / 期初应用 / 期初跳过六个数，
并附耗时与文件总行数；失败 SHALL 明示「已整体回滚，账本未改动」且同样显示结果视图。
结果状态 MUST 原子更新，MUST NOT 被并行 reload 覆盖回运行中态。

#### Scenario: 选文件前看得懂

- **GIVEN** 使用者第一次进入迁移页
- **WHEN** 尚未选择文件
- **THEN** 能看到中文逐字段说明与「不会导入」清单
- **AND** 页面不显示任何网络或权限请求

#### Scenario: 确认前可改映射

- **GIVEN** 解析出 21 个待映射账户
- **WHEN** 使用者把某账户从「新建」改成映射到已有账户
- **THEN** 该行显示映射目标且确认前账本零变化

---

### Requirement: 统计图表可辨与趋势粒度

分类占比图的扇区与图例 SHALL 使用按分类 id 稳定分配的低饱和同色系色板，
MUST NOT 直接读自动生成分类恒为 `#888888` 的 `colorHex`，
MUST NOT 恢复高饱和 6~7 色或把颜色交回使用者配置。
横屏全屏趋势页 SHALL 处理系统栏 insets，标题行 MUST NOT 与状态栏时间 / 电量重叠。
趋势卡 SHALL 提供「收入 − 支出」净结余线（允许负值、0 线居中、仅当前币种），
SHALL 提供「近 5 年」多年周期；点某年数据点 SHALL 下钻回该年的年度视图。
净结余与多年视图 MUST NOT 跨币种混算，MUST NOT 新增统计口径出口。

**第 125 批修订（趋势卡）**：趋势卡标题 SHALL 简化为「趋势」，
`⛶ 横屏放大` SHALL 上移到标题行右侧与标题同行，
MUST NOT 再孤零零放在卡片最底。
**第 126 批翻转**：4 枚趋势指标 chip SHALL 与「趋势」标题、⛶ **同一行**，
SHALL 以 `Modifier.weight(1f)` 均分宽度、label 用 `labelSmall` 且 `maxLines = 1`；
⛶ SHALL 收成 36dp 纯图标并保留 `contentDescription = "横屏放大"`，
MUST NOT 再独占第二行。第 125 批「4 枚 × ~56dp 加标题必截字」的结论
只在「chip 自然宽度 + ⛶ 带文字按钮」前提下成立，前提改变后解禁；
`iconOnly` 默认 false，资产卡的文字按钮 SHALL 保持原样。
**第 127 批修订（形态轻量化）**：4 枚指标 SHALL 使用**轻量文字 tab**
（纯文字 + 极浅主色圆角底 + 无边框），MUST NOT 使用 M3 `FilterChip`
自带的 1dp outline、选中状态层与 16dp 水平内边距；
tab SHALL 按内容宽度 + 8dp 水平内边距排布、整组靠右，
MUST NOT 再以 `Modifier.weight(1f)` 均分撑满整行；
标题与 tab 组之间 SHALL 用一个 `Spacer(Modifier.weight(1f))` 撑开。
选中态 SHALL 以「主色文字 + `SemiBold` + `Primary@10%` 浅底」区分，
未选中态 SHALL 为中性灰文字 + 透明底，两者 MUST NOT 加边框。
tab 高度 SHALL 为 28dp、`labelSmall`、`maxLines = 1`。
**本批与第 126 批不矛盾**：第 126 批解决「能不能放同一行」（均分是防截字的
工程手段），第 127 批解决「放进去后好不好看」；真机反馈 M3 chip 的边框与
大留白和纯文本标题不搭，改轻量 tab 后无需均分也能放下。
`iconOnly` 默认 false、资产卡文字按钮、横屏全屏页完整标题 SHALL 保持原样。
SHALL 删除「仅当前币种，不跨币种混算；点击数据点看具体金额」与
「笔数为含收入的总流水笔数；按当前币种，不跨币种混算」两行常驻说明；
净结余态 SHALL 只保留「净结余＝收入 − 支出，可为负」一句计算定义。
横屏全屏页的标题 SHALL 继续带完整周期粒度，不随卡片标题简化。
点数据点气泡里的支出金额 SHALL 带 `-`。

#### Scenario: 自动生成分类的占比图

- **GIVEN** Firefly III 导入自动新建了 10 个分类，全部 `colorHex = #888888`
- **WHEN** 打开统计页分类占比卡
- **THEN** 各扇区颜色可区分且每次打开保持一致

#### Scenario: 净结余为负

- **GIVEN** 某月支出大于收入
- **WHEN** 切到「净结余」
- **THEN** 折线落在 0 线下方，竖轴显示负值刻度，点击数据点显示负的具体金额

## 归档合入：polish-stats-and-import-metadata


**第 146 批修订（多年跨度）**：本条「SHALL 提供『近 5 年』多年周期」
修订为「默认 5 年，且 SHALL 允许使用者自定义 2–15 年」。
原「点某年数据点下钻回该年的年度视图」「不跨币种混算」
与「MUST NOT 新增统计口径出口」三句继续有效。第 23 批
「固定 5 年」是当时的实现选择，见新增 Requirement「多年视图跨度 SHALL 可自定义」。

### Requirement: 环形图图例可点与相邻扇区可辨
分类占比卡的图例每项 SHALL 与对应扇区共用同一个下钻回调，整行可点且触摸区
≥40dp；图表色板 SHALL 按分类 id 稳定分配、低饱和但**色相分明**，相邻扇区在
真机上 MUST 可区分；MUST NOT 用同色系明度递进让相邻扇区糊成一片，
MUST NOT 回到第 4 批否掉的高饱和 6~7 跳色，MUST NOT 把 `colorHex` 开放给用户
可配；分类列表 / chip 的中性单色标识 MUST NOT 因此改变。

#### Scenario: 点图例跳明细
- **WHEN** 使用者在「按小类」视图点图例里某一项的名称或色块
- **THEN** 与点对应扇区行为一致，跳到明细 Tab 并带该分类筛选条件

#### Scenario: 相邻颜色可辨
- **WHEN** 存在 5 个以上分类扇区
- **THEN** 任意相邻两扇区与图例色块目视可区分，且同一分类多次打开颜色不变

### Requirement: 明细页年月一次直达与时间范围语义明示（MODIFIED，第 42 批）

明细页 SHALL 提供可一次点到任意年份与 12 个月份的年月选择器；
记一笔与组合筛选面板的官方 `DatePicker` SHALL 保留日视图并支持跳转年月，
MUST NOT 引入第三方日期库或自造带动画的整套日期选择器。
**时间范围留空时系统 SHALL 默认返回全部记录**，MUST NOT 隐式等价于「只查当前月」、
也不得要求使用者先点「全部」快捷段才能看到跨月流水。摘要行 SHALL 明示
当前是「全部记录 · 当前定位 YYYY-MM · 共 N 条命中」还是「当前月 / 自定义范围」。
月份条与年月选择器 SHALL 退化为纯定位锚点：MUST NOT 注入月份过滤、
MUST NOT 清空已设筛选条件、MUST NOT 重建 Pager 把列表弹回顶部。
跨月列表 SHALL 连续分页一滚到底，跨月处 SHALL 插入月分组头；
分组头 MUST NOT 另跑聚合查询，命中数复用既有按年 GROUP BY 角标。
空月 SHALL 在选择器里灰显不可点，避免使用者逐月白翻。
使用者主动选「当前月」快捷段时 SHALL 切回按月视图。

#### Scenario: 不带时间直接看全部记录

- **GIVEN** 明细页筛选面板时间范围留空，库里 2026-03、2026-08、2026-11 各有流水
- **WHEN** 进入明细页
- **THEN** 一屏连续分页返回三个月的全部命中记录，跨月处显示月分组头
- **AND** 摘要行写出「时间：全部记录 · 当前定位 2026-11 · 共 N 条命中」，
  使用者 MUST NOT 靠「一个月一个月翻」判断其它月份有没有记录

#### Scenario: 月份只定位不过滤

- **GIVEN** 全部记录视图，另设了账户条件
- **WHEN** 点月份标题选 2026-03，或点左右箭头切月
- **THEN** 列表滚动到该月首条，账户条件与其它筛选条件一条不丢
- **AND** 查询结果仍是全部月份中满足条件的流水，月份不进 WHERE

#### Scenario: 空月不再白翻

- **GIVEN** 2026 年 5 月没有任何记录
- **WHEN** 打开年月选择器
- **THEN** 5 月格灰显不可点并显示「—」，角标来自同一条按年 GROUP BY

#### Scenario: 仍可主动切回按月

- **GIVEN** 全部记录视图
- **WHEN** 筛选面板点「当前月」快捷段
- **THEN** 列表仅返回当前定位月，摘要行写明「时间：当前月 YYYY-MM」

#### Scenario: 一步跳到八个月前

- **GIVEN** 明细页当前定位 2026-11
- **WHEN** 点月份标题打开选择器，展开年份选 2026、点 3 月
- **THEN** 列表滚到 2026-03 首条，无需连点 8 次箭头，且筛选条件不丢

#### Scenario: 记一笔月末边界

- **GIVEN** 记一笔当前日期为 1 月 31 日
- **WHEN** 在日期选择器里跳到 2 月
- **THEN** 选中日期收敛到该月最后一天（平年 2/28、闰年 2/29）
- **AND** 日视图仍是官方 DatePicker，不静默丢日期、不崩

## 第 52 批：分类全量选择器与一级直记

### Requirement: 分类全量选择器采用分组 chips 且不用下拉框

记一笔「分类」chip、明细筛选「分类」、Firefly 导入分类映射、
**以及模板与周期规则表单的「分类」行** SHALL 复用同一份只读
`CategorySelectDialog`，采用**顶部搜索 + 左侧一级分组导航 + 右侧 4 列
等宽彩色图标网格**版式，4 字分类名 SHALL 完整可见。
**模板与周期规则 SHALL 以整行 `›` 入口打开该选择器**，
MUST NOT 再使用 `DropdownMenu` / Spinner / ExposedDropdown / 任何下拉列表；
`allowAll` SHALL 在该处复用为「不指定分类」，入口标题 SHALL 写明「可不指定」，
MUST NOT 把 `allowAll` 的 tile 文案改成本体之外的第二套实现。
选择器 SHALL 显示彩色 `CategoryIconCatalog` 图标，
统计页分类占比卡的图例列表 SHALL 同样使用彩色 `CategoryIconCatalog` 图标
（`CategoryGlyph`，缺项回退中性圆 + 首字）；
记一笔快捷栏、明细列表行、账户详情 SHALL 仍是中性圆 + 中文首字。
四处入口 SHALL 保持「整行 › 入口 + 立即选中 + 无输入框 / 无保存按钮 / 无写库路径」。
彩色图标配色 MUST 走 `CategoryIconTints`，`colorHex` MUST NOT 被改写，
统计扇区色板 MUST NOT 改为图标配色。
`CategorySelectDialog` 本体（`columns = 4` / `allowAll`）SHALL 零改动，
仅 `CategoryTile` 允许新增默认关闭的 `isRoot` 标志用于一级浅底加粗（第 122 批）。
选择器 SHALL 在「当前：」行给出「浅底为一级」的一次性说明。

#### Scenario: 模板选分类不再下拉

- **GIVEN** 新建支出模板，预算分类有「餐饮 / 食材」
- **WHEN** 点「分类」整行
- **THEN** 打开与记一笔同款的 4 列图标网格，左侧一级导航可见
- **AND** 点「食材」立即回填并关闭，入口值显示「食材」
- **AND** 展开时 MUST NOT 出现任何下拉菜单

#### Scenario: 模板可不指定分类

- **GIVEN** 模板已选「餐饮 / 食材」
- **WHEN** 再点分类行并点「全部分类」
- **THEN** 入口值回到「不指定」，保存后 `categoryId = null`、`rootCategoryId = null`
- **AND** MUST NOT 因无法清空而被迫重建模板

#### Scenario: 统计占比图例彩色

- **GIVEN** 统计页分类占比卡处于「按小类」口径
- **WHEN** 查看图例列表
- **THEN** 预置分类显示彩色 Tabler 图标，自定义 / 缺项分类回退中性圆 + 中文首字
- **AND** 环形扇区颜色仍由 `ChartData.chartArgb` 按 id 稳定分配，与图标 tint 无关

#### Scenario: 其余页面零回归

- **WHEN** 打开记一笔快捷栏、明细列表行或账户详情
- **THEN** 分类标识仍是中性圆 + 中文首字，MUST NOT 出现彩色图标

---

### Requirement: 资产页蓝底身份区与分组头部强化

**第 79 批归档修订**：本条标题沿用历史名称以便 MODIFIED 匹配，实际形态已改为中性卡片。
资产页 SHALL 以中性卡片顶部身份区承载页面标题、账户数与「含已归档」/「+ 新增」入口，
并在身份区内**按 `currencyCode` 逐组**展示资产 / 负债 / 净资产。
MUST NOT 把 `state.groups` 汇总成一个跨币种的单一「净资产」总数，
MUST NOT 因借鉴一羽记账截图而违反基线「资产页按币种分组且移除单一净资产总数」。
账户分组标题 SHALL 用蓝色小竖条 + 分组名 + 账户数表达，
MUST NOT 显示按 `AccountType` 聚合的跨币种金额。
账户行 SHALL 保持纯行 + `ListDivider()`，MUST NOT 用 `Card` 底色 / 阴影 / 1dp 间距
表达行边界（基线「管理类页面入口固定且列表与编辑分离」）。

#### Scenario: 两币种账户不出现虚假总数

- **GIVEN** 一个 HKD 账户与一个 CNY 账户
- **WHEN** 打开资产页查看顶部身份区
- **THEN** 出现 HKD / CNY 两组各自的资产 / 负债 / 净资产
- **AND** 页面不出现把两币种加在一起的单一净资产数额

#### Scenario: 分组标题不混算

- **GIVEN** 「资产账户」分组下有 CNY 与 HKD 两个账户
- **WHEN** 查看分组标题
- **THEN** 显示蓝色小竖条、分组名与「2 个账户」，MUST NOT 显示跨币种分组金额

---

---

> **归档注记**：本条「小计」标签按第 60 批 Q1A 统一为「净资产」，见「资产页逐币种净资产标签与负债红字负数」。

### Requirement: 资产账户行紧凑化且操作收进菜单

资产账户行 SHALL 以「图标圆 + 名称 / 卡号后四位 / 币种 + 金额右对齐 + 副文案」
组织，图标 SHALL 复用 `CategoryIcon` 的中性圆 + 中文首字，
MUST NOT 引入彩色图标、银行 logo 资源或在线图标下载（联网能力 SHALL 先经 `project.md` 显式授权，本批不申请）。
信用负债账户 SHALL 在余额为零时显示「无欠款」、有额度时沿用
`Reconciliation.availableCredit` 显示「可用 X」；
「不计入净资产」与「已归档」标注 SHALL 保留。
行操作 SHALL 收进单个「⋮」紧凑菜单，菜单 SHALL 含
详情 / 对账 / 编辑 / 归档或恢复 / 删除 / 上移 / 下移七项，
MUST NOT 再用多个文字按钮横排撑高行。
`longPressDraggableHandle` SHALL 挂在整格行根上，
MUST NOT 再显示三道横线「≡」小手柄；`rememberKeyedReorder`、
`commitAccountOrderAll` 与上移 / 下移 TalkBack 兜底 SHALL 零回归。

#### Scenario: 行紧凑且七项可达

- **GIVEN** 一个含卡号后四位的储蓄卡账户与一个信用负债账户
- **WHEN** 查看账户行并点「⋮」
- **THEN** 行显示图标圆、名称带 `(last4)`、金额右对齐；信用负债显示「无欠款」或「可用 X」
- **AND** 菜单七项逐项可达，长按整格仍可拖动排序
- **AND** 页面不出现「≡」手柄与横排文字操作按钮

---

---

### Requirement: 新建账户页采用近全屏紧凑表单

新增账户 SHALL 由 `AlertDialog` 小弹窗改为近全屏 `Dialog`
（`usePlatformDefaultWidth = false`）：中性卡片 TopBar「← 添加资产账户 / 保存」、
分组小竖条、「图标 + 账户名称」紧凑白底小卡、底部大保存按钮。
表单字段与顺序 SHALL 保持不变（账户名称 / 卡号后四位 / 账户类型 /
期初余额 / 信用额度），`onConfirm` 签名与 `AssetsViewModel.addAccount` SHALL 零改动；
输入框 SHALL 用 `placeholder` 与 `heightIn(min)`，MUST NOT 用浮动 `label` 或固定 `height`。
MUST NOT 新增备注、隐藏账户、默认使用或账户图标等业务字段，
MUST NOT 升 `AppDatabase` 版本；`EditAccountDialog` 本批 SHALL 零改动。
MUST NOT 新增 Navigation 路由或改变 4 Tab 结构。

#### Scenario: 新建页字段零回归

- **GIVEN** 打开「+ 新增」
- **WHEN** 点「招行储蓄卡」模板、输入卡号后四位 1234 与期初余额 1000 并保存
- **THEN** 创建非 `LIABILITY` 的资产账户，名称带 `(1234)`，期初余额重算生效
- **AND** 页面仍是 4 Tab、无新路由、数据库版本不变

#### Scenario: 键盘弹起仍可保存

- **GIVEN** 中小屏手机在新建页聚焦「期初余额」
- **WHEN** 软键盘弹起
- **THEN** 底部大保存按钮仍可见可点，表单区可滚动，MUST NOT 被键盘完全遮挡

---

### Requirement: 资产页逐币种净资产标签与负债红字负数

资产页中性卡片顶部身份区 SHALL 按 `currencyCode` **逐组**渲染，
每组 SHALL 把原「X 小计」标为「**净资产**」，
SHALL 以常规色显示「资产 +X」、以语义 `LedgerColors.ExpenseRed`（深色下自动为柔和珊瑚红 `0xFFF0A6A0`）显示「负债 -X」
（负号为纯展示文本，`CurrencyGroup.liabilitiesCents` 仍为绝对值、
MUST NOT 参与任何运算）。
账户行负余额 SHALL 继续以红字负数显示，MUST NOT 被本批改掉。
MUST NOT 把各组 `netCents` 汇总成一个跨币种的单一「净资产」总数，
MUST NOT 违反基线「资产页按币种分组且移除单一净资产总数」。

#### Scenario: 两币种各自净资产

- **GIVEN** 一个 HKD 账户与一个 CNY 账户，其中 CNY 有一笔信用负债欠款
- **WHEN** 打开资产页查看顶部身份区
- **THEN** 出现 HKD / CNY 两组各自的「净资产」，CNY 组负债为红字负号
- **AND** 页面不出现把两币种加在一起的单一净资产数额

#### Scenario: 账户行负数语义不变

- **GIVEN** 信用卡账户 `balanceCents = -50000`
- **WHEN** 查看账户行
- **THEN** 金额显示为负数且为红字，MUST NOT 变成绝对值或白字

---

---

### Requirement: 记一笔常用候选按独立优先级排序且带卡种标志

记一笔常用账户候选 SHALL 按 `quickOrder` 排序取前 4，
SHALL 允许**不同 `AccountType` 的账户一起参与排序**（常用置顶），
MUST NOT 再取 `sortOrder` 的全局前 4。
`AccountQuickCandidates.select` 的「常用前 N + 当前选中项必可见」
语义 SHALL 保持不变，只更换传入列表的数据源顺序。
每个候选 chip SHALL 以**10dp** 小角标单字（「储」/「信」）
显示 `cardKind`，MUST NOT 用文字后缀挤占账户名宽度。
**第 61 批**：候选与全账户选择弹层的 label SHALL 经 `accountBaseLabel()`
带上 `cardLast4`（如「工商银行 (1122)」），MUST NOT 只显示纯名；
「当前：」文案 SHALL 同样基于该组合名。
**第 84 批修订**：账户搜索框已下线，原文「弹层搜索键」「输入后四位 MUST 能搜到」
作废；多张同名银行卡 SHALL 改由每格次要行「尾号 1122 / 3344」直接区分，
SHALL NOT 要求使用者记住或输入后四位。
`AccountQuickCandidates.select` / `labelOf` / `promoteById`
的纯 JVM 契约 SHALL 零改动，只更换映射进 `AccountQuickItem.name` 的字符串。
记一笔分类快捷栏图标 SHALL 由 40/34dp 收紧为 **28/24dp**，
分类管理页 5 列网格仍 SHALL 用 40dp（两处密度各按各的场景）。
资产页分组内排序 MUST NOT 改变候选顺序。

#### Scenario: 跨类型常用置顶

- **GIVEN** 使用者在「全部账户排序」页把一张信用卡与一张储蓄卡排到前两位
- **WHEN** 打开记一笔
- **THEN** 常用候选前两项就是这两张卡，且带各自的小标志
- **AND** 资产页分组内顺序未因此改变

#### Scenario: 多张同名银行卡可区分（改为显示区分）

- **GIVEN** 两张账户名同为「工商银行」、卡号后四位分别为 1122 与 3344
- **WHEN** 打开记一笔查看快捷候选 /「当前：」/ 全账户选择弹层
- **THEN** 三处都分别显示「工商银行 (1122)」与「工商银行 (3344)」
- **AND** 弹层每格次要行显示「尾号 1122 · 储蓄卡 · CNY」/「尾号 3344 · 信用卡 · CNY」
- **AND** MUST NOT 依赖搜索框才能分辨，两张卡各带不占名称宽度的 10dp 卡种小标志

#### Scenario: 记一笔图标密度收紧

- **GIVEN** 打开记一笔
- **WHEN** 查看分类快捷栏与账户候选 chip
- **THEN** 一级分类圆图标为 28dp（选中）/ 24dp（未选中），账户小标志为 10dp
- **AND** 分类管理页网格仍为 40dp，MUST NOT 被连带改小


---

### Requirement: 全部账户排序独立页

系统 SHALL 提供独立「全部账户排序」页（NavHost 路由 `account-quick-sort`），
入口 SHALL 在资产页中性卡片顶部身份区固定可见，MUST NOT 新增第 5 个底部 Tab。
该页 SHALL 以单一 `LazyColumn` 展示**全部未归档账户、不分类型**，
SHALL 复用 `sh.calvin.reorderable:reorderable:3.1.0` 与
`rememberKeyedReorder`，MUST NOT 自写 `Modifier.pointerInput`；
SHALL 提供「保存 / 放弃」与一行「这里排的是记一笔里常用账户的先后顺序」提示。
`draftOrder` SHALL 与已落库 `quickOrder` 完全分离：
放弃 MUST 零写库，保存 SHALL 一次性写入并在完成后刷新。
每行 SHALL 显示小标志、账户名与类型标签，
上移 / 下移 SHALL 以 `semantics.customActions` 保留作 TalkBack 兜底。

#### Scenario: 保存与放弃

- **GIVEN** 在独立页拖动若干账户后
- **WHEN** 点「放弃」
- **THEN** 页面关闭、`quickOrder` 零变化、记一笔候选不变
- **WHEN** 重新进入拖动后点「保存」
- **THEN** `quickOrder` 一次性写回、记一笔候选按新顺序、`sortOrder` 零变化

#### Scenario: 导航格数不变

- **GIVEN** 从资产页进入全部账户排序页
- **WHEN** 查看底部导航
- **THEN** 仍是明细 / 资产 / 统计 / 设置 4 个 Tab


---

---

### Requirement: 账户卡种可编辑且导入账户有保守默认值

**第 61 批**：新增账户页与编辑账户页 SHALL 都提供
「不设 / 储蓄卡 / 信用卡」三态 `cardKind` 选择，
MUST NOT 只有从模板建卡时才带 `DEBIT` / `CREDIT`。
编辑页 SHALL 把**当前选中的** `cardKind` 传给 `onConfirm` 落库，
MUST NOT 写死传 `account.cardKind` 原值
（第 60 批正是这样导致「编辑选不了卡种」）。
导入 / CSV 等**非模板路径**建账户时 SHALL 一并写入 `quickOrder`
与 `cardKind`：保守默认 `LIABILITY → "CREDIT"`，
`ASSET` SHALL 不猜（微信零钱 / 支付宝 / 储蓄卡混在一起，猜了会误标），
使用者 SHALL 可在编辑页随时改。
账户图标位与记一笔 chip SHALL 以 `cardKind` 决定是否有「储 / 信」标志，
未设置时 SHALL 不显示标志、MUST NOT 崩。

#### Scenario: 导入账户补设卡种

- **GIVEN** 通过导入建了一个 `ASSET` 账户、一个 `LIABILITY` 账户
- **WHEN** 打开记一笔查看候选
- **THEN** 信用负债账户带「信」标志，资产账户不带标志（不误标为「储」）
- **WHEN** 编辑资产账户把卡种改成「储蓄卡」并保存
- **THEN** `cardKind = "DEBIT"` 落库，列表与记一笔出现「储」标志

#### Scenario: 编辑保存写回选中值

- **GIVEN** 账户 `cardKind = null`
- **WHEN** 编辑页选「信用卡」并保存
- **THEN** `cardKind = "CREDIT"`，MUST NOT 仍为 null

---

---

### Requirement: 筛选与统计的账户显示名与全站一致

**第 62 批**：筛选面板的账户选项 SHALL 经 `accountBaseLabel()` 带上
`cardLast4`，MUST NOT 只显示纯名。
**第 84 批修订**：筛选面板的账户条件自第 83 批起已走通用
`AccountSelectDialog`，本批该选择器的搜索框下线，故原文「picker 的搜索按
label 匹配，输入后四位 SHALL 能定位」作废；同名卡 SHALL 由选项 tile 的
`accountSecondaryLabel` 次要行「尾号 xxxx」直接区分。
`FilterSheet.accountOptions` / `displayLabel` 仍 SHALL 保留作
`PickRow` 的**只读展示名**（第 62 批带卡号口径），MUST NOT 因删搜索框连带删除。
明细页的筛选 chip（含 `accountDisplayName` 为空时的 fallback）SHALL
同样带卡号。
统计页「账户」维度排行 SHALL 经 `accountBaseLabel()` 带卡号；
`InsightData.RankItem.name` 同时是下钻 `filterByAccount()` 的只读展示名，
故从统计跳明细后的筛选 chip SHALL 自动带上卡号，
MUST NOT 在 UI 侧再拼一次。
明细列表副行与流水详情页 SHALL 经 `accountLabel()` 组合 DAO 投影的
`fromAccountName` / `fromAccountLast4`（转入同理），
MUST NOT 直接显示 `row.fromAccountName` 纯名。
资产页删除确认弹窗、账户详情标题、默认账户设置、对账 / 核对标题、
回收站流水行 SHALL 全部带卡号。
**第 63 批修订 CSV 往返语义**：CSV 导出的 `account` 列 SHALL 写
**展示名**（`accountLabel(name, cardLast4)`，如「工商银行 (1122)」），
并 SHALL 新增可选 `cardLast4` 列写机器匹配键；
导入 SHALL 按 `(name, cardLast4)` 复合匹配，
MUST NOT 再用 `firstOrNull { it.name == ... }` 静默命中同名第一张卡。
**加密备份 / `BackupAccount.name` 仍是纯名且 MUST NOT 被改动**（走 `id` 还原）。

#### Scenario: 筛选与统计不再撞名

- **GIVEN** 两张账户名同为「工商银行」、卡号后四位 1122 / 3344
- **WHEN** 打开筛选面板账户选项、统计页账户排行、从排行跳明细后的筛选 chip
- **THEN** 三处都分别显示「工商银行 (1122)」与「工商银行 (3344)」
- **AND** 筛选面板账户 tile 的次要行同样带「尾号 1122」/「尾号 3344」，
  MUST NOT 依赖搜索框才能分辨

#### Scenario: 导出带卡号且复合匹配回原账户

- **GIVEN** 两张 `name = "工商银行"`、`cardLast4` 为 1122 / 3344 的账户各有流水
- **WHEN** 导出 CSV
- **THEN** `account` 列分别是「工商银行 (1122)」「工商银行 (3344)」，
  `cardLast4` 列分别是 `1122` / `3344`
- **WHEN** 用该文件重建 / 导入
- **THEN** 两笔流水分别回到 id 对应的原账户，MUST NOT 归到同一张卡
- **AND** 加密备份的 `BackupAccount.name` 仍是纯名「工商银行」

#### Scenario: 老 CSV 同名歧义显式报错

- **GIVEN** 库里有两张同名「工商银行」、卡号 1122 / 3344
- **WHEN** 导入一份没有 `cardLast4` 列、账户列写纯名「工商银行」的老 CSV
- **THEN** 导入 MUST 报「账户不唯一，请指定 cardLast4」并整批回滚
- **AND** MUST NOT 静默把流水挂到第一张卡


---

### Requirement: 统计页采用一羽式中性灰底与纯白卡片

系统 SHALL 在 `LedgerTheme` 的 `lightColorScheme` 中提供一羽式浅色体系：
页面背景 SHALL 为**中性浅灰** `0xFFF2F3F7`（第 69 批的 `0xFFF4F6FB`
太浅且偏蓝，与白卡对比不足，第 70 批按真机图三改中性灰），
`surface` 与全部 `surfaceContainer*` SHALL 为纯白 `0xFFFFFFFF`
或近白 `0xFFFAFAFC`，`surfaceVariant` SHALL 为 `0xFFE9EBF1`，
`onSurface` SHALL 为柔和深灰蓝 `0xFF1F2430`，
`outlineVariant` SHALL 为 `0xFFE2E4EB`，
`primary` SHALL 为清新蓝 `0xFF5B7CFA`。
**第 79 批归档修订**：API 31+ 动态浅色 SHALL 由 `dynamicWithNeutralSurface()`
只借用动态强调色，上述中性槽位 MUST 套回本静态板的值，
MUST NOT 让 `scheme.background` 与卡片容器同色。
`CategoryHeaderBlue` SHALL 读 `LedgerColors.Primary` 以保持单一真相源。
统计页每张卡片 SHALL 走统一 `StatsCard` 出口：
显式 `CardDefaults.cardColors(containerColor = LedgerColors.CardSurface)` +
`CardDefaults.cardElevation(defaultElevation = 0.dp)` + `LedgerShapes.Card`（16.dp）。
卡片间距 SHALL 为 `LedgerSpacing.CardGap = 16.dp`，MUST NOT 收到 12dp。
**M3 `Card` 默认 1.dp tonalElevation 会把纯白染成淡蓝灰，
这是「主体不突出、卡片边界糊」的根因，MUST 显式归零。**
SHALL 靠「中性灰底 + 纯白卡 + 卡片间距 + 圆角」形成清晰边界，
MUST NOT 新增阴影、MUST NOT 新增描边、MUST NOT 用卡片堆叠
（基线「明细页极简网格」要求）。
`ExpenseRed`（红 = 支出）/ `IncomeGreen`（绿 = 收入）语义色与
`applyReverseColors` 反转开关 MUST NOT 改动；`colorHex` MUST NOT 被改写。
配色改动 SHALL 只改色值，MUST NOT 改任何布局 / 手势 / 数据 / 聚合 SQL。
第 69 批使用者选 Q5B（全 App 一起变），全 23 个含 `Card` / `.background`
的文件观感都会变化，MUST 如实登记并列入真机待验。

#### Scenario: 灰底白卡边界清晰

- **WHEN** 打开统计页
- **THEN** 页面底为中性浅灰、每张卡片为纯白圆角块，卡片之间间隙与边界清晰可辨
- **AND** 不再出现 M3 默认 tonalElevation 染出的淡蓝灰卡面

#### Scenario: 动态浅色下卡片边界不糊

- **GIVEN** API 31+ 设备启用系统动态色
- **WHEN** 打开统计页
- **THEN** 卡片容器读固定的 `LedgerColors.CardSurface`，与页面中性灰底边界清晰
- **AND** MUST NOT 出现第 78 批「卡片与底同色」的回归

#### Scenario: 红绿语义不变

- **GIVEN** 使用者开启「配色反转」
- **WHEN** 查看任意金额
- **THEN** 红绿语义按既有开关互换，浅灰 / 纯白体系本身不变

#### Scenario: 全 App 观感待验

- **WHEN** 第 70 批出包后装机
- **THEN** 记一笔 / 明细 / 资产 / 分类管理 / 设置各页观感 MUST 由真机逐页确认
- **AND** CI 全绿不替代观感验收

### Requirement: 收款方与账户默认折叠只读卡

统计页 SHALL 提供一张与分类占比卡**独立**的「收款方 / 账户」卡片，
默认 SHALL 为折叠态，MUST NOT 常驻展开；点击标题行 SHALL 展开或收起。
卡片左上角 SHALL 只有一个「收款方 ⇄ 账户」切换标签，点一下在两个维度间来回切，
MUST NOT 摆一排维度 chip、MUST NOT 新增第二个切换控件。
展开后 SHALL 按金额降序列出当前维度 Top5：中性圆 + 中文首字、
名称（账户维度 SHALL 沿用 `accountBaseLabel` 带卡号）、
¥金额与按占比填充的灰色长条。
两个维度 SHALL 复用既有 `state.topCounterparties` / `state.topAccounts`，
MUST NOT 新增 DAO 聚合查询、MUST NOT 跨币种混算。
该卡 SHALL 为**只读展示**，MUST NOT 跳明细 Tab、MUST NOT 向
`DetailViewModel` 注入筛选状态；收款方 / 账户不是分类，
MUST NOT 混进分类占比卡。

#### Scenario: 默认折叠

- **WHEN** 首次打开统计页
- **THEN** 收款方 / 账户卡只显示标题行与「展开」，不显示 Top5 列表

#### Scenario: 切换维度并展开

- **WHEN** 点标题展开，再点左上角「收款方 ⇄ 账户」
- **THEN** 列表切换到另一维度 Top5，仍只有这一个切换控件
- **AND** 账户行显示带卡号的显示名，灰条长度与占比一致

#### Scenario: 只读不跳转

- **WHEN** 点展开列表里的任意一行
- **THEN** 不切换 Tab、不写入明细筛选，页面保持统计页

---

### Requirement: 全局主题支持深浅模式且语义色全程可读

系统 SHALL 在 `LedgerTheme` 提供 `darkTheme` 参数，默认 SHALL 为 `isSystemInDarkTheme()`。
深色 SHALL 走本项目静态 `darkColorScheme`（背景 `0xFF121417`、卡片 `0xFF1E2025`），
MUST NOT 走系统动态深色、MUST NOT 使用纯黑或纯白。
浅色动态色 SHALL 由 `dynamicWithNeutralSurface()` 只借用 primary / secondary /
tertiary 及其容器色，中性槽位（background / surface / surfaceVariant /
surfaceContainer* / outlineVariant）MUST 套回第 70 批静态值，
MUST NOT 让页面底与卡片容器同色（这是「卡片边界糊」的根因）。
`LedgerColors` SHALL 以可观察状态持有 ExpenseRed / IncomeGreen / Neutral / Primary /
OnPrimary / Background / CardSurface / OnSurface / SurfaceVariant / OutlineVariant，
由 `LedgerTheme` 在一次 `SideEffect` 里同步；MUST NOT 用 CompositionLocal 重写
237 处引用（Canvas draw scope 与普通函数在非 Composable 上下文 SHALL 仍能读到）。
深色下 ExpenseRed / IncomeGreen SHALL 换成同语义的柔和珊瑚红 `0xFFF0A6A0` /
柔和绿 `0xFF9CCFA6`，`applyReverseColors` 反转开关在深浅切换后 MUST 仍生效。
MUST NOT 改动红绿语义、MUST NOT 引入新依赖或新权限。

#### Scenario: 系统切到深色

- **GIVEN** 使用者在系统设置切到深色
- **WHEN** 冷启动 App 并逐页查看明细 / 资产 / 统计 / 设置
- **THEN** 页面底为深灰蓝、卡片为略亮深灰蓝、文字为浅色，无残留纯白块
- **AND** 红绿金额仍可辨，配色反转开关状态不丢失

#### Scenario: 动态浅色下卡片边界

- **GIVEN** API 31+ 设备启用系统动态色且壁纸色调明显
- **WHEN** 打开统计页
- **THEN** 页面底仍是中性微灰、卡片仍是纯白，二者边界清晰可辨
- **AND** 强调色随壁纸变化，中性底不随壁纸漂

**理由**：第 78 批把卡片容器改成读 `scheme.surface` 后，与 `Scaffold` 的
`scheme.background` 在动态浅色下同色，真机反馈「分界不明显」。第 79 批拆开
「页面底 / 卡片面 / 次级底」三种语义后恢复，理由写入此处以免再次合并。

---

### Requirement: 金额文本统一等宽数字与四级排版

所有面向使用者的金额文本 SHALL 经 `LedgerType` 的金额样式渲染，
MUST 开启 `fontFeatureSettings = "tnum"` 等宽数字特性：
`AmountDisplay`（32sp Bold）SHALL 用于大额总览（统计页总支出、交易详情主金额），
`AmountRow`（16sp SemiBold）SHALL 用于单笔金额（明细行、收入 / 结余行），
`Title`（15sp Medium）与 `Caption`（12sp Normal）SHALL 分别为主标题与次要备注层级。
金额列表 SHALL 保持右对齐，MUST NOT 因 `+` / `-` / 小数点 / 千分位字形宽度跳动。
MUST NOT 逐个 `TextStyle` 散写字号，MUST NOT 改动既有固定列宽与网格结构。

#### Scenario: 明细列表金额对齐

- **GIVEN** 明细页连续多笔金额位数与正负号不同
- **WHEN** 上下滚动查看金额列
- **THEN** 各金额右对齐、小数点与末位对齐，不随字形宽度左右跳动

#### Scenario: 字体不支持 tnum 时

- **GIVEN** 设备字体未提供 OpenType `tnum` 特性
- **WHEN** 渲染金额文本
- **THEN** 页面不崩溃、金额完整可读，该项 MUST 列入真机待验而非写成「必然生效」

**理由**：金额对齐是记账 App 的高频可读性需求；`tnum` 依赖字体特性，
故只保证样式出口统一，不承诺所有 OEM 字体必然生效。

---

### Requirement: 视觉设计 token 与表面色语义分离

系统 SHALL 提供 `ui/theme/LedgerDesignTokens.kt` 作为视觉常量单一真相源：
`LedgerShapes.Card`（16.dp 圆角）、`LedgerShapes.Icon`（12.dp）、
`LedgerSpacing.CardGap`（16.dp）、`LedgerSpacing.CardPadding`（16.dp）、
`LedgerType`（金额四级排版）。
表面色 SHALL 拆成三个独立语义出口，MUST NOT 再用一个 `Surface` 包打天下：
`Background`（页面 / 全屏底）、`CardSurface`（卡片 / 顶栏 / 弹层，浅色纯白 /
深色 `0xFF1E2025`，刻意固定不随动态色漂）、`OnSurface`（卡片上的文字图标）。
顶栏与资产页身份区 SHALL 用中性卡片承载，MUST NOT 使用整块高饱和蓝底；
主色 SHALL 只作小面积点缀（分组小竖条、进度条填充、FAB、选中态 12% 透明底、
切换图标、选中文字），MUST NOT 因中性化把主色整体删除。
统计页卡片 SHALL 走统一 `StatsCard` 出口，`CardGap` SHALL 为 16.dp，
MUST NOT 为降噪把间距收到 12dp 以下导致边界糊。

#### Scenario: 顶栏风格一致

- **GIVEN** 依次打开资产页、新建账户页、全部账户排序页、分类管理 / 选择 / 排序页
- **WHEN** 查看各页顶部区域
- **THEN** 均为中性卡片 + `OnSurface` 文字，无突兀整块蓝底
- **AND** 主色仍出现在分组小竖条 / 进度条 / FAB 等小面积位置

#### Scenario: 卡片间距回归

- **GIVEN** 统计页有小结卡、趋势卡、分类占比卡等多张卡
- **WHEN** 滚动浏览
- **THEN** 卡片之间 16dp 间隙，边界清晰，MUST NOT 回到 12dp 的糊边界

**理由**：第 78 批把固定 `Color.White` 换成 `scheme.surface`、把间距收到 12dp，
两条真机反馈（分界糊、蓝底突兀）都由「语义合并 + 数值收紧」引入。
拆开语义与回到已验证数值，比继续调色更可靠。

---

### Requirement: 记一笔低频项由键盘上方芯片直达

「记一笔」SHALL 在数字键盘上方提供**固定两行非等宽 chips**（第 122 批，
由单行 7 枚挤在 316dp 改为两行；第 104 批 2A 的单行枚数口径作废）。
枚数 SHALL 随类型变化，行内各自按权重分配：

- **支出态 新建 7 枚 / 编辑 6 枚**：第 1 行 账户(1.8) → **分类(1.4)** → 备注(1.4)；
  第 2 行 优惠(1.1) → 分期(0.9) → 标签(0.9) → 模板(0.9)。
- **收入态 新建 6 枚 / 编辑 5 枚**：第 1 行 账户(2.2) → **分类(1.6)** → 备注(1.7)；
  第 2 行 优惠(1.3) → 标签(0.9) → 模板(0.9)。
- **转账态 新建 4 枚 / 编辑 3 枚**：第 1 行 备注(2.0) → 手续费(1.6)；
  第 2 行 标签(0.9) → 模板(0.9)。MUST NOT 出现账户或分类 chip
  （账户已常驻首屏两张卡，转账无分类）。

MUST NOT 再用 `weight(1f)` 等分。**编辑态**（`state.isEditing`）SHALL 从三种
分支里统一剔除「模板」chip，枚数变为支出 6 / 收入 5 / 转账 3；新建态枚数不变。
**360dp 窄屏空间账（两行后）**：每行左右 padding 24dp，
第 1 行 3 枚间隔 8dp → 可用约 328dp；第 2 行 4 枚间隔 12dp → 可用约 324dp。
两行各自算权重，最窄 0.9 仍远超 40dp 点击区，MUST NOT 再出现「截成只剩备注」。
删掉首屏分类行省下的高度 SHALL 大于两行 chips 增加的高度，
数字键盘与保存按钮 MUST NOT 被挤出屏外。

每枚 SHALL 用 `heightIn(min = 40.dp)` 容器、`RoundedCornerShape(12.dp)`
与 `labelMedium` 字号。**模板 chip SHALL 固定显示「模板」，
选中模板后 MUST NOT 跟着改成模板名**；备注固定「备注」、
优惠固定「优惠」/「手续费」，**分期固定「分期」**；
**标签 SHALL 只显示「标签」或有值时的 `#N`**；
账户 SHALL 用最大权重显示完整账户名。
chip 有值（备注 / 不计入收支 / 优惠 / 标签 / 分期）或应用模板后 SHALL 以
**右上角 6dp 小圆点**提示，MUST NOT 把「3 期 × 200」之类摘要拼进 label
造成 ellipsis 截断；完整值 SHALL 在各自的底部 sheet 内可见并修改，
MUST NOT 让旧值不可修改。
「不计入收支」开关 SHALL 并入备注 sheet，MUST NOT 为它单独新增 chip。
「分期」chip SHALL 只在支出态出现；切到收入 / 转账时若分期 sheet 开着
SHALL 一并关闭，MUST NOT 在切回支出时自动弹出。
每枚点一下 SHALL 直接打开对应底部 sheet 或分类弹层，MUST NOT 经过「更多」这一层。
**分类 chip 点一下 SHALL 直接打开 `AllCategoriesDialog`**，选中即回填关闭；
MUST NOT 新增第三层入口。chips 两行 SHALL 位于滚动表单区之外、与键盘同属固定底部区，
MUST NOT 挤压首屏。
各 sheet 关闭后 SHALL 保留金额、分类、账户、收款方、描述与保存按钮的全部状态。

#### Scenario: 窄屏不再截字

- **GIVEN** 360dp 宽设备、账户名「工商银行」、备注「同事聚餐 AA」且不计入收支、两个标签
- **WHEN** 打开记一笔且不做任何滚动
- **THEN** 账户 chip 显示完整账户名，模板 chip 仍显示「模板」，标签 chip 显示「#2」
- **AND** 备注 / 优惠 / 标签 chip 右上角有小圆点，点开对应 sheet 可见完整旧值

#### Scenario: 支出态六枚含分期

- **GIVEN** 记一笔默认支出态、360dp 窄屏
- **WHEN** 查看键盘上方 chips 栏
- **THEN** 恰好 6 枚，顺序为账户 / 备注 / 优惠 / 分期 / 标签 / 模板，每枚点击区 ≥40dp
- **AND** 点「分期」弹出底部 sheet，主表单里 MUST NOT 出现平铺的分期输入区
- **AND** 已启用分期时「分期」chip 右上角有小圆点，文字仍是「分期」

#### Scenario: 选中模板不改名

- **GIVEN** 用户建了「午餐」模板
- **WHEN** 点「模板」chip 并选中「午餐」后回到首屏
- **THEN** chip 文字仍是「模板」，MUST NOT 变成「午餐」
- **AND** 表单已按模板预填

#### Scenario: 转账态四枚

- **GIVEN** 类型切到转账
- **WHEN** 查看键盘上方
- **THEN** 恰好 4 枚 chips（备注 / 手续费 / 标签 / 模板），窄项收在右端
- **AND** 首屏两张账户卡可见，底部仍是明细 / 资产 / 统计 / 设置 4 个 Tab

**理由**：第 80 批把编辑态摘要塞进 chip label，而 5 枚等分每枚约 64dp，
真机只能看到「备注」，账户名也只剩前半。chip 是入口不是展示位；
按信息量分配宽度、窄项收尾，比两行平铺（+40dp 首屏风险）更贴合低摩擦。
第 104 批加第 6 枚分期时，靠「总权重仍 7.0 + 账户让宽」守住 40dp 底线，
MUST NOT 靠缩小字号或压点击区来腾空间。

---

### Requirement: 收款方联想条与输入框同屏

系统 SHALL 在收款方输入框与其联想条之间保持**零中间层**：
联想条 SHALL 由输入框的聚焦状态与内容驱动，MUST NOT 由 chips 触发、
MUST NOT 由「更多」面板承载、MUST NOT 缓存成常驻列表。
`RecordEditorViewModel` 的 `counterparties` / `counterpartySuggestions`
两条数据链 SHALL 保持不变，MUST NOT 新建查询或引入网络请求。

#### Scenario: 零新数据路径

- **GIVEN** 本批落地后
- **WHEN** 核对 `RecordEditorViewModel`
- **THEN** 仍只有 `distinctCounterparties()` 与既有模糊联想，无新增 DAO 方法

**理由**：联想只在输入时有用，必须与输入框同屏；塞进 chip 弹层会多一次点击
且看不到输入上下文。

---

### Requirement: 全局主题支持动态色且可一行回退

`LedgerTheme` SHALL 在 API 31+ 借用系统动态色，API ≤ 30 SHALL 回退静态浅色板，
MUST NOT 在低版本崩溃。`LedgerTheme` SHALL 暴露 `dynamicColor: Boolean = true`
参数，传 `false` SHALL 完整回到第 70 批静态板，MUST NOT 需要改第二处。
**第 78 / 79 批归档补述**：动态浅色 SHALL 由 `dynamicWithNeutralSurface()`
只借 primary / secondary / tertiary 等强调色，中性槽位（background /
surface / surfaceVariant / surfaceContainer* / outlineVariant）MUST 套回静态值，
MUST NOT 让页面底与卡片容器同色；「两套蓝」已由可观察 `LedgerColors` 收敛，
MUST NOT 再登记为「允许出现两套蓝」。`LedgerColors.ExpenseRed / IncomeGreen`
与配色反转开关 MUST NOT 受动态色影响。深浅模式以归档的
「全局主题支持深浅模式且语义色全程可读」为准。

#### Scenario: 低版本回退

- **GIVEN** 设备为 Android 10（API 29）
- **WHEN** 冷启动 App
- **THEN** 使用静态板正常渲染，无动态色调用

#### Scenario: 一行回退

- **GIVEN** 动态色下观感不接受
- **WHEN** MainActivity 把 `LedgerTheme(dynamicColor = false)`
- **THEN** 全 App 回到浅灰底 / 纯白卡 / 清新蓝，红绿语义与反转开关不变

#### Scenario: 中性槽位不随壁纸漂

- **GIVEN** 动态色启用且壁纸色调明显
- **WHEN** 打开统计页
- **THEN** 页面底仍是中性微灰、卡片仍是纯白，边界清晰
- **AND** 强调色随壁纸变化，中性底不变

---

### Requirement: 全 App 采用 edge-to-edge 且可点区避开系统栏

`MainActivity` SHALL 调 `WindowCompat.setDecorFitsSystemWindows(window, false)`
并把系统栏设透明；背景 SHALL 铺满屏幕，根内容 SHALL 用
`Modifier.safeDrawingPadding()` 避开系统栏与手势区。
`LedgerApp` 的 `Scaffold` SHALL 设 `contentWindowInsets = WindowInsets(0,0,0,0)`，
MUST NOT 与外层 safeDrawing 叠加双重 padding。
记一笔的独立 `Dialog` Window SHALL 单独对根 Column 应用
`statusBarsPadding()` 与 `navigationBarsPadding()`，
MUST NOT 让「记一笔」标题或底部保存按钮被系统栏遮挡。
键盘上方 chips 与各底部 sheet SHALL 同样避让手势区。

#### Scenario: 标题与 chips 不被遮挡

- **GIVEN** 全面屏手势导航设备
- **WHEN** 打开记一笔并点开备注 sheet
- **THEN** 标题完整可见、chips 与 sheet 的「完成」按钮在手势条上方完整可点

#### Scenario: 主页面不双重留白

- **GIVEN** 进入明细 / 统计 / 资产任一 Tab
- **WHEN** 查看顶部与底部留白
- **THEN** 内容只避让一次系统栏，MUST NOT 出现两倍 padding 的空白带

---

### Requirement: 转账态转出与转入账户常驻首屏

「记一笔」转账态 SHALL 在日期副行之后、描述行之前提供**两张中性卡片**，
分别承载「转出账户」与「转入账户」，MUST NOT 折叠进 chips 或底部 sheet。
每张卡片 SHALL 显示目标标签、当前账户名（含卡号后四位）、余额与币种，
以及 `›` 指示器；未选择时 SHALL 显示「选择账户」，
原账户已删除时 SHALL 显示「原账户已删除，请重新指定」，MUST NOT 静默留空。
卡片 SHALL 用 `RoundedCornerShape(16.dp)` 与 `LedgerColors.CardSurface`，
MUST NOT 使用阴影、描边或卡片堆叠表达边界（§7.41 借观感不借堆叠）。
左图标容器 SHALL 为 40dp 圆角矩形 + 主色 12% 透明底，
MUST NOT 为此新增 `material-icons-extended` 等 Gradle 依赖。
点某张卡 SHALL 打开 `AccountPickerSheet` 并把 target 锁定为该卡，
sheet 标题 SHALL 相应为「选择转出账户」/「选择转入账户」，
**MUST NOT 在 sheet 内再显示转出 / 转入分段**（避免双入口）。
系统 MUST NOT 提供转出 / 转入 ⇅ 互换手势（使用者明确否决）。
选择后 SHALL 只回填对应一侧账户，另一侧 MUST NOT 被改动；
沿用既有 `setFromAccount` / `setToAccount`，MUST NOT 新建数据路径。

#### Scenario: 一眼看到两张卡

- **GIVEN** 用户切到转账、尚未选择任何账户
- **WHEN** 打开记一笔且不滚动、不点任何 chip
- **THEN** 首屏出现「转出账户」「转入账户」两张卡，均显示「选择账户」
- **AND** 卡片与微灰底边界清晰，MUST NOT 有阴影或描边

#### Scenario: 点卡锁定目标且只改一侧

- **GIVEN** 已选转出为「中国银行」、转入为「支付宝」
- **WHEN** 点「转入账户」卡并在 sheet 里选「花呗」
- **THEN** sheet 标题为「选择转入账户」、无分段，转入回填为「花呗」
- **AND** 转出仍为「中国银行」，金额、日期、描述、保存按钮状态不变

#### Scenario: 不引入互换手势

- **GIVEN** 两卡都已选好账户
- **WHEN** 查看两卡之间区域
- **THEN** 不存在 ⇅ 互换按钮或长按互换手势
- **AND** 改任一侧只能点对应卡片

#### Scenario: 零新依赖与零改表

- **GIVEN** 本批落地后
- **WHEN** 核对 Gradle 依赖与 `AppDatabase.version`
- **THEN** 依赖清单与 v0.2.59 逐项一致、数据库版本仍为 8

**理由**：支出/收入态靠默认账户兜底，账户是低频；转账态转出与转入都是
必填主字段，没有默认值可猜。把主字段折进 chip 是第 80 批的外推错误，
真机反馈后按一羽「两张大白卡」的观感还原，但不借卡片堆叠、不新增互换手势。

---

### Requirement: 账户选择面板展示品牌图标与卡种

账户选择 SHALL 复用 `ui/components/AccountSelectDialog` **唯一通用出口**，
记一笔账户 chip、转账两张账户卡、模板与周期规则表单的转出/转入行、
明细筛选（含统计账户排行下钻）SHALL 全部调用它，
MUST NOT 再存在第二份账户下拉或第二套账户网格。
第 84 批：该出口 SHALL 以 `ModalBottomSheet` 呈现，
顶部 SHALL 只有「标题 + 一枚布局轮换图标 + 当前：xxx」一行，
MUST NOT 再出现叉号关闭按钮、搜索框或并排分段 chip；
关闭由 sheet 自带的点遮罩 / 下滑 / 系统返回三种路径承担。
每格 SHALL 复用项目既有 `AccountIconBox`（预制品牌 / 自定义 / 中性首字回退），
图标尺寸 SHALL 为 **44dp**；卡种角标 SHALL 按图标尺寸等比放大
（`size * 0.4`，约 17dp，字号 `size * 0.5`），MUST NOT 再用
12dp / 7sp 的「储 / 信」小圆。
面板与转账两卡 MUST NOT 显示账户余额；卡号后四位与卡种 SHALL 降为次要小字
（形如 `尾号 1122 · 储蓄卡 · CNY`），由全站唯一组合点
`ui.components.accountSecondaryLabel` 生成。
**第 84 批**：账户搜索框整体下线，同名卡 SHALL 仅由该次要行区分，
`cardLast4` MUST NOT 被连带删除。
`allowNone` 的「不指定账户 / 全部账户」SHALL 与真实账户同款 tile
收进**网格第一格**（灰圆「—」+ 标签），MUST NOT 再单独占一条整行横幅；
分组视图里它 SHALL 排在所有 `AccountType` 组标题之前。
归档项由调用方决定是否过滤，组件不过滤。
MUST NOT 为对齐截图新增 Gradle 依赖或图标资源
（轮换图标用既有 `Icons.Filled.List` + Compose `Canvas` 自绘，零新增 drawable）。

#### Scenario: 一眼分储信

- **GIVEN** 用户有「工商银行」储蓄卡与「招商银行」信用卡
- **WHEN** 打开任一账户选择器
- **THEN** 每格有 44dp 品牌图标与放大角标，次要行显示「尾号 xxxx · 储蓄卡 / 信用卡」
- **AND** 不出现余额数字、搜索框与叉号，MUST NOT 只剩纯文本 + 12dp 小角标

#### Scenario: 不指定收进网格第一格

- **GIVEN** 模板表单或明细筛选（`allowNone = true`）
- **WHEN** 打开账户选择器
- **THEN** 网格第一格是「不指定账户 / 全部账户」灰圆 tile，与真实账户等高同宽
- **AND** MUST NOT 再出现一条独立的整行横幅

#### Scenario: 自定义图标也走同一位置

- **GIVEN** 某账户在编辑页导入了自定义 PNG
- **WHEN** 打开账户选择器 / 资产页 / 排序页 / 模板预览 / 明细筛选
- **THEN** 各处都显示该自定义图标，尺寸 / 角标与预制一致
- **AND** 导入失败或文件缺失时回退中性圆 + 中文首字，MUST NOT 显示空白

#### Scenario: 记一笔转账仍锁定目标

- **GIVEN** 转账态点「转出账户」卡
- **WHEN** 选择一张卡
- **THEN** 只写回 `fromAccountId`，`toAccountId` 不变，弹层关闭
- **AND** 弹层内 MUST NOT 再出现「转出账户 / 转入账户」分段

## ADDED Requirements

---

---

### Requirement: 账户可关联并导入本机图标

`AccountEntity` SHALL 提供 `iconRef: String?`（`accounts` 表 version 9），
取值 SHALL 为 `null` / `auto`（按账户名反查 `AccountTemplates` 自动推断）、
**第 98 批**：`auto` 反查 SHALL 精确优先；账户名带「信用卡 / 储蓄卡 / 借记卡」
而模板名不带时，SHALL 经 `stripCardKind` 归一后再反查一次，
MUST NOT 退回中性圆图标。归一 SHALL 只用于反查，不改写账户名。
`preset:<iconKey>`（显式关联预制品牌，改名 MUST NOT 丢）、
`custom:<uuid>`（本机导入）。编辑账户 SHALL 随「保存」一次写回该列，
MUST NOT 分两次事务导致图标与元信息不一致。
账户编辑页 SHALL 提供「预置（26 项网格）/ 导入 PNG / 自动」三入口；
预置网格 SHALL 用编译期 `AccountIconCatalog.drawableFor` 常量表，
MUST NOT 用运行时字符串反射（T14）。

导入 SHALL 复用既有 SAF `ActivityResultContracts.OpenDocument()` +
`contentResolver.openInputStream`，只收**透明底 PNG**；
无透明区域的图片 SHALL 被拒绝并给出可读提示，MUST NOT 做自动抠图。
生成物 SHALL 与第 64 批 26 个预置账户 PNG 同构：
128×128、白圆底、中央 104px 徽记（第 112 批修订：原「56% 内缩、统一单色剪影」
为第 64/82 批旧口径，已由第 65 批预制放大与第 111 批保留原色取代），
写进应用私有 `filesDir/account-icons/`，**不进备份、不随 APK 分发**。
导入图标与预制图标 SHALL 共用同一 `AccountIconBox` 尺寸 / 容器 / 角标。
**分类自定义图标入口本批 MUST NOT 提供**；`CategoryIconCatalog`、
90 个 Tabler drawable 与 `default_categories.json` SHALL 零改动
（使用者第 3 项：后续需要时直接发新版追加 Tabler 预置资源）。

`Migrations.ALL` SHALL 保持空数组（使用者明确测试数据、卸载重装）；
备份 DTO SHALL NOT 扩该字段，导出 / 导入后 SHALL 回退自动图标，
CSV / Firefly 导入新建账户 SHALL 用默认 `null`。

#### Scenario: 改名不丢图标

- **GIVEN** 账户「工商银行」在编辑页显式关联 `preset:icbc`
- **WHEN** 把名称改成「我的工资卡」并保存
- **THEN** 图标仍是中国工商银行徽记，MUST NOT 回退成中文首字

#### Scenario: 导入与预制并排

- **GIVEN** 用户导入一张透明底 PNG 给某账户
- **WHEN** 在账户 sheet 与预置品牌账户并排查看
- **THEN** 两者同为 128×128 白圆底、同尺寸、同角标，观感一致
- **AND** 单色剪影 MUST NOT 被写成「与 Tabler 线性笔画同款」（如实登记差异）

#### Scenario: 非透明图被明确拒绝

- **GIVEN** 用户选了一张无透明区域的普通照片
- **WHEN** 确认导入
- **THEN** 显示「请使用透明底 PNG，App 不做自动抠图」，图标保持原值

#### Scenario: 不进备份

- **GIVEN** 用户导出备份后在另一设备恢复
- **WHEN** 查看该账户图标
- **THEN** 回退按账户名自动推断，MUST NOT 因私有目录文件缺失而崩溃或空白

#### Scenario: 升表卸载重装

- **GIVEN** 设备已装 v0.2.60
- **WHEN** 直接覆盖安装 v0.2.61
- **THEN** 开库失败（version 9 且无 Migration），属已知口径
- **AND** 交付说明 MUST 写明「卸载重装，装之前先导出备份」

---

### Requirement: 账户选择器提供全局与分组两种布局

`AccountSelectDialog` 标题栏右侧 SHALL 提供**且仅提供一枚**图标按钮，
点一下 SHALL 在两种布局间轮换（`AccountPickerLayout.GLOBAL` ↔ `GROUPED`），
MUST NOT 再出现两枚并排的分段 chip、MUST NOT 弹二级菜单、
MUST NOT 引入第三种布局、MUST NOT 改任何落库排序字段。
图标 SHALL 显示**当前模式**且两种模式用不同图形区分：
`GLOBAL` 用既有 `Icons.Filled.List`（三横线），
`GROUPED` 用 `Canvas` 自绘 2×2 圆角方块；
`contentDescription` SHALL 写明「当前 X，点击切换到 Y」供 TalkBack 使用。
默认 SHALL 为 `GLOBAL`。两种布局 SHALL 共用同一份账户数据。

- `GLOBAL` SHALL 按 `quickOrder` 全局排序、不分 `AccountType`、归档沉底，
  与「全部账户排序」独立页及记一笔既有候选顺序完全一致。
- `GROUPED` SHALL 按 `AccountType` 固定组序
  `ASSET → LIABILITY → PREPAID → INVESTMENT` 分组，
  **组内 SHALL 按 `sortOrder` 继承资产页分组排序**，组间标题复用
  `AccountType.displayName()`；MUST NOT 把 `quickOrder` 混进分组视图。
- 切换后同一账户在两种视图中位置不同 SHALL 视为**预期行为**，MUST NOT 被
  「统一排序」修掉（活文档 §1753 两套排序分离的既有铁律）。

布局选择 SHALL 跨启动持久化于 `LedgerPrefs.accountPickerLayout`
（`"global"` / `"grouped"`，未设置或非法值回退 `"global"`），
由 `rememberAccountPickerLayout()` 统一读写；SHALL NOT 进 Room、
SHALL NOT 进备份 DTO、SHALL NOT 触发 Migration，
`AppDatabase.version` 仍 SHALL 为 9、`Migrations.ALL` 仍为空数组。
**第 84 批修订**：原文「MUST NOT 引入 `ModalBottomSheet`（T12）」作废——
该禁令只是记一笔低频项 sheet 的局部惯例，统计页 `StatsDrillSheet` 自第 69 批
起已用 `ModalBottomSheet` 并写进 `category-stats` 主 spec；
本选择器按使用者 1B 拍板改用 `ModalBottomSheet`，
MUST NOT 再自己补遮罩 `clickable`（会与 sheet 自带 scrim 抢事件）。
长按拖拽（§3.1）与新增依赖仍 MUST NOT。

#### Scenario: 两种顺序各自正确

- **GIVEN** 在「全部账户排序」页把信用卡 A 排到第一、资产页把储蓄卡 B 排到资产组第一
- **WHEN** 打开账户选择器看全局视图，再点右上角图标切到分组视图
- **THEN** 全局视图第一项是 A；分组视图「资产账户」组第一项是 B
- **AND** 再点一次图标切回全局仍是 A，`sortOrder` 与 `quickOrder` 两列均零变化

#### Scenario: 跨启动记住

- **GIVEN** 点图标切到分组视图并关闭弹层
- **WHEN** 杀掉进程重启 App、再打开任一账户选择器
- **THEN** 仍是分组视图，右上角图标是 2×2 方块
- **AND** 换设备 / 清数据后回退默认全局视图与三横线图标

#### Scenario: 图标轮换与状态自解释

- **GIVEN** 当前为全局视图
- **WHEN** 查看标题栏右侧
- **THEN** 只有一枚三横线图标，无文字分段、无叉号、无搜索框
- **WHEN** 点一下
- **THEN** 立刻变为带 `AccountType` 组标题的分组视图，图标变为 2×2 方块


---

### Requirement: 模板与周期规则复用通用分类与账户选择器

模板与周期规则共用的 `QuickEntryForm` SHALL 以整行 `›` 入口
（标签列 + 值 + `›`）打开通用选择器：分类走 `CategorySelectDialog`，
转出 / 转入账户走 `AccountSelectDialog`。
`DropdownSelector` SHALL 从全仓下线，MUST NOT 再出现任何下拉式分类/账户选择。
账户选择 SHALL 支持「不指定账户」（`allowNone`），
选中后 SHALL 能把已有账户改回 `null`，MUST NOT 迫使使用者重建模板或周期规则；
`QuickEntryForm` SHALL 接收 `List<AccountEntity>` 而非 `List<Pair<Long,String>>`，
以便通用选择器显示图标、卡种与卡号尾号。
保存时的分类类型校验、周期规则账户必填校验、转账两账户不同校验 SHALL 零改动。
统计页无独立账户筛选入口，账户排行下钻 SHALL 继续经
`DetailViewModel.filterByAccount` 落到明细 `FilterSheet`，
该面板的账户条件 SHALL 同样走 `AccountSelectDialog`
（`allowNone = true`，`noneLabel = "全部账户"`，归档项不进选择器）。
**第 84 批修订**：四处入口打开的账户选择器 SHALL 是同一份
`ModalBottomSheet`（单枚图标轮换、无叉号 / 无搜索 / 不指定入网格），
MUST NOT 出现「双布局分段」字样或第二套壳。

#### Scenario: 周期规则改回不指定账户

- **GIVEN** 编辑一条周期规则，转出账户原为「工商银行 (1122)」
- **WHEN** 点转出账户行 → 点网格第一格「不指定账户」→ 保存
- **THEN** 保存被既有必填校验拦下并给出「请选择转出账户」
- **AND** 表单上值确实变成「不指定」，MUST NOT 还卡着旧账户无法清空

#### Scenario: 模板账户可留空

- **GIVEN** 新建一个模板（草稿语义，账户可留空）
- **WHEN** 点网格第一格「不指定账户」并保存
- **THEN** 保存成功，`fromAccountId = null`，生成流水时由默认账户兜底

#### Scenario: 统计下钻与明细同一面板

- **GIVEN** 从统计页账户排行点某账户下钻到明细
- **WHEN** 打开筛选面板的「账户」行
- **THEN** 出现与记一笔同款的通用账户选择器（单枚图标轮换的 `ModalBottomSheet`）
- **AND** 点网格第一格「全部账户」清空该筛选条件

## ADDED Requirements


---

---

### Requirement: 账户选择器采用原生底部弹层与单枚图标轮换

`AccountSelectDialog` SHALL 以
`ModalBottomSheet`（`@OptIn(ExperimentalMaterial3Api::class)`）为壳，
`containerColor = LedgerColors.CardSurface`，保留默认 drag handle。

**第 85 批修订（真机回归，修 bug）**：SHALL 传
`sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`。
默认三态 `Hidden / PartiallyExpanded / Expanded` 会让下滑与系统返回
**只退回半屏而不关闭**，并与内部 `LazyColumn` 的嵌套滚动互相拉扯，
真机表现为「上滑展开后下滑收不起来、一上一下卡住」。
去掉中间档后：打开即全展开，列表到顶后下滑直接 dismiss，
**系统返回手势 SHALL 直接关闭弹层，MUST NOT 回到半屏态**。
MUST NOT 手写 `NestedScrollConnection`（§7.7 手势坑）、
MUST NOT 回退默认三态、MUST NOT 给 `LazyColumn` 设
`userScrollEnabled = false`（会把账户多时的滚动功能改没了）。
第 84 批 design 决策 1「不传自定义 sheetState」的结论据此作废，
归档 delta 保持原样作历史快照，本条为当前生效语义。

关闭 SHALL 由组件自带的三条路径承担，MUST NOT 再自定义叉号按钮或遮罩点击层：

- 点遮罩（scrim）
- 下滑弹层（swipe to dismiss）——使用者第 84 批 1B 明确要这个手势
- 系统返回键 / 侧滑返回手势
- 点任一账户或「不指定」tile 后 SHALL 立即写回并关闭

顶部 SHALL 只有一行：标题（`titleMedium`）+
一枚 24dp 布局轮换图标按钮 + 下一行「当前：xxx」（`labelSmall`，
使用者第 2 项明确保留）。MUST NOT 出现
`Icons.Filled.Close` 叉号、`OutlinedTextField` 搜索框、
`FilterChip` 分段或任何独立整行的「不指定」横幅。

内容 SHALL 用 `LazyColumn` + `chunked(2)` 的 `Row(weight(1f))` 两列网格，
组标题以 `item {}` 插入；MUST NOT 用 `LazyVerticalGrid`（T12 / §7.3）、
MUST NOT 用 `Column + verticalScroll`（与 sheet 下滑手势抢滚动），
MUST NOT 新做长按拖拽（§3.1，排序仍走「全部账户排序」独立页）。
`ModalBottomSheet` 与 `Dialog` 嵌套 SHALL 沿用项目既有先例
（`FilterSheet` 内已嵌 `CategorySelectDialog`），MUST NOT 为此改 4 个调用点的容器。

**零新增依赖 / 零新增权限 / 零新增图标资源**：
`ModalBottomSheet` 来自已在用的 `androidx.compose.material3:material3`
（BOM 2026.06.00），`Icons.Filled.List` 来自已在用的 material-icons-core，
分组图标是 `Canvas` 自绘矩形；MUST NOT 加 `material-icons-extended`、
MUST NOT 加图片加载库、MUST NOT 新增 drawable、MUST NOT 声明 `INTERNET`。
`AppDatabase.version` 仍 SHALL 为 9，本批 SHALL 可直接覆盖 v0.2.62。

#### Scenario: 三种关闭路径都可用

- **GIVEN** 记一笔（或模板 / 周期 / 明细筛选）打开账户选择器
- **WHEN** 分别用系统返回手势、点上方灰色遮罩、向下滑弹层
- **THEN** 三次都能关闭弹层且未选中任何账户
- **WHEN** 再点一张账户
- **THEN** 写回对应 id 并关闭，MUST NOT 出现「关不掉」或双击才关

#### Scenario: 上滑展开后一次下滑即关闭（第 85 批回归）

- **GIVEN** 账户数量多到弹层内容可滚动
- **WHEN** 打开弹层、上滑展开到全屏、再从标题栏或 drag handle 向下滑一次
- **THEN** 弹层直接关闭，MUST NOT 停在半屏态或出现「一上一下」来回弹
- **WHEN** 列表滚到中间时向下滑
- **THEN** 先滚动列表，滚到顶部后手势交给 sheet，继续下滑即关闭

#### Scenario: 系统返回直接关闭而非回半屏（第 85 批回归）

- **GIVEN** 弹层处于全展开状态
- **WHEN** 用系统返回键或侧滑返回手势
- **THEN** 弹层直接关闭并回到调用页，MUST NOT 先退回半屏再要求第二次返回
- **AND** 点遮罩、下滑两条路径行为一致

#### Scenario: 顶部只有一行控件

- **GIVEN** 打开任一账户选择器
- **WHEN** 查看网格上方
- **THEN** 只有标题 + 一枚图标 + 「当前：xxx」灰字
- **AND** MUST NOT 出现「全局排序 / 按类型分组」两枚 chip、搜索框或叉号
- **AND** 「不指定 / 全部账户」在网格第一格而非独立横幅

#### Scenario: 依赖与权限零变化

- **GIVEN** v0.2.62 的依赖清单与 `AndroidManifest.xml`
- **WHEN** 构建 v0.2.63
- **THEN** 两者逐项一致，`app/build.gradle.kts` 无新增 implementation，
  Manifest 无新增 `uses-permission`，`app/src/main/res/drawable/` 数量不变

---

### Requirement: 虚拟账本以标签视图实现且切换不带录入归属

应用 SHALL 提供「虚拟账本」能力：每个虚拟账本对应一条统一前缀标签 `台账:<名称>`
与一个独立只读视图，MUST NOT 引入 `bookId`、账本维度、互斥归属或第二个数据库。
第 93 批修订：切换器 SHALL **只在明细页月份卡标题行占一枚 36dp 图标按钮**，
MUST NOT 在 4 个主 Tab 常驻一整行、MUST NOT 自带状态栏避让容器与说明文字；
资产 / 统计 / 设置三个 Tab 不显示。状态栏避让由 Scaffold 的薄 topBar 统一处理。
切换器 SHALL **只切浏览范围，MUST NOT 携带录入归属**，默认永远回主账本且
MUST NOT 跨启动记忆。记一笔中央 `+` 按钮与自动记账入口 SHALL 永远落主账本，
MUST NOT 感知当前虚拟账本。

#### Scenario: 切换不影响自动记账

- **GIVEN** 用户从切换器进入「结婚礼金」台账页后返回，或停留在任一虚拟账本视图
- **WHEN** 通过系统分享把一笔支付宝消费原文送入自动记账
- **THEN** 该流水仍落在主账本，不带 `台账:` 标签、不勾不计入收支
- **AND** 主账本收支统计如实包含这笔消费

#### Scenario: 零改表可覆盖安装

- **GIVEN** 用户已安装 v0.2.69
- **WHEN** 覆盖安装本批版本
- **THEN** 既有流水、账户、标签与备份格式全部不变
- **AND** Room version 仍为 9，不注册 Migration、不新增 Entity

---

### Requirement: 台账页按人核算往来且录入自动带不计入

第 94 批修订：台账页 SHALL 按 `counterparty` 分组显示方向与净额，并提供**由场景
模板决定**的录入入口（礼金模板为「记收礼 / 记还礼」，专项支出模板只给一个
「记支出」）。MUST NOT 在页面里写死礼金专用文案或按钮。
台账聚合 SQL MUST NOT 过滤 `excludeFromStats`，SHALL 分别 SUM `INCOME` 与
`EXPENSE` 方向金额并带 `currencyCode` 条件；净额 = 收 − 还，SHALL NOT 设置
「结清」状态。总览卡 / 分段标签 / 按人卡的措辞 SHALL 全部取自模板。
台账录入 SHALL 自动带入本账本标签、「不计入收支」开关与模板给出的分类 id，
MUST NOT 预填账户 id、MUST NOT 要求用户逐笔手选分类。
设置页 SHALL 提供新建 / 重命名 / 归档 / 排序与「台账记录不计入收支」总开关（默认开）。
台账页 SHALL 另按「台账页提供总览、分段与记录维护」提供分段、总览与记录维护能力。

#### Scenario: 礼金不虚高

- **GIVEN** 用户新建虚拟账本「结婚礼金」
- **WHEN** 点「记收礼」填对方张三与 500 元并保存
- **THEN** 流水带 `台账:结婚礼金` 标签且 `excludeFromStats = true`
- **AND** 主账本月度收入、支出与预算合计均不含这笔
- **AND** 台账页张三一行显示 收 500.00 / 还 0.00 / 待还 500.00（分类已自动带入，无需手选）

#### Scenario: 改名不丢历史

- **GIVEN** 「结婚礼金」下已有若干流水
- **WHEN** 在设置页把视图改名为「婚礼往来」
- **THEN** 绑定标签保持 `台账:结婚礼金` 不变，历史流水仍归入该视图

---

### Requirement: 台账流水在主账本明细可见且带不计入标记

第 93 批修订：撤回第 91 批「默认排除台账记录」。明细分页查询 SHALL 原样返回
带 `台账:%` 标签的流水，MUST NOT 在 SQL 里追加任何排除条件、MUST NOT 改变方法
签名、`RecordFilter` 结构或 Paging 调用链。台账记录与常规流水的区别由
`excludeFromStats` 标记呈现；统计、预算、趋势等报表聚合继续过滤该列，
因此月度收入 SHALL NOT 因台账流水虚高。明细列表 MUST NOT 用
`excludeFromStats` 过滤记录本身。

#### Scenario: 台账流水在主账本可查可改

- **GIVEN** 「结婚礼金」台账下已有一笔收礼流水
- **WHEN** 用户切回主账本明细页（未做任何筛选）
- **THEN** 该流水出现在明细列表中，并显示不计入收支标记
- **AND** 点该行可进入只读详情页并解锁进入编辑，或走台账页行内删除
- **AND** 主账本月度收入合计仍不含这笔

---

### Requirement: 台账预填与标签新建 MUST 在同一次状态赋值内完成

第 92 批修订：`RecordEditorViewModel.load()` 内部是带多个 DAO suspend 的协程，
会整体赋值 `EditorState`。虚拟台账预填（类型 / 标签 / 不计入）SHALL 作为 `load()`
参数传入，并在**同一协程内、构造完 `EditorState` 之后**一次性合并；
MUST NOT 由 Composable 在 `load()` 之外同步调用，否则会被后续整体赋值覆盖，
产出的流水不带 `台账:` 标签（台账视图查不到，主账本明细却会显示）。
预填 type 为 INCOME 时，分类 SHALL 取该 type 下启用且未归档的一级，
MUST NOT 沿用默认 EXPENSE 分类（会被「分类与收支类型不一致」拦截）。

第 94 批修订：当调用方给出 `presetCategoryId` 时，分类 SHALL **按该 id 精确
命中**，只校验分类存在且 `type` 与预填后的收支类型一致，**不要求 `enabled`**；
失效时才回退到上一段的「第一个启用一级」。命中二级分类时 `expandedRootId`
SHALL 指向其父一级。保存校验同样只查存在 + type 一致，因此清单中默认停用的
「人情社交 / 礼金」(9001) 与「其他收入 / 红包收入」(34004) 可被自动预填，
MUST NOT 为启用它们而改清单 / 改停用一级断言。

标签选择器新建 SHALL 走 `addPickedTag` 纯函数出口，chip 名单 SHALL 用
`visibleTagNames(已有名, picked)` 合并渲染，使新建项**即时可见且可反选**；
MUST NOT 只渲染数据库已有标签。新建标签 SHALL 通过既有 `bindTags` 按名落库。

#### Scenario: 台账录入产出的流水进入台账视图

- **GIVEN** 用户在「结婚礼金」台账页点「记收礼」
- **WHEN** 填对方张三与 500 元并保存
- **THEN** 流水带 `台账:结婚礼金` 标签且 `excludeFromStats = true`
- **AND** 台账页按人出现张三一行，主账本明细可见这笔且带不计入收支标记
- **AND** 不出现「分类与收支类型不一致」错误

#### Scenario: 新建标签即时可见

- **GIVEN** 记一笔里打开标签选择器，输入一个数据库里没有的名字
- **WHEN** 点新建按钮
- **THEN** 上方 chip 区立刻出现该名字且为选中态，点一下可取消
- **WHEN** 点确定并保存流水
- **THEN** 该标签随流水落库，再次打开选择器时出现在已有标签中

---

### Requirement: 台账页提供总览、分段与记录维护

第 93 批：台账页 SHALL 由五块组成，MUST NOT 把录入按钮与流水混在同一条滚动列表里：
标题行（返回 / 名称）、总览卡、分段 chip、内容区、底部固定录入区。
总览卡 SHALL 显示本台账的方向合计与净额 / 笔数，措辞由场景模板给出，
由 `partyTotals` 结果在页内汇总得出，MUST NOT 给统计模块新增台账 scope 或
新开聚合分支。分段 SHALL 提供模板命名的汇总段与「流水」两段；
流水段按 `localDate` 分组并给出当日方向小计。底部录入区 SHALL 固定不随列表
滚动，按钮数量与文案 SHALL 由模板决定（专项支出模板只有一个按钮）。

台账流水行 SHALL 可点进全屏 `RecordEditorDialog` 编辑态（不带任何预填），
行尾 SHALL 提供删除入口：二次确认后走既有 `LedgerRepository.deleteRecord`
（移入回收站 + 标签快照 + 余额重算），MUST NOT 新开写余额分支。
删除事务 SHALL 跑在 LifecycleOwner 级 scope，MUST NOT 放进 `LaunchedEffect`
或弹层局部 `rememberCoroutineScope`（第 89 批「coroutine scope left the composition」坑）。

#### Scenario: 记错了能改能删

- **GIVEN** 台账页「流水」段有一笔金额填错的记录
- **WHEN** 点该行
- **THEN** 打开全屏记一笔编辑态，金额 / 对方 / 标签 / 不计入开关均可修改
- **WHEN** 改回台账页点行尾删除并确认
- **THEN** 记录进入回收站、账户余额自动重算、台账总览与按人汇总同步刷新
- **AND** 不出现 `The coroutine scope left the composition`

#### Scenario: 新增与列表分离

- **GIVEN** 台账页已有数十笔流水
- **WHEN** 上下滚动「流水」段
- **THEN**「记收礼 / 记还礼」始终固定在底部，不随列表滚动
- **AND** 切到「往来汇总」只显示按人卡片，不夹杂流水行

---

### Requirement: 虚拟账本场景模板决定录入文案与预填分类

第 94 批：虚拟账本 SHALL 是**通用容器**，由场景模板决定录入按钮、汇总措辞与
预填分类，MUST NOT 把「记收礼 / 记还礼 / 待还 / 往来汇总」写死成全站行为。
MUST 提供三种模板：`人情往来`（双向、内置分类 34004 / 9001）、
`专项支出`（仅支出、无内置分类）、`自定义`（双向、无内置分类）。

`VirtualBook` 定义 SHALL 新增 `template` 与 `defaultCategoryId` 两个字段，
仍只存 SharedPreferences、零改表、不进备份 DTO。编码扩为 7 段，
旧 5 段数据（第 91～93 批）SHALL 仍能解码且 `template` 回退礼金模板，
历史台账行为零回归；非法模板 id SHALL 由 `normalize()` 回退礼金模板。

第 95 批修订：新建 SHALL 在**独立「新建虚拟账本」页**进行（名称 + 模板 chip +
说明 + 创建），由列表页右上角「+」进入；列表页 MUST NOT 再内嵌新建表单。
已建视图 SHALL 提供「配置」改模板，非礼金模板 SHALL 可设**一次默认分类**，
之后每笔录入自动带入，MUST NOT 要求逐笔手选。
切到礼金模板时 SHALL 清掉自定义默认分类，避免两套口径并存。
设置页 MUST NOT 再出现「主账本明细默认不显示」「从左上角切换器进入」等
第 93 批已失效的描述。

模板 MUST NOT 改变以下口径：记账仍落主账本、切换不带录入归属、
台账记录不计入主账本收支、自动记账永远落主账本、零 `bookId`、零统计 scope。

#### Scenario: 新建装修台账不再出现礼金文案

- **GIVEN** 用户在设置页选「专项支出」模板，新建名为「装修」的视图并设默认分类
- **WHEN** 从明细页账本图标进入该视图
- **THEN** 底部只有一枚「记支出」按钮，总览与分段显示「支出 / 净支出 / 汇总」
- **AND** 点「记支出」打开的记一笔已带该默认分类，无需再选分类
- **AND** 流水仍带 `台账:装修` 标签、勾「不计入收支」，主账本明细可见

#### Scenario: 礼金模板自动带对分类

- **GIVEN** 一个礼金模板视图「结婚礼金」
- **WHEN** 点「记收礼」
- **THEN** 记一笔预填 INCOME + 分类「其他收入 > 红包收入」(34004)，虽该分类默认停用
- **AND** 直接保存成功，不出现「分类与收支类型不一致」
- **WHEN** 点「记还礼」
- **THEN** 预填 EXPENSE + 分类「人情社交 > 礼金」(9001)

#### Scenario: 旧视图不丢

- **GIVEN** 用户从 v0.2.72 覆盖安装，本机已有第 91 批建的老视图（5 段编码）
- **WHEN** 打开设置页虚拟账本列表
- **THEN** 老视图仍在，模板为「人情往来」，行为与升级前一致

---

### Requirement: 虚拟账本列表页收拢操作且删除只删视图定义

第 95 批：虚拟账本列表页 SHALL 只呈现总开关、已建视图卡片与右上角「+」，
每卡片的操作 SHALL 收进右侧「⋮」菜单，一行放下，与账户列表同款。菜单 MUST
含 查看 / 配置 / 重命名 / 归档(恢复) / 上移 / 下移 / 删除 七项。

`VirtualBookStore.remove(id)` SHALL **只删 prefs 里的视图定义**，
MUST NOT 删除或修改任何 `records` 行、MUST NOT 触碰 `LedgerRepository` /
DAO / 回收站。流水仍带 `台账:<name>` 标签，主账本明细照常可见；
由于 `tagFor(name)` 由名字稳定派生，新建同名视图 SHALL 能重新聚合历史流水。

删除确认弹窗 SHALL 明确写出「不会删除任何已记流水」「以后新建一个同名视图
即可重新聚合查看」，MUST NOT 让用户误以为删除会丢账。删除触发 SHALL 复用
第 60 批 Q2A 的 `pendingDelete + LaunchedEffect(menu)` 解耦写法，避免
DropdownMenu 的 Popup dismiss 与 AlertDialog 新窗口同帧竞争导致「点删除没弹窗」。

#### Scenario: 删了视图流水还在

- **GIVEN** 虚拟账本「结婚礼金」下已有 3 笔带 `台账:结婚礼金` 标签的流水
- **WHEN** 在列表页 ⋮ → 删除 → 确认弹窗点「确认删除」
- **THEN** 弹窗写明不删流水、可同名重建
- **AND** 3 笔流水仍在主账本明细可见，带「不计入收支」标记，余额不变
- **WHEN** 再新建一个同名「结婚礼金」视图
- **THEN** 台账页重新聚合出这 3 笔

#### Scenario: 新建与列表不混在一屏

- **GIVEN** 用户在「设置 → 虚拟账本」
- **WHEN** 进入该页
- **THEN** 页面只有总开关与已建视图列表，没有名称输入框
- **WHEN** 点右上角「+」
- **THEN** 跳到独立「新建虚拟账本」页，创建成功后回到列表

---

### Requirement: 设置主菜单按功能分组

第 95 批曾用 4 个小节标题给 8 张平铺卡分组；第 96 批用户反馈「组标题是冗余信息」，
**小节标题全部撤销**，改为通过**层级**解决混乱，不再靠视觉分组掩饰。

判据（MUST 写进 design，避免凭感觉排）：

- **一级**只放「用户会主动找、且是完整独立功能域」的入口，**恰好 6 张卡**：
  数据与备份 / 自动记账·文本诊断 / 记账配置 / 虚拟账本 / 偏好 / 安全；
  「关于」保持纯文字，不做卡片。一级 MUST NOT 出现任何 `SectionTitle`。
- **二级「记账配置」**：分类 / 标签 / 模板与周期 / 规则 / 预算 五项平铺，
  都是「怎么记一笔」的元数据，低频调整。
- **二级「数据与备份」**：原有备份 / CSV / 导入 / Firefly III / 快照之外，
  迁入**回收站**与**账本健康自检**（二者管的是已删数据与诊断，不是记账配置）。
- **虚拟账本留一级**：它是「怎么看一组账」，与「怎么记一笔」不同域。

所有 route 字符串（含刻意为兼容保留的 `"ledger"`）MUST 逐字不变，
只改「谁在哪个层级调用」；MUST NOT 改 `TextIntakeActivity` 内部入口行为、
MUST NOT 动 4 Tab 骨架、MUST NOT 删任何二级页。

#### Scenario: 六张一级卡无组标题

- **GIVEN** 用户打开设置 Tab
- **WHEN** 看第一屏
- **THEN** 没有分组小节标题，只有 6 张入口卡 + 底部隐私基线文字
- **AND** 看不到「标签管理」「规则列表」「回收站」这些已收进二级的入口

#### Scenario: 同类入口归到同一层级

- **GIVEN** 用户点「记账配置」
- **WHEN** 二级页展开
- **THEN** 分类 / 标签 / 模板与周期 / 规则 / 预算 五项并列可达
- **WHEN** 点「数据与备份」
- **THEN** 除原有导出导入外，可进「回收站」、可跑「账本健康自检」

#### Scenario: 路由零回归

- **GIVEN** 第 96 批重排后
- **WHEN** 逐项点开 6 张一级卡与两个二级页的全部入口
- **THEN** 全部可达，NavHost 里 `ledger` / `tags` / `bulk` / `trash` /
  `templates` / `budgets` / `categories` / `backup` 八个 route 字符串与
  v0.2.74 一致
- **AND** 「关于」仍显示原隐私基线文案
---

### Requirement: 设置入口层级改动由静态脚本守住

第 96 批：新增 `scripts/check_settings_menu.py`，把第 95 批散落在
`check_virtual_books.py` 里的设置菜单断言统一收口。脚本 MUST：

- 断言一级 `SettingsScreen` 无 `SectionTitle`、含 6 张卡的 route 与标题
- 断言 `tags` / `bulk` / `trash` / `categories` / `templates` / `budgets`
  MUST NOT 直接出现在一级
- 断言 `RecordConfigSettingsScreen` 含五项元数据入口、MUST NOT 混入
  `runHealthCheck` / `settingsVm()`
- 断言 `BackupSettingsScreen` 含 `onOpenTrash` / 回收站卡片 / 健康自检
- 断言 `LedgerApp` 八个 route 字符串逐字仍在

脚本 MUST 注册进 `build.yml` 的静态检查步骤。第 95 批的旧断言
（4 个分组标题 + 8 个一级 route）MUST 从 `check_virtual_books.py` 移除，
否则会与第 96 批结论互相打架。

#### Scenario: 层级回退会被拦下

- **GIVEN** 有人把「标签管理」重新加回设置一级
- **WHEN** 跑 `check_settings_menu.py`
- **THEN** 报 `元数据/数据入口 MUST 收进二级` 并 FAIL

### Requirement: 交易详情时间精度与按类型字段渲染

**第 99 批**：只读交易详情页 SHALL 由 `core/RecordTimeText` 统一产出时间文本
（MUST NOT 在 UI 层自行拼 `Instant`/格式化串）。带外部来源
（`importSource` 非空：自动记账 / CSV / Firefly）的记录 SHALL 显示
`yyyy-MM-dd HH:mm:ss`，与支付宝凭证的秒级时间对得上；手动记一笔
SHALL 仍显示 `yyyy-MM-dd HH:mm`，MUST NOT 造出无业务含义的假秒精度。
`RecordEntity.timestamp` 是毫秒 `Long`，本条**不改列、不改备份 DTO**。

只读详情页 SHALL 按 `RecordType` **整块渲染**字段：

| 类型 | MUST 显示 |
|---|---|
| EXPENSE | 分类、付款账户（`fromAccount`） |
| INCOME | 分类、入账账户（`toAccount`） |
| TRANSFER | 转出账户、转入账户；MUST NOT 显示分类行 |
| SETTLEMENT | 入账账户；分类仅在有值时显示 |

语义上不存在的字段 MUST NOT 渲染，**连标签都不显示**，MUST NOT 保留一行
`-` / `—` 占位（原「支出 / 转出账户」「收入 / 转入账户」两行平铺即此问题）。
交易对方 / 描述 / 备注等通用字段 SHALL 仅在有值时显示。
附加金额三行 SHALL 也按类型收紧：优惠仅 EXPENSE、手续费仅 TRANSFER。
本条**只作用只读详情页**，`RecordEditorDialog` 编辑态 MUST 保留全部字段，
以便用户改交易类型后仍可选到相应账户。

#### Scenario: 支出详情不出现转入账户

- **GIVEN** 一笔 EXPENSE，`toAccountId = null`
- **WHEN** 点进只读交易详情
- **THEN** 只出现「付款账户」，MUST NOT 出现「收入 / 转入账户」或任何占位行
- **AND** 若为自动记账来源，时间显示到秒且与原文 `支付时间` 一致

#### Scenario: 编辑态仍可改类型

- **GIVEN** 只读详情页里一笔 EXPENSE
- **WHEN** 点锁图标进入编辑并把类型改成 TRANSFER
- **THEN** 转出 / 转入两个账户选择器都可用，MUST NOT 因只读页隐藏而缺失

---

### Requirement: 账户详情独立页与卡片直达

账户详情 SHALL 为**独立页**（route `account-detail/{accountId}`），MUST NOT 再是
居中弹窗；系统返回键与左上角返回 SHALL 回资产页，MUST NOT 改 4 Tab 主结构。
资产页 SHALL 支持**短按整张账户卡直达**详情页；整格长按 SHALL 仍由
`longPressDraggableHandle` 拖动排序，两种手势 MUST 共存、MUST NOT 互相抢占。

详情页右上角 ⋮ SHALL 收口 5 项：对账 / 编辑账户 / 删除账户 /
归档或恢复 / 查看全部流水。**「上移」「下移」MUST 砍掉** —— 长按拖动排序
已覆盖，菜单里再放是冗余。资产页卡片右侧 ⋮ 与它下面的 7 项菜单 SHALL 撤掉。

详情页 SHALL 展示账户汇总信息（当前余额、本期对账、上次对账、关联笔数）、
逐笔分期（已出 / 剩余 / 未到期 / 首期出账日 / 每月账单日 / 编辑 / 标记结清）、
余额调整记录折叠与账户专属流水。第 106 批 2A MODIFIED：页内 SHALL 保留
**最近 10 条**内嵌列表，另 SHALL 提供「查看全部流水」跳明细页按账户筛选、
不限时间，解开 10 条上限；
筛选 SHALL 走 `DetailFilterLauncher` 唯一出口，MUST NOT 把跨 Tab 注入散回
`LedgerApp` 的 lambda。整页 SHALL 用一个 `LazyColumn` 承载所有区块，
MUST NOT 在 `Column` 里嵌套 `LazyColumn` 造成无限高度或内嵌滚动打架。

#### Scenario: 点卡片进详情、返回回资产页

- **GIVEN** 资产页任意一张未归档账户卡
- **WHEN** 短按卡片、再按系统返回键
- **THEN** 进入独立详情页、按返回回到资产页，MUST NOT 直接退到桌面
- **AND** 长按同一张卡仍能拖动排序，MUST NOT 误触进详情页

#### Scenario: 右上角 ⋮ 五项可用

- **GIVEN** 已进入账户详情页
- **WHEN** 点右上角 ⋮
- **THEN** 恰好 5 项（对账 / 编辑账户 / 删除账户 / 归档或恢复 / 查看全部流水），
  MUST NOT 出现「上移」「下移」
- **AND** 点「查看全部流水」进入明细页并带该账户筛选，不限时间、可分页

---

### Requirement: 分期消费一次性全额记账

信用卡分期消费 SHALL 在建立时记一笔 EXPENSE 全额，净资产 SHALL 一次性体现负债；
逐月还款 SHALL 走 TRANSFER，净资产 MUST 保持恒定。记一笔**支出态** SHALL 在
键盘上方 chips 栏提供「分期」chip，点一下 SHALL 弹出底部 sheet，
MUST NOT 把分期区块平铺在滚动表单里挤压首屏。
sheet 内 SHALL 含启用开关、每期金额 / 总期数 / 首期出账月 / 每月账单日，
金额与期数字段 SHALL 调起数字键盘，字段 SHALL 即时写入编辑状态，
关闭 sheet MUST NOT 回滚输入。首期出账月留空时 SHALL 按「消费日晚于账单日则次月」推断，
用户 MAY 填 YYYYMM 覆盖；每月账单日 SHALL 限 1~28。
每期金额 × 期数 MAY 不等于本笔金额，差额 SHALL 作手续费 / 尾差显式留存，
MUST NOT 拦截保存、MUST NOT 改写流水金额。

编辑历史流水 SHALL 按 `recordId` 回填并原地修改未结束的分期计划，
MUST NOT 新建重复计划；关闭分期、把支出改成收入或转账、或改了账户时
SHALL 同步或删除该计划，MUST NOT 留下悬空引用。

#### Scenario: 银行账单对账无需手算

- **GIVEN** 分期 1000 元（5 × 200）+ 其他消费 380，11/14 消费、每月 5 日出账
- **WHEN** 11 月查看资产页
- **THEN** 主行仍显示全额 -1380 元，另显示「本期对账 -380 元」（首期 12/5 未出账）
- **AND** 12/5 首期出账后该行变为 -580 元，与银行账单一致，MUST NOT 手工扣减未到期期数

#### Scenario: 编辑未结束的分期

- **GIVEN** 一笔 3 期分期、尚未结束
- **WHEN** 从明细或账户详情点开这笔流水，改每期金额或点「标记结清」
- **THEN** 资产页对账金额与新参数一致，计划条数不变、不产生重复记录

---

### Requirement: 分期对账金额只读展示

资产页与账户详情 SHALL 显示两行金额：主行是全额欠款（进净资产），
第二行是「本期对账 = 账户余额 + Σ 未到期分期金额」。第二行 SHALL 为只读推算值，
MUST NOT 写流水、MUST NOT 改余额、MUST NOT 进收支统计与预算。
已出期数 SHALL 按出账日（第 k 期出账日 <= 今天）逐期比较，MUST NOT 按月份粗算；
出账日 = 首期出账月逐月推移后的账单日，短月份 SHALL clamp 到当月最后一天。
隐藏金额开关 SHALL 同时遮蔽两行；结清后未到期金额 SHALL 归零。

资产卡片 SHALL 写清「已扣未到期 N 期（共 M 期 / P 笔）」；多笔分期
SHALL 在账户详情逐笔列出已出期数、剩余期数、未到期金额、首期出账日与每月账单日，
并 SHALL 提供「编辑」跳到对应流水。

#### Scenario: 统计口径零回归

- **GIVEN** 一笔带分期计划的 EXPENSE
- **WHEN** 查看月度支出 / 预算 / 趋势
- **THEN** 仍按那笔一次性 EXPENSE 计入，MUST NOT 出现逐期摊薄的重复支出
- **AND** 隐藏金额开启时全额行与对账行都显示遮罩

#### Scenario: 3 期与多笔都看得见

- **GIVEN** 一笔 3 期分期，首期已出账
- **WHEN** 查看资产卡片
- **THEN** 对账行写明「已扣未到期 2 期（共 3 期）」，MUST NOT 只写「不含未到期分期」
- **AND** 同卡另有第二笔分期时显示「/ 2 笔」，账户详情可逐笔查看并编辑

---

### Requirement: 分期计划随加密备份往返

分期计划 SHALL 写入 `BackupPayload.installmentPlans`（全部字段带默认值），
`BackupSchema.CURRENT` SHALL 为 8、`MIN_SUPPORTED` SHALL 保持 1。
导出加密备份 SHALL 带上计划；恢复 SHALL 在事务末尾整体写回 SharedPreferences，
卸载重装后 MUST NOT 要求用户重新录入分期信息。
v6 备份缺 `billingDayOfMonth` 时 SHALL 按每月 1 日解析，v1~v5 备份缺整个计划列表
SHALL 解析为空列表，历史流水零影响。

第 105 批 2C：**分期计划 MUST 随回收站生命周期搬移**。删除流水时，
该 `recordId` 命中的计划 SHALL 从 active 列表移入 `installmentTrashRaw`
（与 `payload.trash` 并列的 `installmentTrashPlans`），MUST NOT 物理删除、
MUST NOT 留在 active 列表（否则资产页本期对账会凭空多出未到期金额）。
从回收站恢复流水 SHALL 把计划原样搬回，MUST NOT 要求重新录入；
彻底清除单条回收站条目 / 全量覆盖导入 / 物理删除账户 SHALL 同步清理对应计划。
回收站配套计划 SHALL 随加密备份往返；v7 及更早备份缺该键按空列表兼容。

#### Scenario: 卸载重装后恢复

- **GIVEN** 用户已建立分期计划并导出加密备份
- **WHEN** 卸载重装 App 并恢复该备份
- **THEN** 资产页对账行与账户详情里的分期计划原样出现，MUST NOT 需要重新设置
- **AND** 恢复 v6 备份时旧计划按每月 1 日出账解析，不报错、不丢计划

#### Scenario: 删除分期消费后对账不再虚高，恢复后计划回来

- **GIVEN** 一笔 5 期分期消费，未到期金额 1000 元
- **WHEN** 删除该流水
- **THEN** 资产页「本期对账」MUST NOT 再加上这 1000 元，账户详情分期笔数减 1
- **AND** 回收站里该流水的配套计划仍在（随加密备份往返）
- **WHEN** 从回收站恢复该流水
- **THEN** 分期计划与未到期金额原样回来，MUST NOT 要求重新设置


---

### Requirement: 账户概括页（第 106 批）

第 105 批把旧弹窗整块平移进独立页，汇总、分期、校准、流水仍堆在一条
`LazyColumn` 里；分期逐笔 3 行文本 + 2 个按钮无卡片无间距，结清笔不判定完成、
永久占位，流水行只有「分类 / 日期 / 金额」三列。本批 SHALL 升级为**账户概括页**：

- **3A 分区**：顶部 SHALL 为汇总大卡（大号全额余额、`headlineMedium`；本期对账
  次大；关联流水 / 活跃分期 / 余额校准 / 未到期 4 个现成指标），四个模块
  SHALL 各自独立 `SectionCard` + 小节标题，MUST NOT 再靠 `Spacer(8.dp)` 分界。
  4A：MUST NOT 新增按账户月度流入流出聚合 SQL。
- **1A 分期**：活跃笔 SHALL 用卡片（交易名 + 进度条 + 每期 / 已出 / 剩余 +
  本期应还 / 未到期），首期出账日 / 账单日 / 差额 / 编辑 / 标记结清等次级字段
  SHALL 展开才显示；已完成笔 SHALL 用紧凑表格式一行、默认折叠在「已完成（N）」
  里，MUST NOT 带操作按钮。
- **完成判定**：唯一出口 `InstallmentMath.isCompleted` SHALL 为
  `settled || remainingPeriods <= 0`，MUST NOT 只看 `settled`（自然走完但没点
  结清的计划会永久占列表）。
- **清理已完成**：折叠区 SHALL 提供「清理已完成」一键入口 + 二次确认，
  SHALL 走纯 JVM `InstallmentCodec.pruneCompleted`。清理 MUST 只删
  `installmentPlansRaw` 里的计划，MUST NOT 删任何交易流水、MUST NOT 动
  `installmentTrashRaw`、MUST NOT 影响 `unbilledByAccount` 与对账金额。
  MUST NOT 自动定时清理；恢复旧加密备份把已完成计划带回来是备份语义，不是 bug。
- **2A 流水与交易摘要**：分期卡片 SHALL 按 `recordId` 单独反查交易摘要
  （描述 → 对方 → 分类 → 备注 → 流水号），MUST NOT 依赖内嵌流水 LIMIT；
  内嵌列表 SHALL 缩到最近 10 条并复用共用 `RecordRowCard`（单一渲染出口，
  MUST NOT 在明细页与详情页各画一遍），「查看全部流水」SHALL 置顶。
- **零回归**：零改表（Room version 仍 9）、零改备份 DTO（CURRENT 仍 8）、
  零改 CSV / 统计 SQL / 4 Tab / ⋮ 五项，可直接覆盖 v0.2.84。

#### Scenario: 5 笔分期含 3 笔完成，首屏不炸

- **GIVEN** 某信用卡有 2 笔进行中、3 笔已完成分期
- **WHEN** 进入账户详情
- **THEN** 顶部汇总卡显示「活跃分期 2 笔」，分期区常驻 2 张活跃卡片，
  3 笔已完成收在折叠的「已完成（3）」里，MUST NOT 平铺 3 行文本
- **AND** 每张活跃卡片显示「交易名 · 日期 · 总额」，能据此判断是哪笔消费

#### Scenario: 一键清理已完成后对账不变

- **GIVEN** 已完成区展开，有 3 笔完成计划
- **WHEN** 点「清理已完成」并确认
- **THEN** 二次确认弹窗 MUST 明说「只删辅助计划、不删流水、旧备份可能带回」
- **AND** 清理后资产页「本期对账」与账户余额 MUST 不变，主账本明细里
  这些消费流水 MUST 仍在，回收站配套计划 MUST 不受影响
- **AND** 下次导出加密备份 MUST NOT 再带这 3 笔计划

#### Scenario: 最近流水与明细页同口径

- **GIVEN** 账户有多笔带对方 / 标签 / 卡号的流水
- **WHEN** 看账户详情「最近流水」
- **THEN** 每行 SHALL 显示主标题 / 副行 / 时间 · 账户 / 标签 / 带符号金额，
  与明细页 `RecordRowCard` 完全一致，整行可点进编辑
- **AND** 内嵌 MUST 最多 10 条，点「查看全部流水」跳明细按账户筛选、不限时间


---

### Requirement: 文本分类规则结构化入口（第 107 批）

「文本分类」规则 SHALL 以结构化列表配置（点 + 添加关键词 + 选一级 / 二级分类），
MUST NOT 要求用户手打 `文本分类 A = B` 语法；列表配置 SHALL 单独存
`LedgerPrefs`，生成行追加到覆盖层末尾，`TextIntakeRules.withPatch` 零改动。
删除默认 key SHALL 软禁用而非物理移除，避免代码基线复活。
设置一级菜单标题 MUST NOT 含「文本诊断」。
完整 Scenario 见活跃 change `text-intake-diagnosis` 的 delta spec。


---

### Requirement: 关于页与自有自适应图标（第 108 批）

设置一级 SHALL 含「关于」独立页，采用「关于 / 机制速查 / 常见问题」三段式，
版本号从 `BuildConfig.VERSION_NAME` 读取；常用口径 SHALL 集中在纯 JVM
`core/AppFacts`，关于页、规则页与提示词共用同一份常量。
`AndroidManifest` launcher icon SHALL 为自有矢量自适应图标，
MUST NOT 使用系统默认 drawable；主 App 与剪贴板记账入口 MUST 视觉可区分。
完整 Scenario 见归档 change `2026-12-01-about-page-and-launcher-icon`。


---

### Requirement: 编辑账户表单（第 109 批）

`EditAccountDialog` SHALL 与 `AddAccountDialog` 同壳：近全屏 Dialog、
`AssetFormSectionTitle` 五组分组、`CardSurface` 圆角卡、全页滚动、
TopBar 与底部两处固定保存。币种 SHALL 走 `BottomPickerSheet` 且即时写 state，
预置图标网格 SHALL 默认收起，金额/卡号 SHALL 走数字键盘。
MUST NOT 再用 `AlertDialog` 或内联 `DropdownMenu`。
完整 Scenario 见归档 change `2026-12-02-account-edit-form-polish`。


---

### Requirement: 资产页顶部信息层级（第 110 批）

资产页顶部中性卡片 SHALL 以「左大号净资产 / 右上下两行总资产·总负债 /
下方一行账户总结」组织，按 `currencyCode` 逐组渲染，
MUST NOT 汇总成跨币种单一净资产总数，MUST NOT 使用整块高饱和蓝底。
所有金额 SHALL 走 `formatCents` 同步遮蔽。

右上角 ⋮ SHALL 收口 **4 项**：新增账户、含已归档 / 隐藏已归档、
记一笔优先排序 ›、隐藏金额 / 显示金额；「新增账户」SHALL 为菜单首项，
点击 MUST 清掉新建错误并打开同一个近全屏 `AddAccountDialog`。
资产页 MUST NOT 再渲染右下 `FloatingActionButton`，MUST NOT 留「+ 新增」
头部文字按钮；页面只剩底栏中央「记一笔」一枚 FAB。
第 59 批「身份区承载含已归档 / + 新增入口」、第 60 批「排序入口固定可见」
与第 110 批「+ 新增 SHALL 改为右下 FAB」三条关于常驻位置的约束，以本条为准
（能力全部保留，仅入口位置与形态改变）。

「自定义账户图标规格」SHALL 收进 `AppFacts.MECHANISMS` 并由关于页渲染；
`AccountCustomIcons` 导入行为零改动。
隐藏金额菜单项 SHALL 继续同时写 `prefs.hideAmounts` 与 `AmountMask.hidden`。
完整历史 Scenario 见归档 change `2026-12-02-assets-header-ia`。

**理由**：使用者反馈「账户页新建账户右下角新建账户按钮会挡住显示，新建账户不是频繁操作，挪到右上角三个点的菜单里面？」第 110 批真机待验清单里就留了「底部 FAB 不遮挡列表末行」一项。低频入口降级到 ⋮ 与「UI 要分层、降噪」一致，且不牺牲「新增账户」能力。本条整块替换旧文本，MUST NOT 只补一句说明造成主 spec 两条相反要求（活文档 §7.120 教训）。

#### Scenario: ⋮ 四项可达且能新建账户

- **GIVEN** 资产页有若干账户、此前无新建错误
- **WHEN** 点右上角 ⋮ 再点首项「新增账户」
- **THEN** 菜单收起并打开近全屏 `AddAccountDialog`，填完确认后新账户出现在列表
- **AND** 其余三项（含已归档 / 隐藏已归档、记一笔优先排序 ›、隐藏金额 / 显示金额）文案与行为零改动

#### Scenario: 列表末行不被遮挡

- **GIVEN** 账户列表滚动到最末一行
- **WHEN** 停留在资产页不打开任何菜单
- **THEN** 右下角没有悬浮按钮，末行完整可见、可点
- **AND** 底栏中央「记一笔」FAB 位置与行为不变


---


### Requirement: 自定义账户图标（第 111 批）

`AccountCustomIcons.import` SHALL 保留原始颜色，MUST NOT 单色染灰；
预制与自定义 SHALL 同走 `tint = Color.Unspecified`。
只收透明底纯图形 PNG，SHALL 明确拒绝自带白圆底 / 大面积白底，
MUST NOT 自动抠白底。

编辑账户 SHALL 提供「移除本机图标」；换图标 / 删除账户 SHALL 同步清理旧文件，
且删除 MUST 在落库成功后执行（取消或失败 MUST NOT 留悬空引用）。
「记账配置」二级 SHALL 含第六项「账户图标」集中管理页，
被引用文件 MUST NOT 直接删。

第 82 批「统一染成中性深灰」、第 110 批 3A「保持染灰」以本条为准。
完整 Scenario 见归档 change `2026-12-02-account-icon-color-cleanup`。


## 第 121 批：补充预制分类入口

### Requirement: 补充预制分类入口收进记账配置页

设置页 SHALL 保持一级入口数量与层级不变；「补充预制分类」SHALL 作为
「记账配置」二级页的一张 `SettingGroupCard`（route `preset-sync`），
与「分类管理」相邻，MUST NOT 挂到「数据与备份」页。
入口名称 SHALL 为「补充预制分类」，MUST NOT 叫「导入」，以免与
「账单导入 / Firefly III / 从 CSV 重建」混淆（活文档 §7.18：一个入口两种语义比没有入口更糟）。
页面 SHALL 用 `SettingsPageTopBar` + 惰性列表 + 紧凑行，
缺失预览 SHALL 逐条可勾选，写入前 SHALL 二次确认。

#### Scenario: 入口层级

- **GIVEN** 使用者打开设置
- **WHEN** 进入「记账配置」
- **THEN** 可见「补充预制分类」卡片且位于「分类管理」下方
- **AND** 设置一级页的 7 张卡数量与顺序不变

#### Scenario: 单个入口单一语义

- **GIVEN** 使用者打开「补充预制分类」
- **WHEN** 查看页面
- **THEN** 只提供「按 id 补缺失预制分类」一种动作
- **AND** 不提供清库、覆盖导入、备份恢复或账户模板导入


## 第 122 批：分类入口降级与选择器一级分层

### Requirement: 分类入口层级与两行 chips 的单一真相

本节 Requirements 与 `category-stats` 第 122 批同名条款为同一份口径：
「记一笔」MUST NOT 再渲染 `FormRow("分类")` / `CategoryStrip`；
分类 SHALL 是键盘上方第 1 行 chip，chips SHALL 固定两行；
`AllCategoriesDialog` / `CategorySelectDialog` 的只读契约、点选即回填、
无输入框 / 无保存按钮 / 无写库路径 SHALL 一字不变。
设置一级 7 张卡、4 Tab、三条铁律、统计口径零回归。

#### Scenario: 第 52 批翻转留痕

- **GIVEN** `record-category-picker-and-root-select` change 仍活跃
- **WHEN** 查阅其 design / tasks
- **THEN** 可见第 122 批显式翻转记录：「分类快捷栏 MUST NOT 收进面板」、
  「SHALL 保留横向快捷栏」两条作废，理由为自动记账 + 历史推断把分类变低频
- **AND** 7.1–7.10 真机验收项按新 UI 重写，MUST NOT 当作历史结论照抄

**理由**：第 51 批曾以「要定义『改名过的算不算缺』本轮范围外」否决方案 C，
第 121 批用「按 id 比对」翻转；本批同理——决策依赖的前提（分类是高频操作）变了，
必须写清翻转，否则半年后有人照旧表再否决一次。


### Requirement: 记一笔第二排来源 chip 与自动记账草稿来源可编辑（第 128 批）

**第 128 批修订**：键盘上方固定两行 chips 的**第二排** SHALL 新增一枚「来源」chip，
与优惠 / 分期 / 标签 / 模板同族；有值时 SHALL 显示右上角小圆点；
点开 SHALL 使用既有 `BottomPickerSheet` 壳，内含「来源名」与「交易编号 / 订单号」
两个可编辑输入框、支付宝 / 微信快捷填入与「清空来源」。
第一行（账户 / 分类 / 备注）SHALL 保持不变，MUST NOT 放入来源 chip。
支出新建态第二排最多 5 枚，按权重分配后每枚点击区 MUST 仍 ≥ 40dp。
快捷填入 SHALL 写入自动记账落库使用的 `alipay` / `wechat` 原值，
MUST NOT 写中文别名（否则同一订单号会绕过复合唯一索引，造成重复记账）。

自动记账预填草稿页的**来源名与来源号 SHALL 可编辑**（第 128 批翻转第 101 批
「来源号只读」结论），默认值为识别出的 `alipay` / `wechat`，允许改自定义来源；
保存 SHALL 仍走 `commitTextIntake` 的既有去重与写入口，
MUST NOT 换成完整记一笔页、MUST NOT 把整段原文写入账本。

#### Scenario: 来源 chip 不改变两行骨架

- **GIVEN** 记一笔支出新建态
- **WHEN** 查看键盘上方 chips
- **THEN** 第一排仍是账户 / 分类 / 备注三枚，第二排为优惠 / 分期 / 标签 / 来源 / 模板
- **AND** 五枚均不截字、点击区不小于 40dp


---

## 第 137 批修订（v0.2.116）：设置 / 标签 / 分类 IA 收口

**触发**：使用者一次提四点 —— 数据与备份页大按钮堆着、功能相近的没放一起、
长文本被截、两边留白宽；筛选标签是下拉框不够紧凑；标签管理要照分类管理拆
新建页 / 右上 + / 拖动排序 / 收菜单 / 删除 / 显示关联数；分类 ⋮ 菜单跑到最左边。

**修订**：

- 「数据与备份」二级页全改 `SettingGroupCard` 行式，按
  **备份与恢复 → 明文与第三方导入 → 已删数据与维护** 三段排序，
  不新增组标题；连写大段说明压成短行，信息一条不删。
- 筛选「标签」从通用 `PickerData` 居中单选弹层换成 **`TagFilterSheet`**
  专用底部 sheet（`chunked(3)` chip 网格 + 搜索），**单选契约不变**。
  此点**显式翻转** `refine-tag-filter-chips` 第 1 条 Requirement 对标签的
  「带搜索的全量单选弹层」措辞；该活跃 delta 已同步修订并留痕，
  新能力用独立标题 ADDED Requirement，避免两层 delta 冲突。
- 「标签管理」拆独立编辑视图、TopBar 右上 `+`、行内 ⋮ 收三项、
  每行显示关联笔数、新增物理删除（二次确认 + CASCADE 清关联）、
  新增独立「标签排序」路由页（沿用第 55 批保存 / 放弃惯例）。
- 分类管理一级行 ⋮ 菜单补 `Box`：原先 `IconButton` 与 `DropdownMenu`
  是 `Row` 直接兄弟，M3 锚到整行起点才弹到最左边；项目其余四处早已是 Box 写法。

**不改**：表结构 `AppDatabase.version 13` / 备份 `CURRENT 13` 与 payload /
加密与快照调度 / 统计口径 / `TagPickerDialog` 多选契约 / `TagChips` /
既有 route / 4 Tab / 三条铁律。**零改表 → v0.2.115 可直接覆盖 v0.2.116。**


---
## 第 141 批归档补入（2026-12-04）

> 本节由 17 个活跃 change 的 delta 归档合入。**主 spec 原有的 Requirement 全部保留、零覆盖**：同名条目普遍含更晚批次的修订段落，
> 用 delta 整块替换会把旧正文写回去。以下仅补入「主 spec 既无同名标题、正文特征句也未出现」的原创需求。
> 每条标注来源 change；完整 delta 原文见 `openspec/changes/archive/2026-12-04-<change>/specs/`。

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 写事务与 composition 协程隔离
自动落库、手工保存与撤销 SHALL 运行在 Activity 的 `lifecycleScope`，
MUST NOT 运行在 `LaunchedEffect` 或 `rememberCoroutineScope()` 的协程中。
结果状态 SHALL 由 Activity 级 snapshot state 持有，Compose SHALL 只读订阅。
自动落库流程 MUST 只触发一次（普通标记位，MUST NOT 用会触发重组的 state 作 effect key）。
`CancellationException` SHALL 原样抛出，MUST NOT 被 `catch (e: Exception)`
包装成「写入失败」等文案。
`check_text_intake.py` MUST 断言 LaunchedEffect 块内不得出现 `commitTextIntake`。

#### Scenario: 从系统分享进入并自动落库

- **GIVEN** 使用者开启自动开关且未开应用锁
- **WHEN** 从「全选 → 分享 → 离线账本 · 自动记账」进入
- **THEN** `lifecycleScope` 执行 `commitTextIntake` 并写入流水
- **AND** 「本次结果」页顶部显示「处理结果：INSERTED」
- **AND** 不出现 `The coroutine scope left the composition`

#### Scenario: 重组或页面切换期间写入

- **GIVEN** 自动落库事务正在执行
- **WHEN** 使用者切换页签或 Compose 发生重组
- **THEN** 事务不被取消、结果仍回写到「本次结果」页
- **AND** 不会重复触发第二次自动落库

**理由**：第 88 批把写事务放在 `LaunchedEffect` 内，并在 effect 里修改作为 key 的 state，
导致 effect 自我取消；宽泛 catch 又把 `CancellationException` 伪装成业务失败。
这是「没有入库」的直接根因。

## ADDED Requirements（第 97 批）

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 分类按交易对方从历史推断
自动记账落库与记一笔新建态 SHALL 共用一个「按交易对方查最近分类」推断器：
同对方、同收支类型、非转账、有分类的**最近一笔**，带二级 id 与父一级展开态。
不建「对方→分类」映射表，历史 `records` 本身就是映射——用户改过一笔分类，
下笔自动跟随，零第二份状态、零同步写路径。

优先级 MUST 为：显式预填（台账模板 / 规则）> 历史推断 > 原文规则映射 > 留空。

- 推断键 MUST 先过 `CategoryInference.resolveKeys`（原样 + 唯一命中的标准全称），
  MUST NOT 把规范名当持久化主键；改规则 MUST NOT 刷历史。
- 最近一笔分类若已归档 / 停用 / 收支类型不符，MUST 顺延下一笔，全不合法才留空。
- 分类 MUST NOT 进入自动落库严格门槛：推断不到仍照常 INSERTED，不降级草稿。
- 记一笔侧 MUST NOT 覆盖编辑态、用户已手选的分类、台账模板显式预填；
  `lastCategoryId` 保留作「无对方时」兜底，不再盖过按对方推断。
- `commitTextIntake` SHALL 支持二级分类（`categoryId` 指向二级），
  不再恒等于一级 id。

#### Scenario: 同商户第二笔直接带二级

- **GIVEN** 用户把「南京福宝潮玩」那笔改成「购物 > 家具家电」
- **WHEN** 再分享同一商户的一笔支付宝原文
- **THEN** 自动落库的流水直接带该二级分类，不需进明细编辑

#### Scenario: 新商户不误填

- **GIVEN** 一笔从未记过的商户
- **WHEN** 分享原文自动落库
- **THEN** 分类留空但流水仍记上（不降级草稿），且不带任何猜测分类

#### Scenario: 记一笔手选不被覆盖

- **GIVEN** 用户在记一笔里手选了「医疗」
- **WHEN** 随后输入交易对方
- **THEN** 分类仍是「医疗」；编辑历史记录时分类完全不变

---

<!-- 归档来源: polish-settings-tag-ia -->
### Requirement: 分类管理行内菜单锚定到操作图标
分类管理一级行的 ⋮ 菜单 SHALL 用 `Box` 把 `IconButton` 与 `DropdownMenu`
包成同一锚点，MUST NOT 让两者成为 `Row` 的直接兄弟。
菜单 SHALL 出现在 ⋮ 图标旁（右侧），MUST NOT 从整行最左边弹出；
MUST NOT 用硬编码 `offset` 实现（换屏宽会跑偏）。
菜单项 SHALL 全部零回归。

#### Scenario: 三点菜单不再跑到最左

- **GIVEN** 360dp 竖屏的分类管理列表
- **WHEN** 点任意一级行右侧 ⋮
- **THEN** 菜单右边缘贴近 ⋮ 图标弹出
- **AND** 七个菜单项与点击行为完全不变

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 剪贴板入口可用性与预填草稿选择器
系统 SHALL 提供独立桌面图标「剪贴板记账」（`activity-alias` 指向 `TextIntakeActivity`，
自带 `MAIN/LAUNCHER`），使用者一点即达，MUST NOT 只依赖长按主图标的静态 shortcut；
SHALL 同时在 `TextIntakeActivity` 标题行与记一笔页顶栏提供「从剪贴板识别」按钮。
三种启动 SHALL 由 `isClipboardLaunch` 统一识别，MUST NOT 依赖 Intent action 字符串区分来源。

剪贴板读取 MUST 在 Activity `onResume` 之后且应用锁解锁后执行，
`extract()` MUST NOT 在 `onCreate` 阶段读 `primaryClip`（窗口无焦点时必为空）；
SHALL 先显示「读取中」中间态，MUST NOT 闪一下「未收到文本」误导使用者；
读空时 SHALL 给出「剪贴板为空或不是文本」的明确指引。
**第 128 批翻转**：Activity 已在前台再次被唤起时 MUST NOT 唯一依赖
`onNewIntent`（部分 ROM 只把已有 `singleTask` 窗口切前，不回调它）。
`onNewIntent` 剪贴板分支 SHALL 只置 armed 状态并用 `decorView.post` 读一次，
MUST NOT 同步读剪贴板（早于窗口持焦点会读到空，把状态锁死在「未收到文本」）；
`onResume` SHALL 按「显式 armed / 首次 pending 未消费 / 新前台会话且已消费过」
三种情况统一重读，`onPause` SHALL 递增前台会话号。
一次性标记 MUST 防止同一笔被处理两次；读完 SHALL 清 `clipboardPending`。
MUST NOT 注册后台剪贴板监听、MUST NOT 每次 `onResume` 无条件重读。

预填草稿 SHALL 保留轻量表单，MUST NOT 换成完整记一笔页（会丢 `importSource + sourceId`
去重键且拖长路径）。分类 SHALL 用 `CategorySelectDialog`（含二级），
默认值 SHALL 为按交易对方从历史推断的分类，使用者可改可清空；
账户 SHALL 用 `AccountSelectDialog`，带尾号且唯一命中时预选，
不带尾号的支付方式 SHALL 留空由使用者选择，MUST NOT 猜账户。
**第 128 批翻转**：来源名与来源号 SHALL **可编辑**（原「只读」已作废）。
默认值为识别出的 `alipay` / `wechat`，允许改为自定义来源名与交易编号；
保存 SHALL 仍走 `commitTextIntake` 的 `importSource + sourceId` 去重，
MUST NOT 把整段原文写入账本。翻转理由：使用者需要补齐复制内容里缺失的字段，
以及为支付宝 / 微信之外的来源手工登记编号，而不是被只读框挡住。
`commitTextIntake` 在草稿给出明确 `accountId` 时 SHALL 直接使用该账户，
MUST NOT 再以「账户信息缺失」拦下无尾号账户；
使用者操作过分类时 SHALL 以选择器结果为准（清空即留空），
MUST NOT 再跑历史推断把清空值回填。

#### Scenario: 独立桌面图标一点即达

- **GIVEN** 使用者已在微信「全选 → 复制」
- **WHEN** 点桌面「剪贴板记账」图标（不是长按主图标）
- **THEN** 页面显示「读取中」后一次读到原文，不再出现「未收到文本」
- **AND** 形成可编辑预填草稿，不写库

#### Scenario: 零钱通无尾号账户能保存

- **GIVEN** 微信草稿的支付方式为「零钱通」，无尾号，`accountId` 初始为空
- **WHEN** 使用者补金额、点账户选择器选一张卡、点手工保存
- **THEN** 落库成功，不返回「账户信息缺失」，余额如实重算

#### Scenario: 清空分类不被推断回填

- **GIVEN** 草稿预填了按对方推断的分类
- **WHEN** 使用者点「清空」后保存
- **THEN** 该笔 `categoryId` 为空，MUST NOT 被历史推断重新填上

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 对方名称补全页保持别名表零记录
分享自动记账入库的「收款方全称」SHALL 作为标准名；Firefly III 时期手输的
部分字符（标准名的真子串）SHALL 视为待补全片段。

- 新增「对方名称补全」页，挂在「数据与备份」二级（导入后的数据清洗，
  不是「怎么记一笔」的配置）。
- 补全 SHALL 是一次性 `UPDATE records SET counterparty = 标准全称`，
  **不写 `counterparty_aliases`、不留规则**；别名表可以一直是空表，
  `CounterpartyNormalizer` 降级为可选兜底，零规则时零开销。
- 片段 ≥2 字且唯一命中才预填一键补全；多命中或零命中 MUST 列出由人填标准名，
  MUST NOT 自动合并。代付人等非商户名不判标准也不判片段。
- 改别名规则 MUST NOT 刷历史；「补全」与「改规则」是两件事，不得混为一谈。
- 结果页 SHALL 提供「改分类」（一级列表直接改这笔）与「补全对方名」
  两个快捷入口，不用跳明细编辑。

#### Scenario: 补全后候选消失

- **GIVEN** 库里有 3 笔「青谷」和 1 笔「南京青谷酒店管理有限公司」
- **WHEN** 在补全页点「补全」
- **THEN** 3 笔名称改为全称、候选行消失、别名表仍为空
- **AND** 下次按该全称查历史分类推断正常

#### Scenario: 自动记账结果页一键自愈

- **GIVEN** 一笔已自动落库但分类不对
- **WHEN** 结果页点「改分类」选一级
- **THEN** 该笔分类更新，且成为该商户最近一笔，下笔推断跟随新分类

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 微信凭证原文优惠随草稿保留（第 130 批）
微信消费凭证原文同时给出「原价」与「优惠」时，系统 SHALL 以
`原价 − 优惠` 推导实付作为**可改候选**，同时 SHALL 把原文明确给出的优惠
填入 `discountCents` 随草稿保留，MUST NOT 再把 `discountCents` 硬编码为 null。
`readyForAutoCommit` SHALL 恒为 `false`（金额是图片），本条 MUST NOT 被解释为
放宽自动落库门槛。结果页与预填草稿页 SHALL 以
「账单金额（原价） / 优惠 / 实付」三行口径只读展示（第 129 批术语），
草稿页 SHALL 提供单向「清除优惠」入口，MUST NOT 新增第二个金额输入框。
使用者修改实付金额或点「清除优惠」时，系统 SHALL 丢弃 `discountCents` /
`discountYuan` / `originalYuan`，以保住 `原价 = 实付 + 优惠` 恒等式，
MUST NOT 按新实付反推优惠。落库 SHALL 仍过 `ExtraAmountRules.validate`
（第 129 批后只校验 `d > 0`），MUST NOT 改写统计口径与表结构。

#### Scenario: 话费充值带「中行财富节5元优惠」

- **GIVEN** 微信原文含 `原价 ￥15.00`、`优惠 中行财富节5元优惠￥5.00`、
  `商户全称`、`交易单号`、中文秒级时间、`支付成功`
- **WHEN** 从剪贴板进入识别页
- **THEN** 结果页与草稿页显示「账单金额（原价）15.00 / 优惠 5.00 / 实付 10.00」
- **AND** `importSource = wechat`、`discountCents = 500`、仍只到草稿
- **AND** 不改金额手工保存后，明细划线 15.00、详情页三行齐全、统计按 1000 分计

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 微信剪贴板文本入口与半自动草稿
系统 SHALL 提供静态桌面 shortcut「剪贴板记账」（`ACTION_CLIPBOARD_INTAKE`）与
结果页「从剪贴板识别」兜底入口，使用者显式触发后 SHALL 读一次系统剪贴板文本；
MUST NOT 注册 `OnPrimaryClipChangedListener` 或任何后台剪贴板监听，
MUST NOT 为此声明任何 `uses-permission`、无障碍服务、前台服务或 `INTERNET`。
来源 SHALL 由文本内容特征判定，MUST NOT 依赖 Intent action；
含 `商户全称` + `交易单号` + 中文秒级时间 + `支付成功` 的消费凭证 SHALL 走微信消费分支，
`已存入零钱` / `已收钱` / `对方已收钱` / 仅有 `转账单号` 的资金流转原文 SHALL 只显示原文与提示、
MUST NOT 生成草稿、MUST NOT 外推为收入或转账。

微信支付凭证的金额是图片，系统全选复制不到，因此微信消费分支
`readyForAutoCommit` SHALL 恒为 `false`，MUST NOT 为覆盖渠道放宽金额门槛；
SHALL 产出可编辑预填草稿，自动带出秒级时间、商户全称、支付方式、交易单号与商品备注，
金额留空由使用者补。若原文同时给出 `原价 ￥X` 与 `优惠 ￥Y`，
SHALL 以整数分推导一个可改候选并显式标注「由原价−优惠推导，需核对」，
MUST NOT 据此自动落库、MUST NOT 写入 `discountCents`。
幂等键 SHALL 只取 `交易单号` / `转账单号` 后的纯长数字，MUST NOT 使用 `商户单号`。
分类 SHALL 沿用按交易对方从历史推断；不带尾号的支付方式 SHALL 按纯名匹配账户，
匹配不到时留空由使用者在草稿里改，MUST NOT 猜账户。
预填草稿表单 SHALL 在金额为空时仍渲染，MUST NOT 因 `amountYuan` 为空而隐藏。

#### Scenario: 微信支付凭证复制后走剪贴板入口

- **GIVEN** 使用者在微信账单详情页「全选 → 复制」，金额是图片不在可选文本中
- **WHEN** 长按 App 图标点「剪贴板记账」
- **THEN** 先过应用锁，再读一次剪贴板；页面显示来源「系统剪贴板（显式读取）」与字符数
- **AND** 形成预填草稿，带出商户全称 / 秒级时间 / 支付方式 / 交易单号 / 商品备注，金额留空
- **AND** 结果为 `DRAFT`，不写库；使用者补金额点保存后才落库

#### Scenario: 带原价与优惠但没有实付

- **GIVEN** 原文含 `原价 ￥30.00`、`优惠 支付超给利8元优惠￥8.00`，无实付金额
- **WHEN** 走剪贴板入口
- **THEN** 草稿金额显示 `22.00 元（由原价−优惠推导，需核对）`，`discountCents` 为空
- **AND** `readyForAutoCommit` 仍为 `false`，必须手工保存

#### Scenario: 资金流转原文不进解析

- **GIVEN** 原文状态为 `已存入零钱` 或 `对方已收钱`，只有 `转账单号`
- **WHEN** 走剪贴板入口
- **THEN** 不生成草稿，只显示原文与「疑似微信资金流转，不预填收支方向」提示
- **AND** 不写库、不记收入、不记转账

---

<!-- 归档来源: polish-settings-tag-ia -->
### Requirement: 数据与备份页按语义行式归组
「数据与备份」二级页 SHALL 把全部入口改为 `SettingGroupCard` 行式
（短标题 + 一行说明 + 右侧 ›），MUST NOT 使用 filled `Button` 堆叠，
也 MUST NOT 新增小节标题（第 96 批撤标题口径不破）。
入口 SHALL 按「备份与恢复 → 明文与第三方导入 → 已删数据与维护」三段顺序排列。
说明文字 SHALL 压成短行列表，MUST NOT 出现连写大段；
原有信息（加密 / 图标包明文 / CSV 明文不外传 / 导入账单与从 CSV 重建的区别 /
重建边界与幂等 / 11 列字段 / 疑似匹配）SHALL NOT 因精简而丢失。
`SettingGroupCard("回收站"`、`runHealthCheck()`、`state.healthText`、`onOpenTrash`
与全部 SAF launcher / 弹窗 SHALL 零回归。

#### Scenario: 360dp 不截断不留白

- **GIVEN** 6.73 寸竖屏打开数据与备份页
- **WHEN** 浏览全部入口
- **THEN** 标题与说明均完整显示，无 `maxLines = 1` 截断，无短文案居中造成的大片留白
- **AND** 加密备份三项在最前、维护三项在最后

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 文本分类规则的结构化配置（第 107 批 ADDED）
第 102 批的 `文本分类 A = B` 只能手写进规则增补框，而语法只出现在复制出去的
提示词里，用户找不到入口。App SHALL 在「规则与试解析」页提供**结构化列表**：

- 列表每行 SHALL 显示关键词与目标分类路径（或「已禁用」），SHALL 支持
  **点「+ 添加」输关键词 + 用现成一级/二级分类选择器选目标**、修改、删除、恢复；
  「车牌号」SHALL 有快捷填入。列表 MUST 排在规则增补框**之前**且标题可识别。
- 配置 SHALL 单独存 `LedgerPrefs.textIntakeTextCategoryRules`，MUST NOT 与
  手写 patch 混在同一字符串。首次启动 SHALL 把旧 patch 里的「文本分类」行
  一次性收进列表并从 patch 剥离；无旧行时 SHALL 以代码基线两条为种子。
- 生效方式 SHALL 是把列表生成 `文本分类 K = V` 行追加到手写 patch 之后，
  `TextIntakeRules.withPatch` MUST 零改动；同名 key 由列表优先。
- 删除默认基线里的 key SHALL 生成 `= 留空` 软禁用并保留在列表里，
  MUST NOT 让代码默认规则复活；改掉默认 key 时同理。
- 分类路径 SHALL 为「一级 > 二级」或「一级」，MUST NOT 用第 29 批的
  「一级 / 二级」显示名（解析只按 `>` 切）。
- 设置一级菜单标题 MUST NOT 再含「文本诊断」，副标题 SHALL 点明
  「文本分类规则」入口。提示词与 `RULE_PROMPT` 五种格式保留，SHALL 补一句
  App 内可用列表添加。

零改表、零改备份 DTO、零改 CSV / 统计 SQL / 自动落库门槛，
可直接覆盖 v0.2.85。

#### Scenario: 点 + 添加一条停车场规则

- **GIVEN** 设置 → 自动记账 → 规则与试解析
- **WHEN** 点「+ 添加」，输「停车场」，在分类选择器里选「养车 > 停车」，点保存
- **THEN** 列表多一行「停车场 → 养车 > 停车」，无需手打任何规则语法
- **AND** 粘贴含「停车场」的原文试解析时分类预填命中该路径

#### Scenario: 删掉默认停车规则后不会复活

- **GIVEN** 列表里有默认「停车 → 养车 > 停车」
- **WHEN** 点该行「删除」
- **THEN** 该行变成「停车 · 已禁用」，覆盖层里生成 `文本分类 停车 = 留空`
- **AND** 含「停车」的原文 MUST NOT 再被默认规则预填成停车分类
- **AND** 点「恢复」后回到原目标

#### Scenario: 旧手写行一次性迁移

- **GIVEN** 升级前 patch 里写有 `文本分类 停车场 = 养车 > 停车` 及一行状态词增补
- **WHEN** 首次启动自动记账页
- **THEN** 该行收进结构化列表，patch 里只剩状态词增补与注释，MUST NOT 重复迁移
- **AND** 规则增补框不再出现「文本分类」字样


#### Scenario: 不关窗口再次点桌面图标（第 128 批）

- **GIVEN** 自动记账窗口仍在前台，第一笔已识别完，使用者复制了**新**文本
- **WHEN** 回到桌面再点一次「剪贴板记账」
- **THEN** 无论系统是否回调 `onNewIntent`，都 SHALL 重新读到新文本并重新识别
- **AND** 不会因 `clipboardConsumed` 残留而停在上一笔结果或「未收到文本」
- **AND** 同一份原文再点一次仍被复合唯一键去重，不重复落库

#### Scenario: 草稿页补齐自定义来源

- **GIVEN** 一段未自动落库的原文形成预填草稿
- **WHEN** 把来源名改成「京东」、补上交易编号后手工保存
- **THEN** 落库成功且带上新来源名与编号，原文仍不入库


---

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 文本特征分类、整数金额与入口可达性
系统 SHALL 在默认规则集中内置文本特征分类映射（`停车`、`车牌号` → `养车 > 停车`），
并 SHALL 允许覆盖层用 `文本分类 A = B` 增补或同名覆盖。
普通关键词 SHALL 按原文包含匹配；伪关键词「车牌号」SHALL 按车牌格式匹配
（省份简称 + 大写字母 + 5~6 位字母数字，如 `苏A777XG`）。
分类路径 SHALL 支持「一级」与「一级 > 二级」两种写法；
找不到 / 已归档 / 收支类型不符时 SHALL 跳过该规则，MUST NOT 猜近似分类。
分类优先级 SHALL 为：草稿页用户手选 > 文本特征规则 > 按交易对方历史推断 >
账单分类映射 > 留空。文本特征规则 MUST NOT 进入自动落库充分条件，
MUST NOT 放宽金额门槛，MUST NOT 修改原文金额正则 `MONEY_LINE`。

预填草稿的金额输入框 SHALL 接受整数（`12`）、一位小数（`12.5`）与两位小数（`12.50`），
MUST NOT 再强制两位小数；原文金额抽取正则 MUST 保持严格两位小数。

当主 App 已在前台时，从桌面独立图标「剪贴板记账」SHALL 仍能进入识别页。
`TextIntakeActivity` SHALL 使用 `singleTask` + 独立 `taskAffinity`，
并在 `onNewIntent` 中同时处理剪贴板启动与分享 / `PROCESS_TEXT` 启动，
MUST NOT 出现「点了没反应」或「第二次分享不刷新」。
从剪贴板 / 桌面图标进入时，系统返回键与页面上的「← 返回主账本」按钮
SHALL 回到主账本；从分享 / 文本选择菜单进入时 SHALL 保持 `finish()` 回原 App。

#### Scenario: 停车原文自动预填分类

- **GIVEN** 微信停车原文含 `苏A777XG-南京国际博览中心P1停车场`
- **WHEN** 使用者复制后点「剪贴板记账」
- **THEN** 草稿的分类选择器预填「养车 > 停车」（清单 v3 二级 id 3002）
- **AND** 使用者仍可点选择器改分类或点「清空」留空
- **AND** 该页仍是半自动草稿，不会自动写库

#### Scenario: 主 App 已打开时点桌面图标

- **GIVEN** 使用者正在主账本明细页
- **WHEN** 切到桌面点独立图标「剪贴板记账」
- **THEN** 进入识别页并显示「读取中」后读到剪贴板原文
- **AND** 点「← 返回主账本」或按系统返回键回到主账本，而不是退到桌面

#### Scenario: 整数金额可保存

- **GIVEN** 微信草稿金额留空
- **WHEN** 使用者输入 `12` 并点手工保存
- **THEN** 落库 `amountCents = 1200`，不返回「金额必须严格为两位小数」


---

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 文本规则覆盖层与试解析页
系统 SHALL 提供默认规则集随 APK 打包，并 SHALL 提供 App 内「规则增补」文本框。
覆盖层 SHALL 只解析五种人读指令：`状态词 +=`、`优惠词 +=`、`噪声 +=`、
`分类 源分类 = 目标一级分类`、`文本分类 原文关键词 = 一级分类 > 二级分类`；
非法行 SHALL 被忽略并显示数量。
覆盖层 MAY 由 AI 生成后粘贴，使用者 MUST NOT 被要求自己编写正则或 JSON。
覆盖层 SHALL 存 `LedgerPrefs`，系统 SHALL 提供「恢复默认规则」。
覆盖层 MUST NOT 修改金额正则、状态锚点选主金额、优惠算术校验、
页面特征门槛、`ExtraAmountRules` 或自动落库充分条件。
`check_text_intake.py` MUST 断言上述护栏。

#### Scenario: AI 给一行规则后即时修复

- **GIVEN** 使用者贴回一笔因新状态词而降级的原文
- **WHEN** AI 返回 `状态词 += 付款完成`，使用者粘贴到规则增补框并点「试解析」
- **THEN** 该笔状态锚点命中，若其余严格条件也满足则显示可达到自动落库门槛
- **AND** 不需要等新版本

#### Scenario: 坏规则不能放宽门槛

- **GIVEN** 覆盖层文本里试图写正则或改金额规则
- **WHEN** 规则解析运行
- **THEN** 该行作为非法行被忽略
- **AND** 主金额锚点、金额正则、算术校验与落库门槛保持默认

**理由**：B 方案的价值是「AI 生成一行词当场生效」，但一段坏文本最多允许造成降级草稿，
绝不能造成「不确定却落库」。

---

---

<!-- 归档来源: refine-tag-filter-chips -->
### Requirement: 明细行标签采用轻量行内标记
明细列表与流水详情页的账单标签 SHALL 用轻量只读行内标记呈现，
MUST NOT 使用 `AssistChip` / `FilterChip` 等操作型组件，
MUST NOT 按标签数量换行撑高明细行。明细行 SHALL 单行展示最多 2 个标记，
超出部分 SHALL 以「+N」计数收尾；详情页 SHALL 可展示全量标记。
两处 MUST 共用同一组件与同一配色，MUST NOT 出现两套视觉重量。

#### Scenario: 三个标签的明细行

- **GIVEN** 一笔流水挂了「家用」「给老婆」「旅行」三个标签
- **WHEN** 查看明细列表
- **THEN** 该行只显示两枚小标记 + 「+1」，单行不换行，主标题与金额不被挤压

#### Scenario: 详情页全量

- **GIVEN** 同一笔流水
- **WHEN** 打开流水详情
- **THEN** 三个标签全部可见，配色与列表一致

---

<!-- 归档来源: polish-settings-tag-ia -->
### Requirement: 标签管理拆分编辑视图并提供删除与排序
「标签管理」SHALL 把新建 / 改名拆成独立编辑视图，入口 SHALL 放在
TopBar 右上角 `+`；每行操作 SHALL 收进右侧 ⋮ 菜单（改名 / 归档 / 删除），
MUST NOT 并排常驻多个 `TextButton`。
每行 SHALL 显示该标签关联的流水笔数（`TagDao.usageCount`）。
系统 SHALL 提供物理删除，删除前 SHALL 二次确认并写明关联笔数、
说明删除后流水不再带该标签、回收站里的名字快照仍保留、操作不可撤销；
`record_tags` 的 CASCADE 外键 SHALL 负责清关联，MUST NOT 为此改表或写 Migration。
拖动排序 SHALL 由独立「标签排序」页承载（独立路由 + 草稿 + 保存 / 放弃），
MUST NOT 在列表页就地拖（第 55 批口径）。

#### Scenario: 清理不再需要的标签

- **GIVEN** 某标签关联 7 笔流水
- **WHEN** 在该行 ⋮ 点「删除」并确认
- **THEN** 弹窗显示「已关联 7 笔流水」，确认后标签消失、这 7 笔流水不再带该标签
- **AND** 回收站里的流水名字快照仍含该标签名，账本余额与统计零变化

#### Scenario: 排序保存与放弃

- **GIVEN** 标签排序页把「旅行」拖到首位
- **WHEN** 点「保存」
- **THEN** `sortOrder` 落库，返回列表后顺序立即可见，记一笔与筛选里的标签顺序一致
- **AND** 未保存直接返回时弹「放弃排序？」确认，确认后顺序不变

---

<!-- 归档来源: refine-tag-filter-chips -->
### Requirement: 生效筛选条件统一为可独立清除的 chips
明细页顶部 SHALL 把**每一个**生效筛选条件各呈现为一枚「条件名：取值」chip，
MUST NOT 用互斥 `when` 只展示分类 / 交易对方 / 账户三类。
每枚 chip SHALL 带独立的清除图标，点该图标 SHALL 只清除该条件，
MUST NOT 清空其余筛选条件；点 chip 文字区 SHALL 打开筛选面板。
chips 行 SHALL 横向滚动，MUST NOT 挤压列表高度；末尾 SHALL 保留「清空」全清入口。
来自统计的只读周期展示名 SHALL 也呈现为一枚可清除 chip。

#### Scenario: 多条件并存

- **GIVEN** 同时设置了分类「餐饮 / 早餐」、标签「家用」、币种 CNY、备注含「周末」
- **WHEN** 查看明细页顶部
- **THEN** 四枚 chip 同时可见，各自显示条件名与取值，互不相斥

#### Scenario: 只清自己

- **GIVEN** 上述四枚 chip
- **WHEN** 点「标签：#家用」那枚的 ✕
- **THEN** 仅 `tagName` 被清空并重建 Pager，其余三枚 chip 与条件保持不变
- **AND** 列表刷新为按剩余三个条件筛选的结果

#### Scenario: 分类联动

- **GIVEN** 选中了二级分类（同时带 `rootCategoryId` / `categoryId` / 展示名）
- **WHEN** 点分类 chip 的 ✕
- **THEN** 三个字段一并清空，MUST NOT 残留只按一级过滤的隐式条件

---

<!-- 归档来源: refine-tag-filter-chips -->
### Requirement: 筛选字段清除走单一联动出口
`RecordFilter` SHALL 提供 `FilterField` 枚举与 `clearField()` 作为清除联动的**唯一**
实现，UI 侧 MUST NOT 各自 `copy()` 拼字段。清除后 SHALL 按 `resolveAllMonths()`
同一口径重算 `allMonths` 并递增 `revision` 触发 Pager 重建。
`activeCount()` SHALL 包含 `tagName`，且 MUST NOT 包含三条只读展示名、
`allMonths`、`granularity` 等视图模式字段。

#### Scenario: 标签计入筛选角标

- **GIVEN** 只按标签「家用」筛选
- **WHEN** 查看筛选入口角标
- **THEN** 显示「筛选 (1)」，且月概览按既有「有筛选」口径隐藏

#### Scenario: 清掉最后一个条件

- **GIVEN** 只有「标签：家用」一个条件
- **WHEN** 点该 chip 的 ✕
- **THEN** `activeCount()` 归零、`allMonths` 回落到当前月视图口径、`revision` 递增
- **AND** 与直接点「清空筛选」的结果在筛选条件上等价

#### Scenario: 时间范围联动

- **GIVEN** 显式日期范围 + 来自统计的周期展示名
- **WHEN** 清除时间范围 chip
- **THEN** `fromDate` / `toDate` / `periodDisplayName` 一并清空，
  MUST NOT 残留跨月过滤


---

## 第 137 批翻转留痕

`polish-settings-tag-ia` 把标签维度从「通用 `PickerData` 居中单选弹层」换成
**`TagFilterSheet` 专用底部 sheet**（与记一笔 `TagPickerDialog` 同构的一羽式
chip 网格）。本 delta 第 1 条 Requirement 与两个 Scenario 的措辞已同步修订，
避免归档时把「标签 SHALL 走全量单选弹层」写回主 spec 造成两层 delta 打架。

不变：标签仍是**单选**、`tagText` 仍是面板唯一状态源、
`PickRow("标签")` 整行入口不变、精确按名筛选不变、面板内无手输框不变。
新增 Requirement 放在 `polish-settings-tag-ia/specs/reporting-ui/spec.md`，
标题不复用本条，避免 MODIFIED 冲突。

---

<!-- 归档来源: polish-settings-tag-ia -->
### Requirement: 筛选标签专用底部选择器
筛选面板的「标签」维度 SHALL 由专用 `TagFilterSheet` 承载，
MUST NOT 再走通用 `PickerData` 居中单选弹层。
该 sheet SHALL 采用与记一笔 `TagPickerDialog` 同构的一羽式底部工作表，
SHALL 以 `chunked(3)` chip 网格呈现现有启用标签并带名称搜索，
末行不足三枚时 SHALL 用 `Spacer(weight)` 补齐，MUST NOT 用 `FlowRow` 等实验性 API。

契约 MUST 保持**单选**：首项 SHALL 为「全部标签」且值为 `null`，
选中任意项 SHALL 立即回填 `tagText` 并关闭；
MUST NOT 提供多选、新建标签或即时写入 VM state 的能力（那是记一笔 `TagPickerDialog` 的契约）。
`PickRow("标签")` 整行入口、`displayLabel` 展示、按名精确筛选、`activeCount()` 计入 `tagName`
SHALL 全部零回归。

**理由**：账户与分类已分别走 `AccountSelectDialog` / `CategorySelectDialog`，
只有标签留在通用单选列表里，视觉与交互都不紧凑。
本条显式翻转 `refine-tag-filter-chips` 第 1 条 Requirement 对标签的
「带搜索的全量单选弹层」措辞；该活跃 delta 已同步修订并留痕，
避免两层 delta 归档时打架。

#### Scenario: 标签维度紧凑可见

- **GIVEN** 账本里有 12 个启用标签
- **WHEN** 打开筛选面板点「标签」行
- **THEN** 弹出底部 sheet，标签以 3 列 chip 网格一屏可见，面板高度不随标签数增长
- **AND** 顶部有搜索框，输入「家」只显示含「家」的标签

#### Scenario: 单选回填与精确筛选

- **GIVEN** 标签「家用」「给老婆」「旅行」
- **WHEN** 点选「家用」
- **THEN** sheet 关闭、该行显示「家用」、应用后仅按该标签精确筛选
- **AND** 再次打开 sheet 时「家用」为选中态，点「全部标签」可清空条件
- **AND** 不产生任何新标签，也不改动任何流水

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 自动落库、草稿、去重与撤销
严格条件达标时系统 SHALL 调用 `LedgerRepository.commitTextIntake` 写入
`EXPENSE` 流水，`amountCents` SHALL 存实付正整数分，
`discountCents` SHALL 仅存通过算术与 `ExtraAmountRules` 校验的优惠，
分类 SHALL 只预置 `餐饮美食 → 餐饮`，其余未映射 SHALL 留空，
备注 SHALL NOT 自动填商品说明。
去重复用既有 `importSource + sourceId` 口径，
MUST NOT 新开一条写余额分支；同一笔原文分享两次 SHALL 只记一笔。
落库后系统 SHALL 提供 App 内一键撤销，撤销 SHALL 走既有 `deleteRecord`
并触发余额重算，MUST NOT 发通知。
账户匹配不到本机卡片、分类一级不存在或 Repository 写入失败时
SHALL 降级为预填草稿，MUST NOT 静默落库。

#### Scenario: 同一笔全选分享两次

- **GIVEN** 订单号 `2026112623001455461446630585` 已自动落库
- **WHEN** 使用者再次分享同一张账单详情原文
- **THEN** `countByImportSource` 命中
- **AND** 不新增流水、不重复改变账户余额

#### Scenario: 撤销

- **GIVEN** 一笔自动落库显示「已记账」
- **WHEN** 使用者点「撤销这笔」
- **THEN** `deleteRecord` 把流水移入回收站并重算余额
- **AND** 结果摘要追加「撤销」但不包含原文

**理由**：0 次确认最需要保险丝；去重、撤销与既有事务共同把自动化的风险控制住。


---

## ADDED Requirements（第 89 批）

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 自动落库置信度门槛与严格充分条件
系统 SHALL 仅在**全部**严格充分条件满足且「自动 / 仅草稿」总开关开启时自动落库：
原文未截断；页面特征数 ≥ 2；状态锚点来自受控词表；
主金额为状态锚点前最近独立负金额行且严格两位小数；
支付时间严格 `yyyy-MM-dd HH:mm:ss`；
`订单号` 标签精确等于且其后取得 `^\d{20,}$`；
收款方来源明确；账户 `(纯名, 尾号)` 在本机复合匹配唯一；
若有优惠则 `原价 = 实付 + 优惠` 整数分成立并过 `ExtraAmountRules`。
系统 SHALL 提供「自动 / 仅草稿」总开关，默认自动；关闭时所有入口只形成预填草稿。
任一条件不满足 SHALL 降级为预填草稿并提示缺失项，MUST NOT 猜值补上。
未知页面 SHALL NOT 被外推为支付宝账单详情。

#### Scenario: 六笔实测原文

- **GIVEN** 6 笔支付宝账单详情原文（含优惠、代付、商品说明混入金额、图标占位符、未映射分类）
- **WHEN** 通过 App 文本入口进入识别页
- **THEN** 每笔均能由状态锚点选出主金额，并命中订单号、时间、账户与收款方
- **AND** 两笔优惠通过整数分算术校验
- **AND** 严格充分条件满足时可自动落库

#### Scenario: 未知格式

- **GIVEN** 一段只有微信支付成功文案与 `-8.00` 的原文
- **WHEN** 识别链路运行
- **THEN** 因页面特征不足降级为草稿
- **AND** 数据库流水条数不变、账户余额不变

**理由**：开放集格式无法穷举；严格充分条件把未知格式的代价限制为「少省一步」，
守住铁律 2「账要算得准」。

---

---

<!-- 归档来源: text-intake-diagnosis -->
### Requirement: 自动记账文本入口与原文预览页
系统 SHALL 提供 `TextIntakeActivity`，通过 `ACTION_PROCESS_TEXT` 与
`ACTION_SEND`（`text/plain`）两个 intent-filter 接收使用者主动提交的整页文本，
入口标签 SHALL 为「离线账本 · 自动记账」（第 88 批修订：第 86 批曾用
「离线账本 · 文本诊断」，会让使用者误以为该入口只诊断、不记账，MUST NOT 再用）。
`ACTION_PROCESS_TEXT` 的菜单项标签 SHALL 为「自动识别并记账」。
Activity SHALL 同时读 `EXTRA_PROCESS_TEXT`、`EXTRA_TEXT` 与 `Intent.clipData` 第一项的文本，
MUST NOT 因 ROM 只把分享文本放进 `clipData` 而判定为「未收到文本」；
收到非空文本且非内部试解析时 SHALL 进入自动落库 / 预填草稿判定，
MUST NOT 停留在空诊断页。页面 SHALL 显式显示「本次入口状态」（字符数 / 来源 / 是否会写库）。
页面 SHALL 分为「本次结果 / 规则与试解析 / 记录」三个页签（第 89 批）。
从外部 Intent 进入 SHALL 默认落在「本次结果」页，从设置页内部入口进入 SHALL 默认落在
「规则与试解析」页。
「本次结果」页 SHALL 置顶常驻结果条，第一屏即显示处理结果类型与原因（含
`REJECTED` 的失败文案）、本次收到的字符数与来源；
MUST NOT 把失败原因藏在长页面底部或与规则编辑、留痕、原文混在同一滚动列。
预填草稿表单 SHALL 紧随结果条与本次识别摘要之后，
`DRAFT` / `REJECTED` / `DUPLICATE` 状态下 SHALL 可编辑并手工保存。
「规则与试解析」页 SHALL 承载自动开关、规则增补、复制提示词与粘贴试解析，且 MUST NOT 写库。
「记录」页 SHALL 承载结果摘要与原文只读查看。
页面 SHALL 以只读方式显示来源、字符数与截断标记、**全部**疑似金额串、
主金额、页面特征数、方向 / 时间 / 收款方命中、严格门槛结论、
缺失项与提示；SHALL 提供一键复制、一键清空与关闭，并 SHALL 用
`SelectionContainer` 允许使用者长按选择原文贴回分析。
设置页 SHALL 提供「自动记账」内部入口（第 107 批起标题去掉「/ 文本诊断」）用于粘贴试解析，
该入口 MUST NOT 自动落库。

#### Scenario: 支付宝账单详情全选分享

- **GIVEN** 使用者在 HyperOS 3.0 的支付宝账单详情页用系统「全选」选中整页文字
- **WHEN** 点「分享」→「离线账本 · 自动记账」
- **THEN** 页面显示来源 `send`、原文全文、全部疑似金额串、主金额与四项命中结果
- **AND** 严格条件满足且自动开关开启时写事务落库，否则显示预填草稿

#### Scenario: 多个金额候选

- **GIVEN** 原文里同时出现 `-15.60`、`15.90`、`-0.30` 或商品说明里的 `6.00元`
- **WHEN** 页面渲染
- **THEN** 全部候选逐条列出，主金额由状态锚点选择，不折叠成「唯一候选」
- **AND** 系统不猜测哪个是真实金额

#### Scenario: 粘贴试解析

- **GIVEN** 使用者在设置页打开「自动记账」
- **WHEN** 粘贴一段原文并点「试解析」
- **THEN** 页面显示只读预演结果
- **AND** 不触发自动落库事务

**理由**：支付宝账单详情是开放集格式，页面必须把原文与命中情况摊开，
让使用者和 AI 能定位失败样例，而不是让规则错误静默进入账本。

---

---

<!-- 归档来源: add-record-tags -->
### Requirement: 设置页提供标签管理入口与独立标签管理页
`SettingsScreen` SHALL 在「账本管理」组提供一行「标签管理」入口，
点击 SHALL 导航到 `composable("tags")` 的独立 `TagManagerScreen`，
二级页 SHALL 隐藏底部 4 Tab 并提供返回。
管理页 SHALL 支持新建、改名、排序、归档标签，SHALL 显示每个标签下的流水笔数；
默认 SHALL 用归档而非物理删除，归档项 MUST NOT 出现在记一笔的多选弹层。
预置「给老婆 / 家用 / 旅行」三个标签 SHALL 只在 `SeedCallback.onCreate` 种入，
使用者归档过的标签 MUST NOT 在下次启动被复活。
页面 SHALL 明示「标签与分类互补：分类一笔一个、标签一笔多个」。
底部 4 Tab 与中央记账按钮 MUST NOT 因本批改变。

#### Scenario: 从设置进入管理页

- **WHEN** 设置页点「标签管理」
- **THEN** 进入独立页、底栏隐藏、可返回

#### Scenario: 改名不重复

- **GIVEN** 标签「家用」下有 12 笔流水
- **WHEN** 改名为「家庭」
- **THEN** 12 笔仍关联同一行标签，列表不出现两个「家庭」

#### Scenario: 归档不复活

- **GIVEN** 使用者归档了预置标签「旅行」
- **WHEN** 重启 App 再进标签管理页
- **THEN** 「旅行」仍为已归档，MUST NOT 被 `SeedCallback` 重新种入为启用态

#### Scenario: 多标签说明可见

- **WHEN** 首次进入标签管理页
- **THEN** 可见「分类一笔一个、标签一笔多个」的口径说明

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 附加金额的录入与展示
记一笔 SHALL 提供「优惠 / 手续费」折叠入口：支出/收入只显示优惠、
转账只显示手续费；填入后 SHALL 即时显示「账单金额（原价） / 优惠 / 实付（上方金额）」
或「转出 / 手续费 / 实付扣款」三行。明细行 SHALL 显示划线原价
与蓝色「优惠 X」小标签，手续费 SHALL 用中性灰标签区分。
详情页 SHALL 以三行展示并支持编辑。系统 MUST NOT 引入会员墙、
MUST NOT 联网、MUST NOT 复制竞品视觉资产。

#### Scenario: 明细一眼看出优惠

- **WHEN** 明细出现原价 500.00 / 优惠 29.99 的流水
- **THEN** 显示划线 500.00 与蓝色「优惠 29.99」，实付 470.01 为主金额

#### Scenario: 转账编辑态不越界

- **WHEN** 编辑一笔转账并填写手续费
- **THEN** 转出/转入账户仍按记录 id 精确回填
- **AND** 本批 MUST NOT 改动 `detail-filter-and-transfer-edit` 的账户回填语义

---

<!-- 归档来源: add-discount-and-fee -->
### Requirement: 附加金额输入框调起数字键盘（第 129 批）
记一笔的「优惠 / 手续费」输入框 SHALL 使用
`KeyboardOptions(keyboardType = KeyboardType.Decimal)`，
MUST NOT 默认调起字母键盘。自动记账预填草稿页的「实付金额」输入框 SHALL 同款。
`RecordEditorViewModel.setExtra()` SHALL 在单一出口过滤为「数字 + 至多一个小数点」，
MUST NOT 让负号 / 字母 / 多小数点进入文本；负号语义 SHALL 仍由
`extraAsDiscount` 开关承担。优惠 sheet 打开时 MUST NOT 自动聚焦
（避免部分 ROM 上 sheet 动画与键盘同时弹导致闪动）。

#### Scenario: 实付 5 优惠 10 的三行预览

- **GIVEN** 记一笔支出主金额填 5.00，优惠 sheet 填 10.00
- **WHEN** 查看三行预览与保存后的详情页
- **THEN** 显示「账单金额（原价）15.00 / 优惠 10.00 / 实付（上方金额）5.00」
- **AND** 保存成功，不出现「优惠金额不能超过账单金额」

---


---

<!-- 第 145 批：统计页接回公共年月浮层；delta 同名 Requirement 归档时不再重复追加 -->
### Requirement: 统计页时间标题 SHALL 复用年月选择浮层（第 145 批）

统计页标题行的时间标题 SHALL 可点开 `ui/components/YearMonthPickerDialog`，
允许一次跳转到任意年份 / 月份，MUST NOT 只提供 `◀ / ▶` 相邻移动。
系统 MUST NOT 为统计页新建第二个年月选择组件或复制 picker 源码。
`MONTH` SHALL 传 `yearMode=false` / `disableEmptyMonths=false` /
`monthCounts=emptyMap()`；`YEAR` 与 `MULTI_YEAR` SHALL 传 `yearMode=true`。
统计页 `◀ / ▶` SHALL 保留，`PeriodSwitcher(state, vm)` /
`CurrencySwitcher(state, vm)` 调用 MUST NOT 改名或移除。

`StatsViewModel.selectPeriod(yearMonth: Int)` SHALL 在 `MONTH` 时更新
`yearMonth` 与 `year`，在 `YEAR / MULTI_YEAR` 时**只**更新 `year`；
两种情形 SHALL 清空 `drillRootId` 并 `reload()`，MUST NOT 调用
`openYear()`（它会把 mode 强制改为 `YEAR`）。
`StatsDrillRange.of` 与 `range(s)` SHALL 保持单一出口。

本 Requirement 是对第 125 批「顶部压成 1 行、时间标题只由 `vm.shift` 驱动」
的显式修订；第 125 批原文保留留痕。

#### Scenario: 月度一次跳到任意年月

- **GIVEN** 统计页处于月度视图
- **WHEN** 点时间标题展开年份网格并选目标年与目标月
- **THEN** 标题更新为目标月，全部卡片按该月重查，mode 仍为「月度」
- **AND** 币种不变，`◀ / ▶` 仍可相邻切换

#### Scenario: 年度与多年只换年不改 mode

- **GIVEN** 统计页处于年度或多年视图
- **WHEN** 点时间标题并在默认展开的年份网格中点某年
- **THEN** 浮层直接关闭，`year` 更新且区间随之平移
- **AND** mode 仍为原来的「年度 / 多年」，`yearMonth` 保持原值

#### Scenario: 空月可选且不新增计数查询

- **GIVEN** 当前年某些月份没有任何流水
- **WHEN** 打开统计页年月浮层
- **THEN** 空月显示 `—` 但仍可点选，MUST NOT 灰显
- **AND** MUST NOT 引入按月计数 DAO 查询或改变币种口径

#### Scenario: 三处既有 picker 零回归

- **GIVEN** 明细页月份条 / 记一笔日期 / 筛选面板起止日期
- **WHEN** 统计页接入浮层后分别打开
- **THEN** 三处行为不变，全仓 `YearMonthPickerDialog` 使用点恰为 4 处


---

<!-- 第 146 批：多年视图跨度可自定义；delta 同名 Requirement 归档时不再重复追加 -->
### Requirement: 多年视图跨度 SHALL 可自定义（第 146 批）

统计页 `MULTI_YEAR` 视图 SHALL 允许使用者设定查看年数，
默认 **5 年**（保持第 23 批口径），合法范围 **2–15 年**。
入口 SHALL 位于 ⋮ 菜单 `PeriodSwitcher` 内且**仅**在 `MULTI_YEAR` 时显示：
预设 `3 / 5 / 10 / 15 年` 四档 SHALL 带 ✓ 标记，并提供「自定义…」自由输入；
自由输入 SHALL 走数字键盘、只接受 2–15 的整数，非法值 MUST NOT 静默变形或落库。

年数 SHALL 收敛为 `StatsUiState.multiYearCount` **单一真相**，
`StatsDrillRange.of(mode, yearMonth, year, multiYearCount)` 是区间换算的唯一出口；
折线取数、`ChartData.fillYearlySeries`、「年均」除数、标题行、横屏趋势标题、
洞察卡分母文案 MUST 全部读同一字段。
系统 MUST NOT 出现「图上有 N 年、卡片仍按 5 年聚合」的静默错账。

年数 SHALL 为**页面内查看态**：MUST NOT 写入 `LedgerPrefs`、
MUST NOT 进入备份 `BackupPreferences` / 全量 CSV 包 / 自动快照，
MUST NOT 因此升备份 `CURRENT`。重启回默认 5 年。
`YearMonthPickerDialog` / `◀▶` / `PeriodSwitcher(state, vm)` /
`CurrencySwitcher(state, vm)` / `openYear()` 行为 MUST NOT 改动。

#### Scenario: 预设档全链路同步

- **GIVEN** 统计页处于多年视图
- **WHEN** ⋮ 里选「10 年」
- **THEN** 标题变「近 10 年 · 至 xxxx」、折线出现 10 个点、
  「年均」除数变 10、洞察卡写「近 10 个自然年」、全部卡片按 10 年区间重查
- **AND** 币种、mode、◀▶ 与点某年下钻年度视图均不变

#### Scenario: 自定义与非法输入

- **GIVEN** 点「自定义…」
- **WHEN** 输入 `7` 并点「应用」
- **THEN** 跨度变 7 年，四档预设均不带 ✓ 而「自定义…」带 ✓
- **WHEN** 输入 `1` / `20` / 字母或留空
- **THEN** 「应用」不可用且提示范围，MUST NOT 把越界值 coerce 后静默生效

#### Scenario: 单一出口防错账

- **GIVEN** 任何调用 `StatsDrillRange.of` 的路径
- **WHEN** 传入越界年数
- **THEN** 单一出口仍 coerce 到 2–15，MUST NOT 出现负区间或空折线
- **AND** 全仓 MUST NOT 残留 `year - 4` 或 `fillYearlySeries(..., 5, ...)` 写死值


## 第 149 批历史留痕（已由第 150 批推翻，不作当前行为）

> `add-net-income-with-cost` 的一次性双录页、成本支出 `excludeFromStats = true`、
> `CostNet.balance` 减成本、v0.2.125 卸载重装、`check_cost_recovery.py` 均已作废，
> 详见 `openspec/changes/archive/2026-12-05-add-net-income-with-cost/`。
> 仍有效的只有数据层：四列快照、DB version 14、备份与全量 CSV 四列兼容，
> 这些已由第 150 批下述正式 Requirement 继承并重新定义。

## 第 150 批归档合并：中奖返款（add-prize-return-from-detail）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-add-prize-return-from-detail/`。

### Requirement: 返款入口并列且表单 MUST 复用现成组件

支出详情页 SHALL 提供与「报销 / 退款」**并列**的「中奖返款」入口，
两者 MUST 是两个独立 `TextButton`，MUST NOT 合并成同一个选择器。
入口 SHALL 仅在 `type == EXPENSE` 且尚无返款流水时可见。

返款表单 SHALL 是独立全屏页（二级页壳），MUST NOT 用 `AlertDialog`；
账户 MUST 用 `AccountSelectDialog`、收入分类 MUST 用 `CategorySelectDialog`、
标签 MUST 用 `TagPickerDialog`、到账时间 MUST 复用 `DateTimeRow`、
金额 MUST 用 `Cents.fromYuan`。
系统 MUST NOT 出现以 `DropdownMenu` 实现的账户或分类选择器。

表单 SHALL 提供交易对方 / 描述 / 备注 / 标签输入框并默认继承原支出值。
到账金额 SHALL 填**毛额**；系统 MUST NOT 提供净额输入框。

**理由**：v0.2.125 用 `DropdownMenu` 自糊选择器、缺字段，真机验证难用。
上一批 `tasks.md` 4.3 / 4.4 其实已写明要复用现成组件，是**实现偏离了 spec**；
本批把这两条升级为机器可检契约，避免再次口头约定、落码走样。
字段多，`AlertDialog` 塞不下且与选择器嵌套，会重演第 147 批「模态壳不嵌套」的坑。

#### Scenario: 两个入口并列

- **GIVEN** 打开一笔尚无返款的支出详情
- **WHEN** 看详情页底部操作区
- **THEN** 同时出现「报销 / 退款」与「中奖返款」两个并列按钮，文案各自独立

#### Scenario: 选择器是现成组件

- **GIVEN** 打开「中奖返款」页
- **WHEN** 点账户或分类
- **THEN** 弹出既有底部 sheet 选择器（含搜索 / 归档角标），MUST NOT 是下拉菜单

#### Scenario: 字段预填且可改

- **GIVEN** 原支出带对方「体彩 3201 网点」与标签「彩票」
- **WHEN** 打开返款页
- **THEN** 对方与标签已预填，改后按改后值落库，原支出不变

---

### Requirement: 关于页举例随新流程改写

`AppFacts.MECHANISMS` SHALL 提供「中奖返款怎么记」条目，用具体数字讲清
「先记一笔支出 → 中奖了进详情点入口 → 没中奖不用管」，并保留
「中奖 10 零收入 / 中奖 5 记支出 5」两个边界。
举例 MUST 拆 6~8 行短句、每行 ≤28 字，MUST NOT 承载 `deduction`、
四列、快照等设计口径。

**理由**：关于页是使用者自查入口，流程变了文案不跟着变会误导。

#### Scenario: 举例与 UI 逐词对齐

- **GIVEN** 打开设置 → 关于 → 机制速查
- **WHEN** 展开「中奖返款怎么记」
- **THEN** 文案描述的路径与真机「记一笔 → 详情页并列入口」一致

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：记一笔新增「本金回收」入口（第 149 批）。


## 第 151 批归档合并：关于页四块分区（refine-about-page-sections）

> 原 delta 的 `ADDED Requirements` 已逐条合入本节，主 spec 自此描述当前行为。
> 归档目录：`openspec/changes/archive/2026-12-05-refine-about-page-sections/`。

### Requirement: 关于页分为版本说明与三块条目区

关于页 SHALL 依次呈现四个区块：**版本说明**、**机制说明**、**案例**、
**常见问题**。版本说明 SHALL 承载版本号、权限与隐私基线，
MUST NOT 再与机制条目混在同一张卡片里。
「机制速查」标题 SHALL 改名为「机制说明」。

系统 SHALL 提供「案例」独立区块，且与机制说明、常见问题互不混排。
案例 SHALL 至少包含「中奖返款怎么记」与「报销 / 退款怎么记」两条场景举例。

**理由**：使用者真机反馈版本 / 权限与机制混在一起、案例缺位；
把「怎么用」从「是什么」里拆出来，扫一眼就能找到该看哪块。

#### Scenario: 四块顺序与标题

- **GIVEN** 打开设置 → 关于
- **WHEN** 从上到下看页面
- **THEN** 依次出现「版本说明」「机制说明」「案例」「常见问题」四个区块标题
- **AND** 不再出现「机制速查」标题

#### Scenario: 版本与权限只在版本说明里

- **GIVEN** 打开关于页
- **WHEN** 查看版本说明区块与其详情页
- **THEN** 区块内显示 `BuildConfig.VERSION_NAME`，详情页显示离线定位与
  `AppFacts.PRIVACY_BASELINE`
- **AND** 机制说明 / 案例 / 常见问题三块里 MUST NOT 重复渲染版本号或隐私基线

---

### Requirement: 关于页条目整行可点并进入通用详情页

关于页的每一个条目（含版本说明）SHALL 是**整行可点击**的
`Row(Modifier.fillMaxWidth().clickable(...))`，右侧图标仅作视觉提示，
MUST NOT 承载点击。点击任意位置 SHALL 进入同一套 `AboutDetailScreen`，
路由 SHALL 为 `about-detail/{group}/{index}`，只带两个短参数，
MUST NOT 把正文文本塞进路由。

系统 MUST NOT 再出现 `ExpandableCard`、展开态 state、
「展开」/「收起」`TextButton` 或任何需要精确点中小按钮的交互。

详情页 SHALL 用 `SettingsPageTopBar` 二级页壳，正文 SHALL 用
`MaterialTheme.typography.bodyLarge`，`
` 自然换行，
MUST NOT 用 `bodySmall` 或其他缩小字号承载长说明。

**理由**：现有「展开」按钮点区太小、正文被挤成 `bodySmall`；
换页后整行都是点区，长文也有足够宽度与字号。

#### Scenario: 点行首也能进详情页

- **GIVEN** 关于页「案例」区块的「中奖返款怎么记」一行
- **WHEN** 点击该行最左侧文字区域（不是右侧图标）
- **THEN** 进入「中奖返款怎么记」详情页，正文为 `bodyLarge`、8 行不挤
- **AND** 顶栏返回与系统返回都回到关于页

#### Scenario: 展开控件回归被拦下

- **GIVEN** 有人把某条目改回 `ExpandableCard` 或「展开」按钮
- **WHEN** 跑 `check_about_and_launcher.py`
- **THEN** 返回非 0 并指出「MUST NOT 残留 ExpandableCard / 展开 / 收起」

---

### Requirement: 关于页行留白压缩且触控高度不退化

关于页 SHALL 把条目行从「Card 外边距 + Card 内边距 + TextButton」
压缩为单行 `padding(horizontal = 12.dp, vertical = 9.dp)`，
区块标题 padding SHALL 从 `top=16, bottom=4` 收到 `top=10, bottom=2`，
区块之间 SHALL 用细分割线代替卡片阴影。
压缩后每行触控高度 MUST NOT 低于 40dp。

**理由**：使用者真机反馈每行留白非常大；但压缩不能以牺牲可点性为代价
（与上一条 Requirement 的整行点击互为约束）。

#### Scenario: 紧凑但仍好点

- **GIVEN** 关于页滚动到「机制说明」中段
- **WHEN** 连续点相邻两条
- **THEN** 两次都准确进入各自的详情页，MUST NOT 因行距过小而误触邻行

---

### Requirement: 案例以具体数字与短行表达

`AppFacts` SHALL 提供 `CASE_STUDIES` 列表，含三条：
「中奖返款怎么记」「报销 / 退款怎么记」「余额调整怎么用」。
每条 SHALL 用转义 `
` 拆成 6~9 行短句、每行 ≤28 字、
词与 UI 逐词对齐，并用一组具体数字讲清流程。

「报销 / 退款怎么记」SHALL 用 100 / 60 / 40 讲清全额与部分报销，
并写明「统计支出 0，收入不增加」「剩余可报 40」，
与第 147 / 148 批退款净额口径一致。
案例 MUST NOT 承载 `deduction`、阈值、快照字段、备份兼容等设计口径。

**理由**：§7.114 已验证「一组数字比一段抽象说明好懂」；
使用者这次点名要彩票与退款两种场景。

#### Scenario: 退款案例与 UI 逐词对齐

- **GIVEN** 打开「报销 / 退款怎么记」详情页
- **WHEN** 阅读正文
- **THEN** 出现「报销 / 退款」「到账账户」「剩余可报 40」「统计支出 0」
- **AND** 文案词与支出详情页原词一致，MUST NOT 另造叫法

#### Scenario: 案例不承载设计口径

- **GIVEN** 三条案例文案
- **WHEN** 跑静态契约与单测
- **THEN** 行数与行长合规，且 MUST NOT 出现「尾差阈值」「hasAnchorSnapshot」等串

---

### Requirement: AppFacts 提供四块单一解析出口

`AppFacts` SHALL 保持纯 JVM、无 Android / Room 依赖，
SHALL 提供四个 `GROUP_*` 常量与 `resolve(group: String, index: Int): Pair<String, String>?`，
覆盖版本说明 / 机制说明 / 案例 / 常见问题四块。
未知 group 或越界 index SHALL 返回 `null`；UI SHALL 只通过该出口取数据，
MUST NOT 自行复制一份文案或自行 `when` 分派列表。

版本号 SHALL 仍只来自 `BuildConfig.VERSION_NAME`，由 NavHost 传入详情页；
`AppFacts` MUST NOT 硬编码版本号或读编译期常量。

**理由**：第 108 批收口的单一真相不能因为换了页面结构又散开；
新增条目只改一处，详情页与静态脚本都跟着生效。

#### Scenario: 越界不崩

- **GIVEN** 路由 `about-detail/faq/999`
- **WHEN** 打开该页
- **THEN** `resolve` 返回 null，页面显示「内容不存在」并可返回
- **AND** MUST NOT 抛异常或白屏

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：关于页三段式与可展开卡片（第 108 批）。


## 第 152 批归档合并：图标导入格式扩展（extend-icon-import-formats）

> 原 delta 的 `ADDED Requirements` 与 `MODIFIED Requirements` 已逐条合入本节，
> 主 spec 自此描述当前行为。归档目录：`openspec/changes/archive/2026-12-06-extend-icon-import-formats/`。

### Requirement: 自定义图标导入收 PNG / JPG / WebP 三种格式

账户编辑页的图标文件选择器 SHALL 同时接受
`image/png`、`image/jpeg`、`image/webp`，按钮文案 SHALL 从「导入 PNG」
改为「导入图片」，MUST NOT 再暗示只支持 PNG。

系统 SHALL 在导入前按 magic bytes 显式识别三种格式；
其他格式 SHALL 明确提示「不支持的图片格式，请用 PNG / JPG / WebP」。
单次读取 SHALL 有字节上限，MUST NOT 把整图无上限读进内存。

**理由**：使用者手头只有 JPG 时导入被拒；WebP 原生带 alpha，
与现有管道几乎零成本兼容，没理由不收。

#### Scenario: 三种格式都能被选中

- **GIVEN** 相册里各有一张 PNG / JPG / WebP
- **WHEN** 点「导入图片」打开文件选择器
- **THEN** 三种都能选中并进入导入流程，MUST NOT 被 MIME 过滤掉

#### Scenario: 超大全图不 OOM

- **GIVEN** 一张超过字节上限的图片
- **WHEN** 确认导入
- **THEN** 明确提示「文件过大，请压缩后导入」，图标引用保持原值
- **AND** MUST NOT 因无上限读字节导致 OOM

---

### Requirement: 无 alpha 输入按纯色背景抠成透明且复杂背景明确拒绝

导入器 SHALL 把像素分成两条路径：

- **已有透明像素**（透明底 PNG / WebP）→ 走原有管道，逐像素行为零改动，
  含原「白圆底 / 大面积白底」检测。
- **完全不透明**（JPG / 不透明 WebP）→ 估算纯色背景；
  背景一致（边缘样本与均值差 ≤24 的占比 ≥0.85）时 SHALL 抠成透明，
  并按线性 alpha 做颜色反混合，MUST NOT 留一圈浅色描边；
  背景不一致（照片 / 渐变 / 多色）时 SHALL 返回 null 并**明确拒绝**，
  MUST NOT 静默产出脏图标。

抠图后 SHALL 校验「确实抠出透明区域」且「非透明 bbox 明显小于整图」，
否则明确提示「没识别出图形，请换纯色背景或透明底图」。
无 alpha 路径 MUST NOT 再套一次白圆底检测，避免把正常的
「白底彩色 logo」误拒。

**理由**：JPG 无 alpha，直接放行必撞原「请使用透明底 PNG」；
使用者明确接受「只抠纯色、复杂背景拒绝」的能力边界。

#### Scenario: 纯白底红色圆的 JPG

- **GIVEN** 一张纯白底、中心红色圆的 JPG
- **WHEN** 确认导入
- **THEN** 外圈 alpha 为 0、中心不透明、边缘像素不含白晕
- **AND** 输出与预制图标同构，图标引用更新为新的 `custom:<uuid>`

#### Scenario: 复杂背景被明确拒绝

- **GIVEN** 一张风景照片或多色渐变背景的 JPG
- **WHEN** 确认导入
- **THEN** 提示「背景太复杂，请换纯色背景图，或用透明底 PNG / WebP」
- **AND** 图标引用保持原值，MUST NOT 写入任何文件

---

### Requirement: EXIF 方向校正且零新增依赖

系统 SHALL 对 JPEG 读取 EXIF Orientation（TIFF IFD0 tag `0x0112`，值 1..8），
在抠背景之前用 `Matrix` 校正旋转 / 翻转。
解析 SHALL 由纯 JVM 代码完成，MUST NOT 新增 `androidx.exifinterface`
或任何 Gradle 依赖；解析异常 / 无 APP1 段 SHALL 返回 1（不旋转）且不崩。

**理由**：手机横拍 JPG 常带 EXIF 旋转，`BitmapFactory` 不自动处理；
项目一贯零新增依赖，手写最小解析可单测。

#### Scenario: 横拍图标不躺倒

- **GIVEN** 一张 EXIF orientation=6（顺时针 90°）的纯色底 JPG
- **WHEN** 确认导入
- **THEN** 校正后图形正立，与相册预览方向一致
- **AND** `build.gradle.kts` 无新增 `implementation`，无 `ExifInterface` 引用

---

### Requirement: 导入文案如实反映能力边界

`AppFacts`「自定义账户图标规格」SHALL 写明
「透明底 PNG / WebP，或纯色底 JPG；复杂背景会被拒绝」，
并保留 128×128 白圆底、104px 徽记、保留原色、不进加密主备份、
可清理未使用文件等既有口径。

原文「App 不做自动抠图」SHALL 改为「只抠纯色背景，复杂背景不做」，
MUST NOT 继续写「完全不抠」误导使用者。
账户编辑页提示与图标管理页空态 MUST 同步，MUST NOT 残留「导入 PNG」。

#### Scenario: 关于页说法与真机一致

- **GIVEN** 打开关于 → 机制说明 → 自定义账户图标规格
- **WHEN** 阅读正文
- **THEN** 出现三种格式与「复杂背景会被拒绝」
- **AND** MUST NOT 出现「只收透明底纯图形 PNG」或「不做自动抠图」旧串

---

### Requirement: 自定义图标导入的同构输出（原第 82 / 111 / 112 批）

**变更**：输入格式扩展为三种，但输出契约不变 ——
所有格式导入后 SHALL 统一存成 `128×128` 白圆底 +
中央 `104px` 透明徽记的 `uuid.png`，渲染仍走 `Color.Unspecified` 保留原色。
`listRefs` / `load` / `delete`、`.icons.zip` 伴随包与孤儿清理 SHALL 零改动。

原有透明底校验（`require(transparent > 0)`）与白圆底检测
（coverage ≥0.80、whiteRatio ≥0.40）SHALL 保留在**已有 alpha 路径**，
MUST NOT 被新分支绕过或删除。

**理由**：格式扩展的本质是「无 alpha 输入在 App 内变成 alpha」，
不是换输出格式；同构一旦破坏，26 个预制、渲染、备份、静态契约全要翻。

#### Scenario: 透明底 PNG 零回归

- **GIVEN** 一张原先可导入的透明底 PNG
- **WHEN** 用新版本导入
- **THEN** 输出像素与改动前一致，走原有透明底路径
- **AND** 白圆底检测仍会拒绝自带白圆底的透明 PNG

#### Scenario: 旧引用与备份往返不丢

- **GIVEN** 已有账户引用 `custom:<uuid>`，并导出过 `.icons.zip`
- **WHEN** 升级到新版本后查看 / 恢复备份
- **THEN** 图标照常显示，MUST NOT 因文件名或解码路径变化而丢失

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：非透明图一律明确拒绝（第 82 批口径）。


### 第 152 批真机修复（v0.2.129）

- 根因：无 alpha 路径 `src.setPixels` 基于 `copy(ARGB_8888, false)` 的不可变 bitmap，
  抛 `IllegalStateException: Bitmap is immutable`，表现为「除透明底 PNG 外全部导入失败」。
- 修复：`copy(ARGB_8888, true)`；系统英文异常统一包装成中文可读提示，
  并在账户编辑页失败时弹 Toast，MUST NOT 再出现「没有失败原因」。
- 使用者三张验证图均为 **JPEG 内容 / `.png` 后缀**，印证「按 magic bytes 而非扩展名识别」的必要性。


## 第 153 批归档合并：图标多账户复用（reuse-custom-icon-refs）

> 原 delta 的 `ADDED Requirements` 与 `MODIFIED Requirements` 已逐条合入本节，
> 主 spec 自此描述当前行为。归档目录：`openspec/changes/archive/2026-12-06-reuse-custom-icon-refs/`。

### Requirement: 账户编辑页提供「本机」已导入图标选择入口

账户编辑页的图标区 SHALL 提供 4 个并列按钮：
「预置」「本机」「导入」「自动」。
「本机」SHALL 展开 `AccountCustomIcons.listRefs(context)` 返回的已导入图标网格，
选中后 SHALL 直接复用该 `custom:<uuid>` 引用，MUST NOT 生成新文件。

「预置」与「本机」的展开态 SHALL 互斥，点开一个 MUST 关闭另一个。
本机网格 SHALL 与预置网格同构：`chunked(5)` 排列、`AccountIconBox` 渲染、
选中态用主色 12% 底色、单行最小高度 44dp；
MUST NOT 套内层 `verticalScroll`（外层全页滚动已能带到）。

导入成功后新 ref SHALL 立刻追加进本机网格，不需重开编辑对话框。

**理由**：使用者反馈「导入的图片要给多个账户使用，每个都要自己导入，造成重复」；
数据模型本就允许多账户共用同一 ref，缺的只是选择入口。

#### Scenario: 第二个账户复用同一图标

- **GIVEN** 账户 A 已导入并关联 `custom:u1`，账户 B 正在编辑
- **WHEN** 点「本机」并在网格里选中 `u1` 的缩略图，保存
- **THEN** B 的 `iconRef` 为 `custom:u1`，与 A 指向同一文件
- **AND** `filesDir/account-icons/` 下 MUST NOT 新增第二个 PNG 文件

#### Scenario: 互斥与即时可见

- **GIVEN** 「预置」网格已展开
- **WHEN** 点「本机」
- **THEN** 预置网格收起、本机网格展开，两个网格 MUST NOT 同时显示
- **AND** 刚导入的新图标无需重开对话框就能在本机网格里看到

---

### Requirement: 管理页文案如实反映共享与删除契约

「记账配置 → 账户图标」页 SHALL 保留「被 N 个账户使用」标签，
SHALL 在空态与统计卡说明「已有图标可在其他账户的『本机』里直接选用、
同一图标可给多个账户用、不会重复落盘」。

底部说明 SHALL 改为「换掉某个账户的图标不会删文件；最后一个账户也换掉后，
文件才会在『清理全部未使用』里出现」，
MUST NOT 继续写「被使用的图标请到对应账户换掉、保存后文件会自动清理」。

**理由**：删除契约变了，说明文字不跟着改会把使用者引导去逐个换图标，
正是这次要消除的重复劳动。

#### Scenario: 共享后的管理页

- **GIVEN** 两个账户共用 `custom:u1`
- **WHEN** 打开账户图标管理页
- **THEN** 该图标显示「被 2 个账户使用」，且不出现在「清理全部未使用」计数里
- **AND** 页面文案说明可在其他账户直接选用

---

### Requirement: 单一真相说明可复用

`AppFacts`「自定义账户图标规格」SHALL 补一句
「已导入的图标可在其他账户的『本机』里直接选用，不会重复存文件」，
并保留 128×128 白圆底、104px 徽记、保留原色、PNG / JPG / WebP 三格式、
复杂背景拒绝、不进加密主备份、可清理未使用文件等既有口径。
MUST NOT 在别处另写一份图标规格说明。

#### Scenario: 关于页说法与真机一致

- **GIVEN** 打开关于 → 机制说明 → 自定义账户图标规格
- **WHEN** 阅读正文
- **THEN** 出现「本机」复用说明
- **AND** 关于页仍通过 `AppFacts.MECHANISMS` 取数据，无第二份文案

---

### Requirement: 账户图标关联与编辑表单（第 82 / 111 / 113 批）

**变更**：仅新增「本机」入口与互斥展开态。
`collectOldCustom` / `pendingDeleteRefs`、`EditAccountDialog` 11 参数签名、
`onConfirm` 传出 `iconRef` 与待删引用、设置一级 7 个入口 SHALL 全部零改动。
「自动」按钮仍把 `iconRef` 置空并回退按名称推断。

**理由**：共享不需要改数据契约，只补 UI；把签名与收集逻辑一起动会 unnecessarily
扩大回归面，违反第 113 批已经稳定的表单契约。

#### Scenario: 编辑表单零回归

- **GIVEN** 编辑任一账户
- **WHEN** 查看 `onConfirm` 参数与保存链路
- **THEN** 仍是 11 参数、`pendingDeleteRefs` 仍只记录不删
- **AND** 「自动」仍能回退到按名称推断图标

> 本批 `REMOVED Requirements` 不进主 spec（旧契约已失效）：图标区仅三按钮且本机图标只能逐账户导入（第 82 批隐含口径）。

---

## 第 154/155/156 批归档合并（截图 OCR 能力，主线封存）

> 本批完整 OCR 实现已存分支 `archive/screenshot-ocr-full`；
> 以下为 **main 封存后的现行契约**，不是完整 OCR 的现行行为。


### Requirement: 截图识别入口封存态给出中文提示且文本入口零回归

系统 SHALL 保留 `image/*` 并列入口与 `OcrSourcePolicy` 仅草稿护栏；
主线封存（实现未打进包）时，`OcrEngineProvider.create()` 返回 null，
页面 SHALL 显示 `OcrEngineProvider.SEALED_MESSAGE`，
MUST NOT 抛英文异常、MUST NOT 假装识别成功、MUST NOT 写库。
`text/plain` 的自动记账入口、解析规则、草稿页选择器与去重 SHALL 零改动。
完整启用步骤 SHALL 由 `docs/OCR封存与启用.md` 单一维护。

**理由**：使用者 2026-12-06 真机结论 —— 可提取文本，但账单本身信息有限、
主要用支付宝且文本分享基本可自动入库，OCR 提升有限，故主线封存。

#### Scenario: 封存版点击截图识别

- **GIVEN** 主线封存版
- **WHEN** 点「离线账本 · 截图识别」
- **THEN** 显示含「已封存」与「文本分享」的中文提示
- **AND** 支付宝文本分享自动入库路径零回归


---

## 第 157/158/161 批归档合并

> 归档日期 2026-12-07。第 157 批（退款可指定时间 + 刷卡金返还案例）、
> 第 158 批（权益钱包优先抵扣 + 立减金案例，改表 14→15）、
> 第 161 批（分类占比卡收支切换，零改表）的 delta 已逐条合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 修订留痕见
> `openspec/changes/archive/2026-12-07-*`。同名 MODIFIED 已在上方整块替换；
> REMOVED「分类占比卡提供分类管理短跳转」已从 reporting-ui 删除。

### Requirement: 退款对话框提供日期与时间选择

原支出详情页的「报销 / 退款」`AlertDialog` SHALL 在「到账账户」下方
提供 `DateTimeRow`，可分别选日期与时刻，默认当前时刻、可点「今天」复位。
实现 SHALL 复用 `PrizeReturnScreen` 现成的 `DateTimeRow` /
`LedgerDatePicker` / `TimePickerDialog` 与时区换算（`LedgerClock.zoneId`），
MUST NOT 另写一套时间组件或时区逻辑，MUST NOT 使用下拉框。

账户选择器与日期 / 时间 picker SHALL 与 `AlertDialog` **互斥**：
任一 picker 展开时先收起对话框、选完再重开；
`settleAmount` / `settleToAccountId` / `settleTimestamp` SHALL 置于顶层
composable state，切换时 MUST NOT 丢失。沿用第 147 批「模态壳不嵌套」口径。

**理由**：中奖返款页已验证过这套组合；退款是 `AlertDialog`，
不按互斥壳处理会出现嵌套模态壳、金额丢失或点区失效。

#### Scenario: 选完时间金额不丢

- **GIVEN** 退款对话框已填 0.18、到账账户已改成另一张卡
- **WHEN** 点日期 picker 选 12-01、再点时间 picker 选 12:14
- **THEN** 对话框重开后金额仍 0.18、到账账户仍是那张卡
- **AND** 显示 12-01 12:14

#### Scenario: 不嵌套模态壳

- **GIVEN** 退款对话框展开
- **WHEN** 点日期或时间
- **THEN** 先收起 `AlertDialog` 再展示单个 picker，MUST NOT 同时存在两层 dialog

---

### Requirement: 关于页案例新增「刷卡金返还怎么记」

`AppFacts.CASE_STUDIES` SHALL 由 3 条增至 4 条，新增标题
「刷卡金返还怎么记」，内容 SHALL 含具体数字 18 / 0.18 / 17.82、
「应还款直接少了」「报销 / 退款」「到账」「明细」「统计」等 UI 原词。
案例 SHALL 按 §7.114 用转义 `\n` 拆 6~9 行、每行 ≤28 字，
MUST NOT 承载设计口径（阈值 / 字段名 / 快照），
MUST NOT 混入 `MECHANISMS` 或 `FAQS`。
关于页四块结构、整行可点、详情页 `bodyLarge` 与 `AppFacts.resolve()`
单一出口 SHALL 零改动。

**理由**：使用者真机确认「应还款直接减少」，这类小额多次返还
容易被误当成「只是额度未入账」而记错；案例把事实前提写清，
与「中奖返款」「报销 / 退款」两条形成可区分的三种返还场景。

#### Scenario: 案例整行可点进新页

- **GIVEN** 打开关于 → 案例
- **WHEN** 点「刷卡金返还怎么记」整行
- **THEN** 进入 `about-detail` 新页，正文 7 行短句、`bodyLarge` 字号
- **AND** 返回后四块标题不变

#### Scenario: 旧案例零回归

- **GIVEN** 关于页案例区
- **WHEN** 点「中奖返款怎么记」「报销 / 退款怎么记」「余额调整怎么用」
- **THEN** 三条仍逐字可点开，内容零改动

---

### Requirement: 记一笔提供「用权益账户抵扣」入口且复用现成选择器

EXPENSE 表单 SHALL 在「优惠 / 分期 / 标签 / 模板」同族 chips 栏新增
「用权益账户抵扣」入口，点开用现成 `AccountSelectDialog` 选账户，
候选 SHALL 限定 `AccountType.PREPAID`、未归档、与实付账户同币种。
分类 / 标签 / 时间 SHALL 复用 `CategorySelectDialog` /
`TagPickerDialog` / `DateTimeRow`，MUST NOT 使用 `DropdownMenu`，
MUST NOT 另写时间组件。保存前 SHALL 预览
「原价 X / 立减金 Y / 实付 Z」，MUST NOT 静默拆成两条。

**理由**：第 151 批真机已验证下拉框手感差、缺对方等输入框；
现成选择器与字段组件是既有稳定契约。

#### Scenario: 预览后再保存

- **GIVEN** 原价 200、立减金余额 30
- **WHEN** 选「用权益账户抵扣」
- **THEN** 预览显示「原价 200 / 立减金 30 / 实付 170」后才可保存

---

### Requirement: 同组两条在详情页合成展示

明细列表 SHALL 仍显示两条流水（对齐账户流水）；
记录详情页 SHALL 按 `paymentGroupId` 查同组记录，合成显示
「原价 / 权益抵扣 / 实付」，字号沿用 `bodyLarge`。
删一条时同组另一条 MUST NOT 跟着删；回收站恢复后关联 MUST 不丢。

**理由**：列表要能逐笔对账，人读的「一笔消费」要在详情页还原，
两者不冲突。

#### Scenario: 混合抵扣详情

- **GIVEN** 一笔 200 / 30 / 170 的混合抵扣
- **WHEN** 打开任一详情
- **THEN** 显示合成三段且两条流水仍可在明细列表分别看到

---

### Requirement: 关于页案例新增「立减金怎么记」

`AppFacts.CASE_STUDIES` SHALL 由 4 条增至 5 条，新增标题
「立减金怎么记」，含 5000 / 1000 / 4000 具体数字与
「充值 / 储值卡」「报销 / 退款」「到账」「统计」「明细」
「用立减金抵扣」等 UI 原词，转义 `\n` 拆 6~9 行、每行 ≤28 字，
MUST NOT 承载 `paymentGroupId` / 「原价」等设计口径。
本批 MUST NOT 重复修改第 157 批已追加的「刷卡金返还怎么记」锚点。

**理由**：使用者要求两种场景都进案例；场景 1 的入口随本批才存在，
故案例与本批实现同批落地，保证「词与 UI 逐词对齐」。

#### Scenario: 五条案例均可点开

- **GIVEN** 关于 → 案例（5 条）
- **WHEN** 逐条整行点击
- **THEN** 均进入 `about-detail` 新页，`bodyLarge` 字号，返回后四块不变

---

### Requirement: 分类占比卡提供支出与收入切换

统计页分类占比卡 SHALL 在标题右侧提供**单枚**可点 chip，在
「支出 / 收入」两个维度间切换，默认 SHALL 为支出。停在支出维度时
文案 SHALL 为「支出 ⇌」，停在收入维度时 SHALL 为「收入 ⇌」；
点击 SHALL 只切到另一维度，MUST NOT 重置月份 / 年 / 多年周期、
币种、大类 / 小类口径或趋势指标，MUST NOT 写 prefs 持久化
（冷启动 SHALL 回默认支出），并 SHALL 关掉已展开的下钻 sheet。

chip 选中态 SHALL 用 `LedgerColors.ExpenseRed` / `LedgerColors.IncomeGreen`
浅底；`applyReverseColors` 反转开关与全局配色板 MUST NOT 改动。
MUST NOT 使用两枚并列 Tab、蓝底 `StatsHeader`、「分析 / 概览」双 Tab
或 `DropdownMenu`；MUST NOT 新增第二个「分类管理」入口。
左上角「蓝色竖条 + 纯文本大类 / 小类 + 独立半箭头图标」SHALL 保留，
与右上角 chip 是两个独立维度，互不重置。

**理由**：使用者 2026-12-07 真机对照一羽后明确「分类管理在这边用处不大、
使用率低，换成收入和支出切换，默认支出」。第 70 批「不加回右上支出 ⇌」
是当时范围收窄，不是永久禁令；本批由使用者显式提出后翻转。

#### Scenario: 默认支出并一次切到收入

- **GIVEN** 首次打开统计页，当月有支出与收入流水
- **WHEN** 查看分类占比卡
- **THEN** 右上角显示「支出 ⇌」，环中心为「净支出 ¥X」，图例为支出分类
- **AND** 点一次后显示「收入 ⇌」、环中心「净收入 ¥Y」、图例为收入分类且金额为绿色

#### Scenario: 换周期不重置维度

- **GIVEN** 已切到收入维度、大类口径、指定币种
- **WHEN** 切到另一个月份 / 年 / 多年，再切小类口径
- **THEN** 仍停在收入维度、口径与币种不变，饼图按新周期重算
- **AND** 冷启动后回到默认支出

---

### Requirement: 分类管理入口收归设置页

统计页分类占比卡 SHALL NOT 再提供「分类管理 ›」短跳转；
`StatsScreen` 与 `CategoryShareCard` 的 `onOpenCategories` 参数、
`LedgerApp` 的对应传参 SHALL 删除。分类管理功能 SHALL 继续由
设置页既有「分类管理」一级卡进入，Navigation 路由 `categories` SHALL 保留，
MUST NOT 删路由、MUST NOT 新增入口层级、MUST NOT 改成 ⋮ 菜单项。

**理由**：设置页已有同名一级卡，统计页这条短跳转使用率低且占右上角位置；
删的是重复入口，不是功能。

#### Scenario: 功能不丢

- **GIVEN** 统计页已无「分类管理 ›」
- **WHEN** 从设置 →「分类管理」进入
- **THEN** 两级分类列表 / 新增 / 改名 / 排序 / 归档仍可用，返回后底部仍是 4 个 Tab

---

### 归档附注 · 第 157 批 · 第 159 批真机修复修订（v0.2.136）

使用者真机发现两处回归，均为实现偏离、不是新功能，随本批修正：

1. **时间弹窗在下层、选不了时间**：时间 picker 分支在重组里立即执行
   `showSettleTimePicker = false`，使 `AlertDialog` 当帧重新出现，
   盖住随后同步 `.show()` 的 `android.app.TimePickerDialog`。
   改为 `LaunchedEffect(Unit)` 只 show 一次、平台 dialog 的
   `setOnDismissListener` 里才复位；日期 picker 是 Compose
   `DatePickerDialog`，本身不受影响。
2. **点入口回到列表页 / 系统手势返回退出 App**：两个入口都执行了
   `actionRow = null`，详情页让位回列表、且详情页自带的 `BackHandler`
   随之消失；中奖返款是普通全屏 Composable（非路由、非 Dialog），
   没有任何返回消费者，系统 back 直接收掉 Activity。

现行口径（与上方 Requirement 冲突时以本节为准）：

- 点「报销 / 退款」/「中奖返款」SHALL **保留 `actionRow`**，
  详情页留在底层，弹窗 / 全屏页盖在其上；关闭后回到详情页，
  MUST NOT 退回明细列表页。
- `prizeReturnRow != null` 与 `settleTarget != null` 两个二级态 SHALL
  各自挂 `BackHandler`；系统手势返回 MUST 先关这一层，
  MUST NOT 退出 App。退款态的 BackHandler 在 picker 展开时
  SHALL 只关 picker，未展开时才关整个弹窗。
- 退款成功 / 返款保存 SHALL `detailRevision++`，三个摘要
  `produceState` 的 key MUST 含 `detailRevision`，否则保留详情页后
  「已退累计 / 剩余可报」不会刷新。
- 退款弹窗的关闭 SHALL 走单一出口 `closeSettle()`，
  系统返回 / 取消 / 保存成功共用，MUST NOT 再有第二份清理代码。

`check_settlement_time.py` 正面锁上述锚点、反面主动拦
「分支里立即复位 state」与「两个入口仍置 `actionRow = null`」。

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

### Requirement: 支出详情页并列第三入口且表单复用现成组件

支出详情页 SHALL 在「报销 / 退款」「中奖返款」旁并列提供第 3 个
`TextButton`「返红包 / 赠送」，三者 SHALL 是独立按钮，
MUST NOT 合并成同一个选择器。入口 SHALL 仅在 `type == EXPENSE` 时可见。

表单 SHALL 是独立全屏页（二级页壳），MUST NOT 用 `AlertDialog` 嵌套模态壳；
账户 MUST 用 `AccountSelectDialog`、收入分类 MUST 用
`CategorySelectDialog`、标签 MUST 用 `TagPickerDialog`、
到账时间 MUST 复用 `DateTimeRow` + `LedgerDatePicker` +
`android.app.TimePickerDialog`、金额 MUST 用 `Cents.fromYuan`。
系统 MUST NOT 出现 `DropdownMenu` 实现的账户或分类选择器，
MUST NOT 另写时间组件或时区逻辑。

表单 SHALL 提供交易对方 / 描述 / 备注 / 标签输入框并默认继承原支出值。
金额 SHALL 填**毛额**，系统 MUST NOT 提供净额输入框。
点击入口 SHALL 保留 `actionRow`、二级态挂 `BackHandler`、
关闭后回详情页 MUST NOT 退回明细列表页或退出 App；
保存成功 SHALL `detailRevision++` 让摘要刷新
（沿用第 150/159 批口径）。

**理由**：第 151 批真机已验证下拉框手感差、缺对方输入框；
第 159 批已修过「时间弹窗在下层」「手势返回退出 App」两处回归。
现成选择器与返回栈契约是既有稳定资产，新入口 MUST NOT 再走样。

#### Scenario: 填完毛额不丢值

- **GIVEN** 返红包页已填 20、到账账户改成储值卡、时间选 12-06 21:00
- **WHEN** 点日期 picker 再点时间 picker
- **THEN** 金额与账户不丢，显示 12-06 21:00，保存生成一条 INCOME

#### Scenario: 手势返回不退出 App

- **GIVEN** 返红包全屏页已打开
- **WHEN** 用系统手势返回
- **THEN** 回到支出详情页（非明细列表页、非桌面）
- **AND** 三个入口仍可再次点击

### Requirement: 四类关联记录整行可点跳原流水

详情页 SHALL 提供统一「关联记录」只读区块，覆盖 SETTLEMENT
（`linkedRecordId`）/ 中奖返款 INCOME（`costRecordId`）/
返红包 INCOME（`giftRecordId`）/ 权益抵扣同组两条
（`paymentGroupId`，按 gid 且排除自身）四类。
每条 SHALL 整行 `clickable`、触控区 ≥40dp，点击 SHALL 换当前 `row`
而不新开路由，系统返回 SHALL 回当前详情页。
区块 SHALL 与「退款记录」「中奖返款」「合成三段」并列独立，
MUST NOT 混进 `SettlementSummary` / `PrizeReturnSummary` /
`WalletOffsetSummary`；字号沿用 `bodyLarge`。

原支出详情页 SHALL 另显示「返红包记录」正向摘要，
按时间列出全部关联 INCOME，MUST NOT 套 `LIMIT 1`。

**理由**：使用者真机反馈「报销/退款产生的流水里不展示关联的是哪笔流水，
只有支出的那条流水可以看到有退款记录」。
四类关联是同一缺陷的四个面，统一区块避免四套交互。

#### Scenario: 从退款流水反查

- **GIVEN** 一条 SETTLEMENT 100
- **WHEN** 打开它的详情页
- **THEN** 「关联记录」显示原支出 100 的对方 / 时间 / 账户，整行可点
- **AND** 点入后系统返回回到退款详情页

#### Scenario: 同组两条反查

- **GIVEN** 一笔 200 的混合抵扣（30 权益 + 170 实付）共享 `paymentGroupId`
- **WHEN** 打开任一条详情
- **THEN** 「关联记录」显示同组另一条，MUST NOT 显示自身

### Requirement: 关于页案例新增「储值卡返红包怎么记」

`AppFacts.CASE_STUDIES` SHALL 由 5 条增至 6 条，新增标题
「储值卡返红包怎么记」，内容 SHALL 含具体数字
1000 / 200 / 20 / 820 / 1020，以及「详情页」「返红包 / 赠送」
「到账」「时间」「统计」「收入」「结余」等 UI 原词。
案例 SHALL 按 §7.114 用转义 `\n` 拆 6~9 行、每行 ≤28 字，
MUST NOT 承载 `giftRecordId` / `costCents` / 「新增购买力」等设计口径，
MUST NOT 混入 `MECHANISMS` 或 `FAQS`。

关于页四块结构、整行可点、详情页 `bodyLarge` 与
`AppFacts.resolve()` 单一出口 SHALL 零改动。
`AppFactsTest` SHALL 把案例数断言由 5 改为 6 并加短行断言；
`check_about_and_launcher.py` 案例锚点列表 SHALL 追加关键句；
`check_wallet_offset.py` 案例数断言 SHALL 同步 5→6。

**理由**：关于页现有「立减金怎么记」「刷卡金返还怎么记」都在教用
「报销 / 退款」，而储值卡红包恰好方向相反，不补举例极易照抄错；
用一组具体数字比抽象定义好懂（§7.114）。

#### Scenario: 六条案例均可点开

- **GIVEN** 打开关于 → 案例（6 条）
- **WHEN** 逐条整行点击
- **THEN** 均进入 `about-detail` 新页，`bodyLarge` 字号，返回后四块不变

#### Scenario: 旧案例零回归

- **GIVEN** 关于页案例区
- **WHEN** 点前 5 条
- **THEN** 内容逐字不变，仍整行可点

---

## 第 165 批归档合并

> 归档日期 2026-12-07。第 165 批（`v0.2.141`，零改表 DB 16）
> 「全仓模态 `ModalBottomSheet` MUST 跳过半屏态」delta 已合入本节，
> 主 spec 自此描述当前行为。完整提案 / 设计 / 任务 / 实施期两处勘误见
> `openspec/changes/archive/2026-12-07-align-drill-sheet-skip-partially-expanded/`。
> 真机 7 项按使用者「验证了，没发现问题」做**组级确认**回填
> （同第 140/150/151/157-158-161/163-164 批口径，非逐条点验）。
> 同名 MODIFIED「分类流水页内底部 sheet 按明细行渲染」已在原位**整块替换**。

> **第 167 批收窄附注（2026-12-07）**：统计页分类下钻已改独立导航页，
> 本节下述「统计页系统返回一次关闭」「打开即全展开且点行仍走编辑路径」
> 两个 Scenario 改列为**历史留痕**（描述 `v0.2.141` 当时行为），
> 现行行为以第 167 批归档合并章节「统计分类流水为独立导航页且返回栈完整」
> 与 MODIFIED「全仓模态底部弹层 MUST 跳过半屏态」为准。
> 当前唯一模态 `ModalBottomSheet` 调用点为 `AccountSelectSheet.kt`。

### Requirement: 全仓模态底部弹层 MUST 跳过半屏态

全仓所有以 `androidx.compose.material3.ModalBottomSheet` 为壳的**模态**
弹层 SHALL 显式传
`sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`，
MUST NOT 使用默认三态 `Hidden / PartiallyExpanded / Expanded`。
打开 SHALL 直接进入 `Expanded`（接近全屏），MUST NOT 停在半屏预览态。
系统返回键 / 侧滑返回手势 SHALL **一次**触发 `onDismissRequest` 并关闭弹层，
MUST NOT 先退回 `PartiallyExpanded` 再要求第二次返回；
下滑弹层、点遮罩（scrim）SHALL 同样一次关闭。

**第 167 批收窄适用范围**：统计页分类下钻已改独立导航页，
**不再属于本契约适用范围**；当前唯一适用点为
`AccountSelectDialog`（`ui/components/AccountSelectSheet.kt`），
自第 85 批起已遵守，本批 MUST 保持零改动。
第 165 批归档章节里「统计页系统返回一次关闭」「打开即全展开且点行仍走编辑路径」
两个 Scenario 改列为**历史留痕**（描述 `v0.2.141` 当时行为），
现行行为以本批 ADDED「统计分类流水为独立导航页且返回栈完整」为准。
`check_modal_sheet_dismiss.py` 的调用点数量断言 SHALL 从 `>= 2` 放宽为
`>= 1`，并 SHALL 主动拦「统计下钻文件残留 `ModalBottomSheet`」；
遍历式逐个断言的结构 SHALL 保留，以后新增第三个模态弹层 CI 仍立刻拦。

MUST NOT 自造 `BackHandler` 接管**模态弹层**返回（只修一条路径，
下滑仍回半屏，且会与 scrim / 内部 `LazyColumn` 嵌套滚动抢事件）；
本批独立导航页的 `BackHandler` 不受此限（它是 NavHost destination，
不是模态弹层）。
MUST NOT 手写 `NestedScrollConnection`；
MUST NOT 给 `LazyColumn` 设 `userScrollEnabled = false`；
MUST NOT 改用 `BottomSheetScaffold`；MUST NOT 引入第三方 bottom-sheet 实现库。
`ModalBottomSheet` SHALL 继续来自已在用的
`androidx.compose.material3:material3`（Compose BOM 2026.06.00），
零新增依赖 / 零新增权限 / 零新增 drawable / 零 `INTERNET`。

**理由**：第 165 批把口径升格为通用契约 + 遍历式断言是因为当时统计页漏网；
第 167 批删掉统计页弹层后，若仍锁 `>= 2` 个调用点会逼出假实现。
契约本身不废，只是适用范围回到第 85 批的账户选择器，
并新增一条反面防止统计页弹层回归。这是刚归档就收窄，如实登记。

#### Scenario: 账户选择器零回归

- **GIVEN** 退款 / 中奖返款 / 返红包页的账户选择器
- **WHEN** 打开并做系统返回
- **THEN** 仍一次关闭、打开即全展开，第 85 / 165 批修复零回归

#### Scenario: 统计下钻不再有模态弹层

- **GIVEN** 全仓 `app/src/main/java/**/*.kt`
- **WHEN** 跑 `check_modal_sheet_dismiss.py`
- **THEN** 唯一 `ModalBottomSheet(` 调用点在 `AccountSelectSheet.kt`
- **AND** 若有人在 `ui/stats/` 下重新加回 `ModalBottomSheet`，脚本返回非 0

---

## 第 166 批归档合并

> 归档日期 2026-12-07。第 166 批（`v0.2.142`，零改表 DB 16）
> 「跨入口先查看再编辑」delta 已合入本节，主 spec 自此描述当前行为。
> 完整提案 / 设计 / 任务 / `design §9` 实施期勘误见
> `openspec/changes/archive/2026-12-07-open-record-detail-from-stats/`。
> **真机如实登记**：使用者已从统计页分类流水点进「交易详情」（顶层
> `RecordDetailHost` 通路成立），但随即发现返回直接回统计页、不回分类列表，
> 由此开启第 167 批。其余项**未逐条点验，也未做组级确认**，
> 同 165 批的「验证了没发现问题」口径不同，MUST NOT 包装成已验证。

### Requirement: 跨入口记录查看统一先详情后编辑

明细 Tab / 统计页下钻 sheet / 账户详情页 / 虚拟账本页四个入口，
点任一流水 SHALL 统一打开**只读「交易详情」页**，
MUST NOT 直接打开 `RecordEditorDialog`。
编辑 SHALL 降级为详情页右上角 `Icons.Filled.Lock`
「解锁进入编辑」这一个显式动作，MUST NOT 改成文字按钮或再加一枚按钮。

详情页 SHALL 由 `LedgerApp` 顶层的单一 `RecordDetailHost` 承载
（`if (detailRecordId != null)`，与 `if (showEditor)` 同级），
复用 `RecordDetailPage` 与 `DetailViewModel` 既有全部状态；
MUST NOT 新增 NavHost 路由、MUST NOT 切 Tab、
MUST NOT 向 `DetailViewModel` 注入筛选状态、MUST NOT 新建第二个 VM、
MUST NOT 复制第二套详情页或另做轻量只读 Dialog。
MUST NOT 翻第 45 批「不新增路由、列表让位等价二级页」的架构取向。

`RecordDetailHost` SHALL 用 `vm.rowById(recordId)` 取流水
（第 163 批现成方法），MUST NOT 逐行查库、MUST NOT 改 `DrillRow` 投影。
以下既有语义 SHALL 原样保留：
第 159 批动作弹窗盖在详情页之上且系统返回先关弹窗 / picker、
第 163 批 `relatedStack` 关联跳转后返回先回上一个详情页、
第 157 批退款日期 / 时间 picker 与 `AlertDialog` 互斥壳、
第 164 批从详情页进编辑仍以 `existing.copy` 保留 8 列关联、
`detailRevision` 让三份摘要在保存后即时刷新。
打开编辑器时 SHALL 先置 `detailRecordId = null`，MUST NOT 两层全屏叠盖。

四个入口参数名 SHALL 由 `onEditRecord` 统一改为 `onOpenRecord`
（原名字面是「编辑」，现在打开只读页，继续沿用会把语义写糊）；
`RecordDetailPage.kt` SHALL **零改动**：标题「交易详情」、
锁图标 / 删除图标、「报销 / 退款」「中奖返款」「返红包 / 赠送」
三个并列入口、四类关联记录整行可点，全部原样。
详情关闭 SHALL 回原页，MUST NOT 落到明细 Tab。

**理由**：使用者真机发现统计页点流水直接进编辑器，看不到关联交易、
也没有退款等操作入口；核查发现账户页与虚拟账本页同样跳过详情页，
只有明细 Tab 是「列表 → 详情 → 锁图标进编辑」。
第 69/125 批把「不禁止打开单条记录」写成「调用 openEditor」，
本批用顶层宿主同时满足「先查看」与「不切 Tab」两个约束。

#### Scenario: 统计页点行进详情且能操作退款

- **GIVEN** 统计页分类下钻 sheet 打开，其中一行是带关联的支出
- **WHEN** 点该行
- **THEN** sheet 关闭、显示「交易详情」只读页；四类关联可见可点；
      「报销 / 退款」可选日期与时刻；点锁图标才进表单
- **AND** 保存退款后三份摘要即时刷新，关联记录仍在

#### Scenario: 不切 Tab 且关闭回原页

- **GIVEN** 从统计页 / 账户详情页 / 虚拟账本页任一点开流水
- **WHEN** 查看当前 Tab 与路由
- **THEN** MUST NOT 发生 `navigate("detail")`，Tab 不变
- **WHEN** 关闭详情页
- **THEN** 回到点开它的原页，筛选 / 周期 / 币种状态不变

#### Scenario: 明细 Tab 零回归与关联返回栈

- **GIVEN** 明细 Tab 列表点一行，再点「关联记录」跳到另一条
- **WHEN** 用系统返回手势
- **THEN** 先回上一个详情页，再按一次才回明细列表，
      MUST NOT 直接退出 App 或跳到别的 Tab
- **AND** 动作弹窗 / 日期时间 picker 展开时返回先关该层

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

### Requirement: 统计分类流水为独立导航页且返回栈完整

统计页分类下钻 SHALL 是 NavHost destination `stats-category-drill`
（`ui/stats/StatsDrillScreen.kt`）而非任何模态弹层。
该路由 SHALL NOT 进入 `MAIN_ROUTES`，底部 `NavigationBar`、
中央 `FloatingActionButton` 与顶部主 Tab 状态栏薄层 SHALL 随之隐藏，
呈现为「点开了一页」的二级页（沿用第 4 批口径）。

`LedgerApp` SHALL 在 Activity 作用域创建唯一 `statsVm: StatsViewModel`
（与第 5 批 `detailVm` 同构），`StatsScreen` SHALL 以参数接收它；
MUST NOT 在 `StatsScreen` 或独立页内部再调 `viewModel(`。
`composable("stats")` SHALL 传 `onOpenDrill = { navController.navigate("stats-category-drill") }`；
独立页 SHALL 传 `onBack = { statsVm.closeDrill(); goBack() }` 与
`onOpenRecord = { rid -> openRecordDetail(rid) }`。

独立页 SHALL 挂 `BackHandler` 消费系统返回并同时 `closeDrill()` +
`popBackStack()`；第 166 批 `RecordDetailHost` 的 `BackHandler` 因注册在
Scaffold 之后（LIFO）SHALL 优先消费，于是系统返回顺序为
**先关交易详情 → 回分类流水独立页 → 回统计页**。
从详情页返回 SHALL 回列表且 `drillRows` / `LazyColumn` 滚动位置仍在；
MUST NOT 直接回统计页、MUST NOT 落到明细 Tab、MUST NOT 退出 App。

`RecordDetailHost` / `RecordDetailPage.kt` / 四处入口
（明细 Tab / 统计下钻 / 账户详情 / 虚拟账本）的 `onOpenRecord`
语义 SHALL 零改动；第 166 批「先详情后编辑」、四类关联反向展示、
三个动作入口、锁图标进编辑全部保持。
独立页标题栏 SHALL 用 `Row + IconButton + statusBarsPadding()` 手写，
MUST NOT 引入实验性 `TopAppBar` 或新增组件依赖。

**理由**：使用者真机发现从分类流水的交易详情返回直接回统计页；
`ModalBottomSheet` 不是导航目的地，天然缺「列表」这一层返回栈。
把列表提升为路由页后，第 166 批顶层详情页的结构不用改一行就补齐中间层。
同类 App 一羽的统计分类 TOP 流水列表也是独立页。

#### Scenario: 二级页形态

- **GIVEN** 从统计页点分类扇区
- **WHEN** 独立页打开
- **THEN** 有返回箭头与「{分类名} · 流水」标题，
      底部 4 Tab 与中央记账按钮隐藏，无遮罩、无半屏态

#### Scenario: 两次返回各回一层

- **GIVEN** 独立页点行进交易详情
- **WHEN** 连按两次系统返回
- **THEN** 第一次回分类流水独立页（数据仍在）、第二次回统计页，
      MUST NOT 出现跳层或退出 App

---

---

### Requirement: 分类流水独立页随写操作刷新且支持下拉刷新

分类流水独立页 SHALL 接收 `refreshTick: Int` 并挂
`LaunchedEffect(refreshTick) { if (refreshTick > 0) vm.reload() }`。
任何写操作（编辑 / 报销退款 / 中奖返款 / 返红包 / 删除 / 导入恢复）
SHALL 通过 `LedgerApp` 的 `refreshTick += 1` 触发该刷新，
独立页 MUST NOT 停留在 `openSliceRows` 时的一次性 `drillRows` 快照。

`StatsViewModel.reload()` SHALL 在 `s.copy(...)` 聚合写回之后，
**同一个 `viewModelScope.launch` 内串行**调用
`private suspend fun reloadDrillRows()`，按 `drillCategoryId` 与
`drillIsRoot` 选择 `drillDownRowsForRootCurrency` /
`drillDownRowsForCurrency` 重查当前分类流水。
`StatsUiState` SHALL 增 `drillIsRoot: Boolean = false`，
`openSliceRows(categoryId, isRoot, displayName)` SHALL 写入 `isRoot`，
`openCategory` / `closeDrill` / `backToChildren` / `setShareDimension`
SHALL 复位为 `false`。
`reloadDrillRows()` 写回前 SHALL 校验
`_state.value.drillCategoryId == cid`，查询期间若已 `closeDrill()`
MUST NOT 把已关闭的列表复活。
MUST NOT 为 drillRows 另起 `viewModelScope` —— `reload()` 用
`s.copy(...)` 写回，异步并发会让旧 `drillRows` 覆盖新值（竞态）。
MUST NOT 改两条 `LIMIT 100` SQL、`DrillRow` 投影、
第 161 批「按维度只查对应 `type`」口径、6 条收支聚合 SQL。

独立页 SHALL 使用官方
`androidx.compose.material3.pulltorefresh.PullToRefreshBox` 提供下拉刷新，
手势只在 `LazyColumn` 到顶时接管（与明细页第 41 批同款），
`isRefreshing` SHALL 直接绑定 `state.loading` 单一真相，
`onRefresh` SHALL 调 `vm.reload()`。
MUST NOT 另写一套本地 `isRefreshing` 可变状态、
MUST NOT 加「刷新」业务按钮（第 41 批口径）、
MUST NOT 引入第三方下拉刷新库。
编辑后自动刷新 SHALL 同样显示指示器，让用户看见「正在更新」。

若编辑把某条流水改成不属于当前分类 / 当前周期 / 当前币种，
重查后该行消失 SHALL 是正确结果，MUST NOT 为「保留旧行」而绕过 SQL 口径。

**理由**：真机发现从独立页进交易详情、编辑后返回，列表仍是旧信息，
必须退回统计卡片重新点扇区（`openSliceRows` 重查）才更新；
独立页也没有下拉刷新能力。根因是 `drillRows` 是快照、而 `reload()`
只算聚合不查列表。把重查并入 `reload()` 同一 coroutine，
既让 `refreshTick` 与下拉手势共用一条路径，又避开 `s.copy` 的竞态覆盖。

#### Scenario: 编辑后返回列表即时刷新

- **GIVEN** 统计页点「餐饮」进独立流水页，点某行进交易详情，
      点锁图标编辑金额 / 分类 / 时间并保存
- **WHEN** 返回分类流水独立页
- **THEN** `refreshTick` 变化触发 `vm.reload()`，
      聚合与 `drillRows` 一起重算，列表显示编辑后的新值，
      刷新期间显示官方指示器
- **AND** 统计卡片的周期 / 币种 / 收支维度 / 大类小类状态不变，
      MUST NOT 退回统计页重新进入，MUST NOT 停在旧快照

#### Scenario: 下拉刷新且行样式零回归

- **GIVEN** 独立流水页已打开
- **WHEN** 在列表顶部下拉
- **THEN** 官方 `PullToRefreshBox` 指示器出现，`vm.reload()` 重查列表，
      松手后数据更新，无新增业务按钮、无第三方依赖
- **AND** `DrillRecordRow` 行样式、100 条上限、
      收入维度只列 `INCOME` 全部零回归

---

---

### Requirement: 未分类图例与分类流水行 MUST 显式标注

`DonutChart` 图例 SHALL 保留 `if (cid != null)` 的 nullable 分支：
`cid == null` 时 MUST 走 `CategoryIcon(name = row.name, colorHex = null, size = 32)`，
MUST NOT 拿 `0` 去查 `CategoryGlyph` 图标。
`StatsDrillScreen.DrillRecordRow` 对 `r.categoryName == null` 的流水
SHALL 显示「**未分类**」，MUST NOT 沿用 `?: "转账"` 把无分类支出混成转账。
分类占比卡 SHALL 继续用 `nameOf(null) → "未分类"` 的显式回退，
MUST NOT 依赖「查 0 查不到分类名」的巧合。

**理由**：修下钻 SQL 后未分类流水能查出来，但若图例仍查 id=0 图标、
明细行仍显示「转账」，使用者点进去会更困惑。三处展示语义 MUST 与
`DrillTarget.Uncategorized` 一致。

#### Scenario: 图例不查哨兵图标

- **GIVEN** 分类占比卡含「未分类」扇区，`categoryIds` 对应项为 `null`
- **WHEN** 渲染图例行
- **THEN** 走 `CategoryIcon` 分支，MUST NOT 以 0 为 id 查 `CategoryGlyph`

#### Scenario: 明细行显示未分类

- **GIVEN** 独立流水页列出一条 `categoryName == null` 的支出
- **WHEN** 渲染该行
- **THEN** 主标题或副行出现「未分类」，MUST NOT 出现「转账」

---

---

## 第 169 批归档合并（账户期初余额起算日，DB 16→17）

### Requirement: 账户编辑与详情展示期初余额起算日

账户编辑表单 SHALL 在「期初余额」下方提供「起算日」选择，
复用现成 `LedgerDatePicker`，**只选日期、不挂 `TimePickerDialog`**
（第 157 批 picker 层级修复不扩面）；SHALL 可清空，空值显示「未指定」。
账户详情页 SHALL 展示「期初 ¥X · 起算日 YYYY-MM-DD」；
字段为 `null` 时 SHALL 显示「起算日未指定」，MUST NOT 显示 0 或 1970 之类伪日期。

本批 MUST NOT 新增关于页案例（`AppFacts.CASE_STUDIES` 单一真相与案例数断言零改动），
MUST NOT 改动账户卡片布局、第 168 批公共流水列表组件、明细 Tab 与 4 Tab 骨架。

**理由**：字段要能被看见、能被改，才谈得上追溯；用现成日期组件把改动面压到最小，
避免为一个可空标注引入新的交互层。

#### Scenario: 设置与清空

- **GIVEN** 新建或编辑任一账户
- **WHEN** 选 2026-01-01 保存，再进入编辑清空保存
- **THEN** 详情页先显示「起算日 2026-01-01」，后显示「起算日未指定」
- **AND** 两次保存后余额、流水、统计逐分不变

---

## 第 182 批归档合并（数据与备份页语义成组 + 筛选面板统一行壳）

### Requirement: 数据与备份页按语义成组呈现

设置页「数据与备份」二级页 SHALL 按四段语义组织既有入口，段与段之间 SHALL
由**组界粗线**分隔，组内 MUST NOT 再出现与组界同等权重的横线；
MUST NOT 新增分组小节标题、MUST NOT 新增或删除入口、MUST NOT 改变入口顺序、
route 字符串与导航层级。

- 四段 SHALL 依次为「备份与恢复（含导出图标开关）/ CSV 包 / 明文与第三方导入 /
  已删数据与维护」；
- 组界线 SHALL 由全站分割线单一来源 `ListDivider` 的 `strong` 形态提供
  （更粗 / 更深），组界线数量 SHALL 为段数 − 1（3 条），组内细线 SHALL 弱化或移除；
- `ListDivider` 默认形态 SHALL 保持 1dp / 中性色低透明度不变，
  全站既有调用点外观 MUST NOT 因本能力改变；
- 分割线分级 SHALL 由静态契约守护，MUST NOT 在页面内另画一遍 `Box(height(1.dp))`。

**理由**：使用者反馈「导出加密备份和从文件恢复是成组的，csv 也有成组的，现在每个条目直接用一条横线分割」。
代码注释早已按四段排序，缺的是视觉权重分级。第 95 批补组标题被判「冗余信息更多了」、第 96 批撤标题理层级，
本能力用线的层级表达成组，零新增文字、零导航深度、零 route 改动（§7.76 坑 1/坑 6）。

#### Scenario: 四段之间恰有三条组界粗线
- **GIVEN** 打开设置 Tab 的「数据与备份」二级页
- **WHEN** 自上而下查看 12 张行式卡与 1 个开关
- **THEN** 四段之间恰有 3 条组界粗线，组内不再出现同等权重的等权横线
- **AND** 卡片顺序、文案、入口数量、route 与返回路径一字不变

#### Scenario: 不加分组标题也不升三级菜单
- **GIVEN** 设置一级 7 张卡与 `check_settings_menu.py` 的既有断言
- **WHEN** 本能力落地后跑静态检查
- **THEN** 一级仍无 `SectionTitle`、7 张卡与全部 route 仍在
- **AND** 导航深度不增加，「数据与备份」仍是一级卡进入的二级页

#### Scenario: 深浅色与金额隐藏不受影响
- **GIVEN** 使用者已开启深色模式或金额隐藏
- **WHEN** 组界粗线与组内卡片渲染
- **THEN** 沿用既有中性色语义与排版 token，MUST NOT 新增强行配色或绕过金额隐藏口径

### Requirement: 筛选面板分段与月份说明归位

筛选面板 SHALL 按「时间 / 条件 / 文本」三段组织全部维度，段界 SHALL 用组界粗线、
段内 MUST NOT 行行画分割线；**面板 MUST NOT 承载时间模式说明小字**（第 183 批显式翻转
本条此前的措辞，见「口径翻转留痕」）。四枚快捷段的语义与「时间模式独立于其它筛选条件，
不会被自动改写」SHALL 由 `AppFacts.MECHANISMS` 的既有「明细时间模式」条目承载，
经「设置 → 关于 → 机制说明 → 明细时间模式」整行可点详情页以 `bodyLarge` 呈现。

- 分割线 SHALL 由 `ListDivider` 单一来源按 `strong` 分级提供，
  行组件 MUST NOT 各自调用自己的细线组件；标题下细线与底部按钮行 SHALL 保留；
- 当前时间模式 SHALL 由 `FilterChip.selected`、顶部 `displayPeriodLabel()` 的
  「全部记录」与 `DateRangeRow` 的起止值表达，MUST NOT 再塞任何说明文字；
- 三段 MUST NOT 改变筛选条件清单、`activeCount()` / `applyFilter` / `clearFilter`、
  面板回填、`FilterValues` 构造、时间快捷段语义与 `timePreset()`、
  picker / `TagFilterSheet` / 日期 UTC 锚点；MUST NOT 新增「更多」入口；
- `AppFacts` MUST 仍是文案单一真相，MUST NOT 新增关于页条目、分区或路由。

**理由**：使用者第 182 批反馈「不同输入框之间边缘线挤在一起，还掺杂着月份选择说明」。
根因是主体 4 条细线 + 三个行组件各自尾部细线 + 输入框自带边框叠加，
且说明文字没有归属段；当时把说明**归位**到时间快捷段末尾解决了「插队」。
第 183 批使用者进一步反馈「先搞懂怎么使用 app，后面也不需要每次看了……一坨小字没看懂」：
说明属于一次性学习信息而非每次操作的状态反馈，故搬进关于页已有机制条目，
第 41 批「默认值就是行为契约」要求删了 MUST 补，不能只删不补。

#### Scenario: 打开面板看分段
- **GIVEN** 6.73 寸竖屏、账户 10 个以上、二级分类 20 个
- **WHEN** 打开明细页组合筛选面板
- **THEN** 时间 / 条件 / 文本三段由组界粗线分开，段内无重复细线
- **AND** 全部维度一屏可见、边缘线不再与输入框边框贴在一起

#### Scenario: 说明不在面板、关于页可查（第 183 批修订）
- **GIVEN** 时间模式为「按月」「全部」或自定义范围
- **WHEN** 打开筛选面板，再进入设置 → 关于 → 机制说明 → 明细时间模式
- **THEN** 面板时间快捷段只有四枚 chip 与段界粗线，MUST NOT 出现模式说明小字
- **AND** 关于页详情页可读出四枚快捷段各自的语义、自定义范围态与
  「时间模式独立于其它筛选条件，不会被自动改写」，文案只来自 `AppFacts.MECHANISMS` 同一条目

#### Scenario: 条件语义零回归
- **GIVEN** 已设置金额区间 20–100 元与某标签
- **WHEN** 关闭面板后再次打开并点「应用」
- **THEN** 回填值与筛选结果不变
- **AND** 清空筛选 / 切月 / 时间快捷段行为与既有口径一致

---

## 第 183 批归档合并（时间说明归关于页 + 跨字段关键词 + 转账行双账户）

### 口径翻转留痕（第 183 批，2026-12-21）

第 182 批合并进来的「筛选面板分段与月份说明归位」原写「时间模式说明 SHALL 收进时间快捷段
块内作为段末一行小字」「文案 MUST NOT 改动」。第 183 批使用者反馈
「感觉不如放到关于里面去说明，先搞懂怎么使用 app，后面也不需要每次看了。
当前呈现的说明也不多，而且一坨小字在那边，我也没看懂」，结论翻转为
**面板不承载说明、语义由关于页机制速查承载**：上述 Requirement 正文已整块替换，
活跃 delta 同名 Requirement 正文与 Scenario 亦当场修订并带留痕段，
`check_filter_sheet_grid.py` 的「锁文案一字不改」翻转为「锁面板无说明」。
依据活文档 §7.119 / §7.120；归档时 MUST NOT 把主 spec 写回旧契约。

---

### Requirement: 时间模式说明由关于页机制速查承载

筛选面板 MUST NOT 承载时间模式说明小字；四枚快捷段（当前月 / 近3月 / 今年 / 全部）的语义、
自定义起止范围态与「时间模式独立于其它筛选条件，不会被自动改写」SHALL 由
`AppFacts.MECHANISMS` 的既有「明细时间模式」条目承载，经「设置 → 关于 → 机制说明 →
明细时间模式」整行可点详情页以 `bodyLarge` 呈现。

- 面板 SHALL 继续以 `FilterChip.selected`、顶部 `displayPeriodLabel()` 的「全部记录」、
  `DateRangeRow` 的起止值表达当前模式，MUST NOT 再塞任何说明文字；
- `AppFacts` MUST 仍是文案单一真相，MUST NOT 新增关于页条目、分区或路由，
  MUST NOT 出现第二份时间模式文案；
- 第 182 批「筛选面板分段与月份说明归位」Requirement 的正文与 Scenario SHALL 由本批
  当场修订并留痕（§7.119 / §7.120），主 spec 同名 Requirement 正文 SHALL 整块替换，
  MUST NOT 只在末尾补充说明而留旧契约；
- 三段结构、组界粗线数量、时间快捷段语义与 `timePreset()`、UTC 日期锚点 SHALL 不变。

**理由**：使用者反馈「感觉不如放到关于里面去说明，先搞懂怎么使用 app，后面也不需要每次看了。
当前呈现的说明也不多，而且一坨小字在那边，我也没看懂」。第 182 批把说明归位到时间快捷段
解决了「插队」，没解决「每次重复出现且看不懂」。说明属于一次性学习信息，不是每次操作的状态
反馈；第 41 批「默认值就是行为契约」要求不能删了不补，关于页已有同名机制条目正好承接。

#### Scenario: 面板不再出现说明
- **GIVEN** 时间模式为「按月」「全部」或自定义范围
- **WHEN** 打开明细页组合筛选面板
- **THEN** 时间快捷段只有四枚 chip 与段界粗线，MUST NOT 出现模式说明小字
- **AND** 顶部标题与 chip 选中态如实表达当前模式，面板仍一屏可见

#### Scenario: 关于页可查完整语义
- **GIVEN** 使用者第一次想知道「全部」与「按月」的区别
- **WHEN** 进入设置 → 关于 → 机制说明 → 明细时间模式
- **THEN** 详情页可读出四枚快捷段各自含义、自定义范围态与「时间模式独立于其它筛选条件」
- **AND** 文案只来自 `AppFacts.MECHANISMS` 的同一条目，无第二份口径

#### Scenario: 活跃 delta 不留旧契约
- **GIVEN** 第 182 批 change 仍活跃
- **WHEN** 本批落地后跑静态检查并归档
- **THEN** 其 delta 的「筛选面板分段与月份说明归位」正文与 Scenario 已翻转、带翻转留痕段，
  主 spec 同名 Requirement 正文亦为翻转后口径
- **AND** `check_filter_sheet_grid.py` 由「锁说明文案一字不改」翻转为「锁面板无说明」

### Requirement: 跨字段关键词模糊搜索

筛选面板 SHALL 在文本段最前提供独立「关键词」输入行，一次输入 SHALL 同时模糊匹配
`counterparty` / `note` / `description` 三字段（OR），命中任一即返回该流水；
MUST NOT 要求使用者先判断关键词填在哪个字段。

- 关键词 SHALL 走既有 `pagedFiltered` **同一条**参数化 SQL，只加一组
  `(:keywordQuery IS NULL OR (三字段 OR LIKE))` 短路条件，三字段 SHALL 用 `COALESCE`；
  MUST NOT 新增第二条查询出口、FTS 表、索引，MUST NOT 在前端对已加载分页结果做 filter；
- 「交易对方 / 备注 / 描述」三个单字段输入 SHALL 全部保留，关键词与其为 AND 叠加关系，
  MUST NOT 用关键词替换精确字段筛选；
- 新增条件 SHALL 同步五处：`RecordFilter.activeCount()`（14 项）、`DetailViewModel.applyFilter`、
  `RecordFilter.clearField()`、`buildFilterChips`、面板回填；并 SHALL 有
  `FilterField.KEYWORD`、`FilterValues.keywordQuery`、`RecordPagingSource` 传参与
  `RecordFilter.keywordQuery`；
- 生效条件 SHALL 呈现为一枚「关键词：取值」chip，点 ✕ SHALL 只清关键词、不动其它条件；
  `cleared()` SHALL 把关键词清回 null；
- 关键词行 SHALL 复用 `FilterRowShell` + `CompactField`（无外框、52dp 标签列、
  `heightIn(min = 40.dp)`、既有 `clearIcon`），MUST NOT 加联想候选列表或「更多」入口，
  加一行后筛选面板 SHALL 仍一屏可见；
- `RecordFilter` 纯 JVM 单测 SHALL 覆盖关键词计入 `activeCount`、`clearField(KEYWORD)`
  的独立清除与 `cleared()` 零回归；DAO 查询由真机待验项覆盖，不得声称已被单测验证。

**理由**：使用者反馈「有时候不知道填在哪个字段里面」。核查确认三条独立 LIKE 与三行输入框都在，
缺的是一条跨字段 OR 出口，不是缺字段。踩坑清单 §3.2「分页后统计用已加载数」与 §7 T5 /
§7.324「筛选类新增条件 MUST 同步四处」决定了「单条 SQL + 五处同步」这一唯一安全形状。

#### Scenario: 不记得字段也能搜到
- **GIVEN** 一笔流水的备注含「星巴克」，另两笔的交易对方与描述分别含「星巴克」
- **WHEN** 关键词输入「星巴克」并点「应用」
- **THEN** 三笔都在分页结果中，页脚计数与列表一致
- **AND** 不要求分别去对方 / 备注 / 描述三个框各试一次

#### Scenario: 与单字段条件叠加
- **GIVEN** 已设「账户：招行储蓄卡」与关键词「星巴克」
- **WHEN** 应用筛选
- **THEN** 只返回该账户下三字段任一命中「星巴克」的流水
- **AND** 关闭面板重开，关键词与账户条件都完整回填

#### Scenario: 关键词 chip 独立清除
- **GIVEN** 生效 chips 含「账户：招行储蓄卡」与「关键词：星巴克」
- **WHEN** 点关键词 chip 的 ✕
- **THEN** 关键词条件消失、账户 chip 与其筛选结果不变；清空筛选后关键词为 null 且时间模式回按月

#### Scenario: 面板仍一屏可见
- **GIVEN** 6.73 寸竖屏、账户 10 个以上、二级分类 20 个
- **WHEN** 打开含关键词行的筛选面板
- **THEN** 全部维度一屏可见、无需上滑，关键词行与三行单字段输入同高同左边界
- **AND** 无联想列表、无外框输入框、无新增入口

### Requirement: 转账流水行同时显示转出与转入账户

两套流水行组件（`RecordRowCard` 明细 Tab / `RecordListRowCard` 独立页）SHALL 共用
`core/AccountLabel.kt` 的 `accountPairLabel` 单一组合出口，在 `TRANSFER` 类型且两账户
都在时于**账户行**给出 `转出账户 → 转入账户`；MUST NOT 只显示转出账户而要求点进详情页核对。

- 两个账户名 SHALL 都走 `accountLabel()` 单一组合点（含卡号后四位口径），
  两账户都在时 SHALL 以 ` → ` 拼接；缺一侧时 SHALL 回退既有 `from ?: to ?: "-"` 链；
- 其它类型（EXPENSE / INCOME / SETTLEMENT）SHALL 保持原账户回退链与行结构一字不动；
  方向箭头、accent、金额配色、主标题回退链、secondary、TagChips、划线原价、
  优惠手续费标签 MUST NOT 因本能力改变；
- 本能力 SHALL 只改两套行组件与共享函数，`RecordListRow` / `RecordRow` / `DrillRow`
  字段与 `pagedFiltered` 投影 MUST NOT 改动（二者早已携带
  `toAccountName` / `toAccountLast4`）；明细 Tab SHALL 继续用 `RecordRowCard`，
  MUST NOT 借机做第 168 批 §9 二期迁移；
- **第 184 批翻转**：时间行与账户行分离。时间行 SHALL 只承载
  `（showDate ? 日期 + " · " : ""）+ timeLabel`、`maxLines = 1` + `TextOverflow.Ellipsis`；
  账户行 SHALL 独占一行、`maxLines = 2` + `TextOverflow.Ellipsis`；
  `heightIn(min = 60.dp)` 与 ≥40dp 可点区不变，MUST NOT 把账户并回时间行 /
  secondary 行、MUST NOT 用固定 `height` 裁切（见文末「口径翻转留痕」）。

**理由**：使用者反馈「明细里面流水对应转账类型只显示了转测账户，没有显示转入账户，
对账时候还要点进去详情查看」。核查确认数据与 SQL 投影早就齐了，纯粹是账户组合逻辑
把转入吞掉。第 184 批装机后进一步反馈「转账那个只有资产页改了，明细页的没有」
「账户名称加上卡号比较长，前面又是日期和时间，一行显示不全」：本条原以为
「改第 168 批单一公共行出口一次，明细 Tab 一起生效」是错的（明细 Tab 仍用
第 106 批 `RecordRowCard`），且单行 Ellipsis 会裁掉转入账户，故口径整体翻转。

#### Scenario: 转账行一眼见两账户（第 184 批修订）
- **GIVEN** 一笔 TRANSFER，转出「招行储蓄卡 (1122)」、转入「花呗」
- **WHEN** 查看明细列表或任一使用公共行组件的独立页
- **THEN** 账户行显示 `招行储蓄卡 (1122) → 花呗`，无需点进详情；
  时间行只 `HH:mm`（独立页 `2026-12-21 · 19:08`）
- **AND** 方向箭头 `⇄`、金额与配色、主标题与标签行与既有口径一致

#### Scenario: 其它类型零回归（第 184 批修订）
- **GIVEN** 一笔 EXPENSE，只有 `fromAccountId`
- **WHEN** 渲染该行
- **THEN** 时间行 `HH:mm`、账户行只显示「付款账户」，MUST NOT 出现 ` → ` 或占位「-」
- **AND** 长账户名按账户行两行省略，不新增行高下限

#### Scenario: 缺一侧不崩
- **GIVEN** 一笔 TRANSFER 的转入账户已被删除（`toAccountName == null`）
- **WHEN** 渲染该行
- **THEN** 走原回退链只显示转出账户，MUST NOT 显示 ` → -` 之类的伪账户

---

## 第 184 批归档合并（转账行双账户补齐明细 Tab + 账户独占一行）

### 口径翻转留痕（第 184 批，2026-12-21）

第 183 批合并进来的「转账流水行同时显示转出与转入账户」原写「本能力 SHALL 只改
`RecordListRowCard` 单一公共出口」「第三行 SHALL 保持 `maxLines = 1` + Ellipsis……
MUST NOT 新增第四行、MUST NOT 塞进 secondary 行」，活文档 §7.174 表格还写
「改第 168 批单一公共行出口一次，明细 Tab 一起生效」。**结论是错的**：明细 Tab
（`DetailScreen.kt:241`）用的是第 106 批 `RecordRowCard`，第 168 批 §9 二期迁移未做，
`check_transfer_pair_row.py` 当时也只读公共出口，所以「只有资产页改了」没被拦住。
使用者 v0.2.162 装机反馈「转账那个只有资产页改了，明细页的没有」「账户名称加上卡号
比较长，前面又是日期和时间，一行显示不全」。

翻转后：两套行组件 MUST 共用 `core/AccountLabel.kt` 的 `accountPairLabel` 单一出口，
明细 Tab 继续用 `RecordRowCard`（不做 §9 二期迁移）；时间行只承载 `showDate` 前缀 +
`timeLabel`（`maxLines = 1`），账户行独占一行（`maxLines = 2` + Ellipsis）；
分类留在 `secondary` 行一字不动，时间行 MUST NOT 混入分类（使用者追问「分类改为和
时间同一行呢」，评估后否决）。上述 Requirement 正文已整块替换，第 183 批活跃 delta
同名 Requirement 正文与两个 Scenario 亦当场修订并带「口径翻转留痕（第 184 批）」段，
`check_transfer_pair_row.py` 与 `check_record_list_pages.py` 静态断言同步翻转、
活文档 §7.174 表格同步翻转。依据活文档 §7.119 / §7.120；
归档时 MUST NOT 把主 spec 写回旧契约。

---

### Requirement: 流水行账户信息独占一行并由共享出口给出

两套流水行组件（`RecordRowCard` 明细 Tab / 账户详情内嵌，`RecordListRowCard` 统计独立页 /
账户全量页 / 账单周期明细页）SHALL 共用 `core/AccountLabel.kt` 的
`accountPairLabel(isTransfer, fromName, fromLast4, toName, toLast4)` 作为账户显示的
**唯一组合出口**，MUST NOT 各自内联 `accountLabel(from) ?: accountLabel(to)`。

- 行结构 SHALL 统一为「主标题 / 分类·对方·备注（secondary）/ 时间行 / 账户行 / 标签」：
  时间行 SHALL 只承载 `（showDate ? 日期 + " · " : ""）+ timeLabel`、`maxLines = 1` +
  `TextOverflow.Ellipsis`；账户行 SHALL 独占一行、用满中间列宽度、`maxLines = 2` +
  `TextOverflow.Ellipsis`，MUST NOT 把账户并回时间行或 secondary 行；
- 分类 SHALL 留在 `secondary` 行一字不动（含两套组件各自的「转账」/「未分类」回退与
  `listOfNotNull(...).joinToString(" · ")` 组成），时间行 MUST NOT 混入分类；
- `heightIn(min = 60.dp)`、`.clickable`、padding、`labelSmall` / Neutral 与 ≥40dp 可点区
  SHALL 不变，只在长账户名时增高；MUST NOT 用固定 `height` 裁切；
- 主标题回退链、`partyTag`、`TagChips`、方向箭头、accent 与金额配色、划线原价、
  优惠手续费标签、金额列宽度、`ListDivider` SHALL 零回归；
- `accountLabel()` / `stripAccountCardSuffix()` 实现、`RecordRow`（22 字段）/
  `DrillRow`（18 字段）/ `RecordListRow` 投影、`toListRow()` 边界转换、
  `pagedFiltered` SQL SHALL 零改动，**MUST NOT 砍卡号后四位**；
- 纯 JVM 单测 `AccountPairLabelTest` SHALL 覆盖转账双账户 / 非转账回退 / 缺转入 /
  只有转入 / 两侧都无 / 旧库后缀不重复，MUST NOT 声称已覆盖 DAO 查询。

**理由**：使用者反馈「账户名称加上卡号比较长，前面又是日期和时间，一行显示不全」。
`MonthRange.dateLabel()` 是 `2026-12-21` 全宽 10 位，`accountLabel()` 产出
`招行储蓄卡 (1122)`，第 183 批的 `2026-12-21 · 19:08 · 招行储蓄卡 (1122) → 花呗 (3344)`
在 `maxLines = 1` 下恰好裁掉最想看的转入账户。分类并进时间行经评估会挤独立页
（≈132dp 余量）、拆散 secondary 同组语义、让转账态冒出 `· 未分类` 伪信息，故一并否决。
§7.120 教训：主 spec 同名 Requirement 正文 MUST 整块替换，MUST NOT 只在末尾补充说明。

#### Scenario: 长账户名不被裁
- **GIVEN** 一笔 TRANSFER，转出「招行储蓄卡 (1122)」、转入「花呗 (3344)」，独立页 `showDate = true`
- **WHEN** 渲染该行
- **THEN** 时间行只显示 `2026-12-21 · 19:08`，账户行显示 `招行储蓄卡 (1122) → 花呗 (3344)`，两行完整不裁切
- **AND** 明细 Tab 的时间行只 `19:08`、账户行同样显示两账户；`heightIn(min)` 与可点区不退化

#### Scenario: 分类仍在 secondary
- **GIVEN** 一笔支出带分类「餐饮」、交易对方「肯德基」、备注「午饭」
- **WHEN** 查看该行
- **THEN** 分类 / 对方 / 备注仍在 secondary 行，时间行 MUST NOT 出现「餐饮」或「未分类」
- **AND** 时间行与账户行分离、主标题与金额列口径不变

#### Scenario: 两组件共用单一出口
- **GIVEN** 有人想改账户显示口径（如补卡种或调整箭头）
- **WHEN** 查两套行组件代码
- **THEN** 两者都只调用 `accountPairLabel(`，组合逻辑只在 `core/AccountLabel.kt` 一处
- **AND** 静态检查同时读两组件与共享函数文件，漏改任一处即 CI 失败

#### Scenario: 转账缺一侧不崩
- **GIVEN** 一笔 TRANSFER 的转入账户已被删除
- **WHEN** 渲染该行
- **THEN** 账户行只显示转出账户，MUST NOT 出现 ` → -` 之类伪账户
- **AND** 两侧都无时回退 `-`，`accountLabel` 旧库后缀不重复拼

### Requirement: 转账行双账户在明细 Tab 与独立页同口径生效

明细 Tab 的 `RecordRowCard` 与四处独立页的 `RecordListRowCard` SHALL 在 `TRANSFER`
类型时**同口径**给出转出与转入账户，MUST NOT 只在独立页生效而要求点进详情页核对。

- 明细 Tab SHALL 继续使用 `RecordRowCard`，`DetailScreen.kt` / Paging3 / `DayHeader`
  日合计 / 组合筛选 / 撤销与批量编辑 SHALL 零改动；
  **MUST NOT 借本批执行** `unify-record-list-pages` §9 登记的二期迁移
  （迁到 `RecordListRowCard(showDate = false)`），其前置条件「公共组件稳定跑过一个版本、
  真机无回归后再迁」当前恰恰不成立；
- `check_record_list_pages.py` 的「明细 Tab 本批 MUST 零改动（二期迁移登记）」断言
  SHALL 保留不动，作为「不做二期迁移」的静态证据；
- 第 183 批活跃 delta 的「转账流水行同时显示转出与转入账户」Requirement 正文与
  两个 Scenario SHALL 由本批当场修订并加「口径翻转留痕（第 184 批）」段，
  主 spec 同名 Requirement 正文 SHALL 整块替换，
  活文档 §7.174 表格的「改公共出口一次，明细 Tab 一起生效」错误结论 SHALL 翻转；
- `check_transfer_pair_row.py` SHALL 由「只读 `RecordListRowCard`」翻转为
  「同时读两组件 + 共享函数文件」，`check_record_list_pages.py` 的第 183 批锚点
  SHALL 同步翻转，二者 MUST NOT 放宽既有断言（§7.119 / §7.120）。

**理由**：使用者反馈「转账那个只有资产页改了，明细页的没有」。根因不是漏了一个调用点，
而是同一事实两处实现：第 106 批 `RecordRowCard` 与第 168 批 `RecordListRowCard` 各自内联
账户组合，第 183 批只动了后者，静态脚本也只读后者。把它下沉到共享纯函数并让断言同时读两处，
才能从结构上杜绝再次「只改了资产页」。活文档 §7.174 的错误结论 MUST 当场翻转留痕，
否则归档后会把旧口径写回主 spec。

#### Scenario: 五处同口径
- **GIVEN** 一笔 TRANSFER 带双账户
- **WHEN** 分别在明细 Tab / 资产页账户内嵌速览 / 账户全量页 / 统计独立页 /
  账单周期明细页查看
- **THEN** 五处账户行都显示 `转出账户 → 转入账户`，无需点进详情
- **AND** 方向箭头 `⇄`、金额与配色、主标题与标签行与既有口径一致

#### Scenario: 明细 Tab 未被顺手迁移
- **GIVEN** 本批落地后跑静态检查
- **WHEN** 查 `DetailScreen.kt` 与 `check_record_list_pages.py`
- **THEN** 明细 Tab 仍调 `RecordRowCard(row = row`，零改动断言仍在，Paging3 / `DayHeader` 未动
- **AND** 第 183 批活跃 delta 与主 spec 已带第 184 批翻转留痕，无旧契约残留

#### Scenario: 其它类型零回归
- **GIVEN** 一笔 EXPENSE，只有 `fromAccountId`
- **WHEN** 渲染明细 Tab 与独立页的该行
- **THEN** 时间行 `HH:mm`（独立页带日期前缀）、账户行只显示付款账户，MUST NOT 出现 ` → `
- **AND** 长账户名仍按账户行两行省略，不新增行高下限

---

## 第 199 批归档合并（投资分析层，DB 21→22）

### Requirement: 投资账户详情下的独立只读分析入口
系统 SHALL 仅在 `AccountType.INVESTMENT` 账户详情页内提供「打结点 / 股票分析 / 交叉验证」三个只读区块，
并复用既有 `SectionCard` / `SectionTitle` / `MetricCell` 与日期、纯数字键盘写法；
4 Tab 骨架、主导航与「打开 → 点一级 → 金额 → 保存」默认记账路径 MUST NOT 因本能力改变。
任何 UI / 交互 / 布局改动前 MUST 先读 `docs/页面优化经验与避坑指南.md`。

#### Scenario: 投资账户可见
- **GIVEN** 一个 `AccountType.INVESTMENT` 的证券账户详情页
- **WHEN** 打开该页
- **THEN** SHALL 出现三个分析区块，且 4 Tab 数量与底栏形态不变

#### Scenario: 非投资账户不可见
- **GIVEN** 一个 `ASSET` 或 `LIABILITY` 账户详情页
- **WHEN** 打开该页
- **THEN** MUST NOT 出现打结点 / 股票分析 / 交叉验证入口，既有区块逐字等价

**理由**：使用者要「高级功能、理财分析能力」，但不能给两步记完一笔的默认路径加摩擦（铁律 3）。

---

### Requirement: 打结点时间线与假设全部取回收益
系统 SHALL 允许在某个时刻为证券账户生成一个打结点，手填「当前证券账户剩余金额」；
打结点由独立表承载、不入流水、不参与统计。系统 SHALL 只读汇总主账本已有转入 / 转出流水得到
`netIn(T)`，并派生展示「假设此刻把剩余金额全部取回」的收益 `knotGain(T) = remainingCents − netIn(T)`，
可正可负；打结点列表 SHALL 按时刻形成一条可增删改的时间线。

#### Scenario: 盈利打结点
- **GIVEN** 某证券账户截止 T 累计净转入 10000000 分，打结点手填剩余 10800000 分
- **WHEN** 保存并查看该打结点
- **THEN** `netIn(T)` 显示 100000.00，`knotGain(T)` 显示 +8000.00，且该行不出现在明细流水与任何统计聚合中
- **AND** 主账本 `SUM(balance)` 与全部既有统计逐分不变

#### Scenario: 删除打结点
- **GIVEN** 已保存若干打结点
- **WHEN** 删除其中一个
- **THEN** 时间线移除该行，MUST NOT 产生任何 `records` / `trash` / `BalanceAdjustment` 写入

**理由**：正常股票基本不会完全转回，主账本缺「到现在亏了还是赚了」的落点；
打结点是纯分析快照，不是账本事务。

---

### Requirement: 多口径年化并列展示
系统 SHALL 对同一组输入同源派生并**并列展示**三种年化口径：简化单利年化、CAGR 复合年化、
XIRR 现金流年化；每种 MUST 标注口径名与适用条件，且 MUST NOT 提供「最优口径」单选或推荐。
简化单利年化 SHALL 与第 198 批 `INVESTMENT_LOT` 组卡「简化年化（首笔买入至末笔取回）」
同名同公式同标注文案。XIRR 无解 / 多解 / 不收敛时 SHALL 标注「不适用」并降级展示前两种，
不猜值、不抛异常。

#### Scenario: 三口径同屏
- **GIVEN** 一个打结点或一条股票分析行
- **WHEN** 打开分析详情
- **THEN** 三种年化口径与各自适用标注同时可见，且与组卡简化年化同输入同结果

#### Scenario: XIRR 无解
- **GIVEN** 现金流序列使 XIRR 不收敛
- **WHEN** 计算年化
- **THEN** XIRR 标「不适用」，简化单利与 CAGR 仍按其自身规则展示，页面不崩溃、不写库

**理由**：实时分析里口径差异本身是信息；同名同公式锁死与既有组卡的重叠，避免同屏两个数（第 148 批事故）。

---

### Requirement: 单股票分析与打结点间对比
系统 SHALL 允许按股票输入买入时间、卖出时间（可空）、买入金额、最终清仓金额（可空）、手续费，
并派生展示已实现收益（清仓）与浮动收益（未清仓，按手填当前市值与估值日）；
未清仓市值与估值日 SHALL 落在独立分析表内、不入流水。系统 SHALL 在多个打结点之间给出
`Δremaining` / `ΔknotGain` / 区间净转入 / 本区间年化，本区间年化分母口径固定 `netIn(T1)` 并显式标注。

#### Scenario: 清仓股票
- **GIVEN** 买入 10000000 分、清仓 10800000 分、手续费 1000 分、起止日期齐全
- **WHEN** 查看该行
- **THEN** 已实现收益显示 +7990.00，并给出三种年化口径

#### Scenario: 未清仓股票
- **GIVEN** 买入 10000000 分、无清仓金额、手填市值 10500000 分且 `markAt` 已填
- **WHEN** 查看该行与交叉验证
- **THEN** 浮动收益显示 +5000.00（扣手续费后），且市值与估值日可复用、不产生任何流水

#### Scenario: 打结点间对比
- **GIVEN** 同一账户 T1、T2 两个打结点
- **WHEN** 查看 T2
- **THEN** SHALL 给出与 T1 的 `Δremaining` / `ΔknotGain` / 区间净转入 / 本区间年化，并标注分母为 `netIn(T1)`

**理由**：使用者要「多个打结点之间也可以和上一个对比」，以及「单股票也生成年化收益率等分析信息」；
两态都不进主账本。

---

### Requirement: 双线交叉验证与只读归因
系统 SHALL 在验证时给出两条对账线：损益线 `Σ股票累计盈亏`（清仓已实现 + 未清仓浮动，均扣手续费）
vs `knotGain(T)`，余额线 `Σ未清仓市值 + 隐含现金` vs `remainingCents`；隐含现金 SHALL 由
`remainingCents − Σ未清仓市值` 反推作诊断项，不强制手填。差额超过阈值时 SHALL 只给出「不一致」
提示与固定归因清单（手续费口径 / 未登记股票 / 未填市值或估值日不一致 / 账户内现金 /
分红利息 / 时刻不一致 / 部分取回未记录），且 MUST NOT 写任何库表、MUST NOT 回写打结点或股票表、
MUST NOT 建第三张验证结果表。
阈值 SHALL 为双条件 `|差额| > max(固定阈值, 相对阈值 × max(|netIn(T)|, 100 分))`，
默认固定阈值 100.00 元、相对阈值 1%，可配置。

#### Scenario: 一致
- **GIVEN** 股票累计盈亏与 `knotGain(T)` 相等、市值与隐含现金凑出 `remainingCents`
- **WHEN** 触发交叉验证
- **THEN** 两条线均显示「一致」，零写库

#### Scenario: 超阈值只提示
- **GIVEN** 未登记一只股票导致损益线差额显著超过阈值
- **WHEN** 触发交叉验证
- **THEN** 显示差额数值与归因清单，主账本 `SUM(balance)`、统计、流水、两张分析表内容全部不变

#### Scenario: 阈值边界
- **GIVEN** 小额账户 `netIn(T)` 很小、差额略低于固定阈值但相对比例很高
- **WHEN** 触发交叉验证
- **THEN** 按双条件判定不误报；隐含现金为负或超 `netIn(T)` 时给诊断提示

**理由**：使用者明确「相差过于离谱，对不上可以提示，不入库干扰主账本」；双线比单一余额线更能定位差额来源，
双条件阈值避免小额账户被比例误判、大额账户被绝对额误判。
