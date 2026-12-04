# Tasks：分类全量选择器与一级直记（第 52 批）

> 状态：代码与文档全部完成；真机验收（§5）待使用者实测。

## 1. 纯 JVM 出口与单测

- [x] 1.1 新增 `core/CategoryQuickCandidates.kt`（visibleRoots / visibleChildren / pickerGroups / searchHits / rootIdOf / labelOf）
- [x] 1.2 新增 `CategoryQuickCandidatesTest` 7 个用例（启用过滤、停用选中兜底、分组含停用不含归档、搜索全名、类型隔离）
- [x] 1.3 Python 复刻逻辑逐条核对断言自洽

## 2. ViewModel

- [x] 2.1 `load()` 数据源改全量 `categoryDao.all()`
- [x] 2.2 默认一级与 `setType()` 重置补 `enabled && !isArchived`
- [x] 2.3 新增 `selectRoot(rootId)`：点一级即按一级记、再点同一级收起二级栏
- [x] 2.4 删死代码 `setExpandedRoot`；`selectCategory` 保留给二级 / 全量选择器

## 3. 记一笔 UI

- [x] 3.1 `FormRow("分类", onRowClick=…)` 整行 › 入口，与「账户 ›」同构
- [x] 3.2 `CategoryStrip` 改吃 helper：快捷栏只列启用 + 当前选中兜底；一级选中态加底色
- [x] 3.3 删「就按xx记」TextButton 与 `onKeepRoot` 参数；二级 chips 改 `FilterChip` + `WrapRow`
- [x] 3.4 新增 `AllCategoriesDialog`：分组 WrapRow chips + 搜索、点选即关闭、460dp 上限滚动、停用角标、不用下拉框
- [x] 3.5 不新增依赖、不动首屏其它行

## 4. 筛选面板同步（按使用者确认）

- [x] 4.1 `rootOptions` / `childOptions` / `categoryOptions` 去掉 `enabled` 过滤，保留 `!isArchived`
- [x] 4.2 新增 `categoryOptionLabel` 统一「（停用）」角标，保留 `CategoryDisplay.resolve` 全名

## 5. 规格与文档

- [x] 5.1 `category-stats`：MODIFIED「启用开关」语义 + 新增「停用仍可选」Requirement 与 2 个 Scenario
- [x] 5.2 `reporting-ui`：MODIFIED 两级快选 / 模板条款 / 紧凑布局 / 类型过滤，新增「全量选择器」Requirement 与 3 个 Scenario
- [x] 5.3 四件套 `openspec/changes/record-category-picker-and-root-select/`
- [x] 5.4 `project.md` 第 52 批、活文档 §7.34
- [x] 5.5 `defaultVersionName` → `0.2.35`（核实未占用）

## 6. 构建

- [x] 6.1 本地六静态检查 + Kotlin 括号 + 死代码残留检查
- [x] 6.2 推送（单次 commit，parent 保持远端 main HEAD）并按新 sha 逐文件校验
- [x] 6.3 push CI 六静态检查 / 单测 / debug / lintVital 全绿（仅 artifact 上传因配额失败，见回填）
- [x] 6.4 出 R8 正式包 v0.2.35（打 tag + 坚果云 + Release 附件）
- [x] 6.5 回填实测编号

## 7. 真机验收（沙盒不能验，CI 全绿不得替代）

- [x] 7.1 记一笔默认快捷栏只出现 7 个启用一级，无「更多分类」chip
- [x] 7.2 点「分类 ›」，分组 chips 与搜索框可见；小屏不撑破、可滚动
- [x] 7.3 搜「话费」可见「居住 / 话费（停用）」，点选即关闭并回填，快捷栏临时显示「居住」+ 选中 chip
- [x] 7.4 停用一级（学习娱乐 / 宠物 / 人情社交）整组可见可选；归档项不在选择器里
- [x] 7.5 点一级直接保存 → `categoryId == rootCategoryId == 一级`，界面无「就按xx记」
- [x] 7.6 选二级后再点同一级 → 回到一级且二级栏收起
- [x] 7.7 一级选中态底色明显可辨
- [x] 7.8 编辑一条引用停用分类的历史流水：快捷栏有选中态、保存成功、历史归属不变
- [x] 7.9 筛选面板「分类」弹层能搜到并选中停用项，chip 显示「（停用）」角标，统计结果正确
- [x] 7.10 收支类型切换后默认一级仍是启用支出 / 收入项，不落到停用扩展项

## 实测回填

代码 `014f9da96bad` / push CI `45125148563`（代码门禁全绿，artifact 上传因配额失败）/ release `45125186214` success（tag `v0.2.35`，坚果云 + Release 附件 success）/ 附件 `offline-ledger-v0.2.35-release-014f9da9.apk` 3,039,702 B。详见 `openspec/project.md` 第 52 批实测。


## 8. 第 122 批：真机验收项按新 UI 重写（§7 作废）

> §7.1–7.10 基于「记一笔首屏常驻分类快捷栏」，第 122 批已翻转（见 design §8），
> 以下为替代项，原 10 条 MUST NOT 再作为验收依据。

- [x] 8.1 卸载重装后记一笔首屏无「分类」表单行、无横向快捷栏
- [x] 8.2 第 1 行「分类」chip 点开全量选择器，选一级即回填并关闭
- [x] 8.3 停用 / 归档语义零回归：全量选择器与筛选面板可选停用项、带角标；
      归档项不进选择器；编辑引用停用分类的历史流水保存成功、归属不变
- [x] 8.4 点一级直接保存 → `categoryId == rootCategoryId == 一级`，
      界面无「就按xx记」；选二级保存 → `categoryId` 为二级、`rootCategoryId` 为父
- [x] 8.5 收支类型切换后默认分类仍是启用且类型一致的项
- [x] 8.6 搜索跨组平铺、二级 label 为裸名；筛选 chip 回填为「一级 / 二级」全名
- [x] 8.7 两行 chips 在 360dp 窄屏不截字，数字键盘与保存按钮仍在屏内
- [x] 8.8 转账态无分类 chip / 账户 chip；编辑态无模板 chip
- [x] 8.9 选择器「全部一级」16 格浅底加粗；选中某组仅第一格浅底
- [x] 8.10 分类管理页 / 分类选择页 / 排序页三处网格视觉零回归


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **20 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
