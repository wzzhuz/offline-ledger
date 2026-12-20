## ADDED Requirements

### Requirement: 明细节流刷新口径 MUST 有静态契约守护

`check_detail_scroll_on_write.py` MUST 挂 `build.yml` 与 `release.yml`，
断言 `LaunchedEffect(refreshTick)` 与 `PullToRefreshBox.onRefresh` 两个代码块内
含 `pagingItems.refresh()`、不含 `bumpRevision()`；
`DetailViewModel` 含 `fun refreshCounterparties()` 且 `bumpRevision()` 仍存在；
`getRefreshKey` / `anchorPosition` / `ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC`
/ `rememberLazyListState` 锚点保持。

理由：故障在 Compose `LazyPagingItems.refresh()` 与 `LazyListState` 的交互，
纯 JVM 单测不可见（需 instrumentation）；且症状是「刷新成功但位置丢了」，
不会有任何报错，只能靠结构断言防回归。

#### Scenario: 退回 bumpRevision 即 CI 失败
- **GIVEN** 有人把 `LaunchedEffect(refreshTick)` 改回 `vm.bumpRevision()`
- **WHEN** push 触发编译与校验
- **THEN** 静态检查失败，构建不通过

#### Scenario: 下拉刷新漏改即 CI 失败
- **GIVEN** `onRefresh` 仍调用 `bumpRevision()`
- **WHEN** 静态检查执行
- **THEN** 报「下拉刷新 MUST 与 refreshTick 同口径」
