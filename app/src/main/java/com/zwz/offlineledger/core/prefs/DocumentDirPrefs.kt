package com.zwz.offlineledger.core.prefs

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 第 206 批：系统文件选择器的「上次文件目录」偏好。
 *
 * 只存一个 content URI 字符串（上一次导出 / 打开过的文档），作为
 * DocumentsContract.EXTRA_INITIAL_URI 传给下次选择器：系统 picker 会落到
 * 该文档所在目录。MUST NOT 存文件内容、MUST NOT 申请目录树授权。
 *
 * 权限失效（卸载 / 清除数据 / 用户撤销）时 initialUri() 返回 null，
 * 系统选择器从根起步，不崩；沿用 SnapshotPrefs.initialUri() 的兜底口径。
 */
object DocumentDirPrefs {

    private const val PREFS = "offline_ledger_document_dir"
    private const val KEY_LAST = "last_document_uri"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lastUri(c: Context): Uri? = prefs(c).getString(KEY_LAST, null)
        ?.let { runCatching { Uri.parse(it) }.getOrNull() }

    /** 仅在持久化读权限仍有效时给出起始位置；失效返回 null。 */
    fun initialUri(c: Context): Uri? {
        val uri = lastUri(c) ?: return null
        val ok = c.contentResolver.persistedUriPermissions.any { p ->
            p.uri.toString() == uri.toString() && p.isReadPermission
        }
        return if (ok) uri else null
    }

    /** 成功选中文件后调用；writable = 导出（CreateDocument）场景。 */
    fun remember(c: Context, uri: Uri, writable: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            (if (writable) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        // 虚拟文件 / 部分 provider 不支持持久授权，失败不影响记住 URI。
        runCatching { c.contentResolver.takePersistableUriPermission(uri, flags) }
        prefs(c).edit().putString(KEY_LAST, uri.toString()).apply()
    }

    fun clear(c: Context) { prefs(c).edit().remove(KEY_LAST).apply() }

    /** 只读展示用；取 URI 末段并解码，拿不到就返回 null。 */
    fun label(c: Context): String? = lastUri(c)?.lastPathSegment?.let {
        runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() ?: it
    }
}
