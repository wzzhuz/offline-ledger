# Delta for build-and-ci

## ADDED Requirements

### Requirement: 最近使用候选与隐藏名单静态契约（第 175 批）

系统 SHALL 新增 `scripts/check_recent_counterparties.py` 并挂进 `build.yml` 与
`release.yml`，正面锁定：`distinctCounterparties()` / `searchCounterparties(q)` 两条
`GROUP BY counterparty` + `ORDER BY MAX(timestamp) DESC`、纯 JVM
`CounterpartyCandidates.applyHidden` 唯一过滤出口、`LedgerPrefs.hiddenCounterparties`
偏好字段、ViewModel 隐藏/恢复与 `save()` 成功后刷新、`combinedClickable` 长按与
`AlertDialog` 同框恢复列表、纯 JVM 单测 `CounterpartyCandidatesTest` 与
3 份 delta 齐备；反面拦截：`ORDER BY counterparty ASC` 作主排序键、时间窗
（`localDate >=` 等）、隐藏名单进 Room / 备份 DTO / CSV 导出、删历史流水或建对方管理页、
新增 DAO 方法、联网或新增依赖、改动筛选面板 `observeAllCounterparties()` 与
`recentCategoryRows()` 口径。
`scripts/check_archive_state.py` 的 `CURRENT_ACTIVE` SHALL 登记第 175 批当期
`add-recent-counterparty-candidates`。既有契约脚本 SHALL 零改动。

**理由**：本批边界全在「本地查询排序 + 偏好只读过滤、不碰账本真相源」，
若不落成可执行断言，后续会话容易顺手把隐藏名单写进 Room 或用名称字母序回退，
踩坑清单 §1.1 已记「只靠口头提醒守不住边界」。

#### Scenario: 新脚本挂双 workflow 且既有断言仍绿

- **GIVEN** 一次 push 或一次手动 release
- **WHEN** 静态检查阶段执行
- **THEN** `check_recent_counterparties.py` 在 `build.yml` 与 `release.yml` 都被调用
- **AND** 既有契约脚本全部 PASS

#### Scenario: 白名单接纳新 change

- **GIVEN** `openspec/changes/` 下存在 `add-recent-counterparty-candidates` 四件套
- **WHEN** 跑 `check_archive_state.py`
- **THEN** 该目录在 `CURRENT_ACTIVE` 中被登记为第 175 批当期
- **AND** MUST NOT 报「非当期活跃 change 未归档」，也 MUST NOT 缺 `specs/` 目录

#### Scenario: 反面断言守住边界

- **GIVEN** 某次实现试图用名称字母序作主排序、加时间窗、把隐藏名单写进
  `BackupPayload` / 全量 CSV，或删历史流水来「清理」关门商家
- **WHEN** 跑静态契约与单测
- **THEN** 断言 FAIL，改动 MUST NOT 进入 CI 绿灯

#### Scenario: 单测守住保序过滤

- **GIVEN** 含隐藏/恢复、空名单、全隐藏、空白与大小写边界的构造数据
- **WHEN** 跑 `CounterpartyCandidatesTest`
- **THEN** 过滤前后剩余项顺序不变、不重排不去重、DAO 排序结果不被二次排序
