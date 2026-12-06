package com.zwz.offlineledger.core.ocr

import android.content.Context
import com.paddle.ocr.EngineConfig
import com.paddle.ocr.PaddleOCR
import com.paddle.ocr.PaddleOCRConfig

/**
 * 第 154 批：唯一含 native 调用的 OcrEngine 实现。
 * 前后处理 / CTC 解码 / 检测框复用 PaddleOCR 官方 ppocr-android SDK
 * （Apache-2.0，源码 vendor 在 com.paddle.ocr），本类只做适配与资源释放。
 */
class PpOcrV6TinyEngine(private val context: Context) : OcrEngine {

    private var delegate: PaddleOCR? = null

    private suspend fun engine(): PaddleOCR {
        delegate?.let { return it }
        // 第 155 批：MUST NOT 再用官方 OpenCVUtils.init()，它会把
        // UnsatisfiedLinkError 吞成无原因的 false。改用带 cause 的显式加载。
        OcrNativeLoader.ensure()?.let { reason ->
            throw IllegalStateException(reason)
        }
        val created = PaddleOCR.create(
            context = context,
            config = PaddleOCRConfig(recBatchSize = 1),
            engineConfig = EngineConfig(numThreads = 2),
            detModelAssetPath = DET_ASSET,
            recModelAssetPath = REC_ASSET,
            recConfigAssetPath = REC_CONFIG_ASSET,
        )
        delegate = created
        return created
    }

    override suspend fun recognize(imageBytes: ByteArray): OcrResult {
        val run = engine().recognize(imageBytes)
        val lines = run.results.map { result ->
            val xs = result.box.points.map { it.x }
            val ys = result.box.points.map { it.y }
            OcrLine(
                text = result.text,
                left = xs.minOrNull() ?: 0f,
                top = ys.minOrNull() ?: 0f,
                right = xs.maxOrNull() ?: 0f,
                bottom = ys.maxOrNull() ?: 0f,
            )
        }
        return OcrResult(
            text = run.results.joinToString("\n") { it.text },
            lines = lines,
        )
    }

    override fun close() {
        delegate = null
    }

    companion object {
        const val DET_ASSET = "models/det/inference.onnx"
        const val REC_ASSET = "models/rec/inference.onnx"
        const val REC_CONFIG_ASSET = "models/rec/inference.yml"
    }
}
