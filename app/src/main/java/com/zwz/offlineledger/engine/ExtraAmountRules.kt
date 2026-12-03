package com.zwz.offlineledger.engine

import com.zwz.offlineledger.data.model.RecordType

/**
 * 第 67 批：附加金额（优惠 / 手续费）唯一校验入口，纯 JVM。
 *
 * 口径来自一羽记账官方 CSV 手册：
 * - 「优惠」= 支出类型附加金额，必须为正数；
 *   手册另写「不能超过账单金额」，但同一手册把「金额」定义为实际金额（实付），
 *   而本 App 的账单金额（原价）= 实付 + 优惠，故把优惠与实付列比上界不是
 *   有效约束：按原价读恒真、按实付读与官方定义自相矛盾（第 129 批翻转）。
 * - 「手续费」= 转账类型附加金额，填写负数金额表示转账优惠。
 * 本 App 的 `amountCents` 恒为实际金额（实付），原价由整数加法推导。
 */
object ExtraAmountRules {

    /** @return null 表示合法；否则返回可直接展示的错误文案。 */
    fun validate(
        type: RecordType,
        amountCents: Long,
        discountCents: Long?,
        feeCents: Long?
    ): String? {
        if (discountCents != null && feeCents != null) {
            return "一笔流水不能同时有优惠与手续费"
        }
        if (type == RecordType.TRANSFER && discountCents != null) {
            return "优惠不适用于转账，请改用转账优惠（负手续费）"
        }
        if (type != RecordType.TRANSFER && feeCents != null) {
            return "手续费仅适用于转账"
        }
        if (type == RecordType.SETTLEMENT &&
            (discountCents != null || feeCents != null)
        ) {
            return "报销 / 退款不支持附加金额"
        }
        discountCents?.let { d ->
            if (d <= 0L) return "优惠金额必须大于 0"
            // 第 129 批：删除「优惠相对实付的上界」拦截。
            // 实付 5 / 优惠 10 → 账单金额（原价）15，数学上完全成立；
            // 统计与余额仍只按 amountCents=5 计，不存在任何算错的路径。
            // 自动记账另有「原价 = 实付 + 优惠」算术护栏，不因此放宽。
            // 转账手续费的 abs(fee) < amount 是另一回事：那里实际扣款不能为负，
            // 故下面的 fee 分支保持原样。
        }
        feeCents?.let { f ->
            if (f == 0L) return "手续费 / 转账优惠不能为 0"
            if (kotlin.math.abs(f) >= amountCents) {
                return "手续费 / 转账优惠不能大于等于转账金额"
            }
        }
        return null
    }

    /** 原价 = 实付 + 优惠；无优惠时返回 null（UI 不显示划线原价）。 */
    fun originalCents(amountCents: Long, discountCents: Long?): Long? =
        discountCents?.takeIf { it > 0L }?.let { amountCents + it }

    /** 转账实际扣款 = 金额 + 手续费（负 fee 即少扣）。 */
    fun transferDebitCents(amountCents: Long, feeCents: Long?): Long =
        amountCents + (feeCents ?: 0L)
}
