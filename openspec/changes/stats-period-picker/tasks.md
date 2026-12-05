# 任务（第 145 批 · v0.2.121）

## 1 复用既有公共组件（不新建抽象）

- [x] 1.1 核查 `YearMonthPickerDialog` 三处既有调用，确认统计页是第 125 批摘掉而非缺失
- [x] 1.2 `StatsViewModel.selectPeriod()`：MONTH 改 yearMonth+year；YEAR/MULTI_YEAR 只改 year；清 drillRootId + reload
- [x] 1.3 `StatsScreen` 标题 `Text` 加 `▾` / `clip` / `clickable` / `semantics`
- [x] 1.4 浮层调用：`monthCounts=emptyMap()` / `disableEmptyMonths=false` / `yearMode = mode != MONTH`
- [x] 1.5 `◀ / ▶`、`PeriodSwitcher` / `CurrencySwitcher` 函数名与调用全部保留

## 2 契约与版本

- [x] 2.1 `specs/reporting-ui/spec.md` delta：ADDED 2 条 Requirement + 4 个 Scenario
- [x] 2.2 主 spec `reporting-ui` 追加第 145 批 Requirement（双轨维护，零重复标题）
- [x] 2.3 `check_stats_period_picker.py` 新建并挂 build / release 双 workflow
- [x] 2.4 `check_archive_state.py` 白名单翻为当期 `stats-period-picker`
- [x] 2.5 `defaultVersionName` 与 `EXPECTED_VERSION` 同步 `0.2.121`（P3-a 单一真相）
- [x] 2.6 全量静态脚本本地自查（含未挂载脚本）

## 3 不改清单（守护）

- [x] 3.1 零改表 / 零 Migration / 零备份格式变化
- [x] 3.2 `StatsDrillRange.of` / `range(s)` / 三种 mode 区间算法零改动
- [x] 3.3 `YearMonthPickerDialog.kt` 自身零改动；明细页 / 记一笔 / 筛选面板零回归
- [x] 3.4 零新增依赖 / 权限 / `INTERNET`

## 4 出包

- [x] 4.1 push CI 全绿（单测 / Debug / Release lintVital / 静态检查）
- [x] 4.2 release workflow 全绿（R8 / 签名 / tag 与 Release / 坚果云）
- [x] 4.3 实测编号回填 tasks / project.md / 活文档

## 5 真机验收（留 [ ] 待使用者）

- [x] 5.1 月度视图点时间标题 → 弹出年月浮层，点年份标题展开年份网格 → 选年 → 选月 → 标题与全部卡片同步刷新
- [x] 5.2 年度视图点标题 → 默认直接是年份网格，点年即关闭且标题变「xxxx 年」，mode 仍是「年度」
- [x] 5.3 多年视图点标题 → 点年即关闭，标题「近 5 年 · 至 xxxx」，区间随年平移，mode 仍是「多年」
- [x] 5.4 空月显示 `—` 但可点选，不灰显
- [x] 5.5 `◀ / ▶` 相邻切换零回归；⋮ 内「月度 / 年度 / 多年」与币种切换零回归
- [x] 5.6 取消 / 点外部关闭不刷新数据、不改 mode
- [x] 5.7 明细页月份条、记一笔日期、筛选面板起止日期三处 picker 零回归


## 第 145 批实测编号（v0.2.121 已发）

| 项 | 值 |
|---|---|
| 实现 commit | `9aad2f22`（13 改 / 5 新增 / 0 删除） |
| push CI | `47454162304` 全绿（单测 / Debug APK / Release lintVital / 静态检查） |
| 制品清理 | `47454162262` 全绿 |
| release | `47455004087` 全绿（R8 / 单测 / 静态检查 / 签名 / tag 与 Release / **坚果云 step 21 success**） |
| tag | `v0.2.121` |
| 附件 | `offline-ledger-v0.2.121-release-9aad2f22.apk`（**3,755,664 B**，与 v0.2.114–120 同量级） |
| Release 页 | https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.121 |

