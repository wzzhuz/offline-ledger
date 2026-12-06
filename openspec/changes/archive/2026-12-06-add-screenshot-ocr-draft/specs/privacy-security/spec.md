# Delta for privacy-security

## ADDED Requirements

### Requirement: 截图 OCR 输入零权限且零落盘

系统 SHALL 通过 `ACTION_SEND` + `image/*` 的 `content://` URI 接收使用者主动分享的
**单张**截图，依靠分享方 `FLAG_GRANT_READ_URI_PERMISSION` 授予的每-URI 临时读权限，
经 `ContentResolver.openInputStream` → `BitmapFactory.decodeStream` 得到内存 Bitmap。
系统 MUST NOT 申请 `READ_MEDIA_IMAGES` 或任何存储权限，
MUST NOT 声明 `INTERNET`、无障碍服务、通知权限、前台服务或后台组件，
MUST NOT 注册 `ACTION_SEND_MULTIPLE` 或新增相册选图入口。

截图原图、降采样副本、OCR 中间数组与识别会话 SHALL 只存在于内存，
MUST NOT 写入 `cacheDir`、`filesDir`、MediaStore、外部存储或 SAF 导出，
MUST NOT 产生相册文件、用户可见缓存文件或最近任务快照
（沿用 `excludeFromRecents="true"`）。识别结束 SHALL 释放全部引用。

**理由**：使用者 2026-12-06 反馈小米存在「截图直接分享不进相册」路径，
第 86/87 批的「进相册要清理」前提消失；但 App 侧仍必须把「不制造垃圾」
写成可断言的硬边界，不能依赖 ROM 行为。

#### Scenario: 分享一张银行截图进来

- **GIVEN** 使用者从 HyperOS 截图浮窗直接分享一张 1275×1286 的银行入账截图
- **WHEN** 选择「离线账本 · 截图识别」
- **THEN** App 经临时授权的 `content://` 读入内存 Bitmap 并完成识别
- **AND** 权限列表仍只有 `USE_BIOMETRIC`
- **AND** 相册、DCIM、Screenshots、`cacheDir`、`filesDir` 均无新增图片文件

#### Scenario: 飞行模式下识别

- **GIVEN** 设备处于飞行模式且 App 无 `INTERNET` 权限
- **WHEN** 分享一张截图触发 OCR
- **THEN** 识别正常完成、全程零网络请求、零权限弹窗

#### Scenario: 落盘回归被拦下

- **GIVEN** 有人把 `content://` 先复制到 `cacheDir` 再交给引擎
- **WHEN** 跑 `check_screenshot_ocr.py`
- **THEN** 返回非 0 并指出「MUST NOT 写入 cacheDir / filesDir」

---

### Requirement: 截图 OCR 依赖纯本地且进入审计

新增的 OCR 依赖 SHALL 全部为本地推理库，模型与 native 库 SHALL 随 APK 打包，
MUST NOT 运行时下载模型、MUST NOT 引入网络客户端或默认回传 SDK、
MUST NOT 引入云端 OCR / 第三方 AI / 视觉模型服务。
新增依赖 SHALL 在 `docs/第三方依赖审计.md` 登记
**坐标 / 版本 / commit / License / 传递依赖 / 是否含网络客户端**，
至少覆盖 PaddleOCR Android SDK、ONNX Runtime Android（裁剪构建）、
OpenCV Android（仅 core / imgproc）、PP-OCRv6 tiny det / rec 权重。
模型权重的 License SHALL 单独核查，MUST NOT 默认按 SDK 的 Apache-2.0 外推。

**理由**：隐私红线是「不默认把数据传到厂商服务器且用户不可控」，
不是依赖数量；但新增本地推理栈必须可审计，否则传递依赖里的网络客户端
会变成暗门（第 19 批依赖评审口径）。

#### Scenario: 依赖评审

- **GIVEN** 实现轮引入 OCR 推理依赖
- **WHEN** 核对 `app/build.gradle.kts` 与依赖审计文档
- **THEN** 每项坐标 / License / 传递依赖齐全，权重 SHA-256 已登记
- **AND** 依赖树中不出现网络客户端或默认回传 SDK

#### Scenario: 误引入运行时模型下载

- **GIVEN** 有人改用「首次使用时下载模型」的集成方式
- **WHEN** 跑 `check_screenshot_ocr.py` 与 `check_manifest_privacy.py`
- **THEN** 返回非 0 并指出「MUST NOT 运行时下载模型」

## MODIFIED Requirements

### Requirement: 自动记账文本入口不新增权限与后台组件

系统 SHALL 通过 `TextIntakeActivity` 的 **三个** `intent-filter` 接收使用者主动提交的内容：
`android.intent.action.PROCESS_TEXT` 与 `android.intent.action.SEND`（均为 `text/plain`），
以及 `android.intent.action.SEND`（`image/*`，第 154 批新增，标签为
「离线账本 · 截图识别」）。前两个文本入口的行为、
标签「离线账本 · 自动记账」与 `EXTRA_PROCESS_TEXT` / `EXTRA_TEXT` /
`Intent.clipData` 三层兜底 SHALL 零改动。

