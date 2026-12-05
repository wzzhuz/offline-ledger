# 任务（第 152 批 · v0.2.128）

> 阶段 0 五项对齐结论与三拍板项（开放 JPG / 接受纯色边界 / 顺带 WebP）已经使用者确认；
> 步骤 1 判定「需要建 change」。**实施尚未开始**，逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 五项对齐结论经使用者确认
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认（change-id `extend-icon-import-formats`）
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [ ] 0.4 四件套经使用者确认后，推送前回显目标仓库与本地源目录并等确认
- [ ] 0.5 推送后用 GitHub API 按 commit sha 逐文件比对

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
- [ ] 5.5 push CI 全绿（静态检查 / 单测 / Debug / Release lintVital）
- [ ] 5.6 手动 release：`v0.2.128`、R8、坚果云 `/my-apps/offline-ledger-releases/`
- [ ] 5.7 实测编号回填（不出包、不升版本）
