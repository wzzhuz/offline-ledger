package com.zwz.offlineledger.backup.csv

/** 第 142 批：全量 CSV 包重建的结果摘要。 */
data class FullCsvRebuildOutcome(
    val accounts: Int,
    val categories: Int,
    val records: Int,
    val tags: Int,
    val budgets: Int,
    val templates: Int,
    val recurringRules: Int,
    val aliases: Int
)

/** 包内稳定键：只由「人可读的名称」组成，不含数据库 rowid。 */
object FullCsvKeys {
    fun account(name: String, cardLast4: String?): String =
        name.trim() + "|" + (cardLast4 ?: "")

    fun category(type: String, parentName: String?, name: String): String =
        if (parentName == null) type + "|" + name.trim()
        else type + "|" + parentName.trim() + "|" + name.trim()

    fun tag(name: String): String = name.trim()

    /** 第 199 批：分析两段的包内稳定键，只由可读字段组成，不含数据库 rowid。 */
    fun knot(accountKey: String, knotAt: Long): String =
        "KP|" + accountKey + "|" + knotAt

    fun security(accountKey: String, name: String, buyAt: Long): String =
        "SA|" + accountKey + "|" + name.trim() + "|" + buyAt
}
