# 实施任务：数据与备份页语义成组 + 筛选面板统一行壳（第 182 批 / v0.2.161）

> 阶段 0 完成、步骤 1 判定「需要建 change」且确认两项合一个 change；步骤 2 四件套已写完并经使用者确认。
> 已按 tasks 实施、出包并回填发版留痕；归档等使用者明确告知（本批只合并 delta 回 specs，不移动 change 目录）。

## 0. 流程关口
- [x] 0.1 四件套（proposal / design / tasks / 两份 delta）交使用者确认
- [x] 0.2 步骤 3：回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录 → 确认 → 推送 change 文件 → 用 API 列远端目录校验
- [x] 0.3 推送后确认 Actions 有该 sha 的 run（防「静默不跑被误读成通过」）

## 1. 数据与备份页分组线（SettingsPages.kt / LedgerUiParts.kt）
- [x] 1.1 `ListDivider` 扩展 `strong: Boolean = false`，默认值 1dp / 0.10f 一字不动；strong 走 2dp / 0.20f
- [x] 1.2 `SettingGroupCard` 增 `boundary: Boolean = false`，删掉逐卡 `Box(height(1.dp))`；true 时画 `ListDivider(strong = true)`
- [x] 1.3 `BackupSettingsScreen` 四段之间恰 3 条组界（开关后 1 条直接组界 + 2 张 boundary 卡）；卡片顺序 / 文案 / 12 张卡 / 开关 / launcher 一字不动
- [x] 1.4 设置一级仍无 `SectionTitle`、7 张卡与 route 全在（`check_settings_menu.py` 零回归）

## 2. 筛选面板统一行壳与分段（FilterSheet.kt）
- [x] 2.1 新增 `FilterRowShell`：52dp 标签列 + `heightIn(min = 40.dp)` + 单一行出口
- [x] 2.2 `ChipRow` / `PickRow` / `DateRangeRow` / `CompactField` 收敛进同一行壳，删除三个行组件尾部 `ThinLine()`
- [x] 2.3 `CompactField` 换无外框 `BasicTextField`（无 `DecorationBox`、无 `contentPadding`），保留 `textStyle` / `singleLine` / `KeyboardOptions` / `clearIcon`；聚焦时底线转语义色
- [x] 2.4 按「时间 / 条件 / 文本」三段组织，段界用 `ListDivider(strong = true)`，段内不画线；标题下细线与底部按钮行不动
- [x] 2.5 时间模式说明文案一字不改，移入时间快捷段块内作段末小字，后接组分隔
- [x] 2.6 筛选条件清单、`activeCount()` / `applyFilter` / `clearFilter` / 面板回填、`FilterValues`、picker / `TagFilterSheet` / UTC 日期锚点零改动；不加「更多」入口

## 3. 静态契约、版本与文档
- [x] 3.1 新增 `scripts/check_settings_group_dividers.py`（正 / 反面断言，见 design §2.3）
- [x] 3.2 新增 `scripts/check_filter_sheet_grid.py`（正 / 反面断言 + 条件语义锚点）
- [x] 3.3 两脚本挂 `build.yml` 与 `release.yml`，缩进 10 空格口径
- [x] 3.4 同批适配 `check_archive_state.py` 的 `CURRENT_ACTIVE`（第 182 批当期）及受签名 / 锚点影响的既有脚本；本地 `check_*.py` 全量 72/72 零失败
- [x] 3.5 `app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.161`
- [x] 3.6 活文档补 §7.173；`docs/真机验收待确认清单.md` 追加第 182 批待验项（留 `[ ]`）；`openspec/project.md` 补第 182 批段落
- [x] 3.7 同步规格：两份 delta 合并回 `openspec/specs/reporting-ui/spec.md` 与 `openspec/specs/build-and-ci/spec.md`（1 份 MODIFIED 整块替换 + 3 条 ADDED），校验无重复标题

## 4. 推送、核验与发版
- [x] 4.1 按 tasks 逐项完成并勾选；推送源码前回显目标仓库与本地源目录
- [x] 4.2 push CI 全绿 → Release（含 lintVital / R8）→ tag `v0.2.161` → 回填发版留痕
- [x] 4.3 按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha；给出可点开的真实 commit sha + run id
- [x] 4.4 显式列出仍未验证的真机项，**不以「CI 全绿」代替观感 / 弹窗 / 性能验证**

## 5. 归档（等使用者明确告知）
- [ ] 5.1 合并 delta 回 specs + change 移入 `openspec/changes/archive/<日期>-polish-settings-grouping-and-filter-sheet/` + 校验 specs 已反映新行为

## 第 183 批翻转留痕（本 change 仍活跃时发生）

- [x] 口径翻转留痕：说明小字由「面板时间快捷段段末」改由关于页机制速查承载；
  本 change 的 delta 正文与 Scenario 已当场修订、主 spec 同名 Requirement 正文整块替换、
  `check_filter_sheet_grid.py` 断言同步翻转。依据活文档 §7.119 / §7.120，
  归档时 MUST NOT 把旧契约写回主 spec。详见第 183 批 change 的 design.md。
