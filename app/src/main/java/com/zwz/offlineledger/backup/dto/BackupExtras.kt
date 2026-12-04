package com.zwz.offlineledger.backup.dto

import kotlinx.serialization.Serializable

/**
 * 第 134 批 P0：随加密备份往返的**用户配置类**偏好白名单。
 *
 * 全部字段带默认值，v12 及更早备份缺整个对象时解析为 null（不改本机现状）。
 * 刻意排除：PIN hash / salt、应用锁、防截屏、自动记账诊断日志、
 * 自动快照记住的口令（Keystore 本机态），以及已单独备份的分期计划原始串。
 * 安全类偏好 MUST NOT 被一份旧备份覆盖本机设置。
 */
@Serializable
data class BackupPreferences(
    val reconcileThresholdCents: Long = 100L,
    val reverseColors: Boolean = false,
    val defaultCurrency: String = "HKD",
    /** 恢复后 MUST 校验账户是否仍存在，不存在则归零。 */
    val defaultAccountId: Long = 0L,
    val hideAmounts: Boolean = false,
    val textIntakeRulePatch: String = "",
    val textIntakeTextCategoryRules: String = "",
    val textIntakeAutoCommitEnabled: Boolean = true,
    val accountPickerLayout: String = "global"
)

/**
 * 第 134 批 P1：虚拟账本定义随备份往返。
 *
 * 显式翻转第 91 批「定义不进备份 DTO、换机需按原名重建」的书面结论。
 * 直接携带 VirtualBookCodec 的原始串，避免 DTO 与偏好模型两套真相。
 * v12 及更早备份缺键解析为 null（保持本机现状）。
 */
@Serializable
data class BackupVirtualBooks(
    val booksRaw: String = "",
    val excludeByDefault: Boolean = true
)

/** 导出时由调用方采集、写进 LedgerSnapshot 的非 Room 数据。 */
@Serializable
data class BackupExtras(
    val preferences: BackupPreferences? = null,
    val virtualBooks: BackupVirtualBooks? = null
)

/** importBackup 的返回值：把「需要 Context 才能写回」的虚拟账本交给调用方。 */
data class BackupRestoreOutcome(
    val extras: BackupExtras = BackupExtras()
)
