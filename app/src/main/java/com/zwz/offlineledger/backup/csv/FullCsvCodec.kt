package com.zwz.offlineledger.backup.csv

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import com.zwz.offlineledger.backup.icons.IconPackCodec

/**
 * 第 142 批：全量 CSV 包（单文件明文 ZIP）。
 *
 * 与 16 列「导出 CSV」不是同一种东西：那个只投影流水、供 Excel 核对；
 * 本包按表分 CSV，账户 / 分类 / 标签 / 流水 / 预算 / 模板 / 周期规则 /
 * 商户别名全带，且跨表引用一律用【稳定名 + 包内 rowKey】，不带数据库 id。
 * 因此「导出本包 → 系统清库 → 从本包重建」可让新库 id 从 1 连续，
 * 不需要 ledgerEpoch（旧加密备份整表恢复回旧体系，两套编号互不混用）。
 *
 * 容器刻意选单文件 ZIP：拷一个文件即可，零目录权限摩擦、零漏拷；
 * java.util.zip 是 JDK 自带，纯 JVM 可测，零新增依赖（照抄 IconPackCodec 的安全口径）。
 */
data class FullCsvPackage(
    val manifest: Map<String, String>,
    val tables: Map<String, List<Map<String, String>>>,
    /** 第 143 批：可选明文图标包条目，重建后由调用方写回 filesDir。 */
    val icons: List<IconPackCodec.IconEntry> = emptyList()
) {
    val exportedAt: Long get() = manifest["exportedAt"]?.toLongOrNull() ?: 0L
    val notIncluded: String get() = manifest["notIncluded"].orEmpty()
}

object FullCsvCodec {
    const val SUFFIX = ".ledgercsv.zip"
    const val MANIFEST = "manifest.txt"
    /** 第 143 批：与加密备份容器同款的可选图标条目，删掉它即可不带图标。 */
    const val ICONS = "icons.zip"
    const val FORMAT = "offline-ledger-full-csv"
    /** 第 198 批：关联两段 → 2；第 199 批：分析两段 → 3；
     *  第 201 批：accounts 增 investmentKind 列 → VERSION 4（旧包缺列按空串兼容）。 */
    const val VERSION = 4
    /** 明确不随本包迁移；规则 JSON 内嵌旧 id，重建后必须手工重配。 */
    const val NOT_INCLUDED =
        "rules,trash,balance_adjustments,installment_plans,virtual_books,preferences,custom_icons"
    private const val MAX_ENTRIES = 18
    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024

    const val ACCOUNTS = "accounts.csv"
    const val CATEGORIES = "categories.csv"
    const val TAGS = "tags.csv"
    const val RECORDS = "records.csv"
    const val BUDGETS = "budgets.csv"
    const val TEMPLATES = "templates.csv"
    const val RECURRING_RULES = "recurring_rules.csv"
    const val ALIASES = "aliases.csv"
    /** 第 198 批：统一关联层两段；VERSION=1 旧包缺这两张表时按空列表兼容。 */
    const val LINK_GROUPS = "link_groups.csv"
    const val LINK_MEMBERS = "link_members.csv"
    /** 第 199 批：投资分析层两段；VERSION=1/2 旧包缺这两张表时按空列表兼容。 */
    const val KNOT_POINTS = "knot_points.csv"
    const val SECURITIES = "securities.csv"

