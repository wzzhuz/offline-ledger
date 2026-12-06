# 第 154 批 design：截图 OCR 补充与运行库裁剪

## 1. 决策记录

| 项 | 结论 |
|---|---|
| 引擎 | **PP-OCRv6 tiny**（det 1.9 MB + rec 4.4 MB，合计 6.3 MB 官方口径 / 5.95 MiB 同类实测） |
| 裁剪 | **必须做**（使用者本轮明确要求） |
| 结果 | 一律降级草稿 + 人工确认；后续按实际草稿质量再决定升自动落库 |
| 入口 | 分享面板并列独立项「离线账本 · 截图识别」，只收 `image/*` 单张 |
| 范围 | 单张图 → 文本 → 现有解析器 → 草稿，最小闭环 |

**为什么是 C**：能查到具体引擎的同类记账 App 里，花有谱 / 慧铭记账用
PP-OCRv6 tiny 在 19 张支付账单截图上做到「最终金额 10/10、订单号 7/7、
暖态 464ms」，并明确接受比 ML Kit 更大的包体；Veri Fin、BillRecord 用
ML Kit 中文 bundled，但前者是「同构路径 + 最轻集成」的取舍。使用者已选 C，
理由是以后真要升自动落库时字段准确率更稳，且运行库可裁剪。

**修正上轮推荐**：上轮按「纯本地 + Apache-2.0 + 你这张图实测满分」推 Tesseract，
补完同类选型后确认它是少数派（13 张票据 69 字段仅中 49、30 张截图召回 80%
天花板，卡在版面分析）。本批不采用。

## 2. 架构：引擎可替换是硬约束

```
系统分享面板
  ├─ 「离线账本 · 自动记账」  text/plain  ─┐
  └─ 「离线账本 · 截图识别」  image/*   ─┤
                                        ▼
                    TextIntakeActivity（singleTask / 独立 taskAffinity）
                      ├─ extract(): 文本三层兜底（EXTRA_PROCESS_TEXT /
                      │              EXTRA_TEXT / clipData）—— 零改动
                      └─ extractImage(): content:// → ContentResolver
                                        .openInputStream → BitmapFactory
                                        .decodeStream → 内存 Bitmap
                                              ▼
                              OcrEngine.recognize(bitmap): OcrResult
                              interface（纯 JVM 签名，text + 可选 boxes）
                                              ▼
                         PpOcrV6TinyEngine（Android 侧实现，异步后台线程）
                                              ▼
                        result.text → TextIntakeInspector.from(...)
                                              ▼
                          预填草稿（manualMode = true）+ 人工确认
```

- `OcrEngine` 放在 `core/ocr/`，接口本身不含 Android / ONNX 类型，便于纯 JVM
  断言与后续换引擎；`PpOcrV6TinyEngine` 是唯一含 native 调用的实现类。
- `TextIntakeActivity` 只认 `String`；`OcrResult.boxes` 本批**只透传不消费**，
  为后续「用坐标区分实付 / 优惠 / 退款标签」留口子，MUST NOT 本批就做解析。
- `extract()` 文本链路一行不改，保证第 86/88/101/102/130 批回归零变化。

## 3. 输入链路：零权限、零落盘

- Manifest 在 `TextIntakeActivity` 内**新增第三个 intent-filter**：
  `ACTION_SEND` + `image/*` + `android:label="@string/ocr_intake_label"`，
  与既有两个文本 filter 并列；`android:exported="true"`、
  `excludeFromRecents="true"`、`taskAffinity` 沿用。
- 分享方通过 `FLAG_GRANT_READ_URI_PERMISSION` 授予每-URI 临时读权限；
  接收侧用 `ContentResolver.openInputStream(uri)` → `BitmapFactory.decodeStream`。
  **MUST NOT** 用 `Uri.fromFile`、MUST NOT 复制到 `cacheDir` / `filesDir`、
  MUST NOT 申请 `READ_MEDIA_IMAGES`（URI 临时授权本身就是权限来源）。
- 读入尺寸上限：按 `inSampleSize` 降采样到长边 ≤1600px，避免 1080×2400
  长截图吃满内存；MUST 保留原图方向（EXIF 不再单独处理，截图通常无 EXIF，
  与第 152 批图标导入口径不同）。
