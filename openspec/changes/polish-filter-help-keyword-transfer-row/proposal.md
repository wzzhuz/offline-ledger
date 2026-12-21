# 提案：时间说明收进关于页 + 跨字段关键词搜索 + 转账行双账户

- 状态：阶段 0 已完成、步骤 1 已判定「需要建 change」并确认**三项合一个 change**，本文件为步骤 2 四件套之一。
- 目标版本：`0.2.162`（当前 `0.2.161`）；批次：第 183 批。
- 前置：第 182 批 `polish-settings-grouping-and-filter-sheet` 仍活跃、未归档；本批撞其活跃 delta 的 Requirement，按 §7.119 当场修订 + 翻转静态断言 + 留痕。

## 触发（使用者反馈，2026-12-21，v0.2.161 真机后）

三条原文要点：

1. 「筛选里面那一段时间说明有用吗？感觉不如放到关于里面去说明，先搞懂怎么使用 app，后面也不需要每次看了。当前呈现的说明也不多，而且一坨小字在那边，我也没看懂」；
2. 「筛选里面是不是提供一个模糊搜索，可以从交易对方，备注，描述里面进行搜索，因为有时候不知道填在哪个字段里面」；
3. 「明细里面流水对应转账类型只显示了转测账户，没有显示转入账户，对账时候还要点进去详情查看，看下怎么优化」。

使用者当轮拍板：**「按推荐来」**——① 删面板说明 + 补进关于页已有条目 + 当场修订第 182 批活跃 delta；② 新增独立关键词框、三单字段保留、单条 SQL OR；③ 转账行 `转出 → 转入` 一行显示；④ 三项合一个 change 走到底。

## 为什么改

三条是同一个母题的三个面：**查一笔流水时，信息要么每次重复出现、要么藏在下一层**。

| # | 核查结论 | 根因 |
|---|---|---|
| 1 | `AppFacts.MECHANISMS` 已有「明细时间模式」条目，讲清 ⋮ 的按月/按年/全部、与条件组合、箭头与标题行为、筛选面板可另选自定义起止范围；关于页是四块分区、整行可点进 `bodyLarge` 详情页 | 第 182 批为治「月份说明插队」把说明**归位**到时间快捷段末尾，但没解决"每次都要看一坨小字且看不懂"。四枚 `FilterChip` 的 selected 态、顶部「全部记录」标题、日期行本身已在表达当前模式，说明属于**一次性的学习信息**而非每次操作的状态反馈 |
| 2 | `RecordDao.pagedFiltered` 已有 `counterparty` / `note` / `description` 三条独立 LIKE，面板也各有一行输入框 | 用户记得关键词但**不记得填在哪个字段**，只能三个框各试一遍。缺一条跨字段的 OR 出口，不是缺字段 |
| 3 | `RecordListRow` 已带 `toAccountName` / `toAccountLast4`，`pagedFiltered` 也查了 `ta.name` / `ta.cardLast4` | `RecordListRowCard` 第 56 行写 `accountLabel(from) ?: accountLabel(to) ?: "-"`，转账类型优先取转出、把转入吞掉。它是第 168 批定的**唯一公共行出口**，改一次，明细 Tab / 账户页 / 统计独立页 / 账单周期明细页一起生效 |

**历史口径**：第 41 批「默认值就是行为契约」（说明不能删了不补）；§7.119「活跃 change 的 delta 与新批次撞同一个 Requirement 标题时，必须当场修订活跃 delta 并留痕」；§7.120「当场修订正文 + 翻转静态断言 + 留痕，新能力用新标题 ADDED」；踩坑清单 §3.2「分页后统计用已加载数」、§7 T5 / §7.324「筛选类新增条件 MUST 同步四处」；第 108 批「关于页文案走 `AppFacts` 单一真相」；第 168 批「流水列表单一公共组件」。本批是这些既有判据的补做。

## 做什么

1. **时间说明收进关于页**：删 `FilterSheet` 时间快捷段末尾那行小字；把「当前月 / 近3月 / 今年 / 全部」四枚快捷段含义与「时间模式独立于其它筛选条件，不会被自动改写」补进 `AppFacts.MECHANISMS` 的「明细时间模式」条目，沿用关于页详情页 `bodyLarge` 呈现。当场修订第 182 批活跃 delta 的措辞与 Scenario、加翻转留痕段，翻转 `check_filter_sheet_grid.py` 的说明断言，主 spec 同名 Requirement 正文整块同步。
2. **跨字段关键词**：文本段最前加一行「关键词」无框输入（复用 `FilterRowShell` + `CompactField`），`keywordQuery` 走同一条 `pagedFiltered` 增加一组 OR LIKE 覆盖 `counterparty` / `note` / `description`；三个单字段输入全保留。新增条件按踩坑清单同步 `activeCount()` / `applyFilter` / `clearField` / 面板回填 / `buildFilterChips` 五处 + `FilterField.KEYWORD` + `FilterValues` + `RecordPagingSource` 传参，chip 可独立 ✕ 清除。
3. **转账行双账户**：`TRANSFER` 时第三行由 `HH:mm · 转出账户` 改 `HH:mm · 转出账户 → 转入账户`，两处名字都走 `accountLabel()` 单一组合点；其它类型、方向箭头、金额、主标题回退链一字不动。
4. 新增静态契约挂双 workflow；版本 `0.2.162`、活文档 §7.174、真机待验清单与 `project.md` 留痕同步；纯 JVM 单测覆盖 `RecordFilter` 的关键词条件语义。

## 不做什么

