# Design：全仓 ModalBottomSheet 跳过半屏态

## 1. 现状核查（已读远端 `323de23` 代码）

| 文件 | 调用 | sheetState |
|---|---|---|
| `ui/components/AccountSelectSheet.kt:176` | `ModalBottomSheet(onDismissRequest, sheetState, containerColor)` | `rememberModalBottomSheetState(skipPartiallyExpanded = true)` ✅ |
| `ui/stats/DrillDownDialog.kt:61` | `ModalBottomSheet(onDismissRequest = onDismiss)` | **未传** ❌ |

全仓 `ModalBottomSheet(` 实际调用点 **2 个**；
`RecordEditorDialog.kt` / `TemplateQuickPick.kt` 只在注释里提到该词，
`count("ModalBottomSheet(") == 0`，静态契约 MUST 按「真实调用」识别，
不能按关键字出现次数误判。

依赖：`androidx.compose:compose-bom:2026.06.00` +
`androidx.compose.material3:material3`（`build.gradle.kts:142/146`），
**无需任何新增库**。`StatsScreen.kt` 无 `BackHandler`。

## 2. 根因

`ModalBottomSheet` 默认 `SheetState` 三态。内容高度 > 半屏时初值为
`PartiallyExpanded`，用户上划到 `Expanded`；Material3 内部 BackHandler
在存在中间态时先 `partialExpand()`（回半屏），第二次 `hide()` 才触发
`onDismissRequest`。所以「上划展开后返回要两次」是框架默认行为，
不是我们写错状态。

第 85 批（`project.md:1630`、`reporting-ui:2487–2547`、
`check_record_layout.py:135`）已完整描述同一根因并给出修法，
但契约的**作用域**被写成「账户选择器」这一条 Requirement，
脚本 `check_record_layout.py` 只读 `AccountSelectSheet.kt`，
`check_stats_merge.py:191` 只断言统计页**有** `ModalBottomSheet` 字样，
`category-stats:1215` 只要求「用 `ModalBottomSheet` 作唯一落点」。
三者都没有覆盖「统计页那个 sheet 的 sheetState」。

**结论：这是契约覆盖面的漏网，不是新 bug，也不是要换组件。**

## 3. 修法（两行，唯一改动点）

```kotlin
// ui/stats/DrillDownDialog.kt
val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState
) { /* 原 Column / LazyColumn / DrillRecordRow 一字不动 */ }
```

- 新增 import `androidx.compose.material3.rememberModalBottomSheetState`
- `onDismiss` 默认值 `vm.closeDrill()` 不变
- 标题行「关闭」`TextButton`（第 69 批）保留，不动
- 点行 `onDismiss(); onEditRecord(id)`（第 125 批）保留，不动
- `StatsScreen.kt` 调用点、`state.drillCategoryId != null` 条件零改动

去掉中间档后：打开即 `Expanded`，列表到顶后下滑直接 `hide()`，
系统返回直接 `hide()`，点 scrim 直接 `hide()` —— 四条路径都是一次。

## 4. 为什么抽成全仓通用契约，而不是给统计页补一句

使用者第 2 项拍板「全仓所有 `ModalBottomSheet` 统一跳过半屏」。
理由与项目「一字段一义 / 单一真相」同构：

- 现有第 85 批 Requirement 标题绑定「账户选择器」，语义上是**局部**的；
  再加一条「统计页也要」会出现两条同义 Requirement 分散两处，
  以后新增第三个 sheet 时没人知道该照哪条
- 静态契约从「读一个固定文件」改成「**遍历全仓调用点**」，
  是结构性防漏：以后谁新加 `ModalBottomSheet(`，CI 立刻拦
- 实现改动仍只有统计页两行；`AccountSelectSheet.kt` 零改动，
  不会动到已经验证过的第 85 批

主 spec 落点：
- `reporting-ui` 新增 `### Requirement: 全仓模态底部弹层 MUST 跳过半屏态`
  （通用，含第 85 批历史留痕与两条 Scenario）
- `category-stats` 第 1215 条 `### Requirement: 分类流水页内底部 sheet 按明细行渲染`
  **MODIFIED**：追加一句「该 `ModalBottomSheet` SHALL 传
  `sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`，
  遵守 reporting-ui 通用契约」—— 不改标题、不删任何既有行