- 识别结束后 Bitmap / 会话 / 中间数组全部释放；MUST NOT 保留原图引用。
  识别页沿用应用锁：`AppLockScreen` 解锁后才渲染原文，锁屏期间不发起 OCR。
- 多图 `ACTION_SEND_MULTIPLE` 不注册；相册选图入口不新增。

## 4. 裁剪方案（本批重点）

### 4.1 裁剪清单

| # | 动作 | 验收 |
|---|---|---|
| 1 | `ndk { abiFilters += listOf("arm64-v8a") }` | 产物只含 `arm64-v8a`；32 位设备不再出包（见 §8 登记） |
| 2 | ~~按 ONNX 图裁算子~~ → **二期登记**（见 §11） | 本批不实施 |
| 3 | ~~OpenCV 交叉编译只留 core/imgproc~~ → **二期登记**（见 §11） | 本批不实施 |
| 4 | 固定上游 PP-OCRv6 tiny det / rec 权重，**不做微调、不换 small/medium** | 权重 SHA-256 登记在依赖审计文档 |
| 5 | release 已有 `isMinifyEnabled` / `isShrinkResources`，本批继续开启 | R8 规则覆盖 JNI 反射入口，不裁掉 native 注册 |
| 6 | 关闭 CPU arena；每请求释放会话与图片；大图串行处理 | 请求结束后保留内存下降（同类实测：暖态由 ~464ms 升到 578/586ms，接受该代价） |
| 7 | 16KB ELF LOAD / RELRO / 未压缩 JNI ZIP 对齐静态检查 | 全部打包的 arm64 `.so` 通过检查 |

### 4.2 体积口径澄清（踩坑 §4.4 核查不实）

三个数字**口径互不相同，MUST NOT 直接相加减**：

- `52.84 MiB`：实验空 App（arm64、debug、未裁剪、未 R8）相对 2.24 MiB 基线的
  **增量**，其中模型 6.01 MiB、ONNX/OpenCV/C++ native 41.92 MiB。
- `20.44 MiB`：同类记账 App 裁剪后的**独立研究 APK 整包**（含其自身 App 基线），
  不是「增量」，也不是本项目 release 产物。
- 本项目 `v0.2.130` release APK 基线：以实现轮实测为准，MUST NOT 沿用聊天记录
  里的约数当契约值。

**本批目标（修订）**：实现轮如实实测 `v0.2.131` relative `v0.2.130` 的增量并写入
`tasks.md` 回填。使用者已确认裁剪口径降级，**设计阶段 MUST NOT 承诺 `~20 MiB`
或其它数字**；若明显高于同类裁剪后研究包，如实登记并由使用者决定是否接受，
MUST NOT 靠删失败样例或降模型精度美化。

### 4.3 裁剪回归

**修订（使用者确认）**：手上只有 1 张真实截图，凑不出 19 张图集，
38 次逐项回归本批不做。改为「1 张 `-¥0.18` 截图 + 缩放 / 模糊 / 反色
变体」做本地冒烟；19 张支付账单图集与坐标级回归留后续真机批次。
MUST NOT 以删失败样例提高成绩；不因裁剪改动上层解析规则。

## 5. 只到草稿：怎么锁死

- `extractImage()` 产出 `source = "ocr"`；`TextIntakeActivity` 见到该 source
  SHALL 置 `manualMode = true`，并把 `autoCommitStarted` 置为已消费，
  **MUST NOT 调用 `triggerAutoCommit`**。
  即便 `TextIntakeInspector` 判定 `readyForAutoCommit = true` 也不放行。
- 草稿页 SHALL 并列展示「识别原文（可展开）」与「解析出的字段」，
  金额 MUST 由人在数字键盘确认；`ExtraAmountRules` 做整数分校验，
  OCR 常见污染（小数点丢失 `0.18`→`018`、负号丢失、逗号/句点混淆、
  `¥` 吞并数字）MUST NOT 被解析器猜值补齐，缺项一律留空并提示手填。
- 分享两次只形成一份草稿：沿用既有 `records(importSource, sourceId)` 去重，
  OCR 源复用既有 `importSource + 文本订单号` 去重口径（见 §11 修订）
  （同一张图重复分享时间戳不同会绕过去重）。
- 草稿保存 / 撤销链路复用 `lifecycleScope` 与既有 Repository 事务，零改动。

## 6. 隐私与依赖审计

