package com.zwz.offlineledger.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.zwz.offlineledger.data.local.entity.InvestmentKnotPointEntity
import com.zwz.offlineledger.data.local.entity.SecurityAnalysisEntity

/**
 * 第 199 批：投资分析层唯一 DAO。
 * 写路径只碰两张独立分析表；[netInCents] 是唯一只读主账本汇总，
 * 与 RecordDao.aggregateAccountDeltas 同款 from/to delta，加截止时刻过滤。
 * MUST NOT 改 aggregateAccountDeltas / StatRules / 12 条聚合 SQL。
 */
@Dao
interface InvestmentAnalysisDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnot(k: InvestmentKnotPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSecurity(s: SecurityAnalysisEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnots(rows: List<InvestmentKnotPointEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSecurities(rows: List<SecurityAnalysisEntity>)

    @Query("SELECT * FROM investment_knot_points WHERE accountId = :accountId ORDER BY knotAt ASC, id ASC")
    suspend fun knotsOf(accountId: Long): List<InvestmentKnotPointEntity>

    @Query("SELECT * FROM security_analysis WHERE accountId = :accountId ORDER BY buyAt ASC, id ASC")
    suspend fun securitiesOf(accountId: Long): List<SecurityAnalysisEntity>

    @Query("SELECT * FROM investment_knot_points ORDER BY accountId ASC, knotAt ASC, id ASC")
    suspend fun allKnots(): List<InvestmentKnotPointEntity>

    @Query("SELECT * FROM security_analysis ORDER BY accountId ASC, buyAt ASC, id ASC")
    suspend fun allSecurities(): List<SecurityAnalysisEntity>

    @Query("DELETE FROM investment_knot_points WHERE id = :id")
    suspend fun deleteKnot(id: Long)

    @Query("DELETE FROM security_analysis WHERE id = :id")
    suspend fun deleteSecurity(id: Long)

    @Query("DELETE FROM investment_knot_points")
    suspend fun clearKnots()

    @Query("DELETE FROM security_analysis")
    suspend fun clearSecurities()

    /**
     * 截止打结点时刻，该证券账户累计净投入（= 账户级成本池余额）。
     * from/to delta 与余额权威算法等价：INVESTMENT 行 from 侧扣 principal，
     * TRANSFER 行 from 侧另扣 fee，to 侧一律 +amountCents。
     * 只读 records，不读分析表 / trash，不产生任何写库。
     */
    @Query(
        """
        SELECT COALESCE(SUM(deltaCents), 0) FROM (
            SELECT -(CASE WHEN type = 'INVESTMENT'
                          THEN COALESCE(principalCents, amountCents)
                          ELSE amountCents + COALESCE(
                              CASE WHEN type = 'TRANSFER' THEN feeCents ELSE 0 END, 0
                          )
                     END) AS deltaCents
              FROM records WHERE fromAccountId = :accountId AND timestamp <= :at
            UNION ALL
            SELECT amountCents AS deltaCents FROM records
             WHERE toAccountId = :accountId AND timestamp <= :at
        )
        """
    )
    suspend fun netInCents(accountId: Long, at: Long): Long

    /** XIRR 现金流：截止时刻账户侧全部搬运流水，时间正序；只读。 */
    @Query(
        """
        SELECT at, deltaCents FROM (
            SELECT timestamp AS at, -(CASE WHEN type = 'INVESTMENT'
                              THEN COALESCE(principalCents, amountCents)
                              ELSE amountCents + COALESCE(
                                  CASE WHEN type = 'TRANSFER' THEN feeCents ELSE 0 END, 0
                              )
                         END) AS deltaCents
              FROM records WHERE fromAccountId = :accountId AND timestamp <= :at
            UNION ALL
            SELECT timestamp AS at, amountCents AS deltaCents FROM records
             WHERE toAccountId = :accountId AND timestamp <= :at
        ) ORDER BY at ASC
        """
    )
    suspend fun cashFlows(accountId: Long, at: Long): List<CashFlowRow>
}

/** 现金流行（时刻 epoch milli，有符号分；派生展示量，不入金额列）。 */
data class CashFlowRow(val at: Long, val deltaCents: Long)
