# 任务（第 153 批 · v0.2.130）

> 阶段 0 五项对齐结论与四项推荐（4 按钮 / 不自动合并 / 归档算引用 / 升 v0.2.130 出包）
> 已经使用者确认；步骤 1 判定「需要建 change」。
> **实施尚未开始**，逐项完成并勾选；被打断可从断点继续。

## 0 四件套与门禁

- [x] 0.1 阶段 0 五项对齐结论经使用者确认
- [x] 0.2 步骤 1 判定「需要建 change」并经使用者确认（change-id `reuse-custom-icon-refs`）
- [x] 0.3 一次性新建 `proposal.md` / `design.md` / `tasks.md` / `specs/*/spec.md`
- [ ] 0.4 四件套经使用者确认后，推送前回显目标仓库与本地源目录并等确认
- [ ] 0.5 推送后用 GitHub API 按 commit sha 逐文件比对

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
- [ ] 6.5 push CI 全绿（静态检查 / 单测 / Debug / Release lintVital）
- [ ] 6.6 手动 release：`v0.2.130`、R8、坚果云 `/my-apps/offline-ledger-releases/`
- [ ] 6.7 实测编号回填（不出包、不升版本）
