# backup-restore delta：自动快照触发时机（第 136 批）

## ADDED Requirement: 自动快照 SHALL 固定在每日 0 点并可由前台 ensure 补写

自动快照的调度 SHALL 满足：

1. **固定基准**：SHALL 使用 `RTC_WAKEUP` 对齐**本地时区次日 0 点**，
   MUST NOT 再使用 `ELAPSED_REALTIME_WAKEUP` 的「开机时长 + 24h」基准。
   每次触发后 SHALL 重排下一个 0 点，MUST NOT 因一次写失败让闹钟链断掉。
2. **重启恢复**：系统 SHALL 在 `MainActivity.onResume` 与自动快照页刷新时调用
   幂等 `ensure()`；闹钟计划时间过期（重启 / 强停丢失）时 SHALL 重排。
   MUST NOT 为此注册 `RECEIVE_BOOT_COMPLETED` 或新增任何权限、Gradle 依赖。
3. **打开补写**：`ensure()` 发现**本自然日（本地 0 点起）尚无成功快照**时
   SHALL 异步补写一份。判定 MUST 按自然日而非「距上次成功 > 24h」——
   后者与固定 0 点组合会一天两份、冲掉「保留 7 份」语义。
   **每天最多一份**；同日反复打开 MUST NOT 重复生成。
4. **防重入**：定时广播与打开补写 SHALL 共用单一写入口并进程内防重入，
   MUST NOT 并发写两份。
5. **失败可见**：三道前置（开关 / 目录 / 口令解密）失败 SHALL 记录时间与原因，
   页面 SHALL 显示「上次成功 / 下次预计 / 上次失败」三行短句。
   MUST NOT 静默 `return` 或只写 `Log.w`。
6. **状态不下发**：调度状态 SHALL 只存本机偏好，
   MUST NOT 写进加密备份 payload；换机后首次打开自然补一份。

**理由**：第 31 批的 `ELAPSED_REALTIME_WAKEUP` 闹钟不跨重启持久，而
`auto_enabled` 存在 SharedPreferences —— 重启后开关仍显示「开」却再也不触发，
比「打开 App 不备份」更危险。固定 0 点还让恢复边界清晰：
恢复一份快照后，使用者能明确知道「0 点之后的数据需要补录」。

##### Scenario: 打开应用发现当天漏了

- **GIVEN** 自动快照开启、昨日 0 点成功过一份，今日 0 点设备关机未触发
- **WHEN** 今日首次打开应用
- **THEN** 重排下一个 0 点，并补写恰好 1 份今日快照
- **AND** 同日再次打开不产生第 2 份，目录仍遵守保留最近 7 份
- **AND** 页面「上次成功」更新为本次时间

##### Scenario: 重启后调度不死

- **GIVEN** 自动快照开启且已排次日 0 点
- **WHEN** 设备重启后再次打开应用
- **THEN** `ensure()` 检测到计划时间过期并重排
- **AND** 页面「下次预计」显示新的次日 00:00，MUST NOT 出现「开关显示开但无闹钟」

##### Scenario: 口令解密失败不再静默

- **GIVEN** 自动快照开启，但 AndroidKeystore 条目丢失导致 `loadPassphrase()` 返回 null
- **WHEN** 定时触发或打开应用
- **THEN** 不写快照，页面显示「上次失败：… · 快照口令解密失败，请重新记住口令」
- **AND** 闹钟仍已重排下一个 0 点，恢复口令后自动继续

### 不变契约（留痕）

`SecureBackupCodec` 加密 / SHA-256 校验 / 保留最近 7 份 /
`.tmp → 回读校验 → rename` 原子写 / SAF 目录持久化授权 / 恢复流程 /
加密备份 payload / 备份 `CURRENT 13` / 表结构 `AppDatabase.version 13`
SHALL 全部保持第 135 批行为。本批只改调度，零改表、零改格式。
