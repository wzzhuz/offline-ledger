package com.zwz.offlineledger.backup.folder

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.zwz.offlineledger.backup.BackupImporter
import com.zwz.offlineledger.backup.crypto.SecureBackupCodec
import com.zwz.offlineledger.backup.dto.BackupExtras
import com.zwz.offlineledger.backup.dto.BackupPreferences
import com.zwz.offlineledger.backup.dto.BackupVirtualBooks
import com.zwz.offlineledger.backup.icons.IconPackCodec
import com.zwz.offlineledger.core.prefs.LedgerPrefs
import com.zwz.offlineledger.core.prefs.VirtualBookCodec
import com.zwz.offlineledger.core.prefs.VirtualBookStore
import com.zwz.offlineledger.data.repository.LedgerRepository
import com.zwz.offlineledger.ui.assets.AccountCustomIcons

/**
 * 第 134 批 P2-B：把「导出 / 恢复」从单文件 Uri 改成**选目录**。
 *
 * 主备份 `offline-ledger-backup.olbk` 仍是口令加密的单文件（数据自包含）；
 * 同目录可选伴随 `offline-ledger-backup.icons.zip`（明文、不加密）只装自定义 PNG。
 * 图标是可选增强，漏拷不阻断数据恢复；没有图标包时 custom: 关联降级 null。
 *
 * 恢复顺序（关键）：扫描并**解码到内存** → DB 单事务全量替换 → 事务提交成功后
 * 才把 PNG 写进 filesDir → 按实际落盘集合调 retainCustomIcons 降级。
 * 反过来写会留下「DB 回滚了但文件已落地」的孤儿 PNG。
 */
object BackupFolderIo {

    const val BACKUP_NAME = "offline-ledger-backup.olbk"
    const val BACKUP_EXT = ".olbk"
    private const val MIME = "application/octet-stream"
    private const val MIME_ZIP = "application/zip"

    // --------------------------------------------------------------- 偏好 / 虚拟账本
    fun captureExtras(context: Context, prefs: LedgerPrefs): BackupExtras {
        val store = VirtualBookStore(context)
        return BackupExtras(
            preferences = BackupPreferences(
                reconcileThresholdCents = prefs.reconcileThresholdCents,
                reverseColors = prefs.reverseColors,
                defaultCurrency = prefs.defaultCurrency,
                defaultAccountId = prefs.defaultAccountId,
                hideAmounts = prefs.hideAmounts,
                textIntakeRulePatch = prefs.textIntakeRulePatch,
                textIntakeTextCategoryRules = prefs.textIntakeTextCategoryRules,
                textIntakeAutoCommitEnabled = prefs.textIntakeAutoCommitEnabled,
                accountPickerLayout = prefs.accountPickerLayout
            ),
            virtualBooks = BackupVirtualBooks(
                booksRaw = VirtualBookCodec.encode(VirtualBookCodec.normalize(store.all())),
                excludeByDefault = store.excludeByDefault
            )
        )
    }

    /** 用户配置类偏好已由 Repository 在事务内写回；这里只处理需要 Context 的虚拟账本。 */
    fun applyExtras(context: Context, extras: BackupExtras) {
        val vb = extras.virtualBooks ?: return
        val store = VirtualBookStore(context)
        store.save(VirtualBookCodec.decode(vb.booksRaw))
        store.excludeByDefault = vb.excludeByDefault
    }

    // --------------------------------------------------------------- SAF 目录
    private fun parentOf(treeUri: Uri): Uri {
        val id = DocumentsContract.getTreeDocumentId(treeUri)
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
    }

