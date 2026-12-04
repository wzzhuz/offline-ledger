package com.zwz.offlineledger.ui.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.UUID

/**
 * 第 82 批：账户自定义图标的**本机**导入与加载；第 111 批 1A / 2A 修订。
 *
 * 与第 64 批 26 个预置账户 PNG **同构**：统一 128×128、白圆底、
 * 中央 **104px 徽记**（`tools/build_account_icons.py` 的
 * `thumbnail((104,104))`）。第 111 批起**保留原始颜色**——预制银行 logo 是
 * 彩色的，自定义没有理由被强制染灰；之前那层「Tabler 单色剪影」口径撤回，
 * 预制与自定义现在走完全相同的 `tint = Color.Unspecified` 渲染路径。
 *
 * 第 112 批修正：早期按第 64 批旧口径写死 72px 缩放，但第 65 批
 * 已把 26 个预制改成 104px（实测 81.2%）。两者差一圈白边，正是使用者反馈
 * 「自己导入的图标效果太差」的根因——不是画质，是**尺寸口径腐化**。
 * 现在统一到 104px，MUST NOT 再出现旧的 72px 缩放常量。
 *
 * 只收**透明底 PNG**，并且 MUST NOT 自带白圆底：
 *   - 无 alpha 通道的普通照片 → 拒绝（零依赖不做自动抠图）
 *   - 自带白圆底 / 大面积白底的图 → 拒绝。bbox 会覆盖整张白圆，
 *     重绘时白底与 logo 会一起被当成图形，再叠一层新白圆底变成
 *     「白圆 + 中间一块灰圆」，logo 细节全失（见第 110 批效果对照图 C 列）。
 *     判据取「bbox 接近整图」+「近白像素占比高」两个条件同时满足，
 *     避免误伤透明底、图形较小但本身含白色的 logo。
 *
 * 全程只用 `BitmapFactory` / `Canvas` / 文件流：
 * 零新增 Gradle 依赖、零网络、零运行时权限、零 Coil/Glide、零 SVG 解析库。
 *
 * 文件落在应用私有 `filesDir/account-icons/`，不随 APK 分发。
 * 第 134 批起：不进加密主备份 DTO，但导出到文件夹时可选打成同目录
 * 同名 `.icons.zip` 明文伴随包；图标是可选增强，漏拷只降级关联、不阻断数据恢复。
 * 第 111 批新增 `listRefs` 与「移除本机图标」入口，换图标 / 删账户会同步清旧文件，
 * 也可以在「记账配置 → 账户图标」里集中查看引用并清理未使用文件。
 */
object AccountCustomIcons {

    private const val DIR = "account-icons"
    private const val SIZE = 128

    fun dir(context: Context): File =
        File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    fun file(context: Context, uuid: String): File =
        File(dir(context), "$uuid.png")

