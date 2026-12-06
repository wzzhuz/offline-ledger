# 技术设计（第 152 批）

## 1 现状核查（HEAD `9a0801b`）

| 位置 | 现状 |
|---|---|
| `ui/assets/AssetsScreen.kt:1422` | `importLauncher.launch(arrayOf("image/png"))`，按钮「导入 PNG」，标签「预置 / 本机 PNG / 自动」 |
| `AccountCustomIcons.import` | 开两次 `openInputStream`（bounds + decode）→ ARGB_8888 → `require(transparent > 0)` → 白圆底检测（`coverage>=0.80 && whiteRatio>=0.40`）→ bbox 裁方 → 128 白圆底 + 104px → `Bitmap.CompressFormat.PNG` 写 `uuid.png` |
| `AccountCustomIcons.listRefs/load/delete` | 只认 `.png`，`BitmapFactory.decodeFile` |
| `core/AppFacts.kt` | 「自定义账户图标规格」写死「只收透明底纯图形 PNG」 |
| 依赖 | **无** `androidx.exifinterface`；`androidx.core:core-ktx` 不含它 |
| 静态契约 | `check_assets_header_ia.py` 断言 `透明底纯图形` / `require(transparent > 0)` / 白圆底检测；`check_account_icon_import.py` 断言 104px / 白圆底 / 删除保护；`check_preset_icon_sources.py` 断言 NOTICE 历史串与预制 26 个 PNG 数量 |
| workflow | `build.yml` / `release.yml` 各自一段 `run:` 顺序调 `python3 scripts/check_*.py`，新增脚本 MUST 两处都挂 |

## 2 数据模型：新增纯 JVM `core/icon/IconImagePolicy`

**不新增表、不新增依赖、不新增权限。** Android 侧只做解码与 `Matrix`。

```kotlin
enum class IconFormat { PNG, JPEG, WEBP, UNSUPPORTED }

object IconImagePolicy {
    fun detectFormat(bytes: ByteArray): IconFormat   // magic bytes
    fun exifOrientation(bytes: ByteArray): Int       // 1..8，默认 1
    fun countTransparent(px: IntArray): Int          // alpha < 250
    fun estimateSolidBackground(px: IntArray, w: Int, h: Int): Int?  // ARGB，null=复杂背景
    fun removeSolidBackground(px: IntArray, w: Int, h: Int, bg: Int): IntArray
}
```

### 2.1 detectFormat

- PNG：`89 50 4E 47 0D 0A 1A 0A`
- JPEG：`FF D8 FF`
- WebP：`RIFF....WEBP`
- 其他：`UNSUPPORTED` → 「不支持的图片格式，请用 PNG / JPG / WebP」

### 2.2 exifOrientation（零依赖手写，只处理 JPEG APP1）

1. 扫 JPEG 段：从 offset 2 起读 `0xFFxx` marker + 2 字节长度；
   `APP1(0xFFE1)` 且 payload 以 `Exif\0\0` 开头即命中。
2. TIFF header：字节序 `II`/`MM`、magic `0x2A`、IFD0 偏移。
3. 遍历 IFD0 entries 找 tag `0x0112`（Orientation，type SHORT，count 1），取值 1..8。
4. 任何异常 / 未命中 → 返回 1（不旋转）。

**为什么手写**：项目一贯零新增 Gradle 依赖；`androidx.exifinterface` 需新 artifact，
且 `android.media.ExifInterface` 已废弃、只吃文件路径不吃流。约 40 行纯 JVM、可单测。

**已知遗留（登记，不修）**：WebP 的 RIFF/EXIF chunk 不解析，带旋转的 WebP 按不旋转处理；
相册导出的 WebP 极少带 EXIF。JPG 是手机横拍主场景，已覆盖。

### 2.3 estimateSolidBackground

