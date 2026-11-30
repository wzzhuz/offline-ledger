package com.zwz.offlineledger.core

/**
 * 第 98 批：账户名里的「卡种词」归一，纯 JVM、零依赖。
 *
 * 支付宝 / 微信账单原文写「交通银行信用卡(2203)」「中国银行储蓄卡(1122)」，
 * 本机账户习惯命名成「交通银行」「中国银行」（不带卡种词），也有反过来
 * 把本机账户命名为「交通银行信用卡」的用法。两边字面不同但指同一家银行，
 * 精确等值匹配会把外部导入判成「账户不存在」。
 *
 * 归一只用于**匹配时计算**，MUST NOT 改写落库名称、MUST NOT 写回账户表。
 * 精确匹配优先，归一只是无命中时的第二口径（见 resolveAccount）。
 */
object AccountNameNormalizer {

    /** 与 TextIntakeInspector 既有词表一致；不扩到「贷记卡」等长尾，避免误伤。 */
    val CARD_KINDS = listOf("信用卡", "储蓄卡", "借记卡")

    /**
     * 去掉尾部的卡种词。结果为空时返回原 trimmed 名，
     * MUST NOT 把「信用卡」这种本身就是账户名的值抹成空串。
     */
    fun stripCardKind(name: String): String {
        val trimmed = name.trim()
        var out = trimmed
        for (kind in CARD_KINDS) {
            if (out.length > kind.length && out.endsWith(kind)) {
                out = out.removeSuffix(kind).trim()
                break
            }
        }
        return out.ifBlank { trimmed }
    }
}

/** 顶层快捷函数，供 core / backup.csv / ui.assets 共用同一份实现。 */
fun stripCardKind(name: String): String = AccountNameNormalizer.stripCardKind(name)
