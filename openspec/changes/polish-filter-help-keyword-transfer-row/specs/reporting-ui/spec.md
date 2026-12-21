# Delta for reporting-ui

## ADDED Requirements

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

流水列表公共行组件 SHALL 在 `TRANSFER` 类型时于第三行同时给出转出与转入账户，
形如 `HH:mm · 转出账户 → 转入账户`；MUST NOT 只显示转出账户而要求点进详情页核对。

- 两个账户名 SHALL 都走 `accountLabel()` 单一组合点（含卡号后四位口径），
  两账户都在时 SHALL 以 ` → ` 拼接；缺一侧时 SHALL 回退既有 `from ?: to ?: "-"` 链；
- 其它类型（EXPENSE / INCOME / SETTLEMENT）SHALL 保持原账户回退链与第三行结构一字不动；
  方向箭头、accent、金额配色、主标题回退链、secondary、TagChips、划线原价、
  优惠手续费标签 MUST NOT 因本能力改变；
- 本能力 SHALL 只改 `RecordListRowCard` 单一公共出口，`RecordListRow` 字段与
  `pagedFiltered` 投影 MUST NOT 改动（二者早已携带 `toAccountName` / `toAccountLast4`）；
- 第三行 SHALL 保持 `maxLines = 1` + `TextOverflow.Ellipsis` 与 `showDate` 前缀口径，
  MUST NOT 新增第四行、MUST NOT 塞进 secondary 行、MUST NOT 撑高既有行高下限。

**理由**：使用者反馈「明细里面流水对应转账类型只显示了转测账户，没有显示转入账户，
对账时候还要点进去详情查看」。核查确认数据与 SQL 投影早就齐了，纯粹是
`RecordListRowCard` 的 `accountLabel(from) ?: accountLabel(to)` 把转入吞掉。
第 168 批定的单一公共行出口让明细 Tab / 账户页 / 统计独立页 / 账单周期明细页一次生效。

#### Scenario: 转账行一眼见两账户
- **GIVEN** 一笔 TRANSFER，转出「招行储蓄卡 (1122)」、转入「花呗」
- **WHEN** 查看明细列表或任一使用公共行组件的独立页
- **THEN** 第三行显示 `HH:mm · 招行储蓄卡 (1122) → 花呗`，无需点进详情
- **AND** 方向箭头 `⇄`、金额与配色、主标题与标签行与既有口径一致

#### Scenario: 其它类型零回归
- **GIVEN** 一笔 EXPENSE，只有 `fromAccountId`
- **WHEN** 渲染该行
- **THEN** 第三行仍是 `HH:mm · 付款账户`，MUST NOT 出现 ` → ` 或占位「-」
- **AND** 长账户名仍按既有单行省略，不新增行高

#### Scenario: 缺一侧不崩
- **GIVEN** 一笔 TRANSFER 的转入账户已被删除（`toAccountName == null`）
- **WHEN** 渲染该行
- **THEN** 走原回退链只显示转出账户，MUST NOT 显示 ` → -` 之类的伪账户
