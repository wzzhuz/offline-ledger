# 第 154 批：截图分享 OCR 补充（只到草稿）

> change-id：`add-screenshot-ocr-draft`
> 状态：**已归档（2026-12-06）**。完整实现经 `v0.2.131` / `v0.2.132` 真机验证后，
> 使用者确认「可提取文本，但账单信息有限、支付宝文本分享已够用，OCR 提升有限」，
> 主线按第 156 批封存能力；完整实现存分支 `archive/screenshot-ocr-full`。
> 本文件与同目录 design / tasks / 5 份 delta 作为**封存能力的设计档案**保留，
> main 现行契约以 `openspec/specs/` 各模块「第 154/155/156 批归档合并」章节
> 与 `scripts/check_screenshot_ocr.py` 为准。

## Why

第 86/87 批把「系统截屏 → 分享 → OCR」写进被否决方案，理由是两条：
① 截图自动进相册、要定期清理；② OCR 依赖与金额误差风险。

使用者 2026-12-06 反馈：小米 HyperOS 存在「截图直接分享、不进相册」的路径，
且部分 App（第 122 批已确认微信支付凭证页没有分享入口、金额是图片，系统全选复制不到）
根本没有全选复制文本的方法。于是 ① 的前提消失，② 仍需靠「只到草稿、人工确认」化解。

本批只补一条**文本入口的补充路径**：单张截图分享 → 端侧 OCR → 纯文本 →
喂给现有 `TextIntakeRules` / `TextIntakeInspector` → **预填草稿 + 人工确认**。
不重做自动记账，不放宽自动落库门槛，不改三条铁律。

## 使用者拍板（2026-12-06）

| # | 结论 |
|---|---|
| 组件 | **C：PP-OCRv6 tiny，并要求做裁剪** |
| 结果去向 | **一律降级草稿**；后续按实际使用情况再决定是否升自动落库 / 换引擎 |
| 入口 | **独立按钮**：分享面板与「离线账本 · 自动记账」并列新增「离线账本 · 截图识别」 |
| 范围 | **单张分享图 → 草稿最小闭环**；不做多图、相册选图、预处理调参 |

## 五项对齐结论

### 1 要解决什么

对「没有全选复制文本」的 App 截图，提供一条零权限、零落盘、零网络的本地 OCR 补录路径；
识别结果只作草稿，金额由人确认，保证「账要算得准」。

### 2 改什么 / 不改什么

**改**：`TextIntakeActivity` 新增 `image/*` 分享入口与 OCR 异步分支；
新增 `OcrEngine` 可替换接口与 `PpOcrV6TinyEngine` 适配层；
`app/build.gradle.kts` 新增本地推理依赖与 arm64 裁剪配置；
新增静态契约、依赖审计登记、纯 JVM 契约断言；版本升 `0.2.131`。

**不改**：`TextIntakeRules` 规则表与规则覆盖层、`TextIntakeInspector` 严格充分条件、
自动落库门槛、草稿页选择器（`AccountSelectDialog` / `CategorySelectDialog` / `TagPickerDialog`）、
去重与撤销、统计 SQL / 余额引擎 / `SUM(amountCents)`、
`AppDatabase.version = 14`、备份 DTO / 全量 CSV / `.icons.zip`、
4 Tab、三条铁律、既有 `text/plain` 文本入口、第 152/153 批图标链路、关于页四块结构。

### 3 关键约束

- **零新增 `uses-permission`**：收 `ACTION_SEND` + `image/*` 的 `content://` URI，
  靠每-URI 临时授权经 `ContentResolver` 读入内存 Bitmap，MUST NOT 申请
  `READ_MEDIA_IMAGES` / `INTERNET` / 无障碍 / 通知 / 后台服务。
- **原图零落盘**：MUST NOT 写 `cacheDir` / `filesDir` / MediaStore / 外部存储 /
  SAF 导出；MUST NOT 进最近任务快照（沿用 `excludeFromRecents`）；MUST NOT 进备份。
- **只到草稿**：OCR 源 SHALL 强制 `manualMode=true`，MUST NOT 触发
  `triggerAutoCommit`；识别原文与解析值并列可见，金额 MUST 经 `ExtraAmountRules`
  整数分校验且由人确认，MUST NOT 猜值补齐。
- **纯本地、零回传**：模型与 native 库随 APK，MUST NOT 运行时下载模型、
  MUST NOT 引入网络客户端或默认回传 SDK；新增依赖 MUST 记录坐标 / License /
  传递依赖审计。
- **可替换架构**：`OcrEngine` 只吐 `OcrResult(text, boxes?)`；上层解析、草稿页、
  去重、统计不依赖具体引擎，后续换引擎或升自动落库不动上层。
- **裁剪为硬要求**：ARM64 单 ABI + 按 V6 ONNX 图裁剪算子 + OpenCV 模块裁剪 +
  R8 / 资源收缩 + 低内存会话策略；MUST 做 16KB 页静态检查与 38 次输出回归。
