package com.zwz.offlineledger.backup.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 第 142 批：全量 CSV 包纯 JVM 往返与安全校验。 */
class FullCsvCodecTest {

    private fun tables(note: String): Map<String, List<Map<String, String>>> {
        val record = FullCsvCodec.SCHEMAS.getValue(FullCsvCodec.RECORDS)
            .associateWith { "" }.toMutableMap()
        record["rowKey"] = "r1"
        record["type"] = "EXPENSE"
        record["amountCents"] = "1500"
        record["accountKey"] = "中国银行|7375"
        record["rootKey"] = "EXPENSE|餐饮"
        record["note"] = note
        record["timestamp"] = "1764750136000"
        return mapOf(FullCsvCodec.RECORDS to listOf(record))
    }

    @Test
    fun `round trip keeps commas quotes newlines and manifest`() {
        val note = "午餐, 含\"引号\"\n第二行\r\n结束"
        val bytes = FullCsvCodec.encode(tables(note), 1764750136000L)
        val pkg = FullCsvCodec.decode(bytes)
        assertEquals(FullCsvCodec.FORMAT, pkg.manifest["format"])
        assertEquals(FullCsvCodec.VERSION.toString(), pkg.manifest["version"])
        assertEquals(1764750136000L, pkg.exportedAt)
        assertTrue(pkg.notIncluded.contains("rules"))
        assertEquals(
            note,
            pkg.tables.getValue(FullCsvCodec.RECORDS).first()["note"]
        )
    }

    @Test
    fun `decode requires all tables and manifest`() {
        val broken = "not a zip".toByteArray()
        var rejected = false
        try {
            FullCsvCodec.decode(broken)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("缺 manifest 应整包拒绝", rejected)
    }

    @Test
    fun `illegal zip entry name is rejected`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("../evil.csv"))
            zip.write("x".toByteArray())
            zip.closeEntry()
        }
        var rejected = false
        try {
            FullCsvCodec.decode(out.toByteArray())
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("路径穿越 MUST 被拒绝", rejected)
    }

    @Test
    fun `optional icon entry round trip`() {
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        ) + ByteArray(8) { 1 }
        val entry = com.zwz.offlineledger.backup.icons.IconPackCodec
            .IconEntry("icon-a", png)
        val bytes = FullCsvCodec.encode(tables("x"), 1L, listOf(entry))
        val pkg = FullCsvCodec.decode(bytes)
        assertEquals(1, pkg.icons.size)
        assertEquals("icon-a", pkg.icons[0].uuid)
        assertEquals(0, FullCsvCodec.decode(
            FullCsvCodec.encode(tables("x"), 1L)
        ).icons.size)
    }

    @Test
    fun `decodeTable checks header by column name`() {
        val header = listOf("a", "b")
        val ok = FullCsvCodec.decodeTable("b,a\n2,1\n".toByteArray(), header)
        assertEquals("1", ok.first()["a"])
        assertEquals("2", ok.first()["b"])
        var rejected = false
        try {
            FullCsvCodec.decodeTable("a,c\n1,2\n".toByteArray(), header)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("缺列 MUST 报错", rejected)
    }
}
