# 实施任务：资产页新增入口收进 ⋮ + 备注/描述多行输入（第 200 批 / v0.2.180）

> 阶段 0 完成、步骤 1 判定「需要建 change」且经使用者确认；步骤 2 四件套已写完，等使用者确认后进入步骤 3 推送。
> 推送前 MUST 回显目标仓库与本地源目录；归档等使用者明确告知。

## 0. 流程关口
- [x] 0.1 四件套（proposal / design / tasks / delta）交使用者确认
- [x] 0.2 步骤 3：回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录 → 确认 → 推送 change 文件 → 用 API 列远端目录校验
- [x] 0.3 推送时同步把本 change 登记进 `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` 白名单（第 200 批当期），否则 `活跃仅当期` 守护会把新 change 判成「非当期活跃 change 未归档」；登记与四件套同一次推送，避免步骤 3 的 CI 撞红
- [x] 0.4 推送后确认 Actions 有该 sha 的 run（防「静默不跑被误读成通过」）

## 1. 资产页 FAB → ⋮ 第 4 项
- [x] 1.1 `AssetsScreen.kt` 删右下 `FloatingActionButton` 及其 `Alignment.BottomEnd` / `padding` / `containerColor` 整块，清理仅它引用的 `FloatingActionButton` / `Icons.Filled.Add` import；`SnackbarHost` 保留
- [x] 1.2 `AssetHeader` 加 `onAddAccount: () -> Unit` 参数；调用点传 `{ addError = null; showAdd = true }`（与 FAB 原 `onClick` 同义）
- [x] 1.3 `DropdownMenu` 首项加 `text = { Text("新增账户") }`，`onClick` 先 `menuExpanded = false` 再 `onAddAccount()`；原三项顺序、文案与「隐藏金额」双写 `prefs.hideAmounts` / `AmountMask.hidden` 零改动
- [x] 1.4 `AddAccountDialog` 调用链、`vm.addAccount(...)` 参数、`addError` 错误展示、账户列表与拖拽排序零改动；全局「记一笔」FAB 零回归

## 2. 自由文本长度与计数单一真相
- [x] 2.1 新增纯 JVM `core/record/FreeTextLimits.kt`：`NOTE_MAX = 5000`、`DESCRIPTION_MAX = 200`、`clamp(text, max) = text.take(max)`、`counter(length, max) = "$length/$max"`、`atLimit(length, max)`；计数按 `String.length`（UTF-16 单元）
- [x] 2.2 `RecordEditorViewModel.setNote` / `setDescription` 改走 `FreeTextLimits.clamp`；`EditorState` 字段、其余 setter、保存/落库链路零改动
- [x] 2.3 UI 与契约脚本 MUST NOT 另写 `5000` / `200` 字面量，一律读 `FreeTextLimits`

## 3. 两个输入框多行化
- [x] 3.1 `NoteSheet` 的 `OutlinedTextField`：`singleLine = false`、`minLines = 1`、`maxLines = 6`，`supportingText` 右对齐常显 `FreeTextLimits.counter(state.note.length, FreeTextLimits.NOTE_MAX)`（第 200 批真机修正：左侧说明小字去掉），`FreeTextLimits.atLimit` 为真时计数文本用 `LedgerColors.ExpenseRed`
- [x] 3.2 首屏 `FormRow("描述")` 的 `OutlinedTextField`：`singleLine = false`、`minLines = 1`、`maxLines = 3`，`supportingText` 右对齐常显描述计数（第 200 批真机修正：左侧说明小字去掉），到上限同款警示色
- [x] 3.3 两处保留 `bodyMedium`、`placeholder`、`borderlessFieldColors()`（描述）、`ClearFieldIcon`（有内容才出现）、`fillMaxWidth().heightIn(min = 40.dp)`；MUST NOT 设固定 `height` / `contentPadding`、MUST NOT 改 `keyboardOptions` 拦回车、MUST NOT 换 `BasicTextField`
- [x] 3.4 `FormDivider`、「不计入收支」Switch、`EntryChipBar`、`BottomPickerSheet` 壳、其余 sheet 与输入框零改动

