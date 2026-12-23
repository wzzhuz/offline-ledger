package com.zwz.offlineledger.core.intake

import com.zwz.offlineledger.core.stripCardKind

import com.zwz.offlineledger.data.model.RecordType
import com.zwz.offlineledger.engine.ExtraAmountRules
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * 第 87 批：支付宝账单详情原文的只读解析器。
 *
 * - 纯 JVM，无 Android / Room 依赖，便于粘贴试解析与 JVM 单测。
 * - 主金额靠「状态锚点前最近独立金额行」选，不靠金额候选唯一。
 * - 优惠靠「原价 = 实付 + 优惠」整数分算术校验，不靠候选数量。
 * - 严格充分条件不满足时 readyForAutoCommit=false；调用方 MUST 降级草稿。
 */
object TextIntakeInspector {

    const val MAX_CHARS = 20_000

    private val AMOUNT_TEXT = Regex("-?\\d[\\d,]*\\.\\d{2}")
    private val MONEY_LINE = Regex("^-?\\d+\\.\\d{2}$")
    /**
     * 第 102 批：草稿手输支持整数与 1 位小数。
     * 注意 MONEY_LINE（原文抽取）仍严格两位小数，MUST NOT 放宽——
     * 否则订单号 / 商品说明里的裸数字会被误判成金额。
     */
    private val MONEY_PARSE = Regex("^(\\d+)(?:\\.(\\d{1,2}))?$")
    /** 车牌：省份简称 + 大写字母 + 5~6 位字母数字，如「苏A777XG」。 */
    private val PLATE = Regex(
        "[京津沪渝冀豫云辽黑湘皖鲁新苏浙赣鄂桂甘晋蒙陕吉闽贵粤青藏川宁琼使领][A-Z][A-Z0-9]{5,6}"
    )
    private val DATE_TIME_LINE = Regex("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$")
    /** 第 98 批：卡种词改为可选项，纯银行名 + (尾号) 也能抽到。 */
    private val ACCOUNT_LINE = Regex("""^(.+?)\((\d{4})\)$""")
    private val LONG_ORDER = Regex("^\\d{20,}$")
    private val MASK_LINE = Regex("^\\d{4} \\*{6}.*$")
    private val POINTS_LINE = Regex("^已领取\\d+积分$")
    private val DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** 第 100 批：微信凭证是中文日期、月日不补零；uuuu 避免 year-of-era 解析失败。 */
    private val CN_DATE_TIME = Regex("^\\d{4}年\\d{1,2}月\\d{1,2}日 \\d{2}:\\d{2}:\\d{2}$")
    private val CN_DT = DateTimeFormatter.ofPattern("uuuu年M月d日 HH:mm:ss")
    private val YUAN_MONEY = Regex("￥(\\d+\\.\\d{2})")
    private val WECHAT_EXPENSE_MARKERS = setOf("商户全称", "交易单号", "支付方式", "当前状态")
    private val WECHAT_TRANSFER_STATUS = setOf("已存入零钱", "已收钱", "对方已收钱")

    private val PAGE_MARKERS = setOf(
        "账单管理", "收单机构", "商家订单号", "支付奖励", "账单分类", "付款方式",
    )

    fun from(
        source: String,
        text: String?,
        rules: TextIntakeRuleSet = TextIntakeRules.DEFAULT,
    ): TextIntakePreview {
        val raw = text.orEmpty()
        val original = raw.length
        val truncated = original > MAX_CHARS
        val shown = if (truncated) raw.take(MAX_CHARS) else raw
        val lines = shown.split(Regex("\\r?\\n")).map(::cleanLine)
        val clean = lines.filter { it.isNotEmpty() }
        val preview = when {
            isWechatExpense(clean) ->
                parseWechatExpense(source, shown, clean, truncated, original, rules)
            isWechatTransfer(clean) ->
                wechatTransferPreview(source, shown, truncated, original)
            else -> parseAlipay(source, shown, clean, truncated, original, rules)
        }
        // 第 102 批：文本特征分类对支付宝 / 微信三条分支统一注入，
        // 不侵入各自解析逻辑；资金流转类 commitDraft 为 null，自然跳过。
        val hit = matchTextCategory(shown, rules)
        return if (hit == null) preview else preview.copy(
            commitDraft = preview.commitDraft?.copy(textCategoryLabel = hit)
        )
    }

