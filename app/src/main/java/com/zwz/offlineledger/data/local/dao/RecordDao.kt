package com.zwz.offlineledger.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.zwz.offlineledger.data.local.entity.RecordEntity
import kotlinx.coroutines.flow.Flow

data class AccountDeltaRow(val accountId: Long, val deltaCents: Long)
/** 第 186 批：投资损益独立只读聚合行（按年月 / 币种分组），不进 StatRules 口径。 */
data class InvestmentGainRow(val yearMonth: Int, val currencyCode: String, val gainCents: Long)
/** 第 186 批：按账户聚合的累计已实现损益行。 */
data class InvestmentAccountGainRow(val accountId: Long, val gainCents: Long)
/** 第 195 批：成本池重算用的全库 INVESTMENT 行投影（只读）。 */
data class InvestmentPoolRowEntity(
    val id: Long,
    val localDate: Int,
    val timestamp: Long,
    val amountCents: Long,
    val fromAccountId: Long?,
    val toAccountId: Long?,
    val principalCents: Long?
)
data class CategoryTotalRow(val categoryId: Long, val totalCents: Long)
data class MonthTotalRow(val yearMonth: Int, val type: String, val totalCents: Long)

/** 阶段 8：年度资产趋势的月度净变动行。 */
data class MonthDeltaRow(val yearMonth: Int, val totalCents: Long)

/** 第 13 批：洞察只读聚合行；全部由 GROUP BY 返回，不加载流水实体。 */
data class InsightNameRow(val name: String, val totalCents: Long, val cnt: Int)
data class InsightIdRow(val id: Long, val totalCents: Long, val cnt: Int)
data class InsightCountRow(val categoryId: Long, val cnt: Int)

/** 阶段 8：账户最近使用频次，用于记账页常用账户置顶。 */
data class AccountUsageRow(val id: Long, val uses: Int)

/**
 * 第 147 批：原支出详情页「退款记录」逐笔行。
 * 一次 LEFT JOIN 取回到账账户名与尾号，MUST NOT 渲染时逐行查库。
 */
data class SettlementLinkRow(
    val id: Long,
    val amountCents: Long,
    val timestamp: Long,
    val toAccountName: String?,
    val toAccountLast4: String?
)


/** 第 206 批：收入行认领为退款时的候选原支出（只读投影）。 */
data class RefundCandidateRow(
    val recordId: Long,
    val amountCents: Long,
    val localDate: Int,
    val timestamp: Long,
    val description: String,
    val counterparty: String
)

/** 明细行：一次 LEFT JOIN 取回分类与账户名，避免列表渲染时逐行查库（O(n²)）。 */
data class RecordRow(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val categoryId: Long?,
    val rootCategoryId: Long?,
    val fromAccountId: Long?,
    val toAccountId: Long?,
    val timestamp: Long,
    val localDate: Int,
    val yearMonth: Int,
    val note: String,
    val excludeFromStats: Boolean,
    val categoryName: String?,
    val categoryColorHex: String?,
    val fromAccountName: String?,
    val toAccountName: String?,
    val counterparty: String = "",
    val importSource: String = "",
    val sourceId: String = "",
    /** 第 43 批：列表主标题在有描述时用它；缺列时按空串兼容。 */
    val description: String = "",
    /** 第 62 批：DAO 只带出原值，组合一律交给 `accountLabel()`。 */
    val fromAccountLast4: String? = null,
    val toAccountLast4: String? = null,
    /** 第 67 批：附加金额；明细行画划线原价与「优惠 X」标签用。 */
    val discountCents: Long? = null,
    val feeCents: Long? = null,
    /** 第 75 批：逗号分隔的标签名快照，UI 侧用 splitTagNames 渲染 chips。 */
    val tagNames: String? = null,
    /** 第 188 批：投资本金快照，详情页展示「本金·已实现损益」。 */
    val principalCents: Long? = null,
    /** 第 188 批：定期到期行 → 买入行 id，详情页互链。 */
    /**
     * 第 190 批：投资行方向，只读派生列（不落库、不进备份 / CSV）。
     * 1 = 投入（资金账户 → 投资账户）；-1 = 收回（投资账户 → 资金账户）；0 = 非投资行 / 未知。
     * 由 JOIN 到的账户类型算出，MUST NOT 用 principal == amount 猜（部分转回会撞）。
     */
    val investmentDirection: Int = 0,
    /**
     * 第 201 批：该流水所属 INVESTMENT_LOT 组的 status（OPEN / CLOSED / null）。
     * 只读派生列，不落库、不进备份 / CSV；用于列表卡与详情页的「已结清」态。
     */
    val lotStatus: String? = null
)

/**
 * 第 106 批：分期卡片要标出「这是哪笔消费」。
 * 按流水 id 批量反查，一次 LEFT JOIN 取回主标题所需字段，
 * MUST NOT 依赖账户详情内嵌流水的 LIMIT（老分期消费排不进来会显示「未知交易」）。
 */
data class RecordBriefRow(
    val id: Long,
    val localDate: Int,
    val amountCents: Long,
    val description: String,
    val counterparty: String,
    val categoryName: String?,
    val note: String
)

/**
 * 统计页下钻明细行：带唯一统计口径，LIMIT 由 SQL 限定。
 *
 * 第 69 批（Q4B）：扩为「按明细页 RecordRowCard 行样式渲染」所需字段，
 * 一次 LEFT JOIN categories + accounts 取回，MUST NOT 渲染时逐行查库。
 * 新增字段**全部带默认值**，旧调用点与旧 SQL 零改动可编译。
 * 账户名与卡号仍走 `accountLabel` 单一组合出口（第 62/63 批契约）。
 */
data class DrillRow(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val localDate: Int,
    val note: String,
    val categoryName: String?,
    val categoryColorHex: String? = null,
    val timestamp: Long = 0L,
    val counterparty: String = "",
    val description: String = "",
    val fromAccountName: String? = null,
    val fromAccountLast4: String? = null,
    val toAccountName: String? = null,
    val toAccountLast4: String? = null,
    val discountCents: Long? = null,
    val feeCents: Long? = null
)

/**
 * 核对视图行。suspectFlags 是 SQL CASE 算出的位掩码：
 * 1=金额 0 / 2=未分类 / 4=异常大额；第 4 位「短时重复」在 ViewModel 补算。
 */
data class ReviewRow(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val localDate: Int,
    val timestamp: Long,
    val note: String,
    val categoryName: String?,
    val fromAccountName: String?,
    val toAccountName: String?,
    val categoryId: Long?,
    val suspectFlags: Int,
    /** 第 62 批：同上，投影只带原值。 */
    val fromAccountLast4: String? = null,
    val toAccountLast4: String? = null
)

/** 日期头用的整月按日合计，最多 31 行，不随分页加载跳变。 */
data class MonthCountRow(val ym: Int, val cnt: Int)

data class DailyTotalRow(
    val localDate: Int,
    val expenseCents: Long,
    val incomeCents: Long
)

/**
 * 第 148 批：按日 / 按月聚合的 SETTLEMENT 合计，供展示层按发生期冲减支出。
 * 既有 6 条收支聚合 SQL 与 3+3 条 SETTLEMENT 聚合 SQL 一行不动。
 */
data class DaySettlementRow(val localDate: Int, val cents: Long)

data class MonthSettlementRow(val yearMonth: Int, val cents: Long)

/** 阶段 6c-2：CSV 导出的 SQL 源行，名称由 JOIN 取出，不 inflate Entity。 */
data class CsvSourceRow(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val localDate: Int,
    val note: String,
    val currencyCode: String,
    val accountName: String,
    val rootName: String,
    val categoryName: String,
    val counterparty: String = "",
    val importSource: String = "",
    val sourceId: String = "",
    /** 第 43 批：列表主标题在有描述时用它；缺列时按空串兼容。 */
    val description: String = "",
    /** 第 63 批：账户卡号后四位，导出复合匹配键的第二列。 */
    val accountCardLast4: String? = null,
    /** 第 67 批：CSV 导出附加金额两列。 */
    val discountCents: Long? = null,
    val feeCents: Long? = null
)

/** 第 23 批：账单导入前的疑似匹配候选（金额 + 账户 + 时间窗）。 */
data class ImportCandidateRow(
    val id: Long,
    val localDate: Int,
    val amountCents: Long,
    val note: String
)