该 Activity SHALL NOT 声明任何新增 `<uses-permission>`，
SHALL NOT 声明 `android.permission.INTERNET`，
SHALL NOT 注册 `AccessibilityService`、`NotificationListenerService`、
前台服务、`WorkManager` 或 `SensorEventListener`，
SHALL NOT 产生相册文件、用户可见缓存文件或 SAF 导出。
**文本入口本身 SHALL NOT 引入任何 Gradle 依赖**；
新增的截图 OCR 入口所需纯本地推理库由「截图 OCR 依赖纯本地且进入审计」
单独界定，MUST NOT 以本条为由拦截纯本地能力库，
也 MUST NOT 以本条为由放行含网络行为的依赖。
规则覆盖层 / 自动开关 / 结果摘要 MAY 存 `LedgerPrefs`，但 MUST NOT 存原文或原图，
且 SharedPreferences MUST 被备份规则排除。
`check_manifest_privacy.py`、`check_text_intake.py` 与
`check_screenshot_ocr.py` MUST 在 CI 中断言上述边界。

#### Scenario: 从系统全选菜单分享文本

- **GIVEN** 使用者在支付宝账单详情页用系统「全选」选中整页文字
- **WHEN** 点「分享」并选择「离线账本 · 自动记账」
- **THEN** `TextIntakeActivity` 收到 `EXTRA_TEXT` 并渲染识别页
- **AND** 文本链路行为与第 130 批逐字一致
- **AND** 应用权限列表仍只有 `USE_BIOMETRIC`

#### Scenario: 分享面板出现两个并列入口

- **GIVEN** 使用者在任意 App 点系统分享
- **WHEN** 分享内容为图片
- **THEN** 出现「离线账本 · 截图识别」，文本分享时仍出现「离线账本 · 自动记账」
- **AND** 两个标签互不混淆，图片 MUST NOT 进入文本入口的自动落库判定

#### Scenario: 安装前查看权限

- **GIVEN** 使用者查看应用详情的权限列表
- **WHEN** 装有截图识别入口的版本
- **THEN** 权限列表不含网络、存储、无障碍、通知、传感器相关项
- **AND** `check_manifest_privacy.py` 与 `check_screenshot_ocr.py` 均 PASS

**理由**：使用者核心顾虑是相册清理与后台耗电；文本入口把「识屏」交给系统层
文字聚合，截图入口把「识图」交给随包本地模型，两者都只在被主动调用时存在一次，
运行时对电量的贡献严格为零。第 154 批只扩输入类型，不扩权限面。

---

### Requirement: 自动记账原文只在内存且过应用锁

`TextIntakeActivity` SHALL 在 `AppLockScreen` 解锁后才渲染任何原文内容或
截图识别结果，解锁前 MUST NOT 渲染账目、诊断内容或 OCR 原文；
应用锁未解锁期间 MUST NOT 发起本地 OCR 推理。
SHALL 尊重既有 `FLAG_SECURE` 与隐藏金额偏好。
收到的**文本原文、截图 Bitmap 与 OCR 识别文本** SHALL 只保存在
`remember { mutableStateOf }` 内存态，
SHALL NOT 写入可保存状态容器、Room、日志或任何文件。
文本原文超过 20,000 字符 SHALL 被截断并显式标记；
截图 SHALL 按长边 ≤1600px 降采样，MUST NOT 保留原尺寸副本。
预览页 SHALL 提供「一键清空」，把内存字符串与 Bitmap 引用一并置空，
Activity `excludeFromRecents` SHALL 为 `true`。
规则覆盖层 / 自动开关 / 结果摘要 SHALL NOT 包含原文或原图。

#### Scenario: 启用应用锁后从外部入口打开

- **GIVEN** 使用者已开启应用锁
- **WHEN** 从系统分享一张含卡号尾号的银行截图进入
- **THEN** 先展示 `AppLockScreen`
- **AND** 解锁失败时一个字符都不渲染，且未启动 OCR 推理

#### Scenario: 一键清空

- **GIVEN** 识别页正显示一段含商户全称与卡号尾号的 OCR 原文
- **WHEN** 使用者点「一键清空」
- **THEN** 内存字符串与 Bitmap 引用均置空、页面显示「（已清空）」
- **AND** 退出 Activity 后无任何残留原文或图片文件可供恢复

**理由**：整屏原文含商户全称、卡号尾号甚至余额，属「应用锁与界面防泄露」
覆盖范围；截图比纯文本携带更多个人信息，没有理由让任一形态持久化。

## 实现口径修订（2026-12-06，使用者确认后）

模型由 CI 构建期从 pinned commit 下载并 SHA-256 校验，运行时 MUST NOT 下载；OpenCV / ONNX Runtime 均为本地推理库，零网络客户端。

本补充与上方 Requirement 冲突时，以本补充为准；详见 `design.md` §11 与 `tasks.md` §12。

## 主线封存修订（第 156 批，v0.2.133）

使用者真机确认 OCR 提升有限，主线封存能力：本 delta 描述的完整 OCR
行为**不再是 main 的现行行为**，仅作为存档分支
`archive/screenshot-ocr-full` 的设计档案保留。
main 现行契约 = `scripts/check_screenshot_ocr.py`（接口与护栏保留、
零 OCR 依赖）；启用步骤见 `docs/OCR封存与启用.md`。
本补充与上方 Requirement 冲突时，以本补充为准。
