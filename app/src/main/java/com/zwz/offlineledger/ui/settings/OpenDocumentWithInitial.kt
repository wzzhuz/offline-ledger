package com.zwz.offlineledger.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract

/** 第 206 批：OpenDocument 入参，附带可选的起步位置。 */
data class OpenDocSpec(val mimes: Array<String>, val initial: Uri?)

/**
 * 第 206 批：与系统 ActivityResultContracts.OpenDocument 等价，
 * 额外把 DocumentsContract.EXTRA_INITIAL_URI 塞进 Intent（minSdk 26 起可用）。
 *
 * 背景：CreateDocument 带 EXTRA_TITLE，系统 picker 会自己记住上次保存目录；
 * OpenDocument 没有这个行为，恢复 / 中行导入每次从根起步。
 * 起始 URI 只是提示，权限失效时传 null 从根起步，MUST NOT 崩。
 */
class OpenDocumentWithInitial : ActivityResultContract<OpenDocSpec, Uri?>() {

    override fun createIntent(context: Context, input: OpenDocSpec): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, input.mimes)
            input.initial?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) }
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}
