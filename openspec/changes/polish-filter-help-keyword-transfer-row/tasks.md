# 实施任务：时间说明归关于页 + 跨字段关键词 + 转账行双账户（第 183 批 / v0.2.162）

> 阶段 0 完成、步骤 1 判定「需要建 change」且确认三项合一个 change；步骤 2 四件套已写完并经使用者确认。
> 已按 tasks 实施并推送源码；出包与留痕见第 5 节，归档等使用者明确告知。

## 0. 流程关口
- [x] 0.1 四件套（proposal / design / tasks / 两份 delta）交使用者确认
- [x] 0.2 步骤 3：回显目标仓库 `wzzhuz/offline-ledger` 与本地源目录 → 确认 → 推送 change 文件 → 用 API 列远端目录校验
- [x] 0.3 推送后确认 Actions 有该 sha 的 run（防「静默不跑被误读成通过」）

## 1. 时间说明收进关于页 + 当场修订第 182 批活跃 delta
- [x] 1.1 删 `FilterSheet.kt` 时间快捷段末尾的 `Text(... when(timePresetKey) ...)` 小字；段界 `ListDivider(strong = true)` 保留，三段结构与组界数量不变
- [x] 1.2 `AppFacts.MECHANISMS`「明细时间模式」条目补四枚快捷段（当前月 / 近3月 / 今年 / 全部）语义、自定义范围态与「时间模式独立于其它筛选条件，不会被自动改写」；不新增条目 / 分区 / 路由
- [x] 1.3 当场修订第 182 批活跃 delta `specs/reporting-ui/spec.md` 的「筛选面板分段与月份说明归位」措辞与「月份说明归位」Scenario，加翻转留痕段
- [x] 1.4 第 182 批 `design.md` / `tasks.md` 补同一翻转留痕；主 spec `openspec/specs/reporting-ui/spec.md` 同名 Requirement 正文整块替换，与修订后 delta 逐字一致
- [x] 1.5 翻转 `check_filter_sheet_grid.py`：删 5 段说明文案正面锁与位置锁，换「面板 MUST NOT 有说明」反面锁 + `AppFacts` 条目语义正面锁 + 翻转留痕注释

## 2. 跨字段关键词（五处同步）
- [x] 2.1 `RecordFilter` 增 `keywordQuery`；`activeCount()` 13→14；`FilterField` 增 `KEYWORD`；`clearField()` 增分支
- [x] 2.2 `RecordDao.pagedFiltered` 签名加 `keywordQuery`，SQL 只加一组 `(:keywordQuery IS NULL OR (三字段 OR LIKE))`，三字段均 `COALESCE`；不加第二查询 / FTS / 索引，既有三条独立 LIKE 一字不动
- [x] 2.3 `RecordPagingSource` 传 `filter.keywordQuery`；`FilterValues` 增字段；`DetailViewModel.applyFilter` 的 `copy()` 补一行
- [x] 2.4 `FilterSheet` 文本段最前加 `FilterRowShell("关键词")`，复用 `CompactField` / `clearIcon`，`hint = "对方 / 备注 / 描述"`；回填由 `initial.keywordQuery` 起手，`FilterValues(...)` 带 `keywordText`
- [x] 2.5 `DetailScreen.buildFilterChips` 增 `FilterField.KEYWORD` 的「关键词：$it」chip，独立 ✕ 走既有 `clearFilterField`
- [x] 2.6 纯 JVM 单测锁「关键词计入 activeCount」「`clearField(KEYWORD)` 只清关键词」「`cleared()` 后关键词为 null 且时间模式回按月」

## 3. 转账行双账户
- [x] 3.1 `RecordListRowCard` 账户取值按类型分叉：TRANSFER 且两账户都在时拼 `from → to`，其它类型走原 `from ?: to ?: "-"` 回退链
- [x] 3.2 第三行 `timeLabel + " · " + account` 与 `maxLines=1` 口径不变；方向箭头 / accent / 金额 / 主标题回退链 / secondary / TagChips / 划线原价 / 优惠手续费标签零改动
- [x] 3.3 `RecordListRow` 字段与 `pagedFiltered` 投影零改动；`check_record_list_pages.py` 正面锚点补转账分叉、反面锁旧单账户写法

## 4. 静态契约、版本与文档
- [x] 4.1 新增 `scripts/check_filter_keyword_and_help.py`（说明归位 + 关键词五处同步 + SQL 单一出口 + 活跃 delta 翻转留痕 + 双 workflow）
- [x] 4.2 新增 `scripts/check_transfer_pair_row.py`（转账双账户 + 公共行出口零回归 + 双 workflow）
- [x] 4.3 两脚本挂 `build.yml` 与 `release.yml`，缩进 10 空格口径；`check_filter_sheet_grid.py` / `check_record_list_pages.py` 同批翻转，不放宽既有断言
- [x] 4.4 `check_archive_state.py` 的 `CURRENT_ACTIVE` 登记「第 183 批当期」；`check_*.py` 全量零失败
- [x] 4.5 `app/build.gradle.kts` 与 `scripts/version_contract.py` → `0.2.162`
- [x] 4.6 活文档补 §7.174；`docs/真机验收待确认清单.md` 追加第 183 批待验项（留 `[ ]`）；`openspec/project.md` 补第 183 批段落
- [x] 4.7 同步规格：新 change 两份 delta 合并回 `openspec/specs/reporting-ui/spec.md` 与 `openspec/specs/build-and-ci/spec.md`（3 条新标题 ADDED + 1 条 build-and-ci ADDED），校验无重复标题、无「代码改了 spec 还是旧的」

## 5. 推送、核验与发版
- [x] 5.1 按 tasks 逐项完成并勾选；推送源码前回显目标仓库与本地源目录
- [ ] 5.2 push CI 全绿 → Release（含 lintVital / R8）→ tag `v0.2.162` → 回填发版留痕
- [ ] 5.3 按新 commit sha 用 Trees / Contents API 逐文件比对 blob sha；给出可点开的真实 commit sha + run id
- [ ] 5.4 显式列出仍未验证的真机项，**不以「CI 全绿」代替观感 / 弹窗 / 性能验证**

## 6. 归档（等使用者明确告知）
- [ ] 6.1 合并 delta 回 specs + 本 change 与第 182 批 change 移入 `openspec/changes/archive/` + 校验 specs 已反映新行为
