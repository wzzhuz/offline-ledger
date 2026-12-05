# extend-icon-import-formats（第 152 批 · v0.2.128）

## Why

使用者在 v0.2.127 验证通过后问：「导入自定义图标当前只支持 PNG，是否应该开放 JPG 格式」。

现状核查（HEAD `9a0801b`）：

- `AssetsScreen` 文件选择器是 `arrayOf("image/png")`，按钮写「导入 PNG」。
- `AccountCustomIcons.import` 第一步 `require(transparent > 0)`：JPG 无 alpha 通道，
  放行必然报「请使用透明底 PNG」；第二步白圆底检测也必然命中（JPG 一定有背景）。
  所以**只把 JPG 加进 MIME 白名单 = 给用户一个能选、选了必报错的入口**。
- 内部始终存 `uuid.png`（128×128 白圆底 + 104px 透明徽记），26 个预制、
  渲染 `Color.Unspecified`、备份 `.icons.zip`、孤儿清理全按 PNG 同构。
- 零新增 Gradle 依赖（`BitmapFactory` / `Canvas` / 文件流手写）；
  仓库里**没有** `androidx.exifinterface`，手机横拍 JPG 的 EXIF 方向需要自己处理。

使用者拍板：**① 开放 JPG ② 接受「只抠纯色背景、复杂背景直接拒绝」的能力边界
③ 顺带开放 WebP**。

## 对齐结论（阶段 0 · 已经使用者确认）

| # | 项 | 结论 |
|---|---|---|
| 1 | 要解决什么 | 手头只有 JPG 的用户导入被拒；同时不破坏「自定义与预制同构」的图标体系，并顺带收 WebP |
| 2 | 改什么 / 不改什么 | 改文件选择器 MIME、导入器解码前处理（EXIF 方向 / 纯色背景抠透明）、UI 与 `AppFacts` 文案、静态契约与纯 JVM 单测；**不改**预制 26 个 PNG、128×128 / 104px 口径、`Color.Unspecified` 渲染、内部 `uuid.png` 存储格式、备份 `.icons.zip` 与孤儿清理链路、零新增 Gradle 依赖、零网络零运行时权限、DB version 14 |
| 3 | 关键约束 | 输出 MUST 仍是 128×128 白圆底 + 104px 透明徽记并存成 PNG；零新增依赖，EXIF 方向 MUST 手写最小解析；**复杂背景 / 照片 MUST 明确拒绝，不静默抠成脏图**；透明底 PNG / WebP 回归零变化；抠图 MUST 做颜色反混合去白边 |
| 4 | 验收标准 | 透明底 PNG / WebP 走原路径零变化；纯色底 JPG 导入后与预制并排观感一致；复杂背景明确提示；EXIF 90° 横拍图方向正确；纯 JVM 单测覆盖格式 / 方向 / 背景判定 / 去白边；旧 `custom:` 引用与备份往返不丢；CI 全绿、`v0.2.128` 出包并传坚果云 |
| 5 | 被否决方案 | 只改 `image/png` → `image/*`（必撞「无透明区域」）；JPG 整张裁圆当图标（破坏同构、白底方块、观感不一致）；引入图像分割 / 抠图库（违反零依赖）；只加 JPG 不加 WebP（WebP 原生带 alpha，成本几乎为零，没理由不收）；不开放只改提示（D 案，使用者已明确要开放） |

### 取舍说明

**格式扩展的本质不是白名单，是「无 alpha 输入要不要在 App 内变成 alpha」**。
所以把决策收敛成一条：有透明 → 走原管道；无透明 → 只允许纯色/近纯色背景，
抠成透明后再走原管道。这样输出格式、渲染、备份、静态契约全不用动。

WebP 天然带 alpha，多数情况直接走原管道；不带 alpha 的 WebP 与 JPG 同路径处理。

## What Changes

### 1 输入格式

- 文件选择器：`image/png` / `image/jpeg` / `image/webp`；按钮「导入 PNG」→「导入图片」。
- 导入器读一次字节，按 magic bytes 显式校验三类，其他格式给可读提示。
- 单次读取上限（建议 12MB）， MUST NOT 把整图无上限读进内存。

### 2 新增纯 JVM 策略对象 `core/icon/IconImagePolicy`