- 采样四条边（每边等距取点，含四角），共约 `4 * min(边采样数, 64)` 个像素。
- 算 RGB 均值 `bg`；统计与 `bg` 的最大通道差 ≤ 24 的样本占比 `consistent`。
- `consistent >= 0.85` → 返回 `bg`（纯色 / 近纯色底，允许轻微 JPEG 压缩噪声）。
- 否则返回 `null` → 复杂背景 / 照片，明确拒绝，**MUST NOT 静默抠成脏图**。
- 整图纯色也能返回 `bg`，但抠完会「全透明」被后续校验拦下，不会产出空图标。

### 2.4 removeSolidBackground（去白边）

抗锯齿边缘像素是「前景 × 背景」混合，直接阈值化会留一圈浅色描边。做法：

```
d(i)   = max(|r-bgr|, |g-bgg|, |b-bgb|)
dmax   = max over pixels of d(i)            // 近似 max|fg-bg|
if dmax < 64: 全透明（整图近似纯色，调用方以「没识别出图形」拒绝）
t0     = 18                                 // JPG 压缩噪声，直接全透明
af     = clamp(d(i) / dmax, 0, 1)           // 抗锯齿像素的混合比例
a      = round(255 * af)
if a < 8:  px = 0
else:
   fg_c = clamp((c - (1 - a/255) * bg_c) / (a/255), 0, 255)   // 颜色反混合
   px = argb(a, fg_r, fg_g, fg_b)
```

用**全图 dmax 归一化**而不是固定阈值，是因为饱和色抗锯齿像素
（如 50% 红 + 50% 白）与白底的最大通道差可达 118，固定 64 阈值会把它
误判成完全不透明、留下一圈带白味的边。归一化后 af≈0.5，反混合能还原出
纯红 (220,20,20)，这才是「去白边」的关键。

返回新数组，MUST NOT 原地改传入数组（单测要同时断言入参不变）。

## 3 导入器改造（`AccountCustomIcons.import`）

```
bytes = openInputStream(uri).use { it.readBytes() }
require(bytes.size <= MAX_BYTES) { "文件过大，请压缩后导入（上限 12MB）" }
fmt = IconImagePolicy.detectFormat(bytes); require(fmt != UNSUPPORTED)
orientation = IconImagePolicy.exifOrientation(bytes)

bounds = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, inJustDecodeBounds)
require(宽高 > 0) / maxSide <= 8192 / 采样 sample
decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts ARGB_8888)
src = applyOrientation(decoded, orientation)   // Matrix: 旋转 / 翻转 1..8
px = IntArray(w*h); src.getPixels(...)

if (IconImagePolicy.countTransparent(px) > 0) {
    // 原有透明底路径，一行不改（含白圆底检测）
} else {
    bg = IconImagePolicy.estimateSolidBackground(px, w, h)
        ?: error("背景太复杂，请换纯色背景图，或用透明底 PNG / WebP")
    val cut = IconImagePolicy.removeSolidBackground(px, w, h, bg)
    src.setPixels(cut, 0, w, 0, 0, w, h)
    // 复用同一次扫描逻辑：重新统计 transparent / bbox
    require(transparent > 0 && maxX >= minX) { "没识别出图形，请换纯色背景或透明底图" }
}
// 之后：bbox 裁成正方形 → 清完全透明像素 RGB 脏值 → 128 白圆底 + 104px
//      → Bitmap.CompressFormat.PNG 写 uuid.png → "custom:<uuid>"
```

关键点：

- **只开一次流**：EXIF / bounds / decode 共用 `bytes`，避免三次 `openInputStream`
  在部分 ContentProvider 上返回不同内容。
- **有 alpha 路径完全不碰**：透明底 PNG / WebP 与改动前逐像素一致；
  原 `require(transparent > 0)`、白圆底检测都保留在这一支，静态契约零改动。
- **无 alpha 路径不套白圆底检测**：白底已被抠掉，再套 `coverage>=0.80 && whiteRatio>=0.40`
  会把正常的「白底彩色 logo」误拒。
- **输出仍是 PNG**：`listRefs` / `load` / `delete` / `.icons.zip` / 渲染全部零改动。
- **方向校正放在抠背景之前**，否则边缘采样会被旋转影响（其实对称，但顺序统一更好测）。

