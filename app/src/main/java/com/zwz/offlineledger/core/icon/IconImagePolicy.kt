package com.zwz.offlineledger.core.icon

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 第 152 批：自定义账户图标导入的**纯 JVM** 图片策略。
 *
 * `AccountCustomIcons` 依赖 Bitmap / Canvas 跑不了 JVM 单测，把「格式识别、
 * EXIF 方向、背景判定、抠背景去白边」抽到这里，沿用 CostNet / SettlementNet
 * 的做法：可测逻辑不碰 Android。MUST NOT 引入任何 Android 类或 Gradle 依赖。
 *
 * 边界（使用者明确接受）：只抠**纯色 / 近纯色**背景；复杂背景 / 照片返回 null，
 * 由调用方明确拒绝，MUST NOT 静默产出脏图标。
 */
enum class IconFormat { PNG, JPEG, WEBP, UNSUPPORTED }

object IconImagePolicy {

    /** 单次读字节上限，避免把整图无上限读进内存。 */
    const val MAX_BYTES = 12 * 1024 * 1024

    /** 四边样本与背景均值的最大通道差容忍（容纳 JPG 压缩噪声）。 */
    const val EDGE_TOLERANCE = 24

    /** 一致性门槛：合格样本占比 ≥ 0.85 才认作纯色底。 */
    const val CONSISTENCY = 0.85

    /** 抠图 alpha 线性区间：差 ≤ T0 全透明，≥ T1 全不透明。 */
    private const val T0 = 18.0
    private const val T1 = 64.0

    private const val TAG_ORIENTATION = 0x0112

