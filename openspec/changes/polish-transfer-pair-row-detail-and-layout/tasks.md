# 实施任务：转账行双账户补齐明细 Tab + 账户独占一行（第 184 批 / v0.2.163）

> 阶段 0 完成、步骤 1 判定「需要建 change」且确认两项合一个 change；步骤 2 四件套已写完并经使用者确认。
> 已按 tasks 实施并推送源码；出包与留痕见第 5 节，归档等使用者明确告知。

## 0. 流程关口
- [x] 0.1 四件套（proposal / design / tasks / 两份 delta）交使用者确认
- [x] 0.2 步骤 3：回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录 → 确认 → 推送 change 文件 → 用 API 列远端目录校验
- [x] 0.3 推送后确认 Actions 有该 sha 的 run（防「静默不跑被误读成通过」）

## 1. 共享账户组合出口
- [x] 1.1 `core/AccountLabel.kt` 追加纯 Kotlin `accountPairLabel(isTransfer, fromName, fromLast4, toName, toLast4)`：转账且两侧都在拼 `from → to`，其余走 `from ?: to ?: "-"`；不动 `accountLabel()` / `stripAccountCardSuffix()`
- [x] 1.2 `RecordListRowCard` 删内联 `fromAccount` / `toAccount` 分叉，改调 `accountPairLabel(type == RecordType.TRANSFER, ...)`
- [x] 1.3 `RecordRowCard` 删内联 `val account = accountLabel(...) ?: accountLabel(...) ?: "-"`，改调同一函数
- [x] 1.4 明细 Tab 继续用 `RecordRowCard`，`DetailScreen.kt` / Paging3 / `DayHeader` / 组合筛选 / 撤销与批量编辑零改动；`check_record_list_pages.py:96` 的「明细 Tab 本批 MUST 零改动」断言保留
- [x] 1.5 新增纯 JVM 单测 `app/src/test/java/com/zwz/offlineledger/core/AccountPairLabelTest.kt`，≥5 个 `@Test`：转账双账户带卡号 / 非转账只取转出 / 转账缺转入不出现 ` → -` / 只有转入 / 两侧都无回退 `-` / 旧库后缀不重复

## 2. 行结构收敛（账户独占一行）
- [x] 2.1 `RecordListRowCard` 原第三行拆两行：时间行 `(if (showDate) MonthRange.dateLabel(row.localDate) + " · " else "") + timeLabel`、`maxLines = 1` + Ellipsis；账户行 `text = account`、`maxLines = 2` + Ellipsis
- [x] 2.2 `RecordRowCard` 同样拆两行：时间行 `timeLabel`、账户行 `account`（`maxLines = 2` + Ellipsis）
- [x] 2.3 两组件 `heightIn(min = 60.dp)`、`.clickable`、padding、≥40dp 可点区、`labelSmall` / Neutral 口径不动，只在长名时增高
- [x] 2.4 分类**留在 `secondary` 行一字不动**：`category` 回退（「转账」/「未分类」）、`listOfNotNull(...).joinToString(" · ")` 组成不变；时间行 MUST NOT 混入分类或账户
- [x] 2.5 主标题回退链、`partyTag`、`TagChips`、方向箭头、accent、金额配色、`signedAmount` / `amountColor`、`LedgerType.AmountRow`、划线原价、优惠手续费标签、金额列 `width(92.dp)`、`ListDivider` 全部零回归
- [x] 2.6 `RecordRow` / `DrillRow` / `RecordListRow` 投影、`toListRow()` 边界转换、`pagedFiltered` SQL 零改动

## 3. 当场修订第 183 批活跃 delta 与翻转留痕
- [x] 3.1 修订 `polish-filter-help-keyword-transfer-row/specs/reporting-ui/spec.md` 的「转账流水行同时显示转出与转入账户」正文：第三行 maxLines=1 / MUST NOT 新增第四行 → 时间行与账户行分离
- [x] 3.2 修订该 delta 的两个 Scenario（「转账行一眼见两账户」「其它类型零回归」）的 THEN 表述
- [x] 3.3 该 delta 末尾加「口径翻转留痕（第 184 批，2026-12-21）」段；第 183 批 `design.md` 末尾补范围核查留痕（如实写明 design 无「一起生效」那句，该句在活文档 §7.174）
- [x] 3.4 主 spec `openspec/specs/reporting-ui/spec.md` 同名 Requirement 正文整块替换，与修订后 delta 逐字一致
- [x] 3.5 活文档 §7.174 表格「一起生效」那句翻转为「两套行组件 MUST 共用 `accountPairLabel`，不做 §9 二期迁移」

## 4. 静态契约、版本与文档
- [x] 4.1 翻转并加强 `check_transfer_pair_row.py`：同时读两组件 + `AccountLabel.kt`，正面锁共享函数 / 行分离 / 留痕段 / 单测，反面锁旧写法 / 分类并时间行 / 二期迁移 / 投影改动 / 双 workflow 与版本
- [x] 4.2 翻转 `check_record_list_pages.py`：删正面列表里的 `" → "` / `type == RecordType.TRANSFER`，换锁两组件都调 `accountPairLabel(`；`:96` 零改动断言保留，**不放宽既有断言**
- [x] 4.3 `check_archive_state.py` 的 `CURRENT_ACTIVE` 登记「第 184 批当期」，保留第 183 批条目；`check_*.py` 全量零失败
- [x] 4.4 `app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.163`
- [x] 4.5 活文档补 §7.175；`docs/真机验收待确认清单.md` 追加第 184 批待验项（留 `[ ]`）；`openspec/project.md` 补第 184 批段落
- [x] 4.6 同步规格：本 change 两份 delta 合并回主 specs（2 条 reporting-ui 新标题 ADDED + 1 条 build-and-ci ADDED），校验无重复标题、无「代码改了 spec 还是旧的」

## 5. 推送、核验与发版
- [x] 5.1 按 tasks 逐项完成并勾选；推送源码前回显目标仓库与本地源目录
- [ ] 5.2 push CI 全绿 → Release（含 lintVital / R8）→ tag `v0.2.163` → 回填发版留痕
- [ ] 5.3 按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha；给出可点开的真实 commit sha + run id
- [ ] 5.4 显式列出仍未验证的真机项，**不以「CI 全绿」代替观感 / 弹窗 / 性能验证**

## 6. 归档（等使用者明确告知）
- [ ] 6.1 合并 delta 回 specs + 第 182 / 183 / 184 批 change 移入 `openspec/changes/archive/` + 校验 specs 已反映新行为
