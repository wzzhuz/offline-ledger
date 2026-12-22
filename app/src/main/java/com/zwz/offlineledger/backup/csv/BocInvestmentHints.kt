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
    /**
     * 行下标 → 本金建议（分）。第 195 批：恒等于 amount（gain=0）作安全默认；
     * 真正本金由账户级成本池事后重算，MUST NOT 在此取投资账户当前余额。
     */
    val principals: Map<Int, Long>,
    /** 尾4 / 识别词单证据或多绑定，需人工确认（MUST NOT 自动判）。 */
    val manualRowIndexes: Set<Int>,
    /** 第 189 批：逐行未自动命中的可读原因，供预览页逐行展示。 */
    val manualReasons: Map<Int, String> = emptyMap(),
    val summary: List<String>
) {
    val rowIndexes: Set<Int> get() = accountIds.keys
}

object BocInvestmentHints {

    /**
     * 第 189 批：新建 INVESTMENT 账户时预填的默认识别词。
     * 原全局硬关键词表里的「定期」「存款管理」在中行实际流水中从不出现，已移除；
     * 「清户转入」「清户转出」「转账收入」「转账支出」是定期一本通实测交易名称。
     * 词只是账户级线索，硬条件仍是 settlementTail4 唯一绑定。
     */
    const val DEFAULT_WORDS = "证券,银证,基金,理财,清户转入,清户转出,转账收入,转账支出"

    /** 与 BocTransferMatcher.tail4 同口径：最长数字串末 4 位。 */
    private val KEYWORDS = listOf("证券", "银证", "基金", "理财")

    fun tail4(raw: String): String? {
        val digits = Regex("\\d+").findAll(raw).map { it.value }.maxByOrNull { it.length }
            ?: return null
        return if (digits.length >= 4) digits.takeLast(4) else null
    }

    fun tails(settlementTail4: String?): List<String> =
        settlementTail4.orEmpty().split(',', '，', ' ', '、')
            .map { it.trim() }.filter { it.length == 4 && it.all(Char::isDigit) }.distinct()

