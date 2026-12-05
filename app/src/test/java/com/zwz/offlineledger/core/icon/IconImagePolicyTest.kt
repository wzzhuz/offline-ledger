package com.zwz.offlineledger.core.icon

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** 第 152 批：格式 / EXIF / 纯色背景 / 去白边 的纯 JVM 契约。 */
class IconImagePolicyTest {

    private fun argb(a: Int, r: Int, g: Int, b: Int) =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun detectFormatCoversThreeFormats() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0)
        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val webp = ("RIFF" + "\u0000\u0000\u0000\u0000" + "WEBP").toByteArray()
        assertEquals(IconFormat.PNG, IconImagePolicy.detectFormat(png))
        assertEquals(IconFormat.JPEG, IconImagePolicy.detectFormat(jpg))
        assertEquals(IconFormat.WEBP, IconImagePolicy.detectFormat(webp))
        assertEquals(IconFormat.UNSUPPORTED, IconImagePolicy.detectFormat(ByteArray(16)))
        assertEquals(IconFormat.UNSUPPORTED, IconImagePolicy.detectFormat(ByteArray(2)))
    }

    /** 手构造最小 JPEG APP1 + Exif + TIFF IFD0，orientation=6。 */
    @Test
    fun exifOrientationReadsIfd0Tag0112() {
        val tiff = mutableListOf<Int>()
        tiff += listOf(0x49, 0x49, 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00) // II, 42, ifd0 @8
        tiff += listOf(0x01, 0x00)                                       // 1 entry
        tiff += listOf(0x12, 0x01, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00) // tag/type/count
        tiff += listOf(0x06, 0x00, 0x00, 0x00)                          // value 6
        tiff += List(4) { 0 }                                            // next IFD
        val exif = listOf(0x45, 0x78, 0x69, 0x66, 0x00, 0x00) + tiff
        val segLen = exif.size + 2
        val jpeg = mutableListOf(0xFF, 0xD8, 0xFF, 0xE1,
            (segLen ushr 8) and 0xFF, segLen and 0xFF) + exif + listOf(0xFF, 0xD9)
        val bytes = ByteArray(jpeg.size) { jpeg[it].toByte() }
        assertEquals(6, IconImagePolicy.exifOrientation(bytes))
        // 无 APP1 / 截断 / PNG 一律 1，MUST NOT 崩
        assertEquals(1, IconImagePolicy.exifOrientation(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())))
        assertEquals(1, IconImagePolicy.exifOrientation(bytes.copyOf(12)))
        assertEquals(1, IconImagePolicy.exifOrientation(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
    }

    @Test
    fun countTransparentSeparatesTwoPaths() {
        val opaque = IntArray(16) { argb(255, 250, 250, 250) }
        assertEquals(0, IconImagePolicy.countTransparent(opaque))
        val withAlpha = opaque.copyOf(); withAlpha[0] = 0
        assertEquals(1, IconImagePolicy.countTransparent(withAlpha))
    }

    @Test
    fun estimateSolidBackgroundAcceptsJpegNoiseAndRejectsGradient() {
        val n = 40
        // 纯白底（带 ±10 压缩噪声）+ 中心红圆：四边仍是白
        val px = IntArray(n * n) { i ->
            val x = i % n; val y = i / n
            if ((x - 20) * (x - 20) + (y - 20) * (y - 20) < 36) argb(255, 220, 20, 20)
            else argb(255, 245 + (i % 11), 250, 250)
        }
        val bg = IconImagePolicy.estimateSolidBackground(px, n, n)
        assertTrue("纯色底 MUST 被识别，实际 $bg", bg != null)
        val br = (bg!! ushr 16) and 0xFF
        val bgc = (bg ushr 8) and 0xFF
        assertTrue("背景应接近白", br > 230 && bgc > 230)

        // 四边四色渐变 → 复杂背景，MUST 返回 null
        val grad = IntArray(n * n) { i ->
            val x = i % n; val y = i / n
            argb(255, (x * 255 / n), (y * 255 / n), 128)
        }
        assertNull(IconImagePolicy.estimateSolidBackground(grad, n, n))
    }

    @Test
    fun removeSolidBackgroundClearsEdgeAndKeepsInput() {
        val n = 20
        val white = argb(255, 255, 255, 255)
        val red = argb(255, 220, 20, 20)
        // 抗锯齿边缘像素：50% 红 + 50% 白
        val half = argb(255, ((220 + 255) / 2), ((20 + 255) / 2).roundToInt(), ((20 + 255) / 2).roundToInt())
        val px = IntArray(n * n) { i ->
            val x = i % n; val y = i / n
            if (x in 8..11 && y in 8..11) red
            else if ((x == 7 || x == 12 || y == 7 || y == 12) && x in 7..12 && y in 7..12) half
            else white
        }
        val before = px.copyOf()
        val out = IconImagePolicy.removeSolidBackground(px, n, n, white)
        assertNotSame("MUST 返回新数组", px, out)
        assertArrayEquals("MUST NOT 原地改入参", before, px)
        assertEquals(0, out[0])                       // 纯白背景 → 全透明
        assertEquals(255, (out[9 * n + 9] ushr 24) and 0xFF)  // 红圆中心 → 不透明
        val edge = out[9 * n + 7]                    // 边缘半混合像素
        val ea = (edge ushr 24) and 0xFF
        val er = (edge ushr 16) and 0xFF
        val eb = edge and 0xFF
        assertTrue("边缘 MUST 是半透明", ea in 60..200)
        assertTrue("反混合后 MUST NOT 留白晕（R 高、B 低），实际 R=$er B=$eb", er > 150 && eb < 120)
        assertTrue(IconImagePolicy.countTransparent(out) > 0)
    }
}