    private fun parseAlipay(
        source: String,
        shown: String,
        clean: List<String>,
        truncated: Boolean,
        original: Int,
        rules: TextIntakeRuleSet,
    ): TextIntakePreview {
        val amountCandidates = AMOUNT_TEXT.findAll(shown)
            .map { it.value }.distinct().toList()

        val statusIdx = clean.indexOfFirst { it in rules.statusWords }
        val statusWord = clean.getOrNull(statusIdx).orEmpty()
        var mainIdx = -1
        if (statusIdx > 0) {
            for (i in statusIdx - 1 downTo 0) {
                val l = clean[i]
                if (MONEY_LINE.matches(l) && l.startsWith("-")) {
                    mainIdx = i
                    break
                }
            }
        }
        val mainSignedYuan = clean.getOrNull(mainIdx).orEmpty()
        val mainYuan = mainSignedYuan.removePrefix("-")
        val amountCents = yuanToCentsAbs(mainYuan)

        // 第 160 批：支付宝「生活缴费 / 充值缴费」类账单用「创建时间」，
        // 不是「支付时间」（水费 / 燃气费真机样本）。标签按优先级取第一个
        // 合法秒级时间，与 parseWechatExpense 的多标签写法同构。
        // MUST NOT 放宽 DATE_TIME_LINE：订单号 / 积分 / 户号等裸数字一旦被
        // 当成时间，严格充分条件就被绕过，会写错账（第 87 批护栏）。
        val dtText = listOf(
            "支付时间", "创建时间", "交易时间", "付款时间", "扣款时间", "完成时间"
        ).map { label ->
            findValueAfterLabel(clean, label, 5) { DATE_TIME_LINE.matches(it) }
        }.firstOrNull { it.isNotBlank() }.orEmpty()
        val localDate = dtText.takeIf { it.isNotBlank() }
            ?.substring(0, 10)?.replace("-", "")?.toIntOrNull()
        val timestamp = parseTimestamp(dtText)

        val accountRaw = findValueAfterLabel(clean, "付款方式", 5) { ACCOUNT_LINE.matches(it) }
        val accountMatch = ACCOUNT_LINE.matchEntire(accountRaw)
        val accountName = accountMatch?.groupValues?.get(1)
            ?.let(::stripCardKind)
            ?.takeIf { it.isNotBlank() && it.length <= 20 && !it.contains("*") }
            .orEmpty()
        val cardLast4 = accountMatch?.groupValues?.get(2).orEmpty()

        val sourceId = findOrderId(clean)
        val billCategory = findMeaningfulAfterLabel(clean, "账单分类", 6, rules)
        val categoryRoot = rules.categoryMap[billCategory]

        val counterparty = findCounterparty(clean, mainIdx, rules)
        val pageMarkers = PAGE_MARKERS.count { marker -> clean.any { it == marker } }

        var originalYuan = ""
        var discountYuan = ""
        var discountLabel = ""
        var discountPartCount = 0
        if (statusIdx >= 0) {
            val originalIdx = (statusIdx + 1 until clean.size).firstOrNull { clean[it] == "订单金额" }
            if (originalIdx != null) {
                originalYuan = findValueAfterLabel(clean, "订单金额", 4) { MONEY_LINE.matches(it) && !it.startsWith("-") }
            }
            // 第 197 批：同一屏可能出现多项优惠（碰一下立减 / 到店支付红包 等）。
            // 旧逻辑只取第一条优惠词后的第一个金额，恒等式被误判不成立而降级草稿；
            // 这里把状态锚点后所有优惠词行都收进同一优惠块，金额行按索引去重，
            // 再按整数分求和。护栏不放宽：仍只认窗口 4 行内的负号独立两位小数金额行，
            // MUST NOT 跨到状态锚点之前，MUST NOT 猜值。
            val discountIdxs = (statusIdx + 1 until clean.size).filter { i ->
                val l = clean[i]
                l != "订单金额" && rules.discountWords.any { w -> l.contains(w) }
            }
            val usedMoneyIdx = mutableSetOf<Int>()
            val parts = mutableListOf<String>()
            for (idx in discountIdxs) {
                val moneyIdx = findFirstDiscountMoneyIndex(clean, idx + 1, 4)
                if (moneyIdx >= 0 && usedMoneyIdx.add(moneyIdx)) parts += clean[moneyIdx]
            }
            discountPartCount = parts.size
            if (discountIdxs.isNotEmpty()) discountLabel = clean[discountIdxs.first()]
            val partCents = parts.mapNotNull { yuanToCentsAbs(it) }
            // 单项时与原文文本一致；多项时写成同构的负号两位小数合计，
            // 草稿「优惠」行、discountCents 与算术护栏三者口径一致。
            discountYuan = if (partCents.isNotEmpty() && partCents.size == parts.size) {
                "-" + centsToYuanText(partCents.sum())
            } else parts.firstOrNull().orEmpty()
        }

        val originalCents = yuanToCentsAbs(originalYuan)
        var discountCents = yuanToCentsAbs(discountYuan.removePrefix("-"))
        val warnings = mutableListOf<String>()
        val missing = mutableListOf<String>()

        var hasDiscountBlock = originalYuan.isNotBlank() || discountYuan.isNotBlank() || discountLabel.isNotBlank()
        var arithmeticOk = true
        if (hasDiscountBlock) {
            if (originalYuan.isBlank() || discountYuan.isBlank() || amountCents == null || originalCents == null || discountCents == null) {
                arithmeticOk = false
                warnings += "优惠信息不完整，未抽取优惠金额"
            } else if (originalCents != amountCents + discountCents) {
                arithmeticOk = false
                warnings += "原价 / 优惠 / 实付算术不成立"
            }
            if (!arithmeticOk) discountCents = null
        } else {
            discountCents = null
        }

        if (discountPartCount > 1) {
            warnings += "检测到多项优惠（$discountPartCount 项），已按整数分合计校验"
        }
        if (amountCandidates.size > 1) {
            warnings += "存在多个金额候选，已由状态锚点选主金额"
        }
        if (billCategory.isNotBlank() && categoryRoot == null) {
            warnings += "账单分类「$billCategory」未映射，分类留空"
        }
        if (pageMarkers < 2) {
            missing += "页面特征不足，不外推为支付宝账单详情"
        }
        if (truncated) missing += "原文超过 20000 字符"
        if (mainIdx < 0 || mainSignedYuan.isBlank() || amountCents == null || amountCents <= 0L) {
            missing += "未找到负号主金额"
        }
        if (statusWord.isBlank()) missing += "未找到状态锚点"
        if (localDate == null || timestamp <= 0L) missing += "未找到合法支付时间"
        if (counterparty.isBlank()) missing += "未找到收款方线索"
        if (accountName.isBlank() || cardLast4.isBlank()) missing += "未找到账户名与尾号"
        if (sourceId.isBlank()) missing += "未找到订单号"
        if (!arithmeticOk) missing += "优惠算术未通过"
        if (amountCents != null) {
            val err = ExtraAmountRules.validate(
                RecordType.EXPENSE,
                amountCents,
                discountCents,
                null,
            )
            if (err != null) missing += err
        }

        val ready = missing.isEmpty()
        val draft = TextIntakeCommitDraft(
            importSource = "alipay",
            sourceId = sourceId,
            amountCents = amountCents ?: 0L,
            amountYuan = mainYuan,
            discountCents = discountCents,
            discountYuan = discountYuan,
            originalYuan = originalYuan,
            localDate = localDate ?: 0,
            timestamp = timestamp,
            accountName = accountName,
            cardLast4 = cardLast4,
            categoryRoot = categoryRoot,
            category = "",
            billCategory = billCategory,
            counterparty = counterparty,
            description = "",
            note = "",
            statusWord = statusWord,
            discountLabel = discountLabel,
            pageMarkers = pageMarkers,
            warnings = warnings + missing,
        )

        return TextIntakePreview(
            source = source,
            rawText = shown,
            truncated = truncated,
            originalCharCount = original,
            amountCandidates = amountCandidates,
            hasDirection = mainIdx >= 0,
            hasTime = localDate != null && timestamp > 0L,
            hasCounterparty = counterparty.isNotBlank(),
            readyForAutoCommit = ready,
            missing = missing,
            warnings = warnings,
            commitDraft = draft,
        )
    }

