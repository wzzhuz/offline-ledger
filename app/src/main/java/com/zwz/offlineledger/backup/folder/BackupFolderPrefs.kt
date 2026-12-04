package com.zwz.offlineledger.backup.folder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/**
 * 第 138 批：手动加密备份「上次使用的文件夹」。
 *
 * 背景：第 134 批为支持同目录图标伴随包，把导出 / 恢复从单文件
 * `CreateDocument` / `OpenDocument` 改成 `OpenDocumentTree`。系统 DocumentsUI
 * 的返回键是「逐层退父目录 → 到根再按一次才回 App」，App 无法拦截；
 * 每次都 `launch(null)` 从根起步，放弃操作要退好几层，体感很差。
 *
 * 本类把「进系统选择器」从每次必经降为偶尔才需要：
 * 选完目录后持久化权限与显示名，之后以 `initialUri` 作为
 * `EXTRA_INITIAL_URI` 直接落到那一层；UI 另给「直接用此目录」完全跳过
 * 系统界面。权限失效（卸载重装 / 用户在系统设置里撤销 / provider 删目录）
 * 时 `current()` 返回 null，调用方自然回退到 `launch(null)`。
 *
 * **MUST NOT 进加密备份 payload**：Uri 权限是本机授权，换机后本就失效，
 * 带过去只会指向一个没有权限的路径。与 `SnapshotPrefs` 的 treeUri
 * 是两个独立偏好，MUST NOT 混用（快照是自动写、备份是手动选）。
 */
object BackupFolderPrefs {

    private const val PREFS = "offline_ledger_backup_folder"
    private const val KEY_TREE = "tree_uri"
    private const val KEY_LABEL = "tree_label"

    data class Folder(val uri: Uri, val label: String)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun flags() =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    /** 选完目录后调用：持久化读写权限 + 取一次目录显示名。 */
    fun save(c: Context, uri: Uri) {
        runCatching { c.contentResolver.takePersistableUriPermission(uri, flags()) }
        val label = displayName(c, uri) ?: "上次目录"
        prefs(c).edit()
            .putString(KEY_TREE, uri.toString())
            .putString(KEY_LABEL, label)
            .apply()
    }

    /** 当前仍有效的目录；权限失效一律返回 null，绝不返回半可用 Uri。 */
    fun current(c: Context): Folder? {
        val raw = prefs(c).getString(KEY_TREE, null) ?: return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        if (!hasPermission(c, uri)) return null
        return Folder(uri, prefs(c).getString(KEY_LABEL, null) ?: "上次目录")
    }

    /** `OpenDocumentTree.launch()` 的入参 = EXTRA_INITIAL_URI；无效则 null 从根起步。 */
    fun initialUri(c: Context): Uri? = current(c)?.uri

    /** 曾存过目录但权限已失效 → UI 提示重新选择，不静默、不崩。 */
    fun stale(c: Context): Boolean =
        prefs(c).getString(KEY_TREE, null) != null && current(c) == null

    private fun hasPermission(c: Context, uri: Uri): Boolean {
        val raw = uri.toString()
        return c.contentResolver.persistedUriPermissions.any { p ->
            p.uri.toString() == raw && p.isReadPermission && p.isWritePermission
        }
    }

    private fun displayName(c: Context, treeUri: Uri): String? = runCatching {
        val id = DocumentsContract.getTreeDocumentId(treeUri)
        val doc = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
        c.contentResolver.query(
            doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { cur -> if (cur.moveToFirst()) cur.getString(0) else null }
    }.getOrNull()
}
