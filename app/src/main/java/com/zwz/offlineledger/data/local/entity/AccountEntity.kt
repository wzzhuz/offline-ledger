package com.zwz.offlineledger.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.data.model.AccountType

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["type"]), Index(value = ["includeInTotal"])]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "type") val type: AccountType,
    /** 真相源之一：期初余额。balanceCents 只是可重建缓存。 */
    @ColumnInfo(name = "initialBalanceCents") val initialBalanceCents: Long = 0L,
    /**
     * 第 169 批：期初余额的起算业务日 yyyyMMdd，与 RecordEntity.localDate 同格式。
     * null = 未指定（旧数据 / 旧备份 / 旧 CSV 兼容）。
     * MUST NOT 用完整时间戳：SQL 无 Java 时区，且账户期初不参与账单日 timestamp 精筛。
     * MUST NOT 参与任何余额运算 / 统计 / 账单周期判断。
     */
    @ColumnInfo(name = "initialBalanceDate") val initialBalanceDate: Int? = null,
    @ColumnInfo(name = "balanceCents") val balanceCents: Long = 0L,
    @ColumnInfo(name = "creditLimitCents") val creditLimitCents: Long? = null,
    @ColumnInfo(name = "includeInTotal") val includeInTotal: Boolean = true,
    @ColumnInfo(name = "isArchived") val isArchived: Boolean = false,
    @ColumnInfo(name = "sortOrder") val sortOrder: Int = 0,
    @ColumnInfo(name = "currencyCode") val currencyCode: String = LedgerCurrency.DEFAULT,
    /** 阶段 3 对账锚点，字段先预留。 */
    @ColumnInfo(name = "lastReconciledAt") val lastReconciledAt: Long? = null,
    @ColumnInfo(name = "lastReconciledBalanceCents") val lastReconciledBalanceCents: Long? = null,
    /** 第 30 批：卡号后四位，仅用于区分同名卡片，不参与任何金额运算。
     *  第 60 批：改为**单一真相源**——name SHALL 只存纯名，展示层组合一次。 */
    @ColumnInfo(name = "cardLast4") val cardLast4: String? = null,
    /** 第 60 批：记一笔优先顺序，全账户不分类型；与分组内 sortOrder 互不干涉。
     *  使用者明确「测试数据、不考虑升级迁移」，故 version=6 但不注册 Migration。 */
    @ColumnInfo(name = "quickOrder") val quickOrder: Int = 0,
    /** 第 60 批：卡种 DEBIT / CREDIT / null。正规银行全称下同名两卡靠它区分，
     *  UI 用 12dp 小角标表达，MUST NOT 把卡种拼回账户名。 */
    @ColumnInfo(name = "cardKind") val cardKind: String? = null,
    /** 第 82 批：账户图标关联。`preset:<iconKey>` / `custom:<uuid>` / null=按名自动推断。 */
    @ColumnInfo(name = "iconRef") val iconRef: String? = null,
    /** 第 113 批 1B：信用账户账单周期。仅 `LIABILITY` 使用，ASSET 全为默认。
     *  出账日 1~28；还款日两种模式；`billingCycleEnabled` 即「按账单周期查看」开关。
     *  配置随加密备份往返（BackupAccount），卸载重装恢复后无需重填。 */
    @ColumnInfo(name = "billingDay") val billingDay: Int? = null,
    @ColumnInfo(name = "repaymentMode") val repaymentMode: String? = null,
    @ColumnInfo(name = "repaymentValue") val repaymentValue: Int? = null,
    @ColumnInfo(name = "billingDayIncluded") val billingDayIncluded: Boolean = true,
    @ColumnInfo(name = "billingCycleEnabled") val billingCycleEnabled: Boolean = false,
    /** 第 116 批：账单日日切小时 0~23，null = 不启用（银行未公布具体几点）。
     *  启用后账单日 h:00 起的交易计入下一期；随加密备份往返。 */
    @ColumnInfo(name = "billingCutoffHour") val billingCutoffHour: Int? = null,
    /** 第 117 批 2A：账单规则时间线（历史段 / 当前段生效月 / 逐期区间覆盖）。
     *  BillingTimelineCodec 序列化，纯 JVM；现有 6 列仍是当前段唯一真相源。
     *  null/空 = 无时间线，等价 v0.2.95。随加密备份往返。 */
    @ColumnInfo(name = "billingCycleTimelineRaw") val billingCycleTimelineRaw: String? = null,
    /**
     * 第 186 批：中行流水「对方卡号/账号」尾 4（可逗号分隔多个），仅 INVESTMENT 账户使用。
     * 证券账户填券商结算卡尾 4；定期一本通填自己的虚拟卡号尾 4。
     * MUST NOT 用 cardLast4 做识别：它只是资产页显示名用的后四位。
     */
    @ColumnInfo(name = "settlementTail4") val settlementTail4: String? = null,
    /**
     * 第 189 批：投资行识别词（逗号 / 换行分隔，OR 包含匹配，整串轻匹配）。
     * 仅 INVESTMENT 账户使用；null / 空 = 不按词命中，只剩尾 4 单证据。
     * 全局默认词表见 BocInvestmentHints.DEFAULT_WORDS，新建投资账户时预填。
     */
    @ColumnInfo(name = "investmentMatchWords") val investmentMatchWords: String? = null,
    /**
     * 第 201 批：投资账户品种 DEPOSIT（定期一本通）/ SECURITY（证券）。
     * 仅 INVESTMENT 账户使用；null = 未指定，账户详情页按 SECURITY 兜底（旧备份零回归）。
     * MUST NOT 参与余额 / 净资产 / 统计口径；只做页面分流与文案。
     */
    @ColumnInfo(name = "investmentKind") val investmentKind: String? = null
)
