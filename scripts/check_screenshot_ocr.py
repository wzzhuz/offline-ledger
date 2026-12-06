#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 154 批：截图 OCR 静态契约（双 workflow）。

正面锁：第三个 image/* 分享入口、可替换引擎接口、零权限零落盘读取、
ABI 级裁剪、构建期模型下载与 SHA 校验、依赖审计、版本单一真相。
反面主动拦：多图 / 相册选图 / 落盘 / 网络权限 / 运行时下载 /
OCR 源自动落库 / 改表 / 改备份格式 / 换模型档位。
"""
import re
import sys
from pathlib import Path
from version_contract import EXPECTED_VERSION, gradle_matches

BASE = Path(__file__).resolve().parents[1]


def C(p):
    q = BASE / p
    return q.read_text(encoding="utf-8") if q.is_file() else ""


def main():
    e = []
    manifest = C("app/src/main/AndroidManifest.xml")
    strings = C("app/src/main/res/values/strings.xml")
    gradle = C("app/build.gradle.kts")
    activity = C("app/src/main/java/com/zwz/offlineledger/ui/intake/TextIntakeActivity.kt")
    core = "".join(C("app/src/main/java/com/zwz/offlineledger/core/ocr/" + n)
                   for n in ("OcrEngine.kt", "OcrImageInput.kt",
                             "PpOcrV6TinyEngine.kt", "OcrNativeLoader.kt"))
    fetcher = C("scripts/fetch_ocr_models.sh")
    audit = C("docs/第三方依赖审计.md")
    wfs = [C(".github/workflows/build.yml"), C(".github/workflows/release.yml")]

    # ---- 正面 ----
    for k in ['android:mimeType="image/*"', "@string/ocr_intake_label",
              "android.intent.action.SEND"]:
        if k not in manifest:
            e.append("Manifest 缺截图分享入口锚点：" + k)
    if 'name="ocr_intake_label"' not in strings:
        e.append("strings.xml 缺 ocr_intake_label")
    for k in ["OcrSourcePolicy.SOURCE_OCR", "ocrForcedManual", "startOcr(): Unit",
              "OcrImageInput.read", "PpOcrV6TinyEngine", "ResultBanner(", "ocrMode"]:
        if k not in activity:
            e.append("TextIntakeActivity 缺 OCR 分支锚点：" + k)
    for k in ["interface OcrEngine", "fun mayAutoCommit", "isForcedManual",
              "contentResolver.openInputStream", "BitmapFactory.decodeStream",
              "class PpOcrV6TinyEngine", "EngineConfig(numThreads",
              "OcrNativeLoader.ensure", "System.loadLibrary(CXX_SHARED)",
              "System.loadLibrary(OPENCV)"]:
        if k not in core:
            e.append("core/ocr 缺锚点：" + k)
    for k in ["arm64-v8a", "onnxruntime-android:1.21.1",
              "com.quickbirdstudios:opencv:4.5.3.0", "pickFirsts",
              "libc++_shared.so"]:
        if k not in gradle:
            e.append("build.gradle.kts 缺 OCR 依赖 / ABI 锚点：" + k)
    for k in ["2ba1506c0380b8f0b03dd142459aac66d4421f6c",
              "2612ab37152ae0a677521bae4e1e3d4fb4cf7c30",
              "sha256sum -c", "inference.onnx", "inference.yml"]:
        if k not in fetcher:
            e.append("fetch_ocr_models.sh 缺 pinned commit / SHA 校验锚点：" + k)
    for k in ["onnxruntime-android", "quickbirdstudios", "PaddleOCR",
              "apache-2.0", "SHA-256", "传递依赖"]:
        if k not in audit.lower() and k not in audit:
            e.append("依赖审计文档缺项：" + k)
    for wf in wfs:
        for k in ["fetch_ocr_models.sh", "check_screenshot_ocr.py",
                  "check_ocr_native_libs.sh"]:
            if k not in wf:
                e.append("workflow 未挂第 154 批步骤：" + k)
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")

    # ---- 反面（限定范围，避免误伤 vendor 的官方 SDK 源码）----
    # 先剥行注释：Kotlin 注释里写「MUST NOT 写 cacheDir / filesDir」是
    # 契约说明，不是真的落盘调用，不剥会自误报（第 2 次自误报教训）。
    def strip_comments(text):
        out = []
        for line in text.splitlines():
            st = line.lstrip()
            if st.startswith("*") or st.startswith("/*") or st.startswith("//"):
                continue
            out.append(line.split("//", 1)[0])
        return "\n".join(out)

    banned = ["ACTION_SEND_MULTIPLE", "READ_MEDIA_IMAGES", "POST_NOTIFICATIONS",
              "MediaStore.Images", "cacheDir", "filesDir", "okhttp", "retrofit",
              "firebase", "umeng", "modelDownload", "downloadModel"]
    for scope_name, scope in [("TextIntakeActivity", activity),
                              ("core/ocr", core),
                              ("Manifest", manifest)]:
        scope = strip_comments(scope)
        for k in banned:
            if k in scope:
                e.append("%s 出现被禁锚点：%s" % (scope_name, k))
    for k in ["small/det", "medium", "tesseract", "-large-"]:
        if k in fetcher.lower():
            e.append("fetch_ocr_models.sh 疑似换了模型档位：" + k)
    # Kotlin 块注释可嵌套：KDoc 里出现 image/* 会把 /* 当新一层，
    # 从该行起整个文件后半部被吞进注释，表现为「所有顶层函数 unresolved」。
    # 第 154 批首轮 CI 真实踩过，落成反面锚点。
    for ln in activity.splitlines():
        st = ln.lstrip()
        if st.startswith("/**") and "image/*" in ln:
            e.append("KDoc 含 image/* 会触发 Kotlin 嵌套块注释，改用「图片」")
            break
    if "version = 15" in C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt"):
        e.append("AppDatabase.version 被改，违反零改表")
    # 第 155 批：官方 OpenCVUtils.init() 会吞掉 UnsatisfiedLinkError，
    # MUST NOT 再作为加载入口；错误提示 MUST 带完整 cause。
    # 反面检查 MUST 先剥注释：Kotlin 注释里写「MUST NOT 再用
    # OpenCVUtils.init()」「上一版 take(60)」是留痕说明，不是残留调用。
    core_clean = strip_comments(core)
    if "OpenCVUtils.init" in core_clean:
        e.append("core/ocr 仍用会吞异常的 OpenCVUtils.init()")
    if "take(60)" in core_clean:
        e.append("friendlyError 仍截断 cause（take(60)）")
    if "OpenCV 本地库不可用" in strip_comments(activity) + core_clean:
        e.append("残留无 cause 的固定中文失败提示")

    if e:
        print("check_screenshot_ocr: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_screenshot_ocr: PASS（image/* 并列入口 / 可替换引擎 / 零落盘 / "
          "ABI 裁剪 / 构建期 SHA 校验 / 双 workflow / 反面锚点零残留）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
