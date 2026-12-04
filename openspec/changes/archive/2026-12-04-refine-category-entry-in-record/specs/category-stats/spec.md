# Delta for category-stats（第 122 批，仅本 change 承接部分）

## ADDED Requirements

### Requirement: 分类入口降级为键盘上方 chip 且 chips 固定两行

「记一笔」MUST NOT 再在滚动表单区渲染「分类」表单行与横向 `CategoryStrip` 快捷栏
（第 52 批决策在本批显式翻转：自动记账与 `CategoryInference.pick()` 已把分类预填）。
分类 SHALL 作为键盘上方**第 1 行 chip** 的入口，点开既有 `AllCategoriesDialog`，
选中立即回填并关闭；转账态 MUST NOT 出现分类 chip。
chips SHALL 为**固定两行**：第 1 行 账户 / 分类 / 备注，
第 2 行 优惠 / 分期 / 标签 / 模板；每枚 SHALL 仍 >=40dp 点击区。
分类 chip 的标识 SHALL 沿用中性圆 + 中文首字，MUST NOT 用彩色 Tabler。
`CategoryQuickCandidates` 与 ViewModel 的 `selectRoot` / `selectCategory` SHALL 保留。

#### Scenario: 分类未预填时仍能两步内完成

- **GIVEN** 记一笔默认支出态、分类未被历史推断预填
- **WHEN** 点「分类」chip → 选一级 → 输入金额 → 保存
- **THEN** 完成记账且点选次数不超过改造前
- **AND** 首屏不再出现「分类」表单行与横向快捷栏

### Requirement: 分类选择器里一级分类用浅底加粗区分

`CategorySelectDialog` 右侧网格中，一级分类 SHALL 用**极浅底色 + 名称 SemiBold/主色**
与二级区分；MUST NOT 用整圈边框、MUST NOT 用角标（`TopEnd` 已被停用红点占用）、
MUST NOT 拼父级前缀（第 57 批 Q3A 裸名口径）。
实现 SHALL 由 `CategoryTile.isRoot` 默认 `false` 的可选标志承载，
只有 `CategorySelectSheet.tileOf()` 传 `c.level == 0`；
`CategoryIconGrid` 的其余 3 个调用点 SHALL 因默认值零回归。
搜索结果一级 / 二级混排时 SHALL 同样生效。

#### Scenario: 选中某组

- **GIVEN** 左侧选中「养车」
- **WHEN** 查看右侧网格
- **THEN** 第一格「养车」浅底加粗，其后 10 个二级为常规样式
- **AND** 页面给出「浅底为一级」的一次性说明

**理由**：右侧在「全部一级」与「选中某组」两种状态下都会出现一级，
`CategoryTile` 原本没有 level 字段；用最轻的视觉权重分层，
不动共享网格的默认行为。
