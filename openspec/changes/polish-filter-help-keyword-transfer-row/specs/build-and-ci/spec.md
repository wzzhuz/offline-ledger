## ADDED Requirements

### Requirement: 关键词与呈现层静态契约及活跃白名单（第 183 批）

`check_filter_keyword_and_help.py` 与 `check_transfer_pair_row.py` MUST 挂
`.github/workflows/build.yml` 与 `release.yml`，缩进 MUST 遵循 10 空格口径。

- 前者 MUST 断言 `FilterSheet.kt` 代码行无时间模式说明文案、
  `AppFacts.MECHANISMS`「明细时间模式」条目含四枚快捷段语义与「时间模式独立于其它筛选条件」、
  第 182 批活跃 delta 含翻转留痕段、`check_filter_sheet_grid.py` 已由「锁文案」翻转为「锁面板无说明」；
  MUST 断言 `keywordQuery` 在 `RecordFilter.activeCount` / `applyFilter` / `clearField` /
  `buildFilterChips` / 面板回填五处齐全，`FilterField.KEYWORD`、`FilterValues.keywordQuery`、
  `RecordPagingSource` 传参在，`pagedFiltered` 仍只一条签名且含三字段 OR LIKE 与 `COALESCE`；
  MUST NOT 允许 `FTS` / 第二 SQL 出口 / 前端 filter 已加载页 / 关键词联想列表残留。
- 后者 MUST 断言 `RecordListRowCard` 转账态双账户拼接（` → `、`type == RecordType.TRANSFER`、
  两侧均 `accountLabel(`）、其它类型回退链与 `showDate` 前缀不变；
  MUST NOT 允许旧单账户写法 `val account = accountLabel(row.fromAccountName` 残留；
  并断言 `RecordListRow` 字段与 `pagedFiltered` 投影未被改动。
- `check_filter_sheet_grid.py` 与 `check_record_list_pages.py` MUST 同批按本批结论翻转各自的
  说明 / 账户锚点，**MUST NOT 放宽既有断言**（§7.119 / §7.120）。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` MUST 登记
  `polish-filter-help-keyword-transfer-row` 为「第 183 批当期（时间说明归关于页 +
  跨字段关键词 + 转账行双账户，零改表）」；
  `app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/version_contract.py`
  MUST 同为 `0.2.162`。
- 活文档 MUST 补 §7.174；`docs/真机验收待确认清单.md` MUST 追加第 183 批待验项并留 `[ ]`；
  `openspec/project.md` MUST 补第 183 批段落与发版留痕；
  `RecordFilter` 纯 JVM 单测 MUST 覆盖关键词计数 / 独立清除 / 清空筛选零回归。
- 本批 MUST 零改表（DB 仍 17）、零新增 Gradle 依赖 / 权限 / `INTERNET`，
  可直接覆盖安装；`check_*.py` 全量 MUST 零失败。

理由：三项都是呈现层与只读查询参数改动，编译与纯 JVM 单测都发现不了
「说明又回到面板」「关键词漏改一处」「转账行又只剩转出账户」，只能靠结构断言防回归；
按 §7.76 坑 6 以被约束模块分两个脚本，不把断言寄存在不相干脚本里。
活跃 delta 翻转后的静态断言也 MUST 同批翻转，否则 CI 假红（第 137 批教训）。

#### Scenario: 说明回到面板即 CI 失败
- **GIVEN** 有人把 `when(timePresetKey)` 说明小字加回筛选面板
- **WHEN** push 触发编译与校验
- **THEN** `check_filter_keyword_and_help.py` 与翻转后的 `check_filter_sheet_grid.py` 失败，构建不通过

#### Scenario: 关键词漏改一处即 CI 失败
- **GIVEN** 有人加了 `keywordQuery` 字段却漏了 `clearField(KEYWORD)` 或 chips
- **WHEN** push 触发编译与校验
- **THEN** 静态检查指出缺失文件，且纯 JVM 单测的红项与之一致

#### Scenario: 转账行退回单账户即 CI 失败
- **GIVEN** 有人把 `RecordListRowCard` 账户取值改回 `from ?: to`
- **WHEN** push 触发编译与校验
- **THEN** `check_transfer_pair_row.py` 与翻转后的 `check_record_list_pages.py` 失败，构建不通过

#### Scenario: 当期活跃白名单与版本一致
- **GIVEN** 本 change 四件套已推远端且 `defaultVersionName` 升到 `0.2.162`
- **WHEN** 跑 `check_archive_state.py` 与 `check_version_single_source.py`
- **THEN** 活跃白名单含「第 183 批当期」，版本两处一致且静态检查全绿
