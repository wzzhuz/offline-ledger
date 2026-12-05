# Delta for build-and-ci

## ADDED Requirements

### Requirement: 关于页静态契约随交互边界整体翻转

`check_about_and_launcher.py` 的关于页断言 SHALL 整体翻转：

- 正面锚点 MUST 含：`"版本说明"` / `"机制说明"` / `"案例"` / `"常见问题"` /
  `AboutDetailScreen(` / `AppFacts.resolve(` / `CASE_STUDIES` / `bodyLarge` /
  `.clickable(` / `BuildConfig.VERSION_NAME` /
  `composable("about-detail/{group}/{index}")` / `SettingsPageTopBar`
- 反面锚点 MUST 主动拦截：`ExpandableCard` / `"展开"` / `"收起"` /
  `"机制速查"`；`MECHANISMS` 里 MUST NOT 含「中奖返款怎么记」
  「余额调整怎么用」
- `CASE_STUDIES` 三条标题与关键数字（10,30,20 / 100,60,40 / 1,000.00）
  MUST 逐项断言

图标 / Manifest / `CATEGORY_PRIORITY` 单一真相 / 双 workflow 挂载 /
`gradle_matches()` 断言 SHALL 零改动。

**理由**：第 150 批的教训是「边界翻转时旧口径要同时进反面断言」，
否则「改了但没改干净」不会被 CI 拦下。

#### Scenario: 旧展开卡残留被拦下

- **GIVEN** 有人恢复 `ExpandableCard` 或「展开」按钮
- **WHEN** 跑 `check_about_and_launcher.py`
- **THEN** 返回非 0 并列出具体残留锚点

---

### Requirement: 单测覆盖四块解析与三条案例短行

`AppFactsTest` SHALL 把「余额调整怎么用」「中奖返款怎么记」两条断言
从 `MECHANISMS` 移到 `CASE_STUDIES`，并新增：
`resolve` 四个 group 各自可解析、未知 group 与越界 index 返回 null、
三条案例各 6~9 行且每行 ≤28 字、关键数字齐全。
`MECHANISMS.size == 11` / `CASE_STUDIES.size == 3` / `FAQS.size == 6`
SHALL 有显式断言。

`check_kotlin_strings.py` SHALL 保持零奇数引号（转义 `\n` 口径不变）。
`check_archive_state.py` 当期白名单 SHALL 登记
`refine-about-page-sections`。

#### Scenario: 纯文案改动也要过全量脚本

- **GIVEN** `AppFacts` 新增 `CASE_STUDIES` 与 `resolve`
- **WHEN** 跑本地全量 `scripts/check_*.py`
- **THEN** 零失败，push CI 静态检查 / 单测 / Debug / Release lintVital 全绿

---

### Requirement: 版本单一真相升到 0.2.127 并出包

`app/build.gradle.kts` 的 `defaultVersionName` 与
`scripts/version_contract.py` 的 `EXPECTED_VERSION` SHALL 同步为 `0.2.127`，
其余脚本 MUST NOT 出现 `0.2.x` 字面量。
本批零改表（DB version 14），Release body SHALL 沿用
「可直接覆盖安装、装前仍建议先导出备份」，MUST NOT 写「必须卸载重装」。

系统 SHALL 保证 release workflow 产出 `v0.2.127` tag 与
坚果云 `/my-apps/offline-ledger-releases/` 上传且 step 未跳过。

#### Scenario: 发版产物可辨别新旧

- **GIVEN** 实现推到 main 并手动触发 release
- **WHEN** workflow 跑完
- **THEN** conclusion 为 success，附件名含 `v0.2.127`，坚果云 step 为 success

## REMOVED Requirements

### Requirement: check_about_and_launcher.py 锁三段式与 ExpandableCard（第 108 批）

移除原因：三段式与展开卡整体作废，旧断言会把正确实现判成回归。
改名与文案断言同步翻转，MUST NOT 保留「机制速查 / ExpandableCard」正面锚点。

#### Scenario: 旧正面锚点变成反面断言

- **GIVEN** 关于页已改为四块分区 + 整行可点新页
- **WHEN** 跑 `check_about_and_launcher.py`
- **THEN** 契约不再要求 `ExpandableCard` / `机制速查` 存在
- **AND** 二者出现在源码时 MUST 判失败，而不是判通过
