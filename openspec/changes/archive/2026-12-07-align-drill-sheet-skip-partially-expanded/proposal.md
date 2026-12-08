# 对齐统计页下钻弹层：全仓 ModalBottomSheet 跳过半屏态

**Change ID**：`align-drill-sheet-skip-partially-expanded`
**批次**：第 165 批
**版本**：计划 `v0.2.141`，零改表（DB 16）
**前置**：第 163 / 164 批已于本轮归档；第 85 批（v0.2.64）已归档

## Why

使用者真机反馈：统计页分类 TOP / 扇区下钻弹出的流水弹层，
**上划展开后用系统返回手势只退回半屏，要再按一次才关闭**。

核查 `ui/stats/DrillDownDialog.kt` 第 61 行：

```kotlin
ModalBottomSheet(onDismissRequest = onDismiss) { ... }   // 未传 sheetState
```

壳是官方 `androidx.compose.material3.ModalBottomSheet`（项目已在用，
Compose BOM 2026.06.00），**不是自造组件**，也不需要引入任何实现库。
`ModalBottomSheet` 默认三态 `Hidden / PartiallyExpanded / Expanded`，
内容超过半屏时先停 `PartiallyExpanded`；展开后系统返回先 `partialExpand()`，
第二次才 `hide()`。`StatsScreen.kt` 里 `BackHandler` 出现 0 次，无人接管。

**同一组件、同一 bug，本仓库修过一次**：第 85 批（v0.2.64）给
`AccountSelectSheet.kt` 加了
`rememberModalBottomSheetState(skipPartiallyExpanded = true)`，
并把「系统返回手势 SHALL 直接关闭弹层，MUST NOT 回到半屏态」写进
`reporting-ui` 主 spec 第 2487–2547 行、两个 Scenario 与
`check_record_layout.py`。但那条 Requirement 标题是
「**账户选择器**采用原生底部弹层与单枚图标轮换」，脚本只读
`AccountSelectSheet.kt`；`check_stats_merge.py` 只断言统计页
「有 `ModalBottomSheet` 字样」，`category-stats` 第 1215 行只要求
「用 `ModalBottomSheet` 作唯一落点」。**全仓仅 2 个 `ModalBottomSheet(`
调用点，另一处已修，统计页是唯一漏网的。**

## 五项对齐结论

① **要解决什么**：统计页下钻弹层一次返回即关闭；并把修法从「某个选择器」
升格为「全仓模态 sheet 通用契约」，防止第三个调用点再漏。

② **改什么 / 不改什么**
- **改**：`StatsDrillSheet` 传
  `sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`；
  `reporting-ui` 主 spec 新增全仓通用 Requirement；
  `category-stats` 第 1215 条 MODIFIED 补「MUST 跳过半屏态」；
  新增 `scripts/check_modal_sheet_dismiss.py` 挂双 workflow，
  **遍历全仓所有 `ModalBottomSheet(` 调用点**逐个断言；版本 `0.2.141`。
- **不改**：`AccountSelectSheet.kt`（第 85 批已正确，零改动）、
  `StatsScreen.kt` 调用点与 `state.drillCategoryId != null` 显示条件、
  第 69 批自带的「关闭」`TextButton`、`DrillRecordRow` 与 `DrillRow` 查询、
  第 125 批「点行 → 关 sheet → 打开编辑器」、第 161 批收支维度切换与下钻收口、
  统计口径 / 6 条聚合 SQL / `SettlementNet` / `CostNet`、4 Tab、
  表结构（DB 16）、备份 DTO 与全量 CSV、3 个既有活跃 change、
  零新增依赖 / 权限 / drawable / INTERNET。

③ **关键约束**：`ModalBottomSheet` 来自已在用的
`androidx.compose.material3:material3`，MUST NOT 引入第三方 sheet 库；
MUST NOT 自造 `BackHandler`（只修返回、下滑仍回半屏，且会与 scrim /
`LazyColumn` 嵌套滚动抢事件，§7.7 记过坑）；
MUST NOT 手写 `NestedScrollConnection`、MUST NOT 给 `LazyColumn` 设
`userScrollEnabled = false`（第 85 批已明令禁止）；
MUST NOT 换 `BottomSheetScaffold`（持久非模态，会动统计页整体布局）；
零改表 → 从 `v0.2.140` 可直接覆盖安装。

④ **验收（可测）**：统计页点扇区 / 图例 / 分类 TOP 打开下钻 →
弹层**打开即接近全屏、无半屏停留**；系统返回手势 **1 次**关闭、
下滑 **1 次**关闭、点遮罩 **1 次**关闭；点「关闭」按钮仍 1 次关闭；
点某行仍关 sheet 并打开单条编辑器；支出 / 收入维度、大类 / 小类下钻、
换月份 / 币种后行为一致；账户选择器（第 85 批）零回归；
静态契约对「任一 `ModalBottomSheet(` 调用点未传 `sheetState`」报错；
本地全量 `check_*.py` 零失败、push CI 与 release 全绿；
旧备份 / CSV 往返零回归、覆盖安装冷启动正常。

⑤ **被否决方案**
- 只给 `category-stats` 那条 Requirement 补一句「统计页也跳过半屏」
  → 局部补丁，第三个 sheet 仍会漏，不解决「定义清晰」；
  使用者第 2 项明确选全仓通用契约
- 自造 `BackHandler` 抢返回 → 三条关闭路径只修一条，下滑仍回半屏，
  且与 scrim / 嵌套滚动抢事件
- `BottomSheetScaffold` → 持久型非模态，需重排统计页布局，
  且我们要的是「点开看一眼就走」的临时弹层
- 引第三方 bottom-sheet 库 → 官方组件已在用、已够用，撞「零新增依赖」
- 保留半屏态、只把「第二次返回」改成自动关 → 等于在框架状态机上打补丁，
  语义更糊

## 可测验收清单

见 `tasks.md §1–§7` 与 `docs/真机验收待确认清单.md` 第 165 批（本批留白）。

## 限制与风险

- **行为变化**：打开即接近全屏，「上划展开」这一步消失，不再有半屏预览
  （能看到后面的环形图）。第 85 批在账户选择器上已接受同样代价
- 真机上返回手势、下滑手势、嵌套滚动到顶后的交接、深色模式观感，
  沙盒验不了，必须装到手机看
- 从 `v0.2.134`（DB 14）跳装 `v0.2.141` 仍会开库失败，
  Release body 沿用既有提醒