@Dao
interface RecordDao {
    @Insert suspend fun insert(r: RecordEntity): Long
    @Update suspend fun update(r: RecordEntity)

    /** 第 113 批：账单周期只读聚合。MUST NOT 按自然月、MUST NOT 过滤 excludeFromStats。
     *  返回实体后在 Kotlin 侧剔除 TRANSFER 与「有分期计划的全额 EXPENSE」，
     *  再把每期分期金额按出账日摊入；全局统计 SQL 零改动。 */
    @Query("SELECT * FROM records WHERE localDate BETWEEN :from AND :to AND (fromAccountId = :accountId OR toAccountId = :accountId) ORDER BY localDate DESC, timestamp DESC, id DESC")
    suspend fun recordsForBillingCycle(accountId: Long, from: Int, to: Int): List<RecordEntity>

    @Query("SELECT * FROM records WHERE id = :id")
    suspend fun byId(id: Long): RecordEntity?

    /**
     * 第 198 批：同笔支付组的两条 EXPENSE（非金额运算）。
     * 改按关联表 groupKey + role 取，主表零关联列。
     */
    @Query("""SELECT r.* FROM records r
                JOIN record_link_members m ON m.recordId = r.id
                JOIN record_link_groups g ON g.id = m.groupId
               WHERE g.kind = 'PAYMENT_SPLIT' AND g.groupKey = :groupKey
                 AND m.role = 'SPLIT_MEMBER' ORDER BY r.id ASC""")
    suspend fun recordsByPaymentGroup(groupKey: String): List<RecordEntity>

    /** 备份导出用；日常明细分页走范围查询（阶段 2接入 Paging 3）。 */
    @Query("SELECT * FROM records ORDER BY localDate DESC, timestamp DESC, id DESC")
    suspend fun all(): List<RecordEntity>

