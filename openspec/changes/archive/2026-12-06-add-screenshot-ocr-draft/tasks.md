# 第 154 批 tasks：截图分享 OCR 补充（只到草稿）

> 全部实施项留 `[ ]`；真机验收与出包留白，等使用者确认后逐节推进。
> 本轮只落四件套：不出包、不升版本、不改业务代码。

## 1. 前置核查

- [ ] 1.1 复核 `TextIntakeActivity` 现有两个 intent-filter、`extract()` 三层文本兜底、
      `triggerAutoCommit` 门槛与 `autoCommitStarted` 护栏，确认文本链路零改动基线
- [ ] 1.2 复核 `AppDatabase.version = 14`、备份 DTO、全量 CSV 表头、
      `.icons.zip` 与既有静态契约，登记零改动基线
- [ ] 1.3 实测 `v0.2.130` release APK 基线体积（arm64 / release / R8），写入 §4 回填
- [ ] 1.4 核查 PP-OCRv6 tiny det / rec 权重 License；核查 ONNX Runtime、
      OpenCV 传递依赖中无网络客户端

## 2. 依赖与裁剪配置

- [ ] 2.1 `app/build.gradle.kts` 引入 PaddleOCR Android SDK（固定 commit）、
      裁剪版 ONNX Runtime、OpenCV core/imgproc，记录坐标与版本
- [ ] 2.2 `ndk { abiFilters += listOf("arm64-v8a") }`，确认产物只含 arm64
- [ ] 2.3 按 V6 det / rec 两张 ONNX 图生成算子集合，裁剪 ONNX Runtime
- [ ] 2.4 OpenCV 只保留所需模块，依赖树审计无未用模块 / 无回传 SDK
- [ ] 2.5 固定上游 tiny 权重，登记 SHA-256；MUST NOT 微调、MUST NOT 换 small/medium
- [ ] 2.6 R8 keep 规则覆盖 JNI 反射入口，release 开 minify / shrinkResources
- [ ] 2.7 关闭 CPU arena、每请求释放会话与图片、大图串行处理
- [ ] 2.8 全部 arm64 `.so` 过 16KB ELF LOAD / RELRO / 未压缩 JNI ZIP 对齐检查

## 3. 引擎适配层

- [ ] 3.1 `core/ocr/OcrEngine.kt`：纯 JVM 接口 `recognize(bitmap): OcrResult(text, boxes?)`
- [ ] 3.2 `core/ocr/PpOcrV6TinyEngine.kt`：唯一含 native 调用的实现，后台线程执行
- [ ] 3.3 输入降采样：长边 ≤1600px，`inSampleSize`，保留原图方向
- [ ] 3.4 识别结束释放 Bitmap / 会话 / 中间数组，MUST NOT 保留原图引用
- [ ] 3.5 `OcrResult.boxes` 只透传不消费，MUST NOT 本批做坐标解析

## 4. 分享入口与 Activity 分支

- [ ] 4.1 `AndroidManifest.xml` 在 `TextIntakeActivity` 新增第三个 intent-filter：
      `ACTION_SEND` + `image/*` + `android:label="@string/ocr_intake_label"`
- [ ] 4.2 `strings.xml` 新增「离线账本 · 截图识别」标签，与既有文本标签并列
- [ ] 4.3 `extractImage()`：`ContentResolver.openInputStream` →
      `BitmapFactory.decodeStream` → 内存 Bitmap；零权限、零落盘
- [ ] 4.4 OCR 期间显示明确状态（识别中 / 失败原因），应用锁未解锁不发起 OCR
- [ ] 4.5 不注册 `ACTION_SEND_MULTIPLE`、不新增相册选图入口

## 5. 只到草稿与金额校验

- [ ] 5.1 OCR 源 `source = "ocr"` 强制 `manualMode = true`，
      MUST NOT 调用 `triggerAutoCommit`；即便 `readyForAutoCommit=true` 也不放行
- [ ] 5.2 草稿页并列展示「识别原文（可展开）」与「解析字段」
- [ ] 5.3 金额 MUST 由人确认；`ExtraAmountRules` 整数分校验；
      小数点 / 负号 / 千分位污染 MUST NOT 被猜值补齐，缺项留空并提示手填
