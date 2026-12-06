# Delta for build-and-ci

## ADDED Requirements

### Requirement: PP-OCRv6 tiny 运行库裁剪契约

系统 SHALL 使用固定的上游 **PP-OCRv6 tiny** det / rec 权重，
MUST NOT 换 small / medium、MUST NOT 微调权重、MUST NOT 运行时下载模型。
构建 SHALL 实施以下裁剪：

- `ndk { abiFilters += listOf("arm64-v8a") }`，产物只含 arm64；
  32 位设备不再出包，该取舍 SHALL 在 `design.md` 显式登记
- 按 V6 det / rec 两张 ONNX 图生成所需算子集合，裁剪 ONNX Runtime
- OpenCV 只保留 `core` / `imgproc` 所需模块，依赖树中 MUST NOT 出现未用模块
- release 继续开启 `isMinifyEnabled` / `isShrinkResources`，
  R8 keep 规则 SHALL 覆盖 JNI 反射入口
- 关闭 CPU arena；每请求释放会话与图片；大图串行处理
- 全部 arm64 `.so` SHALL 通过 16KB ELF LOAD / RELRO /
  未压缩 JNI ZIP 对齐静态检查

系统 SHALL 用相同 19 张图各两轮做裁剪回归，比对
**OCR 原文 / 文本框坐标 / 解析全字段 / 退款判断 / 图片尺寸**，
38 次输出与裁剪前基线逐项一致（**包含原有错误**），
MUST NOT 以删除失败样例或降低模型精度提高成绩。

裁剪后 `v0.2.131` release APK 相对 `v0.2.130` 的增量 SHALL 压到
**~20 MiB 量级**；精确值 MUST 由实现轮同变体（arm64 / release / R8）
实测后回填 `tasks.md`，设计阶段 MUST NOT 承诺数字。
`52.84 MiB`（未裁剪 debug 空 App 增量）与 `20.44 MiB`
（同类裁剪后独立研究 APK 整包）口径不同，MUST NOT 直接相加减或当契约值。

**理由**：使用者本轮明确「C，做裁剪」；未裁剪 PP-OCRv6 tiny 的运行库
（ONNX / OpenCV / C++ 共 41.92 MiB）远大于模型本身（6.01 MiB），
不裁剪就失去选 tiny 的意义。38 次回归保证裁剪只减体积、不改识别行为。

#### Scenario: 裁剪前后输出逐项一致

- **GIVEN** 19 张支付账单截图与裁剪前 38 次输出基线
- **WHEN** 裁剪后重跑两轮
- **THEN** OCR 原文 / 坐标 / 全字段 / 图片尺寸逐项一致
- **AND** 基线里原本识别错的样例仍以同样方式错，未被删除

#### Scenario: 产物只含 arm64

- **GIVEN** 构建 release 产物
- **WHEN** 解包查看 `lib/`
- **THEN** 只有 `arm64-v8a`，且全部 `.so` 过 16KB 页检查
- **AND** `design.md` 已登记 32 位设备兼容取舍

#### Scenario: 体积不达标如实登记

- **GIVEN** 实现轮实测增量明显高于 ~20 MiB 量级
- **WHEN** 回填 `tasks.md`
- **THEN** 如实写出实测数字与原因，交使用者决策
- **AND** MUST NOT 靠降模型精度或删失败样例美化数字

---

### Requirement: 截图 OCR 静态契约与依赖审计闸门

系统 SHALL 新增 `check_screenshot_ocr.py` 并挂
`.github/workflows/build.yml` 与 `release.yml` 双 workflow。

正面锚点 MUST 含：`ocr_intake_label`、`ACTION_SEND` + `image/*` 第三个
intent-filter、`OcrEngine`、`PpOcrV6TinyEngine`、
`ContentResolver.openInputStream`、`BitmapFactory.decodeStream`、
`abiFilters` / `arm64-v8a`、ONNX 算子裁剪配置、OpenCV core+imgproc、
38 次回归断言、`manualMode = true`、`ExtraAmountRules`、
`docs/第三方依赖审计.md`、`0.2.131`。