`applyOrientation` 用 `android.graphics.Matrix` + `Bitmap.createBitmap`；
orientation 1 直接返回原 bitmap，MUST NOT 无谓复制。

## 4 UI 与文案

| 位置 | 改后 |
|---|---|
| `AssetsScreen` 文件选择器 | `arrayOf("image/png", "image/jpeg", "image/webp")` |
| 按钮 | 「导入 PNG」→「导入图片」 |
| 标签 | 「预置 / 本机 PNG / 自动」→「预置 / 本机图标 / 自动」 |
| 提示 | 「透明底 PNG / WebP，或纯色底 JPG；复杂背景会被拒绝，App 不做自动抠图」 |
| `AccountIconManageScreen` 空态 | 「导入 PNG」→「导入图片」 |
| `AppFacts` 机制说明 | 保留 128×128 / 104px / 保留原色 / 不进主备份 / 可清理，格式段改写成三种 |
| 错误文案 | 原「请使用透明底 PNG」保留为**有 alpha 路径不可能触发**的兜底；新增「背景太复杂」「文件过大」「不支持的图片格式」三类可读提示 |

注意「App 不做自动抠图」这句现在要改成「只抠纯色背景，复杂背景不做」——
使用者明确接受了这个边界，文案 MUST 如实，不能继续写「完全不抠」。

**NOTICE 预置图标授权说明**：第 112 批历史串「自行准备透明底纯图形 PNG 导入」是
检索结论，保留不动（`check_preset_icon_sources.py` 断言依赖它），另补一句当前格式说明。

## 5 静态契约：`check_icon_formats.py`（新增）

正面锚点：

- `arrayOf("image/png", "image/jpeg", "image/webp")` / `"导入图片"` /
  `IconImagePolicy` / `detectFormat` / `exifOrientation` /
  `estimateSolidBackground` / `removeSolidBackground` / `countTransparent` /
  `setPixels(cut` / `MAX_BYTES` / `AppFacts` 三格式 / 纯 JVM 单测 /
  双 workflow 挂载 / `gradle_matches()`

反面锚点：

- MUST NOT `launch(arrayOf("image/png"))`、MUST NOT `"导入 PNG"` 按钮、
  MUST NOT `androidx.exifinterface` / `ExifInterface` 依赖、
  MUST NOT 在 `build.gradle.kts` 新增 `implementation(...)`、
  MUST NOT 改 `Bitmap.CompressFormat.PNG` / `.png` 文件名 / `val inner = 104`、
  MUST NOT 删 `require(transparent > 0)` / `coverage >= 0.80` / `whiteRatio >= 0.40`

保留：`check_account_icon_import.py` / `check_assets_header_ia.py` /
`check_preset_icon_sources.py` 的既有断言（除文案串同步外）。

## 6 纯 JVM 单测 `IconImagePolicyTest`

- `detectFormat` 对 PNG / JPEG / WebP / 随机字节四类
- `exifOrientation`：手构造最小 JPEG APP1 + TIFF IFD0（orientation=6）→ 6；
  无 APP1 → 1；截断字节 → 1（不崩）
- `estimateSolidBackground`：纯白边 + 红圆 → 白；四角四色渐变 → null；
  JPEG 噪声（±10）仍判纯色
- `removeSolidBackground`：白底红圆 → 外圈透明、中心不透明；
  边缘像素 RGB 不含白晕（R 分量接近纯红）；入参数组不变
- `countTransparent`：透明 PNG 像素数组 > 0；全不透明 = 0

## 7 版本与装包

- `defaultVersionName` / `EXPECTED_VERSION` → `0.2.128`（实现阶段同步，四件套阶段不动）。
- 零改表（DB version 14）→ 直接覆盖安装；Release body 沿用「装前仍建议先导出备份」。
- 双 workflow 静态检查 + 单测 + Debug + lintVital + R8 Release 全绿后，
  打 `v0.2.128` tag、传坚果云 `/my-apps/offline-ledger-releases/`。
