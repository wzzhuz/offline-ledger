## ADDED Requirements

### Requirement: 账户行布局与共享组合静态契约及活跃白名单（第 184 批）

`check_transfer_pair_row.py` MUST 由「只读 `RecordListRowCard`」翻转为
「同时读 `RecordListRowCard.kt` / `RecordRowCard.kt` / `core/AccountLabel.kt`」，
并 MUST 继续挂 `.github/workflows/build.yml` 与 `release.yml`。

- 正面 MUST 断言：两组件都调用 `accountPairLabel(`；时间行与账户行分离
  （`maxLines = 2` + `TextOverflow.Ellipsis`）；`MonthRange.dateLabel` 仍在公共出口；
  `secondary` 组成、`TagChips`、方向箭头、金额列 `width(92.dp)`、
  `heightIn(min = 60.dp)` 保持；`RecordListRow` 与 `pagedFiltered` 投影零改动；
  第 183 批活跃 delta 与主 spec 含「口径翻转留痕（第 184 批）」；
  活文档 §7.174 表格已翻转；`AccountPairLabelTest` 存在且 ≥5 个 `@Test`。
- 反面 MUST NOT 允许：`timeLabel + " · " + account`、
  `val account = accountLabel(row.fromAccountName` 在任一组件残留；分类并进时间行
  （`timeLabel + " · " + category` 类写法）；` → -` 伪账户；
  `DetailScreen.kt` 移除 `RecordRowCard(row = row`（借本批做 §9 二期迁移）；
  双 workflow 缺挂载或版本不一致。
- `check_record_list_pages.py` MUST 同步翻转第 183 批加的两个正面锚点
  （删 `" → "` / `type == RecordType.TRANSFER`，换锁两组件都调 `accountPairLabel(`），
  `:96` 的「明细 Tab 本批 MUST 零改动」断言 MUST 保留不动；
  两个脚本 **MUST NOT 放宽既有断言**，且 MUST NOT 为此新增第三个脚本
  （同一模块不重复寄放断言，§7.76 坑 6）。
- `scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` MUST 登记
  `polish-transfer-pair-row-detail-and-layout` 为「第 184 批当期（转账行双账户补齐
  明细 Tab + 账户独占一行，零改表）」，并保留第 183 批条目（仍活跃未归档）；
  `app/build.gradle.kts` 的 `defaultVersionName` 与 `scripts/version_contract.py`
  MUST 同为 `0.2.163`。
- 活文档 MUST 补 §7.175；`docs/真机验收待确认清单.md` MUST 追加第 184 批待验项并留 `[ ]`；
  `openspec/project.md` MUST 补第 184 批段落与发版留痕。
- 本批 MUST 零改表（DB 仍 17）、零新增 Gradle 依赖 / 权限 / `INTERNET`、
  零改 DAO 投影与 Paging，可直接覆盖安装；`check_*.py` 全量 MUST 零失败。

理由：第 183 批的静态脚本只锁了 `RecordListRowCard`，是「明细 Tab 没改」没被 CI 拦住
的直接原因；纯 JVM 单测验证不了 Compose 行结构，只能靠结构断言。按 §7.119 / §7.120，
活跃 delta 翻转后的静态断言 MUST 同批翻转，否则 CI 假红。
按 §7.76 坑 6 不把断言寄存在不相干脚本，也不为「每批加一个脚本」制造腐化。

#### Scenario: 只改一处即 CI 失败
- **GIVEN** 有人把账户组合逻辑改回 `RecordListRowCard` 内联、漏了 `RecordRowCard`
- **WHEN** push 触发编译与校验
- **THEN** `check_transfer_pair_row.py` 与翻转后的 `check_record_list_pages.py` 失败，构建不通过

#### Scenario: 账户并回时间行即 CI 失败
- **GIVEN** 有人把时间行改回 `timeLabel + " · " + account` 或把分类并进时间行
- **WHEN** push 触发编译与校验
- **THEN** 静态检查指出具体组件与写法，构建不通过

#### Scenario: 借本批做二期迁移即 CI 失败
- **GIVEN** 有人把明细 Tab 迁到 `RecordListRowCard`
- **WHEN** push 触发编译与校验
- **THEN** `check_record_list_pages.py` 的明细 Tab 零改动断言与
  `check_transfer_pair_row.py` 的反面锁同时失败

#### Scenario: 当期活跃白名单与版本一致
- **GIVEN** 本 change 四件套已推远端且 `defaultVersionName` 升到 `0.2.163`
- **WHEN** 跑 `check_archive_state.py` 与 `check_version_single_source.py`
- **THEN** 活跃白名单含「第 184 批当期」且仍含第 183 批，版本两处一致、静态检查全绿
