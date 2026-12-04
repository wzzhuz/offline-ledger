package com.zwz.offlineledger.backup.container

import com.zwz.offlineledger.backup.icons.IconPackCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 第 143 批：单文件备份容器纯 JVM 往返与安全校验。 */
class BackupContainerCodecTest {

    private val pngHeader = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    private val cipher = "cipher-bytes-not-a-zip".toByteArray()

    private fun icons(n: Int) = (1..n).map { i ->
        IconPackCodec.IconEntry("uuid-$i", pngHeader + ByteArray(16) { i.toByte() })
    }

    @Test
    fun `bare ciphertext stays byte identical`() {
        val c = BackupContainerCodec.decode(cipher)
        assertFalse(c.isContainer)
        assertArrayEquals(cipher, c.data)
        assertTrue(c.icons.isEmpty())
    }

    @Test
    fun `container round trip keeps ciphertext and icons`() {
        val bytes = BackupContainerCodec.encode(cipher, icons(2))
        val c = BackupContainerCodec.decode(bytes)
        assertTrue(c.isContainer)
        assertArrayEquals(cipher, c.data)
        assertEquals(2, c.icons.size)
        assertEquals("uuid-1", c.icons[0].uuid)
    }

    @Test
    fun `icons are optional and can be dropped by hand`() {
        val withIcons = BackupContainerCodec.encode(cipher, icons(3))
        val without = BackupContainerCodec.encode(cipher)
        assertEquals(0, BackupContainerCodec.decode(without).icons.size)
        assertEquals(3, BackupContainerCodec.decode(withIcons).icons.size)
        // manifest 里 icons 数量不强制校验：桌面手工删掉 icons.zip 仍可恢复
        assertTrue(BackupContainerCodec.decode(without).isContainer)
    }

    @Test
    fun `illegal entry name or missing data is rejected`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("../evil.bin")); zip.write("x".toByteArray()); zip.closeEntry()
        }
        var rejected = false
        try { BackupContainerCodec.decode(out.toByteArray()) }
        catch (e: IllegalArgumentException) { rejected = true }
        assertTrue("路径穿越 MUST 被拒绝", rejected)

        val noData = ByteArrayOutputStream()
        ZipOutputStream(noData).use { zip ->
            zip.putNextEntry(ZipEntry(BackupContainerCodec.MANIFEST))
            zip.write("format=offline-ledger-container\nversion=1\nicons=0\n".toByteArray())
            zip.closeEntry()
        }
        rejected = false
        try { BackupContainerCodec.decode(noData.toByteArray()) }
        catch (e: IllegalArgumentException) { rejected = true }
        assertTrue("缺 data.olbk MUST 整包拒绝", rejected)
    }
}
