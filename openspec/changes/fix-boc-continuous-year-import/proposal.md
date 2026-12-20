## 为什么

用户澄清 v0.2.156 的「连续导入」修复没解决他要的场景：他指的是**导入完一年后，
在同一「数据与备份」页内接着导下一年份**，必须退到设置页再进来才能继续。

数值证据（真机截图）：`起点校验不通过，当前期初 − 本批净变动 = 180219.53 元，
流水首行反推为 83718.19 元`。两者差 `96501.34`，正好等于 2025 年那批的净变动 Δ。
即账户期初实际已前移到 98,543.38，但设置页仍拿导入前的 195,044.72 在计算：

| | 计算 | 结果 |
|---|---|---|
| 旧快照 | 195044.72 − 14825.19 | 180219.53 → 自检拒 |
| 当前库 | 98543.38 − 14825.19 | 83718.19 = 首行反推 → 应通过 |

根因：`SettingsViewModel` 的 `accounts` 只在 `init` 里 `loadAccounts()` 拉一次；
`confirmBocImport` 成功后只发 `DataRefreshBus.notifyChanged()`，而设置页 ViewModel
**没有订阅该事件**。`buildBocPlan` 用 `_state.value.accounts` 快照取
`initialBalanceCents` / `initialBalanceDate` / `cardLast4` / `lastReconciledAt`，
于是连续导下一年份时起点自检、`本批区间/当前起算日` 重叠提示、查重卡号全部用旧值。
退出页面重进会重建 ViewModel → `loadAccounts()` → 拿到新期初，所以「退到设置页再进入」有效。

v0.2.156 修的是「结果态是一次性事件」（同文案连续两次不弹 / 退出重进重放），
是另一个真实缺陷，但**不是**本场景；本批补齐账户状态刷新这一层。

## 改什么

- `readBocPlan` / `buildBocPlan` 的账户列表 MUST 每次 `withContext(IO) { accountDao.all() }`
  读当前库，MUST NOT 用 `_state.value.accounts` 快照。
- `confirmBocImport` 成功分支在 `DataRefreshBus.notifyChanged()` 后读一次
  `accountDao.all()`，与 `message` **同一次 `_state.update`** 写回 `accounts`，
  保证页面内紧接着导下一年时状态与 DB 一致（时序确定，不靠异步 launch 竞态）。
- 新增 `check_boc_accounts_refresh.py` 挂双 workflow，静态锁这三条口径；
  真机清单补「多年份连续导入」组级项。

## 不做什么

不改 `BocStatementCodec`、`newInitialBalanceCents` 公式、三道自检、
`importBocStatement` 单事务与去重口径、`DataRefreshBus` 本身（不给设置页加全局订阅）、
`SettingsState` 字段、任何其它入口的账户读取、CSV/备份格式、4 Tab 与主导航；
不自动截断重叠区间、不生成校准；零改表（DB 仍 17）、零新增依赖 / 权限 / `INTERNET`。

## 影响

`ledger-transactions`（BOC 预览的账户真相源）、`build-and-ci`（静态契约）。
`money-precision` / `backup-restore` / `privacy-security` / `reporting-ui` 不动。
