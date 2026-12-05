package com.zwz.offlineledger.ui.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zwz.offlineledger.core.icon.IconFormat
import com.zwz.offlineledger.core.icon.IconImagePolicy
import com.zwz.offlineledger.core.icon.IconRefPolicy
import com.zwz.offlineledger.data.local.dao.AccountDao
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
 * 第 152 批：输入开放 **PNG / JPG / WebP**。有 alpha 的图（透明底 PNG / WebP）
 * 走原管道零改动；完全不透明的图（JPG / 不透明 WebP）只允许**纯色 / 近纯色背景**，
 * 由纯 JVM `IconImagePolicy` 抠成透明（含颜色反混合去白边）后再走同一管道。
 * 复杂背景 / 照片 MUST 明确拒绝：白圆底检测不做自动抠白，这里也只抠纯色、不硬抠照片。
 * 输出契约不变：仍是 128×128 白圆底 + 104px 透明徽记的 `uuid.png`。
 *
 * 有 alpha 路径只收**透明底 PNG / WebP**，并且 MUST NOT 自带白圆底：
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
 * 第 153 批：同一 `custom:` 引用可给多个账户复用；删文件 MUST 走
 * `deleteIfUnused` 引用计数出口，MUST NOT 再无条件删。
 *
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

        // 第 152 批：只读一次字节，EXIF / bounds / decode 共用，
        // 避免部分 ContentProvider 多次 openInputStream 返回不同内容。
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("读不到所选文件，请重新选择")
        require(bytes.size <= IconImagePolicy.MAX_BYTES) { "文件过大，请压缩后导入（上限 12MB）" }
        val fmt = IconImagePolicy.detectFormat(bytes)
        require(fmt != IconFormat.UNSUPPORTED) { "不支持的图片格式，请用 PNG / JPG / WebP" }
        val orientation = IconImagePolicy.exifOrientation(bytes)

        // 先取边界，超大图按 2 的幂降采样，避免 decode 全图 OOM。
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // inJustDecodeBounds=true 时 decodeByteArray 必定返回 null，
        // MUST NOT 把它的返回值当成「流是否打开成功」来判断。
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "不是有效的 PNG / JPG / WebP 图片" }
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        require(maxSide <= 8192) { "图片过大（最长边 $maxSide），请用 1024 以内的图标图片" }
        var sample = 1
        while (maxSide / sample > 2048) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: error("图片解码失败，请换一张")
        // 第 152 批真机修复：无 alpha 路径要 src.setPixels 写回抠图结果，
        // copy 的第二参数 MUST 为 true（mutable），否则抛 IllegalStateException
        // "Bitmap is immutable"，表现为「除透明底 PNG 外全部导入失败」。
        val src = applyOrientation(decoded.copy(Bitmap.Config.ARGB_8888, true), orientation)
        if (src !== decoded) decoded.recycle()

        val w = src.width
        val h = src.height
        var px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // 第 152 批：两条路径。
        //   已有 alpha（透明底 PNG / WebP）→ 原管道逐像素零改动；
        //   完全不透明（JPG / 不透明 WebP）→ 估纯色背景 → 抠成透明 + 去白边 → 写回。
        val hasInputAlpha = IconImagePolicy.countTransparent(px) > 0
        if (!hasInputAlpha) {
            val bg = IconImagePolicy.estimateSolidBackground(px, w, h)
                ?: error("背景太复杂，请换纯色背景图，或用透明底 PNG / WebP；App 只抠纯色背景")
            val cut = IconImagePolicy.removeSolidBackground(px, w, h, bg)
            src.setPixels(cut, 0, w, 0, 0, w, h)
            px = cut
            require(IconImagePolicy.countTransparent(cut) > 0) {
                "没识别出图形，请换纯色背景或透明底图"
            }
        }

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
            "请使用透明底 PNG / WebP，或纯色底 JPG（当前图片没有可见图形）"
        }
        require(maxX >= minX && maxY >= minY) { "图片里没有可见图形" }

        // ② 第 111 批 2A：白圆底 / 大面积白底 MUST 明确拒绝，不做自动抠白。
        //    bbox 接近整图 且 近白像素占非透明像素多数，才判定「自带底」；
        //    两个条件同时满足，避免误伤透明底、图形较小但本身含白色的 logo。
        //    第 152 批：只针对「原图自带 alpha」路径；无 alpha 路径的白底已被抠掉，
        //    MUST NOT 再套一次，否则正常的「白底彩色 logo」会被误拒。
        if (hasInputAlpha) {
            val bboxSide = maxOf(maxX - minX + 1, maxY - minY + 1).toDouble()
            val coverage = (bboxSide * bboxSide) / (w.toDouble() * h.toDouble())
            val whiteRatio = if (opaque > 0) nearWhite.toDouble() / opaque else 0.0
            require(!(coverage >= 0.80 && whiteRatio >= 0.40)) {
                "检测到白圆底 / 大面积白底：请选透明底纯图形 PNG，别自带圆底，" +
                    "App 会自动补 128×128 白圆底"
            }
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
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = { t -> Result.failure<String>(IllegalArgumentException(friendlyImportError(t), t)) }
    )

    /**
     * 第 152 批真机修复：Android 系统异常（如 immutable bitmap / OOM）是英文或 null，
     * 直接显示等于「没有失败原因」。业务校验文案已是中文就原样保留，
     * 其余一律包装成中文可读提示，原始异常挂在 cause 上便于排查。
     */
    private fun friendlyImportError(t: Throwable): String {
        val raw = t.message
        return when {
            raw != null && raw.any { it in '\u4e00'..'\u9fff' } -> raw
            raw != null -> "导入失败（$raw）。请换透明底 PNG / WebP，或纯色背景图片"
            else -> "导入失败，请换透明底 PNG / WebP，或纯色背景图片"
        }
    }

    /**
     * 第 152 批：EXIF 方向校正，在抠背景 / bbox 之前应用。
     * orientation 1 直接返回原 bitmap，MUST NOT 无谓复制。
     */
    private fun applyOrientation(src: Bitmap, orientation: Int): Bitmap {
        if (orientation == 1) return src
        val m = Matrix()
        when (orientation) {
            2 -> m.postScale(-1f, 1f)
            3 -> m.postRotate(180f)
            4 -> m.postScale(1f, -1f)
            5 -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            6 -> m.postRotate(90f)
            7 -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            8 -> m.postRotate(270f)
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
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

    /**
     * 第 153 批：降为 private。调用方 MUST NOT 再直接删文件 —— 共享后
     * 无条件删会让其他账户的图标变空白。唯一出口是 deleteIfUnused。
     */
    private fun delete(context: Context, ref: String) {
        if (!ref.startsWith("custom:")) return
        runCatching { file(context, ref.removePrefix("custom:")).delete() }
    }

    /**
     * 第 153 批：删除自定义图标文件的**唯一出口**。
     *
     * 落库成功之后再调：此时 `dao.all()` 读到的已是「换完 / 删完」的最新状态，
     * 没有「查时还在用、保存后换了」的竞态窗口。`all()` 不带归档过滤，
     * 已归档账户仍算引用（取消归档后图标不空白）。
     *
     * 三个调用点：账户编辑保存成功、删除账户成功、图标管理页单删/批量清理。
     */
    suspend fun deleteIfUnused(context: Context, ref: String, dao: AccountDao) {
        if (!ref.startsWith("custom:")) return
        val allIconRefs = dao.all().map { it.iconRef }
        if (IconRefPolicy.shouldDelete(ref, allIconRefs)) {
            delete(context, ref)
        }
    }
}
