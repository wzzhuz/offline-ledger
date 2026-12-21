package com.zwz.offlineledger.core.record

import com.zwz.offlineledger.data.local.entity.RecordEntity
import com.zwz.offlineledger.data.model.RecordType

/**
 * 第 164 批：编辑流水时「可编辑字段」的纯 JVM 合并出口。
 *
 * 背景：`RecordEditorViewModel.save()` 编辑态曾全新构造 `RecordEntity(...)`，
 * 25 个字段只传 18 个；`recordDao.update` 是全字段覆盖写回，
 * 于是「只改分类 / 时间」会把 8 列关联整行抹成 null：
 * `linkedRecordId`（退款累计限额归零）、成本四列（CostNet 统计漂移）、
 * `paymentGroupId`（权益合成三段消失）、`giftRecordId`（返红包关联消失）、
 * `currencyCode`（非 CNY 被重置成 CNY）。
 *
 * 本对象刻意只收 20 个可编辑字段（第 188 批加 linkedInvestmentId），MUST NOT 把 8 列关联塞进
 * [EditablePatch] 或 `EditorState` 逐个回填 —— 每加一列要改三处，
 * 正是第 128 批修完来源两列后仍漏掉关联列的根因。
 * `applyEditable` 内部用 `existing.copy(...)`，8 列由原实体原样带入；
 * 以后 Entity 再加列也自动保留，不需要改这里。
 *
 * 纯 JVM：不依赖 Context / Room / Android，单测可直接实例化 RecordEntity。
 */
object EditorEntityMerge {

    /**
     * 编辑态唯一出口。MUST 以库里读回的 [existing] 为底，
     * MUST NOT 在此全新构造 `RecordEntity(...)`。
     * 8 列关联刻意不出现：existing.copy 未列出的列自动保留。
     */
    fun applyEditable(existing: RecordEntity, patch: EditablePatch): RecordEntity = existing.copy(
        id = patch.id,
        type = patch.type,
        amountCents = patch.amountCents,
        categoryId = patch.categoryId,
        rootCategoryId = patch.rootCategoryId,
        fromAccountId = patch.fromAccountId,
        toAccountId = patch.toAccountId,
        timestamp = patch.timestamp,
        localDate = patch.localDate,
        yearMonth = patch.yearMonth,
        note = patch.note,
        excludeFromStats = patch.excludeFromStats,
        counterparty = patch.counterparty,
        description = patch.description,
        discountCents = patch.discountCents,
        feeCents = patch.feeCents,
        importSource = patch.importSource,
        sourceId = patch.sourceId,
        principalCents = patch.principalCents,
        linkedInvestmentId = patch.linkedInvestmentId
        // 第 164 批：linkedRecordId / currencyCode / costCents / costRecordId /
        // costCategoryId / costRootCategoryId / paymentGroupId / giftRecordId
        // MUST NOT 出现在这里，由 existing 原样带入。
    )

    /** 新建态：没有原实体，仍走 RecordEntity(...) 构造，语义与旧实现一致。 */
    fun fromNew(patch: EditablePatch): RecordEntity = RecordEntity(
        id = patch.id,
        type = patch.type,
        amountCents = patch.amountCents,
        categoryId = patch.categoryId,
        rootCategoryId = patch.rootCategoryId,
        fromAccountId = patch.fromAccountId,
        toAccountId = patch.toAccountId,
        timestamp = patch.timestamp,
        localDate = patch.localDate,
        yearMonth = patch.yearMonth,
        note = patch.note,
        excludeFromStats = patch.excludeFromStats,
        counterparty = patch.counterparty,
        description = patch.description,
        discountCents = patch.discountCents,
        feeCents = patch.feeCents,
        importSource = patch.importSource,
        sourceId = patch.sourceId,
        principalCents = patch.principalCents,
        linkedInvestmentId = patch.linkedInvestmentId
    )
}

/**
 * 第 164 批：编辑表单能改的 20 个字段（第 188 批加 linkedInvestmentId）。
 * MUST NOT 含 8 列关联（见 [EditorEntityMerge] 注释）。
 * `importSource` / `sourceId` 是第 128 批已修的两列，仍属可编辑字段。
 */
data class EditablePatch(
    val id: Long,
    val type: RecordType,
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
    val counterparty: String,
    val description: String,
    val discountCents: Long?,
    val feeCents: Long?,
    val importSource: String?,
    val sourceId: String?,
    /** 第 186 批：仅 INVESTMENT 的本金快照，带默认值兼容旧构造点。 */
    val principalCents: Long? = null,
    /** 第 188 批：定期到期行 → 买入行 id，带默认值兼容旧构造点。 */
    val linkedInvestmentId: Long? = null
)
