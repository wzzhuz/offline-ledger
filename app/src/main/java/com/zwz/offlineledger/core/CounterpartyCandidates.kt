package com.zwz.offlineledger.core

/**
 * 第 175 批：收款方候选的「不再推荐」隐藏过滤，唯一纯 JVM 出口。
 *
 * DAO（distinctCounterparties / searchCounterparties）已按最近使用时间倒序并去重，
 * 这里只做保序过滤：MUST NOT 重排、MUST NOT 二次去重、MUST NOT 引入时间窗。
 * 常用与联想两条候选流 SHALL 共用本函数，避免「常用过滤了、联想没过滤」的半套行为。
 * 隐藏名单只存 LedgerPrefs（SharedPreferences），不进 Room / 备份 DTO / CSV / Migration。
 */
object CounterpartyCandidates {
    fun applyHidden(items: List<String>, hidden: Set<String>): List<String> =
        items.filter { it.trim() !in hidden }
}
