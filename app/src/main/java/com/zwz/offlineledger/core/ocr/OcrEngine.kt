package com.zwz.offlineledger.core.ocr

/**
 * 第 154 批：截图 OCR 的可替换接口。
 * 接口层只认 ByteArray 与纯 Kotlin 数据类，SHALL NOT 依赖 Android /
 * ONNX Runtime / OpenCV 类型，便于纯 JVM 契约单测与后续换引擎。
 * boxes 本批只透传不消费，为后续「用坐标区分实付 / 优惠 / 退款标签」留口子。
 */
data class OcrLine(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class OcrResult(
    val text: String,
    val lines: List<OcrLine> = emptyList(),
)

interface OcrEngine {
    suspend fun recognize(imageBytes: ByteArray): OcrResult
    fun close()
}

/** 只到草稿：OCR 来源的自动落库护栏，纯 JVM 可测。 */
object OcrSourcePolicy {
    const val SOURCE_OCR = "ocr"

    fun isForcedManual(source: String): Boolean = source == SOURCE_OCR

    fun mayAutoCommit(
        source: String,
        forcedManual: Boolean,
        started: Boolean,
        rawBlank: Boolean,
        debug: Boolean,
        autoEnabled: Boolean,
    ): Boolean {
        if (forcedManual || isForcedManual(source)) return false
        if (started || rawBlank || debug || !autoEnabled) return false
        return true
    }

    fun friendlyError(t: Throwable): String {
        // 第 155 批：真因 MUST 完整带到 UI。上一版 take(60) 会把
        // 「dlopen failed: library "libc++_shared.so" not found」截断，
        // 用户只看到「识别不清」，无法定位。
        val reason = t.message.orEmpty().take(220)
        return "识别不清，请手填或换一张图。\n原因：" +
            reason.ifBlank { "本地识别未完成" }
    }
}
