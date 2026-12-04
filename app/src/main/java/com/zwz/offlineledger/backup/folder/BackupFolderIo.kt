package com.zwz.offlineledger.backup.folder

import android.content.Context
import android.net.Uri
import com.zwz.offlineledger.backup.BackupImporter
import com.zwz.offlineledger.backup.container.BackupContainerCodec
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
 * 第 143 批：导出 / 恢复回到**单文件**，目录逻辑整块删除。
 *
 * 第 134 批为「同目录图标伴随包」改成选目录，引出第 135 批多份清单、
 * 第 138 批上次目录快捷行与权限持久化。现在把密文与可选图标打进
 * 同一个 `BackupContainerCodec` 容器：文件名仍是 `.olbk`，
 * `data.olbk` 里的密文逐字节不变，存量裸密文由解码器嗅探兼容。
 *
 * 由此删除：选目录、逐层退摩擦、目录里多份选哪份、BackupFolderPrefs、
 * BackupFolderShortcut、BackupChoiceDialog、icons 伴随包读写与清理。
 * 使用者不想要图标时，导出前关掉开关，或直接在桌面删掉容器里的 icons.zip。
 */
object BackupFolderIo {

    const val BACKUP_NAME = "offline-ledger-backup.olbk"
    const val BACKUP_EXT = ".olbk"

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

    // --------------------------------------------------------------- 单文件读写
    /** uri 是 CreateDocument 返回的 document Uri，不再是 tree Uri。 */
    fun displayNameOf(context: Context, uri: Uri): String? =
        context.contentResolver.query(
            uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && i >= 0) c.getString(i) else null
        }

    /**
     * 写容器：密文原样装进 data.olbk；includeIcons 为 false 时连 icons.zip
     * 条目都不生成。返回实际显示名，供结果摘要使用。
     */
    fun writeBackup(
        context: Context,
        uri: Uri,
        blob: ByteArray,
        includeIcons: Boolean
    ): String {
        val icons = if (includeIcons) collectLocalIcons(context) else emptyList()
        val bytes = BackupContainerCodec.encode(blob, icons)
        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("无法打开所选位置的输出流")
        return displayNameOf(context, uri) ?: BACKUP_NAME
    }

    /** 读容器：裸密文 / 新容器都行；图标缺失或损坏只返回空列表。 */
    fun readContainer(context: Context, uri: Uri): BackupContainerCodec.Container {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取备份文件")
        return BackupContainerCodec.decode(bytes)
    }

    // --------------------------------------------------------------- 图标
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
     * blob 是已解容器后的密文；iconEntries 为空表示不带图标，仍照常恢复数据。
     */
    suspend fun restore(
        context: Context,
        repository: LedgerRepository,
        blob: ByteArray,
        passphrase: CharArray,
        iconEntries: List<IconPackCodec.IconEntry>,
        backupName: String
    ): String {
        val json = SecureBackupCodec.decode(blob, passphrase)
        val file = BackupImporter.decode(json)
        val outcome = repository.importBackup(file)
        val local = localIconIds(context)
        val installed = installIcons(context, iconEntries)
        val dropped = repository.retainCustomIcons(local + installed)
        applyExtras(context, outcome.extras)
        val health = repository.checkAndRepair()
        return buildString {
            append("恢复完成：").append(file.payload.accounts.size).append(" 个账户、")
                .append(file.payload.categories.size).append(" 个分类、")
                .append(file.payload.records.size).append(" 条流水；自检 ")
                .append(health.checkedAccounts).append(" 个账户，修复 ")
                .append(health.repairedAccounts).append(" 个。")
            if (installed.isNotEmpty()) append(" 图标恢复 ").append(installed.size).append(" 张。")
            if (dropped > 0) append(" ").append(dropped).append(" 个图标关联已降级。")
            if (file.payload.preferences != null) append(" 已恢复记账配置偏好。")
            if (file.payload.virtualBooks != null) append(" 已恢复虚拟账本定义。")
            append(" 恢复自 ").append(backupName).append("。")
        }
    }
}
