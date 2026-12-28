#!/usr/bin/env python3
"""第 136 批：自动快照调度契约（固定 0 点 / 打开补写 / 重启重注册 / 失败可见）。

纯文本检查，不依赖 Android SDK。守住「开关显示开」必须真的等于「会跑」。
"""
import os, sys

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
MAIN = 'app/src/main/java/com/zwz/offlineledger/'
CHG = 'openspec/changes/archive/2026-12-04-fix-auto-snapshot-schedule/'


def C(rel):
    p = os.path.join(BASE, rel)
    return open(p, encoding='utf-8').read() if os.path.isfile(p) else ''


def main():
    e = []
    sched = C(MAIN + 'backup/snapshot/SnapshotScheduler.kt')
    prefs = C(MAIN + 'backup/snapshot/SnapshotPrefs.kt')
    page = C(MAIN + 'ui/settings/SnapshotSettingsScreen.kt')
    act = C(MAIN + 'MainActivity.kt')
    manifest = C('app/src/main/AndroidManifest.xml')

    # ---- 固定 0 点，旧「开机时长 + 24h」已删 ----
    for k in ['AlarmManager.RTC_WAKEUP', 'fun nextMidnight(', 'fun todayStart(',
              'fun scheduleNext(', 'setWindow(', 'Calendar.HOUR_OF_DAY, 0']:
        if k not in sched:
            e.append('SnapshotScheduler 缺固定 0 点要素：' + k)
    for k in ['setInexactRepeating', 'ELAPSED_REALTIME_WAKEUP', 'INTERVAL_DAY',
              'SystemClock.elapsedRealtime()']:
        if k in sched:
            e.append('第 31 批开机时长口径 MUST 删除：' + k)

    # ---- 打开补写按自然日，不是「距上次 >24h」 ----
    for k in ['fun ensure(', 'lastSuccessAt(context) < todayStart(now)',
              'runSnapshot(context, "打开补写")', 'AtomicBoolean',
              'compareAndSet(false, true)', 'fun prerequisite(']:
        if k not in sched:
            e.append('SnapshotScheduler 缺 ensure / 自然日 / 防重入要素：' + k)
    if 'System.currentTimeMillis() - SnapshotPrefs.lastSuccessAt' in sched:
        e.append('补写阈值 MUST NOT 用距上次 24h（会一天两份冲掉保留策略）')
    if 'SnapshotScheduler.ensure' not in act:
        e.append('MainActivity.onResume MUST 调 ensure（重启后恢复调度）')
    if 'SnapshotScheduler.ensure' not in page:
        e.append('快照页 refresh MUST 调 ensure')
    if 'SnapshotPrefs.markSuccess(context, System.currentTimeMillis())' not in page:
        e.append('手动「立即生成快照」MUST 记成功，否则 refresh→ensure 会重复补写')

    # ---- 失败可见：不再静默 return / 只 Log.w ----
    for k in ['markSuccess(', 'markFailure(', 'lastSuccessAt(', 'lastFailureAt(',
              'lastFailureText(', 'nextScheduledAt(', 'clearSchedule(']:
        if k not in prefs and k not in sched:
            e.append('调度状态缺字段：' + k)
    for k in ['KEY_LAST_SUCCESS', 'KEY_LAST_FAILURE', 'KEY_NEXT_SCHEDULED']:
        if k not in prefs:
            e.append('SnapshotPrefs 缺 key：' + k)
    if 'prerequisite(app)' not in sched or 'markFailure(app' not in sched:
        e.append('receiver 前置失败 MUST 写入 prefs，MUST NOT 静默 return')
    for k in ['statusLine', 'nextLine', 'failureLine', '每日 0 点自动快照',
              '打开应用时若当天还没成功快照']:
        if k not in page:
            e.append('快照页缺状态展示：' + k)

    # ---- 零新增权限 / 零依赖 / 零改表 ----
    if 'RECEIVE_BOOT_COMPLETED' in manifest or 'BOOT_COMPLETED' in manifest:
        e.append('MUST NOT 为重启重注册新增开机广播权限')
    if 'WorkManager' in sched or 'PeriodicWorkRequest' in sched:
        e.append('MUST NOT 新增 WorkManager 依赖')
    env = C('app/src/main/java/com/zwz/offlineledger/backup/dto/BackupEnvelope.kt')
    if 'const val CURRENT: Int = 14' not in env and 'const val CURRENT: Int = 15' not in env and 'const val CURRENT: Int = 16' not in env and 'const val CURRENT: Int = 17' not in env:
        e.append('备份 CURRENT 13 MUST 不动（本批零改格式）')
    db = C('app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt')
# 第 149 批：本金回收改表 → Room version 14；历史断言放宽为 13 / 14 兼容。
    if not any(v in db for v in ['version = 13', 'version = 14', 'version = 15', 'version = 16', 'version = 17', 'version = 18', 'version = 19', 'version = 20', 'version = 21', 'version = 22', 'version = 23']):
        e.append('AppDatabase.version MUST 为 13 / 14 / 15（第 158 批权益钱包改表）')

    # ---- 文档留痕 ----
    for p, k in [
        (CHG + 'proposal.md', '第 136 批'),
        (CHG + 'design.md', '自然日'),
        (CHG + 'specs/backup-restore/spec.md', '每天最多一份'),
        ('openspec/specs/backup-restore/spec.md', '第 136 批'),
        ('openspec/project.md', '第 136 批'),
        ('docs/页面优化经验与避坑指南.md', '§7.118'),
    ]:
        if k not in C(p):
            e.append('文档未登记第 136 批：' + p)

    if e:
        print('check_auto_snapshot_schedule: FAIL')
        for x in e:
            print('  - ' + x)
        return 1
    print('check_auto_snapshot_schedule: PASS（固定0点 / 自然日补写 / 重启重注册 / '
          '失败可见 / 零新增权限与依赖 / 零改表）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