- [ ] 5.4 OCR 源 `sourceId` 用「图片内容摘要 + 识别文本摘要」，
      MUST NOT 用时间戳；重复分享只形成一份草稿
- [ ] 5.5 草稿保存 / 撤销复用既有 `lifecycleScope` 与 Repository 事务，零改动
- [ ] 5.6 「奖励返还 -¥0.18」方向不由程序判定，由人在草稿页决定

## 6. 回归与裁剪验收

- [ ] 6.1 相同 19 张图各两轮，比对 OCR 原文 / 文本框坐标 / 解析全字段 /
      退款判断 / 图片尺寸，38 次输出与裁剪前基线逐项一致（含原有错误）
- [ ] 6.2 不以删失败样例提高成绩；不因裁剪改动 `TextIntakeRules`
- [ ] 6.3 实测 `v0.2.131` release APK 相对基线增量，写入本文件回填；
      若明显高于 ~20 MiB 量级，如实登记并交使用者决策
- [ ] 6.4 既有 `text/plain` 文本入口、自动落库、撤销、加密备份 / 全量 CSV
      往返零回归
- [ ] 6.5 使用者提供的「奖励返还 -¥0.18」截图：草稿带出
      `0.18 / 2026-12-01 / 尾号2203 / 12:14:27`

## 7. 隐私与依赖审计

- [ ] 7.1 `docs/第三方依赖审计.md` 登记坐标 / 版本 / commit / License /
      传递依赖 / 是否含网络客户端；模型权重 License 单独核查
- [ ] 7.2 权限清单仍只有 `USE_BIOMETRIC`；飞行模式可识别、零网络请求
- [ ] 7.3 相册 / DCIM / Screenshots 无新增文件；最近任务无截图
- [ ] 7.4 `allowBackup=false`、数据库备份排除、`excludeFromRecents` 零改动

## 8. 静态契约与单测

- [ ] 8.1 新增 `check_screenshot_ocr.py`，按 design §7 正反面锚点，挂
      `.github/workflows/build.yml` 与 `release.yml`
- [ ] 8.2 纯 JVM 契约单测：OCR 源永不自动落库、重复分享去重、
      金额污染不猜值、`OcrEngine` 接口与上层解耦
- [ ] 8.3 本地全量 `scripts/check_*.py` 零失败；`check_kotlin_strings.py` 零奇数引号
- [ ] 8.4 `check_archive_state.py` 白名单登记本 change（第 154 批当期）

## 9. 版本与出包

- [ ] 9.1 `defaultVersionName` 与 `scripts/version_contract.py` 同步 `0.2.131`
- [ ] 9.2 push CI 静态检查 / 单测 / Debug / Release lintVital 全绿
- [ ] 9.3 release workflow 产出 `v0.2.131` tag 与坚果云上传，step 未跳过
- [ ] 9.4 Release body 写「零改表、可直接覆盖安装、装前仍建议导出备份」，
      MUST NOT 写「必须卸载重装」
- [ ] 9.5 按 commit sha 逐文件比对远端 blob 一致

## 10. 真机验收（留白，使用者确认后回填）

- [ ] 10.1 小米 HyperOS「截图直接分享」后相册 / DCIM 确实无新增文件
- [ ] 10.2 分享面板出现两个并列「离线账本」入口，标签不混淆
- [ ] 10.3 「奖励返还 -¥0.18」截图识别结果逐字段正确，金额需人工确认
- [ ] 10.4 深色模式 / 小字 / 长截图 / 状态栏叠加截图给出明确「识别不清请手填」
- [ ] 10.5 识别耗时、峰值内存、连续识别后的发热与耗电可接受
- [ ] 10.6 飞行模式可识别；权限列表仍只有 `USE_BIOMETRIC`
- [ ] 10.7 同一张图分享两次只形成一份草稿，不产生两笔流水
- [ ] 10.8 `v0.2.131` 覆盖安装 `v0.2.130` 不丢数据、不崩、旧图标与旧草稿不丢
- [ ] 10.9 32 位设备不再出包的兼容取舍已由使用者知悉

## 11. 后续观测（本批不实现，只登记）

- [ ] 11.1 预留「本地记录 OCR 草稿被改动字段数 / 比例」口径，不上传、无 UI，
      供将来判断能否升自动落库或换引擎；MUST NOT 本批放宽门槛

