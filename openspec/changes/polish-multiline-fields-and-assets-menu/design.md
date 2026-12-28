# 技术设计：polish-multiline-fields-and-assets-menu（第 200 批 / v0.2.180）

## 1. 现状（核查结论，base `d674c4b`）

| 位置 | 现状 |
|---|---|
| `AssetsScreen.kt:237-247` | 右下 `FloatingActionButton`（`Alignment.BottomEnd`，`containerColor = primaryContainer`，`Icons.Filled.Add` / `contentDescription = "新增账户"`），`onClick` 清 `addError` 并置 `showAdd = true` |
| `AssetsScreen.kt:173-178` | `AssetHeader(state, onToggleArchived, onOpenQuickSort)` 三个参数，无新增回调 |
| `AssetsScreen.kt:316-345` | 身份行 `Box` 里 `MoreVert` + `DropdownMenu` 三项：含已归档 / 记一笔优先排序 › / 隐藏金额（隐藏金额同时写 `prefs.hideAmounts` 与 `AmountMask.hidden`） |
| `AssetsScreen.kt:250-263` | `showAdd` 为 true 时渲染近全屏 `AddAccountDialog`，`onConfirm` 调 `vm.addAccount(...)`，失败写 `addError` |
| `RecordEditorDialog.kt` 描述框 | `FormRow("描述")` 内无边框 `OutlinedTextField`：`singleLine = true`、`bodyMedium`、`borderlessFieldColors()`、`ClearFieldIcon("清空描述")`、`fillMaxWidth().heightIn(min = 40.dp)`、`vm.setDescription(it)` |
| `RecordEditorDialog.kt` `NoteSheet` | `BottomPickerSheet(title = "备注与不计入")` 内 `OutlinedTextField`：`singleLine = true`、`bodyMedium`、`placeholder = "可选"`、`ClearFieldIcon("清空备注")`、`fillMaxWidth().heightIn(min = 40.dp)`；下方 `FormDivider()` +「不计入收支」Switch |
| `RecordEditorDialog.kt` | 全文件 `supportingText` 0 处、`minLines` 0 处、`maxLines` 4 处（都在静态标签/提示文本上）、`singleLine = true` 10 处、`heightIn(min = 40.dp)` 13 处 |
| `RecordEditorViewModel.kt` | `EditorState.note` / `.description` 均为 `String = ""`；`setNote(v)`、`setDescription(v)` 直接 `copy(v)`，无上限；无长度常量 |
| `backup/csv/CsvCodec.kt` | `escape(s)` 遇 `,`、`"`、`\n`、`\r` 用引号包裹并双写引号；`parseRows` 逐字符状态机在 `inQuotes` 时把 `\n`/`\r` 当作字段内容，**引号内换行已支持**；`export()` 已不暴露到 UI，仅模板样本与单测往返 |
| `RecordRowCard.kt:79-85,138-145` | 明细副行 `listOfNotNull(...).joinToString(" · ")` + `maxLines = 1` + `TextOverflow.Ellipsis`，备注在其中 |
| `RecordDetailPage.kt:339-354` | `DetailLine` 的 value `Text` 无 `maxLines`，本来就能换行 |
| 主 spec | 「资产页顶部信息层级（第 110 批）」要求「+ 新增」SHALL 改为右下 FAB；「记一笔输入框紧凑且支持一键清空」锁死三处输入框四条护栏 |
| `check_assets_header_ia.py:70-86` | 正面锁 `FloatingActionButton(` + `Alignment.BottomEnd` + `contentDescription = "新增账户"`，反面锁 `'onAdd' in a`，并锁全局「记一笔」FAB 零回归 |
| `check_record_layout.py` | 读 `RecordEditorDialog.kt`，正面锁 `NoteSheet(` / `ClearFieldIcon(` / `heightIn(min = 40.dp)` 等；对「描述/备注」不做行数断言 |
| 版本 / 留痕 | `defaultVersionName = 0.2.179`、`version_contract.EXPECTED_VERSION = 0.2.179`；最新留痕第 199 批（v0.2.179），活文档最大 §7.199，真机清单最新「第 199 批补充（v0.2.179）」 |