    /** 支持「12」「12.5」「12.50」，返回正整数分；不允许 Float / Double 参与。 */
    fun yuanToCentsAbs(raw: String): Long? {
        var t = raw.trim().replace(",", "")
        if (t.startsWith("-")) t = t.removePrefix("-")
        val m = MONEY_PARSE.matchEntire(t) ?: return null
        val yuan = m.groupValues[1].toLongOrNull() ?: return null
        val frac = m.groupValues[2]
        // 「12.5」按 50 分处理，右补一位零；空则 00 分。
        val cents = when {
            frac.isEmpty() -> 0L
            frac.length == 1 -> (frac + "0").toLongOrNull() ?: return null
            else -> frac.toLongOrNull() ?: return null
        }
        if (yuan > Long.MAX_VALUE / 100L) return null
        return yuan * 100L + cents
    }

    /**
     * 第 102 批：按原文文本特征命中分类路径。
     * 普通 key 用 contains；内置伪 key「车牌号」用车牌正则。
     * 只返回第一个命中的路径，找不到返回 null，MUST NOT 猜值。
     */
    fun matchTextCategory(raw: String, rules: TextIntakeRuleSet): String? {
        for ((key, path) in rules.textCategoryRules) {
            val hit = if (key == "车牌号") PLATE.containsMatchIn(raw) else raw.contains(key)
            if (hit) return path
        }
        return null
    }

