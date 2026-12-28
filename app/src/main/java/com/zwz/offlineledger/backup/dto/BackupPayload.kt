package com.zwz.offlineledger.backup.dto

import kotlinx.serialization.Serializable

/** 与 Room Entity 分离的备份 DTO；Entity 加字段不破坏备份格式。 */
@Serializable
data class BackupAccount(
    val id: Long, val name: String, val type: String,
    val initialBalanceCents: Long, val balanceCents: Long,
    val creditLimitCents: Long? = null,
    val includeInTotal: Boolean = true, val isArchived: Boolean = false,
    val sortOrder: Int = 0, val currencyCode: String = "HKD",
    val lastReconciledAt: Long? = null,
    val lastReconciledBalanceCents: Long? = null,
    /** 第 34 批：卡号后四位，带默认值兼容旧备份，恢复时不再丢失。 */
    val cardLast4: String? = null,
    /** 第 60 批：记一笔优先顺序；旧备份缺键取 0（排末尾），不破坏兼容。 */
    val quickOrder: Int = 0,
    /** 第 60 批：卡种；旧备份缺键取 null（无小标志）。 */
    val cardKind: String? = null,
    /** 第 113 批：信用账户账单周期 5 项；v8 及更早备份缺键按「未开启」兼容。 */
    val billingDay: Int? = null,
    val repaymentMode: String? = null,
    val repaymentValue: Int? = null,
    val billingDayIncluded: Boolean = true,
    val billingCycleEnabled: Boolean = false,
    /** 第 116 批：账单日日切小时；v9 及更早备份缺键按 null（不启用）兼容。 */
    val billingCutoffHour: Int? = null,
    /** 第 117 批：账单规则时间线；v10 及更早备份缺键按「无时间线」兼容。 */
    val billingCycleTimelineRaw: String? = null,
    /**
     * 第 134 批 P0：账户显式图标关联。v12 及更早备份缺键按 null（按名自动推断）兼容，
     * 这正是使用者实测「关联预制图标，备份恢复后关系丢失」的根因。
     * `preset:<key>` 随 APK 内置资源生效；`custom:<uuid>` 需配合可选图标包，
     * 文件缺失时恢复流程 MUST 降级为 null（见 BackupFolderIo）。
     */
    val iconRef: String? = null,
    /** 第 169 批：期初余额起算日；旧备份缺键按 null 兼容。 */
    val initialBalanceDate: Int? = null,
    /** 第 186 批：中行流水对方卡号尾 4（可逗号分隔多个）；旧备份缺键按 null 兼容。 */
    val settlementTail4: String? = null,
    /** 第 189 批：投资行识别词；旧备份缺键按 null（不按词命中）兼容。 */
    val investmentMatchWords: String? = null,
    /** 第 201 批：投资账户品种；v16 及更早备份缺键按 null（证券兜底）兼容。 */
    val investmentKind: String? = null
)

@Serializable
data class BackupCategory(
    val id: Long, val name: String, val type: String,
    val parentId: Long? = null, val level: Int = 0,
    val iconName: String = "", val colorHex: String = "#888888",
    val sortOrder: Int = 0, val isArchived: Boolean = false,
    /** 第 34 批：启用态，带默认值兼容旧备份。 */
    val enabled: Boolean = true
)

@Serializable
data class BackupRecord(
    val id: Long, val type: String, val amountCents: Long,
    val categoryId: Long? = null, val rootCategoryId: Long? = null,
    val fromAccountId: Long? = null, val toAccountId: Long? = null,
    val timestamp: Long, val localDate: Int, val yearMonth: Int,
    val note: String = "", val excludeFromStats: Boolean = false,
    val currencyCode: String = "HKD",
    /** 阶段 7：收款方，带默认值让旧备份仍可解析。 */
    val counterparty: String = "",
    /** 第 23 批：导入来源标记，带默认值让旧备份仍可解析。 */
    val importSource: String? = null,
    val sourceId: String? = null,
    /** 第 43 批：带默认值，旧备份缺键解析为空串，不破坏兼容。 */
    val description: String = "",
    /** 第 67 批：附加金额；带默认值让旧备份仍可解析。 */
    val discountCents: Long? = null,
    val feeCents: Long? = null,
    /** 第 75 批：标签名列表；旧备份缺键解析为空列表。 */
    val tagNames: List<String> = emptyList(),
    /** 第 149 批：本金回收四列，带默认值让旧备份缺键解析为 null。 */
    val costCents: Long? = null,
    val costCategoryId: Long? = null,
    val costRootCategoryId: Long? = null,
    /** 第 134 批 P0：回收站原删除时间；v12 及更早备份缺键按「恢复时刻」兼容。 */
    val deletedAt: Long? = null,
    /** 第 186 批：投资本金快照；旧备份缺键按 null 兼容（gain = 0）。 */
    val principalCents: Long? = null
)