---

## 归档回填（留白）

- [ ] 使用者回复「可以归档」后：5 份 delta 逐条合入 5 个主 spec、
      REMOVED 不进、移入 `openspec/changes/archive/2026-12-06-*`、
      `check_archive_state.py` 白名单移除并新增「主 spec MUST 已合入」断言、
      真机清单按组级确认回填、不出包不升版本不改代码

## 12. 实现口径修订（第 154 批，覆盖 §2 / §6 / §8 对应项）

使用者确认「CI 下载 pinned 模型 + SHA 校验」「裁剪口径降级接受」后：

- §2.2~2.5 合并为：`ndk { abiFilters += listOf("arm64-v8a") }` + 3 个 Maven
  依赖 + 官方 SDK 源码 vendor + `scripts/fetch_ocr_models.sh` 构建期下载。
  算子级 ONNX 裁剪与 OpenCV 交叉编译**移到二期登记**，本批不实施。
- §6.1 「19 张图各两轮 / 38 次逐项一致」→ 改为 1 张 `-¥0.18` 截图 +
  缩放 / 模糊 / 反色变体的本地冒烟；19 张图集留后续真机。
- §6.3 「压到 ~20 MiB 量级」→ 改为**实测后如实回填**，设计阶段不承诺数字。
- §8.1 静态契约正面锚点由 `manualMode = true` 改为
  `ocrForcedManual` / `OcrSourcePolicy.mayAutoCommit`；
  反面锚点先剥 Kotlin 注释，避免「MUST NOT 写 cacheDir」被自误报。
- §5.4 「图片摘要 + 文本摘要 sourceId」→ 复用既有
  `importSource + 文本订单号` 去重，不污染文本入口。
- `check_icon_formats.py` 第 152 批图像库黑名单做精确豁免：
  只允许唯一一行 `com.quickbirdstudios:opencv:4.5.3`，
  且图标导入器 MUST NOT `import org.opencv`。

## 13. 实现轮回填（2026-12-06 实测）

- [x] 13.1 `v0.2.130` release APK 基线体积：**3,788,544 B / 3.61 MiB**
- [x] 13.2 `v0.2.131` release APK 体积：**51,099,734 B / 48.73 MiB**，
  增量 **47,311,190 B / 45.12 MiB**（同为 R8 release、同一签名口径，
  数据来源 GitHub Release asset size）
- [x] 13.3 CI 模型下载：成功。`fetch_ocr_models.sh` 在 push CI 与两次
  release workflow 全部 success，`sha256sum -c` 逐文件通过，
  跨境链路未成为阻塞。
- [ ] 13.4 真机点「截图识别」是否出草稿、金额是否可人工确认：**留白**，
  按 `docs/真机验收待确认清单.md` 第 154 批 10 项由使用者验。

### 13.5 体积偏差如实登记（MUST NOT 美化）

45.12 MiB 增量**明显高于**同类裁剪后研究包 `20.44 MiB` 整包，
也高于四件套初稿写过的「~20 MiB 量级」。已按使用者确认的降级口径
「设计阶段不承诺数字、实测后如实回填」处理，不靠删失败样例或降精度美化。

构成**按依赖推断**（沙盒无法下载 release APK 逐项拆解，MUST NOT 当实测明细）：
完整 `onnxruntime-android:1.21.1` AAR、未裁剪的
`com.quickbirdstudios:opencv:4.5.3`（`libopencv_java4.so` 含全模块）、
约 6.3 MB 模型权重，叠加既有 dex / res。
`ndk { abiFilters += listOf("arm64-v8a") }` 已生效，否则多架构 .so 会更大。

二期「按 ONNX 图裁算子 + OpenCV 交叉编译只留 core/imgproc」的收益空间
正集中在这两块 native 库；本批未实施，`design.md` §11.2 已登记。

### 13.6 两次 CI 失败与修复（留痕）

1. `c9922d8` push CI 挂单测：Kotlin KDoc 里写 `image/*`，
   `/*` 触发**嵌套块注释**，从该行起整个文件后半被吞，表现为
   `ResultBanner` / `copyRaw` / `extract` 等全部 `Unresolved reference`。
   修：KDoc 改「单张 ACTION_SEND 图片」，`@Suppress` 提到函数级，
   `check_screenshot_ocr.py` 加反面锚点防回归。
