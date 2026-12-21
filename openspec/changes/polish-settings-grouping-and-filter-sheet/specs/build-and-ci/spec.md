## ADDED Requirements

### Requirement: UI 分组打磨静态契约与活跃白名单（第 182 批）

`check_settings_group_dividers.py` 与 `check_filter_sheet_grid.py` MUST 挂
`.github/workflows/build.yml` 与 `release.yml`，缩进 MUST 遵循 10 空格口径。

- 前者 MUST 断言 `ListDivider` 含 `strong` 分级且默认形态常量不变、
  `SettingGroupCard` 含 `boundary` 参数且 `boundary = true` 恰 3 处、
  设置一级仍无 `SectionTitle`、7 张卡与全部 route 仍在；
  MUST NOT 允许 `SettingGroupCard` 内残留逐卡 `Box(height(1.dp))`。
- 后者 MUST 断言 `FilterRowShell` 与 `heightIn(min = 40.dp)` 存在、
  时间模式说明位于时间快捷段块内、双 workflow 已挂载，
  且 `PickRow("标签"` / `TagFilterSheet(` / `activeCount` / `timePreset(` 等
  条件语义锚点仍在；MUST NOT 允许 `OutlinedTextField` / `DecorationBox` /
  `contentPadding` 命名参数 / 行组件内 `ThinLine()` / 固定 `height(` 残留。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` MUST 登记
  `polish-settings-grouping-and-filter-sheet` 为「第 182 批当期（数据与备份页分组线 +
  筛选面板统一行壳，零改表）」；受 `SettingGroupCard` 签名或 `CompactField` 实现影响的
  既有静态脚本 MUST 同批按注释锚点适配，MUST NOT 放宽既有断言。
- `app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/version_contract.py`
  MUST 同为 `0.2.161`；活文档 MUST 补 §7.173、
  `docs/真机验收待确认清单.md` MUST 追加第 182 批待验项并留 `[ ]`、
  `openspec/project.md` MUST 补第 182 批段落与发版留痕。
- 本批 MUST 零改表（DB 仍 17）、零新增 Gradle 依赖 / 权限 / `INTERNET`，
  可直接覆盖安装；`check_*.py` 全量 MUST 零失败。

理由：两项都是呈现层改动，编译与纯 JVM 单测都发现不了「线又变回等权」「输入框又带边框」，
只能靠结构断言防回归；按 §7.76 坑 6 以被约束模块分两个脚本，不把断言寄存在不相干脚本里。

#### Scenario: 退回逐卡等权线即 CI 失败
- **GIVEN** 有人把 `SettingGroupCard` 改回每张卡尾部画 `Box(height(1.dp))`
- **WHEN** push 触发编译与校验
- **THEN** `check_settings_group_dividers.py` 失败，构建不通过

#### Scenario: 输入框又带外框即 CI 失败
- **GIVEN** 有人把 `CompactField` 改回 `OutlinedTextField` 或给行组件补回 `ThinLine()`
- **WHEN** push 触发编译与校验
- **THEN** `check_filter_sheet_grid.py` 失败，构建不通过

#### Scenario: 当期活跃白名单与版本一致
- **GIVEN** 本 change 四件套已推远端且 `defaultVersionName` 升到 `0.2.161`
- **WHEN** 跑 `check_archive_state.py` 与 `check_version_single_source.py`
- **THEN** 活跃白名单含「第 182 批当期」，版本两处一致且静态检查全绿
