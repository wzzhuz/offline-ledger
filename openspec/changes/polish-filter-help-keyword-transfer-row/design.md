# 技术设计：polish-filter-help-keyword-transfer-row（第 183 批）

## 1. 现状（核查结论）

| 位置 | 现状 |
|---|---|
| `FilterSheet.kt:243-254` | 时间快捷段末尾一行 `labelSmall` 小字：`when(timePresetKey)` 四分支 + 「；时间模式独立于其它筛选条件，不会被自动改写」，后接 `ListDivider(strong = true)` |
| `AppFacts.kt:48-97` `MECHANISMS` | 已有「明细时间模式」条目，讲 ⋮ 的按月/按年/全部、与条件组合、箭头与标题行为、筛选面板可另选自定义起止范围；**未讲四枚快捷 chip 的语义** |
| `AboutScreen.kt` / `AboutDetailScreen.kt` | 四块分区（版本说明 / 机制说明 / 案例 / 常见问题），整行可点，`AppFacts.resolve()` 取文案，详情页 `bodyLarge` |
| `FilterSheet.kt:291-345` 文本段 | 三行 `FilterRowShell("对方"/"备注"/"描述")` + `CompactField`，各自对应 `counterpartyQuery` / `noteQuery` / `descriptionQuery` |
| `RecordFilter.kt:30-70,206-269` | 条件字段 + `activeCount()` 13 项列举 + `FilterField` 10 枚 + `clearField()` 全部 when 分支 |
| `RecordDao.kt:265-320` `pagedFiltered` | 单条参数化 SQL，三条独立 `LIKE '%' \|\| :xxx \|\| '%'`；`pagedFiltered` 方法签名 14 参；`fa.name`/`ta.name` 与 `cardLast4` 都查了 |
| `RecordPagingSource.kt:18-40` | 逐字段把 `filter.*` 传给 `pagedFiltered` |
| `DetailViewModel.kt:111-132,318-345` | `FilterValues` 数据类 + `applyFilter()` 逐字段 `copy()` |
| `DetailScreen.kt:550-612` `buildFilterChips` | 逐字段 `FilterChipInfo(FilterField.X, ...)` |
| `RecordListRowCard.kt:56-57` | `accountLabel(row.fromAccountName, ...) ?: accountLabel(row.toAccountName, ...) ?: "-"` —— 转账态转入被吞；第三行 `timeLabel + " · " + account` |
| `RecordListRow.kt` | 17 字段公共数据类，已带 `toAccountName` / `toAccountLast4`；`RecordRow.toListRow()` / `DrillRow.toListRow()` 边界转换 |
| 第 182 批活跃 delta | `openspec/changes/polish-settings-grouping-and-filter-sheet/specs/reporting-ui/spec.md` 的 ADDED「筛选面板分段与月份说明归位」锁死「说明 SHALL 收进时间快捷段块内作段末一行小字」「文案 MUST NOT 改动」；`check_filter_sheet_grid.py` 逐字锁 5 段文案与位置 |

活跃 15 个 change 的 delta Requirement 标题已比对：本批 3 条 ADDED 全用**新标题**，不与活跃 delta 撞名；但第 182 批活跃 delta 的同名 Requirement 措辞与本批结论**直接冲突**，按 §7.119 / §7.120 走「当场修订 + 翻转断言 + 留痕」。

## 2. 方案

### 2.1 时间说明：从「每次看」改成「学一次」

- `FilterSheet.kt` 删除 243–254 行的 `Text(... when(timePresetKey) ...)`；时间快捷段末尾仍保留 `ListDivider(strong = true)` 作为段界，三段结构与组界数量不变。
- `AppFacts.MECHANISMS` 的「明细时间模式」条目**追加**一段中文：四枚快捷段分别是「当前月（跟随顶部 ‹ › 切月）/ 近 3 月 / 今年 / 全部（跨月一屏到底、顶部月份条只作定位）」，自定义起止范围为独立一态，且「时间模式独立于其它筛选条件，不会被自动改写」。仍是**同一条条目、同一份常量**，不新增条目 / 分区 / 路由。
- 面板靠 `FilterChip.selected`、顶部 `displayPeriodLabel()` 的「全部记录」、`DateRangeRow` 的起止值表达当前模式；MUST NOT 再塞任何说明文字。

### 2.2 当场修订第 182 批活跃 delta（§7.119 / §7.120 硬要求）

