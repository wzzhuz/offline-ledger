package com.zwz.offlineledger.backup.snapshot

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zwz.offlineledger.ui.LedgerDi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 第 136 批：每日 0 点固定快照 + 打开应用补写 + 重启后重注册。
 *
 * 第 31 批原实现是「开机时长基准的不精确重复闹钟（间隔一天）」：
 * 首次要等 24h、时间随开机时刻漂移、AlarmManager 不跨重启持久，而
 * `auto_enabled` 存在 SharedPreferences 里 → 重启后开关仍显示「开」但再也不触发。
 * 本批改为 RTC_WAKEUP 对齐本地次日 0 点、触发后自我重排、由 App 前台 ensure 补回。
 * AlarmManager 是 framework 能力：零新增依赖、零新增权限（不注册 BOOT_COMPLETED）。
 */
class SnapshotReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (!SnapshotPrefs.autoEnabled(app)) return
        // 先把下一个 0 点排上：一次写失败 / 口令失效也不能让闹钟链断掉。
        SnapshotScheduler.scheduleNext(app)
        val reason = SnapshotScheduler.prerequisite(app)
        if (reason != null) {
            SnapshotPrefs.markFailure(app, System.currentTimeMillis(), reason)
            return
        }
        val pending = goAsync()
        SnapshotScheduler.runSnapshot(app, "定时", pending)
    }
}

object SnapshotScheduler {

    private const val REQUEST = 7717
    private const val WINDOW_MS = 30L * 60L * 1000L
    /** 进程内防重入：0 点广播与「打开 App 补写」可能同时到达。 */
    private val running = AtomicBoolean(false)

    private fun operation(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, SnapshotReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** 本地时区今天 0 点。固定边界让「恢复后从何时开始补录」一目了然。 */
    fun todayStart(now: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** 本地时区次日 0 点。 */
    fun nextMidnight(now: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply {
            timeInMillis = todayStart(now)
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

    /** 固定每日 0 点（30 分钟柔性窗口，Doze 下由系统合并，基准仍是 0 点）。 */
    fun scheduleNext(context: Context) {
        val at = nextMidnight()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, operation(context))
        SnapshotPrefs.setNextScheduledAt(context, at)
    }

    /** 三道前置不再静默 return：返回可展示的失败原因。 */
    fun prerequisite(context: Context): String? = when {
        !SnapshotPrefs.autoEnabled(context) -> "自动快照已关闭"
        SnapshotPrefs.treeUri(context) == null -> "尚未选择快照目录"
        SnapshotPrefs.loadPassphrase(context) == null -> "快照口令解密失败，请重新记住口令"
        else -> null
    }

    fun enable(context: Context) {
        // 不再把首次触发推到「开机时长 + 24h」，也不因反复拨开关一直推迟。
        scheduleNext(context)
    }

    fun disable(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(operation(context))
        SnapshotPrefs.clearSchedule(context)
    }

    /**
     * 幂等：MainActivity.onResume 与自动快照页 refresh 都调。
     *
     * 1) 闹钟过期（重启 / 强停丢了）→ 重排下一个 0 点；
     * 2) **本自然日**尚无成功快照 → 补写一份（不是「距上次 >24h」）。
     *
     * 按自然日判定：0 点没触发时当天首次打开就补（比等 24h 更早），
     * 补完后当天再打开不重复，每天最多一份，7 份保留 = 7 个完整自然日。
     */
    fun ensure(context: Context) {
        if (!SnapshotPrefs.autoEnabled(context)) return
        val reason = prerequisite(context)
        if (reason != null) {
            SnapshotPrefs.markFailure(context, System.currentTimeMillis(), reason)
            return
        }
        val now = System.currentTimeMillis()
        if (SnapshotPrefs.nextScheduledAt(context) <= now) scheduleNext(context)
        if (SnapshotPrefs.lastSuccessAt(context) < todayStart(now)) {
            runSnapshot(context, "打开补写")
        }
    }

    /** receiver 与打开补写共用同一写入口；失败写进 prefs，不只 Log.w。 */
    internal fun runSnapshot(
        context: Context,
        trigger: String,
        pending: BroadcastReceiver.PendingResult? = null
    ) {
        if (!running.compareAndSet(false, true)) {
            pending?.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val pass = SnapshotPrefs.loadPassphrase(context)
                    ?: error("快照口令解密失败，请重新记住口令")
                SnapshotWriter.write(
                    context, LedgerDi.entryPoint(context).ledgerRepository(), pass
                )
                SnapshotPrefs.markSuccess(context, System.currentTimeMillis())
            } catch (e: Exception) {
                SnapshotPrefs.markFailure(
                    context, System.currentTimeMillis(),
                    e.message ?: e.javaClass.simpleName
                )
                android.util.Log.w("AutoSnapshot", "快照失败（$trigger）", e)
            } finally {
                running.set(false)
                pending?.finish()
            }
        }
    }
}
