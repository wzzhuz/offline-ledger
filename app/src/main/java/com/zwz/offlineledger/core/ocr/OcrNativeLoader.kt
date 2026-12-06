package com.zwz.offlineledger.core.ocr

/**
 * 第 155 批（v0.2.132）：OpenCV native 库显式加载，替代官方 SDK 的
 * `OpenCVUtils.init()`。
 *
 * 官方实现只调一次 `System.loadLibrary("opencv_java4")`，且内部把
 * `UnsatisfiedLinkError` 吞成 Log.e + 返回 false；真机上表现为
 * 无原因的「OpenCV 本地库不可用」，无法定位。
 *
 * 这里按依赖顺序显式加载：`libc++_shared.so` 是 `libopencv_java4.so`
 * 的 DT_NEEDED，部分 ROM 不会自动从 nativeLibraryDir 解析，MUST 先加载。
 * 若 APK 没带它，不致命 —— 继续尝试 opencv_java4，让 linker 把
 * `dlopen failed: library "libc++_shared.so" not found` 原样报出来。
 *
 * 失败结果 MUST NOT 缓存，否则用户重试永远失败；成功才缓存。
 */
object OcrNativeLoader {

    private const val CXX_SHARED = "c++_shared"
    private const val OPENCV = "opencv_java4"

    @Volatile
    private var loaded = false

    /** @return null = 就绪；非 null = 带真实 cause 的失败原因。 */
    fun ensure(): String? {
        if (loaded) return null
        return synchronized(this) {
            if (loaded) return@synchronized null
            val reason = load()
            if (reason == null) loaded = true
            reason
        }
    }

    private fun load(): String? {
        // 可选依赖：缺了不致命，后续 opencv_java4 会给出精确 linker 原因。
        try {
            System.loadLibrary(CXX_SHARED)
        } catch (_: UnsatisfiedLinkError) {
            // 静默继续：不把「缺 c++_shared」伪装成最终结论。
        } catch (_: Throwable) {
            // 同上
        }
        return try {
            System.loadLibrary(OPENCV)
            null
        } catch (t: UnsatisfiedLinkError) {
            "加载 $OPENCV 失败：" + (t.message ?: t.javaClass.name)
        } catch (t: Throwable) {
            "加载 $OPENCV 异常：" + (t.message ?: t.javaClass.name)
        }
    }
}
