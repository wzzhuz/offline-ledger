# 任务（第 108 批）

- [x] 纯 JVM `core/AppFacts`：CATEGORY_PRIORITY / PRIVACY_BASELINE / MECHANISMS / FAQS
- [x] 三段式 `AboutScreen`（关于 / 机制速查 / FAQ 可展开），版本读 `BuildConfig.VERSION_NAME`
- [x] 设置一级 6 → 7 张卡，隐私基线搬进关于页；NavHost 接 `composable("about")`
- [x] 规则页与 `RULE_PROMPT` 收口到 `AppFacts.CATEGORY_PRIORITY`；`const val` → `val`
- [x] `buildFeatures.buildConfig = true`；版本 0.2.86 → 0.2.87
- [x] 3 版概念预览（圆 / 方 / 完整画布）+ 剪贴板版；落地 A 版自适应矢量
- [x] Manifest `android:icon` / `roundIcon` / alias icon 指向 `mipmap`；shortcuts 拆两个图标
- [x] `AppFactsTest` 4 个 JVM 单测；静态脚本 19 → 20；四件套 / project.md / 活文档 §7.88 / 主 spec
- [ ] 真机：桌面两个图标能区分、圆形/方形遮罩不裁关键笔画、Android 13 主题图标染色正常
- [ ] 真机：关于页三段可展开、版本号与包一致、设置一级 7 张卡零回归、v0.2.86 覆盖安装零回归
- [ ] 若改选 B/C 概念：替换 `ic_launcher_foreground.xml` + monochrome 并重新出包
