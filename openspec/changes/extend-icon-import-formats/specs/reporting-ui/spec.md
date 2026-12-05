# Delta for reporting-ui

## ADDED Requirements

### Requirement: 自定义图标导入收 PNG / JPG / WebP 三种格式

账户编辑页的图标文件选择器 SHALL 同时接受
`image/png`、`image/jpeg`、`image/webp`，按钮文案 SHALL 从「导入 PNG」
改为「导入图片」，MUST NOT 再暗示只支持 PNG。

系统 SHALL 在导入前按 magic bytes 显式识别三种格式；
其他格式 SHALL 明确提示「不支持的图片格式，请用 PNG / JPG / WebP」。
单次读取 SHALL 有字节上限，MUST NOT 把整图无上限读进内存。

**理由**：使用者手头只有 JPG 时导入被拒；WebP 原生带 alpha，
与现有管道几乎零成本兼容，没理由不收。

#### Scenario: 三种格式都能被选中

- **GIVEN** 相册里各有一张 PNG / JPG / WebP
- **WHEN** 点「导入图片」打开文件选择器
- **THEN** 三种都能选中并进入导入流程，MUST NOT 被 MIME 过滤掉

#### Scenario: 超大全图不 OOM

- **GIVEN** 一张超过字节上限的图片
- **WHEN** 确认导入
- **THEN** 明确提示「文件过大，请压缩后导入」，图标引用保持原值
- **AND** MUST NOT 因无上限读字节导致 OOM

---

### Requirement: 无 alpha 输入按纯色背景抠成透明且复杂背景明确拒绝

导入器 SHALL 把像素分成两条路径：

- **已有透明像素**（透明底 PNG / WebP）→ 走原有管道，逐像素行为零改动，
  含原「白圆底 / 大面积白底」检测。
- **完全不透明**（JPG / 不透明 WebP）→ 估算纯色背景；
  背景一致（边缘样本与均值差 ≤24 的占比 ≥0.85）时 SHALL 抠成透明，
  并按线性 alpha 做颜色反混合，MUST NOT 留一圈浅色描边；
  背景不一致（照片 / 渐变 / 多色）时 SHALL 返回 null 并**明确拒绝**，
  MUST NOT 静默产出脏图标。

抠图后 SHALL 校验「确实抠出透明区域」且「非透明 bbox 明显小于整图」，
否则明确提示「没识别出图形，请换纯色背景或透明底图」。
无 alpha 路径 MUST NOT 再套一次白圆底检测，避免把正常的
「白底彩色 logo」误拒。

**理由**：JPG 无 alpha，直接放行必撞原「请使用透明底 PNG」；
使用者明确接受「只抠纯色、复杂背景拒绝」的能力边界。

#### Scenario: 纯白底红色圆的 JPG

- **GIVEN** 一张纯白底、中心红色圆的 JPG
- **WHEN** 确认导入
- **THEN** 外圈 alpha 为 0、中心不透明、边缘像素不含白晕
- **AND** 输出与预制图标同构，图标引用更新为新的 `custom:<uuid>`

#### Scenario: 复杂背景被明确拒绝

- **GIVEN** 一张风景照片或多色渐变背景的 JPG
- **WHEN** 确认导入
- **THEN** 提示「背景太复杂，请换纯色背景图，或用透明底 PNG / WebP」
- **AND** 图标引用保持原值，MUST NOT 写入任何文件

---

### Requirement: EXIF 方向校正且零新增依赖

系统 SHALL 对 JPEG 读取 EXIF Orientation（TIFF IFD0 tag `0x0112`，值 1..8），
在抠背景之前用 `Matrix` 校正旋转 / 翻转。
解析 SHALL 由纯 JVM 代码完成，MUST NOT 新增 `androidx.exifinterface`
或任何 Gradle 依赖；解析异常 / 无 APP1 段 SHALL 返回 1（不旋转）且不崩。

**理由**：手机横拍 JPG 常带 EXIF 旋转，`BitmapFactory` 不自动处理；
项目一贯零新增依赖，手写最小解析可单测。

#### Scenario: 横拍图标不躺倒

- **GIVEN** 一张 EXIF orientation=6（顺时针 90°）的纯色底 JPG
- **WHEN** 确认导入
- **THEN** 校正后图形正立，与相册预览方向一致
- **AND** `build.gradle.kts` 无新增 `implementation`，无 `ExifInterface` 引用

---

### Requirement: 导入文案如实反映能力边界

`AppFacts`「自定义账户图标规格」SHALL 写明
「透明底 PNG / WebP，或纯色底 JPG；复杂背景会被拒绝」，
并保留 128×128 白圆底、104px 徽记、保留原色、不进加密主备份、
可清理未使用文件等既有口径。

原文「App 不做自动抠图」SHALL 改为「只抠纯色背景，复杂背景不做」，
MUST NOT 继续写「完全不抠」误导使用者。
账户编辑页提示与图标管理页空态 MUST 同步，MUST NOT 残留「导入 PNG」。

#### Scenario: 关于页说法与真机一致

- **GIVEN** 打开关于 → 机制说明 → 自定义账户图标规格
- **WHEN** 阅读正文
- **THEN** 出现三种格式与「复杂背景会被拒绝」
- **AND** MUST NOT 出现「只收透明底纯图形 PNG」或「不做自动抠图」旧串

## MODIFIED Requirements

### Requirement: 自定义图标导入的同构输出（原第 82 / 111 / 112 批）

**变更**：输入格式扩展为三种，但输出契约不变 ——
所有格式导入后 SHALL 统一存成 `128×128` 白圆底 +
中央 `104px` 透明徽记的 `uuid.png`，渲染仍走 `Color.Unspecified` 保留原色。
`listRefs` / `load` / `delete`、`.icons.zip` 伴随包与孤儿清理 SHALL 零改动。

原有透明底校验（`require(transparent > 0)`）与白圆底检测
（coverage ≥0.80、whiteRatio ≥0.40）SHALL 保留在**已有 alpha 路径**，
MUST NOT 被新分支绕过或删除。

**理由**：格式扩展的本质是「无 alpha 输入在 App 内变成 alpha」，
不是换输出格式；同构一旦破坏，26 个预制、渲染、备份、静态契约全要翻。

#### Scenario: 透明底 PNG 零回归

- **GIVEN** 一张原先可导入的透明底 PNG
- **WHEN** 用新版本导入
- **THEN** 输出像素与改动前一致，走原有透明底路径
- **AND** 白圆底检测仍会拒绝自带白圆底的透明 PNG

#### Scenario: 旧引用与备份往返不丢

- **GIVEN** 已有账户引用 `custom:<uuid>`，并导出过 `.icons.zip`
- **WHEN** 升级到新版本后查看 / 恢复备份
- **THEN** 图标照常显示，MUST NOT 因文件名或解码路径变化而丢失

## REMOVED Requirements

### Requirement: 非透明图一律明确拒绝（第 82 批口径）

移除原因：使用者明确要开放 JPG，并接受「只抠纯色背景」的边界。
原 Scenario「无透明区域的普通照片 → 请使用透明底 PNG」拆成两条新 Scenario：
纯色背景可抠图导入、复杂背景仍明确拒绝（提示文案改为「背景太复杂」）。
归档本 change 时 MUST NOT 把这条误合并为「所有非透明图都接受」。