2. `25f38d7` 首次 release 挂在 R8 步骤：**未拿到 CI 原始日志确认根因**
   （blob 下载被策略拒绝）。按最可能原因修 —— `proguard-rules.pro`
   新增段误用 `//` 注释，ProGuard/R8 只认 `#`，`//` 会被当未知 option；
   同时把 Gradle 堆提到 3072m、给 R8 步骤加 `::error` 注解输出。
   重跑 release 全绿，但**根因属推断，MUST NOT 写成已证实**。


## 14. 真机失败与第 155 批修复（v0.2.132，未归档）

### 14.1 现象（使用者真机反馈）

装 `v0.2.131` 后点「截图识别」失败，提示 **「OpenCV 本地库不可用」**，
没有其它原因。OCR 模型与解析链路未被执行。

### 14.2 诊断（根因未证实，按证据排序）

上一版 `PpOcrV6TinyEngine.engine()` 调官方 SDK 的
`OpenCVUtils.init(context)`，其实现只做一次
`System.loadLibrary("opencv_java4")`，并把 `UnsatisfiedLinkError`
**catch 成 Log.e + 返回 false**；适配层又把这个 false 转成
无 cause 的固定中文。真实 linker 原因被吞，真机上看不到。

按公开资料与上游说明，最可能的两个触发：

1. `libopencv_java4.so` 的 DT_NEEDED 含 `libc++_shared.so`，
   部分 ROM 不自动从 nativeLibraryDir 解析，MUST 显式先加载
   `c++_shared`，否则 `dlopen failed: library "libc++_shared.so" not found`。
2. `com.quickbirdstudios:opencv:4.5.3` 在部分 Android 版本有运行时问题，
   上游 README 明确要求改用 `4.5.3.0`（两者内容相同）。
3. 另登记一个未排除的可能：小米新机 16KB page size 设备上，
   2021 年编译的 OpenCV so 若 LOAD 段仍是 4KB 对齐会加载失败。
   `design.md` §11.2 当初只做了「16KB 静态登记、真机留验」，
   这次把它升级为构建期可观测项。

**MUST NOT 把以上任一条写成已证实根因** —— 沙盒拿不到 logcat，
`v0.2.131` 的 job blob 日志也被策略拒绝。本批按「修已知问题 +
把真因暴露出来 + 构建期观测」三路并进。

### 14.3 本批改动

- [x] 新增 `core/ocr/OcrNativeLoader.kt`：按依赖顺序显式
  `System.loadLibrary("c++_shared")` → `System.loadLibrary("opencv_java4")`；
  前者缺失不致命（让 linker 报精确原因）；失败结果不缓存，成功才缓存。
- [x] `PpOcrV6TinyEngine` 不再调 `OpenCVUtils.init()`，改走
  `OcrNativeLoader.ensure()`，失败抛**带完整 cause** 的异常。
- [x] `OcrSourcePolicy.friendlyError` 从 `take(60)` 放宽到 `take(220)`
  并单独一行「原因：」，不再把 `dlopen failed: ...` 截断。
- [x] OpenCV 依赖 `4.5.3` → **`4.5.3.0`**；`packaging.jniLibs.pickFirsts`
  显式处理 `libc++_shared.so` / `libopencv_java4.so` 可能的合并歧义。
- [x] 新增 `scripts/check_ocr_native_libs.sh`，挂双 workflow 编译后：
  断言 APK 含 `lib/arm64-v8a/libopencv_java4.so`，并用 `::warning::`
  注解输出 `NEEDED`、`LOAD` 对齐、`libc++_shared.so` 是否打包。
  **构建期就能判断 16KB 对齐风险**，不用等真机。
- [x] `check_screenshot_ocr.py` 正面锁 `OcrNativeLoader` / 显式加载顺序 /
  `pickFirsts`；反面拦「残留 `OpenCVUtils.init()`」「`take(60)`」
  「无 cause 固定中文」，且反面检查先剥 Kotlin 注释防自误报。
- [x] `check_icon_formats.py` 的 OpenCV 精确豁免坐标同步为 `4.5.3.0`。
- [x] 版本 `0.2.132`，`version_contract.py` 同步；零改表，可直接覆盖安装。

