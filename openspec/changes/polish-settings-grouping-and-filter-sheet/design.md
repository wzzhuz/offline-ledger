# 技术设计：polish-settings-grouping-and-filter-sheet（第 182 批，纯呈现层）

## 1. 现状（核查结论，非凭印象）

| 位置 | 现状 |
|---|---|
| `SettingsPages.kt:157-187` `SettingGroupCard` | 每张卡尾部自己 `Box(fillMaxWidth, height(1.dp), Neutral.copy(0.12f))`，**组内组界同权重**；12 张卡 + 1 个 `SettingSwitchRow` 共约 12 条等权线 |
| `SettingsPages.kt:288-343` `BackupSettingsScreen` | 代码注释已按四段语义排序：备份与恢复（含「导出时包含自定义图标」开关）/ CSV 包 / 明文与第三方导入 / 已删数据与维护；视觉未兑现 |
| `LedgerUiParts.kt:45-59` `ListDivider` | 全站列表分割线**单一来源**：1dp / `Neutral.copy(0.10f)`；设置页没走它，自己画了一遍 |
| `FilterSheet.kt:721-747` `CompactField` | `OutlinedTextField` + `heightIn(min=40.dp)`，默认最小高 56dp 且带外框 |
| `FilterSheet.kt:608-696` `ChipRow` / `PickRow` / `DateRangeRow` | 40dp 纯行，52dp 标签列，**各自尾部调用 `ThinLine()`** |
| `FilterSheet.kt:190,251,276,327` | 主体另画 4 条 `ThinLine()`；边框 + 行线贴在一起 |
| `FilterSheet.kt:240-250` | 时间模式说明小字夹在快捷 chips 之后、条件行之前，没有组边界，像掺进了输入框区 |
| `check_settings_menu.py` | 锁「一级 7 张卡、无 `SectionTitle`、route 逐字不变」；`check_filter_chips.py` 锁「`PickRow(\"标签\"` / `TagFilterSheet` / `tagDao.active()`」等 |

活跃 14 个 delta 的 Requirement 标题已全量比对：本批 MODIFIED 的
「筛选面板统一网格与紧凑输入框」与 ADDED 新标题均**不与活跃 delta 撞名**，
无需触发 §7.137 的「活跃 delta 当场修订 + 翻转留痕」流程。

## 2. 方案

### 2.1 数据与备份页：分割线分级，不加层级、不加文字

- 扩展 `ListDivider` 为**唯一线源**：`ListDivider(modifier, strong: Boolean = false)`。
  - `strong = false`（默认，MUST 一字不变）：1dp / `Neutral.copy(0.10f)`，全站既有调用点外观零回归；
  - `strong = true`：更粗 / 更深的组界线（2dp / `Neutral.copy(0.20f)`），仅用于语义组之间。
- `SettingGroupCard` 增加 `boundary: Boolean = false` 参数：
  - `boundary = true` → 尾部画 `ListDivider(strong = true)`；
  - `boundary = false` → **组内不再画线**（卡片自身 `padding(vertical = 14.dp)` 已提供节奏）。
- `BackupSettingsScreen` 四段之间恰 3 条组界：段 1 结束是 `SettingSwitchRow`
  （图标开关），不是卡片，故在开关后直接画 `ListDivider(strong = true)`；
  段 2 / 段 3 结束分别由「从全量 CSV 包重建」「导入 Firefly III」两张卡传
  `boundary = true`（首行仍保持单行锚点 `SettingGroupCard("..."` 以兼容既有静态脚本）。
  末段最后一张卡后不画线。段序、卡片顺序、12 张卡与 1 个开关、所有文案与 launcher **一字不动**。
- 静态断言口径：代码行（过滤注释）中 `boundary = true` 恰 2 处 +
  `BackupSettingsScreen` 主体 `ListDivider(strong = true)` 恰 1 处 = 段数 − 1 = 3 条组界；
  `SettingGroupCard` 内不再有逐卡 `Box(height(1.dp))`。

> 为什么不用组标题：§7.76 坑 1 已判定「层级乱误读成缺视觉分组」；本批问题是**同一层级内的视觉节奏**，
> 恰好是分组标题适用的场景，但第 95 批的实测反馈是「冗余信息更多了」，
> `check_settings_menu.py` 也锁死一级无标题。线的层级自己说话，零新增文字、零导航深度、零 route 改动。

### 2.2 筛选面板：统一行壳 + 分段，条件语义零改动

- 新增 `FilterRowShell`（`FilterSheet.kt` 内 private composable）作为**唯一行出口**：
  `Row(fillMaxWidth, heightIn(min = 40.dp))` + 固定 52dp 标签列 + 值区 `weight(1f)` + 可选指示器。
  `ChipRow` / `PickRow` / `DateRangeRow` / `CompactField` 一律走它，
  **三个行组件尾部 `ThinLine()` 全部删除**。
