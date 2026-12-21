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

## 口径翻转留痕（第 184 批，2026-12-21）

本条活跃 delta 原写「流水列表公共行组件 SHALL 在 `TRANSFER` 类型时于第三行同时给出
转出与转入账户，形如 `HH:mm · 转出账户 → 转入账户`」「本能力 SHALL 只改
`RecordListRowCard` 单一公共出口」「第三行 SHALL 保持 `maxLines = 1` + Ellipsis……
MUST NOT 新增第四行、MUST NOT 塞进 secondary 行」，理由段还写「第 168 批定的单一
公共行出口让明细 Tab / 账户页 / 统计独立页 / 账单周期明细页一次生效」。
活文档 §7.174 表格亦写死「改第 168 批单一公共行出口一次，明细 Tab ……一起生效」。

**结论是错误的**：明细 Tab（`DetailScreen.kt:241`）用的是第 106 批 `RecordRowCard`
（第 168 批 `design.md` §6 明确「明细 Tab 本批零改动」、§9 登记二期迁移），
`check_transfer_pair_row.py` 当时也只读 `RecordListRowCard`，于是「只改了资产页」
没被任何断言拦住。使用者 v0.2.162 装机反馈「转账那个只有资产页改了，明细页的没有」
「账户名称加上卡号比较长，前面又是日期和时间，一行显示不全」。

- 被翻转的旧结论：账户组合只在 `RecordListRowCard` 内联、账户寄生第三行
  `maxLines = 1` 且 MUST NOT 新增第四行；
- 翻转后的单一真相入口：`core/AccountLabel.kt` 的 `accountPairLabel`，
  两套行组件 MUST 共用；明细 Tab 继续用 `RecordRowCard`，**不做** §9 二期迁移
  （其前置条件「真机无回归后再迁」当前恰恰不成立）；
- 翻转后的行结构：时间行只承载 `showDate` 前缀 + `timeLabel`（`maxLines = 1`），
  账户行独占一行（`maxLines = 2` + Ellipsis）；分类留在 `secondary` 行一字不动，
  时间行 MUST NOT 混入分类（使用者追问「分类改为和时间同一行呢」，评估后否决：
  独立页 ≈132dp 余量会挤、拆散同组语义、转账态冒 `· 未分类` 伪信息）；
- 本条正文与两个 Scenario 已当场修订并标注「第 184 批修订」，
  `openspec/specs/reporting-ui/spec.md` 同名 Requirement 正文整块替换，
  活文档 §7.174 表格同步翻转；`check_transfer_pair_row.py` 由「只读公共出口」
  翻转为「同时读两组件 + 共享函数文件」，`check_record_list_pages.py` 的第 183 批
  锚点同步翻转、其「明细 Tab 本批 MUST 零改动」断言保留不动；
- 新能力一律用新标题 ADDED（见 `polish-transfer-pair-row-detail-and-layout`），
  MUST NOT 复用 MODIFIED 标题打架；`AccountPairLabelTest` 纯 JVM 单测锁组合形态。
- 依据：活文档 §7.119「活跃 delta 撞 Requirement 必须当场修订 + 留痕」、
  §7.120「当场修订正文 + 翻转静态断言 + 留痕」。归档时本条即翻转后口径，
  MUST NOT 把主 spec 写回旧契约；本 change 的 `design.md` 末尾另有
  「范围核查留痕」，如实说明 design 本身未写「一起生效」那句。
