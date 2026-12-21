# 提案：转账行双账户补齐明细 Tab + 账户独占一行

- 状态：阶段 0 已完成、步骤 1 已判定「需要建 change」且确认**两项合一个 change**，本文件为步骤 2 四件套之一。
- 目标版本：`0.2.163`（当前 `0.2.162`）；批次：第 184 批。
- 前置：第 182 / 183 批 change 仍活跃、未归档；本批撞第 183 批活跃 delta 的 Requirement 与活文档 §7.174 的错误结论，按 §7.119 / §7.120 当场修订 + 翻转静态断言 + 留痕。

## 触发（使用者反馈，2026-12-21，v0.2.162 装机后）

两条原文要点：

1. 「转账那个只有资产页改了，明细页的没有」；
2. 「账户名称加上卡号比较长，前面又是日期和时间，一行显示不全」。

追问后使用者补问：「分类改为和时间同一行呢，分析一下分类和时间一行会不会太挤，另外分类和时间一行是否合适」。核查后给出结论：明细 Tab 不挤但独立页会挤，且语义上拆散同组信息、转账态会冒出 `· 未分类` 占位，**不建议**。使用者拍板：**「按推荐来」**——① 抽共享账户组合函数 + 两套行组件同步、不做二期迁移；② 账户独占一行；③ 分类留在 secondary 行、时间行只承载时间；④ 两项合一个 change 走到底。

## 为什么改

两条是第 183 批「转账行双账户」的落地缺口，同一个母题：**同一事实两处实现时，改一处等于没改；账户信息寄生在时间行时，长名必被裁**。

| # | 核查结论 | 根因 |
|---|---|---|
| 1 | `DetailScreen.kt:241` 调的是 `RecordRowCard`（第 106 批抽出的「明细列表行单一渲染出口」，明细页与账户详情页共用），第 183 批只改了 `RecordListRowCard`（第 168 批公共出口，服务统计独立页 / 账户内嵌速览 / 账户全量页 / 账单周期明细页）。两个组件各自写了 `accountLabel(from) ?: accountLabel(to)` | 第 168 批 `design.md` §6 明确「明细 Tab 本批零改动」，§9 二期登记写「公共组件稳定跑过一个版本、真机无回归后再迁」；`check_record_list_pages.py:96` 正面锁 `RecordRowCard(row = row`。第 183 批 `design.md` §2.4「公共出口改一次」与 §1 现状表只核查了 `RecordListRowCard`，**范围核查不完整**；活文档 §7.174 表格更写死了「改第 168 批单一公共行出口一次，明细 Tab / 账户页 / 统计独立页 / 账单周期明细页一起生效」这句错误结论 |
| 2 | `MonthRange.dateLabel()` 返回 `2026-12-21` 全宽 10 位，`accountLabel()` 产出 `招行储蓄卡 (1122)`；独立页第三行真实形态是 `2026-12-21 · 19:08 · 招行储蓄卡 (1122) → 花呗 (3344)`，`maxLines = 1` + Ellipsis 恰好裁掉最想看的转入账户 | 账户信息寄生在「时间行」里，前面被日期时间吃掉一截，末尾又加 `→ 转入账户 (xxxx)`。第 183 批否决过「加第四行」「塞 secondary」，那是当时"怎么显示双账户"的取舍；现在真机反馈挤，属于翻转 |
| 3 | `categoryName` 是 DAO 投影的叶子名，2–4 字常见；`CategoryDisplay.resolve` 的「一级 / 二级」拼接只用于筛选 chip 与统计；分类现在在 `secondary` 行，与交易对方、备注同属"这笔钱是什么" | 把分类并进时间行：明细 Tab 中间列 ≈186dp、时间前缀 ≈45dp，余 ≈141dp 宽松；独立页 ≈237dp、前缀 ≈105dp，余 ≈132dp，长分类名 + 分隔符就会 Ellipsis。且两套组件无分类回退口径不同（`RecordRowCard` 回退「转账」、`RecordListRowCard` 回退「未分类」），时间行会冒出 `· 未分类` 伪信息；还会连带翻 secondary 结构，一个显示问题扩成跨两层重写 |

**历史口径**：第 63 批「`accountLabel()` 是显示名单一真相」与第 60 批「多张同名银行卡撞名」（卡号后四位不能砍）；第 106 批与第 168 批两套行组件各自的「单一渲染出口」；第 168 批 §9 二期迁移前置条件「公共组件稳定跑过一个版本、真机无回归后再迁」；§7.119「活跃 delta 撞 Requirement 必须当场修订 + 留痕」；§7.120「当场修订正文 + 翻转静态断言 + 留痕」；第 41 批「默认值就是行为契约」；踩坑清单 §3.2 与 §7 T5（本批不涉及新增条件）。

