package com.zwz.offlineledger.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 第 199 批：投资分析层两张独立表。
 * MUST NOT 入流水、MUST NOT 参与统计、MUST NOT 参与余额与净资产重算。
 * 金额一律恒正 Long 分；收益 / 年化只派生不落列。
 */
@Entity(
    tableName = "investment_knot_points",
    indices = [Index(value = ["accountId", "knotAt"])]
)
data class InvestmentKnotPointEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "accountId") val accountId: Long,
    @ColumnInfo(name = "knotAt") val knotAt: Long,
    /** 手填「当前证券账户剩余金额」= 假设此刻全部取回能拿到的钱，恒正分。 */
    @ColumnInfo(name = "remainingCents") val remainingCents: Long,
    @ColumnInfo(name = "note") val note: String = "",
    @ColumnInfo(name = "createdAt") val createdAt: Long = 0L
)

@Entity(
    tableName = "security_analysis",
    indices = [Index(value = ["accountId", "buyAt"])]
)
data class SecurityAnalysisEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "accountId") val accountId: Long,
    /** 股票名称 / 代码，自由文本；不建账户、不进 counterparty 别名表。 */
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "buyAt") val buyAt: Long,
    @ColumnInfo(name = "sellAt") val sellAt: Long? = null,
    @ColumnInfo(name = "buyAmountCents") val buyAmountCents: Long,
    @ColumnInfo(name = "clearAmountCents") val clearAmountCents: Long? = null,
    @ColumnInfo(name = "feeCents") val feeCents: Long = 0L,
    /** 未清仓当前市值（手填），带估值日；MUST NOT 引行情源 / 自动重估。 */
    @ColumnInfo(name = "markValueCents") val markValueCents: Long? = null,
    @ColumnInfo(name = "markAt") val markAt: Long? = null,
    @ColumnInfo(name = "note") val note: String = "",
    @ColumnInfo(name = "createdAt") val createdAt: Long = 0L
)
