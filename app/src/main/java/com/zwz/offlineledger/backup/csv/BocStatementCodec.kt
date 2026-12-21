package com.zwz.offlineledger.backup.csv

import com.zwz.offlineledger.core.time.LedgerClock
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * 第 170 批：中国银行「交易流水明细清单」纯 JVM 解析器。
 *
 * 输入是使用者**本机离线**转出的 UTF-8 CSV / TSV 文本（可带 BOM）。
 * App 不读加密 PDF、不接收查看密码、不引入任何第三方库。
 *
 * 中行「金额」列恒正、不带符号，方向 MUST NOT 只看正负号：
 * 以「交易后余额」链 diff = balance_i - balance_(i-1) 为主判据（第 2 行起）。
 * 修正 1：真实文件为多页倒序，先按原行序稳定反转；页眉是本页汇总，逐页 findAll 求和。
 * 首行方向由「借贷汇总 − 第 2 行起合计」反推，交易名称词表仅兜底，再反推交易前余额。
 * 第 181 批：把「记账时间」从 sourceId 的字符串证据升级为与 rows 同序的 timestamps，
 * 供写入 RecordEntity.timestamp，MUST NOT 再固定 12:00。
 */
data class BocStatement(
    /** 映射成既有 16 列模板；accountName / cardLast4 由预览所选账户补全。 */
    val rows: List<CsvRow>,
    val amountCents: List<Long>,
    val balanceCents: List<Long>,
    /** 本批 Δ_R = 收入分 − 支出分，用于反推新期初。 */
    val deltaCents: Long,
    /** 首行交易前余额（分），新期初 B₀ MUST 等于它。 */
    val openingBeforeFirstCents: Long,
    /** 导入区间最早交易日 yyyyMMdd，作为新起算日。 */
    val earliestLocalDate: Int,
    val expenseTotalCents: Long,
    val incomeTotalCents: Long,
    /** 三道自检的可读结论。 */
    val checks: List<String>,
    val debitTotalCents: Long?,
    val creditTotalCents: Long?,
    val declaredRows: Int?,
    /** 不含 BOC / 卡号前缀的稳定后缀，Repository 组合成完整 sourceId。 */
    val sourceKeys: List<String>,
    /** 第 181 批：与 rows 同序的真实交易时刻（epoch 毫秒，Asia/Shanghai）。 */
    val timestamps: List<Long>,
    /** 第 185 批：与 rows 同序的原始附言，MUST NOT 从合并后的 note 反解。 */
    val memos: List<String>,
    /** 第 185 批：与 rows 同序的关键词分类建议（null = 未命中，用默认根）。 */
    val hints: List<BocCategoryHint?>
)

data class BocParseResult(
    val statement: BocStatement?,
    val errors: List<String>,
    val notices: List<String> = emptyList()
) {
    val ok: Boolean get() = errors.isEmpty() && statement != null
}

object BocStatementCodec {

    private val DEBIT_RE = Regex("借方发生数[:：]\\s*([\\d,]+\\.\\d{2})")
    private val CREDIT_RE = Regex("贷方发生数[:：]\\s*([\\d,]+\\.\\d{2})")
    private val ROWS_RE = Regex("行数[:：]\\s*(\\d+)")

    private val EXPENSE_WORDS = listOf(
        "支出", "转出", "付款", "消费", "缴费", "取现", "扣款", "汇款", "代扣"
    )
    private val INCOME_WORDS = listOf(
        "收入", "转入", "存入", "存款", "工资", "贷", "退款", "汇入",
        "结息", "利息", "报销", "代发", "返款", "冲正"
    )

    /** 按列名定位，顺序无关；精确名优先，再退到包含匹配。 */
    private fun col(header: List<String>, vararg keys: String): Int {
        keys.forEach { k ->
            val i = header.indexOfFirst { it.trim() == k }
            if (i >= 0) return i
        }
        keys.forEach { k ->
            val i = header.indexOfFirst { it.trim().contains(k) }
            if (i >= 0) return i
        }
        return -1
    }

    /** 中行脱敏占位读空串。 */
    private fun blank(raw: String): String {
        val t = raw.trim()
        return if (t == "----" || t == "--" || t == "-" || t == "**" || t == "*") "" else t
    }

