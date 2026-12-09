package com.zwz.offlineledger.ui.components

import com.zwz.offlineledger.data.local.dao.DrillRow
import com.zwz.offlineledger.data.local.dao.RecordRow

/**
 * 第 168 批：流水列表行的**唯一公共数据类**。
 *
 * MUST NOT 为了统一去改 22 字段的 `RecordRow` 或 18 字段的 `DrillRow`
 * （会动明细 Tab Paging 的投影）。两套 DAO 各查各的，边界处一次性转换，
 * 与第 167 批「边界归一化 + 显式三态」同构，不引入哨兵值、不改 SQL 结果集。
 */
data class RecordListRow(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val localDate: Int,
    val timestamp: Long,
    val note: String,
    val categoryName: String?,
    val counterparty: String,
    val description: String,
    val fromAccountName: String?,
    val fromAccountLast4: String?,
    val toAccountName: String?,
    val toAccountLast4: String?,
    val discountCents: Long?,
    val feeCents: Long?,
    val tagNames: String? = null
)

/** 明细页 / 账户流水用的 `RecordRow` → 公共行。 */
fun RecordRow.toListRow(): RecordListRow = RecordListRow(
    id = id, type = type, amountCents = amountCents, localDate = localDate,
    timestamp = timestamp, note = note, categoryName = categoryName,
    counterparty = counterparty, description = description,
    fromAccountName = fromAccountName, fromAccountLast4 = fromAccountLast4,
    toAccountName = toAccountName, toAccountLast4 = toAccountLast4,
    discountCents = discountCents, feeCents = feeCents, tagNames = tagNames
)

/** 统计分类下钻用的 `DrillRow` → 公共行（DrillRow 不带标签快照）。 */
fun DrillRow.toListRow(): RecordListRow = RecordListRow(
    id = id, type = type, amountCents = amountCents, localDate = localDate,
    timestamp = timestamp, note = note, categoryName = categoryName,
    counterparty = counterparty, description = description,
    fromAccountName = fromAccountName, fromAccountLast4 = fromAccountLast4,
    toAccountName = toAccountName, toAccountLast4 = toAccountLast4,
    discountCents = discountCents, feeCents = feeCents, tagNames = null
)