/** 第 75 批：标签定义随加密备份往返。 */
@Serializable
data class BackupTag(
    val id: Long,
    val name: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = 0L
)

@Serializable
data class BackupAdjustment(
    val id: Long, val accountId: Long, val deltaCents: Long,
    val memo: String = "", val source: String = "TAIL_DIFFERENCE",
    val createdAt: Long = 0L, val isRevoked: Boolean = false,
    /** 第 132 批：校准前锚点快照；v11 及更早备份缺键按「无快照」兼容。 */
    val anchorBeforeAt: Long? = null,
    val anchorBeforeBalanceCents: Long? = null,
    val hasAnchorSnapshot: Boolean = false
)

/** 第 34 批：商户别名归一规则，恢复时随备份一起重建。 */
@Serializable
data class BackupAlias(val pattern: String, val shortName: String)

/** 第 36 批：规则定义随备份走，默认空列表兼容旧备份。 */
@Serializable
data class BackupRuleGroup(
    val id: Long, val name: String, val enabled: Boolean = true,
    val sortOrder: Int = 0, val definitions: List<BackupRule> = emptyList()
)

@Serializable
data class BackupRule(
    val id: Long, val groupId: Long, val sortOrder: Int = 0,
    val definitionJson: String = ""
)

/**
 * 第 103 批：信用卡分期对账计划随加密备份往返。
 * 全部字段带默认值，v1~v5 旧备份缺键时解析为空列表，不破坏兼容。
 * 计划只影响资产页「本期对账」只读显示，不写流水、不进余额 / 统计。
 */
@Serializable
data class BackupInstallmentPlan(
    val id: String = "",
    val recordId: Long = 0L,
    val accountId: Long = 0L,
    val amountCents: Long = 0L,
    val perPeriodCents: Long = 0L,
    val totalPeriods: Int = 0,
    val firstYearMonth: Int = 0,
    val currencyCode: String = "HKD",
    /** 3B：本笔金额与「每期×期数」的差额，作手续费 / 尾差显式留存。 */
    val feeOrTailCents: Long = 0L,
    /** 第 104 批：每月账单日 1~28；v6 备份缺键按 1 兼容（当月 1 日出账）。 */
    val billingDayOfMonth: Int = 1,
    val settled: Boolean = false,
    val createdAt: Long = 0L
)

@Serializable
data class BackupPayload(
    val accounts: List<BackupAccount> = emptyList(),
    val categories: List<BackupCategory> = emptyList(),
    val records: List<BackupRecord> = emptyList(),
    val balanceAdjustments: List<BackupAdjustment> = emptyList(),
    val trash: List<BackupRecord> = emptyList(),
    // 阶段 6a 新增。默认空列表是 v1 备份兼容的关键：
    // kotlinx.serialization 的 ignoreUnknownKeys + 默认值会把缺失键补成空列表。
    val templates: List<BackupTemplate> = emptyList(),
    val recurringRules: List<BackupRecurringRule> = emptyList(),
    val budgets: List<BackupBudget> = emptyList(),
    /** 第 34 批：默认空列表，旧备份缺失该键时解析成空，不会破坏兼容。 */
    val counterpartyAliases: List<BackupAlias> = emptyList(),
    /** 第 36 批：旧备份缺此键时解析为空列表，规则不会凭空出现。 */
    val ruleGroups: List<BackupRuleGroup> = emptyList(),
    /** 第 75 批：标签定义；旧备份缺键按空列表兼容。 */
    val tags: List<BackupTag> = emptyList(),
    /** 第 103 批：分期计划；旧备份缺键按空列表兼容。 */
    val installmentPlans: List<BackupInstallmentPlan> = emptyList(),
    /** 第 105 批 2C：回收站里流水配套的分期计划；v7 及更早备份缺键按空列表兼容。 */
    val installmentTrashPlans: List<BackupInstallmentPlan> = emptyList(),
    /** 第 134 批：用户配置类偏好；v12 及更早备份缺键按 null（不改本机现状）兼容。 */
    val preferences: BackupPreferences? = null,
    /** 第 134 批：虚拟账本定义；v12 及更早备份缺键按 null 兼容。 */
    val virtualBooks: BackupVirtualBooks? = null,
    /** 第 198 批：统一关联层；旧备份缺键按空列表兼容（由旧 5 列转换器补齐）。 */
    val linkGroups: List<BackupLinkGroup> = emptyList(),
    val linkMembers: List<BackupLinkMember> = emptyList(),
    /** 第 199 批：投资分析层两段；v15 及更早备份缺键按空列表兼容。 */
    val knotPoints: List<BackupKnotPoint> = emptyList(),
    val securities: List<BackupSecurityAnalysis> = emptyList()
)