    private fun parseTimestamp(value: String): Long =
        if (!DATE_TIME_LINE.matches(value)) 0L else try {
            LocalDateTime.parse(value, DT).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            0L
        }

    private fun cleanLine(line: String): String {
        var t = line.trim()
        if (t == "logo" || t == "arrow" || t == "extend-icon") return ""
        t = t.removeSuffix("arrow").removeSuffix("extend-icon").trim()
        return t
    }

    private fun isNoise(line: String, rules: TextIntakeRuleSet): Boolean {
        if (line.isBlank()) return true
        if (line in rules.noiseLabels) return true
        if (POINTS_LINE.matches(line)) return true
        if (line.startsWith("已解锁") && line.contains("贴纸")) return true
        if (MASK_LINE.matches(line)) return true
        if (line == "logo" || line == "arrow" || line == "extend-icon") return true
        return false
    }

    private fun findValueAfterLabel(
        lines: List<String>,
        label: String,
        window: Int,
        accept: (String) -> Boolean,
    ): String {
        val idx = lines.indexOfFirst { it == label }
        if (idx < 0) return ""
        val end = minOf(lines.size, idx + 1 + window)
        for (i in idx + 1 until end) {
            if (accept(lines[i])) return lines[i]
        }
        return ""
    }

    /**
     * 第 197 批：优惠词行后窗口内第一条「负号独立金额行」的索引。
     * 返回索引而非文本，便于多项优惠按索引去重，MUST NOT 把同一金额算两遍；
     * MONEY_LINE 严格两位小数不放宽，找不到返回 -1，由算术护栏降级草稿。
     */
    private fun findFirstDiscountMoneyIndex(lines: List<String>, start: Int, window: Int): Int {
        val end = minOf(lines.size, start + window)
        for (i in start until end) {
            val l = lines[i]
            if (MONEY_LINE.matches(l) && l.startsWith("-")) return i
        }
        return -1
    }

    private fun findOrderId(lines: List<String>): String {
        val idx = lines.indexOfFirst { it == "订单号" }
        if (idx < 0) return ""
        val end = minOf(lines.size, idx + 8)
        for (i in idx + 1 until end) {
            if (LONG_ORDER.matches(lines[i])) return lines[i]
        }
        return ""
    }

    private fun findMeaningfulAfterLabel(
        lines: List<String>,
        label: String,
        window: Int,
        rules: TextIntakeRuleSet,
    ): String {
        val idx = lines.indexOfFirst { it == label }
        if (idx < 0) return ""
        val end = minOf(lines.size, idx + 1 + window)
        for (i in idx + 1 until end) {
            val l = lines[i]
            if (isNoise(l, rules) || MONEY_LINE.matches(l) || DATE_TIME_LINE.matches(l) || LONG_ORDER.matches(l)) continue
            return l
        }
        return ""
    }

    private fun findCounterparty(
        lines: List<String>,
        mainIdx: Int,
        rules: TextIntakeRuleSet,
    ): String {
        val fullIdx = lines.indexOfFirst { it == "收款方全称" }
        if (fullIdx >= 0) {
            val v = findMeaningfulAfterLabel(lines, "收款方全称", 4, rules)
            if (v.isNotBlank()) return v
        }
        val detailIdx = lines.indexOfFirst { it == "交易详情" }
        if (detailIdx >= 0) {
            val v = findMeaningfulAfterLabel(lines, "交易详情", 4, rules)
            if (v.isNotBlank()) return v
        }
        if (mainIdx > 0) {
            for (i in mainIdx - 1 downTo 0) {
                val l = lines[i]
                if (isNoise(l, rules) || MONEY_LINE.matches(l) || DATE_TIME_LINE.matches(l)) continue
                if (l in rules.statusWords || l in PAGE_MARKERS) continue
                if (l.startsWith("-")) continue
                return l
            }
        }
        return ""
    }

