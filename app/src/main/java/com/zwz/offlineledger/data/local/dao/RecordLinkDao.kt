package com.zwz.offlineledger.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.zwz.offlineledger.data.local.entity.RecordLinkGroupEntity
import com.zwz.offlineledger.data.local.entity.RecordLinkMemberEntity

/** 第 198 批：按 (组, 成员) 查出的扁平关联行，供 UI / 转换器使用。 */
data class RecordLinkFlatRow(
    val groupId: Long,
    val groupKey: String,
    val kind: String,
    val status: String,
    val createdAt: Long,
    val recordId: Long,
    val role: String,
    val sortOrder: Int
)

/** 第 198 批：关联候选行（同投资账户、时间更早、组未 CLOSED 的买入行）。 */
data class LinkBuyCandidateRow(
    val recordId: Long,
    val amountCents: Long,
    val localDate: Int,
    val timestamp: Long,
    val description: String,
    val counterparty: String,
    /** 尚未入组（第一个组待建）时为 null；attachInvestmentLot 会为它建组并写 BUY。 */
    val groupId: Long?,
    val groupKey: String?
)

@Dao
interface RecordLinkDao {

    @Insert suspend fun insertGroup(g: RecordLinkGroupEntity): Long
    @Insert suspend fun insertMembers(m: List<RecordLinkMemberEntity>)
    @Insert suspend fun insertGroups(g: List<RecordLinkGroupEntity>)

    @Query("SELECT * FROM record_link_groups ORDER BY id ASC")
    suspend fun allGroups(): List<RecordLinkGroupEntity>

    @Query("SELECT * FROM record_link_members ORDER BY groupId ASC, sortOrder ASC, recordId ASC")
    suspend fun allMembers(): List<RecordLinkMemberEntity>

    @Query("DELETE FROM record_link_groups")
    suspend fun clearGroups()
    @Query("DELETE FROM record_link_members")
    suspend fun clearMembers()

    @Query("""SELECT g.id AS groupId, g.groupKey AS groupKey, g.kind AS kind,
                     g.status AS status, g.createdAt AS createdAt,
                     m.recordId AS recordId, m.role AS role, m.sortOrder AS sortOrder
                FROM record_link_groups g JOIN record_link_members m ON m.groupId = g.id
               ORDER BY g.id ASC, m.sortOrder ASC, m.recordId ASC""")
    suspend fun allFlat(): List<RecordLinkFlatRow>

    /** 一条记录所属的全部组（详情页按 kind 分流展示的单一入口）。 */
    @Query("""SELECT g.id AS groupId, g.groupKey AS groupKey, g.kind AS kind,
                     g.status AS status, g.createdAt AS createdAt,
                     m.recordId AS recordId, m.role AS role, m.sortOrder AS sortOrder
                FROM record_link_groups g JOIN record_link_members m ON m.groupId = g.id
               WHERE g.id IN (SELECT groupId FROM record_link_members WHERE recordId = :recordId)
               ORDER BY g.id ASC, m.sortOrder ASC, m.recordId ASC""")
    suspend fun groupsOfRecord(recordId: Long): List<RecordLinkFlatRow>

    /** 同组指定 role 的记录 id（6 处业务查询的统一底座）。 */
    @Query("""SELECT m.recordId FROM record_link_members m
                JOIN record_link_groups g ON g.id = m.groupId
               WHERE g.kind = :kind AND m.role = :role
                 AND m.groupId IN (SELECT groupId FROM record_link_members WHERE recordId = :recordId)""")
    suspend fun siblingsOf(recordId: Long, kind: String, role: String): List<Long>

    /** 指定组指定 role 的记录 id。 */
    @Query("""SELECT m.recordId FROM record_link_members m
               WHERE m.groupId = :groupId AND m.role = :role
               ORDER BY m.sortOrder ASC, m.recordId ASC""")
    suspend fun membersOfGroup(groupId: Long, role: String): List<Long>

    @Query("SELECT * FROM record_link_groups WHERE groupKey = :key LIMIT 1")
    suspend fun groupByKey(key: String): RecordLinkGroupEntity?

    @Query("UPDATE record_link_groups SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("DELETE FROM record_link_members WHERE recordId = :recordId AND role = :role")
    suspend fun removeRole(recordId: Long, role: String)

    /**
     * 第 198 批：INVESTMENT_LOT 关联候选。
     * 时间严格更早（同日比 timestamp）、同投资账户、组 status = OPEN、未归档账户；
     * MUST NOT firstOrNull / 自动挑 / 整批拒。
     *
     * 入口冷启动修复：MUST 从 records 出发 LEFT JOIN 关联表，未入组的买入行
     * 也要能当候选；否则「没有第一个组 → 没有 BUY 候选 → 按钮不显示 → 建不了组」
     * 形成冷启动死锁，使用者在详情页找不到任何关联入口。
     * attachInvestmentLot 会为未入组的候选行建第一组并写 BUY 角色。
     */
    @Query("""
        SELECT r.id AS recordId, r.amountCents AS amountCents, r.localDate AS localDate,
               r.timestamp AS timestamp, COALESCE(r.description, '') AS description,
               COALESCE(r.counterparty, '') AS counterparty,
               g.id AS groupId, g.groupKey AS groupKey
          FROM records r
          JOIN accounts a ON a.id = r.toAccountId
          LEFT JOIN record_link_members m ON m.recordId = r.id AND m.role = 'BUY'
          LEFT JOIN record_link_groups g ON g.id = m.groupId AND g.kind = 'INVESTMENT_LOT'
         WHERE r.type = 'INVESTMENT' AND r.toAccountId = :investAccountId
           AND r.id <> :selfId
           AND a.isArchived = 0
           AND (g.status IS NULL OR g.status = 'OPEN')
           AND (r.localDate < :localDate OR (r.localDate = :localDate AND r.timestamp < :timestamp))
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
    """)
    suspend fun linkBuyCandidates(
        investAccountId: Long, localDate: Int, timestamp: Long, selfId: Long
    ): List<LinkBuyCandidateRow>
}