/**
 * 第 198 批：统一关联层随加密备份往返（缺键按空列表兼容旧备份）。
 * [groupKey] 稳定键、不依赖自增 id；[recordId] 在导入后由 DTO 的 id 直接还原。
 */
@Serializable
data class BackupLinkGroup(
    val id: Long,
    val groupKey: String,
    val kind: String,
    val status: String = "OPEN",
    val createdAt: Long = 0L
)

@Serializable
data class BackupLinkMember(
    val groupId: Long,
    val recordId: Long,
    val role: String,
    val sortOrder: Int = 0
)

/**
 * 第 199 批：打结点随加密备份往返（缺键按空列表兼容旧备份）。
 * 独立分析表，MUST NOT 参与余额 / 统计 / 流水重算。
 */
@Serializable
data class BackupKnotPoint(
    val id: Long,
    val accountId: Long,
    val knotAt: Long,
    val remainingCents: Long,
    val note: String = "",
    val createdAt: Long = 0L
)

/** 第 199 批：单股票分析随加密备份往返；市值与估值日一并带走。 */
@Serializable
data class BackupSecurityAnalysis(
    val id: Long,
    val accountId: Long,
    val name: String = "",
    val buyAt: Long = 0L,
    val sellAt: Long? = null,
    val buyAmountCents: Long = 0L,
    val clearAmountCents: Long? = null,
    val feeCents: Long = 0L,
    val markValueCents: Long? = null,
    val markAt: Long? = null,
    val note: String = "",
    val createdAt: Long = 0L
)

/** 顶层信封。BackupEnvelope 的四项头部字段一个字不改。 */
@Serializable
data class BackupFile(
    val envelope: BackupEnvelope,
    val payload: BackupPayload
)

/** 纯 JVM 快照，供 BackupExporter.encode 与单测使用。 */
data class LedgerSnapshot(
    val accounts: List<BackupAccount>,
    val categories: List<BackupCategory>,
    val records: List<BackupRecord>,
    val balanceAdjustments: List<BackupAdjustment>,
    val trash: List<BackupRecord> = emptyList(),
    val templates: List<BackupTemplate> = emptyList(),
    val recurringRules: List<BackupRecurringRule> = emptyList(),
    val budgets: List<BackupBudget> = emptyList(),
    val counterpartyAliases: List<BackupAlias> = emptyList(),
    val ruleGroups: List<BackupRuleGroup> = emptyList(),
    /** 第 75 批：标签定义；缺键按空列表兼容。 */
    val tags: List<BackupTag> = emptyList(),
    /** 第 103 批：分期计划；缺键按空列表兼容。 */
    val installmentPlans: List<BackupInstallmentPlan> = emptyList(),
    /** 第 105 批 2C：回收站配套分期计划，随 trash 一起往返。 */
    val installmentTrashPlans: List<BackupInstallmentPlan> = emptyList(),
    /** 第 134 批：导出时采集，写进 payload；纯 JVM 单测缺值按 null。 */
    val preferences: BackupPreferences? = null,
    val virtualBooks: BackupVirtualBooks? = null,
    /** 第 198 批：导出时采集关联层，写进 payload；纯 JVM 单测缺值按空列表。 */
    val linkGroups: List<BackupLinkGroup> = emptyList(),
    val linkMembers: List<BackupLinkMember> = emptyList(),
    /** 第 199 批：导出时采集分析层两段；纯 JVM 单测缺值按空列表。 */
    val knotPoints: List<BackupKnotPoint> = emptyList(),
    val securities: List<BackupSecurityAnalysis> = emptyList(),
    val exportedAtEpochMilli: Long = 0L,
    val currencyCode: String = "HKD",
    val schemaVersion: Int = BackupSchema.CURRENT
)
