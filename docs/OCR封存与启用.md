# 截图 OCR：主线封存与启用说明（第 156 批）

> 结论（使用者真机确认）：`v0.2.132` 已能提取到文本，但账单本身信息有限，
> 且主要使用支付宝 —— 支付宝文本分享基本可自动入库，OCR 带来的使用提升有限。
> 因此主线**封存能力**：接口保留、运行库不打包、包体回到 KB/MiB 量级。

## 现状（main / v0.2.133）

| 项 | 状态 |
|---|---|
| `core/ocr/OcrEngine.kt`（接口 + 仅草稿护栏） | 保留 |
| `core/ocr/OcrImageInput.kt`（framework 输入，零库依赖） | 保留 |
| `core/ocr/OcrEngineProvider.kt`（唯一启用切换点） | 保留 |
| TextIntakeActivity 的 OCR 分支 + 仅草稿护栏 | 保留 |
| Manifest 的 `image/*` 并列入口 | 保留，点击给出「能力已封存」中文提示 |
| 官方 ppocr-sdk 26 个 `.kt` / `PpOcrV6TinyEngine.kt` / `OcrNativeLoader.kt` | **已移出 main** |
| `onnxruntime-android` / `opencv` 依赖、arm64 单 ABI、`pickFirsts` | **已移出 main** |
| `fetch_ocr_models.sh` / `check_ocr_native_libs.sh` | 脚本保留备用，双 workflow 不再调用 |
| 完整实现、依赖审计、失败留痕、四件套 | 分支 **`archive/screenshot-ocr-full`** |

启用时**不需要**改 Activity / Manifest / 解析规则 / 统计 SQL / 备份格式。

## 启用步骤

1. 从存档分支恢复实现：
   ```bash
   git checkout archive/screenshot-ocr-full -- \
     app/src/main/java/com/paddle/ocr \
     app/src/main/java/com/zwz/offlineledger/core/ocr/PpOcrV6TinyEngine.kt \
     app/src/main/java/com/zwz/offlineledger/core/ocr/OcrNativeLoader.kt \
     app/proguard-rules.pro
   ```
2. `app/build.gradle.kts` 加回 3 个依赖：
   ```kotlin
   implementation("com.microsoft.onnxruntime:onnxruntime-android:1.21.1")
   implementation("com.quickbirdstudios:opencv:4.5.3.0")
   implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
   ```
   并恢复 `ndk { abiFilters += listOf("arm64-v8a") }` 与
   `packaging.jniLibs.pickFirsts`（`libc++_shared.so` / `libopencv_java4.so`）。
3. 双 workflow 重新挂：
   - `bash scripts/fetch_ocr_models.sh`（构建期下载模型 + `sha256sum -c` 校验）
   - `bash scripts/check_ocr_native_libs.sh <apk>`（NEEDED / LOAD 对齐诊断）
4. `check_icon_formats.py` 已有 OpenCV 精确豁免（只允许唯一一行
   `com.quickbirdstudios:opencv:4.5.3.0`），恢复依赖后无需改。
5. `proguard-rules.pro` 的
   `-keep class com.zwz.offlineledger.core.ocr.PpOcrV6TinyEngine { *; }`
   已在 main 预置，反射入口不会被 R8 移除。

`OcrEngineProvider.create()` 用 `Class.forName` 查实现类：
找得到 = 已启用，找不到 = 封存。这是**唯一**切换点。

## 已知限制（存档分支实测，启用前必读）

- `libopencv_java4.so` 的 ELF PT_LOAD Align = `0x1000`（4KB），
  Android 15+ 16KB 页设备上可能加载失败；候选方案见
  `openspec/changes/archive/2026-12-06-add-screenshot-ocr-draft/tasks.md` §14.6。
- 完整包 `v0.2.132` 为 48.81 MiB，较基线增加约 45 MiB。
- 算子级 ONNX 裁剪 / OpenCV 交叉编译仍是二期登记，未实施。
- 模型权重 License、SHA-256、传递依赖审计见 `docs/第三方依赖审计.md`。

## 不变的红线

零新增 `uses-permission`、原图不落盘、识别结果一律降级草稿 +
人工确认、MUST NOT 自动写库、零改表、备份 / 全量 CSV 格式零变化。
封存不影响文本分享与剪贴板记账入口。

## 归档状态（2026-12-06）

change 已归档到 `openspec/changes/archive/2026-12-06-add-screenshot-ocr-draft`；
5 份 delta 按封存后现行口径合入主 spec。本文件仍是启用能力的**单一操作入口**，
存档分支 `archive/screenshot-ocr-full` 是实现与失败留痕的唯一来源。
