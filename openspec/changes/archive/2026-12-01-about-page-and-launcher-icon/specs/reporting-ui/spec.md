# Delta spec：关于页与自有应用图标（第 108 批）

## ADDED Requirement: 三段式关于页

设置一级 SHALL 提供「关于」独立页（第 7 张卡），版式 SHALL 为
「关于 / 机制速查 / 常见问题」三段：

- 「关于」SHALL 显示应用名、从 `BuildConfig.VERSION_NAME` 读取的版本号、
  `AppFacts.PRIVACY_BASELINE`。MUST NOT 硬编码版本号。
- 「机制速查」SHALL 以默认收起、可展开的卡片展示分类生效顺序、
  自动落库严格门槛、不计入收支、虚拟账本只是视图、分期本期对账、
  剪贴板只在显式点入口时读。
- 「常见问题」SHALL 只收排查型问答（微信为何只到草稿、换机怎么迁、
  删流水为何视图还在、重复复制、不联网、包分发提示），
  MUST NOT 用问答承载顺序链。
- 设置页底部原本那段隐私基线文字 SHALL 移入关于页，MUST NOT 两处重复。

#### Scenario: 查分类生效顺序
- **GIVEN** 设置 → 关于
- **WHEN** 点「机制速查」里「分类生效顺序」的「展开」
- **THEN** 显示与「自动记账 → 规则与试解析」页一字不差的优先级链
- **AND** 两处均引用 `AppFacts.CATEGORY_PRIORITY`，静态脚本逐字比对

## ADDED Requirement: 常用口径单一真相

`core/AppFacts` SHALL 为纯 JVM 常量表；关于页、规则页说明与 `RULE_PROMPT`
SHALL 引用同一 `CATEGORY_PRIORITY`，MUST NOT 各写一份字面串。
`RULE_PROMPT` 用字符串模板后 MUST 为 `val` 而非 `const val`。

## ADDED Requirement: 自有自适应图标

- `AndroidManifest` 的 `android:icon` / `roundIcon` 与剪贴板 `activity-alias`
  的 icon SHALL 指向 `mipmap` 自适应图标，MUST NOT 再用
  `@android:drawable/sym_def_app_icon` 或 `@android:drawable/ic_input_add`。
- 图标 SHALL 为纯矢量（foreground / background / monochrome 三层），
  零 PNG、零新增依赖；`minSdk 26` 全覆盖。
- 主 App 与「剪贴板记账」桌面入口 SHALL 用同族前景 + 不同背景色 +
  剪贴板角标加以区分；两个静态 shortcut MUST 用各自图标。

#### Scenario: 桌面两个入口可区分
- **GIVEN** 安装 v0.2.87 后的桌面
- **WHEN** 查看两个 launcher 图标
- **THEN** 主 App 为深墨蓝账本，剪贴板记账为墨绿底 + 账本 + 剪贴板角标
- **AND** 圆形 / 方形遮罩下账本主体与勾不被裁掉，Android 13 主题图标能染色

零改表（version 仍 9）、零改备份 DTO / CSV / 统计 SQL / 4 Tab / 自动记账逻辑，
可直接覆盖 v0.2.86。