    // ────────────────── 第 100 批：微信凭证（剪贴板来源） ──────────────────

    /** 内容特征判定：商户全称 + 交易单号 + 中文秒级时间 + 支付成功，四者缺一不认。 */
    private fun isWechatExpense(clean: List<String>): Boolean =
        clean.any { it == "商户全称" } &&
            clean.any { it == "交易单号" } &&
            clean.any { CN_DATE_TIME.matches(it) } &&
            clean.any { it == "支付成功" }

    /** 资金流转类：连商户全称都没有，MUST NOT 外推成收入或转账。 */
    private fun isWechatTransfer(clean: List<String>): Boolean =
        clean.any { it in WECHAT_TRANSFER_STATUS } ||
            (clean.any { it == "转账单号" } && clean.none { it == "商户全称" })

    /**
     * 微信支付凭证的金额是图片，系统「全选 → 复制」拿不到。
     * 因此本分支 readyForAutoCommit 恒 false，只产出可编辑的预填草稿：
     * 时间（秒级）/ 商户全称 / 支付方式 / 交易单号 / 商品作备注，金额由使用者补。
     * 第 2 类「原价 ￥30.00 + 优惠 ￥8.00」推导实付作为可改候选，仍须手工保存；
     * 但优惠本身是原文明确文本，第 130 批起随草稿保留 discountCents，MUST NOT 再丢弃。
     */
    private fun parseWechatExpense(
        source: String,
        shown: String,
        clean: List<String>,
        truncated: Boolean,
        original: Int,
        rules: TextIntakeRuleSet,
    ): TextIntakePreview {
        val amountCandidates = AMOUNT_TEXT.findAll(shown)
            .map { it.value }.distinct().toList()
        val dtText = listOf("支付时间", "转账时间", "收款时间")
            .map { label -> findValueAfterLabel(clean, label, 3) { CN_DATE_TIME.matches(it) } }
            .firstOrNull { it.isNotBlank() }.orEmpty()
        val parsedDt = parseCnTimestamp(dtText)
        val counterparty = findMeaningfulAfterLabel(clean, "商户全称", 3, rules)
        val sourceId = findWechatOrderId(clean)
        val payRaw = findMeaningfulAfterLabel(clean, "支付方式", 3, rules)
        val accountMatch = ACCOUNT_LINE.matchEntire(payRaw)
        val accountName = (accountMatch?.groupValues?.get(1) ?: payRaw)
            .let(::stripCardKind)
            .takeIf { it.isNotBlank() && it.length <= 20 && !it.contains("*") }
            .orEmpty()
        val cardLast4 = accountMatch?.groupValues?.get(2).orEmpty()
        val note = findMeaningfulAfterLabel(clean, "商品", 3, rules)
        val pageMarkers = WECHAT_EXPENSE_MARKERS.count { m -> clean.any { it == m } }

        var amountYuan = ""
        var amountCents = 0L
        var originalYuan = ""
        var discountYuan = ""
        /** 第 130 批：优惠是原文明确文本，只是实付是候选，两者 MUST NOT 一起丢。 */
        var discountCents: Long? = null
        var needsReview = false
        val origRaw = findValueAfterLabel(clean, "原价", 2) { YUAN_MONEY.containsMatchIn(it) }
        val discRaw = findValueAfterLabel(clean, "优惠", 2) { YUAN_MONEY.containsMatchIn(it) }
        val orig = YUAN_MONEY.find(origRaw)?.groupValues?.get(1)
        val disc = YUAN_MONEY.find(discRaw)?.groupValues?.get(1)
        if (orig != null && disc != null) {
            val oc = yuanToCentsAbs(orig)
            val dc = yuanToCentsAbs(disc)
            if (oc != null && dc != null && oc > dc) {
                val cents = oc - dc
                amountYuan = centsToYuanText(cents)
                amountCents = cents
                originalYuan = orig
                discountYuan = disc
                // 第 130 批：dc 是原文给出的真值，不是推导候选；
                // 落库前仍过 commitTextIntake 的 ExtraAmountRules（只校验 d > 0）。
                discountCents = dc
                needsReview = true
            }
        }

        val warnings = mutableListOf<String>()
        val missing = mutableListOf<String>()
        warnings += "微信支付凭证的金额是图片，系统全选复制不到"
        missing += "原文未给出实付金额（微信金额为图片不可复制），请核对后手工保存"
        if (needsReview) {
            warnings += "实付 $amountYuan 元由原价 $originalYuan − 优惠 $discountYuan 推导，是可改候选"
        }
        if (cardLast4.isBlank()) {
            warnings += "支付方式「$payRaw」未带尾号，按纯名匹配账户；匹配不到请在草稿里改"
        }
        if (parsedDt == null) missing += "未找到合法支付时间"
        if (sourceId.isBlank()) missing += "未找到交易单号"
        if (truncated) missing += "原文超过 20000 字符"

        val draft = TextIntakeCommitDraft(
            importSource = "wechat",
            sourceId = sourceId,
            amountCents = amountCents,
            amountYuan = amountYuan,
            // 第 130 批：原文优惠随草稿保留；改实付 / 点「清除优惠」时由 DraftForm 置空。
            discountCents = discountCents,
            discountYuan = discountYuan,
            originalYuan = originalYuan,
            localDate = parsedDt?.first ?: 0,
            timestamp = parsedDt?.second ?: 0L,
            accountName = accountName,
            cardLast4 = cardLast4,
            categoryRoot = null,
            category = "",
            billCategory = "",
            counterparty = counterparty,
            description = "",
            note = note,
            statusWord = "支付成功",
            discountLabel = if (discountYuan.isNotBlank()) "微信优惠" else "",
            pageMarkers = pageMarkers,
            warnings = warnings + missing,
            amountNeedsReview = needsReview,
        )
        return TextIntakePreview(
            source = source,
            rawText = shown,
            truncated = truncated,
            originalCharCount = original,
            amountCandidates = amountCandidates,
            hasDirection = false,
            hasTime = parsedDt != null,
            hasCounterparty = counterparty.isNotBlank(),
            // 金额门槛 MUST NOT 为覆盖渠道而放宽：微信永远只到草稿。
            readyForAutoCommit = false,
            missing = missing,
            warnings = warnings,
            commitDraft = draft,
        )
    }