## 4. 契约脚本与规格同步
- [x] 4.1 `check_assets_header_ia.py` 翻转：菜单锚点加 `"新增账户"` 与 `onAddAccount`；删「新增 MUST 改右下 FAB」正面断言，改为 `FloatingActionButton(` / `Alignment.BottomEnd` / `contentDescription = "新增账户"` 三处 MUST NOT 出现；`onAdd` 反面断言改 `onAddAccount` 正面锁；全局「记一笔」FAB 断言保留
- [x] 4.2 `check_record_layout.py` 按段切出 `NoteSheet` / 描述框两段，加正面锚点 `singleLine = false`、`maxLines = 6` / `3`、`supportingText`、`FreeTextLimits.counter`；原有断言一条不删
- [x] 4.3 主 spec 同步：`### Requirement: 资产页顶部信息层级（第 110 批）` 整块替换（FAB 一句 → ⋮ 四项、MUST NOT 右下 FAB）、`### Requirement: 记一笔输入框紧凑且支持一键清空` 整块替换（保留四条护栏 + 纳入多行/计数），与 delta 的 MODIFIED 同口径；MUST NOT 只在末尾补充说明
- [x] 4.4 `app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.180`；`.github/workflows/release.yml` 安装提示加 `v0.2.180` 分支（零改表、可覆盖 v0.2.179、说明两项 UI 变化）

## 5. 单测与兼容验证
- [x] 5.1 新增 `FreeTextLimitsTest.kt` 纯 JVM 单测：4999/5000/5001、199/200/201 边界，换行字符保留，emoji 长度口径，计数文本 `n/上限`，`atLimit` 真值与 `clamp` 不改其它字符
- [x] 5.2 `CsvCodecTest.kt` 或 `DescriptionRoundTripTest.kt` 补 1 个「`note` / `description` 含 `\n`」的 export→parse 往返用例；`CsvCodec.kt` 实现零改动
- [x] 5.3 本地跑 build.yml 全部静态契约脚本 + 关键脚本显式复核；确认 23 个活跃 change 的 delta 未撞红

## 6. 收尾
- [x] 6.1 `docs/页面优化经验与避坑指南.md` 追加 §7.200（低频 FAB 降级 ⋮、M3 多行与字符计数口径、紧凑四条护栏不破）
- [x] 6.2 `docs/真机验收待确认清单.md` 追加「第 200 批」4 项：⋮ 四项可达且无 FAB 遮挡 / 两框换行与自动 wrap + 计数与截断 / 长备注时「不计入收支」开关仍可点、描述 supportingText 不挤 chips / 覆盖安装 v0.2.179 数据不丢，全部留 `[ ]`
- [x] 6.3 `openspec/project.md` 登记第 200 批；`openspec/changes/add-investment-transactions/tasks.md` 追加第 200 批发版留痕（沿用既有惯例）
- [x] 6.4 推送实现 → `编译与校验` Actions success（静态契约 / 纯 JVM 单测 / Debug / Release lintVital）→ 手动触发 `编译 Release 包` v0.2.180（minify=on、create_release=true、upload_nutstore=true）→ 坚果云 `/my-apps/offline-ledger-releases/`；给出 commit sha、两次 run id、包 SHA256 与数值/场景验证结论
- [x] 6.5 用 API 按刚创建的 commit sha 逐文件比对 blob；坚果云上传以步骤 conclusion + metrics `nsfalse` 佐证；CI 全绿不勾真机清单
- [x] 6.6 更新相关 spec（与 4.3 同一动作核对），归档等使用者明确告知

## 7. 第 200 批真机修正（v0.2.181，去掉输入框下左侧说明小字）

- [x] 7.1 `FreeTextCounterRow` 去掉 `hint` 参数，计数行只留右对齐 `n/上限`；两处调用点删传参
- [x] 7.2 `check_record_layout.py` 把两句说明小字由正面锚点改反面锁，其余多行/计数锚点不动
- [x] 7.3 delta / design / tasks / release.yml 安装提示与活文档、project、真机清单留痕同步口径；主 spec 两条 MODIFIED 不涉此文案，无需改动
- [x] 7.4 版本顺延 `0.2.181` → 推送 → `编译与校验` + `编译 Release 包` → 坚果云 → 回填发版留痕
