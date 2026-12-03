package com.zwz.offlineledger.core.intake

/**
 * 第 87 批：文本识别的默认规则集。
 *
 * 覆盖层只允许增补词表与分类映射，MUST NOT 修改金额正则、主金额锚点、
 * 算术校验与落库门槛。这几项是「永不误记」的护栏，不能由一段粘贴文本改写。
 */
data class TextIntakeRuleSet(
    val statusWords: Set<String>,
    val discountWords: Set<String>,
    val noiseLabels: Set<String>,
    val categoryMap: Map<String, String>,
    /**
     * 第 102 批：原文文本特征 → 分类路径（「一级」或「一级 > 二级」）。
     * key 为普通关键词，或内置伪关键词「车牌号」（走车牌正则）。
     * MUST NOT 由覆盖层改金额 / 锚点 / 算术 / 门槛，只增补这一张映射。
     */
    val textCategoryRules: Map<String, String> = emptyMap(),
)

data class TextIntakeRulePatchResult(
    val rules: TextIntakeRuleSet,
    val invalidLines: List<String>,
)

/** 只读预演 + 可手工保存的草稿。原文不进这里。 */
data class TextIntakeCommitDraft(
    val importSource: String,
    val sourceId: String,
    val amountCents: Long,
    val amountYuan: String,
    val discountCents: Long?,
    val discountYuan: String,
    val originalYuan: String,
    val localDate: Int,
    val timestamp: Long,
    val accountName: String,
    val cardLast4: String,
    val categoryRoot: String?,
    val category: String,
    val billCategory: String,
    val counterparty: String,
    val description: String,
    val note: String,
    val statusWord: String,
    val discountLabel: String,
    val pageMarkers: Int,
    val warnings: List<String>,
    /** 第 100 批：微信实付由「原价 − 优惠」推导，只是可改候选，MUST NOT 自动落库。
     * 第 130 批：候选只指实付；原文明确给出的优惠随 discountCents 保留，改实付则清。 */
    val amountNeedsReview: Boolean = false,
    /** 第 101 批：草稿页分类选择器选中的分类（可含二级）；MUST NOT 靠手输名字。 */
    val categoryId: Long? = null,
    /** 用户是否在草稿页操作过分类；true 时以 categoryId 为准，清空即留空。 */
    val categoryTouched: Boolean = false,
    /** 草稿页账户选择器选中的账户 id；零钱通等无尾号账户靠它落库。 */
    val accountId: Long? = null,
    /** 第 102 批：命中的文本特征分类路径（如「养车 > 停车」），供落库与草稿预填。 */
    val textCategoryLabel: String? = null,
)

data class TextIntakePreview(
    val source: String,
    val rawText: String,
    val truncated: Boolean,
    val originalCharCount: Int,
    val amountCandidates: List<String>,
    val hasDirection: Boolean,
    val hasTime: Boolean,
    val hasCounterparty: Boolean,
    val readyForAutoCommit: Boolean,
    val missing: List<String>,
    val warnings: List<String>,
    val commitDraft: TextIntakeCommitDraft?,
)

sealed interface TextIntakeCommitOutcome {
    data class Inserted(val recordId: Long, val message: String) : TextIntakeCommitOutcome
    data class Duplicate(val message: String) : TextIntakeCommitOutcome
    data class Rejected(val reason: String) : TextIntakeCommitOutcome
}
