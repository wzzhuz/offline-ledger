package com.zwz.offlineledger.data.model

/** 纯 JVM 数据模型：不含任何 Android / Room 依赖，供 LedgerEngine 与单测使用。 */
data class LedgerAccount(
    val id: Long,
    val initialBalanceCents: Long,
    val includeInTotal: Boolean = true,
    /** 第 169 批：期初余额起算业务日，纯标注，不参与 LedgerEngine 运算。 */
    val initialBalanceDate: Int? = null
)

data class LedgerRecord(
    val id: Long,
    val type: RecordType,
    val amountCents: Long,
    val fromAccountId: Long?,
    val toAccountId: Long?,
    val categoryId: Long? = null,
    val rootCategoryId: Long? = null,
    val excludeFromStats: Boolean = false,
    /** 第 67 批：仅 TRANSFER 有意义；正数手续费 / 负数转账优惠。 */
    val feeCents: Long? = null,
    /** 第 186 批：仅 INVESTMENT 有意义；本金快照，null 视为等于 amountCents。 */
    val principalCents: Long? = null
)

data class LedgerAdjustment(
    val accountId: Long,
    val deltaCents: Long,
    val active: Boolean = true
)

data class LedgerCategory(
    val id: Long,
    val name: String,
    val type: RecordType,
    val parentId: Long?,
    val level: Int
)
