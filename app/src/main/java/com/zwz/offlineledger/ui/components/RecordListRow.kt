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
    val tagNames: String? = null,
    /** 第 190 批：投资方向（1 投入 / -1 收回 / 0 非投资行），只读派生。 */
    val investmentDirection: Int = 0,
    /** 第 190 批：本金快照，供列表副行显示收益 / 亏损。 */
    val principalCents: Long? = null,
    /** 第 201 批：所属 INVESTMENT_LOT 组状态（OPEN / CLOSED / null），只读派生。 */
    val lotStatus: String? = null
)

/** 明细页 / 账户流水用的 `RecordRow` → 公共行。 */
fun RecordRow.toListRow(): RecordListRow = RecordListRow(
    id = id, type = type, amountCents = amountCents, localDate = localDate,
    timestamp = timestamp, note = note, categoryName = categoryName,
    counterparty = counterparty, description = description,
    fromAccountName = fromAccountName, fromAccountLast4 = fromAccountLast4,
    toAccountName = toAccountName, toAccountLast4 = toAccountLast4,
    discountCents = discountCents, feeCents = feeCents, tagNames = tagNames,
    investmentDirection = investmentDirection,
    principalCents = principalCents,
    lotStatus = lotStatus
)

/** 统计分类下钻用的 `DrillRow` → 公共行（DrillRow 不带标签快照）。 */
fun DrillRow.toListRow(): RecordListRow = RecordListRow(
    id = id, type = type, amountCents = amountCents, localDate = localDate,
    timestamp = timestamp, note = note, categoryName = categoryName,
    counterparty = counterparty, description = description,
    fromAccountName = fromAccountName, fromAccountLast4 = fromAccountLast4,
    toAccountName = toAccountName, toAccountLast4 = toAccountLast4,
    discountCents = discountCents, feeCents = feeCents, tagNames = null,
    // 第 190 批：统计下钻的 typeFilter 只取 EXPENSE / INCOME，不会含投资行。
    investmentDirection = 0, principalCents = null
)