    /** 每张表的列顺序即表头；缺列按空串兼容由 decodeTable 按列名映射保证。 */
    val SCHEMAS: Map<String, List<String>> = linkedMapOf(
        ACCOUNTS to listOf(
            "key", "name", "cardLast4", "type", "initialBalanceCents", "currencyCode",
            "creditLimitCents", "includeInTotal", "isArchived", "sortOrder",
            "quickOrder", "cardKind", "billingDay", "repaymentMode", "repaymentValue",
            "billingDayIncluded", "billingCycleEnabled", "billingCutoffHour",
            "billingCycleTimelineRaw", "iconRef", "initialBalanceDate",
            "settlementTail4", "investmentMatchWords", "investmentKind"
        ),
        CATEGORIES to listOf(
            "key", "presetId", "name", "parentKey", "type", "level",
            "iconName", "colorHex", "sortOrder", "isArchived", "enabled"
        ),
        TAGS to listOf("key", "name", "sortOrder", "isArchived", "createdAt"),
        RECORDS to listOf(
            "rowKey", "type", "amountCents", "accountKey", "toAccountKey",
            "categoryKey", "rootKey", "note", "description", "counterparty",
            "importSource", "sourceId", "timestamp", "localDate", "yearMonth",
            "excludeFromStats", "discountCents", "feeCents",
            "currencyCode", "tagKeys",
            "costCents", "costCategoryKey", "costRootKey",
            "principalCents"
        ),
        BUDGETS to listOf(
            "key", "name", "scope", "categoryKey", "limitCents",
            "sortOrder", "isArchived", "createdAt"
        ),
        TEMPLATES to listOf(
            "key", "name", "type", "amountCents", "categoryKey", "rootKey",
            "accountKey", "toAccountKey", "note", "excludeFromStats",
            "sortOrder", "isArchived", "createdAt", "counterparty"
        ),
        RECURRING_RULES to listOf(
            "key", "name", "type", "amountCents", "categoryKey", "rootKey",
            "accountKey", "toAccountKey", "note", "excludeFromStats",
            "cadence", "dayOfMonth", "dayOfWeek", "anchorLocalDate",
            "lastGeneratedLocalDate", "isEnabled", "createdAt", "counterparty"
        ),
        ALIASES to listOf("pattern", "shortName"),
        LINK_GROUPS to listOf("groupKey", "kind", "status", "createdAt"),
        LINK_MEMBERS to listOf("groupKey", "rowKey", "role", "sortOrder"),
        KNOT_POINTS to listOf(
            "key", "accountKey", "knotAt", "remainingCents", "note", "createdAt"
        ),
        SECURITIES to listOf(
            "key", "accountKey", "name", "buyAt", "sellAt", "buyAmountCents",
            "clearAmountCents", "feeCents", "markValueCents", "markAt", "note", "createdAt"
        )
    )

    private val ALLOWED: Set<String> = SCHEMAS.keys + MANIFEST + ICONS

    fun encode(
        tables: Map<String, List<Map<String, String>>>,
        exportedAt: Long,
        icons: List<IconPackCodec.IconEntry> = emptyList(),
        notIncluded: String = NOT_INCLUDED
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val mf = buildString {
                append("format=").append(FORMAT).append('\n')
                append("version=").append(VERSION).append('\n')
                append("exportedAt=").append(exportedAt).append('\n')
                SCHEMAS.keys.forEach { t ->
                    append(t).append('=').append(tables[t]?.size ?: 0).append('\n')
                }
                append("icons=").append(icons.size).append('\n')
                append("notIncluded=").append(notIncluded).append('\n')
            }
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(mf.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            SCHEMAS.forEach { (name, header) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(encodeTable(header, tables[name] ?: emptyList()))
                zip.closeEntry()
            }
            if (icons.isNotEmpty()) {
                zip.putNextEntry(ZipEntry(ICONS))
                zip.write(IconPackCodec.encode(icons))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** 全量校验后才返回；任一张表缺失 / 表头不符 / 行数不符都整包拒绝。 */
    fun decode(bytes: ByteArray): FullCsvPackage {
        val blobs = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var count = 0
            while (true) {
                val e = zin.nextEntry ?: break
                count++
                require(count <= MAX_ENTRIES) { "全量 CSV 包条目过多" }
                val name = e.name
                require(name in ALLOWED && !name.contains("..") && !name.startsWith("/")) {
                    "全量 CSV 包含非法条目：$name"
                }
                require(!e.isDirectory) { "全量 CSV 包不允许目录条目" }
                val buf = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = zin.read(chunk)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_ENTRY_BYTES) { "全量 CSV 包单表过大：$name" }
                    buf.write(chunk, 0, n)
                }
                blobs[name] = buf.toByteArray()
                zin.closeEntry()
            }
        }
        val rawManifest = blobs[MANIFEST]
            ?: throw IllegalArgumentException("全量 CSV 包缺 manifest.txt")
        val mf = String(rawManifest, Charsets.UTF_8).lines()
            .filter { it.isNotBlank() }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        require(mf["format"] == FORMAT) { "不是本 App 的全量 CSV 包" }
        val pkgVersion = mf["version"].orEmpty()
        // 第 198 批：新版 MUST 能读 VERSION=1 旧包（旧 5 列由集中转换器补齐）。
        // 第 199 批：新版 MUST 能读 VERSION=1/2 旧包（缺分析两段按空列表兼容）。
        // 第 201 批：新版 MUST 能读 VERSION=1/2/3 旧包（缺列由 decodeTable 按列名补空串）。
        require(pkgVersion == VERSION.toString() || pkgVersion == "1" ||
                pkgVersion == "2" || pkgVersion == "3") {
            "全量 CSV 包版本不支持：" + pkgVersion
        }
        val tables = LinkedHashMap<String, List<Map<String, String>>>()
        val legacy = pkgVersion == "1" || pkgVersion == "2"
        SCHEMAS.forEach { (name, header) ->
            val blob = blobs[name]
            // 第 198 批：VERSION=1 旧包没有关联两段，按空列表兼容（新版 MUST 能读旧包）。
            if (blob == null && legacy && (name == LINK_GROUPS || name == LINK_MEMBERS)) {
                tables[name] = emptyList()
                return@forEach
            }
            // 第 199 批：VERSION=1/2 旧包没有分析两段，按空列表兼容。
            if (blob == null && legacy && (name == KNOT_POINTS || name == SECURITIES)) {
                tables[name] = emptyList()
                return@forEach
            }
            require(blob != null) { "全量 CSV 包缺表：$name" }
            val rows = decodeTable(blob, header)
            require((mf[name]?.toIntOrNull() ?: -1) == rows.size) {
                "$name 行数与 manifest 不符，可能是半截包"
            }
            tables[name] = rows
        }
        // 图标损坏 / 手工删掉 icons.zip 都只当作「不带图标」，MUST NOT 阻断数据。
        val icons = blobs[ICONS]?.let {
            runCatching { IconPackCodec.decode(it) }.getOrDefault(emptyList())
        } ?: emptyList()
        return FullCsvPackage(mf, tables, icons)
    }