## 做什么

1. **抽共享账户组合出口**：在 `core/AccountLabel.kt` 新增纯 Kotlin `accountPairLabel(isTransfer, fromName, fromLast4, toName, toLast4): String`，与 `accountLabel()` 同一文件同一真相源；转账且两侧都在时拼 `from → to`，其余走 `from ?: to ?: "-"`，MUST NOT 出现 ` → -` 伪账户。`RecordRowCard` 与 `RecordListRowCard` 都改为调它，删掉各自内联的 `accountLabel(from) ?: accountLabel(to)`。明细 Tab 继续用 `RecordRowCard`，**不做**第 168 批 §9 二期迁移，`DetailScreen.kt` / Paging3 / `DayHeader` / 组合筛选 / 撤销与批量编辑零改动。
2. **行结构收敛**：两套组件统一为「主标题 / 分类·对方·备注（secondary，不动）/ 时间行 / 账户行 / 标签」。时间行只承载 `（showDate ? 日期 + " · " : ""）+ timeLabel`、`maxLines = 1`；账户行独占一行、`maxLines = 2` + `TextOverflow.Ellipsis`，用满中间列宽度。`heightIn(min = 60.dp)` 与 ≥40dp 可点区不动，只在长名时增高；净增约一行 `labelSmall`（≈16dp）。分类**留在 secondary 一字不动**，时间行 MUST NOT 混入分类。
3. **当场修订与翻转留痕**：修订第 183 批活跃 delta「转账流水行同时显示转出与转入账户」的正文（「第三行 maxLines=1 / MUST NOT 新增第四行」→ 时间行与账户行分离）与两个 Scenario、加「口径翻转留痕（第 184 批）」段；主 spec 同名 Requirement 正文整块替换；第 183 批 `design.md` 补范围核查不完整的说明；活文档 §7.174 表格那句「一起生效」翻转为「两套组件 MUST 共用同一组合出口」；翻转 `check_transfer_pair_row.py`（原脚本只读 `RecordListRowCard`，是漏检根因）与 `check_record_list_pages.py` 的锚点。
4. 新增纯 JVM 单测 `AccountPairLabelTest` 覆盖组合函数五种形态；版本 `0.2.163`、活跃白名单第 184 批、活文档 §7.175、真机待验清单与 `project.md` 留痕同步。

## 不做什么

- **不做**第 168 批 §9 二期迁移：明细 Tab 不迁到 `RecordListRowCard(showDate = false)`，`DetailScreen.kt` 与 Paging3 / `DayHeader` 日合计 / 组合筛选 / 撤销与批量编辑零改动；`check_record_list_pages.py` 的「明细 Tab 本批 MUST 零改动」断言保留。
- 不动 `RecordRow`（22 字段）与 `DrillRow`（18 字段）投影、`RecordListRow` 公共数据类、`toListRow()` 边界转换、`pagedFiltered` SQL、`accountLabel()` / `stripAccountCardSuffix()` 实现，**不砍卡号后四位**。
- 不动主标题回退链、`secondary` 行的分类 / 对方 / 备注组成、`TagChips`、方向箭头、accent 与金额配色、划线原价、优惠手续费标签、金额列宽度 92dp、`ListDivider` 口径。
- 不把分类并进时间行、不把时间挪到右侧金额列下方、不给关键词或账户加联想、不新增入口 / route / 4 Tab / 菜单层级。
- 不改表结构（DB 仍 17）、`Migrations.ALL`、备份 / CSV / 快照格式、任何写库逻辑与事务；零新增 Gradle 依赖 / 权限 / `INTERNET`。
- 不提前归档第 182 / 183 批 change。

## 对齐结论（阶段 0，使用者已确认「按推荐来」）

**① 要解决什么问题**
转账双账户只在独立页生效、明细 Tab 没生效；账户名带卡号 + 日期时间前缀同行导致单行裁切，看不到完整转入账户；顺带评估「分类并进时间行」是否可行。

**② 范围边界（改什么 / 不改什么）**
改 `AccountLabel.kt`（新增组合函数）、`RecordRowCard` / `RecordListRowCard` 的行结构、第 183 批活跃 delta 与 design、主 spec 同名 Requirement、活文档 §7.174、两个静态脚本；不改明细 Tab 的组件归属与 Paging3 / DayHeader / 筛选 / 批量编辑、两套 DAO 投影、`accountLabel()` 单一真相、金额与方向箭头口径、表结构（DB 17）、备份 / CSV / 快照格式、route 与 4 Tab。

