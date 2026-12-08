## ADDED Requirements

### Requirement: 全仓模态底部弹层 MUST 跳过半屏态

全仓所有以 `androidx.compose.material3.ModalBottomSheet` 为壳的**模态**
弹层 SHALL 显式传
`sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`，
MUST NOT 使用默认三态 `Hidden / PartiallyExpanded / Expanded`。
打开 SHALL 直接进入 `Expanded`（接近全屏），MUST NOT 停在半屏预览态。
系统返回键 / 侧滑返回手势 SHALL **一次**触发 `onDismissRequest` 并关闭弹层，
MUST NOT 先退回 `PartiallyExpanded` 再要求第二次返回；
下滑弹层、点遮罩（scrim）SHALL 同样一次关闭。

统计页分类下钻 `StatsDrillSheet`（`ui/stats/DrillDownDialog.kt`）SHALL
遵守本通用契约；`AccountSelectDialog`（`ui/components/AccountSelectSheet.kt`）
自第 85 批起已遵守，本批 MUST 保持零改动。

MUST NOT 自造 `BackHandler` 接管返回（只修一条路径，下滑仍回半屏，
且会与 scrim / 内部 `LazyColumn` 嵌套滚动抢事件，§7.7）；
MUST NOT 手写 `NestedScrollConnection`；
MUST NOT 给 `LazyColumn` 设 `userScrollEnabled = false`；
MUST NOT 改用 `BottomSheetScaffold`（持久非模态，会重排统计页布局）；
MUST NOT 引入第三方 bottom-sheet 实现库。
`ModalBottomSheet` SHALL 继续来自已在用的
`androidx.compose.material3:material3`（Compose BOM 2026.06.00），
零新增依赖 / 零新增权限 / 零新增 drawable / 零 `INTERNET`。

**理由**：第 85 批（v0.2.64）已修过账户选择器的同一 bug，但契约写成
「**账户选择器**采用原生底部弹层与单枚图标轮换」这一条局部 Requirement，
静态脚本也只读 `AccountSelectSheet.kt`，导致统计页
`StatsDrillSheet` 成为全仓 2 个调用点里唯一漏网的：默认三态下
展开后系统返回先 `partialExpand()` 回半屏，第二次才 `hide()`。
把口径升格为「全仓模态 sheet 通用契约 + 遍历式静态断言」，
以后新增第三个调用点 CI 立刻拦，符合「定义清晰、单一真相」。

#### Scenario: 统计页系统返回一次关闭

- **GIVEN** 统计页点环形图扇区 / 图例 / 分类 TOP 打开下钻弹层，
      内容多到可滚动
- **WHEN** 做系统返回键或侧滑返回手势
- **THEN** 弹层**一次**关闭并回到统计页，MUST NOT 停在半屏态，
      MUST NOT 要求第二次返回
- **AND** 下滑弹层、点上方遮罩、点「关闭」按钮同样各自一次关闭

#### Scenario: 打开即全展开且点行仍走编辑路径

- **GIVEN** 打开任一分类下钻弹层
- **WHEN** 查看弹层初始高度
- **THEN** 直接 `Expanded`（接近全屏），无 `PartiallyExpanded` 停留，
      「上划展开」这一步不再存在
- **WHEN** 点其中一行
- **THEN** 关闭 sheet 并打开该条流水编辑器（第 125 批），
      MUST NOT 跳明细 Tab、MUST NOT 注入 `DetailViewModel`

#### Scenario: 全仓调用点逐个受契约约束

- **GIVEN** 全仓 `app/src/main/java/**/*.kt`
- **WHEN** 跑 `scripts/check_modal_sheet_dismiss.py`
- **THEN** 每个真实 `ModalBottomSheet(` 调用点所在文件都含
      `rememberModalBottomSheetState(` / `skipPartiallyExpanded = true` /
      `sheetState = sheetState`
- **WHEN** 有人新加一个未传 `sheetState` 的调用点
- **THEN** 静态契约返回非 0 并指出文件路径

---