    fun encodeTable(header: List<String>, rows: List<Map<String, String>>): ByteArray {
        val sb = StringBuilder()
        sb.append(header.joinToString(",")).append("\r\n")
        rows.forEach { row ->
            sb.append(header.joinToString(",") { col -> escape(row[col].orEmpty()) })
                .append("\r\n")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeTable(bytes: ByteArray, header: List<String>): List<Map<String, String>> {
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val raw = parseRows(text)
        if (raw.isEmpty()) return emptyList()
        val head = raw.first().map { it.trim() }
        header.forEach { c -> require(c in head) { "表头缺少列：$c" } }
        val idx = header.associateWith { head.indexOf(it) }
        return raw.drop(1)
            .filter { r -> r.any { c -> c.isNotBlank() } }
            .map { r ->
                val m = LinkedHashMap<String, String>()
                // 第 198 批：旧包的多余列（旧 5 个关联列）MUST 保留在 map 里，
                // 否则 FullCsvPlanner 的集中转换器读不到、关联会静默丢失。
                head.forEachIndexed { i, c -> m[c] = r.getOrElse(i) { "" } }
                header.forEach { c -> if (c !in m) m[c] = "" }
                m
            }
    }

    // 用 ASCII 码而非字符字面量，避免静态检查把字符里的引号误判成未闭合字符串
    // （与 CsvCodec.QUOTE_CODE 同一口径）。
    private const val QUOTE_CODE = 0x22
    private val QUOTE: Char = QUOTE_CODE.toChar()

    fun escape(s: String): String =
        if (s.any { it == ',' || it.code == QUOTE_CODE || it == '\n' || it == '\r' }) {
            QUOTE.toString() + s.replace(
                QUOTE.toString(), QUOTE.toString() + QUOTE.toString()
            ) + QUOTE.toString()
        } else s

    /** 逐字符状态机：正确处理引号内的逗号、双引号转义与换行。 */
    internal fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch.code == QUOTE_CODE) {
                        if (i + 1 < text.length && text[i + 1].code == QUOTE_CODE) {
                            field.append(QUOTE); i++
                        } else inQuotes = false
                    } else field.append(ch)
                }
                ch.code == QUOTE_CODE -> inQuotes = true
                ch == ',' -> { row += field.toString(); field.setLength(0) }
                ch == '\n' -> {
                    row += field.toString().removeSuffix("\r")
                    rows += row.toList(); row.clear(); field.setLength(0)
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row.toList()
        }
        return rows
    }
}
