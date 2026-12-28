package com.zwz.offlineledger.ui.components

import androidx.compose.ui.graphics.Color
import com.zwz.offlineledger.core.money.Cents

/**
 * 第 190 批：投资行方向展示的**唯一出口**，两套列表卡 + 详情页 MUST 共用。
 *
 * 方向来自只读派生列 investmentDirection（1 投入 / -1 收回 / 0 未知），
 * 由 JOIN 到的账户类型算出；MUST NOT 用 principal == amount 猜方向。
 * 词取通用会计口径「投入 / 收回」：银行定期（存入/支取清户）、基金（申购/赎回）、
 * 证券（银证转入/转出）都成立；类型名「投资」保持不变。
 */
object InvestmentDisplay {
    /** 列表主标题，带「投资·」前缀，一眼区分普通转账。 */
    fun label(dir: Int): String = when (dir) {
        1 -> "投资·投入"
        -1 -> "投资·收回"
        else -> "投资"
    }

    fun directionWord(dir: Int): String = when (dir) {
        1 -> "投入本金"
        -1 -> "收回本金"
        else -> "未知"
    }

    /** 结算收回（损益已实现）时主标题再具体一点。 */
    fun label(dir: Int, gainCents: Long?): String =
        if (dir == -1 && gainCents != null && gainCents != 0L) "投资·结算收回"
        else label(dir)

    /** 与转账 ⇄ 明显不同的成对箭头。 */
    fun arrow(dir: Int): String = when (dir) {
        1 -> "⇒"
        -1 -> "⇐"
        else -> "◇"
    }

    /**
     * 第 201 批：投入 / 收回 / 已完全取回三态色。
     * MUST NOT 借 ExpenseRed / IncomeGreen：那两个是收支语义色且随「配色反转」翻，
     * 投资行染红染绿会误导成进了收支统计。三态都在同一投资色系内区分。
     */
    private val INVEST_IN = Color(0xFF5B6BC0)
    private val INVEST_OUT = Color(0xFF2E8B8B)
    private val INVEST_CLOSED = Color(0xFF8A8F9C)

    /** 两套列表卡 + 详情页组卡共用的唯一出口。 */
    fun accent(dir: Int, lotStatus: String? = null): Color = when {
        lotStatus == "CLOSED" -> INVEST_CLOSED
        dir == 1 -> INVEST_IN
        dir == -1 -> INVEST_OUT
        else -> INVEST_IN
    }

    /** 完全取回徽标文案；非 CLOSED 返回 null。 */
    fun closedBadge(lotStatus: String?): String? =
        if (lotStatus == "CLOSED") "已结清" else null

    /** 副行收益 / 亏损文案；非结算行恒 null。 */
    fun gainText(amountCents: Long, principalCents: Long?): String? {
        val p = principalCents ?: return null
        val g = amountCents - p
        if (g == 0L) return null
        val sign = if (g > 0) "+" else "-"
        return (if (g > 0) "收益 " else "亏损 ") + sign +
            Cents(kotlin.math.abs(g)).toYuanString() + " 元"
    }
}
