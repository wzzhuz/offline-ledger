package com.zwz.offlineledger.backup.csv

import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.model.AccountType
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 第 186 批：中行「投资类行」双证据识别（纯 JVM，预览前零写库）。
 *
 * 中行银证转账的对方卡号是**券商在银行开的结算卡**，不是分配给使用者的
 * 证券号码（AccountEntity.cardLast4），故 MUST 用 settlementTail4 匹配；
 * 再加交易名称 / 对方户名的证券关键词作第二证据，单证据只进人工确认。
 */
/** 第 188 批：定期互链候选；人工确认前不写库、不改本金建议。 */
data class BocInvestmentLinkScan(
    /** 到期行下标 → 买入行下标（仅唯一候选才给建议）。 */
    val links: Map<Int, Int>,
    /** 按建议覆盖后的完整本金建议，与写库 principalByIndex 必须同源。 */
    val principals: Map<Int, Long>,
    val summary: List<String>
)

data class BocInvestmentScan(
    /** 行下标 → 投资账户 id（仅自动双证据命中）。 */
    val accountIds: Map<Int, Long>,
    /** 购买方向（活期 → 投资账户）行下标；其余为到期 / 清仓方向。 */
    val buyIndexes: Set<Int>,
    /** 行下标 → 本金建议（分）：购买行 = amount，到期行 = 投资账户当前余额。 */
    val principals: Map<Int, Long>,
    /** 只命中关键词 / 多绑定 / 账户已归档，需人工确认（当前版本不自动判）。 */
    val manualRowIndexes: Set<Int>,
    val summary: List<String>
) {
    val rowIndexes: Set<Int> get() = accountIds.keys
}

object BocInvestmentHints {

    /** 与 BocTransferMatcher.tail4 同口径：最长数字串末 4 位。 */
    private val KEYWORDS = listOf("证券", "银证", "基金", "理财", "定期", "存款管理")

    fun tail4(raw: String): String? {
        val digits = Regex("\\d+").findAll(raw).map { it.value }.maxByOrNull { it.length }
            ?: return null
        return if (digits.length >= 4) digits.takeLast(4) else null
    }

    fun tails(settlementTail4: String?): List<String> =
        settlementTail4.orEmpty().split(',', '，', ' ', '、')
            .map { it.trim() }.filter { it.length == 4 && it.all(Char::isDigit) }.distinct()

    private fun cents(yuan: String): Long = try {
        BigDecimal(yuan.replace(",", "").trim()).setScale(2, RoundingMode.HALF_UP)
            .movePointRight(2).longValueExact()
    } catch (e: Exception) { 0L }

    fun hasKeyword(row: CsvRow): Boolean {
        val hay = row.description + " " + row.counterparty + " " + row.note
        return KEYWORDS.any { hay.contains(it) }
    }

    /**
     * 双证据扫描。accounts 为当前库中未归档账户；MUST NOT firstOrNull 挑多绑定账户。
     * disabled = 预览里使用者整体取消了投资标记。
     */
    /**
     * 第 188 批：给「到期行 → 买入行」候选建议。
     * 条件：同投资账户、买入日期不晚于到期、买入金额 ≤ 到账、买入行未被占用。
     * 唯一候选才建议；0 个或多个候选 MUST 留人工在详情页关联，不 firstOrNull。
     * 交错顺序（买入1/买入2/到期2/到期1）靠显式下标成立，与位置无关。
     */
    fun suggestLinks(
        rows: List<CsvRow>,
        scan: BocInvestmentScan
    ): BocInvestmentLinkScan {
        val links = LinkedHashMap<Int, Int>()
        val used = mutableSetOf<Int>()
        val notes = mutableListOf<String>()
        val exits = scan.accountIds.keys.filter { it !in scan.buyIndexes }.sorted()
        exits.forEach { e ->
            val acc = scan.accountIds[e] ?: return@forEach
            val amount = cents(rows[e].amountYuan)
            val cands = scan.buyIndexes.filter { b ->
                b !in used && scan.accountIds[b] == acc &&
                    rows[b].date <= rows[e].date &&
                    cents(rows[b].amountYuan) <= amount
            }.sorted()
            if (cands.size == 1) {
                links[e] = cands.first()
                used += cands.first()
            } else {
                notes += "第 ${e + 2} 行到期：候选 ${cands.size} 笔，需人工在详情页关联"
            }
        }
        val principals = scan.principals.toMutableMap()
        links.forEach { (e, b) -> principals[e] = cents(rows[b].amountYuan) }
        val head = if (links.isEmpty()) "无自动关联建议，可导入后在详情页手动关联"
            else "定期关联建议 ${links.size} 笔（人工确认后才生效）"
        return BocInvestmentLinkScan(links, principals, listOf(head) + notes)
    }

    fun scan(
        rows: List<CsvRow>,
        accounts: List<AccountEntity>,
        disabled: Boolean = false
    ): BocInvestmentScan {
        val invest = accounts.filter {
            !it.isArchived && it.type == AccountType.INVESTMENT
        }
        val byTail = LinkedHashMap<String, MutableList<AccountEntity>>()
        invest.forEach { a -> tails(a.settlementTail4).forEach { byTail.getOrPut(it) { mutableListOf() } += a } }
        val accountIds = LinkedHashMap<Int, Long>()
        val buyIndexes = mutableSetOf<Int>()
        val principals = LinkedHashMap<Int, Long>()
        val manual = mutableSetOf<Int>()
        val hits = LinkedHashMap<Long, Int>()
        rows.forEachIndexed { i, r ->
            val kw = hasKeyword(r)
            val t = tail4(r.counterparty + " " + r.description)
            val bound = t?.let { byTail[it] }.orEmpty()
            when {
                disabled -> return@forEachIndexed
                kw && bound.size == 1 -> {
                    val a = bound.first()
                    accountIds[i] = a.id
                    hits[a.id] = (hits[a.id] ?: 0) + 1
                    val amount = cents(r.amountYuan)
                    val buy = r.type == "EXPENSE"
                    if (buy) buyIndexes += i
                    principals[i] = if (buy) amount else a.balanceCents
                }
                kw || bound.isNotEmpty() -> manual += i
            }
        }
        val summary = mutableListOf<String>()
        if (disabled) {
            summary += "投资行标记已在预览中取消，本次按普通收支导入"
        } else {
            summary += "按结算尾 4 + 证券关键词双证据命中 " + accountIds.size + " 笔"
            hits.forEach { (id, n) ->
                val name = invest.firstOrNull { it.id == id }?.name ?: id.toString()
                summary += n.toString() + " 笔 → 投资账户 " + name
            }
            if (manual.isNotEmpty()) {
                summary += manual.size.toString() + " 笔仅命中单证据 / 多绑定，进人工确认（不自动判）"
            }
            val gain = accountIds.keys.sumOf { i ->
                val amount = cents(rows[i].amountYuan)
                val p = principals[i] ?: amount
                amount - p
            }
            summary += "银行金额 / 本金 / 派生损益：" +
                accountIds.keys.sumOf { cents(rows[it].amountYuan) } + " / " +
                accountIds.keys.sumOf { principals[it] ?: 0L } + " / " + gain + " 分"
        }
        return BocInvestmentScan(accountIds, buyIndexes, principals, manual, summary)
    }
}