    /** 第 189 批：账户级识别词，逗号 / 顿号 / 空白 / 换行分隔，OR 语义。 */
    fun words(matchWords: String?): List<String> =
        matchWords.orEmpty().split(',', '，', '、', ' ', '\n')
            .map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)

    /**
     * 第 189 批：OR + 整串轻匹配。
     * 在「交易名称 + 对方账户名 + 对方卡号 + 对方开户行 + 渠道 / 网点 / 附言」里找，
     * 故天然支持把「对方账户名」或「对方开户行」直接配成识别词；
     * MUST NOT 做字段级拆分（中行解析已把三个对方列拼成一个 counterparty）。
     */
    private fun haystack(row: CsvRow): String =
        row.description + " " + row.counterparty + " " + row.note

    fun matches(row: CsvRow, account: AccountEntity): Boolean {
        val w = words(account.investmentMatchWords)
        if (w.isEmpty()) return false
        val hay = haystack(row)
        return w.any { hay.contains(it) }
    }

    /** 给预览页的账户识别配置概览（尾4 + 词）。 */
    /**
     * 第 193 批：两个尾号是不同字段，MUST 在提示里分开说。
     * `cardLast4` = 卡号后四位（资产页 / 账户列表显示的那个，仅作显示区分同名卡）；
     * `settlementTail4` = 中行流水对方卡号尾 4（识别投资行时唯一使用的字段）：
     *   证券账户填券商结算卡尾 4；定期一本通填自己的虚拟卡号尾 4。
     * 使用者实查「账户列表看得到尾号、预览却说尾4未填」即由此而来。
     */
    fun configSummary(account: AccountEntity): String =
        account.name + "（卡号后四位 " +
            (account.cardLast4?.takeIf { it.isNotBlank() } ?: "未填") +
            "；中行流水对方卡号尾4 " +
            (tails(account.settlementTail4).joinToString("/").ifBlank { "未填（识别用）" }) +
            "；识别词 " + (words(account.investmentMatchWords).joinToString("/").ifBlank { "未填" }) + "）"

    fun centsOf(yuan: String): Long = try {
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
            val amount = centsOf(rows[e].amountYuan)
            val cands = scan.buyIndexes.filter { b ->
                b !in used && scan.accountIds[b] == acc &&
                    rows[b].date <= rows[e].date &&
                    centsOf(rows[b].amountYuan) <= amount
            }.sorted()
            if (cands.size == 1) {
                links[e] = cands.first()
                used += cands.first()
            } else {
                notes += "第 ${e + 2} 行到期：候选 ${cands.size} 笔，需人工在详情页关联"
            }
        }
        val principals = scan.principals.toMutableMap()
        links.forEach { (e, b) -> principals[e] = centsOf(rows[b].amountYuan) }
        // 第 195 批：互链仅作详情页可选展示，MUST NOT 影响本金 / 收益 / Δ_R。
        val head = if (links.isEmpty()) "无对应关系建议（不影响本金与收益）"
            else "对应关系建议 ${links.size} 笔（仅详情页查看，不影响本金与收益）"
        return BocInvestmentLinkScan(links, principals, listOf(head) + notes)
    }

    fun scan(
        rows: List<CsvRow>,
        accounts: List<AccountEntity>,
        disabled: Boolean = false,
        /** 第 189 批：预览临时开关「本次仅按尾 4 识别」，不改账户配置。 */
        onlyTail4: Boolean = false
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
        val reasons = LinkedHashMap<Int, String>()
        val hits = LinkedHashMap<Long, Int>()
        rows.forEachIndexed { i, r ->
            val kw = hasKeyword(r)
            val t = tail4(r.counterparty + " " + r.description)
            val bound = t?.let { byTail[it] }.orEmpty()
            val anyWord = invest.any { matches(r, it) }
            when {
                disabled -> return@forEachIndexed
                // 第 189 批：尾 4 唯一绑定是硬条件；第二证据改为「该账户的任一识别词」OR 命中。
                // onlyTail4 供排查用，临时退化成单证据，MUST NOT 写回账户配置。
                bound.size == 1 && (onlyTail4 || matches(r, bound.first())) -> {
                    val a = bound.first()
                    accountIds[i] = a.id
                    hits[a.id] = (hits[a.id] ?: 0) + 1
                    val amount = centsOf(r.amountYuan)
                    val buy = r.type == "EXPENSE"
                    if (buy) buyIndexes += i
                    // 第 195 批：导入当下不推算本金，一律 amount；删掉 a.balanceCents 错误来源。
                    principals[i] = amount
                }
                bound.isNotEmpty() || anyWord || kw -> {
                    manual += i
                    reasons[i] = when {
                        bound.size > 1 -> "尾4 " + t + " 绑到 " + bound.size + " 个投资账户，需人工指定"
                        bound.size == 1 -> "中行流水对方卡号尾4 " + t + " 命中 " +
                            bound.first().name + "，但未命中该账户识别词" +
                            "（可开「仅按尾 4 识别」或补词）"
                        anyWord -> "命中识别词（可能只是同名他卡），但对方卡号尾4 " +
                            (t ?: "无") + " 未绑定到任何投资账户的「中行流水对方卡号尾 4」"
                        else -> "仅命中全局关键词，未绑定到投资账户"
                    }
                }
            }
        }
        val summary = mutableListOf<String>()
        if (disabled) {
            summary += "投资行标记已在预览中取消，本次按普通收支导入"
        } else {
            summary += "按结算尾 4 + 账户识别词命中 " + accountIds.size + " 笔"
            if (onlyTail4) summary += "⚠️ 临时开关：本次仅按尾 4 识别（不写入账户配置）"
            invest.forEach { a -> summary += "识别配置 · " + configSummary(a) }
            hits.forEach { (id, n) ->
                val name = invest.firstOrNull { it.id == id }?.name ?: id.toString()
                summary += n.toString() + " 笔 → 投资账户 " + name
            }
            summary += "自动命中 " + accountIds.size + " 笔 · 待人工确认 " + manual.size + " 笔"
            if (manual.isNotEmpty()) {
                summary += "待确认明细见下方逐行列表（不自动判、不整批拒）"
            }
            val gain = accountIds.keys.sumOf { i ->
                val amount = centsOf(rows[i].amountYuan)
                val p = principals[i] ?: amount
                amount - p
            }
            summary += "银行金额 / 本金 / 派生损益：" +
                accountIds.keys.sumOf { centsOf(rows[it].amountYuan) } + " / " +
                accountIds.keys.sumOf { principals[it] ?: 0L } + " / " + gain + " 分"
        }
        return BocInvestmentScan(accountIds, buyIndexes, principals, manual, reasons, summary)
    }
}
