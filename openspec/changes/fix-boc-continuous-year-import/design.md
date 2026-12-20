## 根因与数值验算

| 层 | 结论 |
|---|---|
| 转换脚本 / CSV | ✅ 66 行余额链自洽、页眉汇总一致（上一批已修写入判重） |
| 结果对话框 | ✅ v0.2.156 已改一次性事件，同文案可连续弹 |
| **账户状态** | ❌ `accounts` 是 init 快照，导入成功后不刷新 |
| 表现 | 同页连续导下一年 → 起点自检用旧期初必拒；退出重进重建 ViewModel 才对 |

关键等式：`180219.53 − 83718.19 = 96501.34 = Δ_2025`；
`98543.38 − 14825.19 = 83718.19`。说明 DB 里期初已正确前移，只有 UI 侧快照陈旧。
「退到设置页再进入」不是玄学，是 ViewModel 生命周期导致的重新加载。

## 决策

**预览读真相源，成功后同步刷新快照，两层都要。**

1. `buildBocPlan` 从 `accountDao.all()` 读账户：即便 state 因任何原因滞后
   （其它页面改了账户、备份恢复、配对等），预览的 `b0` / `overlap` /
   `cardLast4` / `hasAnchor` 仍以当前库为准。
2. `confirmBocImport` 成功分支在**同一次** `_state.update` 里写回 `freshAccounts`：
   账户下拉、`selectBocAccount`、后续任何读 `_state.value.accounts` 的路径都一致。
   不用 `loadAccounts()` 的异步 `launch`，避免与用户立刻点下一次导入竞态。

**为什么不订阅 `DataRefreshBus`**：设置页 ViewModel 持有 `csvPlan` / `firefly` /
`boc` / `bocTransfer` 等多个预览态，全局刷新事件若触发整体 reload 会冲掉用户正在看的
预览，扩大回归面。定向刷新是最小改动。

## 考虑过的其他方案

| 方案 | 否决原因 |
|---|---|
| 每次进 `buildBocPlan` 只刷 `accountDao.byId(accountId)` | 账户下拉列表仍需全量，且 `selectBocAccount` 换账户时又要用快照，两套来源 |
| `DataRefreshBus` 全局订阅 | 会冲掉进行中的预览态，回归面大 |
| 把期初/起算日放进 `DataRefreshBus` 事件 | 违反「事件不塞账本数据」的既定约束 |
| 放宽第三道起点自检 | 掩盖真相源问题，直接破坏「账要算得准」 |
| 提示用户「导完一年请退出重进」 | 把缺陷写进使用说明，不可接受 |

## 约束与验收

- 静态脚本 MUST 断言 `readBocPlan` / `buildBocPlan` 方法体（排除注释行）含
  `accountDao.all()` 且不含 `_state.value.accounts`；`confirmBocImport` 含
  `accounts = freshAccounts`；`newInitialBalanceCents` / `起点校验不通过` /
  `updateInitialBalance` / `rebuildAllBalancesInternal()` 锚点保持。
- 本批不新增纯 JVM 单测：故障在 ViewModel 与 Room DAO 的交互，需 instrumentation
  test；沙盒无 Android SDK，改以静态契约 + 数值验算 + 真机组级项覆盖，不假装单测已验。
- 版本号 `0.2.157 → 0.2.158`，同签名可覆盖安装。