对 `openspec/changes/polish-settings-grouping-and-filter-sheet/specs/reporting-ui/spec.md`：
- 把同名 ADDED Requirement「筛选面板分段与月份说明归位」正文里的「时间模式说明 SHALL 收进时间快捷段块内作为段末一行小字 / 文案 MUST NOT 改动」改为「面板 MUST NOT 承载时间模式说明，说明由 `AppFacts.MECHANISMS` 的『明细时间模式』条目经关于页机制说明详情页呈现」；三段结构与组界条款一字不动；
- 把「月份说明归位」Scenario 改为「说明不在面板、关于页可查」Scenario（标题加「第 183 批修订」）；
- 在 delta 末尾加**翻转留痕段**，写明翻转日期、原因（使用者「先搞懂怎么使用 app，后面也不需要每次看了；一坨小字没看懂」）、被翻转的旧结论、翻转后的单一真相入口、静态断言的同步翻转；
- `openspec/changes/polish-settings-grouping-and-filter-sheet/design.md` 与 `tasks.md` 补同一翻转留痕（不让 design 与实现分叉）。

同步**整块替换主 spec** 中第 182 批合并进来的同名 Requirement 正文（`openspec/specs/reporting-ui/spec.md:5362`），与修订后的活跃 delta 口径逐字一致 —— §7.120 教训：只在末尾补充说明、正文留旧契约，归档时会被当成现行契约写回去。

对 `scripts/check_filter_sheet_grid.py`：
- 删掉「月份说明归位（文案一字不改）」的 5 段文案正面锁与 `p_preset < p_hint < p_first_strong < p_account` 位置锁；
- 换成反面锁「`FilterSheet.kt` 代码行 MUST NOT 出现『时间模式独立于其它筛选条件』/ 四分支说明文案」+ 正面锁「`AppFacts.MECHANISMS` 的『明细时间模式』条目含四枚快捷段语义」+ 翻转留痕注释（写明第 183 批由「锁文案一字不改」翻转成「锁面板无说明」）。

> 新 change 的 delta **不用**同名 MODIFIED，避免与活跃 delta 打架；新能力一律新标题 ADDED（§7.119 第 137 批实例）。

### 2.3 跨字段关键词：一条 SQL、一处 OR、五处同步

- `RecordFilter` 增 `val keywordQuery: String? = null`；`activeCount()` 列举补 1 项（13→14）；`FilterField` 增 `KEYWORD`；`clearField(FilterField.KEYWORD)` 分支 `copy(keywordQuery = null)`。
- `RecordDao.pagedFiltered` 方法签名加 `keywordQuery: String?`，SQL 只加**一组**短路条件：
  ```
  AND (:keywordQuery IS NULL OR (
        COALESCE(r.counterparty,'') LIKE '%' || :keywordQuery || '%'
     OR COALESCE(r.note,'')        LIKE '%' || :keywordQuery || '%'
     OR COALESCE(r.description,'') LIKE '%' || :keywordQuery || '%'))
  ```
  MUST NOT 新增第二条查询 / FTS 表 / 索引 / 前端 filter。既有三条独立 LIKE 与 `:noteQuery` 等参数一字不动，关键词与单字段条件是 AND 叠加关系。
- `RecordPagingSource` 传 `filter.keywordQuery`；`FilterValues` 增 `keywordQuery`；`applyFilter` 的 `copy()` 补一行；面板回填 `keywordText` 由 `initial.keywordQuery` 起手，`FilterValues(...)` 构造带 `keywordText.takeIf { it.isNotBlank() }`。
- 面板文本段最前加 `FilterRowShell("关键词") { CompactField(value = keywordText, ..., hint = "对方 / 备注 / 描述", trailingIcon = clearIcon(...)) }`，与「对方 / 备注 / 描述」三行同壳同高、同 52dp 左边界；不加联想、不加「更多」入口。
- `buildFilterChips` 增 `filter.keywordQuery?.let { out += FilterChipInfo(FilterField.KEYWORD, "关键词：$it") }`，可独立 ✕ 清除，沿用既有 `clearFilterField`。
- 纯 JVM 单测：在 `RecordFilterTest.kt`（或新增 `RecordFilterKeywordTest.kt`）锁「关键词计入 activeCount」「`clearField(KEYWORD)` 只清关键词不动其它条件」「`cleared()` 后关键词为 null 且时间模式回按月」，不假装覆盖 SQL（DAO 需 instrumentation）。

> 踩坑清单 §7 T5 / §7.324「筛选类新增条件 MUST 同步四处」在本批是**五处**（含 chips），实现时按 tasks 逐项勾。

### 2.4 转账行双账户：公共出口改一次

- `RecordListRowCard.kt` 把 `account` 的取值按类型分叉：
  ```
  val from = accountLabel(row.fromAccountName, row.fromAccountLast4)
  val to   = accountLabel(row.toAccountName,   row.toAccountLast4)
  val account = when {
      type == RecordType.TRANSFER && from != null && to != null -> "$from → $to"
      else -> from ?: to ?: "-"
  }
  ```
  第三行仍是 `timeLabel + " · " + account`（`showDate` 前缀不变）、`maxLines = 1` + `Ellipsis`。