- 新增依赖是实现轮 MUST 登记在 `docs/第三方依赖审计.md`：
  **坐标 / 版本 / commit / License / 传递依赖 / 是否含网络客户端**。
  至少覆盖：PaddleOCR Android SDK（源码 Apache-2.0，固定 commit）、
  ONNX Runtime Android（Apache-2.0，裁剪构建）、
  OpenCV Android（Apache-2.0，仅 core/imgproc）、
  PP-OCRv6 tiny det / rec 权重（**License 单独核查，MUST NOT 默认按 SDK
  的 Apache-2.0 外推**）。
- `check_manifest_privacy.py` 的 `ALWAYS_FORBIDDEN_DEPS` / `GATED_DEPS`
  本批不改名单；新增 `check_screenshot_ocr.py` MUST 主动反面拦截
  `INTERNET`、`READ_MEDIA_IMAGES`、无障碍服务、通知权限、
  `okhttp` / `retrofit` / `firebase` / `umeng` 等网络或回传依赖、
  运行时模型下载。
- 权限清单仍只有 `USE_BIOMETRIC`；`allowBackup=false`、数据库备份排除、
  `excludeFromRecents` 全部零改动。

## 7. 静态契约（实现轮新增 `check_screenshot_ocr.py`，挂双 workflow）

**正面锚点**：`ocr_intake_label` / `ACTION_SEND` + `image/*` 第三个 filter /
`OcrEngine` / `PpOcrV6TinyEngine` / `ContentResolver.openInputStream` /
`BitmapFactory.decodeStream` / `abiFilters` / `arm64-v8a` /
ONNX 算子裁剪配置 / OpenCV core+imgproc / 38 次回归断言 /
`manualMode = true` / `ExtraAmountRules` / `0.2.131` / 依赖审计文档。

**反面锚点（主动拦）**：`ACTION_SEND_MULTIPLE`、相册选图、
`cacheDir` / `filesDir` 写图、MediaStore 写入、`Intent.EXTRA_STREAM` 落盘、
OCR 源触发 `triggerAutoCommit`、`READ_MEDIA_IMAGES` / `INTERNET` /
无障碍 / `POST_NOTIFICATIONS`、云端 / 第三方 AI / 视觉模型、
运行时模型下载、`TextIntakeRules` 被改、`AppDatabase.version` 被改、
备份 DTO / 全量 CSV 表头被改、模型换成 small / medium。

第 150/152 批教训：边界翻转时旧口径要同时进反面断言，防「改了没改干净」。

## 8. 不改清单与兼容登记

**不改**：解析规则与覆盖层、严格充分条件、草稿页选择器、去重 / 撤销、
统计 SQL / 余额引擎 / `SUM(amountCents)`、`AppDatabase.version = 14`、
备份 DTO / 全量 CSV / `.icons.zip`、4 Tab、三条铁律、既有文本入口、
第 152/153 批图标链路、关于页四块结构与案例内容。

**兼容登记**：本批为压体积只出 `arm64-v8a`。项目此前全架构打包，改单 ABI
意味着 32 位设备不再出包；使用者当前设备为 arm64，自用场景成立。
若后续有 32 位设备需求，MUST 单独决策并重新实测体积，MUST NOT 悄悄加回。

**语义遗留**：截图「奖励返还 -¥0.18」中银行用负号表示入账金额为负，
算「收入 0.18」还是「支出冲减」属记账语义，不是 OCR 问题。本批只带出
原文与金额草稿，方向由人在草稿页决定，MUST NOT 自动判定、MUST NOT 与
第 150 批中奖返款联动。

## 9. 后续观测预留（本批不实现）

使用者明确「后续发现草稿质量很高、基本不需要修改再做成自动落库」。
实现轮可预留一个**本地、不上传、无 UI** 的口径：草稿保存时记录「本次 OCR
草稿被用户改动的字段数 / 比例」，仅存本机偏好，供将来判断是否有条件升
自动落库或换引擎。本批 MUST NOT 实现统计 UI、MUST NOT 因此放宽门槛。

## 10. 出包

版本 `0.2.130` → `0.2.131`（`app/build.gradle.kts` 与
`scripts/version_contract.py` 同步，其余脚本零 `0.2.x` 字面量）；
零改表可直接覆盖安装，装前仍建议导出备份；Release body MUST NOT 写
「必须卸载重装」。push CI 与 release 全绿后上传坚果云
`/my-apps/offline-ledger-releases/`。