- 不改 route / 入口层级 / 4 Tab / 主导航；不改表结构（DB 仍 17）、`Migrations.ALL`、备份 / CSV / 快照格式、任何写库逻辑与事务。
- 不动时间快捷段四枚 chip 的语义与 `timePreset()`、UTC 日期锚点、`timeMode()` / `withTimeMode()` / `resolveAllMonths()`、金额与币种口径。
- 不删「交易对方 / 备注 / 描述」三个单字段筛选，不把关键词做成它们的替代品；不给关键词框加联想列表（会破一屏可见）；不新建 FTS 表 / 索引 / 第二条 SQL 出口；不在前端对已加载分页结果做 filter。
- 不给转账行加第四行、不塞进 secondary 行、不改 `RecordListRow` 字段与 `pagedFiltered` 投影；不动详情页的账户展示口径。
- 不给关于页新增独立条目或新分区（已有「明细时间模式」条目，两份文案必然分叉）；不新增 Gradle 依赖 / 权限 / `INTERNET`。
- 不提前归档第 182 批 change。

## 对齐结论（阶段 0，使用者已确认「按推荐来」）

**① 要解决什么问题**
每次开筛选都要看一坨看不懂的时间说明；不知道关键词填在交易对方 / 备注 / 描述哪个框；对账时转账行看不到转入账户，必须点详情。

**② 范围边界（改什么 / 不改什么）**
改 `FilterSheet` 说明与关键词行、`AppFacts` 机制条目 + 第 182 批活跃 delta 与静态断言、`RecordFilter` / `RecordDao.pagedFiltered` / `RecordPagingSource` / `DetailViewModel` / `DetailScreen` chips / `RecordListRowCard`；不改 route / 4 Tab / 表结构（DB 17）/ 备份 CSV 快照格式 / 写库逻辑 / 时间快捷段语义与 `timePreset()` / UTC 日期锚点 / 三单字段筛选能力 / 金额口径。

**③ 关键约束**
Compose M3；新增条件 MUST 同步五处（踩坑清单 §7 T5 / §7.324）；复用单条参数化 SQL，零新增 SQL 出口、零改表；筛选面板「一屏可见」与 ≥40dp 可点区；`AppFacts` 单一真相 + 关于页四块结构；活跃 delta 撞 Requirement 必须当场修订措辞与 Scenario、加翻转留痕段、翻转静态断言、新能力用新标题 ADDED（§7.119 / §7.120）；沙盒无 Android SDK，GitHub Actions 是唯一编译检验；推送前回显目标仓库与本地源目录，推完按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha。

**④ 验收标准（可测）**
- 静态断言：面板无月份/时间模式说明文案且 `AppFacts`「明细时间模式」含四枚快捷段语义；`keywordQuery` 在 `activeCount` / `applyFilter` / `clearField` / 回填 / `buildFilterChips` 五处齐全；SQL 三字段 OR 单一出口且 `pagedFiltered` 仍一处；`RecordListRowCard` 转账态双账户拼接、其它类型零回归；第 182 批活跃 delta 有翻转留痕段、`check_filter_sheet_grid.py` 断言已翻转；
- `RecordFilter` 纯 JVM 单测覆盖关键词条件计数 / 独立 ✕ 清除 / 清空筛选零回归；
- `check_archive_state.py` 登记当期、`version_contract.py` 与 `build.gradle.kts` 同为 `0.2.162`；双 workflow 静态检查全绿、Debug / Release lintVital 通过；
- 真机待验项（加一行后仍一屏可见、关键词跨字段命中、转账双账户不裁切、深浅色、旧筛选零回归）显式列 `[ ]`，**CI 全绿不得替代真机观感**。

**⑤ 被否决的方案及原因**
保留/改写更短说明、只删不补关于、关于页另开条目、关键词替换三单字段、前端 filter 已加载页、FTS 改表、新框联想、转账加第四行 / 只详情页 / 塞 secondary —— 完整取舍表见 `design.md`「考虑过的其他方案」。

## 三项拍板（使用者「按推荐来」）

| 维度 | 选择 |
|---|---|
| 1 时间说明 | **A（推荐）** 删面板小字 + 补进关于页已有「明细时间模式」条目 + 当场修订第 182 批活跃 delta |
| 2 模糊搜索 | **A（推荐）** 新增独立关键词框、三单字段保留、单条 SQL 三字段 OR |
| 3 转账行 | **A（推荐）** 第三行 `转出 → 转入` 一行显示 |
| 4 流程归属 | **A** 三项合一个 change `polish-filter-help-keyword-transfer-row`（第 183 批）走到底 |

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— 主 spec 的「筛选面板分段与月份说明归位」正文**整块修订**（翻转说明归属，不改变三段结构）；ADDED 三条新标题「时间模式说明由关于页机制速查承载」「跨字段关键词模糊搜索」「转账流水行同时显示转出与转入账户」；同步修订第 182 批活跃 delta 同名 Requirement 并留痕；
- `specs/build-and-ci/` —— ADDED「关键词与呈现层静态契约及活跃白名单（第 183 批）」，登记两个新静态脚本挂双 workflow、当期活跃 change、版本与零改表边界。

**是否需要重新安装包**：否（零改表 DB 仍 17，可直接覆盖安装）。

**是否会丢数据**：否（纯呈现层 + 只读查询参数，无任何写库 / 格式 / 迁移改动）。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：
- [x] 不违反项目铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

关键词走单条参数化 LIKE，无新表 / 无索引 / 无全库扫描到内存，分页口径与既有 `pagedFiltered` 一致；记一笔默认路径、金额与统计口径一字不动，铁律 3「记账不能变慢」不受影响。
