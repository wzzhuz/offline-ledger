# 任务（第 153 批 · v0.2.130）

> 阶段 0 五项对齐结论与四项推荐（4 按钮 / 不自动合并 / 归档算引用 / 升 v0.2.130 出包）
> 已经使用者确认；步骤 1 判定「需要建 change」。
> **实施尚未开始**，逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 五项对齐结论经使用者确认
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认（change-id `reuse-custom-icon-refs`）
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [x] 0.4 四件套经使用者确认；推送前已回显目标仓库与本地源目录
- [x] 0.5 推送 `6fae455` 后 API 校验顶层与 3 个 delta 模块齐全

## 1 纯 JVM 删除策略

- [x] 1.1 新建 `core/icon/IconRefPolicy.kt`，纯 JVM、零 Android 依赖
- [x] 1.2 `isReferenced` / `shouldDelete`：只认 `custom:` 前缀且零引用才删
- [x] 1.3 新增 `IconRefPolicyTest`：0/1/2 引用、`preset:`、null、归档账户算引用
- [x] 1.4 MUST NOT 引入新表 / 新字段 / 新依赖 / 新权限

## 2 删除链路收口

- [x] 2.1 `AccountCustomIcons.delete` 降为 `private`
- [x] 2.2 新增 `suspend fun deleteIfUnused(context, ref, dao)`，内部 `dao.all().map { it.iconRef }` 问策略
- [x] 2.3 `AccountDetailScreen` 保存成功分支改走 `deleteIfUnused`
- [x] 2.4 `AccountDetailScreen` 删账户分支改走 `deleteIfUnused`
- [x] 2.5 `AccountIconManageScreen` 单删与「清理全部未使用」改走 `deleteIfUnused`
- [x] 2.6 `pendingDeleteRefs` / `collectOldCustom` / 11 参数签名 / `onDismiss` 不删 零改动
- [x] 2.7 归档账户仍算引用（`all()` 不带归档过滤，加回归单测锁住）

## 3 UI：4 按钮 + 本机网格

- [x] 3.1 按钮行改「预置 / 本机 / 导入 / 自动」，4 个 `weight(1f)`
- [x] 3.2 `showLocal` 与 `showPreset` 互斥，点一个关另一个
- [x] 3.3 `localRefs` 由 `LaunchedEffect` + `listRefs(context)` 加载
- [x] 3.4 本机网格 `chunked(5)` + `AccountIconBox` + 选中态，与预制同款
- [x] 3.5 点选已导入 ref：`collectOldCustom(iconRef)` → 换 ref → 收起
- [x] 3.6 导入成功回调追加 `localRefs + it`，立刻可见
- [x] 3.7 MUST NOT 加内层 `verticalScroll`；保留 `if (showPreset) {` 字面锚点

## 4 文案与单一真相

- [x] 4.1 `AppFacts`「自定义账户图标规格」补「可在其他账户的本机里直接选用」
- [x] 4.2 管理页空态 / 统计卡 / 底部说明同步新删除契约
- [x] 4.3 「被 N 个账户使用」标签与 `usersOf` 计算保留
- [x] 4.4 MUST NOT 另写一份图标规格说明

## 5 静态契约与单测

- [x] 5.1 新增 `check_custom_icon_reuse.py`，正 / 反锚点见 design 第 6.1 节
- [x] 5.2 `check_account_icon_import.py` 三处 delete 断言整体翻转（含反面断言）
- [x] 5.3 双 workflow 挂载新脚本
- [x] 5.4 `check_icon_formats.py` / `check_account_edit_form.py` 既有断言零改动
- [x] 5.5 `check_archive_state.py` 当期白名单加本 change
- [x] 5.6 本地 `scripts/check_*.py` 全量零失败；`check_kotlin_strings.py` 零奇数引号

## 6 文档与发版

- [x] 6.1 主 spec `reporting-ui` / `backup-restore` / `build-and-ci` 补第 153 批留痕
- [x] 6.2 活文档 §7.128 登记「共享引用 + 删除收口」教训
- [x] 6.3 真机清单加 8 条；`openspec/project.md` 登记第 153 批
- [x] 6.4 `defaultVersionName` / `EXPECTED_VERSION` → `0.2.130`
- [x] 6.5 push CI `47584900536` conclusion=success（静态检查 / 单测 / Debug / Release lintVital）
- [x] 6.6 release `47585343892` success；tag `v0.2.130`；附件 `offline-ledger-v0.2.130-release-e8081544.apk`（3,788,544 B）；坚果云 step success
- [x] 6.7 实测编号回填（不出包、不升版本）


---

## 实测结果（2026-12-06）

- 实现 commit `e808154`；Trees API 按该 sha 逐文件比对 **22 个文件 blob 全一致**。
- push CI `47584900536` **success**（静态检查 / 单测 / Debug / Release lintVital）。
- release `47585343892` **success**：单元测试 / R8 Release / 创建 tag / 坚果云四步全绿；
  `v0.2.130` 附件 `offline-ledger-v0.2.130-release-e8081544.apk`。
- 本轮 CI 一次通过，无编译返工。
- **真机 8 项仍未确认**：4 按钮是否挤、本机网格点选、共享后改/删不误删、
  最后一个引用才清理、导入即时可见、覆盖安装，均需装到手机看。
  等使用者明确确认后再按「组级确认」回填，届时再归档本 change。

## 关联状态

- 第 152 批 `extend-icon-import-formats` 仍未归档；v0.2.129 真机
  「可以导入了」按组级确认口径留到归档时一并回填。
- 本轮只回填实测编号：不出包、不升版本、不改业务代码。


---

## 归档回填（2026-12-06）

- [x] 使用者回复「可以归档」，按第 140 / 150 / 151 批口径
      **组级确认，非逐条点验**：8 项真机（4 按钮是否挤 / 本机网格点选 /
      共享后改删不误删 / 最后一个引用才清理 / 导入即时可见 / 覆盖安装）
      未逐条回报，装到手机后的观感仍由使用者持续观察。
- [x] 3 份 delta 的 **11 条 ADDED + 1 条 MODIFIED（合计 12 条 Requirement）/
      14 个 Scenario** 逐条合入 `reporting-ui` / `backup-restore` / `build-and-ci`
      三个主 spec；1 条 REMOVED 不进主 spec。
- [x] 第 153 批「修订留痕」改写为「归档合并」正式章节。
- [x] change 移入 `openspec/changes/archive/2026-12-06-reuse-custom-icon-refs/`
- [x] `check_archive_state.py` 白名单移除本 change，新增
      「主 spec MUST 已合入第 152/153 批」断言
- [x] 实测编号：push CI `47584900536` / release `47585343892` 全绿，
      tag `v0.2.130`，坚果云 step success，回填 commit `17ae6c8`。
- [x] 本轮只归档与合并 spec：**不出包、不升版本、不改代码**。
