# Delta for reporting-ui

## ADDED Requirements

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
`MaterialTheme.typography.bodyLarge`，`\n` 自然换行，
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
每条 SHALL 用转义 `\n` 拆成 6~9 行短句、每行 ≤28 字、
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

## REMOVED Requirements

### Requirement: 关于页三段式与可展开卡片（第 108 批）

移除原因：三段式（关于 / 机制速查 / FAQ）与 `ExpandableCard` 展开交互
被本批四块分区 + 整行可点新页整体取代。`AppFacts.MECHANISMS` 中
「余额调整怎么用」「中奖返款怎么记」两条举例移入 `CASE_STUDIES`，
其余机制与 6 条 FAQ 文案零改动。归档本 change 时 MUST NOT 把这条
误合并进主 spec。
