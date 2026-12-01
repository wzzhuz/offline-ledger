package com.zwz.offlineledger.ui.detail

import com.zwz.offlineledger.core.time.LedgerClock
import com.zwz.offlineledger.ui.stats.StatsDrillRange

/**
 * 第 105 批 4A：账户详情「查看全部流水」进入明细页的**唯一筛选出口**。
 *
 * 第 69 批 Q6A 拆掉的是「统计页 → LedgerApp 三组回调 → 明细 VM」那种散落注入，
 * 静态脚本因此锁住 LedgerApp 里不得出现 `detailVm.filterBy...`。
 * 本批是账户详情独立页主动发起的跳转，收敛到这个显式出口：
 * 调用方只传账户三元组，周期与单一 `filterByAccount` 出口都在这里，
 * MUST NOT 把筛选逻辑散回 LedgerApp 的 lambda。
 *
 * 周期取 19000101~99991231（不限时间），解开账户详情页 200 条内嵌列表的上限；
 * 与统计下钻共用 `DetailViewModel.filterByAccount`，零新增 SQL 出口。
 */
object DetailFilterLauncher {

    fun forAccount(
        vm: DetailViewModel,
        accountId: Long,
        displayName: String,
        currencyCode: String?
    ) {
        val yearMonth = LedgerClock.fromEpochMilli(System.currentTimeMillis()).yearMonth
        vm.filterByAccount(
            accountId,
            displayName,
            StatsDrillRange(
                yearMonth = yearMonth,
                fromDate = 19000101,
                toDate = 99991231,
                label = "全部"
            ),
            currencyCode
        )
    }
}
