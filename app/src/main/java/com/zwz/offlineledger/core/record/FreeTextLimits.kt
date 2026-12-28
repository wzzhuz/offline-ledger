package com.zwz.offlineledger.core.record

/**
 * 第 200 批：备注 / 描述的长度上限、截断、计数与到限判定的**单一真相**。
 *
 * 纯 JVM、零依赖：UI 的 supportingText 与 [com.zwz.offlineledger.ui.record.RecordEditorViewModel]
 * 的 setter MUST 共用这里，不许另写 5000 / 200 字面量或第二套口径。
 * 计数按 String.length（UTF-16 单元）：中文 1、英文 1、emoji 2。
 *
 * 备注用来记详细信息故放宽到 5000；描述是明细主标题来源（一句话总结）故 200，
 * 两者拉开 25 倍以保住「详细信息放备注」的语义分层。
 */
object FreeTextLimits {

    const val NOTE_MAX = 5000
    const val DESCRIPTION_MAX = 200

    /** 超限按上限截断；不猜值、不补写、不改其它字符。 */
    fun clamp(text: String, max: Int): String = text.take(max)

    /** M3 常显计数：n/上限。 */
    fun counter(length: Int, max: Int): String = "$length/$max"

    /** 到上限（含超长历史文本）时计数文本转警示色。 */
    fun atLimit(length: Int, max: Int): Boolean = length >= max
}
