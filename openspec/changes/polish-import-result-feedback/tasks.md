# 实施任务：设置页导入结果反馈统一收口（v0.2.155）

> 阶段 0 完成、步骤 1 判定「需要建 change」已告知并确认；步骤 2 四件套已写完待确认。
> **本页全为留白，确认后才实施；实施完再停一次，然后推送、出包。**

## 1. UI 收口（SettingsPages.kt）
- [x] 1.1 定义 `SettingsResult`（kind / title / summary / details）与由 `message`/`error` 派生的纯 UI 态；`error` 按 `\n` 拆成全量 details
- [x] 1.2 移除页尾两个 `Text(state.message)` / `Text(state.error)`，换成单行「最近结果」摘要（`maxLines=1` + 省略），成功中性色 / 失败 `ExpenseRed`，可点重开
- [x] 1.3 新增 `SettingsResultDialog`：`AlertDialog`，标题「操作完成 / 账本未改动」，`details` 用 `LazyColumn(heightIn(max = 200.dp))`
- [x] 1.4 `LaunchedEffect(state.message, state.error)` + `!state.busy` 守卫，字符串变化时弹窗；effect 块内零写库调用
- [x] 1.5 `onDismissRequest` /「知道了」只置 `showResult=false`，MUST NOT 清 `message`/`error`、MUST NOT 触发写库

## 2. 静态契约
- [x] 2.1 新增 `scripts/check_import_result_feedback.py`（正/反面断言，见 design §4）
- [x] 2.2 挂 `.github/workflows/build.yml` 与 `release.yml`
- [x] 2.3 `scripts/check_*.py` 全量零失败；`check_settings_menu.py` / `check_modal_sheet_dismiss.py` 零回归

## 3. 版本与文档
- [x] 3.1 `app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.155`
- [x] 3.2 `docs/真机验收待确认清单.md` 追加本批真机项（留 `[ ]`）
- [x] 3.3 `docs/页面优化经验与避坑指南.md` 补 §7.167（结果态置顶、零改写入点收口）
- [x] 3.4 `openspec/project.md` 回填发版留痕

## 4. 发版与核验
- [ ] 4.1 push CI 全绿 → release R8 出包 → tag `v0.2.155` → 回填留痕
- [ ] 4.2 按新 commit sha 用 Trees API 逐文件比对 blob sha
- [ ] 4.3 真机组级确认后 change 才归档；本批不代替 `add-boc-statement-import` 归档
