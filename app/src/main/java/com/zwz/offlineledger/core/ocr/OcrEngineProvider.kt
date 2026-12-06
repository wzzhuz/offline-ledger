package com.zwz.offlineledger.core.ocr

import android.content.Context

/**
 * 第 156 批：截图 OCR 在主线的**唯一启用切换点**。
 *
 * main 分支保留接口 / 护栏 / 分享入口 / 输入读取，但不打包任何 OCR 运行库
 * 与实现；完整实现已存到分支 `archive/screenshot-ocr-full`。
 *
 * 启用时不需要改 Activity / Manifest / 解析规则，只需：
 *   1. 从存档分支恢复 `app/src/main/java/com/paddle/ocr/` 与
 *      `core/ocr/PpOcrV6TinyEngine.kt`、`core/ocr/OcrNativeLoader.kt`；
 *   2. 在 app/build.gradle.kts 加回 3 个依赖（见 docs/OCR封存与启用.md）；
 *   3. 双 workflow 重新挂模型下载步骤。
 * 反射按类名查找实现，找不到即表示「当前封存」，MUST NOT 抛异常。
 */
object OcrEngineProvider {

    const val IMPL_CLASS = "com.zwz.offlineledger.core.ocr.PpOcrV6TinyEngine"

    const val SEALED_MESSAGE =
        "截图识别能力已封存：当前版本未打包 OCR 运行库。文本分享 / 剪贴板记账不受影响；" +
            "如需启用，按「数据与备份 → 关于 → 截图识别」说明加回依赖即可。"

    /** @return null = 主线封存（实现未打进包），非 null = 已启用。 */
    fun create(context: Context): OcrEngine? = try {
        Class.forName(IMPL_CLASS)
            .getConstructor(Context::class.java)
            .newInstance(context) as? OcrEngine
    } catch (_: Throwable) {
        null
    }
}