- **零改表**：`v0.2.131` 可直接覆盖安装，装前仍建议导出备份。

### 4 验收标准（可测）

- 使用者提供的「奖励返还 -¥0.18」截图分享进来，草稿能带出
  `0.18 / 2026-12-01 / 尾号2203 / 12:14:27`，且**金额必须人工确认后才可保存**。
- 分享两次只形成一份草稿，不产生两笔流水；OCR 源永不自动落库。
- 飞行模式可识别；权限列表仍只有 `USE_BIOMETRIC`；相册 / DCIM / Screenshots
  无新增文件；最近任务无截图。
- 既有 `text/plain` 文本入口、自动落库、撤销、备份往返零回归。
- 19 张图各两轮，OCR 原文 / 文本框坐标 / 解析全字段 / 图片尺寸共 38 次输出
  与裁剪前基线逐项一致（含原有错误），不以删失败样例提高成绩。
- 裁剪后 release APK 相对 `v0.2.130` 的增量压到 **~20 MiB 量级**；
  精确数字 MUST 以实现轮同变体 release 实测为准，MUST NOT 在设计里承诺。
- 全量 `scripts/check_*.py` 零失败；push CI 静态检查 / 单测 / Debug /
  Release lintVital 全绿；出包传坚果云。

### 5 被否决方案

| 方案 | 否决理由 |
|---|---|
| OCR 结果直接落库 / 放宽严格门槛 | 撞铁律 2「账要算得准」；金额 OCR 存在小数点丢失、负号丢失差错率 |
| 云端 OCR / 第三方 AI / 端侧大模型 | 数据出厂，撞铁律 1；一木记账、BeeCount 属此类，只借交互不借组件 |
| 截图存进 App 私有目录再识别 | 制造垃圾，回到第 86 批被否决理由 ① |
| 未裁剪直接引 PP-OCRv6 tiny | 实验口径增量 52.84 MiB，与本批「做裁剪」硬要求冲突 |
| ML Kit Chinese bundled | 专有条款、SDK 可能发使用指标且无官方 opt-out；使用者已选 C |
| Tesseract4Android | 中文账单版面最弱（69 字段中 49、30 张截图召回 80% 天花板）；同类仅作兜底 |
| 换引擎时改 `TextIntakeRules` | 违反「可替换接口」约束，且会污染既有文本入口回归 |
| 顺带做多图 / 相册选图 / 关于页手册 | 超出「单张图最小闭环」授权范围 |

## Capabilities

- `screenshot-ocr-intake`：单张分享图 → 端侧 OCR → 纯文本 → 草稿 → 人工确认
- `ocr-engine-pluggable`：引擎适配层与上层解析解耦，保留后续换引擎 / 升自动落库路径
- `ocr-runtime-slimming`：ARM64 单 ABI、算子 / 模块裁剪、低内存会话、16KB 页校验

## Impact

- 代码：`TextIntakeActivity.kt`、新增 `core/ocr/` 适配层、`AndroidManifest.xml`、
  `strings.xml`、`app/build.gradle.kts`、新增静态契约与依赖审计文档。
- Spec：`privacy-security`、`reporting-ui`、`money-precision`、`backup-restore`、
  `build-and-ci` 共 5 个模块 delta。
- 数据：零改表、零改备份格式、零新增权限。
- 运行时：新增一次本地 CPU 推理（目标 ~0.6s 量级），MUST 在后台线程执行，
  MUST NOT 阻塞主线程。
- 兼容：仅 `arm64-v8a`；32 位设备不再出包（见 `design.md` 登记）。

## 风险与限制（如实登记）

- 公开资料显示 HyperOS 截图默认仍存图库 / DCIM / Screenshots，「直接分享不落盘」
  需使用者真机复核；无论外部落不落盘，**App 内零落盘**由本批契约锁死。
- `52.84 MiB`（未裁剪 debug 空 App 增量）与 `20.44 MiB`（同类裁剪后独立研究 APK
  整包）口径不同，MUST NOT 直接相加减或当承诺值。
- PP-OCRv6 tiny 官方标注 49 语言、**不含日文**；本批只认中文账单截图，不扩多语言。
- 模型权重 License 与 SDK 的 Apache-2.0 不等价，MUST 单独核查。
- 真机上裁剪后推理耗时、峰值内存、功耗、16KB 页设备行为，沙盒验不了。
- 截图语义遗留：「奖励返还 -¥0.18」算收入 0.18 还是支出冲减，属记账语义，
  本批只带出原文与金额草稿、由人在草稿页决定，MUST NOT 自动判定方向。
- 后续「草稿质量高 → 升自动落库」仅登记观测口径（本地记录草稿被修改字段比例，
  不上传、不做 UI），**本批不实现**。
