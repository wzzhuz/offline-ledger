package com.zwz.offlineledger.backup.icons

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 第 134 批 P2-B：自定义账户图标的**可选伴随包**编解码（纯 JVM，可单测）。
 *
 * 设计取舍（使用者拍板）：图标是可选增强、体积比 Tabler 矢量图标大，
 * 重点应该是数据。所以 PNG MUST NOT 塞进加密主备份 DTO，而是打成同目录
 * 同名 `.icons.zip`，**明文不加密**。漏拷这个文件只影响装饰，
 * 数据恢复绝不能被它阻断；custom: 关联缺失时降级 null。
 *
 * 安全：文件名白名单、禁止路径穿越、条目数与单文件大小上限、PNG 头校验。
 * 损坏或恶意包一律抛异常，由 BackupFolderIo 捕获后忽略，MUST NOT 中断恢复。
 */
object IconPackCodec {

    const val SUFFIX = ".icons.zip"
    const val MANIFEST = "manifest.txt"
    const val ENTRY_PREFIX = "account-icons/"
    const val VERSION = 1
    const val MAX_ENTRIES = 200
    const val MAX_ENTRY_BYTES = 2 * 1024 * 1024

    private val SAFE_NAME = Regex("^[A-Za-z0-9_-]{1,64}\\.png$")
    private val PNG_HEADER = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )

    data class IconEntry(val uuid: String, val bytes: ByteArray)

    /** 从主备份的**实际**显示名派生图标包名，避免 SAF 重名加 "(1)" 后对不上。 */
    fun iconsNameFor(backupDisplayName: String): String {
        val stem = backupDisplayName.substringBeforeLast('.', backupDisplayName)
        return stem + SUFFIX
    }

    fun isSafeFileName(name: String): Boolean = SAFE_NAME.matches(name)

    fun encode(entries: List<IconEntry>): ByteArray {
        require(entries.size <= MAX_ENTRIES) { "图标数量超过上限" }
        val names = mutableListOf<String>()
        for (e in entries) {
            val fileName = e.uuid + ".png"
            require(isSafeFileName(fileName)) { "非法图标文件名" }
            require(e.bytes.size <= MAX_ENTRY_BYTES) { "单个图标过大" }
            require(hasPngHeader(e.bytes)) { "不是有效的 PNG 图标" }
            names += fileName
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write((buildString {
                append("version=").append(VERSION).append('\n')
                names.forEach { append(it).append('\n') }
            }).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            entries.forEachIndexed { i, e ->
                zip.putNextEntry(ZipEntry(ENTRY_PREFIX + names[i]))
                zip.write(e.bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** 校验后返回清单；任何异常都表示「这个包不可用」，调用方应忽略而非报错中断。 */
    fun decode(blob: ByteArray): List<IconEntry> {
        val map = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(blob)).use { zip ->
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                count++
                require(count <= MAX_ENTRIES + 1) { "图标包条目过多" }
                val name = entry.name
                require(!name.contains("..") && !name.startsWith("/") &&
                    !name.contains("\\")) { "图标包含非法路径" }
                if (name != MANIFEST) {
                    require(name.startsWith(ENTRY_PREFIX)) { "图标包含未知目录" }
                    val leaf = name.removePrefix(ENTRY_PREFIX)
                    require(isSafeFileName(leaf)) { "图标包含非法文件名" }
                }
                if (!entry.isDirectory) {
                    val buf = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = zip.read(chunk)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_ENTRY_BYTES) { "图标包单文件过大" }
                        buf.write(chunk, 0, n)
                    }
                    map[name] = buf.toByteArray()
                }
                zip.closeEntry()
            }
        }
        val manifest = map[MANIFEST]?.toString(Charsets.UTF_8)
            ?: throw IllegalArgumentException("图标包缺 manifest")
        val lines = manifest.lines().filter { it.isNotBlank() }
        require(lines.firstOrNull() == "version=" + VERSION) { "图标包版本不支持" }
        val names = lines.drop(1)
        require(names.size <= MAX_ENTRIES) { "图标包清单过长" }
        return names.map { leaf ->
            require(isSafeFileName(leaf)) { "图标包清单含非法文件名" }
            val bytes = map[ENTRY_PREFIX + leaf]
                ?: throw IllegalArgumentException("图标包清单与文件不一致")
            require(hasPngHeader(bytes)) { "图标包文件不是 PNG" }
            IconEntry(leaf.removeSuffix(".png"), bytes)
        }
    }

    private fun hasPngHeader(bytes: ByteArray): Boolean {
        if (bytes.size < PNG_HEADER.size) return false
        return PNG_HEADER.indices.all { bytes[it] == PNG_HEADER[it] }
    }
}
