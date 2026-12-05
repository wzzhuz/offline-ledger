# 任务（第 151 批 · v0.2.127）

> 阶段 0 五项对齐结论与三项推荐已经使用者确认；步骤 1 判定「需要建 change」。
> **实施尚未开始**，逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 五项对齐结论经使用者确认（四块分区 / 整行可点 / 压缩留白 / 案例含彩票与退款）
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认（change-id `refine-about-page-sections`）
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [x] 0.4 四件套经使用者确认；推送前已回显目标仓库与本地源目录
- [x] 0.5 推送 `58ebf4a` 后 API 校验四件套顶层与 2 个 delta 模块齐全

## 1 数据层：AppFacts 拆案例 + 单一解析出口

- [x] 1.1 新增 `VERSION_NOTES`；`PRIVACY_BASELINE` / `CATEGORY_PRIORITY` 零改动
- [x] 1.2 `MECHANISMS` 移出「中奖返款怎么记」「余额调整怎么用」→ 11 条，其余文案零改动
- [x] 1.3 新增 `CASE_STUDIES` 三条：中奖返款（平移）、报销 / 退款（新增）、余额调整（平移）
- [x] 1.4 新增四个 `GROUP_*` 常量与 `resolve(group, index)`，越界 / 未知 group 返回 null
- [x] 1.5 `AppFacts` MUST 保持纯 JVM，MUST NOT 读 `BuildConfig` / 引入 Android 依赖
- [x] 1.6 三条案例均转义 `\n`、6~9 行、每行 ≤28 字、词与 UI 逐词对齐

## 2 交互层：整行可点 + 新页

- [x] 2.1 删除 `ExpandableCard`、`expanded` state、`TextButton`、「展开 / 收起」文案
- [x] 2.2 `AboutScreen` 四块：版本说明（1 行）/ 机制说明（11）/ 案例（3）/ 常见问题（6）
- [x] 2.3 每行 `Row(Modifier.fillMaxWidth().clickable{...})`，右侧 chevron 仅作视觉提示
- [x] 2.4 新增 `AboutDetailScreen`，用 `SettingsPageTopBar` 二级页壳，正文 `bodyLarge`
- [x] 2.5 详情页走 `AppFacts.resolve(group, index)`，解析失败显示「内容不存在」并可返回
- [x] 2.6 `LedgerApp` 新增 `composable("about-detail/{group}/{index}")`，传 `BuildConfig.VERSION_NAME`
- [x] 2.7 版本说明详情页顶部渲染「版本 x.x.x」+ `VERSION_NOTES` + `PRIVACY_BASELINE`
- [x] 2.8 返回键与顶栏返回都回关于页，MUST NOT 拦截 predictive back 预览

## 3 留白压缩

- [x] 3.1 页面 padding `vertical=8`；区块标题 `top=10, bottom=2`
- [x] 3.2 条目行 `padding(horizontal=12, vertical=9)`，去掉 Card 与卡片阴影
- [x] 3.3 区块之间改 `HorizontalDivider` 细线；底部说明 `top=8, bottom=12`
- [x] 3.4 MUST NOT 因压缩导致 40dp 以下触控高度（单行文字 + 上下 padding 保底）

## 4 静态契约与单测

- [x] 4.1 `check_about_and_launcher.py` 关于页断言整体翻转（正 / 反清单见 design 第 6 节）
- [x] 4.2 `AppFactsTest` 两条举例断言移到 `CASE_STUDIES`，新增 resolve 四 group 与越界测试
- [x] 4.3 三条案例单测锁 6~9 行 / ≤28 字 / 关键数字（10,30,20 / 100,60,40 / 1,000.00）
- [x] 4.4 `check_kotlin_strings.py` 零奇数引号；`check_archive_state.py` 白名单加本 change
- [x] 4.5 本地 `scripts/check_*.py` 全量零失败

## 5 文档与发版

- [x] 5.1 主 spec `reporting-ui` / `build-and-ci` 补第 151 批修订留痕
- [x] 5.2 活文档 §7.125 登记「展开卡 → 整行可点新页」与留白压缩教训
- [x] 5.3 真机清单加 6 条；`openspec/project.md` 登记第 151 批
- [x] 5.4 `defaultVersionName` / `EXPECTED_VERSION` → `0.2.127`
- [x] 5.5 push CI `47524304520` conclusion=success（静态检查 / 单测 / Debug / Release lintVital）
- [x] 5.6 release `47524845742` success；tag `v0.2.127`；附件
       `offline-ledger-v0.2.127-release-88c954f8.apk`；坚果云 step success
- [x] 5.7 实测编号回填（不出包、不升版本）


---

## 真机确认回填（2026-12-05）

- [x] 使用者回复「看到新包了，验证 ok」，按第 140 / 150 批口径
      **组级确认，非逐条点验**：未逐条回报 8 项真机结果。
- [x] 本轮只回填实测编号与确认状态：不出包、不升版本、不改代码。
- [x] 本 change 仍在进行中，归档等使用者明确说「可以归档」再做。


---

## 归档回填（2026-12-05）

- [x] 使用者回复「确认。151批可以归档」，按第 140 / 150 批口径
      **组级确认，非逐条点验**；装到手机后的观感仍由使用者持续观察
- [x] 2 份 delta 的 **8 条 ADDED Requirement / 11 个 Scenario** 逐条合入
      `openspec/specs/reporting-ui/spec.md` 与 `build-and-ci/spec.md`
- [x] 2 条 REMOVED 契约不进主 spec；第 151 批修订留痕改写成「归档合并」正式章节
- [x] change 移入 `openspec/changes/archive/2026-12-05-refine-about-page-sections/`
- [x] `check_archive_state.py` 白名单移除本 change，并新增「主 spec MUST 已合入」断言
- [x] 实测编号：push CI `47524304520` / release `47524845742` 全绿，tag `v0.2.127`，
      坚果云 step success；回填 commit `9a0801b`；本轮**不出包、不升版本、不改代码**
