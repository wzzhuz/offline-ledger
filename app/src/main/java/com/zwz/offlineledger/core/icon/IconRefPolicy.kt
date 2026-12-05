package com.zwz.offlineledger.core.icon

/**
 * 第 153 批：自定义账户图标的**共享引用判定**（纯 JVM、零 Android 依赖）。
 *
 * `AccountEntity.iconRef` 存 `custom:<uuid>` 字符串，多个账户指向同一个 ref
 * 完全合法。但第 111 批的删除逻辑建立在「一图标只属于一账户」的旧假设上，
 * 换图标 / 删账户都无条件删文件 —— 共享后会让其他账户图标变空白。
 *
 * 把唯一会丢数据的判定抽到这里，沿用第 152 批 `IconImagePolicy` 的做法：
 * `AccountCustomIcons` 依赖 Context 跑不了 JVM 单测，策略 MUST 可机器验证。
 */
object IconRefPolicy {

    /**
     * `allIconRefs` 来自不带归档过滤的 `accountDao().all()`，
     * 已归档账户天然算引用（取消归档后图标仍应显示）。
     */
    fun isReferenced(ref: String, allIconRefs: List<String?>): Boolean =
        allIconRefs.any { it == ref }

    /** 只有「本机导入」且「再无任何账户引用」才允许删文件。 */
    fun shouldDelete(ref: String, allIconRefs: List<String?>): Boolean =
        ref.startsWith("custom:") && !isReferenced(ref, allIconRefs)
}