### 14.4 留白

- [ ] 真机点「截图识别」是否成功：____
- [ ] 若仍失败，UI 上「原因：」后的完整 linker 原文：____
- [ ] CI 注解 `OCR_NATIVE_CXX_SHARED` / `OCR_NATIVE_LOAD` 实测值：____
- [ ] 是否确认根因属于 §14.2 三条中的哪一条：____

### 14.5 CI 实测（构建期诊断，已证实）

`scripts/check_ocr_native_libs.sh` 在 push CI `47604549485` 输出：

| 项 | 实测值 |
|---|---|
| `OCR_NATIVE_CXX_SHARED` | **present**（`libc++_shared.so` 已打包） |
| `OCR_NATIVE_NEEDED` | 含 `libc++_shared.so`（另有 libdl / libm / liblog / libjnigraphics / libz / libmediandk / libc） |
| `OCR_NATIVE_ZIPMODE` | 全部 **Stored 0%**（未压缩，排除「压缩 so 无法 mmap」这条） |
| `OCR_NATIVE_ALIGN` | **`0x1000`（4KB）** |
| LOAD 段 | 三个 LOAD 的 Align 均为 `0x1000` |

**结论（已证实）**：`libopencv_java4.so` 是 4KB ELF 对齐，
不满足 Android 15+ 16KB 页设备要求的 `0x4000`。
换 `4.5.3.0`、显式加载 `c++_shared`、`extractNativeLibs`
都**不能**让 4KB 对齐的 ELF 变兼容 —— 压缩 so 只避开 APK 内
ZIP 映射要求，ELF PT_LOAD 对齐仍由 linker 检查。

因此 §14.2 的三条中，第 3 条（16KB 页）是**构建期已确认的客观限制**；
但使用者设备是否为 16KB 页、以及真机 linker 原文，
仍 MUST 由真机确认，MUST NOT 断言「真因就是 16KB」。

### 14.6 若真机仍失败：下一步预案（本批不实施）

1. **优先读 UI 上「原因：」后的完整 linker 原文**，一次定位是否
   `... not 16KB aligned` / `empty/missing DT_HASH` / `libc++_shared.so not found`。
2. 若确属 16KB 对齐：候选方案
   - A 换 **16KB 对齐的 OpenCV 构建**：MUST 先用一个候选版本跑
     `check_ocr_native_libs.sh` 实测 Align=0x4000 再换。
     已知 `org.opencv:opencv:4.10.0` 在 Android 15 16KB 模拟器有
     `empty/missing DT_HASH/DT_GNU_HASH` 问题，不能盲选最新版。
   - B 从源码用 NDK r28+ 重编 OpenCV，显式
     `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`；工作量大。
   - C 去掉 OpenCV 前后处理，改纯 Kotlin / Android Bitmap 实现，
     等于重写 ppocr-sdk 的 pre/postprocess，架构改动最大。
3. **同步检查 `libonnxruntime.so`**：当前诊断只查了 opencv，
   若整条 native 链都是 4KB 对齐，单换 OpenCV 不够。
4. 任何方案都 MUST 保留「仅草稿」护栏与零权限边界，
   MUST NOT 为了能识别而放宽自动落库门槛。

**本版不宣称解决 16KB 兼容。** `design.md` §11.2 原写的
「16KB 静态登记、真机留验」现升级为「构建期实测 4KB、已知限制」，
如实登记，不美化。

## 15. 主线封存（第 156 批，v0.2.133）

使用者真机结论：可提取文本，但信息有限、支付宝文本分享已够用，
OCR 提升有限。按「带完整功能存新分支、main 只留接口」处理。

- [x] 15.1 新建分支 `archive/screenshot-ocr-full`，指向封存前 HEAD
  `df8b05e`（含 v0.2.132 全部实现、依赖审计、失败留痕、四件套）
- [x] 15.2 main 删除：`app/src/main/java/com/paddle/`（26 个 vendor .kt）、
  `PpOcrV6TinyEngine.kt`、`OcrNativeLoader.kt`、3 个 Gradle 依赖、
  arm64 单 ABI、`jniLibs.pickFirsts`、proguard 的 OCR keep 段
