package com.zwz.offlineledger.backup.container

import com.zwz.offlineledger.backup.icons.IconPackCodec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 第 143 批：单文件备份容器（明文 ZIP 外壳，数据仍然是原密文）。
 *
 * 此前是「主备份 .olbk + 同目录 .icons.zip 伴随包 + 选目录」，导致
 * 逐层退、多份清单、上次目录快捷行、权限持久化一整套补丁。本容器把三者
 * 收进**一个文件**：
 *
 * - `data.olbk`：`SecureBackupCodec` 产出的密文**逐字节不变**（加密口径零变化）
 * - `icons.zip`：可选的 `IconPackCodec` 明文图标包；删掉这个条目即可不要图标
 * - `manifest.txt`：format / version / icons 数量（数量仅作提示，MUST NOT 强校验，
 *   这样使用者在桌面手工删掉 icons.zip 后仍能恢复数据）
 *
 * 解码器嗅探 ZIP magic：非 ZIP 一律当成 v0.2.119 及更早的**裸密文**原样返回，
 * 坚果云与自动快照目录里的存量文件零兼容成本。纯 JVM、零新增依赖。
 */
object BackupContainerCodec {

    const val MANIFEST = "manifest.txt"
    const val DATA = "data.olbk"
    const val ICONS = "icons.zip"
    const val FORMAT = "offline-ledger-container"
    const val VERSION = 1

    private const val MAX_ENTRIES = 8
    private const val MAX_TOTAL_BYTES = 64L * 1024 * 1024
    private val ALLOWED = setOf(MANIFEST, DATA, ICONS)

    data class Container(
        val data: ByteArray,
        val icons: List<IconPackCodec.IconEntry>,
        val isContainer: Boolean
    )

    fun encode(
        data: ByteArray,
        icons: List<IconPackCodec.IconEntry> = emptyList()
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write((buildString {
                append("format=").append(FORMAT).append('\n')
                append("version=").append(VERSION).append('\n')
                append("icons=").append(icons.size).append('\n')
            }).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(DATA))
            zip.write(data)
            zip.closeEntry()

            if (icons.isNotEmpty()) {
                zip.putNextEntry(ZipEntry(ICONS))
                zip.write(IconPackCodec.encode(icons))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** 裸密文 / 新容器都接受；图标包损坏只忽略图标，MUST NOT 阻断数据恢复。 */
    fun decode(bytes: ByteArray): Container {
        if (!isZip(bytes)) return Container(bytes, emptyList(), false)
        val blobs = LinkedHashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var count = 0
            while (true) {
                val e = zin.nextEntry ?: break
                count++
                require(count <= MAX_ENTRIES) { "备份容器条目过多" }
                val name = e.name
                require(
                    name in ALLOWED &&
                        !name.contains("..") &&
                        !name.startsWith("/") &&
                        !e.isDirectory
                ) { "备份容器含非法条目：$name" }
                val buf = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val n = zin.read(chunk)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_TOTAL_BYTES) { "备份容器过大" }
                    buf.write(chunk, 0, n)
                }
                blobs[name] = buf.toByteArray()
                zin.closeEntry()
            }
        }
        val mf = blobs[MANIFEST]?.toString(Charsets.UTF_8)?.lines()
            ?.filter { it.isNotBlank() }
            ?.associate { it.substringBefore('=') to it.substringAfter('=') }
            ?: throw IllegalArgumentException("备份容器缺 manifest")
        require(mf["format"] == FORMAT) { "不是本 App 的备份容器" }
        require(mf["version"] == VERSION.toString()) { "备份容器版本不支持" }
        val data = blobs[DATA]
            ?: throw IllegalArgumentException("备份容器缺 data.olbk")
        val icons = blobs[ICONS]?.let {
            runCatching { IconPackCodec.decode(it) }.getOrDefault(emptyList())
        } ?: emptyList()
        return Container(data, icons, true)
    }

    private fun isZip(b: ByteArray): Boolean =
        b.size >= 4 &&
            b[0] == 0x50.toByte() && b[1] == 0x4B.toByte() &&
            b[2] == 0x03.toByte() && b[3] == 0x04.toByte()
}