## 2. 方案

### 2.1 资产页：FAB → ⋮ 第 4 项

- 删 `FloatingActionButton` 组件与 `FloatingActionButton` / `Icons.Filled.Add` 的 import（仅在无其他引用时删），保留 `SnackbarHost`。
- `AssetHeader` 增加 `onAddAccount: () -> Unit` 参数；调用点传 `{ addError = null; showAdd = true }`（与 FAB 原 `onClick` 一字不差，含清错误）。
- `DropdownMenu` 首项新增 `DropdownMenuItem(text = { Text("新增账户") }, onClick = { menuExpanded = false; onAddAccount() })`；原有三项顺序、文案、`prefs.hideAmounts` + `AmountMask.hidden` 双写逻辑零改动。
- `AddAccountDialog` 调用链、`vm.addAccount(...)` 签名、`addError` 错误展示零改动。
- 契约脚本 `check_assets_header_ia.py` 翻转：`+ 新增` 文字按钮仍禁止；把「新增 MUST 改右下 FAB」改为「新增 MUST 收进 ⋮（锚点 `"新增账户"` + `onAddAccount`），MUST NOT 出现 `FloatingActionButton(` / `Alignment.BottomEnd` / `contentDescription = "新增账户"`」；`onAdd` 反面断言改为 `onAddAccount` 正面锁；全局「记一笔」FAB 断言保留。

### 2.2 自由文本长度单一真相（纯 JVM）

新增 `core/record/FreeTextLimits.kt`（纯 JVM、零依赖），UI 与 ViewModel 共用：

```
object FreeTextLimits {
    const val NOTE_MAX = 5000
    const val DESCRIPTION_MAX = 200
    fun clamp(text: String, max: Int): String = text.take(max)
    fun counter(length: Int, max: Int): String = "$length/$max"
    fun atLimit(length: Int, max: Int): Boolean = length >= max
}
```

- 口径：`String.length`（Kotlin/Java UTF-16 单元），中文 1、英文 1、emoji 2；计数器、截断、警示色三处同读这一个真相源，MUST NOT 在 UI 里另写 `5000` / `200` 字面量。
- `RecordEditorViewModel.setNote(v)` / `setDescription(v)` 改为 `copy(note = FreeTextLimits.clamp(v, FreeTextLimits.NOTE_MAX))` / `copy(description = FreeTextLimits.clamp(v, FreeTextLimits.DESCRIPTION_MAX))`；`EditorState` 字段与其余 setter 零改动。
- 到上限时 `supportingText` 文本用 `LedgerColors.ExpenseRed` 警示色；不弹 toast、不阻塞输入、不丢已有文本（超出部分被 `take` 截掉，计数器显示 `上限/上限`，使用者能看到「到顶了」）。

### 2.3 两个输入框多行化

两处都保持 `OutlinedTextField`（基于值重载）+ `bodyMedium` + `ClearFieldIcon` + `fillMaxWidth().heightIn(min = 40.dp)` + 无固定 `height`/`contentPadding` 四条护栏：

| 项 | 备注（`NoteSheet`） | 描述（首屏 `FormRow("描述")`） |
|---|---|---|
| `singleLine` | `false`（显式写，便于契约锁） | `false` |
| `minLines` / `maxLines` | `1` / `6` | `1` / `3` |
| `supportingText` | 常显 `FreeTextLimits.counter(state.note.length, NOTE_MAX)`，左侧一句「可换行，详细信息写这里」小字提示 | 常显 `FreeTextLimits.counter(state.description.length, DESCRIPTION_MAX)`，左侧一句「简短总结，详情放备注」 |
| 到上限 | `atLimit` 为真时计数文本用警示色 | 同左 |
| 其余 | `placeholder = "可选"`、`ClearFieldIcon("清空备注")`、`FormDivider` +「不计入收支」Switch 不动 | `borderlessFieldColors()`、`placeholder`、`ClearFieldIcon("清空描述")` 不动 |

