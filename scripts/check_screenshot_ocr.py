#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 156 批：主线 OCR 封存契约（双 workflow）。

与第 154/155 批不同：main 不再打包任何 OCR 运行库与实现，
只保留接口 / 护栏 / 分享入口 / 唯一切换点。

正面锁：接口能力、仅草稿护栏、封存提示、启用文档、版本单一真相。
反面锁：MUST NOT 把依赖 / vendor 实现 / 模型下载步骤带回主线。
完整实现保存在分支 archive/screenshot-ocr-full。
"""
import sys
from pathlib import Path
from version_contract import gradle_matches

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
                   for n in ("OcrEngine.kt", "OcrImageInput.kt", "OcrEngineProvider.kt"))
    enable_doc = C("docs/OCR封存与启用.md")
    wfs = [C(".github/workflows/build.yml"), C(".github/workflows/release.yml")]
    ocr_dir = BASE / "app/src/main/java/com/zwz/offlineledger/core/ocr"

    # ---- 正面：接口能力仍在 ----
    for k in ['android:mimeType="image/*"', "@string/ocr_intake_label",
              "android.intent.action.SEND"]:
        if k not in manifest:
            e.append("Manifest 缺截图分享入口锚点：" + k)
    if 'name="ocr_intake_label"' not in strings:
        e.append("strings.xml 缺 ocr_intake_label")
    for k in ["OcrSourcePolicy.SOURCE_OCR", "ocrForcedManual", "startOcr(): Unit",
              "OcrImageInput.read", "OcrEngineProvider.create", "SEALED_MESSAGE",
              "ResultBanner(", "ocrMode", "OcrEngine?"]:
        if k not in activity:
            e.append("TextIntakeActivity 缺 OCR 接口分支锚点：" + k)
    for k in ["interface OcrEngine", "fun mayAutoCommit", "isForcedManual",
              "contentResolver.openInputStream", "BitmapFactory.decodeStream",
              "const val IMPL_CLASS", "const val SEALED_MESSAGE",
              "fun create(context: Context): OcrEngine?", "Class.forName"]:
        if k not in core:
            e.append("core/ocr 缺接口 / 切换点锚点：" + k)
    for f in ["OcrEngine.kt", "OcrImageInput.kt", "OcrEngineProvider.kt"]:
        if not (ocr_dir / f).is_file():
            e.append("core/ocr 缺接口文件：" + f)
    if "截图识别能力已封存" not in core:
        e.append("封存提示文案缺失")
    for k in ["archive/screenshot-ocr-full", "onnxruntime-android:1.21.1",
              "com.quickbirdstudios:opencv:4.5.3.0", "fetch_ocr_models.sh",
              "PpOcrV6TinyEngine.kt", "OcrNativeLoader.kt", "SHA-256"]:
        if k not in enable_doc:
            e.append("启用文档缺步骤锚点：" + k)
    for wf in wfs:
        if "check_screenshot_ocr.py" not in wf:
            e.append("workflow 未挂封存契约脚本")
    if not gradle_matches():
        e.append("gradle 版本号与 version_contract 不一致")

    # ---- 反面：主线 MUST NOT 带回运行库 ----
    for k in ["onnxruntime-android", "com.quickbirdstudios:opencv",
              "kotlinx-coroutines-android:1.9.0", "pickFirsts", "abiFilters"]:
        if k in gradle:
            e.append("build.gradle.kts 出现已封存的 OCR 依赖 / 配置：" + k)
    if (BASE / "app/src/main/java/com/paddle").exists():
        e.append("主线残留 vendor 的 com.paddle.ocr 实现目录")
    for f in ["PpOcrV6TinyEngine.kt", "OcrNativeLoader.kt"]:
        if (ocr_dir / f).is_file():
            e.append("主线残留 OCR 实现文件：" + f)
    for wf in wfs:
        for k in ["bash scripts/fetch_ocr_models.sh",
                  "bash scripts/check_ocr_native_libs.sh"]:
            if k in wf:
                e.append("workflow 仍挂已封存的模型下载 / native 诊断步骤")
    # 脚本本身保留，供启用时复用
    for f in ["scripts/fetch_ocr_models.sh", "scripts/check_ocr_native_libs.sh"]:
        if not (BASE / f).is_file():
            e.append("启用备用脚本被删：" + f)
    # 护栏不随封存退化
    clean = "\n".join(l.split("//", 1)[0] for l in activity.splitlines())
    if "OcrSourcePolicy.mayAutoCommit" not in clean:
        e.append("仅草稿护栏被删")
    for k in ["READ_MEDIA_IMAGES", "ACTION_SEND_MULTIPLE", "MediaStore.Images",
              "cacheDir", "filesDir"]:
        if k in clean:
            e.append("TextIntakeActivity 出现被禁锚点：" + k)
    # 第 158 批权益钱包改表到 15 已获授权；本契约不再锁具体 version，
    # 只防「未登记地升到 24+」（第 201 批已登记 DB 23）。
    if "version = 24" in C("app/src/main/java/com/zwz/offlineledger/data/local/AppDatabase.kt"):
        e.append("AppDatabase.version 出现未登记的后续改表")

    if e:
        print("check_screenshot_ocr: FAIL")
        for x in e:
            print("  - " + x)
        return 1
    print("check_screenshot_ocr: PASS（主线封存 / 接口与护栏保留 / "
          "零 OCR 依赖 / 启用文档齐备 / 双 workflow）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
