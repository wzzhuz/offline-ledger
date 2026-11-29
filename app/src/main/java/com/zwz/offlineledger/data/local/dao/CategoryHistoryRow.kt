package com.zwz.offlineledger.data.local.dao

import androidx.room.ColumnInfo

/** 第 97 批：按对方查最近分类用的只读投影。 */
data class CategoryHistoryRow(
    @ColumnInfo(name = "categoryId") val categoryId: Long?,
    @ColumnInfo(name = "rootCategoryId") val rootCategoryId: Long?,
    @ColumnInfo(name = "counterparty") val counterparty: String,
)