    private fun a(c: Int) = (c ushr 24) and 0xFF
    private fun r(c: Int) = (c ushr 16) and 0xFF
    private fun g(c: Int) = (c ushr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF
    private fun argb(aa: Int, rr: Int, gg: Int, bb: Int) =
        (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
    private fun clamp(v: Int) = min(255, max(0, v))
    private fun u8(x: ByteArray, i: Int) = x[i].toInt() and 0xFF

    /** magic bytes 显式识别三类，不靠扩展名 / MIME（相册常给错）。 */
    fun detectFormat(bytes: ByteArray): IconFormat {
        if (bytes.size >= 8 &&
            u8(bytes, 0) == 0x89 && u8(bytes, 1) == 0x50 &&
            u8(bytes, 2) == 0x4E && u8(bytes, 3) == 0x47 &&
            u8(bytes, 4) == 0x0D && u8(bytes, 5) == 0x0A &&
            u8(bytes, 6) == 0x1A && u8(bytes, 7) == 0x0A
        ) return IconFormat.PNG
        if (bytes.size >= 3 &&
            u8(bytes, 0) == 0xFF && u8(bytes, 1) == 0xD8 && u8(bytes, 2) == 0xFF
        ) return IconFormat.JPEG
        if (bytes.size >= 12 &&
            u8(bytes, 0) == 0x52 && u8(bytes, 1) == 0x49 &&
            u8(bytes, 2) == 0x46 && u8(bytes, 3) == 0x46 &&
            u8(bytes, 8) == 0x57 && u8(bytes, 9) == 0x45 &&
            u8(bytes, 10) == 0x42 && u8(bytes, 11) == 0x50
        ) return IconFormat.WEBP
        return IconFormat.UNSUPPORTED
    }

    /**
     * 最小 JPEG APP1 / Exif / TIFF IFD0 解析，只取 Orientation(tag 0x0112)。
     * 零依赖手写；任何异常 / 无 APP1 / 截断一律返回 1（不旋转），MUST NOT 崩。
     */
    fun exifOrientation(bytes: ByteArray): Int {
        if (detectFormat(bytes) != IconFormat.JPEG) return 1
        return runCatching {
            var off = 2
            while (off + 4 <= bytes.size) {
                if (u8(bytes, off) != 0xFF) { off++; continue }
                var m = off + 1
                while (m < bytes.size && u8(bytes, m) == 0xFF) m++
                if (m >= bytes.size) break
                val marker = u8(bytes, m)
                if (marker == 0xD9 || marker == 0xDA) break
                if (marker == 0x01 || marker in 0xD0..0xD7) { off = m + 1; continue }
                val len = (u8(bytes, m + 1) shl 8) or u8(bytes, m + 2)
                if (len < 2 || m + 1 + len > bytes.size) break
                if (marker == 0xE1) {
                    val seg = m + 3
                    val isExif = seg + 6 <= bytes.size &&
                        u8(bytes, seg) == 0x45 && u8(bytes, seg + 1) == 0x78 &&
                        u8(bytes, seg + 2) == 0x69 && u8(bytes, seg + 3) == 0x66 &&
                        u8(bytes, seg + 4) == 0x00 && u8(bytes, seg + 5) == 0x00
                    if (isExif) return@runCatching readOrientation(bytes, seg + 6)
                }
                off = m + 1 + len
            }
            1
        }.getOrDefault(1)
    }

    private fun readOrientation(x: ByteArray, tiff: Int): Int {
        if (tiff + 8 > x.size) return 1
        val little = u8(x, tiff) == 0x49 && u8(x, tiff + 1) == 0x49
        val big = u8(x, tiff) == 0x4D && u8(x, tiff + 1) == 0x4D
        if (!little && !big) return 1
        val i16 = { p: Int -> if (little) (u8(x, p) or (u8(x, p + 1) shl 8))
                    else ((u8(x, p) shl 8) or u8(x, p + 1)) }
        val i32 = { p: Int -> if (little)
                    (u8(x, p) or (u8(x, p + 1) shl 8) or (u8(x, p + 2) shl 16) or (u8(x, p + 3) shl 24))
                    else ((u8(x, p) shl 24) or (u8(x, p + 1) shl 16) or (u8(x, p + 2) shl 8) or u8(x, p + 3)) }
        if (i16(tiff + 2) != 0x2A) return 1
        val ifd = tiff + i32(tiff + 4)
        if (ifd < tiff || ifd + 2 > x.size) return 1
        val count = i16(ifd)
        if (count < 0 || count > 512) return 1
        for (i in 0 until count) {
            val e = ifd + 2 + i * 12
            if (e + 12 > x.size) break
            if (i16(e) == TAG_ORIENTATION && i16(e + 2) == 3 && i32(e + 4) == 1) {
                val v = i16(e + 8)
                return if (v in 1..8) v else 1
            }
        }
        return 1
    }

    /** 原「透明底」判据（alpha < 250），有任意透明像素即走原管道。 */
    fun countTransparent(px: IntArray): Int = px.count { a(it) < 250 }

    /**
     * 四边等距采样估背景色；一致性 ≥ 0.85 返回 ARGB 背景，否则 null（复杂背景）。
     * 采样含四角，最多每边 64 点，避免大图 O(n²) 扫描。
     */
    fun estimateSolidBackground(px: IntArray, w: Int, h: Int): Int? {
        if (w <= 0 || h <= 0 || px.size < w * h) return null
        val samples = ArrayList<Int>(256)
        val stepX = max(1, w / 64)
        val stepY = max(1, h / 64)
        var x = 0
        while (x < w) {
            samples.add(px[x])                 // 上边
            samples.add(px[(h - 1) * w + x])   // 下边
            x += stepX
        }
        var y = 0
        while (y < h) {
            samples.add(px[y * w])             // 左边
            samples.add(px[y * w + (w - 1)])   // 右边
            y += stepY
        }
        if (samples.isEmpty()) return null
        var sr = 0L; var sg = 0L; var sb = 0L
        for (c in samples) { sr += r(c); sg += g(c); sb += b(c) }
        val br = (sr / samples.size).toInt()
        val bgc = (sg / samples.size).toInt()
        val bb = (sb / samples.size).toInt()
        var ok = 0
        for (c in samples) {
            val d = max(abs(r(c) - br), max(abs(g(c) - bgc), abs(b(c) - bb)))
            if (d <= EDGE_TOLERANCE) ok++
        }
        return if (ok.toDouble() / samples.size >= CONSISTENCY) argb(255, br, bgc, bb) else null
    }

    /**
     * 线性 alpha 抠纯色底 + **颜色反混合**去白边：
     * 抗锯齿边缘像素是「前景 × 背景」混合，直接阈值化会留一圈浅色描边。
     * 返回新数组，MUST NOT 原地改入参（单测要断言入参不变）。
     */
    fun removeSolidBackground(px: IntArray, w: Int, h: Int, bg: Int): IntArray {
        val br = r(bg); val bgc = g(bg); val bb = b(bg)
        val diff = DoubleArray(px.size)
        var dmax = 0.0
        for (i in px.indices) {
            val c = px[i]
            val d = max(abs(r(c) - br), max(abs(g(c) - bgc), abs(b(c) - bb))).toDouble()
            diff[i] = d
            if (d > dmax) dmax = d
        }
        // 整图近似纯色（如白底白 logo）→ 全透明，由调用方「没识别出图形」拒绝。
        if (dmax < T1) return IntArray(px.size)
        val out = IntArray(px.size)
        for (i in px.indices) {
            val d = diff[i]
            if (d <= T0) { out[i] = 0; continue }       // JPG 压缩噪声
            // 抗锯齿像素 c = af*fg + (1-af)*bg，与背景差 d ≈ af * max|fg-bg|；
            // 用全图 dmax 归一化出 af，再颜色反混合还原纯前景色。
            val af = min(1.0, d / dmax)
            val aa = (255.0 * af).roundToInt()
            if (aa < 8) { out[i] = 0; continue }
            val aaf = aa / 255.0
            val c = px[i]
            val rr = clamp(((r(c) - (1.0 - aaf) * br) / aaf).roundToInt())
            val gg = clamp(((g(c) - (1.0 - aaf) * bgc) / aaf).roundToInt())
            val bl = clamp(((b(c) - (1.0 - aaf) * bb) / aaf).roundToInt())
            out[i] = argb(aa, rr, gg, bl)
        }
        return out
    }
}