- 长文本自动换行由 `singleLine = false` + 默认软换行完成；超过 `maxLines` 后 TextField 内部滚动，MUST NOT 设固定 `height`；`minLines = 1` 保证空态仍是紧凑一行。
- 键盘 `keyboardOptions` 不加 `imeAction` 限制：允许输入法回车换行（多行输入的前提）。
- `supportingText` 是 M3 官方计数位置（supporting text 在左、counter 在右、始终可见），字段间最小 20dp 空间正好容纳它；描述框处于 `FormRow` 内，需真机确认 supportingText 是否把该行从约 44dp 抬到约 60dp 且不挤掉下方 chips / 联想条（见 §5 风险）。

### 2.4 规格与契约同步

- delta `specs/reporting-ui/spec.md`：ADDED「自由文本多行输入的长度上限与计数」；MODIFIED「资产页顶部信息层级（第 110 批）」（写修改后的完整文本，FAB 一句整块替换为 ⋮ 四项）、MODIFIED「记一笔输入框紧凑且支持一键清空」（写修改后的完整文本，保留四条护栏并纳入多行/计数约定）。**MODIFIED MUST 整块替换，不得只在末尾补充说明**（活文档 §7.120 教训）。
- 实现时同步把这两条 Requirement 合并回主 spec（同口径），`check_record_layout.py` 按段切出 `NoteSheet` / 描述框两段做正面锚点（`singleLine = false`、`maxLines = 6` / `3`、`supportingText`、`FreeTextLimits.counter`），并保留原有全部断言；`check_assets_header_ia.py` 按 2.1 翻转。
- **当期活跃白名单**：`check_archive_state.py` 的 `CURRENT_ACTIVE` 是「活跃仅当期」守护，新 change 目录一出现就会被判成「非当期活跃 change 未归档」。按项目惯例，步骤 3 推送 change 文件时同一次提交把 `polish-multiline-fields-and-assets-menu` 登记为「第 200 批当期（资产页新增入口收 ⋮ + 备注/描述多行与计数，零改表）」，注释同步补一行；不提前动脚本、不留到实现批次，保证推送当次 CI 全绿。归档时再按既有做法从白名单移除。
- 版本号：`app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.180`；`.github/workflows/release.yml` 安装提示分支加 `v0.2.180`（零改表、可覆盖 v0.2.179、说明本批两项 UI 变化）。
- 文档：`openspec/project.md` 登记第 200 批；活文档 `docs/页面优化经验与避坑指南.md` 追加 §7.200（FAB 低频入口降级、M3 多行与计数器口径、紧凑护栏如何不破）；`docs/真机验收待确认清单.md` 追加「第 200 批」4 项；`openspec/changes/add-investment-transactions/tasks.md` 追加第 200 批发版留痕（沿用既有惯例）。

### 2.5 验证与发版路径

纯 JVM 单测：`FreeTextLimitsTest.kt`（边界 4999/5000/5001、199/200/201、换行保留、emoji 长度口径、计数文本、atLimit）；`CsvCodecTest.kt` 或 `DescriptionRoundTripTest.kt` 补 1 个「note / description 含 `\n`」的 export→parse 往返用例。之后按既有路径：推送 → `编译与校验` Actions 全绿 → 手动触发 `编译 Release 包` v0.2.180（minify=on、create_release=true、upload_nutstore=true）→ 坚果云 `/my-apps/offline-ledger-releases/` → 回填留痕（commit sha / run id / SHA256 / 数值验证）。

## 3. 考虑过的其他方案

