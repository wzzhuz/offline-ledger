# Tasks：第 168 批（零改表 DB 16）

> 使用者拍板 6 项：① 拆两批，本批零改表先出；② 公共 `RecordListPage` 收口统计独立页 /
> 账户全量页 / 账单周期明细 / 账户内嵌 10 条，**明细 Tab 二期迁移**；
> ③ 页脚「上一页/下一页 + 第 x/y 页 + 共 N 条」；④ 期初字段按第 169 批处理；
> ⑤ 账单周期点整期卡片进公共独立页；⑥ 两批各出包传坚果云。
> 第 4 条另经「日期 vs 完整时间戳」对比，确认 `initialBalanceDate: Int?`（第 169 批）。
> **本轮停在过目门禁**：四件套写完推送，业务代码一行没动、没出包。

## 1. 四件套

- [x] 1.1 `proposal.md` / `design.md` / 3 份 delta / `tasks.md`
- [x] 1.2 `check_archive_state.py` 当前活跃白名单登记第 168 / 169 两批
- [x] 1.3 本地全量 `check_*.py` 零失败（四件套阶段不改业务脚本）

## 2. 公共组件（实现轮）

- [x] 2.1 新建 `ui/components/RecordListRow.kt`：`RecordListRow` + 两个 `toListRow()` 扩展
- [x] 2.2 新建 `ui/components/RecordListRowCard.kt`：单一渲染出口，`showDate` 参数
- [x] 2.3 统计独立页删 `DrillRecordRow`，改调公共组件（`showDate = true`）
- [x] 2.4 账户内嵌 10 条改调公共组件（`showDate = true`），解决「没有日期」
- [x] 2.5 明细 Tab **零改动**，§9 登记二期迁移

## 3. 分页（实现轮）

- [x] 3.1 两条 `drillDownRowsFor*Currency` 加 `offset: Int` 与 `OFFSET :offset`
- [x] 3.2 新增 `COUNT(*)` SQL，WHERE 与下钻 SQL 逐字一致（含 `IS NULL` 分支）
- [x] 3.3 `StatsViewModel` 加 `drillPage` / `drillTotalCount`；`accountRecords` 加 Paged 版本
- [x] 3.4 页脚「上一页 / 第 x/y 页 · 共 N 条 / 下一页」；首页末页禁用
- [x] 3.5 `reload()` 写操作后 `drillPage` 归 0 再查；`PullToRefreshBox` 零改动
- [x] 3.6 环图 / 中心合计 / `checkTotals` / 排行卡仍走全量聚合，**零改动**

## 4. 账户全量独立页（实现轮）

- [x] 4.1 新路由 `account-records/{accountId}`，不在 `MAIN_ROUTES`
- [x] 4.2 `onViewAllRecords` → `onOpenAllRecords`，删 `filterByAccount` + `navigate("detail")`
- [x] 4.3 新页调 Paged 查询 + 页脚，关闭回账户详情页
- [x] 4.4 `RecordDetailHost` 顶层零改动

## 5. 账单周期明细（实现轮）

- [x] 5.1 整期卡片 `clickable`，新路由 `billing-period-records/{accountId}`
- [x] 5.2 复用 `period.contains(localDate, timestamp)` 精筛，MUST NOT 按 yearMonth 重算
- [x] 5.3 逐笔合计 = 卡片金额（分期摊入单独一行，不混进流水）
- [x] 5.4 `billingCutoffHour` / 时间线区间零改动

## 6. 静态契约（实施轮）

- [x] 6.1 `check_stats_drill_page.py` 文案锚点 + `:53`/`:101` 的 `DrillRecordRow` 正面锚点翻转，新增三处接入锁
- [x] 6.2 `check_stats_merge.py` §5/§9b 加 OFFSET 断言、`:191` 的 `DrillRecordRow` 锚点同步翻转；`check_uncategorized_drill.py` 加 OFFSET 正面断言
- [x] 6.3 `check_account_detail_ia.py` / 三个 billing 脚本补契约
- [x] 6.4 新增 `check_record_list_pages.py` 挂 `build.yml` + `release.yml`
- [x] 6.5 本地全量 `check_*.py` 零失败

## 7. 发版（实施轮）

- [x] 7.1 `versionName` → `0.2.146`（`check_version_single_source.py` 单一真相）
- [x] 7.2 push CI 静态 / 单测 / Debug APK / Release lintVital 四步全绿
- [x] 7.3 release R8 / 签名核对 / 建 tag / **坚果云上传** 全 success
- [x] 7.4 回填 CI / release / 包体 / SHA256 / 坚果云留痕
- [x] 7.5 Release body 写明「从 `v0.2.134`（DB 14）跳装会开库失败」

## 8. 真机（留白，组级确认由使用者给）

