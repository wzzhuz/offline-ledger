package com.zwz.offlineledger.backup.csv

/**
 * 第 123 批：FF3 账户名 → `(纯名, 卡号后四位?)`，纯 JVM、零 Room 依赖。
 *
 * 复用第 63/98 批 `AccountCsvMatch.parseAccountCell` 的括号口径，
 * 再补 FF3 真实样本里的全角括号、裸尾数与分隔尾数：
 * `交通银行信用卡2203` / `中国银行9565` / `中国石化加油卡-5663`。
 *
 * MUST NOT 扩 `CARD_SUFFIX` 正则本身 —— 那是自有 CSV 与支付宝账单的匹配口径，
 * 改它会破坏第 98 批零回归。解析结果只用于匹配与新建，
 * MUST NOT 写回既落库的账户名。
 */
data class ParsedFireflyAccount(
    val pureName: String,
    val cardLast4: String?
)

object FireflyAccountName {

    /** 全角 / 半角括号，允许括号前有空格；四位数字才算尾号。 */
    private val PAREN_SUFFIX = Regex("""^(.*?)\s*[（(](\d{4})[)）]$""")

    /** 末尾恰好四位数字，分隔符可为空 / 空格 / - / — / _。 */
    private val BARE_SUFFIX = Regex("""^(.*?)[\s\-—_]*(\d{4})$""")

    fun parse(raw: String): ParsedFireflyAccount {
        val trimmed = raw.trim()

        // 第 1 口径：复用既有 CSV 解析（半角括号 + 可选空格 + 显式列语义）
        val csv = parseAccountCell(trimmed, null)
        if (csv.last4 != null && isValidBase(csv.name)) {
            return ParsedFireflyAccount(csv.name, csv.last4)
        }

        // 第 2 口径：全角括号 / 半角无空格变体
        val paren = PAREN_SUFFIX.matchEntire(trimmed)
        if (paren != null) {
            val base = paren.groupValues[1].trim()
            if (isValidBase(base)) {
                return ParsedFireflyAccount(base, paren.groupValues[2])
            }
        }

        // 第 3 口径：裸尾数与分隔尾数
        val bare = BARE_SUFFIX.matchEntire(trimmed)
            ?: return ParsedFireflyAccount(trimmed, null)
        val base = bare.groupValues[1].trim()
        if (!isValidBase(base)) return ParsedFireflyAccount(trimmed, null)
        return ParsedFireflyAccount(base, bare.groupValues[2])
    }

    /**
     * 纯名 MUST 长度 >= 2、至少含一个非数字字符，且不是纯数字。
     * 挡住 `1234` / `A1234` 与「末尾是年份或编号」的常见误伤。
     *
     * 已知边界：`XX2024` 仍会被识别成 `XX` + `2024`；
     * 预览行会显示「识别尾号」，使用者可在下拉里改回，不是不可恢复。
     */
    private fun isValidBase(base: String): Boolean =
        base.length >= 2 && base.any { !it.isDigit() }
}
