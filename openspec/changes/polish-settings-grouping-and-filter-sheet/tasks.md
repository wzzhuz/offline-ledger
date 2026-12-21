# 实施任务：数据与备份页语义成组 + 筛选面板统一行壳（第 182 批 / v0.2.161）

> 阶段 0 完成、步骤 1 判定「需要建 change」且确认两项合一个 change；步骤 2 四件套已写完待确认。
> **本页全为留白，确认后才推送、才实施；实施完再停一次，归档等使用者明确告知。**

## 0. 流程关口
- [ ] 0.1 四件套（proposal / design / tasks / 两份 delta）交使用者确认
- [ ] 0.2 步骤 3：回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录 → 确认 → 推送 change 文件 → 用 API 列远端目录校验
- [ ] 0.3 推送后确认 Actions 有该 sha 的 run（防「静默不跑被误读成通过」）

## 1. 数据与备份页分组线（SettingsPages.kt / LedgerUiParts.kt）
- [ ] 1.1 `ListDivider` 扩展 `strong: Boolean = false`，默认值 1dp / 0.10f 一字不动；strong 走 2dp / 0.20f
- [ ] 1.2 `SettingGroupCard` 增 `boundary: Boolean = false`，删掉逐卡 `Box(height(1.dp))`；true 时画 `ListDivider(strong = true)`
- [ ] 1.3 `BackupSettingsScreen` 四段之间恰 3 处传 `boundary = true`；卡片顺序 / 文案 / 12 张卡 / 开关 / launcher 一字不动
- [ ] 1.4 设置一级仍无 `SectionTitle`、7 张卡与 route 全在（`check_settings_menu.py` 零回归）

## 2. 筛选面板统一行壳与分段（FilterSheet.kt）
- [ ] 2.1 新增 `FilterRowShell`：52dp 标签列 + `heightIn(min = 40.dp)` + 单一行出口
- [ ] 2.2 `ChipRow` / `PickRow` / `DateRangeRow` / `CompactField` 收敛进同一行壳，删除三个行组件尾部 `ThinLine()`
- [ ] 2.3 `CompactField` 换无外框 `BasicTextField`（无 `DecorationBox`、无 `contentPadding`），保留 `textStyle` / `singleLine` / `KeyboardOptions` / `clearIcon`；行壳底线随焦点转语义色
- [ ] 2.4 按「时间 / 条件 / 文本」三段组织，段界用 `ListDivider(strong = true)`，段内不画线；标题下细线与底部按钮行不动
- [ ] 2.5 时间模式说明文案一字不改，移入时间快捷段块内作段末小字，后接组分隔
- [ ] 2.6 筛选条件清单、`activeCount()` / `applyFilter` / `clearFilter` / 面板回填、`FilterValues`、picker / `TagFilterSheet` / UTC 日期锚点零改动；不加「更多」入口

## 3. 静态契约、版本与文档
- [ ] 3.1 新增 `scripts/check_settings_group_dividers.py`（正 / 反面断言，见 design §2.3）
- [ ] 3.2 新增 `scripts/check_filter_sheet_grid.py`（正 / 反面断言 + 条件语义锚点）
- [ ] 3.3 两脚本挂 `build.yml` 与 `release.yml`，缩进 10 空格口径
- [ ] 3.4 同批适配 `check_archive_state.py` 的 `CURRENT_ACTIVE`（第 182 批当期）及受签名 / 锚点影响的既有脚本；`check_*.py` 全量零失败
- [ ] 3.5 `app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.161`
- [ ] 3.6 活文档补 §7.173；`docs/真机验收待确认清单.md` 追加第 182 批待验项（留 `[ ]`）；`openspec/project.md` 补第 182 批段落
- [ ] 3.7 同步规格：把两份 delta 合并回 `openspec/specs/reporting-ui/spec.md` 与 `openspec/specs/build-and-ci/spec.md`，校验无「代码改了 spec 还是旧的」

## 4. 推送、核验与发版
- [ ] 4.1 按 tasks 逐项完成并勾选；推送源码前回显目标仓库与本地源目录
- [ ] 4.2 push CI 全绿 → Release（含 lintVital / R8）→ tag `v0.2.161` → 回填发版留痕
- [ ] 4.3 按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha；给出可点开的真实 commit sha + run id
- [ ] 4.4 显式列出仍未验证的真机项，**不以「CI 全绿」代替观感 / 弹窗 / 性能验证**

## 5. 归档（等使用者明确告知）
- [ ] 5.1 合并 delta 回 specs + change 移入 `openspec/changes/archive/<日期>-polish-settings-grouping-and-filter-sheet/` + 校验 specs 已反映新行为
