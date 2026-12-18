package com.zwz.offlineledger.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.zwz.offlineledger.core.currency.LedgerCurrency
import com.zwz.offlineledger.engine.Reconciliation
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * 偏好走 SharedPreferences：不进 Room、不进备份 DTO、不触发 Migration。
 * 换设备后重新设置即可，避免为一个布尔值把设置项混进账本。
 */
class LedgerPrefs(context: Context) {

    private val sp: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 尾差阈值，单位分。UI / ViewModel / Repository 三层 MUST 读同一个值。 */
    var reconcileThresholdCents: Long
        get() = sp.getLong(KEY_THRESHOLD, Reconciliation.TAIL_DIFFERENCE_THRESHOLD_CENTS)
            .coerceIn(0L, MAX_THRESHOLD_CENTS)
        set(value) = sp.edit()
            .putLong(KEY_THRESHOLD, value.coerceIn(0L, MAX_THRESHOLD_CENTS)).apply()

    var reverseColors: Boolean
        get() = sp.getBoolean(KEY_REVERSE_COLORS, false)
        set(value) = sp.edit().putBoolean(KEY_REVERSE_COLORS, value).apply()

    var flagSecureEnabled: Boolean
        get() = sp.getBoolean(KEY_FLAG_SECURE, false)
        set(value) = sp.edit().putBoolean(KEY_FLAG_SECURE, value).apply()

    var appLockEnabled: Boolean
        get() = sp.getBoolean(KEY_APP_LOCK, false)
        set(value) = sp.edit().putBoolean(KEY_APP_LOCK, value).apply()

    /** 阶段 7：默认币种，只影响之后新建的账户，不自动改已有数据。 */
    var defaultCurrency: String
        get() = sp.getString(KEY_DEFAULT_CURRENCY, null) ?: LedgerCurrency.DEFAULT
        set(value) = sp.edit().putString(KEY_DEFAULT_CURRENCY, value).apply()

    /** 第 13 批：隐藏金额。只遮显示，不进 Room / 备份 DTO / 不触发 Migration。 */
    /** 第 143 批：导出时是否带自定义图标，默认开；不进加密备份偏好白名单。 */
    var includeIconsInExport: Boolean
        get() = sp.getBoolean(KEY_INCLUDE_ICONS, true)
        set(value) = sp.edit().putBoolean(KEY_INCLUDE_ICONS, value).apply()

    var hideAmounts: Boolean
        get() = sp.getBoolean(KEY_HIDE_AMOUNTS, false)
        set(value) = sp.edit().putBoolean(KEY_HIDE_AMOUNTS, value).apply()

    /**
     * 第 175 批：长按候选「不再推荐」的收款方名字集合。
     * 只存 SharedPreferences，不进 Room / 备份 DTO / CSV / Migration；
     * 换设备不迁移，重新设置即可。getStringSet 返回值 MUST copy 后再写回，
     * MUST NOT 直接修改 SharedPreferences 返回的 Set 实例。
     */
    var hiddenCounterparties: Set<String>
        get() = sp.getStringSet(KEY_HIDDEN_COUNTERPARTIES, null)?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet(
            KEY_HIDDEN_COUNTERPARTIES,
            value.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        ).apply()

    /** 第 6 批：默认账户，记一笔与模板填充的账户兜底；0 = 未设置。只存 id，不进备份。 */
    var defaultAccountId: Long
        get() = sp.getLong(KEY_DEFAULT_ACCOUNT_ID, 0L)
        set(value) = sp.edit().putLong(KEY_DEFAULT_ACCOUNT_ID, value).apply()

    /**
     * 第 83 批：账户选择器布局（"global" 全局排序 / "grouped" 按类型分组）。
     * 使用者第 3 项拍板 B：跨启动持久化。沿用 SharedPreferences 口径，
     * 不进 Room / 不进备份 DTO / 不触发 Migration，换设备回退默认全局视图。
     */
    /**
     * 第 87 批：自动记账规则覆盖层 / 自动开关 / 结果摘要留痕。
     * 只存人读规则与摘要，MUST NOT 存账单原文；clear/卸载后回默认基线。
     */
    var textIntakeRulePatch: String
        get() = sp.getString(KEY_TEXT_INTAKE_RULE_PATCH, null) ?: ""
        set(value) = sp.edit().putString(KEY_TEXT_INTAKE_RULE_PATCH, value).apply()

    /** 第 107 批：结构化「文本分类」规则表，与手写 patch 分开存，避免互相漂移。 */
    var textIntakeTextCategoryRules: String
        get() = sp.getString(KEY_TEXT_INTAKE_TEXT_CATEGORY_RULES, null) ?: ""
        set(value) = sp.edit().putString(KEY_TEXT_INTAKE_TEXT_CATEGORY_RULES, value).apply()

var textIntakeAutoCommitEnabled: Boolean
        get() = sp.getBoolean(KEY_TEXT_INTAKE_AUTO_COMMIT, true)
        set(value) = sp.edit().putBoolean(KEY_TEXT_INTAKE_AUTO_COMMIT, value).apply()

