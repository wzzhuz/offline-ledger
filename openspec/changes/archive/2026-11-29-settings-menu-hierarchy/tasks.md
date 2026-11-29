# 第 96 批 Tasks

## 实现

- [x] `SettingsScreen.kt`：删 4 个 `SectionTitle` 调用与 `private fun SectionTitle`；一级改为 6 张卡（数据与备份 / 自动记账·文本诊断 / 记账配置 / 虚拟账本 / 偏好 / 安全）+ 底部隐私文字；`tags` / `bulk` / `trash` 不再挂一级。
- [x] `SettingsPages.kt`：`LedgerSettingsScreen` → `RecordConfigSettingsScreen`，标题「记账配置」，五项平铺（分类 / 标签 / 模板与周期 / 规则 / 预算），删 `settingsVm()` / 回收站 / 健康自检。
- [x] `SettingsPages.kt`：`BackupSettingsScreen` 加 `onOpenTrash` 参数、回收站卡片、健康自检 Button 与 `healthText` 显示。
- [x] `LedgerApp.kt`：改 import；`composable("backup")` 接 `onOpenTrash`；`composable("ledger")` 调 `RecordConfigSettingsScreen`；route 字符串逐字不动。
- [x] `build.yml` 静态检查步骤注册 `check_settings_menu.py`（缩进 10 空格）。

## 规格与脚本

- [x] `reporting-ui` 1 MODIFIED + 1 ADDED，逐块比对与主 spec 正文一致。
- [x] 新增 `scripts/check_settings_menu.py`：一级无组标题 / 6 张卡 / 元数据入口不在一级 / 两个二级页内容 / NavHost 八个 route / `onOpenTrash` 接线。
- [x] 从 `check_virtual_books.py` 移除第 95 批已过期的设置菜单断言。
- [x] 版本号 0.2.74 → 0.2.75（`build.gradle.kts` / `check_record_layout.py` / `check_text_intake.py` / `check_virtual_books.py`）。
- [x] `project.md` 追加第 96 批；活文档追加 §7.76。
- [x] 四件套归档到 `openspec/changes/archive/2026-11-29-settings-menu-hierarchy/`。

## 验证

- [x] 15 个静态检查全 PASS
- [x] `testDebugUnitTest` + `assembleDebug` + `assembleRelease`（lintVital）全绿
- [x] main 编译校验 + 出包 CI 全绿，「上传到坚果云」step success
- [x] 按 commit sha 逐文件比对关键文件一致

## 真机待验（CI 全绿不替代观感验收）

- [ ] 设置第一屏没有分组小节标题，只有 6 张卡 + 底部隐私文字
- [ ] 「记账配置」里 分类 / 标签 / 模板与周期 / 规则 / 预算 五项都能进
- [ ] 「数据与备份」里能进「回收站」、能跑「账本健康自检」且结果显示出来
- [ ] 一级不再出现标签管理 / 规则列表 / 回收站
- [ ] 虚拟账本、自动记账、偏好、安全四个一级入口零回归
- [ ] 从 v0.2.74 覆盖安装零回归；4 Tab / 记一笔 / 明细 / 统计零回归
- [ ] 360dp 窄屏一级 6 张卡不拥挤、summary 不被截断得看不懂