把可测逻辑从 Android `Bitmap` 里抽出来（沿用 `CostNet` / `SettlementNet` 的做法）：

- `detectFormat(bytes)` → `PNG / JPEG / WEBP / UNSUPPORTED`
- `exifOrientation(bytes)` → 1..8（最小 JPEG APP1 / TIFF IFD0 tag `0x0112` 解析，零依赖）
- `estimateSolidBackground(px, w, h)` → 背景色或 `null`（四边采样 + 一致性判定；复杂背景返回 null）
- `removeSolidBackground(px, w, h, bg)` → 新像素数组（线性 alpha + 颜色反混合去白边）
- `countTransparent(px)` → 是否已有 alpha

`AccountCustomIcons` 只负责解码、`Matrix` 应用方向、写回像素、裁切与同构输出。

### 3 两条路径

```
有 alpha（透明底 PNG / WebP）
  → 原路径：白圆底检测 → bbox 裁方 → 清透明 RGB → 128 白圆底 + 104 徽记 → uuid.png

无 alpha（JPG / 不透明 WebP）
  → EXIF 方向校正
  → estimateSolidBackground
     · null        → 明确拒绝「背景太复杂，请换纯色背景图或透明底 PNG / WebP」
     · 有背景色    → removeSolidBackground（去白边）
                    → 校验「确实抠出透明 + bbox 明显小于整图」，否则拒绝
  → 复用后续同构输出
```

原「白圆底 / 大面积白底」检测保留在**有 alpha 路径**（防透明底 PNG 自带白圆）；
无 alpha 路径由抠图本身消掉白底，MUST NOT 再套一次导致误拒。

### 4 文案

- `AppFacts`「自定义账户图标规格」：改为「透明底 PNG / WebP，或纯色底 JPG；复杂背景会被拒绝」，
  保留 128×128 / 104px / 保留原色 / 不进主备份 / 可清理未使用文件等既有口径。
- `AssetsScreen` 提示、管理页空态、错误文案同步；MUST NOT 残留「只收 PNG」的误导。
- `NOTICE` 预置图标授权说明里的历史串「自行准备透明底纯图形 PNG 导入」保留（它是第 112 批
  检索结论，不是导入说明），另补一句当前支持格式。

### 5 不改

预制 26 个 PNG 零改动；`tools/build_account_icons.py` 104px 口径零改动；
内部文件名仍是 `.png`；`listRefs` / `load` / `delete` / 备份 `.icons.zip` 零改动；
`check_account_icon_import.py` 的 104px / 白圆底 / 删除保护断言零改动；
DB version 14 零改表，可直接覆盖安装。

## 验收标准（可测）

- MIME 三种齐全；透明底 PNG / WebP 导入结果与改动前逐像素一致（回归单测）
- 纯白底 + 红色圆的 JPG：外圈 alpha=0、中心 alpha=255、边缘像素无白晕
- 渐变 / 多色背景：返回 null 并被明确拒绝，图标引用保持原值
- 构造最小 JPEG APP1 EXIF orientation=6：方向校正后图形正立
- 旧 `custom:<uuid>` 引用、`.icons.zip` 往返、孤儿清理零回归
- 新增 `check_icon_formats.py` 主动拦截「`image/png` 独占」「导入 PNG 按钮」「引入 exifinterface 依赖」
- 本地全量 `check_*.py` 零失败；push CI / release 全绿，`v0.2.128` tag + 坚果云 step 未跳过

## 真机验收（本轮不勾，实施后由使用者确认）

- [ ] 相册里选 JPG 能进，不再报「请使用透明底 PNG」
- [ ] 纯色底 JPG 导入后与 26 个预制并排，大小 / 白圆底 / 颜色一致
- [ ] 边缘没有一圈白边或灰边
- [ ] 手机横拍带 EXIF 旋转的图方向正确，没有躺倒
- [ ] 复杂背景照片被明确提示，且不产生脏图标
- [ ] WebP（带 alpha 与不带 alpha 各一张）都能进
- [ ] 原有透明底 PNG 导入零变化；旧自定义图标引用不丢
- [ ] v0.2.128 覆盖安装 v0.2.127 不丢数据、不崩

## 备注

- 目标版本 `v0.2.128`；本批零改表，装前仍建议导出备份。
- 批次号第 152 批；`check_archive_state.py` 当期白名单同步登记本 change。
