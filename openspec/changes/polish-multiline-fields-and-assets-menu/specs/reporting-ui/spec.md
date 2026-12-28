# Delta for reporting-ui

## ADDED Requirements

### Requirement: 自由文本多行输入的长度上限与计数

记一笔与编辑态的「备注」与「描述」SHALL 有显式长度上限：备注 **5000**、描述 **200**，
计数口径为 `String.length`（UTF-16 单元：中英文各 1、emoji 2）。
上限常量、截断函数、计数文本与到限判定 SHALL 由同一个纯 JVM 单一真相
`core/record/FreeTextLimits.kt` 给出，UI 与 `RecordEditorViewModel` MUST NOT 另写字面量或第二套口径。

- 两处输入框 SHALL 通过 `supportingText` **常显** `n/上限` 字符计数（M3：supporting text 在左、
  counter 在右、始终可见），并在左侧给出一句口径提示：备注「可换行，详细信息写这里」、
  描述「简短总结，详情放备注」；
- 达到上限时计数文本 SHALL 用 `LedgerColors.ExpenseRed` 警示色，MUST NOT 弹 toast、
  MUST NOT 阻塞输入、MUST NOT 猜值或补写文本；
- 输入超限时 SHALL 由 ViewModel 的 `setNote` / `setDescription` 用 `FreeTextLimits.clamp`
  按上限截断，计数器显示 `上限/上限`，与截断行为同口径；
- 编辑态打开一条历史流水时 SHALL 完整显示原有文本（历史版本无上限，可能超长），
  保存时才按上限截断并给出计数警示；MUST NOT 静默丢字不告知；
- 含换行 `\n` 的备注 / 描述 SHALL 能经 `CsvCodec` 的引号包裹与逐字符状态机往返不丢字；
  CSV 列数、`escape` / `parseRows` 实现、备份 JSON 结构与统计口径 SHALL 零改动。

**理由**：使用者原话「备注一般要记录详细的信息，250 太短了，先设置 5000 吧」「描述一般是简短的总结性信息，如果要记录更详细信息，就放到备注里了」。描述是明细主标题来源（一句话总结），200 约 200 汉字留足余量；与备注 5000 拉开 25 倍以保住语义分层。M3 要求「Use character or word counters when text fields have length limits」，故上限、常显计数、截断与警示色四者必须同一真相源，否则会出现「显示的字数与实际入库不一致」。

#### Scenario: 备注达到上限的反馈与截断

- **GIVEN** 在「备注与不计入」sheet 输入 5001 个字符
- **WHEN** 查看输入框与保存后的流水
- **THEN** `supportingText` 显示 `5000/5000` 且计数文本为警示色，没有 toast 或错误弹窗
- **AND** 实际保存 5000 个字符，前 5000 个原样保留、第 5001 个不入库，不猜值

#### Scenario: 描述与备注的口径分层

- **GIVEN** 在首屏「描述」输入 201 个字符、备注输入 4999 个字符
- **WHEN** 查看两处 `supportingText`
- **THEN** 描述显示 `200/200` 且截断到 200，备注显示 `4999/5000` 且内容完整
- **AND** 描述左提示「简短总结，详情放备注」、备注左提示「可换行，详细信息写这里」

#### Scenario: 换行文本往返不丢字

- **GIVEN** 一条备注含 `第一行\n第二行`、描述含 `早餐\n打包`
- **WHEN** 经 `CsvCodec.export` 导出再用 `parseImport` 读回
- **THEN** `note` 与 `description` 两字段的换行与文字与导出前完全一致
- **AND** CSV 仍是既有 16 列，`escape` / `parseRows` 实现零改动

---

## MODIFIED Requirements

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

---

## REMOVED Requirements

本批无 REMOVED Requirements；右下 FAB 入口的撤销已由
「资产页顶部信息层级（第 110 批）」的 MODIFIED 整块替换表达（能力保留、位置改变）。
