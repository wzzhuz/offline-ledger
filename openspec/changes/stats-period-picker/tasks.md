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

- [ ] 5.1 月度视图点时间标题 → 弹出年月浮层，点年份标题展开年份网格 → 选年 → 选月 → 标题与全部卡片同步刷新
- [ ] 5.2 年度视图点标题 → 默认直接是年份网格，点年即关闭且标题变「xxxx 年」，mode 仍是「年度」
- [ ] 5.3 多年视图点标题 → 点年即关闭，标题「近 5 年 · 至 xxxx」，区间随年平移，mode 仍是「多年」
- [ ] 5.4 空月显示 `—` 但可点选，不灰显
- [ ] 5.5 `◀ / ▶` 相邻切换零回归；⋮ 内「月度 / 年度 / 多年」与币种切换零回归
- [ ] 5.6 取消 / 点外部关闭不刷新数据、不改 mode
- [ ] 5.7 明细页月份条、记一笔日期、筛选面板起止日期三处 picker 零回归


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
