# 收款方候选改为最近使用倒序 + 可手工隐藏

**Change ID**：`add-recent-counterparty-candidates`
**批次**：第 175 批
**版本**：计划 `v0.2.154`（实施轮升，四件套轮不动版本号；由 `scripts/version_contract.py` 单一确认真相）
**状态**：四件套待过目。业务代码一行未动；未推远端、未归档、未出包。
**前置**：第 174 批 `add-billing-net-summary`（v0.2.153 已发版）；阶段 7/8 的
`distinctCounterparties()` / `searchCounterparties()` 与第 80 批「收款方联想条」。

## Why

使用者反馈：**记一笔里收款方下面默认出来的「记忆信息」有些是很久之前的、甚至商家都关门了**。

核查结论（不是数据错乱，是设计口径）：

```
空输入「常用」 = recordDao.distinctCounterparties()
  SELECT DISTINCT counterparty FROM records
  WHERE counterparty IS NOT NULL AND counterparty <> ''
  ORDER BY counterparty ASC LIMIT 20        → UI take(QUICK_COUNT=4)
输入联想       = recordDao.searchCounterparties(q)
  SELECT DISTINCT counterparty FROM records
  WHERE ... AND counterparty LIKE '%' || :q || '%'
  ORDER BY counterparty ASC LIMIT 10         → UI take(4)
```

四个「没有」：**没有时间条件**（10 年前与昨天等价）、**没有频次/最近使用排序**、
**没有淘汰/归档/停用概念**（`records.counterparty` 是自由文本、不建对方管理页）、
**没有账户/类型范围**。第 60 批撤掉过「30 天频次排序」，但那是账户 quickOrder 的改动；
`_counterparties` 名字叫「常用」，实际是名称字母序前 20，名不副实。
`CounterpartyNormalizer` 与「收款方清理」页都不提供删除/停用某个商家。

使用者「按推荐来」= 采用推荐口径：

- **按最近一次使用时间倒序**（`GROUP BY counterparty ORDER BY MAX(timestamp) DESC`）
- **可手工隐藏**：长按候选「不再推荐」，名单存 `LedgerPrefs`，可在同一对话框恢复
- **不做时间窗**（会让「偶尔一年去一次的店」也消失）

## 对齐结论（阶段 0，使用者 2026-12-17「按推荐来」确认）

| # | 项 | 结论 |
|---|---|---|
| ① | 要解决什么 | 默认候选里混进多年不用 / 已关门的商家，记一笔时容易误选 |
| ② | 改什么 / 不改什么 | 见下「范围」两节 |
| ③ | 关键约束 | 三条铁律；联想 MUST 保持本地 SQL 聚合、零 `INTERNET`、零新增依赖/权限/表；MUST NOT 因「商家关门」删改历史流水；隐藏名单 MUST 只存 SharedPreferences 不进 Room / 备份 DTO / CSV / Migration；改 UI 前必读活文档；改完同步 spec 与静态契约；沙盒无 Android SDK，走 GitHub + Actions |
| ④ | 验收标准 | 见下「验收标准」 |
| ⑤ | 被否决的方案及原因 | 结论：名称字母序（现状）、时间窗淘汰、删历史流水或建对方管理页、把候选写进 Room 新表、复活第 60 批已撤的隐式频次口径，均被否决；逐条理由见 `design.md` §9 |

### 范围：改什么

- `RecordDao.distinctCounterparties()` / `searchCounterparties(q)`：
  改 `GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC`，
  保留 `LIMIT 20` / `LIMIT 10` 与 `LIKE` 模糊匹配；**不新增 DAO 方法**。
- 新增纯 JVM `core/CounterpartyCandidates.kt`：`applyHidden(items, hidden)` 保序过滤，
  唯一过滤出口，供 ViewModel 对「常用」与「联想」两条流共用。
- `LedgerPrefs` 增带 `hiddenCounterparties: Set<String>`（`getStringSet` + copy 后写入），
  只存 SharedPreferences；不进 Room、不进备份 DTO、不触发 Migration、不改账本。
- `RecordEditorViewModel` 增带 `_hiddenCounterparties` StateFlow 与
  `hideCounterparty()` / `unhideCounterparty()`；`load()` 与 `setCounterparty()`
  的两个候选结果都经 `CounterpartyCandidates.applyHidden` 过滤；
  保存新流水成功后刷新常用列表，让新对方立即进入前列。
- `RecordEditorDialog` 的 `CounterpartySuggestionRow`：每个候选项
  `combinedClickable`（点击填入 / 长按弹「不再推荐」对话框），
  对话框内同时列出已隐藏名单可点恢复；候选条 40dp 内联形态、聚焦/有内容才出现、
  `QUICK_COUNT = 4` 全部不变。
- 新增纯 JVM 单测 `CounterpartyCandidatesTest` 与静态契约
  `scripts/check_recent_counterparties.py`，挂 `build.yml` / `release.yml`；
  `check_archive_state.py` 白名单登记第 175 批当期。
