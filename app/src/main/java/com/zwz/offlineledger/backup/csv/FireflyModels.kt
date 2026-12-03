package com.zwz.offlineledger.backup.csv

/** Firefly III 6.6.x transactions.csv 的单行原始值，只保留迁移所需字段。 */
data class FireflyRow(
    val lineNo: Int,
    val journalId: String,
    val groupId: String,
    val groupTitle: String,
    val type: String,
    val amountRaw: String,
    val currencyCode: String,
    val foreignCurrencyCode: String,
    val foreignAmount: String,
    val description: String,
    val dateRaw: String,
    val sourceName: String,
    val sourceType: String,
    val destinationName: String,
    val destinationType: String,
    val categoryRaw: String,
    val tags: String,
    val notes: String,
    val budget: String
)

/** 全量解析结果；errors 非空时调用方 MUST NOT 生成导入计划。 */
data class FireflyParseResult(
    val rows: List<FireflyRow>,
    val errors: List<String>,
    val warnings: List<String>
) {
    val ok: Boolean get() = errors.isEmpty()
}

enum class FireflyKind { EXPENSE, INCOME, TRANSFER, OPENING, SKIPPED }

/**
 * 一行 FF3 流水在本项目里的落法。
 * amountYuan 对流水恒为 abs() 后的正数；OPENING 保留原符号（负债期初可为负）。
 */
data class FireflyEntry(
    val lineNo: Int,
    val journalId: String,
    val kind: FireflyKind,
    val accountName: String,
    val toAccountName: String?,
    val counterparty: String,
    val categoryKey: String,
    val categoryRaw: String,
    val amountYuan: String,
    val currencyCode: String,
    val epochMilli: Long,
    val localDate: Int,
    val yearMonth: Int,
    val note: String,
    /** 第 43 批：FF3 description 独立带出，MUST NOT 并入 note。 */
    val description: String = "",
    val skipReason: String = "",
    /** 第 75 批：FF3 tags 列原样透传，导入时落成标签而非拼进备注。 */
    val tags: String = ""
)

/** FF3 的「一级-二级」分类键，按收支类型分开建树，避免同名跨类型冲突。 */
data class FireflyCategoryKey(
    val type: String,
    val root: String,
    val child: String
) {
    fun key(): String = "$type|$root|$child"
}

data class FireflyPlan(
    val entries: List<FireflyEntry>,
    val accountNames: List<String>,
    val categoryKeys: List<FireflyCategoryKey>,
    val warnings: List<String>
) {
    val recordCount: Int get() = entries.count {
        it.kind == FireflyKind.EXPENSE || it.kind == FireflyKind.INCOME ||
            it.kind == FireflyKind.TRANSFER
    }
    val openingCount: Int get() = entries.count { it.kind == FireflyKind.OPENING }
    val skippedCount: Int get() = entries.count { it.kind == FireflyKind.SKIPPED }
}

/** 账户映射：targetName 为空表示新建，type 为新建时的建议账户类型。 */
data class FireflyAccountChoice(
    val sourceName: String,
    val targetName: String,
    val isNew: Boolean,
    val type: String,
    /** 第 63 批：目标账户的卡号后四位，同名两卡靠它精确映射。 */
    val targetCardLast4: String? = null,
    /** 第 123 批：从 FF3 源账户名解析出的尾号，仅预览回显；
     *  MUST NOT 复用 targetCardLast4（那是映射目标，不是源数据）。 */
    val sourceCardLast4: String? = null
)

/**
 * 分类映射。第 74 批（Q1A）：使用者要求「分类用分类选择器，不要下拉框一个个分类选」，
 * 因此新增 `targetCategoryId` —— 由只读全量选择器按 **id** 精确回填，
 * 可指向一级或二级；`targetDisplayName` 仅用于预览行回显（「餐饮 / 早餐」）。
 * `targetRoot` 保留为旧「按名称复用一级」路径的兼容字段，UI 不再写入；
 * `targetCategoryId == null && !skip` 时仍走「按 FF3 原名自动新建」。
 */
data class FireflyCategoryChoice(
    val key: String,
    val root: String,
    val child: String,
    val type: String,
    val targetRoot: String,
    val skip: Boolean = false,
    val targetCategoryId: Long? = null,
    val targetDisplayName: String = ""
)

/** 第 74 批（Q2A）：已有账户期初由布尔开关升级为三态策略。 */
enum class FireflyOpeningPolicy { KEEP, OVERWRITE, ADJUST }

data class FireflyMapping(
    val accounts: Map<String, FireflyAccountChoice>,
    val categories: Map<String, FireflyCategoryChoice>,
    val openingPolicy: FireflyOpeningPolicy = FireflyOpeningPolicy.KEEP
)

data class FireflyImportOutcome(
    val written: Int,
    val skipped: Int,
    val newAccounts: Int,
    val newCategories: Int,
    val openingsApplied: Int,
    val openingsSkipped: Int,
    /** 第 25 批：结果视图单一出口所需状态；repository 用位置参数构造时走默认值。 */
    val success: Boolean = true,
    val errorMessage: String = "",
    val failRows: List<Int> = emptyList(),
    val durationMs: Long = 0L,
    val totalRows: Int = 0
)