- 其它类型（EXPENSE / INCOME / SETTLEMENT）走原回退链，方向箭头 `⇄`、accent、金额配色、主标题回退链、secondary、TagChips、划线原价、优惠手续费标签**一字不动**；`RecordListRow` 字段与 `pagedFiltered` 投影零改动。
- `check_record_list_pages.py` 的正面锚点补 `" → "` 与 `type == RecordType.TRANSFER`，反面锁「MUST NOT 出现 `val account = accountLabel(row.fromAccountName` 的旧写法」，防止单一公共行出口被改回单账户。

### 2.5 静态契约、版本与文档（步骤 4 实施时落地）

- 新增 `scripts/check_filter_keyword_and_help.py`：管①说明归关于页（`AppFacts` 条目语义 + 面板无说明 + 第 182 批活跃 delta 有翻转留痕段 + `check_filter_sheet_grid.py` 已翻转）与②关键词五处同步、SQL 三字段 OR 单一出口、`pagedFiltered` 仍一处、无 FTS / 前端 filter、双 workflow 挂载。
- 新增 `scripts/check_transfer_pair_row.py`：管③转账双账户拼接 + 公共行出口零回归 + 双 workflow 挂载。
  > 按 §7.76 坑 6「静态断言别寄存在不相干的脚本里」按被约束模块分两个脚本。
- 两脚本挂 `build.yml` / `release.yml`（缩进 10 空格口径）；`check_filter_sheet_grid.py` 与 `check_record_list_pages.py` 按 §2.2 / §2.4 同批翻转，**不放宽既有断言**。
- `check_archive_state.py` 的 `CURRENT_ACTIVE` 登记本 change 为「第 183 批当期（时间说明归关于页 + 跨字段关键词 + 转账行双账户，零改表）」；`version_contract.py` 与 `build.gradle.kts` → `0.2.162`。
- 活文档补 §7.174、`docs/真机验收待确认清单.md` 追加第 183 批待验项（留 `[ ]`）、`openspec/project.md` 补第 183 批段落与发版留痕。

## 3. 考虑过的其他方案

| 方案 | 优点 | 为什么没选 |
|---|---|---|
| ① 删面板小字 + 补进关于页已有条目 + 当场修订活跃 delta（**采用**） | 一次性学习、面板更干净、`AppFacts` 仍单一真相、不新增分区 | — |
| ② 说明保留但改写成更短一句 | 改动最小 | 使用者明确「后面也不需要每次看了」「一坨小字没看懂」；缩短不解决重复出现 ❌ |
| ③ 直接删掉说明不补关于 | 最省事 | 第 41 批「默认值就是行为契约」：删了又回到「切月份试试」猜语义 ❌ |
| ④ 关于页新增独立条目 / 分区 | 显眼 | 已有「明细时间模式」条目，两份文案必然分叉，违反 `AppFacts` 单一真相 ❌ |
| ⑤ 不修订第 182 批活跃 delta，只在新 change 写 ADDED | 少改一个文件 | §7.119：归档时旧 delta 会把主 spec 写回旧口径；`check_filter_sheet_grid.py` 也会假红 ❌ |
| ⑥ 独立关键词框 + 三单字段保留 + 单条 SQL OR（**采用**） | 一次输入定位、精确字段筛选不丢、零改表 | — |
| ⑦ 关键词框替换三个单字段输入 | 面板少三行 | 丢精确字段筛选，且与既有 chip / 回填 / 下钻工厂语义打架 ❌ |
| ⑧ 前端对已加载分页结果做 filter | 不动 DAO | 与踩坑清单 §3.2「分页后统计用已加载数」同源，万级数据必漏、与页脚计数不一致 ❌ |
| ⑨ 新建 FTS 表 / 索引 | 查得快 | 改表（DB 17→18）+ Migration，超出范围且碰铁律 3 的回归面 ❌ |
| ⑩ 给关键词框加联想候选列表 | 输入更省 | 会撑破「一屏可见」；使用者要的是「搜得到」不是「列候选」 ❌ |
| ⑪ 转账行第三行 `转出 → 转入`（**采用**） | 零增行高、公共出口改一次四处生效、底层数据已齐 | — |
| ⑫ 加第四行「转入账户」 | 最直白 | 行高从 60dp 起涨，长列表密度与滚动手感变差 ❌ |
| ⑬ 只在详情页显示转入账户 | 零改列表 | 使用者明确「对账时候还要点进去详情查看」就是要免掉这一跳 ❌ |
| ⑭ 塞进 secondary 行 | 不增行 | 会和分类 / 对方 / 备注挤成一坨，账户信息被弱化 ❌ |
| ⑮ 拆成两个 / 三个 change | 各自独立 | 使用者明确「合一个」；同组真机反馈、同一条验证路径 ❌ |

