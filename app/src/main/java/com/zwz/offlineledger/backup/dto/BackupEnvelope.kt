package com.zwz.offlineledger.backup.dto

import kotlinx.serialization.Serializable

/**
 * 备份格式版本。
 * CURRENT 随结构变化递增；MIN_SUPPORTED 表示仍能导入的最旧版本。
 */
object BackupSchema {
    // 阶段 6a 升 2；阶段 6b 升 3；阶段 6c-1 BackupRecord 增加
    // currencyCode，故 CURRENT 升 4。MIN_SUPPORTED 一路保持 1：
    // v1/v2/v3 备份缺键时靠默认值解析成空列表 / null / HKD。
    // 第 43 批：BackupRecord 增加 description（带默认值），CURRENT 升 5；
    // MIN_SUPPORTED 仍为 1，旧备份缺 description 键按空串解析。
    // 第 103 批：BackupPayload 增加 installmentPlans（带默认空列表），CURRENT 升 6；
    // MIN_SUPPORTED 仍为 1，旧备份缺该键解析为空列表，分期对账行不显示。
    // 第 104 批：BackupInstallmentPlan 增加 billingDayOfMonth（默认 1），CURRENT 升 7；
    // MIN_SUPPORTED 仍为 1，v6 备份缺该键按 1 兼容。
    // 第 105 批：BackupPayload 增加 installmentTrashPlans（回收站配套分期计划），
    // CURRENT 升 8；MIN_SUPPORTED 仍为 1，v7 及更早备份缺键按空列表兼容。
    // 第 113 批：BackupAccount 增加账单周期 5 个带默认值字段，CURRENT 升 9；
    // MIN_SUPPORTED 仍为 1，v8 及更早备份缺键按「未开启账单周期」兼容。
    // 第 116 批：BackupAccount 增加 billingCutoffHour（默认 null），CURRENT 升 10；
    // MIN_SUPPORTED 仍为 1，v9 及更早备份缺键按「不启用日切」兼容。
    // 第 117 批：BackupAccount 增加 billingCycleTimelineRaw（默认 null），CURRENT 升 11；
    // MIN_SUPPORTED 仍为 1，v10 及更早备份缺键按「无时间线」兼容。
    // 第 132 批：BackupAdjustment 增加锚点快照 3 项（全部带默认值），CURRENT 升 12；
    // MIN_SUPPORTED 仍为 1，v11 及更早备份缺键按「无快照」兼容（撤销时不动锚点）。
    // 第 134 批：BackupAccount.iconRef / BackupRecord.deletedAt /
    // BackupPreferences / BackupVirtualBooks（全部带默认值），CURRENT 升 13；
    // MIN_SUPPORTED 仍为 1，v12 及更早备份缺键按「无关联 / 恢复时刻 / 不改本机偏好」兼容。
    // 注意：这是备份格式版本，与 Room AppDatabase.version = 13 互相独立，同号纯属巧合。
    // 自定义账户图标 PNG 不进本 DTO，走同目录可选的明文 .icons.zip 伴随包。
    // 第 186 批：BackupAccount.settlementTail4 / BackupRecord.principalCents（均带默认值），
    // CURRENT 升 14；MIN_SUPPORTED 仍为 1，v13 及更早备份缺键按 null 兼容（gain=0）。
    // 第 198 批：主表 5 个关联列收编成 linkGroups / linkMembers，CURRENT 升 15；
    // MIN_SUPPORTED 仍为 1，v14 及更早备份缺键按空列表兼容，
    // 旧 5 列由 FullCsvPlanner / 加密备份转换器补齐成组与成员。
    // 版本守卫：旧版读 v15 备份会得到「备份版本高于当前应用」可读提示。
    // 第 199 批：投资分析层两段（knotPoints / securities），CURRENT 升 16；
    // MIN_SUPPORTED 仍为 1，v15 及更早备份缺键按空列表兼容。
    // 第 201 批：BackupAccount 增 investmentKind（带默认值），CURRENT 升 17；
    // v16 及更早备份缺键按 null 兼容（账户详情按证券兜底，可在编辑页改）。
    const val CURRENT: Int = 17
    const val MIN_SUPPORTED: Int = 1
}

/**
 * 备份信封头部。
 *
 * 这四项的字段名与含义一旦定下不再变更：阶段 1 往 payload 里加
 * BackupAccount / BackupRecord 等数据 DTO 时，旧备份仍能被解析。
 * 本类与 Room Entity 分离，Entity 加字段不破坏备份格式。
 */
@Serializable
data class BackupEnvelope(
    val schemaVersion: Int = BackupSchema.CURRENT,
    val exportedAtEpochMilli: Long,
    val currencyCode: String,
    val counts: BackupCounts = BackupCounts()
)

@Serializable
data class BackupCounts(
    val accounts: Int = 0,
    val categories: Int = 0,
    val records: Int = 0,
    val balanceAdjustments: Int = 0,
    val templates: Int = 0,
    val recurringRules: Int = 0,
    val budgets: Int = 0,
    /** 第 103 批：分期计划条数；旧备份缺键为 0。 */
    val installmentPlans: Int = 0,
    val installmentTrashPlans: Int = 0
)