- `CompactField` 保留函数名与 `hint` / `numeric` / `trailingIcon` 参数（调用点零改动），
  内部从 `OutlinedTextField` 换成**无外框输入**：`BasicTextField` 放进 `FilterRowShell` 值区，
  **MUST NOT 用 `DecorationBox`**（§3 T3：要接管边框 / 焦点 / 清空，风险不值当），
  **MUST NOT 给 `String` 版 `OutlinedTextField` 加 `contentPadding`**（T3 重载解析陷阱）。
  保持 `textStyle = bodyMedium`、`singleLine = true`、`KeyboardOptions`、`clearIcon` 清空；
  焦点可见性由行壳底线承担（`MutableInteractionSource.collectIsFocusedAsState()` 或
  `onFocusChanged` → 底线转语义色），**不新增自定义边框绘制**。
- 分割线按三段组织，段界复用 `ListDivider(strong = true)`，段内不画线：
  1. **时间**：类型 / 币种 chips、起止日期、快捷段 4 chips、时间模式说明（段末一行小字）；
  2. **条件**：账户 / 分类 / 金额区间 / 标签；
  3. **文本**：交易对方（含联想）/ 备注 / 描述。
  标题下 1 条细线保留，底部「清空 / 取消 / 应用」按钮行不动。
- 月份/时间模式说明**文案一字不改**（`when(timePresetKey)` 四分支 + 「时间模式独立于其它筛选条件…」），
  仅移入时间快捷段块内作为段末一行小字，后接组分隔线；§7.48 / `reporting-ui`
  「多年视图跨度」等时间语义口径不受影响。
- `typeOptions` / `accountOptions` / `rootOptions` / `childOptions` / `currencyOptions` / `tagOptions`、
  `activeCount()`、`applyFilter`、`clearFilter`、面板回填、`FilterValues` 构造、
  picker / `TagFilterSheet` / 日期 UTC 锚点**全部不动**；不加「更多」入口（§7 第 27 批教训）。

### 2.3 静态契约与版本（步骤 4 实施时落地）

- 新增 `scripts/check_settings_group_dividers.py`：正面锁 `ListDivider(strong` 分级、
  `boundary = true` 恰 2 处 + 开关后 1 条直接组界（合计 3 条）、`SettingGroupCard` 参数；
  反面锁逐卡 `Box(height(1.dp))`、
  一级 `SectionTitle`、`check_settings_menu.py` 的 7 张卡与 route 全在。
- 新增 `scripts/check_filter_sheet_grid.py`：正面锁 `FilterRowShell`、`heightIn(min = 40.dp)`、
  月份说明位于时间段块内、双 workflow 挂载；反面锁 `OutlinedTextField` / `DecorationBox` /
  `contentPadding` 命名参数 / 行组件内 `ThinLine()` / 固定 `height(`；并断言
  `PickRow("标签"`、`TagFilterSheet`、`activeCount`、`timePreset(` 等条件语义锚点仍在。
  > 按 §7.76 坑 6「静态断言别寄存在不相干的脚本里」分两个脚本，各管一个被约束的模块。
- 两脚本挂 `.github/workflows/build.yml` 与 `release.yml`（`build.yml` 缩进 10 空格口径）。
- 随本批边界适配既有脚本（MUST 同批改，否则 CI 假红）：
  - `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` 登记本 change 为
    「第 182 批当期（数据与备份页分组线 + 筛选面板统一行壳，零改表）」；
  - `check_settings_tag_ia.py` / `check_settings_menu.py` / `check_filter_chips.py` 若因
    `SettingGroupCard` 签名或 `CompactField` 实现变化导致截断锚点失效，**按注释锚点适配，不放宽断言**；
  - `scripts/version_contract.py` 与 `app/build.gradle.kts` → `0.2.161`；
  - 活文档补 §7.173、`docs/真机验收待确认清单.md` 追加第 182 批待验项（留 `[ ]`）、
    `openspec/project.md` 补第 182 批段落与发版留痕。

## 3. 考虑过的其他方案

| 方案 | 优点 | 为什么没选 |
|---|---|---|
| ① 成组之间用加粗横线分级（**采用**） | 零新增文字、零导航深度、零 route 改动；与第 137 批「行式卡片 + 按语义归段」同构 | — |
| ② 再分一层三级菜单（备份组 / CSV 组各升页） | 二级页条目变少 | 导航深度 +1，12 个低频操作多点一次；与第 96 批「层级收敛」反向；§3「升页会增加导航深度，不要一刀切」；使用者已选「按推荐来」❌ |
| ③ 分组小节标题（SectionTitle） | 一眼看到组名 | 第 95 批被使用者判「冗余信息更多了」；`check_settings_menu.py` 锁死一级无标题；信息量反而增加 ❌ |
| ④ 输入去边框 + 统一行壳 + 月份说明收段内（**采用**） | 行高同量级、边框与细线不再叠加、说明有归属段 | — |
| ⑤ 给所有行套 outlined 边框（反向统一） | 不用改 `CompactField` | 视觉噪声大增，违背「细分割线代替卡片与阴影」；弹窗更挤 ❌ |
| ⑥ 固定 `height(48.dp)` 压输入框 | 立刻对齐 | §7 T1 已证伪：裁 placeholder 下半；固定 `height` 不得重试 ❌ |
| ⑦ `BasicTextField + DecorationBox` 自绘紧凑输入框 | 可精确控制高度 | §7 T3：要接管边框 / 焦点 / 清空，风险不值当；本方案只用无装饰 `BasicTextField` ❌ |
| ⑧ 给 `String` 版 `OutlinedTextField` 加 `contentPadding` | 不动组件结构 | §7 T3 重载解析陷阱（10 条 `e:` 编译错误）❌ |
| ⑨ 删掉月份说明文字 | 最省事 | 第 41 批「默认值就是行为契约」：说明承载「不带时间 = 全部 / 按月跟随切月」语义，删了又回到「切月份试试」猜语义 ❌ |
| ⑩ 动筛选条件清单 / 加「更多」入口 | 看起来像重构 | 超出 UI 调优范围；§7 第 27 批「筛选面板同步修改不等于加更多按钮」❌ |
| ⑪ 拆成两个 change | 各自独立 | 使用者明确「合一个，都是属于 ui 调优的」；同批呈现层、同一条静态契约与验证路径 ❌ |
| ⑫ 新写一份页面级分割线来源 | 不动全站组件 | 与 `ListDivider`「单一来源」冲突，颜色 / 厚度 / 内缩必然漂移（§7 第 15 批教训）❌ |