反面锚点 MUST 主动拦截：`ACTION_SEND_MULTIPLE`、相册选图、
`cacheDir` / `filesDir` 写图、MediaStore 写入、
`READ_MEDIA_IMAGES` / `INTERNET` / 无障碍 / `POST_NOTIFICATIONS`、
`okhttp` / `retrofit` / `firebase` / `umeng` 等网络或回传依赖、
云端 / 第三方 AI / 视觉模型、运行时模型下载、
OCR 源触发 `triggerAutoCommit`、`TextIntakeRules` 被改、
`AppDatabase.version` 被改、备份 DTO / 全量 CSV 表头被改、
模型换成 small / medium。

`docs/第三方依赖审计.md` SHALL 登记坐标 / 版本 / commit / License /
传递依赖 / 是否含网络客户端，权重 SHA-256 与 License 单独核查。
`check_manifest_privacy.py` 的 `ALWAYS_FORBIDDEN_DEPS` / `GATED_DEPS`
名单本批零改动；`check_archive_state.py` 的当期活跃白名单 SHALL 登记
`add-screenshot-ocr-draft`（第 154 批当期）。
`check_version_single_source.py` SHALL 保持「其它脚本零 `0.2.x` 字面量」。

**理由**：第 150 / 152 批的教训是边界翻转时旧口径要同时进反面断言，
否则「改了没改干净」不会被 CI 拦下；新增本地推理栈尤其需要把
网络客户端、运行时下载、原图落盘三类暗门一次锁死。

#### Scenario: 旧边界残留被拦下

- **GIVEN** 有人恢复运行时模型下载或把截图写进 `cacheDir`
- **WHEN** 跑 `check_screenshot_ocr.py`
- **THEN** 返回非 0 并列出具体残留锚点

#### Scenario: 全量静态检查

- **GIVEN** 四件套与实现改动落地
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本单一真相升到 0.2.131 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.131`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
本批零改表（DB version 14），Release body SHALL 沿用
「可直接覆盖安装、装前仍建议先导出备份」，
MUST NOT 写「必须卸载重装」。

系统 SHALL 保证 release workflow 产出 `v0.2.131` tag 与
坚果云 `/my-apps/offline-ledger-releases/` 上传且 step 未跳过；
实现推到 main 后 SHALL 按 commit sha 用 Trees API 逐文件比对远端 blob 一致。
真机上裁剪后推理耗时、峰值内存、功耗、16KB 页设备行为与
HyperOS「截图分享不进相册」仍只能由使用者验，CI 全绿不替代真机。

**理由**：本批零改表、同签名，覆盖安装不应丢数据；但运行库裁剪改了 ABI 与
native 打包方式，必须靠真机与逐文件比对确认「只减体积、不改行为」，
不能只信 CI 全绿。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.131`，坚果云 step 为 success
- **AND** 远端逐文件 blob 与本地 commit 一致

## 实现口径修订（2026-12-06，使用者确认后）

裁剪降级：本批只做 arm64 单 ABI + R8 + 低内存 + 16KB 静态登记，算子级 ONNX / OpenCV 交叉编译移到二期；38 次 / 19 张图集回归改为 1 张图 + 变体冒烟；体积精确值实测回填，不承诺数字。

本补充与上方 Requirement 冲突时，以本补充为准；详见 `design.md` §11 与 `tasks.md` §12。

## 主线封存修订（第 156 批，v0.2.133）

使用者真机确认 OCR 提升有限，主线封存能力：本 delta 描述的完整 OCR
行为**不再是 main 的现行行为**，仅作为存档分支
`archive/screenshot-ocr-full` 的设计档案保留。
main 现行契约 = `scripts/check_screenshot_ocr.py`（接口与护栏保留、
零 OCR 依赖）；启用步骤见 `docs/OCR封存与启用.md`。
本补充与上方 Requirement 冲突时，以本补充为准。