    /** 列出本机全部自定义图标引用（含已无账户引用的孤儿文件）。 */
    fun listRefs(context: Context): List<String> =
        (dir(context).listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".png") }
            .map { "custom:" + it.name.removeSuffix(".png") }
            .sorted()

    /** 返回 `custom:<uuid>`；失败时把可读原因放进 exception.message。 */
    fun import(context: Context, uri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver

        // 先取边界，超大图按 2 的幂降采样，避免 decode 全图 OOM。
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // inJustDecodeBounds=true 时 decodeStream 必定返回 null，
        // MUST NOT 把它的返回值当成「流是否打开成功」来判断。
        val probe = resolver.openInputStream(uri) ?: error("读不到所选文件，请重新选择")
        probe.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "不是有效的 PNG 图片" }
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        require(maxSide <= 8192) { "图片过大（最长边 $maxSide），请用 1024 以内的图标 PNG" }
        var sample = 1
        while (maxSide / sample > 2048) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: error("读不到所选文件，请重新选择")
        val src = decoded.copy(Bitmap.Config.ARGB_8888, false)
        if (src !== decoded) decoded.recycle()

        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // ① 透明底校验 + 自带白圆底检测。
        var transparent = 0
        var opaque = 0
        var nearWhite = 0
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = px[y * w + x]
                val a = AColor.alpha(c)
                if (a < 250) transparent++
                if (a > 8) {
                    opaque++
                    val r = AColor.red(c)
                    val g = AColor.green(c)
                    val b = AColor.blue(c)
                    // 近白且低饱和：白圆底/白底，不是彩色图形。
                    if (r > 235 && g > 235 && b > 235 &&
                        maxOf(r, g, b) - minOf(r, g, b) < 22
                    ) nearWhite++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        require(transparent > 0) {
            "请使用透明底 PNG（当前图片没有透明区域），App 不做自动抠图"
        }
        require(maxX >= minX && maxY >= minY) { "图片里没有可见图形" }

        // ② 第 111 批 2A：白圆底 / 大面积白底 MUST 明确拒绝，不做自动抠白。
        //    bbox 接近整图 且 近白像素占非透明像素多数，才判定「自带底」；
        //    两个条件同时满足，避免误伤透明底、图形较小但本身含白色的 logo。
        val bboxSide = maxOf(maxX - minX + 1, maxY - minY + 1).toDouble()
        val coverage = (bboxSide * bboxSide) / (w.toDouble() * h.toDouble())
        val whiteRatio = if (opaque > 0) nearWhite.toDouble() / opaque else 0.0
        require(!(coverage >= 0.80 && whiteRatio >= 0.40)) {
            "检测到白圆底 / 大面积白底：请选透明底纯图形 PNG，别自带圆底，" +
                "App 会自动补 128×128 白圆底"
        }

        // ③ 按非透明 bbox 裁成正方形（居中扩展），避免图形被拉伸变形。
        val side = maxOf(maxX - minX + 1, maxY - minY + 1)
        val cx = (minX + maxX) / 2
        val cy = (minY + maxY) / 2
        val left = (cx - side / 2).coerceIn(0, (w - side).coerceAtLeast(0))
        val top = (cy - side / 2).coerceIn(0, (h - side).coerceAtLeast(0))
        val cropSide = minOf(side, w - left, h - top)
        val glyph = Bitmap.createBitmap(src, left, top, cropSide, cropSide)
        src.recycle()

        // ④ 第 111 批 1A：保留原色。只清掉完全透明像素的 RGB 脏值，
        //    MUST NOT 再把所有 a>0 像素覆写成单一深灰。
        val gp = IntArray(cropSide * cropSide)
        glyph.getPixels(gp, 0, cropSide, 0, 0, cropSide, cropSide)
        for (i in gp.indices) {
            if (AColor.alpha(gp[i]) == 0) gp[i] = 0
        }
        glyph.setPixels(gp, 0, cropSide, 0, 0, cropSide, cropSide)

        // ⑤ 与第 65 批预置资源同构：128×128 白圆底 + 中央 104px 徽记。
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, bg)
        // 104px = tools/build_account_icons.py 的 thumbnail((104,104))；
        // 预制 PNG 实测徽记 bbox 104/128，MUST 与之一致，别退回旧的 72px 缩放。
        val inner = 104
        val pad = (SIZE - inner) / 2
        canvas.drawBitmap(
            glyph, null,
            Rect(pad, pad, SIZE - pad, SIZE - pad),
            Paint(Paint.ANTI_ALIAS_FLAG)
        )
        glyph.recycle()

        val uuid = UUID.randomUUID().toString()
        file(context, uuid).outputStream().use {
            if (!out.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                error("图标写入失败")
            }
        }
        out.recycle()
        "custom:$uuid"
    }

    /** 供 Composable `remember(key) { ... }` 包住，避免每次重组都 decode。 */
    fun load(context: Context, ref: String): ImageBitmap? {
        if (!ref.startsWith("custom:")) return null
        val f = file(context, ref.removePrefix("custom:"))
        if (!f.isFile) return null
        return runCatching {
            BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
        }.getOrNull()
    }

    fun delete(context: Context, ref: String) {
        if (!ref.startsWith("custom:")) return
        runCatching { file(context, ref.removePrefix("custom:")).delete() }
    }
}