    private fun childrenUri(treeUri: Uri): Uri =
        DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )

    /** displayName -> document Uri。SAF 不保证同名唯一，取最后一个。 */
    private fun list(context: Context, treeUri: Uri): Map<String, Uri> {
        val out = LinkedHashMap<String, Uri>()
        context.contentResolver.query(
            childrenUri(treeUri),
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                out[name] = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
            }
        }
        return out
    }

    fun displayNameOf(context: Context, uri: Uri): String? =
        context.contentResolver.query(
            uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    private fun createOrReuse(
        context: Context, treeUri: Uri, name: String, mime: String
    ): Uri {
        val resolver = context.contentResolver
        list(context, treeUri)[name]?.let { return it }
        return DocumentsContract.createDocument(
            resolver, parentOf(treeUri), mime, name
        ) ?: throw IllegalStateException("无法在所选文件夹创建文件：" + name)
    }

    /** 写主备份，返回**实际**显示名（SAF 可能改名），供派生图标包名。 */
    fun writeBackup(context: Context, treeUri: Uri, blob: ByteArray): String {
        val uri = createOrReuse(context, treeUri, BACKUP_NAME, MIME)
        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
            out.write(blob)
            out.flush()
        } ?: throw IllegalStateException("无法写入备份文件")
        return displayNameOf(context, uri) ?: BACKUP_NAME
    }

    /** 找主备份：优先固定名，否则取按名倒序的第一个 .olbk。 */
    fun findBackup(context: Context, treeUri: Uri): Pair<String, Uri>? {
        val all = list(context, treeUri)
        all[BACKUP_NAME]?.let { return BACKUP_NAME to it }
        return all.filterKeys { it.endsWith(BACKUP_EXT) }
            .toList().sortedByDescending { it.first }.firstOrNull()
    }

    // --------------------------------------------------------------- 图标包
    fun collectLocalIcons(context: Context): List<IconPackCodec.IconEntry> {
        val d = AccountCustomIcons.dir(context)
        return (d.listFiles() ?: emptyArray())
            .filter { f -> f.isFile && IconPackCodec.isSafeFileName(f.name) }
            .mapNotNull { f ->
                runCatching {
                    IconPackCodec.IconEntry(f.name.removeSuffix(".png"), f.readBytes())
                }.getOrNull()
            }
            .filter { IconPackCodec.MAX_ENTRY_BYTES >= it.bytes.size }
            .take(IconPackCodec.MAX_ENTRIES)
    }

    fun localIconIds(context: Context): Set<String> {
        val d = AccountCustomIcons.dir(context)
        return (d.listFiles() ?: emptyArray())
            .filter { f -> f.isFile && IconPackCodec.isSafeFileName(f.name) }
            .map { it.name.removeSuffix(".png") }.toSet()
    }

    /** 无自定义图标时不生成包，并清掉同目录旧包，避免误导。返回写入张数。 */
    fun writeIconPack(
        context: Context, treeUri: Uri, backupName: String
    ): Int {
        val resolver = context.contentResolver
        val name = IconPackCodec.iconsNameFor(backupName)
        val entries = collectLocalIcons(context)
        val existing = list(context, treeUri)[name]
        if (entries.isEmpty()) {
            existing?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            return 0
        }
        val blob = IconPackCodec.encode(entries)
        val uri = existing ?: DocumentsContract.createDocument(
            resolver, parentOf(treeUri), MIME_ZIP, name
        ) ?: return 0
        resolver.openOutputStream(uri, "w")?.use { out ->
            out.write(blob)
            out.flush()
        } ?: return 0
        return entries.size
    }

    /** 找不到 / 损坏 / 恶意包一律返回 null：图标是可选增强，MUST NOT 阻断数据。 */
    fun readIconPack(
        context: Context, treeUri: Uri, backupName: String
    ): List<IconPackCodec.IconEntry>? {
        val name = IconPackCodec.iconsNameFor(backupName)
        val uri = list(context, treeUri)[name] ?: return null
        val blob = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return null
        return runCatching { IconPackCodec.decode(blob) }.getOrNull()
    }

    /** DB 提交成功后才调用；返回真正落盘的 uuid 集合。 */
    fun installIcons(
        context: Context, entries: List<IconPackCodec.IconEntry>
    ): Set<String> {
        val ok = LinkedHashSet<String>()
        entries.forEach { e ->
            runCatching {
                AccountCustomIcons.file(context, e.uuid).writeBytes(e.bytes)
                ok += e.uuid
            }
        }
        return ok
    }

    // --------------------------------------------------------------- 恢复协调（两处入口共用）
    /**
     * 解密与版本校验 MUST 在写账本之前；DB 事务成功后才落图标与写虚拟账本偏好。
     * iconEntries 为 null 表示「同目录没有可用图标包」，仍照常恢复数据。
     */
    suspend fun restore(
        context: Context,
        repository: LedgerRepository,
        blob: ByteArray,
        passphrase: CharArray,
        iconEntries: List<IconPackCodec.IconEntry>?,
        extrasTreeUri: Uri? = null
    ): String {
        val json = SecureBackupCodec.decode(blob, passphrase)
        val file = BackupImporter.decode(json)
        val outcome = repository.importBackup(file)
        val local = localIconIds(context)
        val installed = if (iconEntries != null) installIcons(context, iconEntries)
        else emptySet()
        val dropped = repository.retainCustomIcons(local + installed)
        applyExtras(context, outcome.extras)
        val health = repository.checkAndRepair()
        return buildString {
            append("恢复完成：").append(file.payload.accounts.size).append(" 个账户、")
                .append(file.payload.categories.size).append(" 个分类、")
                .append(file.payload.records.size).append(" 条流水；自检 ")
                .append(health.checkedAccounts).append(" 个账户，修复 ")
                .append(health.repairedAccounts).append(" 个。")
            if (iconEntries == null) {
                append(" 未发现同名图标包；缺失的自定义图标关联已降级。")
            } else {
                append(" 图标包恢复 ").append(installed.size).append(" 张。")
            }
            if (dropped > 0) append(" ").append(dropped).append(" 个图标关联已降级。")
            if (file.payload.preferences != null) append(" 已恢复记账配置偏好。")
            if (file.payload.virtualBooks != null) append(" 已恢复虚拟账本定义。")
            if (extrasTreeUri != null) append(" （图标包与虚拟账本均从同一目录读取）")
        }
    }
}