- **MODIFIED** 同步 `reporting-ui`「记一笔提供收款方与常用收款方补全」、
  `privacy-security`「交易对方字段不扩大数据外泄面」两条既有 Requirement；
  `build-and-ci` 新增一条 Requirement。
- 回填活文档 §7.166、`openspec/project.md`、`docs/真机验收待确认清单.md`。
- 版本 `v0.2.154`（实施轮），零改表（DB 17），从 `v0.2.153` 可直接覆盖安装。

### 范围：不改什么（硬边界）

- **不改 `records.counterparty` 自由文本语义**、不删/不改任何历史流水、
  不建对方管理页、不引入对方归档/停用状态、不做时间窗淘汰。
- 不改 `CounterpartyNormalizer` 别名归一化、`counterparty_aliases` 表、
  「收款方清理」一次性刷标准全称、收款方补全与分类推断
  （`inferCategoryId` / `recentCategoryRows` 的 `ORDER BY timestamp DESC LIMIT 8` 是另一套机制）。
- 不改明细筛选面板 `allCounterparties()` / `observeAllCounterparties()` 的全量口径、
  第 118 批持续观察、`bulk-edit` 的备注/描述/对方联想。
- 不改收款方联想条的位置（输入框正下方 40dp）、互斥替换、聚焦/有内容才出现、
  `QUICK_COUNT = 4`、`AccountQuickCandidates.promoteText` 编辑态置顶、
  转账态隐藏对方行。
- 不改统计口径、余额算法、DB 17 / `Migrations.ALL`、加密备份信封、
  `CsvCodec` 16 列、全量 CSV 包 8 表、第 173 批核对 CSV、24 期卡片/诊断卡、
  4 Tab 骨架与路由；零新增 Gradle 依赖、零新增权限、零 `INTERNET`。
- **不**把隐藏名单写进 Room / 备份 DTO / CSV / 导出结构；
  **不**自动隐藏「N 个月没用」的对方（时间窗被否决）。

## 验收标准（可测）

- **GIVEN** 账本里 A 是三年前最后一笔、B 是昨天最后一笔，
  **WHEN** 点收款方输入框（空输入），
  **THEN** 常用候选 B 在 A 之前；DAO 按 `MAX(timestamp) DESC` 排序，
  名称升序仅作同刻兜底。
- **GIVEN** 输入「盒」，**WHEN** 联想出现，
  **THEN** 匹配项同样按最近使用倒序，仍走本地 `LIKE` 模糊匹配、零网络。
- **GIVEN** 长按某个候选并确认「不再推荐」，
  **WHEN** 回到记一笔，
  **THEN** 该名字不再出现在常用与联想条，但历史流水一字不动、
  仍可手动完整输入该名字并正常保存；再次打开对话框可点该名字恢复。
- **GIVEN** 隐藏名单，**WHEN** 导出加密备份 / 全量 CSV 包 / 核对 CSV，
  **THEN** 结构零变化、隐藏名单不出现在任何导出文件里；换设备 = 名单不迁移、重新设置即可。
- **GIVEN** 刚保存一笔带新对方的流水，**WHEN** 再次打开记一笔，
  **THEN** 该对方进入常用前列（按最近使用）。
- **GIVEN** `CounterpartyCandidatesTest`，**WHEN** 跑纯 JVM 单测，
  **THEN** 保序过滤、隐藏/恢复、空名单、空白与大小写边界全部通过。
- **GIVEN** 24 期卡片、诊断卡、既有导出、旧备份 / 全量 CSV 往返，
  **WHEN** 装新包，**THEN** 零回归；从 `v0.2.153` 可直接覆盖安装。
- **GIVEN** 真机 360dp 窄屏，**WHEN** 长按候选，
  **THEN** 点击填入与长按隐藏不互相误触（此项真机留白，CI 全绿不替代真机观感）。

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— MODIFIED「记一笔提供收款方与常用收款方补全」
- `specs/privacy-security/` —— MODIFIED「交易对方字段不扩大数据外泄面」
- `specs/build-and-ci/` —— ADDED 新静态契约与单测 Requirement

**触及的文档**：`docs/页面优化经验与避坑指南.md`、`openspec/project.md`、
`scripts/check_archive_state.py`、`docs/真机验收待确认清单.md`。

**是否需要重新安装包**：否（零改表、同签名，直接覆盖安装）。
**是否会丢数据**：否。
**行为变化**：收款方候选排序与可隐藏性改变；账本金额真相源零改动。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：

- [x] 不违反三条铁律（数据是你的 / 账要算得准 / 记账不能变慢）
- [x] 不涉及「已确认不做」清单中的功能
- [x] 无冲突

**补充说明**：隐藏名单只存本机 SharedPreferences、联想仍为本地 SQL 聚合、零上传，
符合「数据是你的」；不动任何金额与流水、不产生第二套账本真相源，符合「账要算得准」；
`GROUP BY + MAX` 一次表扫描 + 排序，不增加记账摩擦、不新增依赖，符合「记账不能变慢」。
