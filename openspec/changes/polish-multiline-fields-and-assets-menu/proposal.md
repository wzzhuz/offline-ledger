# 提案：资产页新增入口收进 ⋮ + 备注/描述多行输入与字符计数

- 状态：阶段 0 已完成、步骤 1 判定「需要建 change」并经使用者确认（2026-12-28），本文件为步骤 2 四件套之一，写完暂停等使用者确认。
- 目标版本：`0.2.180`（远端当前 `0.2.179`，第 199 批补充留痕）；批次：第 200 批。
- base 为远端 `d674c4b`（v0.2.179，`tools(bank-statement)` 提交）；本地工作副本已重新克隆同步到该 sha。
- 一个 change 收口两条同类「输入/入口形态」打磨，均属改变系统行为，按流程不按修 bug 处理。

## 触发（使用者反馈，2026-12-28）

两条原文要点：

1. 「账户页新建账户右下角新建账户按钮会挡住显示，新建账户不是频繁操作，挪到右上角三个点的菜单里面？」
2. 「记一笔或者编辑里面的『备注』要输入的文本通常比较长，看下是否改成支持多行输入的文本框，然后如果没有输入换行文本比较长自动换行显示。另外最大支持多少字符，多行文本是否也提示一下，看下标准做法是怎么处理的」

追问后的拍板（原话要点）：

- 「如果写备注一般要记录详细的信息，250 太短了，先设置 5000 吧」
- 「按推荐来了」（计数器按 M3 标准常显 `n/上限`）
- 「描述也改成多行显示，方便编辑。长度可以短一点，长度看下多少合适。描述一般是简短的总结性信息，如果要记录更详细信息，就放到备注里了」→ 采纳推荐 **200** 字符。

## 为什么改

**问题 1（遮挡）**：第 110 批把「+ 新增」改成右下 FAB 后，活文档第 110 批真机待验清单里就留了「底部 FAB 不遮挡列表末行」这一项；使用者装机后确认 FAB 挡住账户列表末行。新增账户属低频操作（一年可能只几次），不该常驻屏幕右下角占空间，也不该与底栏中央「记一笔」FAB 形成两枚悬浮按钮。

**问题 2（单行）**：记一笔与编辑共用 `RecordEditorDialog`；备注输入在「备注」chip →「备注与不计入」底部 sheet 里，首屏「描述」为无边框紧凑输入框，两者都是 `singleLine = true`：长文本只能横向滚动、不能自动换行、不能输入换行；全链路（ViewModel → Room `TEXT` → CSV / 备份）也没有显式长度上限，使用者不知道「最多能写多少」，M3 要求「有长度限制时才显示计数器」，现状是既无上限也无提示。

**核查结论**：Material Design 3 明确「Single-line text scrolls horizontally… Don't use when a long response is needed」「Multi-line text grows vertically as text is entered」；「Use character or word counters when text fields have length limits」，supporting text 在左、counter 在右且始终可见，字段间最小 20dp 正是给 supporting text / 错误文案留的位置。Compose 基于值的 `OutlinedTextField`（本项目形态）用 `singleLine` / `minLines` / `maxLines` / `supportingText` 即可，无需升级到实验性 `TextFieldState` API。

## 做什么

1. 资产页删掉右下 `FloatingActionButton`，把「新增账户」作为第 4 项收进右上角 ⋮ 菜单；`AssetHeader` 回收 `onAddAccount` 回调，点击仍打开同一个近全屏 `AddAccountDialog`，新增账户能力零损失。
2. 建立自由文本长度单一真相：备注 **5000**、描述 **200**（`String.length`，UTF-16 单元口径），纯 JVM 常量 + 截断函数 + 计数文本，由 ViewModel 与 UI 共用。
3. 备注 sheet 输入框与首屏描述框改多行：`singleLine = false`、`minLines = 1`、`maxLines`（备注 6 / 描述 3），长文本自动换行、可输入换行，超出可见行数内部滚动；`supportingText` 常显 `n/上限`，到上限用警示色，不弹 toast、不猜值。
4. 同步主 spec 两条 Requirement（第 110 批资产页顶部信息层级、记一笔输入框紧凑且支持一键清空）、`check_assets_header_ia.py` 与 `check_record_layout.py` 契约断言、版本契约与 release body、活文档 / 真机清单 / 留痕。
5. 补纯 JVM 单测（上限与计数边界、换行保留）与含换行备注/描述的 CSV 往返用例；按项目惯例出包 v0.2.180 并推坚果云。

## 不做什么

- 不动 `CsvCodec`：`escape()` 与逐字符状态机 `parseRows()` 已正确处理引号内逗号、双引号与换行（只补验证用例，不改实现）。
- 不动明细列表主标题/副行：仍是 `maxLines = 1` + 省略号，多行文本只在详情页 `DetailLine` 看全，避免撑乱 32–44dp 行网格。
- 不动交易对方/收款方输入框、`EntryChipBar` chips 栏、`BottomPickerSheet` 壳、模板/优惠/分期/标签各 sheet。
- 不动全局「记一笔」FAB、4 Tab、导航、`AppFacts`、备份 JSON 结构、CSV 列数、统计 SQL、覆盖层规则与文本识别分支。
- 不升数据库版本、不改表、不迁移存量数据；零改表，可直接覆盖安装 v0.2.179。
- 不改 `OutlinedTextField` 四条既有护栏（`bodyMedium` / `heightIn(min = 40.dp)` / `ClearFieldIcon` / 无固定 `height`、`contentPadding`），不自绘 `BasicTextField`。

