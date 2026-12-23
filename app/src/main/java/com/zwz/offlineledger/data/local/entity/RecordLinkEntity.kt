package com.zwz.offlineledger.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 第 198 批：统一记录关联层（唯一真相）。
 *
 * 主表 records / trash MUST NOT 再保留任何关联列；后续新增关联类型
 * 只动 [RecordLinkRegistry] 与这两张表，主表零改动。
 *
 * [groupKey] 是不依赖自增 id 的稳定键（UUID / 业务键），供加密备份与
 * 全量 CSV 跨库引用；导入后 id 会重排，MUST NOT 用 id 当跨库引用。
 * [status] OPEN / CLOSED：INVESTMENT_LOT 的 CLOSED 即「标记完全取回」，
 * 置位后该买入行从所有关联候选消失，无需再加列。
 */
@Entity(
    tableName = "record_link_groups",
    indices = [Index(value = ["groupKey"], unique = true)]
)
data class RecordLinkGroupEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "groupKey") val groupKey: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "status") val status: String = "OPEN",
    @ColumnInfo(name = "createdAt") val createdAt: Long = 0L
)

/**
 * 组成员。刻意**不声明外键级联**：删除流水到 trash 时成员行保留，
 * 恢复后关联自然还在；关联表自身是唯一真相，不需要逐字段同步。
 */
@Entity(
    tableName = "record_link_members",
    primaryKeys = ["groupId", "recordId"],
    indices = [Index(value = ["recordId"])]
)
data class RecordLinkMemberEntity(
    @ColumnInfo(name = "groupId") val groupId: Long,
    @ColumnInfo(name = "recordId") val recordId: Long,
    @ColumnInfo(name = "role") val role: String,
    @ColumnInfo(name = "sortOrder") val sortOrder: Int = 0
)
