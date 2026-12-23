package com.zwz.offlineledger.backup.csv

import com.zwz.offlineledger.data.local.entity.AccountEntity
import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.model.RecordType
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * 一对「A 卡支出 + B 卡收入」的收敛方案（修正 1 / 对齐 A）。
 *
 * 保留 [keepId] 改成单条 TRANSFER，[removeId] 移入回收站。
 * [strong] = 两笔都在库 + 金额分相同 + 日期差 ≤1 天 + 账户不同 + 币种一致
 * + 对方卡号尾 4 命中对手账户 + 窗口内唯一；false 只进人工确认列表。
 * 纯 JVM：不依赖 Context / Room / Android，单测可直接实例化 Entity。
 */
data class BocTransferPair(
    val keepId: Long,
    val removeId: Long,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amountCents: Long,
    val expenseDate: Int,
    val incomeDate: Int,
    val cardTail4: String,
    val strong: Boolean
)

data class BocTransferScan(
    /** 四条件全命中，可自动配。 */
    val auto: List<BocTransferPair>,
    /** 有对手流水但证据不足 / 冲突，逐对人工确认。 */
    val manual: List<BocTransferPair>,
    /** 卡号尾 4 命中已登记账户，但库里根本没有对手流水（只导了一个账户）。 */
    val missingCounterpart: Int,
    val scanned: Int
)

object BocTransferMatcher {

    private val DIGITS = Regex("\\d{4,}")

    /** 取对方信息里最长数字串的末 4 位；`----` / `**` 等脱敏占位返回 null。 */
    fun tail4(raw: String): String? {
        val best = DIGITS.findAll(raw).map { it.value }.maxByOrNull { it.length }
            ?: return null
        return best.takeLast(4)
    }

    private fun dayDiff(a: Int, b: Int): Long = try {
        fun ld(x: Int) = LocalDate.of(x / 10000, (x / 100) % 100, x % 100)
        abs(ChronoUnit.DAYS.between(ld(a), ld(b)))
    } catch (e: Exception) {
        Long.MAX_VALUE
    }

    /**
     * 第 198 批：只吃 BOC 的普通收支，排除统一关联表里的成员
     * （退款 / 成本 / 权益 / 返红包 / 投资组）；主表零关联列后 MUST 由调用方传入。
     */
    private fun eligible(r: RecordEntity, linkedRecordIds: Set<Long>): Boolean =
        r.importSource == "BOC" &&
            (r.type == RecordType.EXPENSE || r.type == RecordType.INCOME) &&
            r.id !in linkedRecordIds

    /**
     * 扫描全库，可重跑：已是 TRANSFER 的自然不进 pool，trash 里的不传进来。
     * MUST NOT 按导入批次 / 文件名找对 —— 分开导时两侧可能在不同年份的不同文件里。
     */
    fun scan(
        records: List<RecordEntity>, accounts: List<AccountEntity>,
        linkedRecordIds: Set<Long> = emptySet()
    ): BocTransferScan {
        val accById = accounts.associateBy { it.id }
        val pool = records.filter { eligible(it, linkedRecordIds) }
        val expenses = pool.filter { it.type == RecordType.EXPENSE && it.fromAccountId != null }
        val incomes = pool.filter { it.type == RecordType.INCOME && it.toAccountId != null }
        val byAmount = incomes.groupBy { it.amountCents }

        data class Cand(val e: RecordEntity, val i: RecordEntity, val hit: String?)

        val cands = mutableListOf<Cand>()
        val expenseCandCount = mutableMapOf<Long, Int>()
        val incomeCandCount = mutableMapOf<Long, Int>()

        expenses.forEach { e ->
            val from = e.fromAccountId ?: return@forEach
            val fc = accById[from]?.currencyCode
            byAmount[e.amountCents]?.forEach { i ->
                val to = i.toAccountId ?: return@forEach
                if (to == from) return@forEach
                val tc = accById[to]?.currencyCode
                if (fc != null && tc != null && fc != tc) return@forEach
                if (dayDiff(e.localDate, i.localDate) > 1L) return@forEach

                val eCard = accById[from]?.cardLast4
                val iCard = accById[to]?.cardLast4
                val eTail = tail4(e.counterparty)
                val iTail = tail4(i.counterparty)
                val hit = when {
                    eTail != null && eTail == iCard -> eTail
                    iTail != null && iTail == eCard -> iTail
                    else -> null
                }
                cands += Cand(e, i, hit)
                expenseCandCount[e.id] = (expenseCandCount[e.id] ?: 0) + 1
                incomeCandCount[i.id] = (incomeCandCount[i.id] ?: 0) + 1
            }
        }

        val auto = mutableListOf<BocTransferPair>()
        val manual = mutableListOf<BocTransferPair>()
        cands.forEach { c ->
            val unique = expenseCandCount[c.e.id] == 1 && incomeCandCount[c.i.id] == 1
            val pair = BocTransferPair(
                keepId = c.e.id,
                removeId = c.i.id,
                fromAccountId = c.e.fromAccountId!!,
                toAccountId = c.i.toAccountId!!,
                amountCents = c.e.amountCents,
                expenseDate = c.e.localDate,
                incomeDate = c.i.localDate,
                cardTail4 = c.hit ?: "",
                strong = unique && c.hit != null
            )
            if (pair.strong) auto += pair else manual += pair
        }

        // 只导一个账户：卡号尾 4 命中已登记账户，但库中没有任何配对候选。
        // 此时 MUST NOT 补造对手侧记录（B 期初已含该笔，补造即双算）。
        val usedIds = cands.flatMap { listOf(it.e.id, it.i.id) }.toSet()
        val registeredTails = accounts.mapNotNull { it.cardLast4 }.filter { it.isNotBlank() }.toSet()
        val missing = pool.count { r ->
            r.id !in usedIds && r.type == RecordType.EXPENSE &&
                (tail4(r.counterparty)?.let { it in registeredTails } == true)
        }
        return BocTransferScan(auto, manual, missing, pool.size)
    }
}