- [x] 15.3 main 保留：`OcrEngine` 接口 / `OcrImageInput` /
  `OcrSourcePolicy` 护栏 / Activity OCR 分支 / Manifest `image/*` 入口
- [x] 15.4 新增 `OcrEngineProvider`（反射按类名找实现，唯一启用切换点）；
  封存时点击入口给明确中文「能力已封存」，MUST NOT 抛英文异常
- [x] 15.5 `fetch_ocr_models.sh` / `check_ocr_native_libs.sh` 脚本保留备用，
  双 workflow 不再调用；`check_screenshot_ocr.py` 整体翻转为封存契约
- [x] 15.6 新增 `docs/OCR封存与启用.md`（含依赖坐标、恢复命令、已知限制）
- [x] 15.7 版本 `0.2.133`，零改表，可直接覆盖安装
- [x] 15.8 出包并实测包体回到基线量级（Release asset size）
- [ ] 15.9 是否归档本 change：**待使用者决定**（本次未归档）

注：§13 / §14 的体积与失败留痕是存档分支的历史事实，
MUST NOT 读成 main 现行口径。

### 15.10 实测与仓库清理留痕

| 版本 | R8 release APK | 说明 |
|---|---|---|
| `v0.2.130` | 3.61 MiB | OCR 前基线 |
| `v0.2.132` | 48.81 MiB | 完整 OCR（存档分支） |
| **`v0.2.133`** | **3.61 MiB** | 主线封存，回到基线 |

`v0.2.133` 文件名 `offline-ledger-v0.2.133-release-6c297c76.apk`，
push CI `47623354777`、release `47623758067` 全 success，
坚果云上传步骤 success。零改表，可直接覆盖安装
（versionCode 递增，大包 → 小包覆盖合法）。

仓库分支清理（第 156 批）：清理前 40 个分支，删除 **37 个
`ahead=0` 且严重落后 main 的已合并遗留分支**，0 失败。
保留 4 个：

| 分支 | sha | 处理 |
|---|---|---|
| `main` | `6c297c7` | 默认分支 |
| `archive/screenshot-ocr-full` | `df8b05e1` | 新建，完整 OCR 存档 |
| `experiment/plaintext-db` | `227e1d2a` | **有 1 个独有提交**，未删 |
| `feature/quick-tile-screen-capture` | `fd5e66a7` | **有 5 个独有提交**，未删 |

后两个是 2026-11-21/22 的老实验留痕（明文库对照包 / 快捷磁贴截屏），
有未合并提交，不属于「无用分支」，故保留待使用者决定是否一并清理；
删除通过 commit sha 仍可恢复已删的 37 个分支。

## 16. 归档（2026-12-06，使用者确认）

- [x] 16.1 使用者真机结论：可提取文本；账单信息有限、支付宝文本分享
  基本自动入库，OCR 提升有限 → 决定主线封存（组级确认，非逐条点验）
- [x] 16.2 完整实现存 `archive/screenshot-ocr-full`（`df8b05e`）
- [x] 16.3 `v0.2.133` 封存版出包，包体 3.61 MiB 回到基线
- [x] 16.4 本 change 移入 `openspec/changes/archive/2026-12-06-add-screenshot-ocr-draft`
- [x] 16.5 5 个 delta 按**封存后现行口径**合入主 spec
  （`privacy-security` / `reporting-ui` / `money-precision` /
  `backup-restore` / `build-and-ci`），MUST NOT 把完整 OCR 写成现行行为
- [x] 16.6 `check_archive_state.py` 白名单移除本 change、新增
  「主 spec MUST 已合入第 154/155/156 批封存契约」断言
- [x] 16.7 真机清单按组级确认回填，其余逐项按封存口径留白
- [x] 16.8 清理 `experiment/plaintext-db` 与
  `feature/quick-tile-screen-capture` 两个老实验分支（使用者确认）

### 16.9 未做（如实登记）

- 算子级 ONNX 裁剪 / OpenCV 交叉编译（二期，随封存不再排期）
- 16KB 页设备上换对齐构建（真机已可提取文本，未触发该路径）
- 草稿修改率统计 UI（原为「后续是否升自动落库」的观测预留，未实现）
- 19 张图集 / 38 次裁剪回归（手上只有 1 张图，冒烟后按封存口径留白）