    @Query("SELECT * FROM records WHERE localDate BETWEEN :from AND :to ORDER BY localDate DESC, timestamp DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun pageByDate(from: Int, to: Int, limit: Int, offset: Int): List<RecordEntity>

    @Query("DELETE FROM records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM records")
    suspend fun clear()

    /**
     * 余额重算的声明式聚合：把 N 条流水压成每账户一行。
     * 与 LedgerEngine.deltasFrom 等价：from 减、to 加，不按 type/账户类型分支。
     */
    @Query(
        """
        SELECT accountId, SUM(deltaCents) AS deltaCents FROM (
            SELECT fromAccountId AS accountId,
                   -(CASE WHEN type = 'INVESTMENT'
                          THEN COALESCE(principalCents, amountCents)
                          ELSE amountCents + COALESCE(
                              CASE WHEN type = 'TRANSFER' THEN feeCents ELSE 0 END, 0
                          )
                     END) AS deltaCents
              FROM records WHERE fromAccountId IS NOT NULL
            UNION ALL
            SELECT toAccountId AS accountId, amountCents AS deltaCents
              FROM records WHERE toAccountId IS NOT NULL
        ) AS d GROUP BY accountId
        """
    )
    suspend fun aggregateAccountDeltas(): List<AccountDeltaRow>

    /** 第 188 批：按 id 取本金快照，结算推导唯一读点。 */
    @Query("SELECT principalCents FROM records WHERE id = :id")
    suspend fun principalOf(id: Long): Long?

    /** 第 195 批：成本池重算唯一读点，时间正序；MUST NOT 只查本批次。 */
    @Query(
        """
        SELECT id, localDate, timestamp, amountCents, fromAccountId, toAccountId, principalCents
          FROM records WHERE type = 'INVESTMENT'
         ORDER BY localDate ASC, timestamp ASC, id ASC
        """
    )
    suspend fun investmentRowsForPool(): List<InvestmentPoolRowEntity>

    /** 第 195 批：单列回写本金；MUST NOT 走 update() 全量覆盖（会碰时间 / 账户 / 来源）。 */
    @Query("UPDATE records SET principalCents = :p WHERE id = :id")
    suspend fun updatePrincipalCents(id: Long, p: Long?)

    /** 第 186 批：投资损益独立只读聚合；与 StatRules.SQL_STAT_RELEVANT 完全分离。 */
    @Query(
        """
        SELECT yearMonth, currencyCode,
               SUM(amountCents - COALESCE(principalCents, amountCents)) AS gainCents
          FROM records
         WHERE type = 'INVESTMENT' AND excludeFromStats = 0
           AND yearMonth BETWEEN :fromYm AND :toYm
         GROUP BY yearMonth, currencyCode
         ORDER BY yearMonth
        """
    )
    suspend fun investmentGainByMonth(fromYm: Int, toYm: Int): List<InvestmentGainRow>

    /**
     * 第 186 批：账户详情「累计收益」用的独立只读聚合。
     * 第 195 批修正：INVESTMENT 行的 toAccountId 在买入行是投资账户、在到期行是活期卡，
     * 原按 toAccountId 分组会把到期收益归到活期卡名下。MUST 用「哪一侧是 INVESTMENT 账户」判定。
     */
    @Query(
        """
        SELECT CASE WHEN ai.id IS NOT NULL THEN ai.id ELSE at.id END AS accountId,
               SUM(r.amountCents - COALESCE(r.principalCents, r.amountCents)) AS gainCents
          FROM records r
          LEFT JOIN accounts ai ON ai.id = r.fromAccountId AND ai.type = 'INVESTMENT'
          LEFT JOIN accounts at ON at.id = r.toAccountId AND at.type = 'INVESTMENT'
         WHERE r.type = 'INVESTMENT' AND r.excludeFromStats = 0
           AND (ai.id IS NOT NULL OR at.id IS NOT NULL)
         GROUP BY accountId
        """
    )
    suspend fun investmentGainByAccount(): List<InvestmentAccountGainRow>

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth = :ym")
    suspend fun totalExpense(ym: Int): Long

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM records WHERE type = 'INCOME' AND excludeFromStats = 0 AND yearMonth = :ym")
    suspend fun totalIncome(ym: Int): Long

    /** 按一级分类：GROUP BY rootCategoryId。 */
    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth = :ym GROUP BY rootCategoryId ORDER BY totalCents DESC")
    suspend fun expenseByRoot(ym: Int): List<CategoryTotalRow>

    /** 按二级分类：GROUP BY categoryId。 */
    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth = :ym GROUP BY categoryId ORDER BY totalCents DESC")
    suspend fun expenseByCategory(ym: Int): List<CategoryTotalRow>

    @Query("SELECT yearMonth, type, SUM(amountCents) AS totalCents FROM records WHERE excludeFromStats = 0 AND type IN ('EXPENSE', 'INCOME') AND yearMonth BETWEEN :from AND :to GROUP BY yearMonth, type ORDER BY yearMonth")
    suspend fun monthlyTrend(from: Int, to: Int): List<MonthTotalRow>

    @Query("SELECT * FROM records WHERE amountCents = :amountCents AND fromAccountId = :accountId ORDER BY timestamp DESC")
    suspend fun findByAmount(accountId: Long, amountCents: Long): List<RecordEntity>

    /**
     * 一条 SQL 覆盖时间 / 账户 / 类型 / 一级 / 二级分类 / 金额区间 / 备注全文
     * 的全部组合。可选参数为 null 时短路，全部值通过参数绑定，无字符串拼接。
     */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.principalCents AS principalCents,
               r.categoryId AS categoryId, r.rootCategoryId AS rootCategoryId,
               r.fromAccountId AS fromAccountId, r.toAccountId AS toAccountId,
               r.timestamp AS timestamp, r.localDate AS localDate,
               r.yearMonth AS yearMonth, r.note AS note,
               r.excludeFromStats AS excludeFromStats,
               COALESCE(r.counterparty, '') AS counterparty,
               COALESCE(r.importSource, '') AS importSource,
               COALESCE(r.sourceId, '') AS sourceId,
               COALESCE(r.description, '') AS description,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               COALESCE((SELECT GROUP_CONCAT(t.name, ',') FROM record_tags rt
                          JOIN tags t ON t.id = rt.tagId
                         WHERE rt.recordId = r.id), '') AS tagNames,
               c.name AS categoryName, c.colorHex AS categoryColorHex,
               fa.name AS fromAccountName, ta.name AS toAccountName,
               fa.cardLast4 AS fromAccountLast4, ta.cardLast4 AS toAccountLast4,
               (CASE WHEN r.type = 'INVESTMENT' AND ta.type = 'INVESTMENT' THEN 1
                     WHEN r.type = 'INVESTMENT' AND fa.type = 'INVESTMENT' THEN -1
                     ELSE 0 END) AS investmentDirection,
               (SELECT g.status FROM record_link_members m
                  JOIN record_link_groups g ON g.id = m.groupId
                 WHERE m.recordId = r.id AND g.kind = 'INVESTMENT_LOT'
                 LIMIT 1) AS lotStatus
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE (:fromDate IS NULL OR r.localDate >= :fromDate)
           AND (:toDate IS NULL OR r.localDate <= :toDate)
           AND (:accountId IS NULL OR r.fromAccountId = :accountId
                                OR r.toAccountId = :accountId)
           AND (:type IS NULL OR r.type = :type)
           AND (:rootCategoryId IS NULL OR r.rootCategoryId = :rootCategoryId)
           AND (:categoryId IS NULL OR r.categoryId = :categoryId)
           AND (:minAmount IS NULL OR r.amountCents >= :minAmount)
           AND (:maxAmount IS NULL OR r.amountCents <= :maxAmount)
           AND (:noteQuery IS NULL OR r.note LIKE '%' || :noteQuery || '%')
           AND (:currencyCode IS NULL OR r.currencyCode = :currencyCode)
           AND (:counterpartyQuery IS NULL
                OR COALESCE(r.counterparty, '') LIKE '%' || :counterpartyQuery || '%')
           AND (:descriptionQuery IS NULL
                OR COALESCE(r.description, '') LIKE '%' || :descriptionQuery || '%')
           AND (:tagName IS NULL
                OR EXISTS (SELECT 1 FROM record_tags rt
                            JOIN tags t ON t.id = rt.tagId
                           WHERE rt.recordId = r.id AND t.name = :tagName))
           /* 第 183 批：跨字段关键词，一条 SQL 内 OR 短路；三字段都 COALESCE 防 NULL 吞命中。
              与三个单字段 LIKE 是 AND 叠加，MUST NOT 另开查询 / 全文索引表 / 前端 filter。 */
           AND (:keywordQuery IS NULL OR (
                COALESCE(r.counterparty, '') LIKE '%' || :keywordQuery || '%'
             OR COALESCE(r.note, '')        LIKE '%' || :keywordQuery || '%'
             OR COALESCE(r.description, '') LIKE '%' || :keywordQuery || '%'))
           /* 第 99 批：同一天内 MUST 按 timestamp 严格倒序，id 仅作同秒 tie-breaker。
               localDate 保留为第一键是索引前缀 + 日期头分组口径，不是逻辑必需。 */
          /* 第 93 批修订：撤回第 91 批「主账本明细默认排除台账记录」。
              台账流水靠 excludeFromStats 标记区分即可，统计 / 预算本就过滤该列；
              再排除一层会让这些记录在全 App 失去编辑入口（数据失联）。 */
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
         LIMIT :limit OFFSET :offset
        """
    )
    suspend fun pagedFiltered(
        fromDate: Int?, toDate: Int?, accountId: Long?, type: String?,
        rootCategoryId: Long?, categoryId: Long?, minAmount: Long?,
        maxAmount: Long?, noteQuery: String?, currencyCode: String?,
        counterpartyQuery: String?, descriptionQuery: String?,
        tagName: String?, keywordQuery: String?,
        limit: Int, offset: Int
    ): List<RecordRow>

    /** 日期头真实值：整月按日聚合，不用已加载分页数据求和。 */
    @Query(
        """
        SELECT localDate,
               SUM(CASE WHEN type = 'EXPENSE' THEN amountCents ELSE 0 END) AS expenseCents,
               SUM(CASE WHEN type = 'INCOME' THEN amountCents ELSE 0 END) AS incomeCents
          FROM records
         WHERE yearMonth = :ym AND excludeFromStats = 0
           AND type IN ('EXPENSE', 'INCOME')
           AND (:currencyCode IS NULL OR currencyCode = :currencyCode)
         GROUP BY localDate
         ORDER BY localDate DESC
        """
    )
    suspend fun dailyTotals(ym: Int, currencyCode: String?): List<DailyTotalRow>

    /**
     * 第 41 批：一条 GROUP BY 取某年 12 个月的「列表命中数」角标。
     * 刻意不带 excludeFromStats：角标口径与 pagedFiltered 一致，
     * 不是统计口径，MUST NOT 复用 StatRules.SQL_STAT_RELEVANT。
     * 名字不以任何 check_stat_rules marker 为前缀，避免回溯到错误的 @Query。
     */
    @Query(
        """
        SELECT yearMonth AS ym, COUNT(*) AS cnt
          FROM records
         WHERE yearMonth BETWEEN :fromYm AND :toYm
           AND (:currencyCode IS NULL OR currencyCode = :currencyCode)
         GROUP BY yearMonth
         ORDER BY yearMonth
        """
    )
    suspend fun monthCounts(fromYm: Int, toYm: Int, currencyCode: String?): List<MonthCountRow>


    /**
     * 阶段 4：点一级扇区后展开该大类下的二级构成。
     * 用 yearMonth 范围而非单月：月度视图传 from=to=ym，年度视图传 1..12 月。
     * 名字刻意不以 expenseByCategory 开头，避免 check_stat_rules.py
     * 用 find('fun ' + marker) 回溯 @Query 时指向错误的方法。
     */
    @Query(
        """
        SELECT categoryId, SUM(amountCents) AS totalCents
          FROM records
         WHERE type = 'EXPENSE' AND excludeFromStats = 0
           AND yearMonth BETWEEN :fromYm AND :toYm
           AND rootCategoryId = :rootId
         GROUP BY categoryId
         ORDER BY totalCents DESC
        """
    )
    suspend fun subcategoryTotalsUnderRoot(
        fromYm: Int, toYm: Int, rootId: Long
    ): List<CategoryTotalRow>

    /**
     * 第 106 批：账户详情流水改用与明细页同一份 RecordRow 投影，
     * 让详情页行能显示对方 / 描述 / 时间 / 卡号 / 标签，MUST NOT 只给三列。
     */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.principalCents AS principalCents,
               r.categoryId AS categoryId, r.rootCategoryId AS rootCategoryId,
               r.fromAccountId AS fromAccountId, r.toAccountId AS toAccountId,
               r.timestamp AS timestamp, r.localDate AS localDate,
               r.yearMonth AS yearMonth, r.note AS note,
               r.excludeFromStats AS excludeFromStats,
               COALESCE(r.counterparty, '') AS counterparty,
               COALESCE(r.importSource, '') AS importSource,
               COALESCE(r.sourceId, '') AS sourceId,
               COALESCE(r.description, '') AS description,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               COALESCE((SELECT GROUP_CONCAT(t.name, ',') FROM record_tags rt
                          JOIN tags t ON t.id = rt.tagId
                         WHERE rt.recordId = r.id), '') AS tagNames,
               c.name AS categoryName, c.colorHex AS categoryColorHex,
               fa.name AS fromAccountName, ta.name AS toAccountName,
               fa.cardLast4 AS fromAccountLast4, ta.cardLast4 AS toAccountLast4,
               (CASE WHEN r.type = 'INVESTMENT' AND ta.type = 'INVESTMENT' THEN 1
                     WHEN r.type = 'INVESTMENT' AND fa.type = 'INVESTMENT' THEN -1
                     ELSE 0 END) AS investmentDirection,
               (SELECT g.status FROM record_link_members m
                  JOIN record_link_groups g ON g.id = m.groupId
                 WHERE m.recordId = r.id AND g.kind = 'INVESTMENT_LOT'
                 LIMIT 1) AS lotStatus
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE (r.fromAccountId = :accountId OR r.toAccountId = :accountId)
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
         LIMIT :limit
        """
    )
    suspend fun accountRecords(accountId: Long, limit: Int): List<RecordRow>

