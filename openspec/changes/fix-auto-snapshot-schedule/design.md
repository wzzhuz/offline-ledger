# 设计：自动快照调度修复（第 136 批）

## 1. 触发时机从「开机时长」改成「本地自然日 0 点」

`RTC_WAKEUP` + `setWindow(nextMidnight(), 30min, pi)`，receiver 每次触发先
`scheduleNext()` 自我重排下一个 0 点。用**本地时区 `Calendar`** 而非硬编码 UTC+8，
使用者改时区也正确；系统 Doze 可把窗口后移，但基准始终是 0 点。

不用 `setExactAndAllowWhileIdle`：固定 0 点后台写不需要精确唤醒，
30 分钟柔性窗口更省电。

## 2. 重启 / 强停后怎么恢复（零新增权限）

不注册 `RECEIVE_BOOT_COMPLETED`（坚持零新增权限），靠两个前台入口调 `ensure`：

- `MainActivity.onResume()` —— 覆盖冷启动与热启动
- 自动快照页 `refresh()` —— 使用者来看状态时也补

`ensure` 做两件事，都幂等：

1. `nextScheduledAt <= now`（闹钟过期 / 重启丢了）→ 重排下一个 0 点
2. `lastSuccessAt < todayStart(now)`（本自然日无成功）→ 异步补写一份

`auto_enabled=false` 时 `ensure` 直接 return，`disable()` 仍 `am.cancel` + 清计划时间。

## 3. 防重入

0 点广播与「打开 App」可能同时到达，二者若都看到 `lastSuccessAt` 未更新会写两份。
`AtomicBoolean running` + `compareAndSet` 让 `runSnapshot` 同一进程只跑一次；
receiver 与补写共用这一个写入口，不复制写逻辑。

## 4. 失败不再静默

`prerequisite()` 把三道旧 `return` 换成可展示的原因：
「自动快照已关闭 / 尚未选择快照目录 / **快照口令解密失败，请重新记住口令**」。
第三道最隐蔽：AndroidKeystore 解密失败会让 `loadPassphrase()` 返回 null，
旧实现直接 return，页面却显示「已开启」。

`markSuccess` 清掉上一次失败，`markFailure` 记时间与原因；
页面三行短句显示 上次成功 / 下次预计 / 上次失败，并补一句
「打开应用时若当天还没成功快照，会补一份；每天最多一份。」——
正是对使用者这次疑问的直接回答。

调度状态只存本机 `SharedPreferences`，**MUST NOT 进加密备份 payload**：
换机 / 重装后 `lastSuccessAt` 从 0 开始，首次打开自然补一份，语义正确。

## 5. 已知限制（本批不修，登记）

- `goAsync()` 广播约 10 秒窗口，超大账本定时导出可能被系统掐断。
  但「打开 App 补写」走普通协程无此限制，且会记失败原因，形成兜底。
- `setWindow` 在 Doze 下可能延迟到 0 点之后，不是硬实时。
- 不开 App 就不会恢复调度；这是「零新增开机权限」的自觉取舍。

## 6. 考虑过的其他方案

| 方案 | 否决理由 |
|---|---|
| 每次打开 App 都写一份 | 一天开 20 次生成 20 份，直接冲掉「保留 7 份」 |
| 补写用「距上次 > 24h」 | 与固定 0 点组合会一天两份（见 proposal） |
| 记一笔 / 导入后触发 | 写路径太多，节流难，且不是使用者疑惑的场景 |
| 注册 `BOOT_COMPLETED` | 新增权限，破坏零权限口径；App 启动 ensure 已够 |
| 引入 WorkManager | 新增 Gradle 依赖，AlarmManager 已能覆盖 |
| `setExactAndAllowWhileIdle` | 固定 0 点不需要精确唤醒，徒增耗电 |


## 7. 实现期发现并修掉的一处重复写

初版只在 `runSnapshot` 里 `markSuccess`，但 `writeNow()`（手动「立即生成快照」）
走的是另一条直接调 `SnapshotWriter.write` 的路径，成功后只 `refresh()`。
而本批 `refresh()` 会 `ensure()` → 发现 `lastSuccessAt = 0 < todayStart` →
**立刻又补写一份**，手动一次变两份。

修法：`writeNow` 成功写 `markSuccess`、失败写 `markFailure`；
静态脚本加断言锁住。教训：**新增「按状态补写」逻辑时，必须把所有成功写入口
都收敛到同一个状态标记**，不能只改自己新加的那条路径。这与第 128 批
「来源字段丢在普通编辑路径、结果页一键改分类却不丢」是同一类坑。


---

## 8. 第 136 批交付结果（12.4）

实现 `b9887573`（39 文件 / 5 新增），push CI `47251062419` 全绿
（**单次提交、无修复**），release `47251764366` 全绿，tag `v0.2.115`，
附件 3,739,280 B，坚果云上传 success。

**新增脚本挂 CI 的正确姿势**：`check_auto_snapshot_schedule.py` 是独立契约，
必须插进 build / release 两个 workflow。严格复制相邻行的 **10 空格**缩进，
插入后本地 `yaml.safe_load` 两文件验证 + `check_workflow_syntax.py` 通过，
没有重蹈第 131 批「4 空格盲插导致 YAML 解析失败」的坑。
第 135 批「能复用就别插行」是**优先**策略，不是禁令；本批独立主题仍需插行，
按已验证的缩进规则做即可。

**语法自查用不落盘 `compile(open(p).read(), p, 'exec')`**：
第 135 批 `py_compile` 落盘 `.pyc` 被全量快照误推到远端的坑没再踩，
本批新增文件数严格等于预期 5（四件套 + 静态脚本）。