## 4. 取舍

- **牺牲**：面板少了一段随时可查的说明文字，首次使用者需去「设置 → 关于 → 机制说明 → 明细时间模式」看一次；文本段多一行，一屏可见要真机确认；关键词与三个单字段同时设置时是 AND 叠加（不是替代）。
- **换取**：不再每次开筛选看一坨看不懂的小字；不记得字段也能一次搜到；对账时转账两个账户都在列表行上；**零新增文字总量（说明搬家）、零改表、零新增 SQL 出口、零改筛选条件语义、零改金额与统计口径**。

## 5. 风险与验证

| 风险 | 验证 / 防范 |
|---|---|
| 活跃 delta 撞 Requirement 未在当场修订 | §2.2 逐项：措辞、Scenario、翻转留痕段、design/tasks 留痕、主 spec 正文整块替换、`check_filter_sheet_grid.py` 断言翻转；静态脚本正面锁翻转留痕段存在（§7.119 / §7.120） |
| 新增条件漏改一处（踩坑清单 §7 T5） | tasks 逐项列五处 + `FilterField` / `FilterValues` / `RecordPagingSource`；静态脚本逐文件锁锚点；纯 JVM 单测锁 `activeCount` / `clearField` / `cleared` |
| SQL OR 条件写错字段或漏 COALESCE | 静态脚本锁三字段名与 `OR` 组、`pagedFiltered` 只出现一次签名；真机待验三字段各命中一次 |
| 关键词破「一屏可见」或行壳不一致 | 复用 `FilterRowShell` + `CompactField`，静态锁 `heightIn(min = 40.dp)` / 52dp 标签列；真机待验 |
| 转账双账户被长名单行省略裁掉 | `maxLines=1` + `Ellipsis` 既有口径；真机待验长账户名；其它类型走原回退链，静态锁分叉只在 TRANSFER |
| 关于页两份文案分叉 | 只改 `MECHANISMS` 既有条目，静态锁条目标题只出现一次、四枚快捷段语义在同条目内 |
| 脚本生成 Kotlin 时 `\n` 被转义 / CI 静默不跑 / 推送不校验 | 沿用第 182 批已验证的整文件写入、推完查 Actions 列表、按新 commit sha 逐文件比对 blob sha |
| 规格腐烂 | 主 spec 同名 Requirement **整块替换**，不追加 ADDED 造成两份说明归属（§7.120 教训） |

## 6. 真机边界（CI 全绿不得替代）

加一行后筛选面板仍一屏可见、关键词在对方 / 备注 / 描述三字段各命中一次且与单字段条件叠加正确、关键词 chip 独立 ✕、转账行 `转出 → 转入` 长名不裁切、其它类型行零回归、关于页机制说明详情页 `bodyLarge` 可读、深浅色与金额隐藏、旧 CSV / FF3 / 加密备份 / 全量 CSV 往返零回归 —— 全部列入 `docs/真机验收待确认清单.md` 第 183 批并留 `[ ]`。

**范围**：零改表（DB 仍 17）、零新增依赖 / 权限 / `INTERNET`、零改写库逻辑与 CSV / 备份 / 快照格式、零改 4 Tab 与主导航，可直接覆盖安装。

## 范围核查留痕（第 184 批，2026-12-21）

第 184 批装机反馈「转账那个只有资产页改了，明细页的没有」后复核：本 design 的
§1「现状」表只列了 `RecordListRowCard`、§2.4 标题「公共出口改一次」、§5 真机边界
未区分两套行组件，属**范围核查不完整**；`check_transfer_pair_row.py` 当时也只读
`RecordListRowCard`。如实说明：本 design 本身**没有**写「明细 Tab 一起生效」这句，
该错误结论出现在活文档 §7.174 表格与当时的聊天答复里，MUST NOT 事后编造一句再改。
翻转后的口径：两套行组件共用 `core/AccountLabel.kt` 的 `accountPairLabel`，
明细 Tab 继续用 `RecordRowCard`、不做第 168 批 §9 二期迁移；时间行与账户行分离。
本 change 的 `specs/reporting-ui/spec.md` 同名 Requirement 已由第 184 批当场修订并加
「口径翻转留痕（第 184 批）」段，主 spec 同名 Requirement 正文整块替换，
两个静态脚本与活文档 §7.174 表格同步翻转。依据 §7.119 / §7.120。