## 对齐结论

> 阶段 0 在对话里产出，五项齐全才进入写作。写进这里是为了：下次会话不必重新讨论。

1. **要解决什么问题**
   资产页右下 FAB 挡住账户列表末行；备注、描述单行装不下长文本且不能换行，字数上限与提示口径缺失。

2. **范围边界**
   改 `AssetsScreen.kt`（删 FAB、⋮ 四项、回调回收）、`RecordEditorDialog.kt`（两框多行 + 计数）、`RecordEditorViewModel.kt`（截断）、新增纯 JVM 长度单一真相与其单测、主 spec 两条 Requirement、`check_assets_header_ia.py` / `check_record_layout.py`、CSV 往返用例、活文档 §7.200 / 真机清单第 200 批 / 发版留痕、版本 v0.2.180。不改明细行展示、详情页、`CsvCodec` 实现、其余输入框与 sheet、全局 FAB、4 Tab、备份格式与统计口径。

3. **关键约束**
   备注 5000、描述 200；计数按 `String.length`（UTF-16 单元：中英文各 1、emoji 2）；计数器常显 `n/上限`（M3 supporting text 口径），到上限用警示色且不弹 toast；多行靠 `singleLine=false` + `minLines/maxLines` 随内容增长并内部滚动，MUST NOT 设固定 `height` / `contentPadding` 或自绘 `BasicTextField`；`ClearFieldIcon` 仍「有内容才出现」；`supportingText` 多占约 16–20dp 是紧凑首屏唯一代价；沙盒无 Android SDK，改完推 GitHub 走 Actions，推送前回显目标仓库与本地源目录；CI 全绿不替代真机观感。

4. **验收标准**
   ① ⋮ 四项可达、点「新增账户」打开 `AddAccountDialog`，页面无右下 FAB 遮挡；② 两框可输入换行、长文本自动 wrap、清空图标仍「有内容才出现」；③ 计数器常显且与截断同口径（4999/5000/5001、199/200/201 边界），到上限警示色、不猜值；④ 含换行备注/描述的 CSV 往返单测通过；⑤ 主 spec 与 delta 同口径、改后契约脚本与 23 个活跃 change 不撞红、Actions 全绿并给出 commit sha + run id；⑥ 真机清单登记第 200 批 4 项。

5. **被否决的方案**
   一句话结论：FAB 加 padding / 列表留白、自绘 `BasicTextField`、不设上限却显示计数器、把多行铺进明细副行、靠规则覆盖层修，均不合适；完整表格与理由见 `design.md`「考虑过的其他方案」。

## 影响范围

**触及的 spec 模块**：
- `specs/reporting-ui/` —— MODIFIED「资产页顶部信息层级（第 110 批）」（右下 FAB 一句翻转为 ⋮ 四项）；MODIFIED「记一笔输入框紧凑且支持一键清空」（纳入多行与计数约定）；ADDED「自由文本多行输入的长度上限与计数」。

**契约脚本**：`check_assets_header_ia.py`（FAB 正反面断言翻转、`onAddAccount` 正面锁）、`check_record_layout.py`（按段正面锚点）、`check_archive_state.py`（`CURRENT_ACTIVE` 登记第 200 批当期，随步骤 3 推送同一次提交）、`version_contract.py` + `app/build.gradle.kts`（0.2.180）。

**是否需要重新安装包**：是（UI 形态改变需覆盖安装；零改表、与历次包同签名）。

**是否会丢数据**：否。存量 `note` / `description` 短文本不受影响；若数据库中已存在超过新上限的文本（历史版本无上限，理论上可能），编辑时 SHALL 完整显示、保存时按上限截断并在计数器提示，MUST NOT 静默丢字不告知。

## 与项目铁律是否冲突

对照 `openspec/project.md` 检查：
- [x] 不违反三条铁律（数据是你的 / 账要算得准 / 记账不能变慢）：无网络请求、无金额口径改动、录入仍是两步；上限常量走单一真相。
- [x] 不涉及「已确认不做」清单中的功能。
- [x] 无铁律冲突。

**需指出的规格冲突（非铁律级）**：主 spec「资产页顶部信息层级（第 110 批）」明文「+ 新增」**SHALL 改为右下 FAB**、`check_assets_header_ia.py` 硬断言 FAB 存在且 `onAdd` 参数 MUST 移除；本批与之直接冲突。按工作流不默默绕过：随实现同步修订该 Requirement 与契约脚本，并在 delta 的 MODIFIED 里写修改后的完整文本，归档时再合并回真理源。此冲突已在阶段 0 影响分析中向使用者明示并获确认。