    var textIntakeLog: String
        get() = sp.getString(KEY_TEXT_INTAKE_LOG, null) ?: ""
        set(value) = sp.edit().putString(KEY_TEXT_INTAKE_LOG, value).apply()

    var accountPickerLayout: String
        get() = sp.getString(KEY_ACCOUNT_PICKER_LAYOUT, null)
            ?.takeIf { it == "global" || it == "grouped" } ?: "global"
        set(value) = sp.edit()
            .putString(KEY_ACCOUNT_PICKER_LAYOUT, value).apply()

    /**
     * 第 103 批：信用卡分期计划原始串（InstallmentCodec 控制字符分隔）。
     * 存 SharedPreferences，但**随加密备份往返**：导出写入 BackupPayload，
     * 恢复时整体写回。卸载重装后恢复备份即无需重新录入分期信息。
     */
    var installmentPlansRaw: String
        get() = sp.getString(KEY_INSTALLMENT_PLANS, null) ?: ""
        set(value) = sp.edit().putString(KEY_INSTALLMENT_PLANS, value).apply()

    /**
     * 第 105 批 2C：已删除流水对应的分期计划，随回收站生命周期搬移。
     * 删除流水 → 计划从 installmentPlansRaw 移到这里；恢复 → 搬回；
     * 彻底清除回收站条目 / 清空回收站 → 一并清掉。
     * 与 installmentPlansRaw 一样随加密备份往返，重装恢复后从回收站恢复流水
     * MUST NOT 要求重新录入分期信息。
     */
    var installmentTrashRaw: String
        get() = sp.getString(KEY_INSTALLMENT_TRASH_PLANS, null) ?: ""
        set(value) = sp.edit().putString(KEY_INSTALLMENT_TRASH_PLANS, value).apply()

    fun hasPin(): Boolean = sp.getString(KEY_PIN_HASH, null)?.isNotBlank() == true

    /**
     * 加盐 SHA-256。防的是「明文存 PIN」与彩虹表，
     * 不是对抗有物理接触的攻击者——应用锁只是防瞥视，不等价设备级强认证。
     */
    fun setPin(pin: String) {
        require(pin.length in 4..12 && pin.all { it.isDigit() }) { "PIN 需为 4–12 位数字" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp.edit()
            .putString(KEY_PIN_SALT, salt.toHex())
            .putString(KEY_PIN_HASH, hash(salt.toHex() + ":" + pin))
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val salt = sp.getString(KEY_PIN_SALT, null) ?: return false
        val stored = sp.getString(KEY_PIN_HASH, null) ?: return false
        val candidate = hash(salt + ":" + pin)
        return constantTimeEquals(stored, candidate)
    }

    fun clearPin() {
        sp.edit().remove(KEY_PIN_SALT).remove(KEY_PIN_HASH).apply()
        appLockEnabled = false
    }

    private fun hash(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    companion object {
        private const val PREFS_NAME = "offline_ledger_prefs"
        private const val KEY_THRESHOLD = "reconcile_threshold_cents"
        private const val KEY_REVERSE_COLORS = "reverse_colors"
        private const val KEY_FLAG_SECURE = "flag_secure"
        private const val KEY_APP_LOCK = "app_lock_enabled"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_DEFAULT_CURRENCY = "default_currency"
        private const val KEY_DEFAULT_ACCOUNT_ID = "default_account_id"
        private const val KEY_HIDE_AMOUNTS = "hide_amounts"
        private const val KEY_INCLUDE_ICONS = "include_icons_in_export"
        private const val KEY_ACCOUNT_PICKER_LAYOUT = "account_picker_layout"
        private const val KEY_HIDDEN_COUNTERPARTIES = "hidden_counterparties"
    private const val KEY_TEXT_INTAKE_RULE_PATCH = "text_intake_rule_patch"
    private const val KEY_TEXT_INTAKE_TEXT_CATEGORY_RULES = "text_intake_text_category_rules"
    private const val KEY_TEXT_INTAKE_AUTO_COMMIT = "text_intake_auto_commit"
    private const val KEY_TEXT_INTAKE_LOG = "text_intake_log"
        private const val KEY_INSTALLMENT_PLANS = "installment_plans"
    private const val KEY_INSTALLMENT_TRASH_PLANS = "installment_trash_plans"
        const val MAX_THRESHOLD_CENTS = 100_000L // 1000.00 元
    }
}
