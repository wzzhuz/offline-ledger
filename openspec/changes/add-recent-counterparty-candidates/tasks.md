# Tasks：第 175 批（零改表 DB 17）

> 使用者拍板「按推荐来」= 收款方候选按最近使用倒序 + 长按可手工隐藏（LedgerPrefs），
> **不做时间窗**。反馈：默认出来的有些是很久之前的、甚至商家都关门了。
> 根因：候选是「全历史去重 + 名称字母序前 20 → UI 取 4」，无时间条件、无淘汰。
> 四件套 `fdfda3e` / 实施 `030f558`；push CI `50323807273`、release `50325205231`
> 均 success，坚果云已上传，一次转绿无修正 commit。真机 4 项仍留 `[ ]`，归档待使用者明确告知。

## 1. 四件套（本轮）

- [x] 1.1 `proposal.md` / `design.md` / 3 份 delta（reporting-ui MODIFIED、privacy-security MODIFIED、build-and-ci ADDED）/ `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 175 批
- [x] 1.3 本地核查新目录被白名单接纳（不改业务脚本）

## 2. DAO 排序（实施轮）

- [x] 2.1 `distinctCounterparties()` 改 `GROUP BY counterparty ORDER BY MAX(timestamp) DESC, counterparty ASC LIMIT 20`
- [x] 2.2 `searchCounterparties(q)` 同上 + 保留 `LIKE`，`LIMIT 10`
- [x] 2.3 MUST NOT 新增 DAO 方法、MUST NOT 改 `allCounterparties` / `observeAllCounterparties` / `recentCategoryRows`

## 3. 隐藏名单（实施轮）

- [x] 3.1 新增纯 JVM `core/CounterpartyCandidates.kt`：`applyHidden(items, hidden)` 唯一保序过滤出口
- [x] 3.2 `LedgerPrefs.hiddenCounterparties: Set<String>`（getStringSet + copy），
      只存 SharedPreferences，不进 Room / 备份 DTO / CSV / Migration
- [x] 3.3 `RecordEditorViewModel` 增 `_hiddenCounterparties` StateFlow、
      `hideCounterparty()` / `unhideCounterparty()`、`refreshCandidates()`
- [x] 3.4 `load()` / `setCounterparty()` 两条候选流都过 `applyHidden`；`save()` 成功后刷新常用
- [x] 3.5 隐藏/恢复 MUST NOT 写 Room、MUST NOT 触发余额重算、MUST NOT 改账本

## 4. UI 长按与恢复（实施轮）

- [x] 4.1 `CounterpartySuggestionRow` 候选项改 `combinedClickable`（点击填入 / 长按弹对话框）
- [x] 4.2 `AlertDialog`：确认「不再推荐」+ 同框列出已隐藏名单可点恢复
- [x] 4.3 保持 40dp 内联条 / horizontalScroll / 聚焦或有内容才出现 / `QUICK_COUNT = 4` /
      空输入常用与有输入联想互斥 / 转账态隐藏对方行 / 编辑态 `promoteText` 零回归
- [x] 4.4 零新增依赖、零权限、零 `INTERNET`

## 5. 静态契约与单测（实施轮）

- [x] 5.1 新增 `scripts/check_recent_counterparties.py` 挂 `build.yml` / `release.yml`
- [x] 5.2 正面锁 GROUP BY / MAX 排序 / 纯 JVM 出口 / Prefs key / ViewModel 隐藏恢复与 save 刷新 /
      combinedClickable + 恢复列表 / 单测 / 3 份 delta；反面拦「字母序主排序」「时间窗」
      「名单进 Room/备份/CSV」「删流水或建对方管理页」「新增 DAO 方法」「联网/新依赖」
      「改筛选面板口径」
- [x] 5.3 新增纯 JVM `CounterpartyCandidatesTest`
- [x] 5.4 本地全量 `check_*.py` 零失败；既有脚本零改动

## 6. 文档留痕（实施轮）

- [x] 6.1 活文档 §7.166 回填「候选项 = 全历史字母序」根因、最近使用倒序取舍、
      偏好不进备份、「长按隐藏 ≠ 删流水」边界
- [x] 6.2 `openspec/project.md` 第 175 批概要与发版实测
- [x] 6.3 `docs/真机验收待确认清单.md` 第 175 批真机项

## 7. 发版（实施轮）

- [x] 7.1 `defaultVersionName` → `0.2.154`（`check_version_single_source.py` 单一真相）
- [x] 7.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [x] 7.3 release R8 / 签名核对 / 建 tag / 坚果云上传 全 success
- [x] 7.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕；Release body 写「零改表可直接覆盖安装」

## 8. 真机（留白，组级确认由使用者给）

- [ ] 8.1 360dp 窄屏点击填入与长按隐藏不互相误触，对话框在键盘弹出时可读
- [ ] 8.2 隐藏后该名字不再出现在常用与联想条，但历史流水与手动输入不受影响
- [ ] 8.3 对话框内点已隐藏名字可立即恢复并回到前列
- [ ] 8.4 刚保存的新对方进入常用前列；24 期卡片、诊断卡、既有导出、旧备份 / 全量 CSV 往返零回归

## 9. 同步规格与归档（使用者明确告知后）

- [ ] 9.1 把 3 份 delta 合并回 `openspec/specs/`（MODIFIED 整条替换，只挪目录不合并是流程失误）
- [ ] 9.2 change 文件夹移入 `openspec/changes/archive/<日期>-add-recent-counterparty-candidates/`
- [ ] 9.3 校验 specs 已反映新行为；白名单移除本批登记