- `check_archive_state.py` 当期白名单加 `extend-icon-import-formats`。

## 8 考虑过的其他方案

| 方案 | 为何否决 |
|---|---|
| 只加 `image/jpeg` 到 MIME | 必撞 `require(transparent > 0)` 与白底检测，选了必报错 |
| JPG 整张裁圆当图标 | 破坏 128 白圆底 + 104 透明徽记同构；白底方块、渲染与备份链路全动 |
| `androidx.exifinterface` | 新增 Gradle 依赖，违反项目零依赖约束；手写 40 行可单测 |
| 引入图像分割 / 抠图库 | 违反零依赖 + 零网络，且产出不可控 |
| 复杂背景也硬抠 | 会产出脏图，使用者接受的是「只抠纯色、复杂拒绝」 |
| 把输出改成 JPG/WebP | 破坏 `listRefs` / `.icons.zip` / 26 预制同构，静态契约全翻 |
| D 案（不开放只改提示） | 使用者已明确要开放 JPG 与 WebP |

## 9 已知遗留（登记，不修）

- WebP 的 EXIF 旋转不处理（见 2.2）。
- 纯色底 JPG 若图形本身与背景同色（白底白 logo），抠完会「没识别出图形」被拒；
  不做前景推断，需用户换素材。
- 半透明 WebP 的边缘走「已有 alpha」路径，不额外去杂边。


## 10 真机反馈与修复（2026-12-05 · v0.2.129）

使用者装 v0.2.128 后反馈：**「除了从 iconfont 下载的图片，其他的导入都失败，
也没有失败原因，png 也不行」**，并附三张验证图（南京 / 京东 / 中金财富）。

### 根因（不是素材问题，是实现缺陷）

`AccountCustomIcons.import` 里：

```kotlin
val src = applyOrientation(decoded.copy(Bitmap.Config.ARGB_8888, false), orientation)
...
src.setPixels(cut, 0, w, 0, 0, w, h)     // 第 152 批新增的无 alpha 路径
```

`copy(config, false)` 造的是 **immutable** bitmap，`setPixels` 必抛
`IllegalStateException: Bitmap is immutable`。透明底 PNG（iconfont）走
「有 alpha」旧路径、从不调用 `setPixels`，所以唯独它能成功 —— 与现象完全吻合。
失败原因是一句英文系统异常（或 null），等于「没有失败原因」。

### 三张验证图的格式事实

`file` 命令与 PIL 实测：三张都是 **JPEG 内容、`.png` 后缀、无 alpha、带 EXIF**，
四边背景一致率分别 1.0 / 1.0 / 0.989，`estimateSolidBackground` 全部能识别，
**背景判定不是失败点**。这也印证了 design 第 2.1 节「按 magic bytes 而非扩展名」
是对的：按后缀判会把它们当成 PNG 走错分支。

### 修复（三项，均为 bug 修复，不扩需求边界）

1. `copy(ARGB_8888, true)` —— 让 `setPixels` 可写；顺带消除
   `Bitmap.createBitmap(src,...)` 在 bbox 恰好等于整图时返回 immutable src
   导致 `glyph.setPixels` 崩的隐藏风险。
2. `friendlyImportError(Throwable)` —— 业务中文文案原样保留，系统英文 /
   null 异常包装成中文可读提示，原始异常挂 cause。
3. 账户编辑页失败时**额外弹 Toast**（错误 Text 同时从 `labelSmall` 提到
   `labelMedium`），确保使用者一定看得到原因。

`check_icon_formats.py` 新增正反断言锁死 `copy(..., true)` /
MUST NOT `copy(..., false)` / `friendlyImportError` / Toast，防回归。

### 仍是既定边界（不在本轮放宽）

顶部淡橙渐变的图（中金财富）虽能识别为白底并导入，渐变区会被半透明化，
可能留一层淡色晕；这是「只抠纯色背景」边界内的正常表现。
白底白 logo、WebP EXIF 旋转仍按 design 第 9 节遗留登记，不修。
