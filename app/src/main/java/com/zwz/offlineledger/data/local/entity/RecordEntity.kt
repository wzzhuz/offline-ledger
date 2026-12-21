package com.zwz.offlineledger.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.data.model.RecordType

@Entity(
    tableName = "records",
    indices = [
        Index(value = ["localDate", "id"]),
        Index(value = ["yearMonth", "type"]),
        Index(value = ["rootCategoryId", "categoryId", "yearMonth"]),
        Index(value = ["amountCents"]),
        Index(value = ["fromAccountId"]),
        Index(value = ["toAccountId"]),
        Index(value = ["categoryId"]),
        /** 第 23 批：导入来源的复合唯一键；两列均可空，手工记账为 NULL 不参与唯一约束。 */
        Index(value = ["importSource", "sourceId"], unique = true)
    ],
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"],
            childColumns = ["fromAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"],
            childColumns = ["toAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"],
            childColumns = ["categoryId"], onDelete = ForeignKey.RESTRICT)
    ]
)
data class RecordEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "type") val type: RecordType,
    /** 恒为正整数，单位分。 */
    @ColumnInfo(name = "amountCents") val amountCents: Long,
    @ColumnInfo(name = "categoryId") val categoryId: Long? = null,
    /** 冗余：一级分类指向自身，二级指向父级。 */
    @ColumnInfo(name = "rootCategoryId") val rootCategoryId: Long? = null,
    @ColumnInfo(name = "fromAccountId") val fromAccountId: Long? = null,
    @ColumnInfo(name = "toAccountId") val toAccountId: Long? = null,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "localDate") val localDate: Int,
    @ColumnInfo(name = "yearMonth") val yearMonth: Int,
    @ColumnInfo(name = "note") val note: String = "",
    @ColumnInfo(name = "excludeFromStats") val excludeFromStats: Boolean = false,
    /** 阶段 6b：SETTLEMENT 指向被冲减的原支出流水；普通流水为 null。 */
    @ColumnInfo(name = "linkedRecordId") val linkedRecordId: Long? = null,
    /** 阶段 6c-1：流水币种 = 关联账户币种，只是标签，不参与金额运算。 */
    @ColumnInfo(name = "currencyCode", defaultValue = "'CNY'")
    val currencyCode: String = LedgerCurrency.DEFAULT,
    /** 阶段 7：收款方自由文本。不是账户、不产生复式分录、不参与余额联动。 */
    @ColumnInfo(name = "counterparty", defaultValue = "''")
    val counterparty: String = "",
    /**
     * 第 43 批：Firefly III 的 description（必填、常写「这笔干嘛的」）。
     * MUST 独立成列，MUST NOT 拼进 note / 覆盖 counterparty。
     */
    @ColumnInfo(name = "description", defaultValue = "''")
    val description: String = "",
    /**
     * 第 67 批：附加金额（单位分，可空）。`amountCents` 恒为实际金额（实付），
     * 原价 = amountCents + discountCents，MUST NOT 再落一个原价列。
     * discountCents 仅 EXPENSE / INCOME，MUST d > 0（第 129 批翻转：
     * 账单金额是 amountCents + discountCents，不是 amountCents，
     * 拿实付列当优惠上界会在「实付 5 / 优惠 10」这类场景误拦）。
     */
    @ColumnInfo(name = "discountCents") val discountCents: Long? = null,
    /** 仅 TRANSFER；正数=手续费，**负数=转账优惠**（与一羽 CSV 手册一致）。 */
    @ColumnInfo(name = "feeCents") val feeCents: Long? = null,
    /** 导入来源标记；手工记账恒为 null，NULL 在 SQLite 唯一索引里互不冲突。 */
    @ColumnInfo(name = "importSource")
    val importSource: String? = null,
    /** 来源系统内的稳定流水号：FF3 用 journal_id，自有 CSV 用去重键。 */
    @ColumnInfo(name = "sourceId")
    val sourceId: String? = null,
    /**
     * 第 150 批：返款 INCOME 专用的四列**历史快照**，定义唯一。
     * 仅 INCOME 可非空；成本 EXPENSE 是记一笔原页面写出的普通流水，四列恒 null。
     * costCents 恒正 Long 分，MUST 可大于 amountCents（中奖 5 / 成本 10 为合法净亏损）。
     * linkedRecordId 是 SETTLEMENT 专用（冲减原支出），与返款方向相反，
     * 两者 MUST NOT 复用或混用；返款行上该列 MUST 保持 null。
     */
    @ColumnInfo(name = "costCents") val costCents: Long? = null,
    /** 指向成本 EXPENSE 的 id，仅用于溯源与跳详情，MUST NOT 参与金额运算。 */
    @ColumnInfo(name = "costRecordId") val costRecordId: Long? = null,
    /** 成本支出的分类快照，净支出抵扣按它归类；MUST NOT 参与账户余额。 */
    @ColumnInfo(name = "costCategoryId") val costCategoryId: Long? = null,
    /** 成本支出的一级分类快照；与 categoryId 配对，避免 JOIN 反查。 */
    @ColumnInfo(name = "costRootCategoryId") val costRootCategoryId: Long? = null,
    /**
     * 第 158 批：同笔支付组（权益钱包优先抵扣拆出的两条 EXPENSE 共享）。
     * UUID 字符串、不是外键 id；100% 权益抵扣只一条时为 null。
     * MUST NOT 复用 linkedRecordId（SETTLEMENT）/ costRecordId（返款 INCOME）。
     */
    @ColumnInfo(name = "paymentGroupId") val paymentGroupId: String? = null,
    /** 第 163 批：返红包 INCOME → 产生红包的原成本支出。
     *  MUST NOT 复用 linkedRecordId（SETTLEMENT）/ costRecordId（中奖返款）/
     *  paymentGroupId（同组两条），四类关联方向不同，一字段两义会让
     *  prizeReturnFor 把红包误判成中奖返款。 */
    @ColumnInfo(name = "giftRecordId") val giftRecordId: Long? = null,
    /**
     * 第 186 批：投资类流水的本金快照（恒正 Long 分）。
     * amountCents 仍是银行那笔实际发生额；gain = amountCents - principalCents 只派生不落库。
     * null 兼容旧数据（视为等于 amountCents，gain=0）。
     */
    @ColumnInfo(name = "principalCents") val principalCents: Long? = null,
    /**
     * 第 188 批：仅「到期 / 清仓」INVESTMENT 行使用，显式指向对应的「买入」行 id。
     * 定期严格一一对应，且买入1/买入2/到期2/到期1 的 LIFO 顺序也要成立，
     * 故 MUST 用显式 id，MUST NOT 靠日期相邻 / 位置 / 余额窗口猜。
     * 结算本金优先取被关联买入行的本金；未关联（股票账户级）才取投资账户当前余额。
     */
    @ColumnInfo(name = "linkedInvestmentId") val linkedInvestmentId: Long? = null
)