## 4. 取舍

- **牺牲**：组内行间细线全部撤掉，靠 14dp 纵向 padding 维持节奏；组界视觉重量提高。
- **换取**：段与段一眼可分、12 条等权线降到 3 条组界线；筛选弹窗从四种形态降到一种行壳 +
  两级线；**不增加任何一次点击、不增加任何一行文字、不动任何一条筛选语义**。
- `ListDivider` 扩展参数但默认值不变：全站既有调用点零影响，改动面收在设置页与筛选面板两处。

## 5. 风险与验证

| 风险 | 验证 / 防范 |
|---|---|
| `BasicTextField` 无 `DecorationBox` 后焦点态 / IME / 清空回退 | 行壳底线随焦点转语义色；`textStyle` / `singleLine` / `KeyboardOptions` / `clearIcon` 静态锁；真机待验输入聚焦与清空 |
| `ListDivider(strong)` 影响全站外观 | 默认值 1dp / 0.10f 一字不动，静态断言保留原常量；仅设置页 2 张 boundary 卡 + 开关后 1 处、筛选面板 2 处段界用 `strong` |
| 活跃 delta 与 MODIFIED 撞 Requirement | 已全量比对 14 个活跃 delta 标题，无撞名；ADDED 一律新标题（§7.137 教训） |
| 既有静态脚本锚点失效导致 CI 假红 | 同批适配 `check_archive_state.py` 等；`check_*.py` 全量跑零失败；`check_settings_menu.py` / `check_filter_chips.py` 零回归 |
| 脚本生成 Kotlin 时 `\n` 被转义成真实换行 | 不拼接含转义的 Kotlin 字符串，整文件写入；`check_kotlin_strings.py` |
| CI 触发规则不匹配 → Actions 静默不跑被误读成通过 | 推完查 Actions 列表确认该分支 / 该 sha 有 run，不凭「没报错」下结论 |
| 推送后不校验当成完成 | 回显目标仓库与本地源目录；按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha |
| 规格腐烂 | 主 spec 用 **MODIFIED 整块替换**「筛选面板统一网格与紧凑输入框」，不追加 ADDED 造成两份条件清单（§7 教训） |

## 6. 真机边界（CI 全绿不得替代）

组界粗线深浅色观感、组内无细线后的节奏、筛选弹窗一屏可见、输入框与选择行同高同左边界、
40dp 触摸区、焦点底线、月份说明归位后可读性、弹窗 dismiss、键盘弹出不遮挡「应用」、
既有筛选回填 / 清空零回归 —— 全部列入 `docs/真机验收待确认清单.md` 第 182 批并留 `[ ]`。

**范围**：零改表（DB 仍 17）、零新增依赖 / 权限 / `INTERNET`、零改筛选条件与写库逻辑、
零改 CSV / 备份 / 快照格式、零改 4 Tab 与主导航，可直接覆盖安装。

## 口径翻转留痕（第 183 批，2026-12-21）

本 change 仍活跃时，使用者对第 182 批「说明归位到时间快捷段末尾」进一步反馈
「先搞懂怎么使用 app，后面也不需要每次看了……一坨小字没看懂」。
结论翻转：**筛选面板不承载时间模式说明小字**，四枚快捷段语义与
「时间模式独立于其它筛选条件」搬进 `AppFacts.MECHANISMS` 的既有「明细时间模式」条目，
由关于页机制说明详情页呈现。本 change 的 `specs/reporting-ui/spec.md` 同名
Requirement 正文与 Scenario 已当场修订并加留痕段，主 spec 同名 Requirement 正文
整块替换，`check_filter_sheet_grid.py` 的「锁文案一字不改」翻转为「锁面板无说明」。
依据 §7.119 / §7.120：活跃 delta 撞 Requirement 必须当场修订 + 翻转静态断言 + 留痕，
归档时 MUST NOT 把主 spec 写回旧契约。详见 `polish-filter-help-keyword-transfer-row/design.md`。