- [ ] 8.1 账户内嵌 10 条与全量页每行有日期
- [ ] 8.2 按年下钻翻到 101 条以后，页脚数字正确
- [ ] 8.3 账户「查看全部」关闭回账户页，不回明细 Tab
- [ ] 8.4 账单周期点整期卡逐笔合计与卡上一致
- [ ] 8.5 统计环图 / 两套合计 / 收支维度零回归
- [ ] 8.6 页脚点击区、跨月区间日期显示、下拉刷新与分页手势不抢
- [ ] 8.7 旧备份 / 全量 CSV 往返、覆盖安装冷启动零回归

## 9. 发版留痕（v0.2.146）

- push CI [`48228252317`](https://github.com/wzzhuz/offline-ledger/actions/runs/48228252317)
  静态检查 / 单测 / Debug APK / Release lintVital 四步 success（Kotlin 真编译通过，一轮通过无修复）
- release [`48228920779`](https://github.com/wzzhuz/offline-ledger/actions/runs/48228920779)
  静态 / 单测 / R8 / 签名核对 / 建 tag / **坚果云上传** 全 success
- 产物 `offline-ledger-v0.2.146-release-29777608.apk`，**3,838,172 B**
- SHA256 `40627d6b15851815b639b029704d35484950adebc596f4ce01b21e03610007b5`
- 坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- Release body 已写明「本批零改表可直接覆盖安装；从 `v0.2.134`（DB 14）跳装会开库失败」
- 实施期勘误：`check_installment.py` / `check_account_detail_ia.py` 也正面锁了
  `onViewAllRecords` / `RecordRowCard`，design §8 清单漏列，已一并翻转；
  `check_stats_merge.py:296` 行点击断言、`check_uncategorized_drill.py` 未分类显示断言
  改指向公共组件；三个 billing 脚本与新守护脚本的 `yearMonth BETWEEN` 反面断言
  改为先剥注释，避免 KDoc 留痕自伤。
- **真机 8 项仍留 `[ ]`**，CI 全绿不替代真机观感。

## 10. 真机反馈（2026-12-09）与回归修正

- **8.2 不通过**：使用者真机「从账户页跳转的流水有分页，从统计页跳转的流水
  没有分页，底部没有分页跳转」。**8.1 / 8.3~8.7 未逐条给结论，仍留 `[ ]`**。
- 根因：`StatsDrillScreen` 把 `LazyColumn` 直接放进 `Column` 却**没加
  `Modifier.weight(1f)`**，Compose 会让 LazyColumn 吃掉全部剩余高度，
  把后面的空态文案与 `RecordListFooter` 挤出屏幕（不是 COUNT / OFFSET 失效）。
  `AccountRecordsScreen` / `BillingPeriodRecordsScreen` 都带了 `weight(1f)`，
  所以「账户页有分页、统计页没有」恰好吻合三处写法差异。
- 修正：统计独立页 LazyColumn 补 `weight(1f)`；两个分页页补
  `LaunchedEffect(page/drillPage) { listState.animateScrollToItem(0) }`，
  翻页不再停在上一页的滚动位置。
- 守护：`check_stats_drill_page.py` / `check_record_list_pages.py` 新增
  「三个流水页 LazyColumn MUST 带 weight(1f)」+「翻页 MUST 回顶」断言，
  防止同一回归再次以别的形式回来。
- 8.2 保持 `[ ]`，待新包装机重验「按年下钻翻到 101 条以后页脚数字正确」。

## 11. 发版留痕（v0.2.148，第 168 批真机回归修正）

- 版本 `0.2.148`：`app/build.gradle.kts` 与 `scripts/version_contract.py`
  两处单一真相同步；零改表（DB 仍 17）。
- 实现与修正 commit `d7ebc57`（7 文件）→ 版本 commit `ae6036a`（2 文件）。
- push CI [`48253146552`](https://github.com/wzzhuz/offline-ledger/actions/runs/48253146552)
  （修正）/ [`48269602924`](https://github.com/wzzhuz/offline-ledger/actions/runs/48269602924)
  （升版本）均静态 / 单测 / Debug APK / Release lintVital 四步 success。
- release [`48270819173`](https://github.com/wzzhuz/offline-ledger/actions/runs/48270819173)
  静态 / 单测 / R8 / 签名核对 / 建 tag / **坚果云上传** 全 success，一次通过。
- 产物 `offline-ledger-v0.2.148-release-ae6036a9.apk`，**3,838,172 B**
- SHA256 `ed8486d5ce20a5e4db273d092715b5cba073a128710d2ce9726cceb8cf992b4d`
- 坚果云 `/my-apps/offline-ledger-releases/` 同名文件
- Release body 落「本批零改表：可直接覆盖安装」+ DB 14 跳装提醒，口径正确。
- **8.2 仍保持 `[ ]`**，待使用者装 `v0.2.148` 重验「按年下钻翻到 101 条以后、
  页脚数字正确、统计页底部能看到分页跳转」；8.1 / 8.3~8.7 仍留白不勾。
- 滚动定位方案（日期/月份吸顶、位置浮标、快速滚动条、回到顶部按钮）经
  使用者评估后**全部撤下不做**，本批不引入任何新组件或新依赖。
