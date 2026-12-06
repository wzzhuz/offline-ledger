package com.zwz.offlineledger.core.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * 第 154 批：分享图只在内存里走一圈。
 * content:// 临时授权读一次到 ByteArray，之后 decodeStream / 降采样 /
 * PNG 编码全在内存，MUST NOT 写 cacheDir / filesDir / MediaStore。
 */
object OcrImageInput {
    private const val MAX_SIDE = 1600

    fun read(context: Context, uri: Uri): ByteArray {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("无法读取分享的图片")
        if (raw.isEmpty()) throw IllegalArgumentException("分享的图片为空")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(ByteArrayInputStream(raw), null, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide <= 0) throw IllegalArgumentException("图片格式无法识别")
        var sample = 1
        while (maxSide / sample > MAX_SIDE) sample *= 2
        val decode = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeStream(ByteArrayInputStream(raw), null, decode)
            ?: throw IllegalArgumentException("图片解码失败")
        val buffer = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer)
        val bytes = buffer.toByteArray()
        bitmap.recycle()
        return bytes
    }
}