    private fun normalizeDate(raw: String): String? {
        val s = raw.trim().replace('/', '-')
        return try {
            LocalDate.parse(s)
            s
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** 元两位小数 → 整数分；去千分位，禁止 Double / Float 参与。 */
    private fun toCents(raw: String, where: String, errors: MutableList<String>): Long? {
        val s = raw.replace(",", "").replace("，", "").trim()
        if (s.isBlank()) {
            errors += "$where 金额为空"
            return null
        }
        return try {
            BigDecimal(s).setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2).longValueExact()
        } catch (e: Exception) {
            errors += "$where 金额格式非法：$raw"
            null
        }
    }

    private fun toCentsQuiet(raw: String): Long? = try {
        BigDecimal(raw.replace(",", "").trim())
            .setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
    } catch (e: Exception) {
        null
    }

    private fun yuan(cents: Long): String =
        BigDecimal.valueOf(cents).movePointLeft(2).setScale(2).toPlainString()

    private fun directionFromName(name: String): String {
        if (EXPENSE_WORDS.any { name.contains(it) }) return "EXPENSE"
        if (INCOME_WORDS.any { name.contains(it) }) return "INCOME"
        return ""
    }

    /**
     * 第 181 批：HHmmss + CSV 日期 → 当天该时刻的 epoch 毫秒。
     * 时区 MUST 复用 LedgerClock.zoneId，与 LedgerClock.fromEpochMilli /
     * RecordRowCard / RecordTimeText 同一口径，避免串日。
     * 非法 / 越界 MUST 进 errors 整批拒，MUST NOT 静默回落 12:00。
     */
    private fun toEpochMillis(
        date: String, time: String, where: String, errors: MutableList<String>
    ): Long? {
        if (time.length != 6 || time.any { !it.isDigit() }) {
            errors += "$where 记账时间格式非法：$time（应为 HH:mm:ss 或 HHmmss）"
            return null
        }
        val h = time.substring(0, 2).toInt()
        val m = time.substring(2, 4).toInt()
        val s = time.substring(4, 6).toInt()
        if (h > 23 || m > 59 || s > 59) {
            errors += "$where 记账时间越界：$time"
            return null
        }
        return try {
            LocalDate.parse(date).atTime(h, m, s)
                .atZone(LedgerClock.zoneId).toInstant().toEpochMilli()
        } catch (e: Exception) {
            errors += "$where 时间换算失败：$time"
            null
        }
    }

    /**
     * 修正 1：中行页眉是「本页」汇总，不是整份文件汇总。
     * MUST 用 findAll 逐页求和；某页未标注该项 → 整项跳过并写 notices。
     */
    private fun sumMoneyPages(
        text: String, rx: Regex, label: String, notices: MutableList<String>
    ): Long? {
        val ms = rx.findAll(text).toList()
        if (ms.isEmpty()) return null
        var sum = 0L
        var bad = 0
        ms.forEach { m ->
            val v = toCentsQuiet(m.groupValues[1])
            if (v == null) bad++ else sum += v
        }
        if (bad > 0) notices += "$label 有 $bad 处页眉无法解析，该处已跳过"
        return sum
    }

    private fun sumIntPages(
        text: String, rx: Regex, label: String, notices: MutableList<String>
    ): Int? {
        val ms = rx.findAll(text).toList()
        if (ms.isEmpty()) return null
        var sum = 0
        var bad = 0
        ms.forEach { m ->
            val v = m.groupValues[1].replace(",", "").toIntOrNull()
            if (v == null) bad++ else sum += v
        }
        if (bad > 0) notices += "$label 有 $bad 处页眉无法解析，该处已跳过"
        return sum
    }

    /**
     * 新期初单一出口：B₀ = B − Δ_R。
     * 导入后账面 = B₀ + Δ_R + 原有流水 + 校准 = B + 原有流水 + 校准，逐分不变。
     * 纯 JVM，供预览与单测共用，MUST NOT 在 UI 层另算一遍。
     */
    fun newInitialBalanceCents(currentCents: Long, deltaCents: Long): Long =
        currentCents - deltaCents

    /**
     * 第 186 批：含投资行时 Δ_R 的单一出口 = 目标账户（活期卡）的净变动求和。
     * 购买方向：活期侧 from 扣 principal；到期方向：活期侧 to 加 amount。
     * 普通 EXPENSE / INCOME 仍按原方向；B₀ = B − Δ_R 与三道自检逐分守恒。
     */
    fun deltaCentsForInvestment(
        statement: BocStatement,
        buyIndexes: Set<Int>,
        principals: Map<Int, Long>
    ): Long {
        var d = 0L
        statement.rows.forEachIndexed { i, r ->
            val amount = statement.amountCents[i]
            d += when {
                i in buyIndexes -> -(principals[i] ?: amount)
                i in principals -> amount
                r.type == "INCOME" -> amount
                else -> -amount
            }
        }
        return d
    }

    /**
     * 修正 1：导出区间是否跨过当前起算日。
     * 纯 JVM 单一出口，供预览与单测共用；重叠时第三道起点自检必拒，App MUST NOT 自动截断。
     */
    fun overlapsInitialDate(latestLocalDate: Int, initialBalanceDate: Int?): Boolean =
        initialBalanceDate != null && latestLocalDate >= initialBalanceDate

    fun parse(bytes: ByteArray): BocParseResult {
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        if (text.isBlank()) return BocParseResult(null, listOf("文件为空"))
        val errors = mutableListOf<String>()
        val notices = mutableListOf<String>()

        val headerLine = text.lines().firstOrNull {
            it.contains("记账日期") && it.contains("余额")
        } ?: ""
        val delim = if (headerLine.contains('\t')) '\t' else ','
        val rawRows = CsvCodec.parseRows(text, delim)

        var header: List<String>? = null
        val dataLines = mutableListOf<Pair<Int, List<String>>>()
        rawRows.forEachIndexed { i, cells ->
            val cs = cells.map { it.trim() }
            if (cs.any { it.equals("END", ignoreCase = true) }) {
                notices += "第 ${i + 1} 行 END 页脚已跳过"
                return@forEachIndexed
            }
            if (cs.size < 3) return@forEachIndexed
            if (cs[0].contains("记账日期") && cs.any { it == "金额" } && cs.any { it == "余额" }) {
                if (header == null) header = cs
                else notices += "第 ${i + 1} 行重复表头已跳过"
                return@forEachIndexed
            }
            val first = cs[0]
            if (first.contains("交易区间") || first.contains("页数") ||
                first.contains("行数") || first.contains("借方发生数") ||
                first.contains("贷方发生数") || first.contains("借记卡号") ||
                first.contains("客户姓名") || first.contains("打印时间") ||
                first.contains("按收支") || first.contains("按币种") ||
                first.startsWith("账号")
            ) {
                return@forEachIndexed
            }
            val date = normalizeDate(first)
            if (date == null) {
                notices += "第 ${i + 1} 行非数据行已跳过"
                return@forEachIndexed
            }
            dataLines += (i + 1) to cs
        }

        val h = header
            ?: return BocParseResult(
                null,
                listOf("找不到中行流水表头（记账日期 / 金额 / 余额），文件未改动") + errors
            )

        val iTime = col(h, "记账时间")
        val iCur = col(h, "币别")
        val iAmount = col(h, "金额")
        val iBalance = col(h, "余额")
        val iName = col(h, "交易名称")
        val iChannel = col(h, "渠道")
        val iBranch = col(h, "网点名称")
        val iMemo = col(h, "附言")
        val iParty = col(h, "对方账户名")
        val iPartyCard = col(h, "对方卡号", "对方账号")
        val iPartyBank = col(h, "对方开户行")
        if (iAmount < 0 || iBalance < 0) {
            return BocParseResult(null, listOf("中行流水表头缺「金额」或「余额」列"))
        }
        // 第 181 批：缺时间列给明确提示并按 00:00 处理，MUST NOT 谎报已带具体时间。
        val hasTimeColumn = iTime >= 0
        if (!hasTimeColumn) {
            notices += "未找到「记账时间」列，本批按 00:00 处理（不会静默变 12:00）"
        }

        // 修正 1：中行 PDF 为倒序（新→旧）。只看首末数据行日期判序，
    // 倒序则对数据行做「稳定反转」，MUST NOT 按 (日期, 时间) 重排：
    // 同日同秒多笔的相对顺序一旦互换，余额链就断。
    val ordered: List<Pair<Int, List<String>>> =
        if (dataLines.size >= 2) {
            val firstDate = normalizeDate(dataLines.first().second[0])
            val lastDate = normalizeDate(dataLines.last().second[0])
            if (firstDate != null && lastDate != null && firstDate > lastDate) {
                notices += "检测到中行倒序流水，已按 PDF 原行序稳定反转为正序"
                dataLines.asReversed()
            } else dataLines
        } else dataLines

    data class RawLine(
        val lineNo: Int,
        val date: String,
        val time: String,
        val amount: Long,
        val balance: Long,
        val tradeName: String,
        val note: String,
        /** 第 185 批：原始「附言」列，单独保留供分类推断；note 合并口径不变。 */
        val memo: String,
        val party: String,
        val key: String
    )

    val raws = mutableListOf<RawLine>()
    ordered.forEach { (lineNo, cs) ->
        fun get(i: Int): String = if (i >= 0 && i < cs.size) blank(cs[i]) else ""
        val date = normalizeDate(cs[0]) ?: return@forEach
        val time = get(iTime).replace(":", "").ifBlank { "000000" }
        val currency = get(iCur)
        if (currency.isNotBlank() && currency != "人民币") {
            errors += "第 $lineNo 行币别非人民币（$currency），整批拒绝（不做汇率折算）"
            return@forEach
        }
        val amount = toCents(get(iAmount), "第 $lineNo 行", errors) ?: return@forEach
        val balance = toCents(get(iBalance), "第 $lineNo 行余额", errors) ?: return@forEach
        if (amount <= 0L) {
            errors += "第 $lineNo 行金额必须大于 0"
            return@forEach
        }
        val tradeName = get(iName)
        val memo = get(iMemo)
        val note = listOf(get(iChannel), get(iBranch), memo)
            .filter { it.isNotBlank() && it != "----" }.joinToString(" · ")
        val party = listOf(get(iParty), get(iPartyCard), get(iPartyBank))
            .filter { it.isNotBlank() }.joinToString(" · ")
        val dateCompact = date.replace("-", "")
        raws += RawLine(
            lineNo = lineNo,
            date = date,
            time = time,
            amount = amount,
            balance = balance,
            tradeName = tradeName,
            note = note,
            memo = memo,
            party = party,
            key = "$dateCompact$time|$amount|$balance|$tradeName"
        )
    }

    // 第 181 批：与 raws（亦即 rows）严格同序；任一非法即 errors 非空 → 整批拒。
    val timestamps = raws.map { r ->
        toEpochMillis(r.date, r.time, "第 ${r.lineNo} 行", errors) ?: 0L
    }

    if (raws.isEmpty()) {
        errors += "没有可导入的中行流水数据行"
    }
    if (errors.isNotEmpty()) {
        return BocParseResult(null, errors, notices)
    }

    // 第 2 行起：正序后 diff = balance_i − balance_(i−1) 即本行变动。
    val types = MutableList(raws.size) { "" }
    for (i in 1 until raws.size) {
        val diff = raws[i].balance - raws[i - 1].balance
        val absDiff = if (diff < 0) -diff else diff
        if (diff == 0L || absDiff != raws[i].amount) {
            errors += "第 ${raws[i].lineNo} 行余额链不自洽（相邻余额差 $diff 分，" +
                "金额 ${raws[i].amount} 分）"
            continue
        }
        types[i] = if (diff < 0) "EXPENSE" else "INCOME"
    }
    if (errors.isNotEmpty()) {
        return BocParseResult(null, errors, notices)
    }

    // 逐页页眉求和（15 + 1 = 16 行这类两页文件必须能过）。
    val debit = sumMoneyPages(text, DEBIT_RE, "借方发生数", notices)
    val credit = sumMoneyPages(text, CREDIT_RE, "贷方发生数", notices)
    val declared = sumIntPages(text, ROWS_RE, "行数", notices)

    // 修正 1：首行方向优先用「逐页汇总 − 第 2 行起的合计」反推，词表仅兜底。
    // 注意：b_n − b_1 = Σ_{i=2..n} diff_i 是望远镜恒等式，与首行方向无关，
    // 所以「第二行余额差反推首行方向」不成立；能定首行的只有借贷汇总。
    var expRest = 0L
    var incRest = 0L
    for (i in 1 until raws.size) {
        if (types[i] == "EXPENSE") expRest += raws[i].amount
        else if (types[i] == "INCOME") incRest += raws[i].amount
    }
    val firstAmount = raws[0].amount
    val byDebit = debit != null && debit - expRest == firstAmount
    val byCredit = credit != null && credit - incRest == firstAmount
    types[0] = when {
        byDebit && !byCredit -> "EXPENSE"
        byCredit && !byDebit -> "INCOME"
        else -> directionFromName(raws[0].tradeName)
    }
    if (types[0].isEmpty()) {
        errors += "第 ${raws[0].lineNo} 行首行无法判定方向" +
            "（借贷汇总反推与交易名称均未命中）：${raws[0].tradeName}"
        return BocParseResult(null, errors, notices)
    }
    val firstSigned = if (types[0] == "EXPENSE") -firstAmount else firstAmount
    val opening = raws[0].balance - firstSigned

    // 第 185 批：与 rows 严格同序；只对收入做关键词建议，
    // 支出与排除类一律留 null（留默认根，不干扰配对 / 判重）。
    val memos = raws.map { it.memo }
    val hints = raws.mapIndexed { i, r ->
        if (types[i] != "INCOME") null
        else BocCategoryHints.hint(r.tradeName, r.memo)
    }

    val rows = raws.mapIndexed { i, r ->
        CsvRow(
            date = r.date,
            type = types[i],
            amountYuan = yuan(r.amount),
            accountName = "",
            // 第 185 批：未命中留空，由预览层填当前类型默认根；
            // 命中目标在本机不存在时同样回退，MUST NOT 整批拒。
            categoryRoot = hints[i]?.root ?: "",
            category = hints[i]?.child ?: "",
            note = r.note,
            currencyCode = "CNY",
            counterparty = r.party,
            importSource = "BOC",
            sourceId = r.key,
            description = r.tradeName,
            cardLast4 = "",
            discountYuan = "",
            feeYuan = "",
            tags = ""
        )
    }
    val amounts = raws.map { it.amount }
    val balances = raws.map { it.balance }
    val keys = raws.map { it.key }

    var expenseTotal = 0L
    var incomeTotal = 0L
    rows.forEachIndexed { i, r ->
        if (r.type == "EXPENSE") expenseTotal += amounts[i]
        else incomeTotal += amounts[i]
    }

    val checks = mutableListOf<String>()
    checks += "余额链：${rows.size} 行逐行自洽（多页倒序已稳定反转）"
    if (debit != null) {
        if (debit != expenseTotal) {
            errors += "借方发生数（逐页求和）${yuan(debit)} 元与支出合计 " +
                "${yuan(expenseTotal)} 元不符"
        } else checks += "借方发生数校验通过（逐页求和）"
    } else checks += "页眉未标注借方发生数，汇总校验跳过"
    if (credit != null) {
        if (credit != incomeTotal) {
            errors += "贷方发生数（逐页求和）${yuan(credit)} 元与收入合计 " +
                "${yuan(incomeTotal)} 元不符"
        } else checks += "贷方发生数校验通过（逐页求和）"
    } else checks += "页眉未标注贷方发生数，汇总校验跳过"
    if (declared != null) {
        if (declared != rows.size) {
            errors += "页眉行数（逐页求和）$declared 与实际数据行 ${rows.size} 不符（可能缺页）"
        } else checks += "行数校验通过（逐页求和）"
    } else checks += "页眉未标注行数，行数校验跳过"
    checks += "起点反推：首行交易前余额 ${yuan(opening)} 元"
    checks += if (hasTimeColumn) "时间列：${rows.size} 行已带具体时间"
    else "时间列：未找到「记账时间」列，按 00:00 处理"
    checks += "分类建议：${hints.count { it != null }} 笔按银行关键词命中，其余用默认根"

    if (errors.isNotEmpty()) {
        return BocParseResult(null, errors, notices)
    }

    val earliest = rows.minOf { it.date.replace("-", "").toInt() }
    val statement = BocStatement(
        rows = rows,
        amountCents = amounts,
        balanceCents = balances,
        deltaCents = incomeTotal - expenseTotal,
        openingBeforeFirstCents = opening,
        earliestLocalDate = earliest,
        expenseTotalCents = expenseTotal,
        incomeTotalCents = incomeTotal,
        checks = checks,
        debitTotalCents = debit,
        creditTotalCents = credit,
        declaredRows = declared,
        sourceKeys = keys,
        timestamps = timestamps,
        memos = memos,
        hints = hints
    )
    return BocParseResult(statement, emptyList(), notices)
    }
}