| 方案 | 优点 | 为什么没选 |
|---|---|---|
| FAB 保留，只加 padding / 列表底部留白 | 改动最小、不动 spec | 低频入口仍常驻右下占视觉、仍可能与底栏中央「记一笔」形成两枚 FAB；第 110 批真机待验「FAB 不遮挡列表末行」本来就未勾，使用者已明确「不是频繁操作」，降级到 ⋮ 才对得上语义 |
| 自绘 `BasicTextField + DecorationBox` 做多行 | 能精确控制高度与边框 | 活文档 §3 T3 / §2 已判：要接管边框 / 焦点 / 清空，丢 `placeholder` 与 `trailingIcon`，与四条紧凑护栏冲突，风险不值当 |
| 不设上限、只做多行自动换行 | 改动最少 | 使用者明确问「最大支持多少字符，多行文本是否也提示一下」；M3 要求有长度限制才显示计数器，无上限却显示计数器违背标准，无上限也不给「到顶」反馈 |
| 计数器到 80% / 超限才出现 | 空态更干净 | 使用者选「按推荐来」= M3 常显口径；supporting text / counter「should always be visible」，且常显才能满足「看下标准做法怎么处理」的提示诉求 |
| 把多行文本铺进明细列表副行 | 列表里能直接看全 | 撑乱 32–44dp 行网格、挤压金额列；明细列表 `maxLines = 1` + 省略号是既有口径，详情页 `DetailLine` 已能看全，属范围蔓延 |
| 靠规则覆盖层 / 提示词修 | 零发版成本 | 覆盖层只增词表、改不了 UI 组件与字数口径（活文档既有结论） |
| 描述用 100 / 250 / 与备注同 5000 | 更极简或更宽松 | 描述是明细主标题来源（一句话总结），200 约 200 汉字已留足余量；与备注 5000 拉开 25 倍能保住语义分层「详情放备注」，同 5000 会把描述养成第二个备注 |

## 4. 取舍

- **牺牲**：首屏描述框与备注 sheet 各多约 16–20dp 的 supportingText 高度（M3 规定字段间最小 20dp 正是留给它的）；新增账户从「一眼可见的 FAB」变成「⋮ 里一次额外点击」；5000 字符备注在 CSV / 加密备份里体积变大（自用数据、无第三方托管，可接受）。
- **换取**：列表末行不再被遮挡、右下角不再有第二枚 FAB；长文本可换行可输入换行、字数有明确上限与常显反馈；截断/计数/警示色单一真相；零改表、同签名可直接覆盖安装。

## 5. 风险

| 风险 | 验证方式 |
|---|---|
| `supportingText` 把 `FormRow("描述")` 撑高，挤压键盘上方 chips / 收款方联想条 | 本地静态断言保证无 `height` 固定值；真机清单第 200 批列「首屏描述框多行与 chips 同屏不挤」 |
| 备注 sheet 输入框增长后，「不计入收支」Switch 被键盘或 sheet 挤出可视区 | `BottomPickerSheet` 是 `Column`，`maxLines = 6` 封顶 + 内部滚动；真机列「长备注时开关仍可点」 |
| 契约脚本 `check_assets_header_ia.py` 翻转不彻底，或主 spec 新旧两条并存 | 本地跑 build.yml 全部静态检查；按 commit sha 逐文件比对 blob |
| 存量超长备注（旧版无上限）在新版编辑时被静默截短 | 编辑态完整显示原文、`supportingText` 显示 `上限/上限` 警示色，保存时 `take` 截断且计数器同口径；单测覆盖边界；不猜值、不自动补写 |
| 换行进 CSV / 备份后往返丢字 | `CsvCodec` 引号状态机已支持引号内换行，本批补 1 个往返用例；`escape` 遇 `\n` 自动加引号 |
| CI「静默不跑」或坚果云上传被误读为成功 | 推送后用 API 查该 sha 的 run 结论、坚果云步骤 conclusion 与 metrics 制品 `nsfalse` 佐证 |
| 真机观感（键盘弹起、多行滚动、⋮ 菜单手感）沙盒无法验证 | 真机清单登记 4 项留 `[ ]`，CI 全绿 MUST NOT 替代 |

## 6. 验证口径（做完的判定）

按 `tasks.md` 逐项勾选；本地静态契约全过、纯 JVM 单测与 CSV 往返用例通过；远端 `编译与校验` 与 `编译 Release 包` 两次 success 并给出 commit sha + run id；主 spec 两条 Requirement 与 delta 同口径；真机清单第 200 批 4 项留 `[ ]` 待装包点验。
