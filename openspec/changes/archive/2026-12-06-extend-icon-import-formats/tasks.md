# 任务（第 152 批 · v0.2.128）

> 阶段 0 五项对齐结论与三拍板项（开放 JPG / 接受纯色边界 / 顺带 WebP）已经使用者确认；
> 步骤 1 判定「需要建 change」。**实施尚未开始**，逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 五项对齐结论经使用者确认
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认（change-id `extend-icon-import-formats`）
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [x] 0.4 四件套经使用者确认；推送前已回显目标仓库与本地源目录
- [x] 0.5 推送 `da2da02` 后 API 校验四件套顶层与 3 个 delta 模块齐全

## 1 纯 JVM 策略对象

- [x] 1.1 新建 `core/icon/IconImagePolicy.kt`，纯 JVM、零 Android 依赖
- [x] 1.2 `detectFormat`：PNG / JPEG / WEBP magic bytes，其他 UNSUPPORTED
- [x] 1.3 `exifOrientation`：最小 JPEG APP1 / TIFF IFD0 tag `0x0112`，异常返回 1
- [x] 1.4 `countTransparent` / `estimateSolidBackground`（四边采样 + 一致性 ≥0.85）
- [x] 1.5 `removeSolidBackground`：线性 alpha + 颜色反混合去白边，返回新数组、入参不变
- [x] 1.6 MUST NOT 引入 `androidx.exifinterface` 或任何新 Gradle 依赖

## 2 导入器改造

- [x] 2.1 `import` 改读一次 `bytes`，加 `MAX_BYTES` 上限与格式校验
- [x] 2.2 `applyOrientation`：`Matrix` 处理 orientation 1..8，1 直接返回原 bitmap
- [x] 2.3 有 alpha 路径一行不改（含 `require(transparent > 0)` 与白圆底检测）
- [x] 2.4 无 alpha 路径：估背景 → null 明确拒绝 → 抠图 + 去白边 → 校验透明与 bbox → 写回 `setPixels`
- [x] 2.5 输出仍是 `uuid.png` / 128 白圆底 / 104px / `Bitmap.CompressFormat.PNG`
- [x] 2.6 `listRefs` / `load` / `delete` / 备份 `.icons.zip` / 孤儿清理零改动

## 3 UI 与文案

- [x] 3.1 `AssetsScreen` MIME 三种、按钮「导入图片」、标签「本机图标」
- [x] 3.2 提示改「透明底 PNG / WebP，或纯色底 JPG；复杂背景会被拒绝」
- [x] 3.3 `AccountIconManageScreen` 空态「导入 PNG」→「导入图片」
- [x] 3.4 `AppFacts`「自定义账户图标规格」同步三格式，保留 128 / 104 / 原色 / 备份口径
- [x] 3.5 「App 不做自动抠图」改成「只抠纯色背景，复杂背景不做」，如实反映边界
- [x] 3.6 NOTICE 历史串保留，补一句当前格式说明
- [x] 3.7 新增三类可读错误提示：不支持格式 / 文件过大 / 背景太复杂

## 4 静态契约与单测

- [x] 4.1 新增 `check_icon_formats.py`，正 / 反锚点见 design 第 5 节
- [x] 4.2 双 workflow 挂载新脚本
- [x] 4.3 新增 `IconImagePolicyTest` 纯 JVM 单测（格式 / EXIF / 背景 / 去白边 / 透明计数）
- [x] 4.4 `check_assets_header_ia.py` / `check_preset_icon_sources.py` 文案断言同步
- [x] 4.5 `check_archive_state.py` 当期白名单加本 change
- [x] 4.6 本地 `scripts/check_*.py` 全量零失败；`check_kotlin_strings.py` 零奇数引号

## 5 文档与发版

- [x] 5.1 主 spec `reporting-ui` / `backup-restore` / `build-and-ci` 补第 152 批留痕
- [x] 5.2 活文档 §7.126 登记「无 alpha 输入 → 纯色背景抠透明」与 EXIF 手写解析
- [x] 5.3 真机清单加 8 条；`openspec/project.md` 登记第 152 批
- [x] 5.4 `defaultVersionName` / `EXPECTED_VERSION` → `0.2.128`
- [x] 5.5 push CI `47533112875` conclusion=success（静态检查 / 单测 / Debug / Release lintVital）
- [x] 5.6 release `47533624092` success；tag `v0.2.128`；附件 `offline-ledger-v0.2.128-release-31e07586.apk`（3,788,544 B）；坚果云 step success
- [x] 5.7 实测编号回填（不出包、不升版本）


