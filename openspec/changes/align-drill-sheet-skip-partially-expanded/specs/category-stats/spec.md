## MODIFIED Requirements

### Requirement: 分类流水页内底部 sheet 按明细行渲染

统计页 SHALL 提供 `StatsDrillSheet`（`ModalBottomSheet`，
`@OptIn(ExperimentalMaterial3Api::class)`）作为分类下钻的**唯一**落点，
MUST NOT 使用居中 `AlertDialog` / `Dialog`、MUST NOT 跳明细 Tab。
**第 165 批补充**：该 `ModalBottomSheet` SHALL 传
`sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`，
遵守 `reporting-ui`「全仓模态底部弹层 MUST 跳过半屏态」通用契约；
打开 SHALL 直接全展开，系统返回 / 下滑 / 点遮罩 SHALL 各自一次关闭，
MUST NOT 出现「上划展开后返回先退回半屏、要两次操作」。
MUST NOT 为此自造 `BackHandler` 或 `NestedScrollConnection`。

sheet 标题 SHALL 为「{分类名} · 流水」，副标题 SHALL 写「最多 100 条，按日期倒序」。
`LazyColumn` 每行 SHALL 逐项对齐明细页 `RecordRowCard`：
30dp 方向箭头圆（← / → / ⇄ / ↩）、
描述 → 收款方 → 分类的主标题回退链、
「分类 · 收款方 · 备注」副行、
经 `accountLabel` 组合的带卡号账户名、
红 / 绿金额与 `signedAmount`、划线原价与蓝 / 灰「优惠 / 手续费」标签、
`MonthRange.dateLabel` 日期；
行高 SHALL ≥60dp，MUST NOT 用卡片堆叠与阴影。
数据 SHALL 来自扩展后的 `DrillRow` 投影（一次 LEFT JOIN categories + accounts），
`StatsViewModel.openSliceRows(categoryId, isRoot, displayName)` SHALL
按口径选 `drillDownRowsForCurrency` / `drillDownRowsForRootCurrency`，
两者 SHALL 带 `LIMIT 100` 与 `excludeFromStats = 0` 唯一口径。
`drillCategoryId != null` SHALL 为 sheet 唯一显示条件；
每行 SHALL 可点 → 关 sheet → `openEditor(recordId)`（第 125 批），
第 161 批「按维度只查对应 `type`」SHALL 保持不变。

**理由**：第 69 批只要求「用 `ModalBottomSheet` 作唯一落点」，
没约束 `sheetState`；第 85 批已证明默认三态会让系统返回先回半屏，
但那条 Requirement 作用域是账户选择器，统计页漏网。
本条 MODIFIED 只补一句遵守通用契约，不改标题、不删任何既有行，
避免同义 Requirement 分散两处。

#### Scenario: 下钻弹层一次返回即关

- **GIVEN** 从分类占比卡扇区下钻，弹层已打开且内容可滚动
- **WHEN** 用系统返回手势
- **THEN** 弹层一次关闭，`drillCategoryId` 复位，
      MUST NOT 先退回半屏
- **AND** 第 161 批收支维度、大类 / 小类下钻、点行编辑全部零回归

---