## 11. 实现口径修订（2026-12-06，使用者确认后；覆盖前文对应条款）

使用者在「素材你直接联网查找资料」后确认两条推荐，本批据以修订：

### 11.1 素材来源与官方 SDK（补上四件套原先漏写的一节）

四件套初版写了「依赖审计 / 裁剪回归」，却没写模型与推理封装从哪来。实查结论：

- **前后处理不自己写**：`PaddlePaddle/PaddleOCR` main 分支
  `deploy/ppocr-android/ppocr-sdk/src/main/java/` 共 26 个 `.kt`（Apache-2.0），
  原样 vendor 进 `app/src/main/java/com/paddle/ocr/`，包名不变。
  公开 API `PaddleOCR.create(context, config, engineConfig, detModelAssetPath,
  recModelAssetPath, recConfigAssetPath)` + `suspend recognize(ByteArray)`。
- **模型 CI 构建期下载，不进 git**：`scripts/fetch_ocr_models.sh` 从
  HuggingFace 的 pinned commit 下 4 个文件到 `app/src/main/assets/models/`，
  `sha256sum -c` 逐文件校验；`.gitignore` 排除该目录。运行时 MUST NOT 下载。
- 4 个文件的尺寸 / SHA-256 / License / 传递依赖见 `docs/第三方依赖审计.md`。
  沙盒本地出网白名单只有 GitHub，但 GitHub-hosted runner 有完整外网，
  上一轮「CI 取不到素材」的判断已更正。
- 新增 3 个 Maven 依赖：`onnxruntime-android:1.21.1`（MIT）、
  `com.quickbirdstudios:opencv:4.5.3`（Apache-2.0）、
  `kotlinx-coroutines-android:1.9.0`（Apache-2.0）。
- `check_icon_formats.py` 第 152 批「禁止图像库」黑名单做**精确豁免**：
  只允许这一行固定 OpenCV 坐标，且图标导入器 MUST NOT `import org.opencv`。

### 11.2 裁剪降级（使用者确认接受）

本批真做：`arm64-v8a` 单 ABI、release R8 / 资源收缩、
`EngineConfig(numThreads = 2)`、`recBatchSize = 1` 串行、R8 keep 覆盖 JNI 入口。

**二期登记、本批不做**：按 V6 det/rec 两张 ONNX 图裁算子、OpenCV 交叉编译
只留 core/imgproc。理由：官方 SDK 用的是完整 `onnxruntime-android` AAR
与未裁剪 OpenCV 封装，算子级裁剪需要 NDK/CMake 从源码交叉编译，CI 引入风险高。
16KB ELF LOAD / RELRO 对齐同样只做静态登记，真机 16KB 页设备行为留验。

体积口径：`52.84 MiB`（未裁剪 debug 空 App 增量）与 `20.44 MiB`
（同类裁剪后独立研究 APK 整包）口径不同，MUST NOT 直接相加减。
精确增量由 release 实测回填，设计阶段不承诺数字。

### 11.3 回归与去重口径

- 38 次 / 19 张图集逐项回归 → 改为 1 张真实截图 + 变体的本地冒烟；
  19 张支付账单图集与坐标级回归留后续真机。
- 「OCR 源 `sourceId` = 图片摘要 + 文本摘要」→ 改为**复用既有
  `importSource + 文本订单号` 去重**。理由：`TextIntakeInspector` 的
  `sourceId` 来自原文订单号，为 OCR 单独造一套会污染文本入口回归；
  同一张图识别文本相同即命中既有去重，MUST NOT 产生两笔流水。
- `manualMode = true` 的初版表述 → 实现为 `ocrForcedManual` 护栏 +
  `OcrSourcePolicy.mayAutoCommit(...)` 纯 JVM 函数 + 结果条「截图识别 · 仅草稿」。
  `manualMode` 是既有「试解析」开关，改它会连带改 `previewSource` /
  `previewText`，反而破坏去重口径，故不动。

### 11.4 原文展示

识别原文做成默认展开的只读卡片（`OcrRawTextCard`），与结果条、草稿并列；
用户此前吐槽过「展开点区太小」，这里默认展开、只提供「收起」。
金额 MUST 由人在数字键盘确认，系统不猜值、不自动判定收入方向。

