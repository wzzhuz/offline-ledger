package com.zwz.offlineledger.core.account

import com.zwz.offlineledger.data.model.AccountType

/**
 * 第 203 批：投资账户品种注册表 + 账户表单规格。
 *
 * investmentKind 是 AccountEntity 上已有的 String? 列；加品种只改本注册表与展示模板，
 * 不改主表、不改 DB 版本、不动余额规则与唯一统计口径（与关联层同一条架构纪律）。
 *
 * null（旧备份缺列）兜底为「不显示任何专项区块」，MUST NOT 再按证券兜底：
 * 零钱通 / 余额宝等第三方现金管理既不是证券也不是定期。
 */
object InvestmentKindRegistry {
    const val DEPOSIT = "DEPOSIT"
    const val SECURITY = "SECURITY"
    const val MONEY_FUND = "MONEY_FUND"
    const val WEALTH = "WEALTH"
    const val OTHER = "OTHER"
    const val CUSTOM_PREFIX = "CUSTOM:"

    /** 银行侧识别 = 中行流水「对方卡号尾 4 + 识别词」这一类才有意义。 */
    data class KindSpec(
        val key: String?,
        val label: String,
        val bankFlowRecognizable: Boolean,
        val showsSecurityAnalysis: Boolean,
        val showsDepositLots: Boolean
    )

    val BUILT_IN: List<KindSpec> = listOf(
        KindSpec(SECURITY, "证券", true, true, false),
        KindSpec(DEPOSIT, "定期一本通", true, false, true),
        KindSpec(MONEY_FUND, "货币基金（零钱通 / 余额宝）", false, false, false),
        KindSpec(WEALTH, "银行理财 / 基金", false, false, false),
        KindSpec(OTHER, "其它投资", false, false, false)
    )

    fun customLabel(raw: String): String = raw.removePrefix(CUSTOM_PREFIX).trim()
    fun encodeCustom(label: String): String = CUSTOM_PREFIX + label.trim()
    fun isCustom(raw: String?): Boolean = raw != null && raw.startsWith(CUSTOM_PREFIX)

    /** null / 空 → null，调用方据此不显示任何品种专项区块。 */
    fun specOf(raw: String?): KindSpec? {
        if (raw.isNullOrBlank()) return null
        if (isCustom(raw)) return KindSpec(raw, customLabel(raw!!), false, false, false)
        return BUILT_IN.firstOrNull { it.key == raw }
            ?: KindSpec(raw, "其它（" + raw + "）", false, false, false)
    }

    /** chips 选项：首项 null = 未指定（保守兜底）。已选自定义值追加进列表，保证选中态可见。 */
    fun options(current: String?): List<Pair<String?, String>> {
        val base = mutableListOf<Pair<String?, String>>(null to "未指定（不显示专项）")
        BUILT_IN.forEach { base.add(it.key to it.label) }
        if (isCustom(current) && base.none { it.first == current }) {
            base.add(current to customLabel(current!!))
        }
        return base
    }
}

/**
 * 第 203 批：账户表单可见性规格。
 * 编辑页 / 新建页 MUST 用同一份规格决定哪些区块出现，
 * 不再把 `if (type == AccountType.INVESTMENT)` 式的字段堆叠散在表单体里，
 * 后续加品种专属字段 = 注册表改一项，表单文件零改动。
 */
data class AccountFormSpec(
    val showInvestmentKind: Boolean,
    val showCardKind: Boolean,
    val showBankRecognition: Boolean,
    val showBilling: Boolean
) {
    companion object {
        fun of(type: AccountType, investmentKind: String?): AccountFormSpec {
            val isInvestment = type == AccountType.INVESTMENT
            val spec = if (isInvestment) InvestmentKindRegistry.specOf(investmentKind) else null
            return AccountFormSpec(
                showInvestmentKind = isInvestment,
                // 卡种只对实体卡有意义；投资理财 / 充值储值卡隐藏并在保存时清空。
                showCardKind = type == AccountType.ASSET || type == AccountType.LIABILITY,
                showBankRecognition = isInvestment && spec?.bankFlowRecognizable == true,
                showBilling = type == AccountType.LIABILITY
            )
        }
    }
}