---

## 实测结果（2026-12-05）

- 实现 commit `524bdf0`（含第 151 批归档 + 第 152 批实现）；
  Trees API 按该 sha 逐文件比对 26 个文件 blob 全一致。
- **首次 push CI `47532429736` 失败**：`:app:compileDebugUnitTestKotlin` 编译错，
  `IconImagePolicyTest.kt:88` 对 `Int` 调了 `roundToInt()`（只支持 Float/Double）。
  修复 commit `31e0758`：整数除法直接取整，移除多余 import。
- 复跑 push CI `47533112875` **success**；按 `31e0758` 逐文件比对 PASS。
- release `47533624092` **success**：单元测试 / R8 Release / 创建 tag / 坚果云
  四步全绿；`v0.2.128` 附件 `offline-ledger-v0.2.128-release-31e07586.apk`。
- 本轮**真机 8 项仍未确认**：抠图白边、EXIF 方向、与预制并排观感、
  复杂背景拒绝、WebP 两张、旧 PNG 回归、覆盖安装，均需装到手机看。
  等使用者明确确认后再按「组级确认」回填，届时再归档本 change。


---

## 真机反馈与修复（2026-12-05 · v0.2.129）

- [x] 使用者反馈「除 iconfont 透明底 PNG 外全部导入失败、无失败原因、png 也不行」，附三张验证图
- [x] 实测三图均为 **JPEG 内容 / `.png` 后缀 / 无 alpha / 带 EXIF**；背景一致率 1.0 / 1.0 / 0.989，背景判定不是失败点
- [x] 根因：`copy(ARGB_8888, false)` 不可变 bitmap + 新增 `setPixels` → `IllegalStateException`
- [x] 修复：改 `copy(ARGB_8888, true)`；`friendlyImportError` 中文兜底；失败弹 Toast + 错误文案提级
- [x] `check_icon_formats.py` 加正反断言锁死；主 spec 与 design 第 10 节留痕
- [x] 版本升 `0.2.129`；Release 模板去掉写死的「v0.2.126」旧批次号
- [ ] 真机 8 项仍待使用者重新确认（本轮只修 bug，不代替真机验收）


### 实测编号（v0.2.129 · 2026-12-05）

- 修复 commit `92c6e94`；push CI `47537658664` conclusion=success
  （静态检查 / 单测 / Debug / Release lintVital 全绿）。
- release `47538169997` conclusion=success：单元测试 / R8 Release /
  创建 tag / 坚果云四步全绿。
- tag `v0.2.129`，附件 `offline-ledger-v0.2.129-release-92c6e948.apk`
  （3,788,544 B）；Release 说明已去掉写死的旧批次号。
- 真机 8 项仍待使用者重新验证；本轮**不出包之外无额外改动、不升更多版本**。


---

## 归档回填（2026-12-06）

- [x] 使用者回复「可以归档」，按第 140 / 150 / 151 批口径
      **组级确认，非逐条点验**：v0.2.129 真机反馈「可以导入了」，
      8 项观感（白边 / EXIF / 与预制并排 / 复杂背景 / WebP / 旧 PNG 回归 /
      覆盖安装）未逐条回报，仍由使用者持续观察。
- [x] 3 份 delta 的 **7 条 ADDED + 3 条 MODIFIED（合计 10 条 Requirement）/
      15 个 Scenario** 逐条合入 `reporting-ui` / `backup-restore` / `build-and-ci`
      三个主 spec；1 条 REMOVED 不进主 spec。
- [x] 第 152 批「修订留痕」改写为「归档合并」正式章节；
      v0.2.129 immutable bitmap 真机修复小节保留为历史补充。
- [x] change 移入 `openspec/changes/archive/2026-12-06-extend-icon-import-formats/`
- [x] `check_archive_state.py` 白名单移除本 change，新增
      「主 spec MUST 已合入第 152/153 批」断言
- [x] 实测编号：v0.2.128 `47533112875` / `47533624092`；
      真机修复 v0.2.129 `47537658664` / `47538169997`；全部 success。
- [x] 本轮只归档与合并 spec：**不出包、不升版本、不改代码**。