- 两条 Requirement 不重名，不触发 `check_archive_state.py` 重复标题断言

## 5. 静态契约 `check_modal_sheet_dismiss.py`

挂 `.github/workflows/build.yml` 与 `release.yml`（缩进 10 空格，
沿用第 163 批 YAML 缩进教训）。

**正面**
- 遍历 `app/src/main/java/**/*.kt`，按行匹配真实调用
  `^\s*ModalBottomSheet\(`（排除以 `//` / `*` / `/*` 开头的注释行）
- 每个含调用的文件 MUST 同时含 `rememberModalBottomSheetState(`、
  `skipPartiallyExpanded = true`、`sheetState = sheetState`
- 调用点总数 MUST ≥ 2（防有人把整个组件删掉来「过」检查）
- `reporting-ui` 主 spec 含通用 Requirement 标题与
  `系统返回手势 SHALL 直接关闭`；`category-stats` 含 `skipPartiallyExpanded` 口径
- `scripts/version_contract.py` 与 `app/build.gradle.kts` 为 `0.2.141`
- `AppDatabase.version` 保持 16、`Migrations.ALL` 零改动

**反面（主动拦）**
- 任一调用点写成 `ModalBottomSheet(onDismissRequest` 且同文件无 `sheetState =`
  → 报「未跳过半屏态，系统返回会先回半屏」
- 出现 `NestedScrollConnection` / `userScrollEnabled = false` /
  在 sheet 文件里自造 `BackHandler` → 报「MUST NOT 手写手势接管」
- 出现 `BottomSheetScaffold` / 第三方 sheet 坐标 → 报「MUST NOT 换壳」
- `build.gradle.kts` 新增其它 sheet 依赖 → 报「零新增依赖」
- 删掉 `AccountSelectSheet.kt` 的 `skipPartiallyExpanded = true` → 报回归

沿用第 150/152/154/158/161/163/164 批「正反断言 + 改了没改干净」口径。

## 6. 版本与安装口径

- `defaultVersionName` 与 `scripts/version_contract.py` → `0.2.141`
- **零改表**：DB 仍 16、`Migrations.ALL` 保持空、
  `MigrationContractTest.ALL.isEmpty()` 零改动
- 从 `v0.2.140` **可直接覆盖安装**（同签名、数据不丢）
- 从 `v0.2.134`（DB 14）跳装仍开库失败，`release.yml` else 分支
  第 164 批已补的两条提醒自动生效，本批不改模板
- Release body MUST NOT 写成「改表 / 卸载重装」
- 包仍用仓库内 debug 密钥签名，勿对外分发

## 7. 不做的（如实登记）

- 不做半屏预览开关 / 不引入「记住上次展开态」偏好
- 不删第 69 批「关闭」按钮（避免扩范围）
- 不碰 `DrillRow` SQL、`StatsViewModel.openSliceRows`、
  第 161 批收支维度与下钻单类型收口
- 不改 `AccountSelectSheet.kt` 一个字
- 不动 3 个既有活跃 change
- 不自动改主 spec 之外的历史归档 delta（第 85 批归档留痕保持原样）

## 8. 真机验收（留白）

见 `docs/真机验收待确认清单.md` 第 165 批，7 项全部 `[ ]`：
打开即全屏、系统返回 1 次、下滑 1 次、点遮罩 1 次、
点「关闭」按钮 1 次、点行仍打开编辑器、账户选择器零回归。
CI 全绿不替代真机手势与嵌套滚动交接观感。


## 9. 实施期勘误：通用 Requirement 的查找范围

`design.md §5` 原写「`reporting-ui` **主 spec** 含通用 Requirement 标题」。
实现轮核查发现：按 OpenSpec 归档流程，第 165 批 delta 要等真机验证后
「可以归档」才合入主 spec，实现轮直接断言主 spec 会立刻假红。
`check_modal_sheet_dismiss.py` 改为查「主 spec **或** 第 165 批 delta
（活跃 / 归档目录任一）」，`category-stats` 的 `skipPartiallyExpanded`
口径同法。归档轮合入主 spec 后，两条断言依然成立，不需要改脚本。