### 11.5 实测体积回写（2026-12-06）

`v0.2.130` 3.61 MiB → `v0.2.131` 48.73 MiB，增量 **45.12 MiB**。
高于同类裁剪后研究包 20.44 MiB 整包。按 §11.2 的口径如实登记，
不承诺数字、不美化；构成按依赖推断，未下载 APK 逐项拆解。
二期 native 库裁剪的收益空间集中于此。详见 `tasks.md` §13.5。

### 11.6 第 155 批：native 库加载失败修复（v0.2.132）

`v0.2.131` 真机提示「OpenCV 本地库不可用」。根因是官方
`OpenCVUtils.init()` 把 `UnsatisfiedLinkError` 吞成无 cause 的 false，
适配层又转成固定中文，真实 linker 原因不可见。

修订：改用 `OcrNativeLoader` 显式按 DT_NEEDED 顺序加载
`c++_shared` → `opencv_java4`，失败原因完整带到 UI；OpenCV 依赖
收敛到上游推荐的 `4.5.3.0`；`packaging.jniLibs.pickFirsts` 消除
同名 so 合并歧义；新增构建期 native 库诊断（NEEDED / LOAD 对齐 /
c++_shared 是否打包）。

**16KB 页风险升级为可观测项**：§11.2 当初只写「静态登记、真机留验」，
现由 `check_ocr_native_libs.sh` 在 CI 输出 LOAD 段对齐值，
若真机仍失败可直接判断是否对齐问题。根因仍未证实，
MUST NOT 写成确定结论。详见 `tasks.md` §14。

### 11.7 16KB 页兼容：由「待验」改为「实测已知限制」

`check_ocr_native_libs.sh` 实测 `v0.2.132` 包内
`libopencv_java4.so` 的 PT_LOAD Align = **`0x1000`（4KB）**，
so 全部 Stored 未压缩，`libc++_shared.so` 已打包且确为 NEEDED。
Android 15+ 16KB 页设备上 linker 会拒绝 4KB 对齐的 ELF；
换 OpenCV 修订版、调整加载顺序、压缩 so 均不能改变 ELF 对齐。

§11.2 的「16KB 静态登记、真机留验」据此改为
**构建期实测的已知限制**。是否影响使用者设备、真机 linker 原文
仍由真机确认；预案与候选方案见 `tasks.md` §14.6。
本批不实施任何 16KB 重编译或换引擎动作。

### 11.8 第 156 批：主线封存（v0.2.133）

真机确认 OCR 可提取文本，但账单信息有限、支付宝文本分享已够用，
提升有限；同时完整包 48.81 MiB、OpenCV 为 4KB ELF 对齐（16KB 页
已知限制）。使用者决定：**主线封存能力**。

main 只保留 `OcrEngine` 接口 / `OcrImageInput` / `OcrSourcePolicy`
仅草稿护栏 / `OcrEngineProvider` 唯一切换点 / `image/*` 分享入口；
运行库依赖、vendor SDK、实现文件、模型下载与 native 诊断步骤全部移出，
完整版存分支 `archive/screenshot-ocr-full`。

启用时无需改 Activity / Manifest / 解析规则 / 统计 / 备份，
步骤见 `docs/OCR封存与启用.md`。本 change 仍为活跃状态（未归档），
§11 的实现口径与 §14 的失败留痕作为封存能力的设计档案保留，
**不写成 main 的现行行为**；main 现行行为以封存契约
`scripts/check_screenshot_ocr.py` 为准。

### 11.9 归档说明（2026-12-06）

本 change 已归档。`v0.2.131` 实现完整 OCR、`v0.2.132` 修 native 库加载，
使用者真机确认可提取文本但提升有限；`v0.2.133` 主线封存。

- 完整实现 / 依赖 / 失败留痕 → 分支 `archive/screenshot-ocr-full`
- main 现行契约 → `openspec/specs/` 各模块「第 154/155/156 批归档合并」章节
- 启用步骤 → `docs/OCR封存与启用.md`
- 封存守护 → `scripts/check_screenshot_ocr.py`

§11 的实现口径、§14 的失败留痕、§15 的封存决策均为**历史事实**，
MUST NOT 读成 main 现行行为。真机逐项清单按组级确认归档，
未逐条点验的项如实留白，不包装成「已验证」。
