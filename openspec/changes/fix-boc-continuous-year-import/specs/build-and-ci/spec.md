## ADDED Requirements

### Requirement: 中行预览账户刷新口径 MUST 有静态契约守护

`check_boc_accounts_refresh.py` MUST 挂 `build.yml` 与 `release.yml`，
在排除注释行后断言 `readBocPlan` / `buildBocPlan` 方法体含 `accountDao.all()`、
不含 `_state.value.accounts`，`confirmBocImport` 含 `accounts = freshAccounts`，
并保留 `newInitialBalanceCents` / `起点校验不通过` / `updateInitialBalance` /
`rebuildAllBalancesInternal()` 锚点。

理由：该缺陷在纯 JVM 单测里不可见（需 Room instrumentation），
且表现为「自检报错但账本没错」，只能靠结构断言防回归。

#### Scenario: 退回快照即 CI 失败
- **GIVEN** 有人把 `buildBocPlan` 改回 `_state.value.accounts`
- **WHEN** push 触发编译与校验
- **THEN** 静态检查失败，构建不通过