**单次提交、零修复、零实现期 FAIL**：本地先跑全量静态（含未挂载脚本）、
`yaml.safe_load` 双 workflow、以及新脚本自查，推上去 Kotlin/Compose 一次编译通过。
版本号按 P3-a 只改 `gradle` + `version_contract` 两处，29 个脚本零改动。


> 第 146 批：5.1–5.7 按使用者「其他没问题」**组级确认**回填 `[x]`，
> 非逐条点验；本轮同时追加多年跨度能力，新真机项见第 6 节。

## 6 第 146 批：多年跨度可自定义

- [x] 6.1 `StatsUiState.multiYearCount: Int = 5`，`drillRange` getter 传入
- [x] 6.2 `StatsDrillRange.of(..., multiYearCount: Int = 5)` 单一出口 + coerce(2,15)，默认 5 保旧单测
- [x] 6.3 `StatsViewModel.setMultiYearCount()`；折线取数 / `fillYearlySeries` / 年均除数全部读同一字段
- [x] 6.4 标题行 / 横屏趋势标题 / 洞察卡分母文案同步
- [x] 6.5 ⋮ 菜单「跨度」段：仅 MULTI_YEAR 显示，4 档预设 + 「自定义…」独立 AlertDialog（数字键盘、2–15 校验、不静默 coerce）
- [x] 6.6 `StatsDrillRangeTest` 新增 3 个单测（默认 5 / 自定义 10 / 越界 coerce）
- [x] 6.7 主 spec 原 Requirement 追加第 146 批修订 + 新 Requirement；delta 同步
- [x] 6.8 `check_stats_period_picker.py` 扩展：锁单一真相、禁 `year - 4` / `fillYearlySeries(...,5,...)` 写死
- [x] 6.9 版本号 `0.2.122`（gradle + version_contract 两处）
- [x] 6.10 零改表 / 零改备份格式 / 零改 `LedgerPrefs` / 零改统计聚合 SQL

## 7 第 146 批真机验收（留 [ ] 待使用者）

- [ ] 7.1 多年 ⋮ 出现「跨度」段，选 10 年后标题、折线 10 点、年均除数、洞察卡分母、卡片区间全同步
- [ ] 7.2 「自定义…」输入 7 生效且该项带 ✓；1 / 20 / 字母 / 留空时「应用」不可用
- [ ] 7.3 切到月度 / 年度时「跨度」段消失，切回多年保留上次选的年数
- [ ] 7.4 点某年数据点仍回该年年度视图；◀▶、币种切换、年月浮层零回归
- [ ] 7.5 冷启动重启后回默认 5 年（查看态不持久化）


## 第 146 批实测编号（v0.2.122 已发）

| 项 | 值 |
|---|---|
| 实现 commit | `d3988a31`（15 改 / 0 新增 / 0 删除） |
| push CI | `47459721090` 全绿（单测含 3 个新 `StatsDrillRangeTest` / Debug / Release lintVital / 静态检查） |
| 制品清理 | `47459721184` 全绿 |
| release | `47460481450` 全绿（R8 / 单测 / 静态检查 / 签名 / tag 与 Release / **坚果云 step 21 success**） |
| tag | `v0.2.122` |
| 附件 | `offline-ledger-v0.2.122-release-d3988a31.apk`（**3,755,664 B**，与 v0.2.114–121 同量级） |
| Release 页 | https://github.com/wzzhuz/offline-ledger/releases/tag/v0.2.122 |

**单次提交、零修复、零实现期 FAIL**：推前本地跑全量静态（含未挂载脚本）、
AST 解析自查（不落 pyc）、en dash 字符一致性核对；Kotlin/Compose 一次编译通过，
`supportingText` / `KeyboardType.Number` 在 BOM 2026.06 下均可用。
版本号按 P3-a 只改 `gradle` + `version_contract` 两处，29 个脚本零改动。

真机 7.1–7.5 仍留 `[ ]`；第 145 批 5.1–5.7 已按「其他没问题」组级回填 `[x]`。
