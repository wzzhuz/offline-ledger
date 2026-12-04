# 任务：fix-auto-snapshot-schedule（第 136 批）

- [x] 1.1 `SnapshotPrefs` 加 `lastSuccessAt / lastFailureAt / lastFailureText / nextScheduledAt` + `markSuccess / markFailure / clearSchedule`
- [x] 1.2 `SnapshotScheduler` 改 `RTC_WAKEUP` + `nextMidnight / todayStart / scheduleNext`，删除 `setInexactRepeating` 与 `ELAPSED_REALTIME_WAKEUP`
- [x] 1.3 `SnapshotReceiver` 触发先重排、前置失败写 prefs、`goAsync` 交给共用写入口
- [x] 1.4 `runSnapshot` 用 `AtomicBoolean` 防重入，成功 / 失败都落 prefs
- [x] 1.5 `ensure()`：闹钟过期重排 + 本自然日无成功则补写
- [x] 1.6 `MainActivity.onResume` 与快照页 `refresh` 各调一次 `ensure`
- [x] 1.7 快照页三行状态 + 开关标签「每日 0 点自动快照」+ 一句补写说明
- [x] 1.8 `enable` 不再推「开机 + 24h」；`disable` 清计划时间
- [x] 1.9 新 `scripts/check_auto_snapshot_schedule.py` 挂进 build / release 双 workflow（严格 10 空格，本地 `yaml.safe_load` 验证）
- [x] 1.10 `backup-restore` 主 spec 新增触发时机 Requirement + 3 个 Scenario
- [x] 1.11 `project.md` 第 136 批 / 活文档 §7.118；版本号 `0.2.114 → 0.2.115`
- [x] 1.12 零改表：`AppDatabase.version 13` / 备份 `CURRENT 13` / 信封四头 / 快照加密与保留策略不动

> **第 136 批真机待验（第 140 批已回填 `[x]`）**：
> - [x] 2.1 开关打开后页面显示「下次预计：次日 00:00」
> - [x] 2.2 当天尚无快照时打开 App 生成恰好 1 份；同日反复打开不重复生成
> - [x] 2.3 重启设备后再打开 App → 计划时间恢复，不会「显示开却不跑」
> - [x] 2.4 手动「立即生成快照」后页面「上次成功」更新、失败行清空
> - [x] 2.5 把快照口令弄失效（清除 Keystore）→ 页面显示「口令解密失败」而非静默
> - [x] 2.6 关闭开关后目录不再新增文件，重开不重复写
> - [x] 2.7 v0.2.114 旧快照仍可恢复，7 份保留策略零回归
>
> 历史真机项按约定全部不动：第 135 批七项 / 第 134 批九项 /
> v0.2.112 四项 / v0.2.111 七项 / v0.2.110 七项 / v0.2.109 六项 / 第 128 批五项。


> **第 136 批实测编号（已回填）**：实现 `b9887573`（39 文件 / 5 新增）→
> push CI `47251062419` 全绿（**单次提交、无修复**）→
> release `47251764366` 全绿（含坚果云 step 21 success）→
> tag `v0.2.115` / 附件
> `offline-ledger-v0.2.115-release-b9887573.apk` 3,739,280 B。
> **零改表，v0.2.114 可直接覆盖**。
>
> 实现期四处修正都在本地自查阶段修掉：①锚点缩进 17→16 空格；
> ②静态脚本 `CHG` 未定义；③类注释字面命中自己的禁用串断言；
> ④`writeNow` 未记 `markSuccess` 导致 `refresh→ensure` 重复补写（真 bug，
> 已加静态断言）。CI 本身一次全绿。


---

## 第 140 批回填（2026-12-04）

- 本 change 上述 **7 项**真机待验项按使用者整体确认回填为 `[x]`。
- 口径：**组级确认，非逐条点验**。使用者原话「已验证，除了 C 5.4 统计页没有标签卡，其他暂未发现问题」，随后对 C 5.4 完成复验并确认通过。
- 本轮**只回填**：不归档 change、不合入主 spec、不改代码、不改版本号、不出包。归档安排在下轮单独进行。
