package com.zwz.offlineledger.core.time

import java.time.Instant

/**
 * 第 99 批：只读交易详情的时间文本，纯 JVM、零 Android 依赖。
 *
 * 自动记账 / CSV / Firefly 导入的记录带秒级原文时间（支付宝给到
 * `2026-11-26 17:45:47`），核对支付凭证时 MUST 显示到秒；手动记一笔的
 * timestamp 是「打开编辑器那一刻」，秒没有业务含义，仍显示到分钟，
 * MUST NOT 造出假精度。是否带秒由调用方按 importSource 判断。
 */
object RecordTimeText {

    fun detail(timestamp: Long, withSeconds: Boolean): String {
        val z = Instant.ofEpochMilli(timestamp).atZone(LedgerClock.zoneId)
        return if (withSeconds) {
            "%04d-%02d-%02d %02d:%02d:%02d".format(
                z.year, z.monthValue, z.dayOfMonth, z.hour, z.minute, z.second
            )
        } else {
            "%04d-%02d-%02d %02d:%02d".format(
                z.year, z.monthValue, z.dayOfMonth, z.hour, z.minute
            )
        }
    }
}
