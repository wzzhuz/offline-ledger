#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 152 批：自定义账户图标导入格式扩展（PNG / JPG / WebP）静态契约。

正面锁三种 MIME、纯 JVM 策略对象、EXIF 手写解析、纯色背景抠图与去白边、
纯 JVM 单测、输出仍为 uuid.png；反面主动拦「image/png 独占」「导入 PNG 按钮」
「引入 exifinterface / 抠图库」「破坏 128/104 同构」「删透明底校验」。
"""
from version_contract import EXPECTED_VERSION, gradle_matches
import pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MAIN = "app/src/main/java/com/zwz/offlineledger/"
TEST = "app/src/test/java/com/zwz/offlineledger/"

def read(p): return (ROOT / p).read_text(encoding="utf-8")

def main():
    e = []
    custom = read(MAIN + "ui/assets/AccountCustomIcons.kt")
    assets = read(MAIN + "ui/assets/AssetsScreen.kt")
    manage = read(MAIN + "ui/assets/AccountIconManageScreen.kt")
    facts = read(MAIN + "core/AppFacts.kt")
    policy = read(MAIN + "core/icon/IconImagePolicy.kt")
    gradle = read("app/build.gradle.kts")
    test = read(TEST + "core/icon/IconImagePolicyTest.kt")

    # ---- 1. 输入格式三选一 ----
    for k in ['arrayOf("image/png", "image/jpeg", "image/webp")',
              '"导入图片"', "本机图标", "纯色底 JPG", "复杂背景"]:
        if k not in assets:
            e.append("AssetsScreen 缺第 152 批锚点：" + k)
    if "导入图片添加" not in manage:
        e.append("AccountIconManageScreen 空态 MUST 改为「导入图片」")
    for bad in ['launch(arrayOf("image/png"))', '"导入 PNG"',
                '"预置 / 本机 PNG / 自动"', "不做自动抠图"]:
        if bad in assets:
            e.append("AssetsScreen MUST NOT 残留旧 PNG 独占文案：" + bad)
    if '"导入 PNG"' in manage:
        e.append("管理页空态 MUST NOT 残留「导入 PNG」")

    # ---- 2. 导入器双路径 ----
    for k in ["IconImagePolicy", "detectFormat", "exifOrientation",
              "estimateSolidBackground", "removeSolidBackground",
              "countTransparent", "setPixels(cut", "MAX_BYTES",
              "Matrix", "IconFormat.UNSUPPORTED", "hasInputAlpha",
              "Bitmap.CompressFormat.PNG", "$uuid.png", "val inner = 104",
              "require(transparent > 0)", "coverage >= 0.80",
              "whiteRatio >= 0.40"]:
        if k not in custom:
            e.append("AccountCustomIcons 缺第 152 批锚点：" + k)
    for bad in ["0.56f", "SIZE * 0.56", "GLYPH_R"]:
        if bad in custom:
            e.append("AccountCustomIcons MUST NOT 残留旧口径：" + bad)
    # 第 152 批真机修复：setPixels 写回必须基于 mutable bitmap，
    # copy(..., false) 会让「除透明底 PNG 外全部导入失败」。
    if "decoded.copy(Bitmap.Config.ARGB_8888, true)" not in custom:
        e.append("MUST 用 mutable copy(ARGB_8888, true)，否则 setPixels 抛 immutable 异常")
    if "decoded.copy(Bitmap.Config.ARGB_8888, false)" in custom:
        e.append("MUST NOT 残留 immutable copy(ARGB_8888, false)")
    if "friendlyImportError" not in custom:
        e.append("MUST 把系统英文异常包装成中文可读原因")
    if "Toast.makeText(context, msg, Toast.LENGTH_LONG).show()" not in assets:
        e.append("导入失败 MUST 弹 Toast，确保使用者看得到原因")
    if "import android.widget.Toast" not in assets:
        e.append("AssetsScreen 缺 Toast import")

    # ---- 3. 纯 JVM 策略对象（零新增依赖） ----
    for k in ["package com.zwz.offlineledger.core.icon",
              "object IconImagePolicy", "TAG_ORIENTATION = 0x0112",
              "CONSISTENCY = 0.85", "MAX_BYTES", "颜色反混合",
              "fun detectFormat", "fun exifOrientation", "fun countTransparent",
              "fun estimateSolidBackground", "fun removeSolidBackground"]:
        if k not in policy:
            e.append("IconImagePolicy 缺: " + k)
    if "import android" in policy or "androidx" in policy:
        e.append("IconImagePolicy MUST 纯 JVM、无 Android 依赖")
    # 只查真实依赖行，跳过「不引入 Coil/Glide」这类说明性注释。
    import re
    deps = [ln for ln in gradle.splitlines()
            if ln.strip().startswith("implementation(")]
    for bad in ["exifinterface", "coil", "glide", "mlkit"]:
        if any(bad in ln.lower() for ln in deps):
            e.append("MUST NOT 引入图像 / EXIF 库：" + bad)
    # 第 154 批：截图 OCR 明确引入 OpenCV 做前后处理（本地推理、零网络）。
    # 只允许唯一一行固定坐标；图标导入器 MUST NOT 复用它，避免第 152 批
    # 「零新增图像库」边界被悄悄绕过去。
    opencv_lines = [ln for ln in deps if "opencv" in ln.lower()]
    if len(opencv_lines) > 1 or any(
        "com.quickbirdstudios:opencv:4.5.3.0" not in ln for ln in opencv_lines
    ):
        e.append("OpenCV 只允许第 154 批 OCR 的固定坐标一行")
    if re.search(r'implementation\("androidx\.exifinterface', gradle):
        e.append("MUST NOT 引入 androidx.exifinterface")
    if "import androidx.exifinterface" in custom or "ExifInterface" in custom:
        e.append("导入器 MUST NOT 用 androidx.exifinterface")
    if "import org.opencv" in custom:
        e.append("图标导入器 MUST NOT 用 OpenCV（第 154 批只允许 OCR 适配层用）")

    # ---- 4. 单一真相文案如实反映边界 ----
    for k in ["透明底纯图形 PNG / WebP 直接导入", "纯色底 JPG",
              "复杂背景会被拒绝", "104px", "128×128",
              "导入图标不进加密主备份"]:
        if k not in facts:
            e.append("AppFacts 图标规格缺: " + k)
    for bad in ["只收透明底纯图形 PNG", "不做自动抠图"]:
        if bad in facts:
            e.append("AppFacts MUST NOT 残留旧格式/抠图说法：" + bad)
    if "import android" in facts or "androidx" in facts:
        e.append("AppFacts MUST 保持纯 JVM")

    # ---- 5. 纯 JVM 单测 ----
    for k in ["class IconImagePolicyTest", "detectFormatCoversThreeFormats",
              "exifOrientationReadsIfd0Tag0112",
              "estimateSolidBackgroundAcceptsJpegNoiseAndRejectsGradient",
              "removeSolidBackgroundClearsEdgeAndKeepsInput"]:
        if k not in test:
            e.append("IconImagePolicyTest 缺: " + k)

    # ---- 6. 双 workflow 与版本 ----
    for wf in [".github/workflows/build.yml", ".github/workflows/release.yml"]:
        if "check_icon_formats.py" not in read(wf):
            e.append("workflow 未挂 check_icon_formats.py：" + wf)
    if not gradle_matches():
        e.append("版本号未升 " + EXPECTED_VERSION)

    if e:
        for x in e:
            print("  FAIL", x)
        print("check_icon_formats: %d 项失败" % len(e))
        return 1
    print("check_icon_formats: PASS（PNG/JPG/WebP / 纯色抠图去白边 / "
          "EXIF 零依赖 / 输出仍 uuid.png / 双 workflow / 版本 " + EXPECTED_VERSION + "）")
    return 0

if __name__ == "__main__":
    sys.exit(main())
