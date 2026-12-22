package com.zwz.offlineledger.core

import com.zwz.offlineledger.core.money.Cents

/**
 * 第 195 批：账户级「未收回本金池」重算器（纯 JVM、无 DB、可单测）。
 *
 * 背景：中行灵活定期支持提前预约取回部分，故「取回笔数 > 买入笔数」是常态；
 * 且中行文件按年份倒序导入（overlapsInitialDate 强制），买入行可能跨年、
 * 在到期行之后才入库。逐笔配对 / 导入当下推算本金在这两种情形下都无解。
 *
 * 模型：按投资账户维护一个累计未收回本金池，时间正序遍历该账户全库
 * INVESTMENT 行。买入行 += amount；部分取回行 -= amount（gain=0，成本法）；
 * 结算行 principal = 结算前池余额、gain = amount - 池余额、池归零。
 * 与笔数、跨年、取回节奏完全无关。
 *
 * MUST NOT 依赖 linkedInvestmentId / 逐笔配对；
 * MUST NOT 改金额、账户、时间、sourceId、分类、excludeFromStats。
 */
data class InvestmentPoolRow(
    /** 已有记录 id（重算）或负数下标（预览推演）：-(行下标+1)。 */
    val key: Long,
    val localDate: Int,
    val timestamp: Long,
    val amountCents: Long,
    /** true = 买入（资金→投资账户）；false = 取回（投资账户→资金）。 */
    val isBuy: Boolean,
    /** 人工显式标「最终结算/清户」；null/默认 = 由自动判定。 */
    val finalSettlement: Boolean = false
)

data class InvestmentPoolResult(
    /** key → 本金快照（分）；买入行与部分取回行恒等于 amount。 */
    val principals: Map<Long, Long>,
    /** 累计投入 / 累计到账（分）。 */
    val totalInvestedCents: Long,
    val totalReturnedCents: Long,
    /** Σ(amount - principal) = 累计已实现损益。 */
    val gainCents: Long,
    /** 期末未收回本金；正常收敛后应为 0。 */
    val endingPoolCents: Long,
    /** 判为最终结算的 key（按时间正序最后一笔结算）。 */
    val settlementKey: Long?,
    /** 只读诊断：数据不全 / 累计亏损 / 收益率超限 / 重复结算等。 */
    val warnings: List<String>
)

object InvestmentPool {
    /** 累计收益率上限（默认 20%，可由调用方覆盖）。不做年化：分批取回时持有天数无统一口径。 */
    const val DEFAULT_MAX_CUMULATIVE_RATE = 0.20

    fun recompute(
        rows: List<InvestmentPoolRow>,
        maxCumulativeRate: Double = DEFAULT_MAX_CUMULATIVE_RATE
    ): InvestmentPoolResult {
        val ordered = rows.sortedWith(
            compareBy<InvestmentPoolRow> { it.localDate }
                .thenBy { it.timestamp }
                .thenBy { it.key }
        )
        val principals = LinkedHashMap<Long, Long>()
        val warnings = mutableListOf<String>()
        var pool = 0L
        var invested = 0L
        var returned = 0L
        var settlementKey: Long? = null
        var gain = 0L
        for (r in ordered) {
            if (r.isBuy) {
                pool += r.amountCents
                invested += r.amountCents
                principals[r.key] = r.amountCents
                continue
            }
            returned += r.amountCents
            // 第 195 批关键保护：池为 0 说明对应买入行尚未导入（年份倒序的中间态）。
            // MUST NOT 判结算，否则 principal=0、gain=全额到账，制造巨额假收益；
            // 也 MUST NOT 让池转负（余额规则会打穿投资账户）。
            if (pool <= 0L) {
                principals[r.key] = r.amountCents
                gain += 0L
                warnings += "取回行 #" + r.key + " 对应买入行尚未导入，暂按无损益处理；待更旧年份导入后自动重算"
                continue
            }
            val autoSettle = r.amountCents >= pool
            val settle = r.finalSettlement || autoSettle
            if (settle) {
                val p = pool
                // 第 196 批：只有人工明确标「最终结算」才允许负 gain（真实亏损清算）。
                // 自动判定 MUST NOT 写出负收益：amount < pool 说明数据未导全或历史本金被误算，
                // 此时按安全默认处理并给警告，避免把「本金推算错误」显示成「亏钱」。
                if (!autoSettle && !r.finalSettlement) {
                    principals[r.key] = r.amountCents
                    pool -= r.amountCents
                    warnings += "取回行 #" + r.key + " 判定异常，已按无损益处理"
                } else if (r.amountCents < p && !r.finalSettlement) {
                    principals[r.key] = r.amountCents
                    pool -= r.amountCents
                    warnings += "取回行 #" + r.key +
                        " 疑似亏损清算或买入行未导全，暂按无损益处理；确为亏损请在预览标「最终结算」"
                } else {
                    principals[r.key] = p
                    gain += r.amountCents - p
                    pool = 0L
                    settlementKey = r.key
                }
            } else {
                // 部分取回：成本法不确认损益，本金等量扣减。
                principals[r.key] = r.amountCents
                pool -= r.amountCents
            }
        }
        // 池归零后又出现取回行：可能是数据不全或重复结算，交给上面的池<=0保护，
        // 这里额外给一条汇总警告，避免使用者以为已收敛。
        val investCnt = ordered.count { it.isBuy }
        val returnCnt = ordered.size - investCnt
        if (investCnt > 0 && returnCnt > 0 && endingPoolOf(ordered, principals) != 0L) {
            warnings += "期末未收回本金 " + Cents(endingPoolOf(ordered, principals)).toYuanString() +
                " 元不为 0；可能为数据尚未导全或缺少最终结算行"
        }
        if (invested > 0L) {
            val rate = gain.toDouble() / invested.toDouble()
            if (gain < 0L) {
                warnings += "累计已实现损益为负（" + Cents(gain).toYuanString() +
                    " 元）：请核对投入行是否导全或本金是否被误算"
            }
            if (rate > maxCumulativeRate) {
                warnings += "累计收益率 " + String.format("%.2f", rate * 100) +
                    "% 超过上限 " + String.format("%.2f", maxCumulativeRate * 100) +
                    "%，请核对投入行是否导全"
            }
        }
        return InvestmentPoolResult(
            principals = principals,
            totalInvestedCents = invested,
            totalReturnedCents = returned,
            gainCents = gain,
            endingPoolCents = endingPoolOf(ordered, principals),
            settlementKey = settlementKey,
            warnings = warnings
        )
    }

    /** 按 principals 重放一遍池，作为唯一期末值来源（MUST NOT 在 recompute 外另算一份）。 */
    private fun endingPoolOf(ordered: List<InvestmentPoolRow>, principals: Map<Long, Long>): Long {
        var pool = 0L
        for (r in ordered) {
            val p = principals[r.key] ?: r.amountCents
            if (r.isBuy) pool += r.amountCents
            // 第 195 批：与 recompute 的「池<=0 不判结算、不扣池」保护严格同构，
            // MUST NOT 在这里再扣一次把期末池算成负数。
            else if (pool > 0L) pool -= p
        }
        return pool
    }
}