    /** 第 106 批：按流水 id 批量取交易摘要，给分期卡片标出「这是哪笔消费」。 */
    @Query(
        """
        SELECT r.id AS id, r.localDate AS localDate, r.amountCents AS amountCents,
               COALESCE(r.description, '') AS description,
               COALESCE(r.counterparty, '') AS counterparty,
               c.name AS categoryName, r.note AS note
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
         WHERE r.id IN (:ids)
        """
    )
    suspend fun recordBriefsByIds(ids: List<Long>): List<RecordBriefRow>

    /**
     * 核对视图基础集：范围由 SQL 限定（账户 + 锚点后 + 可选金额区间 + LIMIT），
     * MUST NOT 全表加载后在 Kotlin 过滤。三个疑似标记由 CASE 算出。
     */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.localDate AS localDate, r.timestamp AS timestamp, r.note AS note,
               c.name AS categoryName,
               fa.name AS fromAccountName, ta.name AS toAccountName,
               fa.cardLast4 AS fromAccountLast4, ta.cardLast4 AS toAccountLast4,
               r.categoryId AS categoryId,
                 (CASE WHEN r.amountCents = 0 THEN 1 ELSE 0 END)
               + (CASE WHEN r.categoryId IS NULL AND r.type <> 'TRANSFER' THEN 2 ELSE 0 END)
               + (CASE WHEN r.amountCents >= :largeThreshold THEN 4 ELSE 0 END) AS suspectFlags
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE (r.fromAccountId = :accountId OR r.toAccountId = :accountId)
           AND r.timestamp >= :fromTimestamp
           AND (:minAmount IS NULL OR r.amountCents >= :minAmount)
           AND (:maxAmount IS NULL OR r.amountCents <= :maxAmount)
         ORDER BY r.timestamp DESC
         LIMIT :limit
        """
    )
    suspend fun reviewRows(
        accountId: Long,
        fromTimestamp: Long,
        minAmount: Long?,
        maxAmount: Long?,
        largeThreshold: Long,
        limit: Int
    ): List<ReviewRow>

    /** 供「未找到 0.01 的记录」判断；同样按锚点后范围。 */
    @Query(
        """
        SELECT COUNT(*) FROM records
         WHERE (fromAccountId = :accountId OR toAccountId = :accountId)
           AND amountCents = :amountCents
           AND timestamp >= :fromTimestamp
        """
    )
    suspend fun countExactAmount(accountId: Long, amountCents: Long, fromTimestamp: Long): Int

    /** 年度视图按一级分类聚合；与月度 expenseByRoot 口径完全一致。 */
    @Query(
        """
        SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents
          FROM records
         WHERE type = 'EXPENSE' AND excludeFromStats = 0
           AND yearMonth BETWEEN :fromYm AND :toYm
         GROUP BY rootCategoryId
         ORDER BY totalCents DESC
        """
    )
    suspend fun rootTotalsInRange(fromYm: Int, toYm: Int): List<CategoryTotalRow>

    /** 年度视图按二级分类聚合。 */
    @Query(
        """
        SELECT categoryId, SUM(amountCents) AS totalCents
          FROM records
         WHERE type = 'EXPENSE' AND excludeFromStats = 0
           AND yearMonth BETWEEN :fromYm AND :toYm
         GROUP BY categoryId
         ORDER BY totalCents DESC
        """
    )
    suspend fun categoryTotalsInRange(fromYm: Int, toYm: Int): List<CategoryTotalRow>

    /**
     * 下钻明细：不走 pagedFiltered，因为后者不带 excludeFromStats 口径，
     * 而统计页进来的明细 MUST NOT 显示「不计入收支」的流水。
     * LIMIT 由 SQL 限定，MUST NOT 全量加载该分类流水。
     */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.localDate AS localDate, r.note AS note,
               r.timestamp AS timestamp, r.counterparty AS counterparty,
               r.description AS description,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               c.name AS categoryName, c.colorHex AS categoryColorHex,
               fa.name AS fromAccountName, fa.cardLast4 AS fromAccountLast4,
               ta.name AS toAccountName, ta.cardLast4 AS toAccountLast4
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE r.categoryId = :categoryId
           AND r.yearMonth BETWEEN :fromYm AND :toYm
           AND r.type IN ('EXPENSE', 'INCOME') AND r.excludeFromStats = 0
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
         LIMIT :limit
        """
    )
    suspend fun drillDownRows(
        fromYm: Int, toYm: Int, categoryId: Long, limit: Int
    ): List<DrillRow>

    // ---------------------------------------------------------------
    // 阶段 6b：SETTLEMENT 聚合。既有 6 条收支聚合 SQL 一行未动，
    // 净支出在 ChartData 展示层做减法。三条查询都带唯一统计口径，
    // 已纳入 check_stat_rules.py 的 marker 清单。
    // ---------------------------------------------------------------

    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm GROUP BY rootCategoryId")
    suspend fun settlementByRootInRange(fromYm: Int, toYm: Int): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm GROUP BY categoryId")
    suspend fun settlementByCategoryInRange(fromYm: Int, toYm: Int): List<CategoryTotalRow>

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm")
    suspend fun settlementTotalInRange(fromYm: Int, toYm: Int): Long

    /** 累计已报销：recordSettlement 校验「累计 + 本次 <= 原支出」用。 */
    @Query("""SELECT COALESCE(SUM(r.amountCents), 0) FROM records r
                JOIN record_link_members m ON m.recordId = r.id
                JOIN record_link_groups g ON g.id = m.groupId
               WHERE g.kind = 'SETTLEMENT_ORIGINAL' AND m.role = 'SETTLEMENT'
                 AND m.groupId IN (SELECT groupId FROM record_link_members WHERE recordId = :originalId)""")
    suspend fun settlementTotalFor(originalId: Long): Long

    /**
     * 第 147 批：原支出详情页逐笔展示关联退款。
     * 与 settlementTotalFor 同口径（不过滤 excludeFromStats），按统一关联表反查。
     */
    @Query("""SELECT r.id AS id, r.amountCents AS amountCents, r.timestamp AS timestamp,
                     a.name AS toAccountName, a.cardLast4 AS toAccountLast4
                FROM records r
                JOIN record_link_members m ON m.recordId = r.id
                JOIN record_link_groups g ON g.id = m.groupId
                LEFT JOIN accounts a ON a.id = r.toAccountId
               WHERE g.kind = 'SETTLEMENT_ORIGINAL' AND m.role = 'SETTLEMENT'
                 AND m.groupId IN (SELECT groupId FROM record_link_members WHERE recordId = :originalId)
               ORDER BY r.timestamp DESC, r.id DESC""")
    suspend fun settlementLinksFor(originalId: Long): List<SettlementLinkRow>

    /**
     * 第 206 批：同币种、金额不小于本笔、支出账户未归档的原支出候选。
     * 不做累计限额过滤：1:N 允许一笔支出多次退款，剩余可报由
     * RefundClaimRules / settlementTotalFor 在写库前精确校验。
     */
    @Query("""SELECT r.id AS recordId, r.amountCents AS amountCents,
                     r.localDate AS localDate, r.timestamp AS timestamp,
                     r.description AS description, r.counterparty AS counterparty
                FROM records r JOIN accounts a ON a.id = r.fromAccountId
               WHERE r.type = 'EXPENSE' AND r.currencyCode = :cc
                 AND r.amountCents >= :amount AND a.isArchived = 0
                 /* 第 208 批：退款对应的支出 MUST NOT 晚于这笔收入。
                    同日按真实到秒时间戳比较；上界成立后倒序 = 最接近退款日的一批。 */
                 AND (r.localDate < :localDate
                      OR (r.localDate = :localDate AND r.timestamp <= :timestamp))
               ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC LIMIT 60""")
    suspend fun refundCandidateRows(
        cc: String, amount: Long, localDate: Int, timestamp: Long
    ): List<RefundCandidateRow>

    /**
     * 第 163 批：原支出详情页「返红包记录」逐笔。
     * 同一原支出 SHALL 允许多条返红包（MUST NOT 套中奖返款的 LIMIT 1），
     * 按到账时间倒序；复用 SettlementLinkRow 只读结构，不新开金额口径。
     */
    @Query("""SELECT r.id AS id, r.amountCents AS amountCents, r.timestamp AS timestamp,
                     a.name AS toAccountName, a.cardLast4 AS toAccountLast4
                FROM records r
                JOIN record_link_members m ON m.recordId = r.id
                JOIN record_link_groups g ON g.id = m.groupId
                LEFT JOIN accounts a ON a.id = r.toAccountId
               WHERE g.kind = 'GIFT_REBATE' AND m.role = 'GIFT_INCOME'
                 AND m.groupId IN (SELECT groupId FROM record_link_members WHERE recordId = :originalId)
               ORDER BY r.timestamp DESC, r.id DESC""")
    suspend fun giftRebateLinksFor(originalId: Long): List<SettlementLinkRow>

    /**
     * 第 163 批：统一「关联记录」整行点击时按 id 取回完整明细行。
     * 列与 pagedFiltered 主列表 SQL 逐项同构（含 tagNames 子查询），
     * MUST NOT 手工拼装 RecordRow 导致账户名 / 分类名丢失。
     */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.principalCents AS principalCents,
               r.categoryId AS categoryId, r.rootCategoryId AS rootCategoryId,
               r.fromAccountId AS fromAccountId, r.toAccountId AS toAccountId,
               r.timestamp AS timestamp, r.localDate AS localDate,
               r.yearMonth AS yearMonth, r.note AS note,
               r.excludeFromStats AS excludeFromStats,
               COALESCE(r.counterparty, '') AS counterparty,
               COALESCE(r.importSource, '') AS importSource,
               COALESCE(r.sourceId, '') AS sourceId,
               COALESCE(r.description, '') AS description,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               COALESCE((SELECT GROUP_CONCAT(t.name, ',') FROM record_tags rt
                          JOIN tags t ON t.id = rt.tagId
                         WHERE rt.recordId = r.id), '') AS tagNames,
               c.name AS categoryName, c.colorHex AS categoryColorHex,
               fa.name AS fromAccountName, ta.name AS toAccountName,
               fa.cardLast4 AS fromAccountLast4, ta.cardLast4 AS toAccountLast4,
               (CASE WHEN r.type = 'INVESTMENT' AND ta.type = 'INVESTMENT' THEN 1
                     WHEN r.type = 'INVESTMENT' AND fa.type = 'INVESTMENT' THEN -1
                     ELSE 0 END) AS investmentDirection,
               (SELECT g.status FROM record_link_members m
                  JOIN record_link_groups g ON g.id = m.groupId
                 WHERE m.recordId = r.id AND g.kind = 'INVESTMENT_LOT'
                 LIMIT 1) AS lotStatus
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE r.id = :id
        """
    )
    suspend fun recordRowById(id: Long): RecordRow?

    // ---------------------------------------------------------------
    // 第 148 批：展示层按【退款发生期】冲减支出用的只读聚合。
    // 三条都是新增查询，既有 6 条收支聚合 SQL 与 3+3 条 SETTLEMENT
    // 聚合 SQL 一行不动；口径统一带 excludeFromStats = 0，
    // 与「SETTLEMENT 继承原支出 excludeFromStats」自动自洽。
    // ---------------------------------------------------------------

    /** 明细页日头：cc = null 时不过滤币种。 */
    @Query("SELECT localDate, SUM(amountCents) AS cents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth = :ym AND (:currencyCode IS NULL OR currencyCode = :currencyCode) GROUP BY localDate")
    suspend fun dailySettlements(ym: Int, currencyCode: String?): List<DaySettlementRow>

    /** 统计页月度日线：按当前币种，不混算。 */
    @Query("SELECT localDate, SUM(amountCents) AS cents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode GROUP BY localDate")
    suspend fun dailySettlementsForCurrency(ym: Int, currencyCode: String): List<DaySettlementRow>

    /** 统计页年度 / 多年趋势：按自然月归并退款。 */
    @Query("SELECT yearMonth, SUM(amountCents) AS cents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY yearMonth")
    suspend fun monthlySettlementsForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<MonthSettlementRow>

    // ---------------------------------------------------------------
    // 阶段 6c-1：按币种统计的独立查询组。
    // 既有 12 条聚合 SQL 一行未动（避免误伤 aggregateAccountDeltas 与余额重算）；
    // 每条都带唯一统计口径 excludeFromStats = 0 与 currencyCode 条件。
    // 已纳入 scripts/check_stat_rules.py 的 marker 清单。
    // ---------------------------------------------------------------

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode")
    suspend fun totalExpenseForCurrency(ym: Int, currencyCode: String): Long

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM records WHERE type = 'INCOME' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode")
    suspend fun totalIncomeForCurrency(ym: Int, currencyCode: String): Long

    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode GROUP BY rootCategoryId ORDER BY totalCents DESC")
    suspend fun expenseByRootForCurrency(ym: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode GROUP BY categoryId ORDER BY totalCents DESC")
    suspend fun expenseByCategoryForCurrency(ym: Int, currencyCode: String): List<CategoryTotalRow>

    // ───── 第 161 批：收入侧分类占比（按 INCOME 自身分类，与支出侧四条一一同构）─────
    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'INCOME' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode GROUP BY rootCategoryId ORDER BY totalCents DESC")
    suspend fun incomeByRootForCurrency(ym: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'INCOME' AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode GROUP BY categoryId ORDER BY totalCents DESC")
    suspend fun incomeByCategoryForCurrency(ym: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'INCOME' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY rootCategoryId ORDER BY totalCents DESC")
    suspend fun incomeRootTotalsForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'INCOME' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY categoryId ORDER BY totalCents DESC")
    suspend fun incomeCategoryTotalsForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<CategoryTotalRow>

    /**
     * 第 161 批：按【INCOME 自身分类】聚合的带成本行，收入侧净额抵扣的唯一来源。
     * MUST NOT 复用 `costByCategoryForCurrency`（那条按成本支出的 costCategoryId
     * 分组，是支出侧抵扣口径；两者是不同分类树，混用会把抵扣减到错误分类）。
     */
    @Query("SELECT categoryId AS categoryId, rootCategoryId AS rootCategoryId, SUM(amountCents) AS grossCents, SUM(costCents) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc GROUP BY categoryId, rootCategoryId")
    suspend fun incomeCostByCategoryForCurrency(fromYm: Int, toYm: Int, cc: String): List<IncomeCostCategoryRow>

    @Query("SELECT yearMonth, type, SUM(amountCents) AS totalCents FROM records WHERE type IN ('EXPENSE','INCOME') AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY yearMonth, type ORDER BY yearMonth")
    suspend fun monthlyTrendForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<MonthTotalRow>

    @Query("SELECT localDate, SUM(CASE WHEN type = 'EXPENSE' THEN amountCents ELSE 0 END) AS expenseCents, SUM(CASE WHEN type = 'INCOME' THEN amountCents ELSE 0 END) AS incomeCents FROM records WHERE type IN ('EXPENSE','INCOME') AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :currencyCode GROUP BY localDate ORDER BY localDate")
    suspend fun dailyTotalsForCurrency(ym: Int, currencyCode: String): List<DailyTotalRow>

    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY rootCategoryId ORDER BY totalCents DESC")
    suspend fun rootTotalsForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY categoryId ORDER BY totalCents DESC")
    suspend fun categoryTotalsForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND rootCategoryId = :rootId AND currencyCode = :currencyCode GROUP BY categoryId ORDER BY totalCents DESC")
    suspend fun subcategoryTotalsUnderRootForCurrency(fromYm: Int, toYm: Int, rootId: Long, currencyCode: String): List<CategoryTotalRow>

    /**
     * 第 69 批：按小类下钻，一次 LEFT JOIN 取回明细行所需全部字段。
     * 第 167 批：`categoryId == null` 表示「未分类」，走 `r.categoryId IS NULL`；
     * 真实流水存的是 NULL，MUST NOT 用 `= 0` 查（0 是 DAO 投影的隐式兜底）。
     */
    @Query("SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents, r.localDate AS localDate, r.note AS note, r.timestamp AS timestamp, r.counterparty AS counterparty, r.description AS description, r.discountCents AS discountCents, r.feeCents AS feeCents, c.name AS categoryName, c.colorHex AS categoryColorHex, fa.name AS fromAccountName, fa.cardLast4 AS fromAccountLast4, ta.name AS toAccountName, ta.cardLast4 AS toAccountLast4 FROM records r LEFT JOIN categories c ON r.categoryId = c.id LEFT JOIN accounts fa ON r.fromAccountId = fa.id LEFT JOIN accounts ta ON r.toAccountId = ta.id WHERE r.type = :typeFilter AND r.excludeFromStats = 0 AND r.yearMonth BETWEEN :fromYm AND :toYm AND ((:categoryId IS NULL AND r.categoryId IS NULL) OR r.categoryId = :categoryId) AND r.currencyCode = :currencyCode ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC LIMIT :limit OFFSET :offset")
    suspend fun drillDownRowsForCurrency(fromYm: Int, toYm: Int, categoryId: Long?, limit: Int, offset: Int, currencyCode: String, typeFilter: String): List<DrillRow>

    /** 第 69 批：按大类下钻（该大类下全部二级流水），口径与 LIMIT 同上。
     *  第 167 批：`rootId == null` 表示「未分类」，走 `r.rootCategoryId IS NULL`。 */
    @Query("SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents, r.localDate AS localDate, r.note AS note, r.timestamp AS timestamp, r.counterparty AS counterparty, r.description AS description, r.discountCents AS discountCents, r.feeCents AS feeCents, c.name AS categoryName, c.colorHex AS categoryColorHex, fa.name AS fromAccountName, fa.cardLast4 AS fromAccountLast4, ta.name AS toAccountName, ta.cardLast4 AS toAccountLast4 FROM records r LEFT JOIN categories c ON r.categoryId = c.id LEFT JOIN accounts fa ON r.fromAccountId = fa.id LEFT JOIN accounts ta ON r.toAccountId = ta.id WHERE r.type = :typeFilter AND r.excludeFromStats = 0 AND r.yearMonth BETWEEN :fromYm AND :toYm AND ((:rootId IS NULL AND r.rootCategoryId IS NULL) OR r.rootCategoryId = :rootId) AND r.currencyCode = :currencyCode ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC LIMIT :limit OFFSET :offset")
    suspend fun drillDownRowsForRootCurrency(fromYm: Int, toYm: Int, rootId: Long?, limit: Int, offset: Int, currencyCode: String, typeFilter: String): List<DrillRow>

    /** 第 168 批：页脚「共 N 条」。WHERE MUST 与两条下钻 SQL 逐字一致，
     *  只用于列表分页，MUST NOT 写进环图 / 中心合计 / 任何统计聚合。 */
    @Query("SELECT COUNT(*) FROM records r WHERE r.type = :typeFilter AND r.excludeFromStats = 0 AND r.yearMonth BETWEEN :fromYm AND :toYm AND ((:categoryId IS NULL AND r.categoryId IS NULL) OR r.categoryId = :categoryId) AND r.currencyCode = :currencyCode")
    suspend fun drillDownCountForCurrency(fromYm: Int, toYm: Int, categoryId: Long?, currencyCode: String, typeFilter: String): Long

    @Query("SELECT COUNT(*) FROM records r WHERE r.type = :typeFilter AND r.excludeFromStats = 0 AND r.yearMonth BETWEEN :fromYm AND :toYm AND ((:rootId IS NULL AND r.rootCategoryId IS NULL) OR r.rootCategoryId = :rootId) AND r.currencyCode = :currencyCode")
    suspend fun drillDownCountForRootCurrency(fromYm: Int, toYm: Int, rootId: Long?, currencyCode: String, typeFilter: String): Long

    /** 第 168 批：账户全量流水独立页分页查询，与 `accountRecords` 同投影同排序。 */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.principalCents AS principalCents,
               r.categoryId AS categoryId, r.rootCategoryId AS rootCategoryId,
               r.fromAccountId AS fromAccountId, r.toAccountId AS toAccountId,
               r.timestamp AS timestamp, r.localDate AS localDate,
               r.yearMonth AS yearMonth, r.note AS note,
               r.excludeFromStats AS excludeFromStats,
               COALESCE(r.counterparty, '') AS counterparty,
               COALESCE(r.importSource, '') AS importSource,
               COALESCE(r.sourceId, '') AS sourceId,
               COALESCE(r.description, '') AS description,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               COALESCE((SELECT GROUP_CONCAT(t.name, ',') FROM record_tags rt
                          JOIN tags t ON t.id = rt.tagId
                         WHERE rt.recordId = r.id), '') AS tagNames,
               c.name AS categoryName, c.colorHex AS categoryColorHex,
               fa.name AS fromAccountName, ta.name AS toAccountName,
               fa.cardLast4 AS fromAccountLast4, ta.cardLast4 AS toAccountLast4,
               (CASE WHEN r.type = 'INVESTMENT' AND ta.type = 'INVESTMENT' THEN 1
                     WHEN r.type = 'INVESTMENT' AND fa.type = 'INVESTMENT' THEN -1
                     ELSE 0 END) AS investmentDirection,
               (SELECT g.status FROM record_link_members m
                  JOIN record_link_groups g ON g.id = m.groupId
                 WHERE m.recordId = r.id AND g.kind = 'INVESTMENT_LOT'
                 LIMIT 1) AS lotStatus
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE (r.fromAccountId = :accountId OR r.toAccountId = :accountId)
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
         LIMIT :limit OFFSET :offset
        """
    )
    suspend fun accountRecordsPaged(accountId: Long, limit: Int, offset: Int): List<RecordRow>

    @Query("SELECT COUNT(*) FROM records WHERE (fromAccountId = :accountId OR toAccountId = :accountId)")
    suspend fun accountRecordsCount(accountId: Long): Long

    /** 第 168 批：账单周期某期逐笔明细。集合来自 load() 已按
     *  `period.contains` 精筛过的 id，MUST NOT 按 yearMonth 重算。 */
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.principalCents AS principalCents,
               r.categoryId AS categoryId, r.rootCategoryId AS rootCategoryId,
               r.fromAccountId AS fromAccountId, r.toAccountId AS toAccountId,
               r.timestamp AS timestamp, r.localDate AS localDate,
               r.yearMonth AS yearMonth, r.note AS note,
               r.excludeFromStats AS excludeFromStats,
               COALESCE(r.counterparty, '') AS counterparty,
               COALESCE(r.importSource, '') AS importSource,
               COALESCE(r.sourceId, '') AS sourceId,
               COALESCE(r.description, '') AS description,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               COALESCE((SELECT GROUP_CONCAT(t.name, ',') FROM record_tags rt
                          JOIN tags t ON t.id = rt.tagId
                         WHERE rt.recordId = r.id), '') AS tagNames,
               c.name AS categoryName, c.colorHex AS categoryColorHex,
               fa.name AS fromAccountName, ta.name AS toAccountName,
               fa.cardLast4 AS fromAccountLast4, ta.cardLast4 AS toAccountLast4,
               (CASE WHEN r.type = 'INVESTMENT' AND ta.type = 'INVESTMENT' THEN 1
                     WHEN r.type = 'INVESTMENT' AND fa.type = 'INVESTMENT' THEN -1
                     ELSE 0 END) AS investmentDirection,
               (SELECT g.status FROM record_link_members m
                  JOIN record_link_groups g ON g.id = m.groupId
                 WHERE m.recordId = r.id AND g.kind = 'INVESTMENT_LOT'
                 LIMIT 1) AS lotStatus
          FROM records r
          LEFT JOIN categories c ON r.categoryId = c.id
          LEFT JOIN accounts fa ON r.fromAccountId = fa.id
          LEFT JOIN accounts ta ON r.toAccountId = ta.id
         WHERE r.id IN (:ids)
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
        """
    )
    suspend fun recordRowsByIds(ids: List<Long>): List<RecordRow>

    @Query("SELECT rootCategoryId AS categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY rootCategoryId")
    suspend fun settlementByRootForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT categoryId, SUM(amountCents) AS totalCents FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode GROUP BY categoryId")
    suspend fun settlementByCategoryForCurrency(fromYm: Int, toYm: Int, currencyCode: String): List<CategoryTotalRow>

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM records WHERE type = 'SETTLEMENT' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :currencyCode")
    suspend fun settlementTotalForCurrency(fromYm: Int, toYm: Int, currencyCode: String): Long

    // ---------------------------------------------------------------
    // 阶段 6c-2：CSV 明文导出与账单导入去重。
    // 导出走一条 JOIN SQL 直接拿名称，不把 5 万条 Entity inflate 进内存。
    // ---------------------------------------------------------------
    @Query(
        """
        SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents,
               r.localDate AS localDate, COALESCE(r.note, '') AS note,
               r.currencyCode AS currencyCode,
               COALESCE(r.counterparty, '') AS counterparty,
               COALESCE(r.importSource, '') AS importSource,
               COALESCE(r.sourceId, '') AS sourceId,
               COALESCE(r.description, '') AS description,
               COALESCE(a.name, '') AS accountName,
               a.cardLast4 AS accountCardLast4,
               r.discountCents AS discountCents, r.feeCents AS feeCents,
               COALESCE(rc.name, '') AS rootName,
               COALESCE(c.name, '') AS categoryName
          FROM records r
          LEFT JOIN accounts a
            ON a.id = (CASE WHEN r.type = 'EXPENSE' THEN r.fromAccountId
                            ELSE r.toAccountId END)
          LEFT JOIN categories rc ON rc.id = r.rootCategoryId
          LEFT JOIN categories c ON c.id = r.categoryId
         ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC
        """
    )
    suspend fun csvRows(): List<CsvSourceRow>

    /** 导入去重：账户 + 金额 + 日期 + 备注，全部参数绑定，不加新字段。 */
    @Query(
        """
        SELECT COUNT(*) FROM records
         WHERE amountCents = :amountCents
           AND localDate = :localDate
           AND COALESCE(note, '') = :note
           AND (fromAccountId = :accountId OR toAccountId = :accountId)
        """
    )
    suspend fun countDuplicate(
        accountId: Long, amountCents: Long, localDate: Int, note: String
    ): Int

    /** 第 23 批：数据库级导入幂等。复合唯一索引之外的显式查重入口。 */
    @Query("SELECT COUNT(*) FROM records WHERE importSource = :source AND sourceId = :id")
    suspend fun countByImportSource(source: String, id: String): Int

    /**
     * 修正 1 / 对齐 A：BOC 去重 MUST 跨 records 与 trash。
     * 配对会把其中一笔物理移入 trash，只查 records 会让被删侧 CSV 被误判「未导入」；
     * 在「该文件净变动恰为 0」边界下会重插那一笔。零改表，DB 仍 17。
     */
    @Query(
        """
        SELECT COUNT(*) FROM (
          SELECT id FROM records WHERE importSource = :source AND sourceId = :id
          UNION ALL
          SELECT originalId AS id FROM trash WHERE importSource = :source AND sourceId = :id
        )
        """
    )
    suspend fun countByImportSourceAnywhere(source: String, id: String): Int

    /**
     * 第 128 批：编辑态来源字段预检 MUST 排除自身，
     * 否则「什么都不改直接保存」会把当前记录自己误判成重复。
     */
    @Query("SELECT COUNT(*) FROM records WHERE importSource = :source AND sourceId = :id AND id <> :excludeId")
    suspend fun countByImportSourceExcept(source: String, id: String, excludeId: Long): Int

    /**
     * 第 23 批：手工流水 vs 第三方账单的「疑似匹配」只读查询。
     * 只按金额分 + 账户 + localDate 窗口找候选，刻意不比较备注文本：
     * 「盒马」与「南京盒马网络科技有限公司」永远不相等。
     */
    @Query(
        """
        SELECT id, localDate, amountCents, COALESCE(note, '') AS note
          FROM records
         WHERE amountCents = :amountCents
           AND (fromAccountId = :accountId OR toAccountId = :accountId)
           AND localDate BETWEEN :fromDate AND :toDate
           AND type IN ('EXPENSE', 'INCOME')
           AND type = :type
         ORDER BY localDate DESC
         LIMIT 5
        """
    )
    /** 第 178 批：疑似匹配 MUST 同收支方向，否则同额退款会被已有支出误报候选。 */
    suspend fun importCandidates(
        accountId: Long, amountCents: Long, fromDate: Int, toDate: Int,
        type: String
    ): List<ImportCandidateRow>

    /**
     * 第 175 批：常用收款方自动补全，按**最近一次使用时间倒序**，最多 20 个。
     * GROUP BY + MAX(timestamp) 与 DISTINCT 语义等价，一次表扫描 + 排序；
     * counterparty ASC 仅作同刻稳定兜底，MUST NOT 退回名称字母序主排序。
     * 纯本地去重聚合，零网络、零新增 DAO 方法、零改表。
     */
    @Query("SELECT counterparty FROM records WHERE counterparty IS NOT NULL AND counterparty <> '' GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC LIMIT 20")
    suspend fun distinctCounterparties(): List<String>

    /**
     * 第 11 批：筛选面板交易对方联想，纯本地 DISTINCT、不带 LIMIT。
     * 与 distinctCounterparties / searchCounterparties 分开，避免记一笔的
     * 「最近 20 个」口径被误用到筛选面板的全量匹配上。
     */
    @Query("SELECT DISTINCT counterparty FROM records WHERE counterparty IS NOT NULL AND counterparty <> '' ORDER BY counterparty ASC")
    suspend fun allCounterparties(): List<String>

    /** 第 118 批：明细筛选「交易对方」联想候选持续观察，导入新对方后无需重启。 */
    @Query("SELECT DISTINCT counterparty FROM records WHERE counterparty IS NOT NULL AND counterparty <> '' ORDER BY counterparty ASC")
    fun observeAllCounterparties(): Flow<List<String>>

    @Query("UPDATE records SET currencyCode = :code")
    suspend fun updateAllCurrency(code: String)

    /**
     * 第 175 批：输入联想按历史交易对方模糊匹配（LIKE），同样按最近使用倒序；
     * 与 distinctCounterparties 同一口径。纯本地去重聚合，零网络、零新增 DAO 方法。
     */
    @Query("SELECT counterparty FROM records WHERE counterparty IS NOT NULL AND counterparty <> '' AND counterparty LIKE '%' || :q || '%' GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC LIMIT 10")
    suspend fun searchCounterparties(q: String): List<String>

    /** 第 37 批：规则编辑器备注联想，纯本地 DISTINCT、限量 10 条，不把全历史灌进内存。 */
    @Query("SELECT DISTINCT note FROM records WHERE note IS NOT NULL AND note <> '' AND note LIKE '%' || :q || '%' ORDER BY note ASC LIMIT 10")
    suspend fun searchNotes(q: String): List<String>

    /** 第 43 批：规则编辑器描述联想，纯本地 DISTINCT、限量 10 条。 */
    @Query("SELECT DISTINCT description FROM records WHERE description IS NOT NULL AND description <> '' AND description LIKE '%' || :q || '%' ORDER BY description ASC LIMIT 10")
    suspend fun searchDescriptions(q: String): List<String>

    /** 阶段 8：指定日期之后的账户使用频次，用于记账页常用账户置顶。 */
    @Query("SELECT accountId AS id, COUNT(*) AS uses FROM (SELECT fromAccountId AS accountId FROM records WHERE localDate >= :fromDate AND fromAccountId IS NOT NULL UNION ALL SELECT toAccountId AS accountId FROM records WHERE localDate >= :fromDate AND toAccountId IS NOT NULL) GROUP BY accountId ORDER BY uses DESC")
    suspend fun recentAccountUsage(fromDate: Int): List<AccountUsageRow>

    /** 阶段 8：年度资产趋势的月度净变动，按币种、不混算；转账天然净额为 0。 */
    @Query("SELECT yearMonth, SUM(CASE WHEN type IN ('INCOME','SETTLEMENT') THEN amountCents WHEN type = 'EXPENSE' THEN -amountCents ELSE 0 END) AS totalCents FROM records WHERE yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc AND excludeFromStats = 0 GROUP BY yearMonth ORDER BY yearMonth")
    suspend fun monthlyBalanceDeltaForCurrency(fromYm: Int, toYm: Int, cc: String): List<MonthDeltaRow>

    // ---- 第 13 批：洞察聚合。全部带唯一统计口径 + 当前币种，严格不混算。 ----
    @Query("SELECT COUNT(*) FROM records WHERE type IN ('EXPENSE', 'INCOME') AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc")
    suspend fun insightRecordCount(fromYm: Int, toYm: Int, cc: String): Long

    @Query("SELECT counterparty AS name, SUM(amountCents) AS totalCents, COUNT(*) AS cnt FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc AND counterparty IS NOT NULL AND counterparty <> '' GROUP BY counterparty ORDER BY totalCents DESC LIMIT :limit")
    suspend fun insightTopCounterparties(fromYm: Int, toYm: Int, cc: String, limit: Int): List<InsightNameRow>

    @Query("SELECT fromAccountId AS id, SUM(amountCents) AS totalCents, COUNT(*) AS cnt FROM records WHERE type = 'EXPENSE' AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc AND fromAccountId IS NOT NULL GROUP BY fromAccountId ORDER BY totalCents DESC LIMIT :limit")
    suspend fun insightTopAccounts(fromYm: Int, toYm: Int, cc: String, limit: Int): List<InsightIdRow>

    @Query("SELECT categoryId AS categoryId, COUNT(*) AS cnt FROM records WHERE type IN ('EXPENSE','INCOME') AND excludeFromStats = 0 AND categoryId IS NOT NULL GROUP BY categoryId")
    suspend fun insightCategoryCounts(): List<InsightCountRow>

    /** 第 69 批：DrillRow 扩字段后，Room 要求非空列 MUST 出现在结果里，补齐投影。 */
    @Query("SELECT r.id AS id, r.type AS type, r.amountCents AS amountCents, r.localDate AS localDate, r.note AS note, r.timestamp AS timestamp, r.counterparty AS counterparty, r.description AS description, r.discountCents AS discountCents, r.feeCents AS feeCents, c.name AS categoryName, c.colorHex AS categoryColorHex, fa.name AS fromAccountName, fa.cardLast4 AS fromAccountLast4, ta.name AS toAccountName, ta.cardLast4 AS toAccountLast4 FROM records r LEFT JOIN categories c ON r.categoryId = c.id LEFT JOIN accounts fa ON r.fromAccountId = fa.id LEFT JOIN accounts ta ON r.toAccountId = ta.id WHERE r.type IN ('EXPENSE','INCOME') AND r.excludeFromStats = 0 AND (r.categoryId = :categoryId OR r.rootCategoryId = :categoryId) ORDER BY r.localDate DESC, r.timestamp DESC, r.id DESC LIMIT :limit")
    suspend fun insightCategoryDetailRows(categoryId: Long, limit: Int): List<DrillRow>

    // ---- 第 97 批：按交易对方推断分类 + 对方名称补全 ----
    /**
     * keys 由 CategoryInference.resolveKeys 计算（原样 + 唯一命中的标准全称），
     * 一条 IN 查询同时覆盖「已补全」与「仍是片段」两种历史，零运行时刷库。
     */
    @Query("SELECT categoryId AS categoryId, rootCategoryId AS rootCategoryId, counterparty AS counterparty FROM records WHERE type = :type AND categoryId IS NOT NULL AND counterparty IN (:keys) ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun recentCategoryRows(type: String, keys: List<String>, limit: Int): List<CategoryHistoryRow>

    /** 标准名集合：分享自动记账入库的收款方全称（有稳定来源号）。 */
    @Query("SELECT DISTINCT counterparty FROM records WHERE counterparty IS NOT NULL AND counterparty <> '' AND importSource IS NOT NULL AND importSource <> ''")
    suspend fun autoIntakeCounterparties(): List<String>

    /** 一次性数据清洗：把 Firefly 时期的手输片段刷成标准全称。 */
    @Query("UPDATE records SET counterparty = :standard WHERE counterparty = :fragment")
    suspend fun replaceCounterparty(fragment: String, standard: String): Int

    // ---- 第 149 批：本金回收只读聚合（既有 6 条收支 SQL 与 SETTLEMENT 聚合零改动）----
    @Query("SELECT COALESCE(SUM(amountCents), 0) AS grossCents, COALESCE(SUM(costCents), 0) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm")
    suspend fun costTotalsInRange(fromYm: Int, toYm: Int): CostTotalsRow

    @Query("SELECT COALESCE(SUM(amountCents), 0) AS grossCents, COALESCE(SUM(costCents), 0) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc")
    suspend fun costTotalsForCurrency(fromYm: Int, toYm: Int, cc: String): CostTotalsRow

    @Query("SELECT localDate AS localDate, SUM(amountCents) AS grossCents, SUM(costCents) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm GROUP BY localDate")
    suspend fun dailyCostsInRange(fromYm: Int, toYm: Int): List<DayCostRow>

    @Query("SELECT localDate AS localDate, SUM(amountCents) AS grossCents, SUM(costCents) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth = :ym AND currencyCode = :cc GROUP BY localDate")
    suspend fun dailyCostsForCurrency(ym: Int, cc: String): List<DayCostRow>

    @Query("SELECT yearMonth AS yearMonth, SUM(amountCents) AS grossCents, SUM(costCents) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc GROUP BY yearMonth")
    suspend fun monthlyCostsForCurrency(fromYm: Int, toYm: Int, cc: String): List<MonthCostRow>

    @Query("SELECT costCategoryId AS categoryId, costRootCategoryId AS rootCategoryId, SUM(amountCents) AS grossCents, SUM(costCents) AS costCents FROM records WHERE type = 'INCOME' AND costCents IS NOT NULL AND excludeFromStats = 0 AND yearMonth BETWEEN :fromYm AND :toYm AND currencyCode = :cc GROUP BY costCategoryId, costRootCategoryId")
    suspend fun costByCategoryForCurrency(fromYm: Int, toYm: Int, cc: String): List<CostCategoryRow>

    /** 第 150 批：同一原支出只允许一条返款；存在即返回该行供详情页跳查看。 */
    @Query("""SELECT r.* FROM records r
                JOIN record_link_members m ON m.recordId = r.id
                JOIN record_link_groups g ON g.id = m.groupId
               WHERE g.kind = 'PRIZE_RETURN' AND m.role = 'PRIZE_INCOME'
                 AND m.groupId IN (SELECT groupId FROM record_link_members WHERE recordId = :originalId)
               LIMIT 1""")
    suspend fun prizeReturnFor(originalId: Long): RecordEntity?

}

/** 第 149 批：带成本 INCOME 的区间毛额与成本，CostNet 的两个输入。 */
data class CostTotalsRow(
    @androidx.room.ColumnInfo(name = "grossCents") val grossCents: Long,
    @androidx.room.ColumnInfo(name = "costCents") val costCents: Long
)

/** 第 149 批：按日聚合，明细页日头扣减用。 */
data class DayCostRow(
    @androidx.room.ColumnInfo(name = "localDate") val localDate: Int,
    @androidx.room.ColumnInfo(name = "grossCents") val grossCents: Long,
    @androidx.room.ColumnInfo(name = "costCents") val costCents: Long
)

/** 第 149 批：按月聚合，统计趋势线用。 */
data class MonthCostRow(
    @androidx.room.ColumnInfo(name = "yearMonth") val yearMonth: Int,
    @androidx.room.ColumnInfo(name = "grossCents") val grossCents: Long,
    @androidx.room.ColumnInfo(name = "costCents") val costCents: Long
)

/** 第 161 批：按 INCOME 自身分类聚合的带成本行，收入侧净额抵扣用。 */
data class IncomeCostCategoryRow(
    @androidx.room.ColumnInfo(name = "categoryId") val categoryId: Long?,
    @androidx.room.ColumnInfo(name = "rootCategoryId") val rootCategoryId: Long?,
    @androidx.room.ColumnInfo(name = "grossCents") val grossCents: Long,
    @androidx.room.ColumnInfo(name = "costCents") val costCents: Long
)

/** 第 149 批：按成本分类聚合，净支出归类用。 */
data class CostCategoryRow(
    @androidx.room.ColumnInfo(name = "categoryId") val categoryId: Long?,
    @androidx.room.ColumnInfo(name = "rootCategoryId") val rootCategoryId: Long?,
    @androidx.room.ColumnInfo(name = "grossCents") val grossCents: Long,
    @androidx.room.ColumnInfo(name = "costCents") val costCents: Long
)


