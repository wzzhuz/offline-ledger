package com.zwz.offlineledger.backup

import com.zwz.offlineledger.backup.icons.IconPackCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IconPackCodecTest {

    private val header = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    private fun png(vararg tail: Int): ByteArray =
        header + tail.map { it.toByte() }.toByteArray()

    @Test
    fun `同名派生防 SAF 重名`() {
        assertEquals(
            "offline-ledger-backup.icons.zip",
            IconPackCodec.iconsNameFor("offline-ledger-backup.olbk")
        )
        assertEquals(
            "offline-ledger-backup (1).icons.zip",
            IconPackCodec.iconsNameFor("offline-ledger-backup (1).olbk")
        )
    }

    @Test
    fun `往返保留 uuid 与字节`() {
        val a = IconPackCodec.IconEntry("abc-123", png(1, 2, 3))
        val b = IconPackCodec.IconEntry("def_456", png(4, 5))
        val out = IconPackCodec.decode(IconPackCodec.encode(listOf(a, b)))
        assertEquals(2, out.size)
        assertEquals("abc-123", out[0].uuid)
        assertArrayEquals(a.bytes, out[0].bytes)
        assertEquals("def_456", out[1].uuid)
        assertArrayEquals(b.bytes, out[1].bytes)
    }

    @Test
    fun `拒绝路径穿越文件名`() {
        assertTrue(IconPackCodec.isSafeFileName("abc.png"))
        for (bad in listOf("../x.png", "a/b.png", "a\\b.png", ".png", "")) {
            assertTrue(bad + " 应被拒绝", !IconPackCodec.isSafeFileName(bad))
        }
        try {
            IconPackCodec.encode(listOf(IconPackCodec.IconEntry("../evil", png(1))))
            fail("非法文件名 MUST 抛异常")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("非法"))
        }
    }

    @Test
    fun `拒绝非 PNG 内容`() {
        try {
            IconPackCodec.encode(
                listOf(IconPackCodec.IconEntry("abc", "not-a-png".toByteArray()))
            )
            fail("非 PNG MUST 抛异常")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("PNG"))
        }
    }

    @Test
    fun `缺 manifest 的包解码失败`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("account-icons/abc.png"))
            z.write(png(1))
            z.closeEntry()
        }
        try {
            IconPackCodec.decode(out.toByteArray())
            fail("缺 manifest MUST 抛异常")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("manifest"))
        }
    }

    @Test
    fun `恶意 entry 路径被拒绝`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("manifest.txt"))
            z.write("version=1\n".toByteArray())
            z.closeEntry()
            z.putNextEntry(ZipEntry("../../evil.png"))
            z.write(png(1))
            z.closeEntry()
        }
        try {
            IconPackCodec.decode(out.toByteArray())
            fail("路径穿越 MUST 抛异常")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("非法路径"))
        }
    }
}
