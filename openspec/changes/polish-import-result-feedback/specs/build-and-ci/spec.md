# Delta for build-and-ci

## ADDED Requirements

### Requirement: 结果反馈收口的静态契约

`scripts/check_import_result_feedback.py` SHALL 存在并挂进
`.github/workflows/build.yml` 与 `release.yml`，MUST 断言：

- 正面：`SettingsResultDialog`、`LaunchedEffect(state.message, state.error)`、
  单行摘要 `maxLines = 1`、限高 `heightIn(max = 200.dp)`、`!state.busy` 守卫；
- 反面：结果派生的 `LaunchedEffect` 块内出现 `repository.` / `Dao.` /
  `withTransaction` / `DataRefreshBus` 任一写库调用 → FAIL；
- 反面：页尾残留长错误 `Text(state.error)` 或 dismiss 时清空 `message`/`error` → FAIL；
- 状态字段名 `message` / `error` 与 `SettingsViewModel` 的 20+ 个写入点 MUST NOT 被改名。

`check_*.py` 全量 MUST 零失败；`check_settings_menu.py` 与
`check_modal_sheet_dismiss.py` 既有断言 MUST 零回归；CI 静态 + 纯 JVM 单测 + Debug APK
与 Release lintVital MUST 全绿。

**理由**：本批只动展示层，最怕的是「结果态里顺手写库」和「改着改着又回去塞页尾」；
§7.71 的教训是写事务不能进 `LaunchedEffect`，用静态断言把这条边界钉死，比人工回忆可靠。

#### Scenario: 结果态混入写库调用被拦
- **GIVEN** 有人在结果派生的 `LaunchedEffect` 块里加了 `repository.rebuildAllBalances()`
- **WHEN** push 触发「编译与校验」
- **THEN** `check_import_result_feedback.py` FAIL 并指出写库调用；CI 不绿，改动不得合入

#### Scenario: 双 workflow 均挂载
- **GIVEN** 四件套与实现同批提交
- **WHEN** 检查 `build.yml` / `release.yml`
- **THEN** 两者都调用 `check_import_result_feedback.py`；全量 `check_*.py` 零失败