    /** 转账 / 收款类只显示原文与提示，不生成草稿、不预填方向。 */
    private fun wechatTransferPreview(
        source: String,
        shown: String,
        truncated: Boolean,
        original: Int,
    ): TextIntakePreview {
        val warnings = listOf(
            "疑似微信资金流转（已存入零钱 / 已收钱 / 对方已收钱 / 转账），不预填收支方向",
            "这类原文连商户全称与金额都没有，MUST NOT 外推成收入或转账；确实要记请回主账本手工记一笔",
        )
        val missing = listOf("疑似资金流转，不进自动记账解析")
        return TextIntakePreview(
            source = source,
            rawText = shown,
            truncated = truncated,
            originalCharCount = original,
            amountCandidates = AMOUNT_TEXT.findAll(shown).map { it.value }.distinct().toList(),
            hasDirection = false,
            hasTime = false,
            hasCounterparty = false,
            readyForAutoCommit = false,
            missing = missing,
            warnings = warnings,
            commitDraft = null,
        )
    }

    private fun parseCnTimestamp(value: String): Pair<Int, Long>? =
        if (!CN_DATE_TIME.matches(value)) null else try {
            val dt = LocalDateTime.parse(value, CN_DT)
            val ts = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val d = dt.year * 10000 + dt.monthValue * 100 + dt.dayOfMonth
            d to ts
        } catch (_: DateTimeParseException) {
            null
        }

    /** 幂等键只认交易单号 / 转账单号；商户单号 MUST NOT 使用。 */
    private fun findWechatOrderId(lines: List<String>): String {
        for (label in listOf("交易单号", "转账单号")) {
            val idx = lines.indexOfFirst { it == label }
            if (idx < 0) continue
            val end = minOf(lines.size, idx + 6)
            for (i in idx + 1 until end) {
                if (LONG_ORDER.matches(lines[i])) return lines[i]
            }
        }
        return ""
    }

    private fun centsToYuanText(cents: Long): String =
        (cents / 100L).toString() + "." + (cents % 100L).toString().padStart(2, '0')
}
