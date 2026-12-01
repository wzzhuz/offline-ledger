# 设计决策（第 108 批）

## 1. 关于页为什么不是纯 FAQ

`CATEGORY_PRIORITY` 是一条**顺序链**（手选 > 文本规则 > 对方历史 > 账单映射），
写成 `Q：分类怎么来的？A：先看…再看…` 会变成一段长文字，扫一眼抓不住。
FAQ 擅长「出问题了怎么办」：微信为何只到草稿、换机怎么迁、删了流水为何视图还在。
所以按「关于 / 机制速查 / FAQ」三段，机制与排查各归其位。

## 2. 口径单一真相

此前分类优先级同时写在：规则页小字（「本列表」）、`RULE_PROMPT`
（「我在草稿里手选 > 文本分类规则」）、`docs/自动记账规则生成提示词.md`、
结构化列表卡。第 95 批「主账本明细默认不显示」那种腐化就是多份拷贝导致的。

做法：`core/AppFacts.CATEGORY_PRIORITY` 一处定义；规则页拼接该常量，
`RULE_PROMPT` 由 `const val` 改成 `val` 后用字符串模板 `${...}`，
关于页机制速查直接读常量。`check_about_and_launcher.py` 断言旧字面串 MUST 清除。

## 3. 版本号

`BuildConfig.VERSION_NAME`。AGP 8 默认关闭 `buildConfig`，已在
`buildFeatures` 显式打开。MUST NOT 在 UI 里硬编码 `0.2.xx`。

## 4. 图标：纯矢量自适应，不用位图插画

`minSdk = 26` → 所有目标设备都支持 Adaptive Icon，`mipmap-anydpi-v26`
一套即可，不用为任何密度出 PNG。桌面实际显示 48dp，各 ROM 还会套遮罩；
Android 13+ 主题图标会把前景**单色化重染**，位图插画在这个尺寸下细节全糊。

App 内已有 92 个 Tabler 描边矢量（`strokeWidth=2`、round cap），
用同一套语言画 launcher：白色描线账本 + 装订孔 + 三条账目线 + 右下勾，
深墨蓝 `#1F3A5F` 背景；`<monochrome>` 复用前景路径供主题图标染色。

**双入口区分（4A）**：主 App 深墨蓝账本；剪贴板记账同一账本前景 +
右下剪贴板角标 + 墨绿 `#2E6B5E` 底。一眼看出「同一家、不同入口」。
两个长按 shortcut 也拆成 `ic_shortcut_record` / `ic_shortcut_clipboard`，
不再共用系统加号。

## 5. 预览与落地

3A 要求先出 3 版概念预览：A 账本+勾（推荐）/ B 账本+小锁 /
C 账本+断云，附圆形 / 方形 / 完整画布三种遮罩。本批**落地推荐版 A**，
并在交付时附上预览图；若改选 B/C 只需替换 `ic_launcher_foreground.xml`
与其 monochrome 副本，Manifest / shortcut / 逻辑全部不动。

## 6. 边界

- 剪贴板版前景的角标压在本子右下，48dp 下仍可辨；若真机嫌挤，
  把角标外移到 84..96 并接受圆形遮罩下轻微裁切。
- `<monochrome>` 属性由 API 33 引入，但放在 `anydpi-v26` 内：
  aapt 用 compileSdk 36 编译认识该属性，低版本 `AdaptiveIconDrawable.inflate`
  跳过未知属性，行为零影响。
- 静态 shortcut 用 vector drawable：API 26+ 支持，minSdk 26 全覆盖。
- 隐私基线文字从设置页移除，关于页是唯一出口；`check_settings_menu.py`
  断言设置一级 7 张卡且不再含这段灰字。