**③ 关键约束**
Compose M3；不做第 168 批 §9 二期迁移；两组件 MUST 共用同一 `accountPairLabel` 出口；账户行 `maxLines = 2` + Ellipsis，`heightIn(min)` 不用固定 `height`、可点区 ≥40dp；活跃 change 的 design / delta / 活文档撞结论 MUST 当场修订 + 加翻转留痕段 + 翻转静态断言，新能力一律用新标题 ADDED（§7.119 / §7.120）；沙盒无 Android SDK，GitHub Actions 是唯一编译检验；推送前回显目标仓库与本地源目录，推完按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha。

**④ 验收标准（可测）**
- 静态断言：两组件都调用 `accountPairLabel(`、时间行与账户行分离（`maxLines = 2` + Ellipsis）、`timeLabel + " · " + account` 与内联 `accountLabel(from) ?: accountLabel(to)` 不得残留、分类不得并进时间行、`secondary` 与金额列 / 箭头 / `heightIn(min = 60.dp)` 保持、`RecordListRow` 与 DAO 投影零改动、第 183 批活跃 delta 与主 spec 有第 184 批翻转留痕、活文档 §7.174 表格已翻转；
- `AccountPairLabelTest` 纯 JVM 单测 ≥5 个 `@Test`，覆盖转账双账户 / 非转账回退 / 缺转入 / 只有转入 / 两侧都无 / 旧库后缀不重复；
- `check_archive_state.py` 登记第 184 批当期、`version_contract.py` 与 `build.gradle.kts` 同为 `0.2.163`；`check_*.py` 全量零失败；双 workflow 静态检查与 Debug / Release lintVital 通过；
- 真机待验项（明细 Tab / 资产页 / 统计独立页 / 账单周期明细页四处转账行都见双账户、长名不裁切、行高密度可接受、分类仍在 secondary、深浅色与旧流程零回归）显式列 `[ ]`，**CI 全绿不得替代真机观感**。

**⑤ 被否决的方案及原因**
二期迁移明细 Tab（风险外溢且违反 §9 前置条件）、分类并进时间行（独立页会挤 + 拆散同组语义 + 转账态 `· 未分类` 占位）、仅放宽 maxLines 不拆结构（折行不可控、未根治）、时间挪金额列（右列已有金额 / 划线原价 / 优惠手续费，更挤）、砍卡号后四位（第 60 批撞名回归）、塞 secondary / 只详情页 —— 逐项原因见上文，完整取舍表见 `design.md`「考虑过的其他方案」。

## 三项拍板（使用者「按推荐来」）

| 维度 | 选择 |
|---|---|
| 1 明细页补齐 | **A（推荐）** 抽共享账户组合函数 + 两组件同步，不做二期迁移 |
| 2 长名布局 | **A（推荐）** 账户独占一行，时间行只承载时间，接受约 16dp 行高 |
| 3 分类归属 | **A（推荐）** 分类留在 secondary 行，不并进时间行 |
| 4 流程归属 | **A** 两项合一个 change `polish-transfer-pair-row-detail-and-layout`（第 184 批）走到底 |

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— 主 spec 的「转账流水行同时显示转出与转入账户」正文**整块修订**（翻转「第三行 maxLines=1 / MUST NOT 新增第四行」，改为时间行与账户行分离）；ADDED 两条新标题「流水行账户信息独占一行并由共享出口给出」「转账行双账户在明细 Tab 与独立页同口径生效」；同步修订第 183 批活跃 delta 同名 Requirement 并留痕；
- `specs/build-and-ci/` —— ADDED「账户行布局与共享组合静态契约及活跃白名单（第 184 批）」，登记 `check_transfer_pair_row.py` / `check_record_list_pages.py` 的翻转、纯 JVM 单测、当期活跃 change、版本与零改表边界。

**是否需要重新安装包**：否（零改表 DB 仍 17，可直接覆盖安装）。

**是否会丢数据**：否（纯呈现层与纯 JVM 组合函数，无任何写库 / 格式 / 迁移改动）。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：
- [x] 不违反项目铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

不新增查询、不新增表 / 索引、不碰 Pager 与 PagingSource，只改行渲染与纯字符串组合；记一笔默认路径、金额与统计口径一字不动，铁律 3「记账不能变慢」不受影响。
