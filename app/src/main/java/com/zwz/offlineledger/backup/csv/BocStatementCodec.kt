package com.zwz.offlineledger.backup.csv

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
 * 以「交易后余额」链 diff = balance_i - balance_(i-1) 为主判据，
 * 首行无前序余额时用「交易名称」兜底并反推交易前余额。
 * 页眉「借方发生数 / 贷方发生数 / 行数」做第二道交叉校验。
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
    val sourceKeys: List<String>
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

    private val EXPENSE_WORDS = listOf("支出", "转出", "付款", "消费", "缴费", "取现", "扣款")
    private val INCOME_WORDS = listOf("收入", "转入", "存入", "存款", "工资", "贷", "退款", "汇入")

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
     * 新期初单一出口：B₀ = B − Δ_R。
     * 导入后账面 = B₀ + Δ_R + 原有流水 + 校准 = B + 原有流水 + 校准，逐分不变。
     * 纯 JVM，供预览与单测共用，MUST NOT 在 UI 层另算一遍。
     */
    fun newInitialBalanceCents(currentCents: Long, deltaCents: Long): Long =
        currentCents - deltaCents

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

        val rows = mutableListOf<CsvRow>()
        val amounts = mutableListOf<Long>()
        val balances = mutableListOf<Long>()
        val types = mutableListOf<String>()
        val keys = mutableListOf<String>()
        var prevBalance: Long? = null
        var opening = 0L

        dataLines.forEach { (lineNo, cs) ->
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
            val type: String
            val prev = prevBalance
            if (prev == null) {
                type = directionFromName(tradeName)
                if (type.isEmpty()) {
                    errors += "第 $lineNo 行首行无法从交易名称判定方向：$tradeName"
                    return@forEach
                }
                val signed = if (type == "EXPENSE") -amount else amount
                opening = balance - signed
            } else {
                val diff = balance - prev
                val absDiff = if (diff < 0) -diff else diff
                type = when {
                    diff < 0 -> "EXPENSE"
                    diff > 0 -> "INCOME"
                    else -> ""
                }
                if (type.isEmpty() || absDiff != amount) {
                    errors += "第 $lineNo 行余额链不自洽（相邻余额差 $diff 分，金额 $amount 分）"
                    return@forEach
                }
            }
            prevBalance = balance

            val note = listOf(get(iChannel), get(iBranch), get(iMemo))
                .filter { it.isNotBlank() && it != "----" }.joinToString(" · ")
            val party = listOf(get(iParty), get(iPartyCard), get(iPartyBank))
                .filter { it.isNotBlank() }.joinToString(" · ")
            val dateCompact = date.replace("-", "")
            val key = "$dateCompact$time|$amount|$balance|$tradeName"
            rows += CsvRow(
                date = date,
                type = type,
                amountYuan = yuan(amount),
                accountName = "",
                categoryRoot = if (type == "EXPENSE") "其他" else "其他收入",
                category = "",
                note = note,
                currencyCode = "CNY",
                counterparty = party,
                importSource = "BOC",
                sourceId = key,
                description = tradeName,
                cardLast4 = "",
                discountYuan = "",
                feeYuan = "",
                tags = ""
            )
            amounts += amount
            balances += balance
            types += type
            keys += key
        }

        if (rows.isEmpty()) {
            errors += "没有可导入的中行流水数据行"
        }
        if (errors.isNotEmpty()) {
            return BocParseResult(null, errors, notices)
        }

        var expenseTotal = 0L
        var incomeTotal = 0L
        rows.forEachIndexed { i, r ->
            if (r.type == "EXPENSE") expenseTotal += amounts[i]
            else incomeTotal += amounts[i]
        }

        val debit = DEBIT_RE.find(text)?.groupValues?.get(1)?.let { toCentsQuiet(it) }
        val credit = CREDIT_RE.find(text)?.groupValues?.get(1)?.let { toCentsQuiet(it) }
        val declared = ROWS_RE.find(text)?.groupValues?.get(1)?.toIntOrNull()

        val checks = mutableListOf<String>()
        checks += "余额链：${rows.size} 行逐行自洽"
        if (debit != null) {
            if (debit != expenseTotal) {
                errors += "借方发生数 ${yuan(debit)} 元与支出合计 ${yuan(expenseTotal)} 元不符"
            } else checks += "借方发生数校验通过"
        } else checks += "页眉未标注借方发生数，汇总校验跳过"
        if (credit != null) {
            if (credit != incomeTotal) {
                errors += "贷方发生数 ${yuan(credit)} 元与收入合计 ${yuan(incomeTotal)} 元不符"
            } else checks += "贷方发生数校验通过"
        } else checks += "页眉未标注贷方发生数，汇总校验跳过"
        if (declared != null) {
            if (declared != rows.size) {
                errors += "页眉行数 $declared 与实际数据行 ${rows.size} 不符（可能缺页）"
            } else checks += "行数校验通过"
        } else checks += "页眉未标注行数，行数校验跳过"
        checks += "起点反推：首行交易前余额 ${yuan(opening)} 元"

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
            sourceKeys = keys
        )
        return BocParseResult(statement, emptyList(), notices)
    }
}
